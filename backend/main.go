package main

import (
	"bytes"
	"context"
	"crypto/rand"
	"crypto/sha256"
	_ "embed"
	"encoding/json"
	"errors"
	"fmt"
	"html/template"
	"io"
	"io/fs"
	"log"
	"net"
	"net/http"
	"net/url"
	"os"
	"os/signal"
	"sort"
	"strings"
	"sync"
	"sync/atomic"
	"syscall"
	"time"

	"github.com/gorilla/websocket"

	"github.com/susil0311/Sonora-music/backend/clock"
	"github.com/susil0311/Sonora-music/backend/codes"
	"github.com/susil0311/Sonora-music/backend/config"
	"github.com/susil0311/Sonora-music/backend/hub"
	"github.com/susil0311/Sonora-music/backend/party"
	"github.com/susil0311/Sonora-music/backend/presence"
	"github.com/susil0311/Sonora-music/backend/protocol"
)

//go:embed assets/sonora-logo.png
var sonoraLogoPNG []byte

//go:embed assets/server.html
var serverPageHTML string

var serverPage = template.Must(publicTemplate("server").ParseFS(landingFiles, "assets/site/site-chrome.html"))

func init() {
	template.Must(serverPage.Parse(serverPageHTML))
}

var (
	store    = party.NewPartyStore()
	hubInst  = hub.NewHub()
	createLimiter = newIPRateLimiter(time.Minute, config.CreateRatePerMinute, config.RateLimitMaxEntries)
	joinLimiter = newIPRateLimiter(time.Minute, config.JoinRatePerMinute, config.RateLimitMaxEntries)
	previewLimiter = newIPRateLimiter(time.Minute, config.PreviewRatePerMinute, config.RateLimitMaxEntries)
	draining atomic.Bool
	presenceTracker = presence.NewTracker(
		time.Duration(config.PresenceIntervalSec+config.PresenceGraceSec)*time.Second,
		config.PresenceMaxEntries,
	)
	presenceLimiter = newIPRateLimiter(time.Minute, config.PresencePingsPerMinute, config.PresenceRateLimitMaxIPs)
	upgrader = websocket.Upgrader{
		// Answered only to a browser that offered it with its token (see
		// parseSocketToken); a native client offers no subprotocol and gets none.
		Subprotocols: []string{socketProtocol},
		CheckOrigin: func(r *http.Request) bool {
			origin := r.Header.Get("Origin")
			return origin == "" || config.IsAllowedOrigin(origin)
		},
	}
)

func main() {
	if err := config.Validate(); err != nil { log.Fatal(err) }
	go logPerformance()
	go startHeartbeatTicker()
	go startPresenceSweeper()
	monitorCtx, stopMonitor := context.WithCancel(context.Background())
	defer stopMonitor()
	go monitorStorage(monitorCtx)

	mux := http.NewServeMux()

	// REST endpoints
	registerLanding(mux)
	mux.HandleFunc("POST /api/inbox", socialAPI)
	mux.HandleFunc("GET /api/inbox/live", inboxLive)
	mux.HandleFunc("GET /api/inbox/monitor", inboxMonitor)
	mux.HandleFunc("GET /healthz", handleHealthz)
	mux.HandleFunc("GET /api/health", handleApiHealth)
	mux.HandleFunc("GET /api/time", handleTime)
	mux.HandleFunc("POST /api/parties", handleCreateParty)
	mux.HandleFunc("POST /api/parties/{code}/join", handleJoinParty)
	mux.HandleFunc("GET /api/parties/{code}", handleGetParty)
	mux.HandleFunc("GET /api/parties/{code}/preview", handlePreviewParty)
	mux.HandleFunc("POST /api/parties/{code}/leave", handleLeaveParty)

	// Open-app counter
	mux.HandleFunc("POST /api/presence", handlePresence)
	mux.HandleFunc("GET /api/stats/live", handleLiveStats)
	mux.HandleFunc("GET /api/stats/live/badge.svg", handleLiveBadge)

	// Web invite endpoint
	mux.HandleFunc("GET /invite/{code}", handleInviteLanding)
	mux.HandleFunc("GET /assets/sonora-logo.png", handleSonoraLogo)
	mux.HandleFunc("GET /.well-known/assetlinks.json", handleAndroidAssetLinks)

	// WebSocket endpoint
	mux.HandleFunc("GET /ws/parties/{code}", handleWebSocket)
	mux.HandleFunc("GET /ws/parties/{code}/chat", handleWebSocket)

	handler := corsMiddleware(mux)

	addr := fmt.Sprintf("0.0.0.0:%d", config.Port)
	log.Printf("Sonora Listen Together (Go) starting on %s...", addr)
	server := &http.Server{
		Addr:              addr,
		Handler:           handler,
		ReadHeaderTimeout: 10 * time.Second,
		ReadTimeout:       20 * time.Second,
		WriteTimeout:      20 * time.Second,
		IdleTimeout:       60 * time.Second,
	}
	// Reject new rooms while draining. Shutdown waits for HTTP requests,
	// then explicitly closes upgraded sockets, which net/http does not own.
	ctx, stop := signal.NotifyContext(context.Background(), os.Interrupt, syscall.SIGTERM)
	defer stop()
	done := make(chan error, 1)
	go func() { done <- server.ListenAndServe() }()
	select {
	case err := <-done:
		if err != nil && !errors.Is(err, http.ErrServerClosed) { log.Fatalf("Server stopped: %v", err) }
	case <-ctx.Done():
		draining.Store(true)
		stopMonitor()
		close(inboxDrain)
		hubInst.CloseForRestart()
		log.Printf("Sonora is draining connections")
		shutdownCtx, cancel := context.WithTimeout(context.Background(), 8*time.Second)
		defer cancel()
		if err := server.Shutdown(shutdownCtx); err != nil { _ = server.Close() }
		for _, code := range hubInst.ActiveCodes() { hubInst.DropParty(code) }
	}
}

func corsMiddleware(next http.Handler) http.Handler {
	return http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		w.Header().Set("X-Content-Type-Options", "nosniff")
		w.Header().Set("Referrer-Policy", "no-referrer")
		w.Header().Set("Permissions-Policy", "camera=(), microphone=(), geolocation=()")
		if r.URL.Path != "/control" && r.URL.Path != "/api/control" {
			w.Header().Set("X-Frame-Options", "DENY")
			w.Header().Set("Content-Security-Policy", "default-src 'self'; script-src 'self'; style-src 'self'; img-src 'self' data: https:; font-src 'self'; media-src 'self'; connect-src 'self' https://api.github.com; frame-ancestors 'none'; base-uri 'self'; form-action 'self'")
		}
		origin := r.Header.Get("Origin")
		if origin != "" && config.IsAllowedOrigin(origin) {
			w.Header().Set("Access-Control-Allow-Origin", origin)
			w.Header().Set("Vary", "Origin")
			w.Header().Set("Access-Control-Allow-Methods", "GET, POST, OPTIONS")
			w.Header().Set("Access-Control-Allow-Headers", "Content-Type, Authorization")
		}
		if r.Method == "OPTIONS" {
			if origin != "" && !config.IsAllowedOrigin(origin) {
				http.Error(w, "origin not allowed", http.StatusForbidden)
				return
			}
			w.WriteHeader(http.StatusNoContent)
			return
		}
		next.ServeHTTP(w, r)
	})
}

type ipRateLimiter struct {
	mu      sync.Mutex
	window  time.Duration
	limit   int
	maxKeys int
	entries map[string]ipRateEntry
	swept   time.Time
}

type ipRateEntry struct {
	started time.Time
	count   int
}

func newIPRateLimiter(window time.Duration, limit, maxKeys int) *ipRateLimiter {
	return &ipRateLimiter{window: window, limit: limit, maxKeys: maxKeys, entries: make(map[string]ipRateEntry)}
}

func (l *ipRateLimiter) Allow(ip string) bool {
	if l.limit <= 0 {
		return true
	}
	now := time.Now()
	l.mu.Lock()
	defer l.mu.Unlock()
	// Expired entries are also reset on lookup below, so a full sweep only needs
	// to run about once a second, or when the table is full and needs the room.
	if now.Sub(l.swept) >= time.Second || (l.maxKeys > 0 && len(l.entries) >= l.maxKeys) {
		for key, entry := range l.entries {
			if now.Sub(entry.started) >= l.window {
				delete(l.entries, key)
			}
		}
		l.swept = now
	}
	entry := l.entries[ip]
	if entry.started.IsZero() || now.Sub(entry.started) >= l.window {
		if entry.started.IsZero() && l.maxKeys > 0 && len(l.entries) >= l.maxKeys {
			return false
		}
		l.entries[ip] = ipRateEntry{started: now, count: 1}
		return true
	}
	if entry.count >= l.limit {
		return false
	}
	entry.count++
	l.entries[ip] = entry
	return true
}

func clientIP(r *http.Request) string {
	if config.TrustProxy {
		if forwarded := forwardedClientIP(r.Header.Get("X-Forwarded-For")); forwarded != "" {
			return forwarded
		}
	}
	host, _, err := net.SplitHostPort(r.RemoteAddr)
	if err == nil {
		return host
	}
	return r.RemoteAddr
}

// forwardedClientIP returns the address our own proxy says the request came
// from, or "" when the header cannot be trusted.
//
// The list is append-only as a request passes through proxies, so the *last*
// entry is the one written by the proxy directly in front of us, and every
// entry before it was supplied by the client and may be anything at all. The
// first entry is what an attacker writes to look like somebody else, and
// trusting it made the per-IP limits evadeable by setting a header.
//
// The nearest entry has to parse as an address. If it does not, the header is
// malformed and the caller falls back to the socket address rather than
// guessing which of several unverified values was meant.
func forwardedClientIP(header string) string {
	parts := strings.Split(header, ",")
	for i := len(parts) - 1; i >= 0; i-- {
		candidate := strings.TrimSpace(parts[i])
		if candidate == "" {
			continue
		}
		if host, _, err := net.SplitHostPort(candidate); err == nil {
			candidate = host
		}
		if net.ParseIP(candidate) != nil {
			return candidate
		}
		return ""
	}
	return ""
}

func decodeJSONBody(w http.ResponseWriter, r *http.Request, dst interface{}) bool {
	r.Body = http.MaxBytesReader(w, r.Body, config.RequestMaxBytes)
	defer r.Body.Close()
	decoder := json.NewDecoder(r.Body)
	if err := decoder.Decode(dst); err != nil {
		var maxErr *http.MaxBytesError
		if errors.As(err, &maxErr) {
			jsonError(w, http.StatusRequestEntityTooLarge, "request_too_large", "Request body is too large.")
		} else {
			jsonError(w, http.StatusUnprocessableEntity, "invalid_json", "Malformed JSON body.")
		}
		return false
	}
	if err := decoder.Decode(&struct{}{}); err != io.EOF {
		jsonError(w, http.StatusUnprocessableEntity, "invalid_json", "Request body must contain one JSON object.")
		return false
	}
	return true
}

func jsonResponse(w http.ResponseWriter, status int, data interface{}) {
	w.Header().Set("Content-Type", "application/json")
	w.WriteHeader(status)
	_ = json.NewEncoder(w).Encode(data)
}

func jsonError(w http.ResponseWriter, status int, errCode, msg string) {
	jsonResponse(w, status, map[string]string{
		"error":   errCode,
		"message": msg,
	})
}

func parseBearerToken(r *http.Request) string {
	auth := r.Header.Get("Authorization")
	parts := strings.SplitN(auth, " ", 2)
	if len(parts) == 2 && strings.EqualFold(parts[0], "Bearer") {
		return strings.TrimSpace(parts[1])
	}
	return ""
}

// Browsers cannot set headers on a WebSocket handshake, so the web player
// offers its token as a subprotocol. The server acknowledges a version
// subprotocol and never echoes the token.
const (
	socketProtocol    = "sonora.v1"
	socketTokenPrefix = "sonora.token."
)

// parseSocketToken reads the party token from the Authorization header (the
// apps) or from an offered subprotocol (browsers).
func parseSocketToken(r *http.Request) string {
	if token := parseBearerToken(r); token != "" {
		return token
	}
	for _, protocol := range websocket.Subprotocols(r) {
		if strings.HasPrefix(protocol, socketTokenPrefix) {
			return strings.TrimPrefix(protocol, socketTokenPrefix)
		}
	}
	return ""
}

// REST Handlers

func handleRoot(w http.ResponseWriter, r *http.Request) {
	w.Header().Add("Vary", "Accept")
	listen := r.URL.Path == "/listen-together"
	if !listen && r.URL.Path != "/" {
		http.NotFound(w, r)
		return
	}
	// Keep the machine-readable root for API clients and uptime checks.
	if listen || strings.Contains(r.Header.Get("Accept"), "text/html") {
		w.Header().Set("Content-Type", "text/html; charset=utf-8")
		w.Header().Set("Cache-Control", "no-store")
		_, previewErr := fs.Stat(landingFiles, "assets/site/stan.mp3")
		origin := requestOrigin(r)
		_ = serverPage.Execute(w, struct {
			Parties, Members int
			Invalid          bool
			HasPreview       bool
			Listen           bool
			Canonical        string
			OGImage          string
		}{store.Len(), store.MemberCount(), r.URL.Query().Get("invalid") == "code", previewErr == nil, listen, origin+r.URL.Path, origin+"/assets/site/screen-player.jpg"})
		return
	}
	jsonResponse(w, http.StatusOK, map[string]interface{}{
		"service":  "sonora-listen-together",
		"members":  store.MemberCount(),
		"parties":  store.Len(),
		"serverMs": clock.NowMs(),
	})
}

func handleHealthz(w http.ResponseWriter, r *http.Request) {
	jsonResponse(w, http.StatusOK, map[string]interface{}{
		"ok":       true,
		"serverMs": clock.NowMs(),
	})
}

func handleReadyz(w http.ResponseWriter, r *http.Request) {
	ready := !draining.Load()
	status := http.StatusOK
	if !ready { status = http.StatusServiceUnavailable }
	w.Header().Set("Cache-Control", "no-store")
	jsonResponse(w, status, map[string]interface{}{"ok": ready, "parties": store.Len(), "members": store.MemberCount(), "serverMs": clock.NowMs()})
}

func acceptRoomTraffic(w http.ResponseWriter) bool {
	if !draining.Load() { return true }
	w.Header().Set("Retry-After", "15")
	jsonError(w, http.StatusServiceUnavailable, "server_restarting", "Sonora is restarting. Try again shortly.")
	return false
}

func handleApiHealth(w http.ResponseWriter, r *http.Request) {
	jsonResponse(w, http.StatusOK, map[string]string{
		"status":  "OK",
		"message": "Server is awake!",
	})
}

func handleTime(w http.ResponseWriter, r *http.Request) {
	jsonResponse(w, http.StatusOK, map[string]interface{}{
		"serverMs": clock.NowMs(),
	})
}

// handlePresence takes the open apps' heartbeat:
// {"id": "<install uuid>", "platform": "android"|"pc"|"browser", "open": true|false}.
func handlePresence(w http.ResponseWriter, r *http.Request) {
	if !presenceLimiter.Allow(clientIP(r)) {
		jsonError(w, http.StatusTooManyRequests, "rate_limited", "Too many presence pings from this address.")
		return
	}
	var body struct {
		ID       string `json:"id"`
		Platform string `json:"platform"`
		Open     *bool  `json:"open"`
	}
	if !decodeJSONBody(w, r, &body) {
		return
	}
	id, ok := presence.ParseID(body.ID)
	if !ok {
		jsonError(w, http.StatusUnprocessableEntity, "invalid_id", "id must be a UUID.")
		return
	}
	platform, ok := presence.ParsePlatform(body.Platform)
	if !ok {
		jsonError(w, http.StatusUnprocessableEntity, "invalid_platform", "platform must be android, pc or browser.")
		return
	}
	if body.Open == nil {
		jsonError(w, http.StatusUnprocessableEntity, "invalid_open", "open must be true or false.")
		return
	}
	// The native apps send no Origin; only the web player does, and only from a
	// named origin. Refusing every other browser stops any web page from making
	// its visitors post made-up installs from their addresses.
	origin := r.Header.Get("Origin")
	if (platform == presence.Browser) != (origin != "") || (origin != "" && !config.IsAllowedOrigin(origin)) {
		jsonError(w, http.StatusForbidden, "origin_not_allowed", "Presence is only accepted from the apps and the web player.")
		return
	}
	if *body.Open {
		presenceTracker.Ping(id, platform, clock.NowMs())
	} else {
		presenceTracker.Close(id)
	}
	jsonResponse(w, http.StatusOK, map[string]int{"intervalSec": config.PresenceIntervalSec})
}

// handleLiveStats is public on purpose: anyone, including a README badge or
// another site's script, may read how many apps are open.
func handleLiveStats(w http.ResponseWriter, r *http.Request) {
	w.Header().Set("Access-Control-Allow-Origin", "*")
	w.Header().Set("Cache-Control", "public, max-age=15")
	jsonResponse(w, http.StatusOK, presenceTracker.Counts())
}

// handleLiveBadge draws the README's "listening now" badge itself. Going
// through shields.io meant its 2-5 minute cache stacked on GitHub's camo
// proxy, so the README trailed the real count by minutes. no-cache here is
// what camo honours, so every README view gets the current number.
//
// The geometry copies shields' for-the-badge render byte for byte: a fixed
// 124.25px label, bold Verdana digits at 8.25px each, 12px padding a side.
func handleLiveBadge(w http.ResponseWriter, r *http.Request) {
	value := fmt.Sprint(presenceTracker.Counts().Online)
	valueWidth := 8.25*float64(len(value)) + 24
	width := 124.25 + valueWidth
	svg := fmt.Sprintf(`<svg xmlns="http://www.w3.org/2000/svg" width="%g" height="28" role="img" aria-label="LISTENING NOW: %s"><title>LISTENING NOW: %s</title><g shape-rendering="crispEdges"><rect width="124.25" height="28" fill="#0d1117"/><rect x="124.25" width="%g" height="28" fill="#fb4f67"/></g><g fill="#fff" text-anchor="middle" font-family="Verdana,Geneva,DejaVu Sans,sans-serif" text-rendering="geometricPrecision" font-size="100"><text transform="scale(.1)" x="621.25" y="175" textLength="1002.5">LISTENING NOW</text><text transform="scale(.1)" x="%g" y="175" textLength="%g" font-weight="bold">%s</text></g></svg>`,
		width, value, value, valueWidth, (124.25+valueWidth/2)*10, 82.5*float64(len(value)), value)
	w.Header().Set("Access-Control-Allow-Origin", "*")
	w.Header().Set("Content-Type", "image/svg+xml;charset=utf-8")
	w.Header().Set("Cache-Control", "no-cache, no-store, must-revalidate, max-age=0")
	w.WriteHeader(http.StatusOK)
	_, _ = w.Write([]byte(svg))
}

func handleCreateParty(w http.ResponseWriter, r *http.Request) {
	if !acceptRoomTraffic(w) { return }
	if roomMaintenance() {
		w.Header().Set("Retry-After", "60")
		jsonError(w,http.StatusServiceUnavailable,"maintenance","New online rooms are temporarily paused. Existing rooms can continue.")
		return
	}
	if !createLimiter.Allow(clientIP(r)) {
		w.Header().Set("Retry-After", "60")
		jsonError(w, http.StatusTooManyRequests, "create_rate_limited", "Room creation limit reached. Please try again shortly.")
		return
	}
	var req protocol.JoinRequest
	if !decodeJSONBody(w, r, &req) {
		return
	}
	if err := req.Validate(); err != nil {
		jsonError(w, http.StatusUnprocessableEntity, "validation_error", err.Error())
		return
	}

	maxMembers := config.MaxMembers
	if req.MaxMembers != nil { maxMembers = *req.MaxMembers }
	p, err := store.CreateWithLimits(config.MaxParties, maxMembers)
	if err != nil {
		if pe, ok := err.(*party.PartyError); ok {
			jsonError(w, pe.Status, pe.Code, pe.Message)
			return
		}
		jsonError(w, http.StatusInternalServerError, "server_error", "Failed to create party.")
		return
	}
	// This must be present in the creation response. Waiting for the first
	// WebSocket control can lose the setting before that socket is established.
	if req.AutoplayEnabled != nil {
		p.Playback.AutoplayEnabled = *req.AutoplayEnabled
	}

	p.Lock()
	// A brand-new party has no member for this device yet, so there is nothing
	// to authenticate against; the token is issued by this call.
	m, err := p.Join(req.UserId, req.DeviceId, req.DisplayName, req.AvatarUrl, "")
	if err != nil {
		p.Unlock()
		store.Drop(p.Code)
		if pe, ok := err.(*party.PartyError); ok {
			jsonError(w, pe.Status, pe.Code, pe.Message)
			return
		}
		jsonError(w, http.StatusInternalServerError, "server_error", err.Error())
		return
	}
	partyWire := p.ToWire()
	youWire := m.ToWire()
	token := m.Token
	code := p.Code
	p.Unlock()

	jsonResponse(w, http.StatusCreated, map[string]interface{}{
		"code":  code,
		"token": token,
		"you":   youWire,
		"party": partyWire,
	})
}

func handleJoinParty(w http.ResponseWriter, r *http.Request) {
	if !acceptRoomTraffic(w) { return }
	if !joinLimiter.Allow(clientIP(r)) {
		w.Header().Set("Retry-After", "60")
		jsonError(w, http.StatusTooManyRequests, "join_rate_limited", "Too many join attempts. Try again shortly.")
		return
	}
	code := r.PathValue("code")
	var req protocol.JoinRequest
	if !decodeJSONBody(w, r, &req) {
		return
	}
	if err := req.Validate(); err != nil {
		jsonError(w, http.StatusUnprocessableEntity, "validation_error", err.Error())
		return
	}

	p, err := store.Get(code)
	if err != nil {
		if pe, ok := err.(*party.PartyError); ok {
			jsonError(w, pe.Status, pe.Code, pe.Message)
			return
		}
		jsonError(w, http.StatusNotFound, "no_such_party", "No party with that code.")
		return
	}

	p.Lock()
	// The credential travels in the Authorization header rather than the body: it
	// is the token this membership was issued, and a device id alone no longer
	// reclaims it.
	m, err := p.Join(req.UserId, req.DeviceId, req.DisplayName, req.AvatarUrl, parseBearerToken(r))
	if err != nil {
		p.Unlock()
		if pe, ok := err.(*party.PartyError); ok {
			jsonError(w, pe.Status, pe.Code, pe.Message)
			return
		}
		jsonError(w, http.StatusInternalServerError, "server_error", err.Error())
		return
	}
	partyWire := p.ToWire()
	youWire := m.ToWire()
	token := m.Token
	pCode := p.Code
	p.Unlock()

	jsonResponse(w, http.StatusOK, map[string]interface{}{
		"code":  pCode,
		"token": token,
		"you":   youWire,
		"party": partyWire,
	})
}

// handlePreviewParty answers who is in a party, without a token and without
// joining it.
//
// Deliberately unauthenticated: the whole point is to let somebody who has been
// handed a code see who they would be joining before they commit a device slot
// to it. What it discloses — display names, avatars, how full the party is — is
// exactly what joining would disclose a second later, and anyone holding a code
// can join. What it does not disclose is what the party is playing, its queue,
// member or user ids, or anything that would let a caller act on the party.
//
// Public previews are read-only and rate-limited separately from joins.
func handlePreviewParty(w http.ResponseWriter, r *http.Request) {
	w.Header().Set("Cache-Control", "no-store")
	if !previewLimiter.Allow(clientIP(r)) {
		w.Header().Set("Retry-After", "60")
		jsonError(w, http.StatusTooManyRequests, "preview_rate_limited", "Too many invite previews. Try again shortly.")
		return
	}
	code := r.PathValue("code")
	p, err := store.Get(code)
	if err != nil {
		if pe, ok := err.(*party.PartyError); ok {
			jsonError(w, pe.Status, pe.Code, pe.Message)
			return
		}
		jsonError(w, http.StatusNotFound, "no_such_party", "No party with that code.")
		return
	}

	p.Lock()
	// Joined order, as the snapshot uses: the caller draws the first few faces
	// and counts the rest, so which faces those are must not change between two
	// reads of an unchanged party.
	ordered := make([]*party.Member, 0, len(p.Members))
	for _, m := range p.Members {
		ordered = append(ordered, m)
	}
	sort.Slice(ordered, func(i, j int) bool {
		return ordered[i].JoinedAtMs < ordered[j].JoinedAtMs
	})
	members := make([]map[string]interface{}, 0, len(ordered))
	hostName := ""
	for _, m := range ordered {
		members = append(members, map[string]interface{}{
			"displayName": m.DisplayName,
			"avatarUrl":   m.AvatarUrl,
			"isHost":      m.IsHost,
		})
		if m.IsHost {
			hostName = m.DisplayName
		}
	}
	preview := map[string]interface{}{
		"code":        p.Code,
		"hostName":    hostName,
		"memberCount": len(p.Members),
		"maxMembers":  p.MaxMembers,
		"isFull":      len(p.Members) >= p.MaxMembers,
		"members":     members,
	}
	p.Unlock()

	jsonResponse(w, http.StatusOK, preview)
}

func handleGetParty(w http.ResponseWriter, r *http.Request) {
	code := r.PathValue("code")
	token := parseBearerToken(r)
	if token == "" {
		jsonError(w, http.StatusUnauthorized, "unauthorized", "Missing bearer token.")
		return
	}

	p, err := store.Get(code)
	if err != nil {
		if pe, ok := err.(*party.PartyError); ok {
			jsonError(w, pe.Status, pe.Code, pe.Message)
			return
		}
		jsonError(w, http.StatusNotFound, "no_such_party", "No party with that code.")
		return
	}

	p.Lock()
	_, err = p.Authenticate(token)
	if err != nil {
		p.Unlock()
		if pe, ok := err.(*party.PartyError); ok {
			jsonError(w, pe.Status, pe.Code, pe.Message)
			return
		}
		jsonError(w, http.StatusUnauthorized, "unauthorized", "Bad token.")
		return
	}
	partyWire := p.ToWire()
	p.Unlock()

	jsonResponse(w, http.StatusOK, partyWire)
}

func handleLeaveParty(w http.ResponseWriter, r *http.Request) {
	code := r.PathValue("code")
	token := parseBearerToken(r)
	if token == "" {
		jsonError(w, http.StatusUnauthorized, "unauthorized", "Missing bearer token.")
		return
	}

	p, err := store.Get(code)
	if err != nil {
		if pe, ok := err.(*party.PartyError); ok {
			jsonError(w, pe.Status, pe.Code, pe.Message)
			return
		}
		jsonError(w, http.StatusNotFound, "no_such_party", "No party with that code.")
		return
	}

	p.Lock()
	member, err := p.Authenticate(token)
	if err != nil {
		p.Unlock()
		if pe, ok := err.(*party.PartyError); ok {
			jsonError(w, pe.Status, pe.Code, pe.Message)
			return
		}
		jsonError(w, http.StatusUnauthorized, "unauthorized", "Bad token.")
		return
	}

	memberId := member.MemberId
	p.Remove(memberId)
	broadcastSocial(p)

	// Notify room and drop leaving member socket
	hubInst.SendAndClose(p.Code, memberId, map[string]interface{}{
		"type":   protocol.FrameBye,
		"reason": "left",
	})
	hubInst.Broadcast(p.Code, membersFrame(p), memberId)
	p.Unlock()

	jsonResponse(w, http.StatusOK, map[string]bool{"ok": true})
}

// Web Invite Landing Handler

type invitePageData struct {
	Code              string
	SafeDeepLink      template.URL
	CurrentSongTitle  string
	CurrentSongArtist string
	MemberCount       int
	MaxMembers        int
	HostName          string
	IsFull            bool
	InviteURL         string
	StatusMessage     string
	IsActive          bool
}

var (
	inviteTemplate = template.Must(publicTemplate("invite.html").ParseFS(landingFiles, "assets/site/invite.html", "assets/site/site-chrome.html"))
	sonoraLogoETag = fmt.Sprintf(`"%x"`, sha256.Sum256(sonoraLogoPNG))
)

func requestOrigin(r *http.Request) string {
	if config.PublicOrigin != "" {
		return config.PublicOrigin
	}
	proto := "http"
	if r.TLS != nil {
		proto = "https"
	}
	if config.TrustProxy {
		if forwardedProto := r.Header.Get("X-Forwarded-Proto"); forwardedProto != "" {
			if forwarded := strings.TrimSpace(strings.Split(forwardedProto, ",")[0]); forwarded == "https" || forwarded == "http" {
				proto = forwarded
			}
		}
	}
	host := r.Host
	if parsed, err := url.Parse(proto + "://" + host); err != nil || parsed.Host == "" || parsed.User != nil || parsed.Path != "" || parsed.RawQuery != "" || parsed.Fragment != "" {
		host = "localhost"
	}
	return fmt.Sprintf("%s://%s", proto, host)
}

func handleSonoraLogo(w http.ResponseWriter, r *http.Request) {
	w.Header().Set("Content-Type", "image/png")
	w.Header().Set("ETag", sonoraLogoETag)
	w.Header().Set("Cache-Control", "public, max-age=86400")
	w.Header().Set("X-Content-Type-Options", "nosniff")
	http.ServeContent(w, r, "sonora-logo.png", time.Time{}, bytes.NewReader(sonoraLogoPNG))
}

func handleInviteLanding(w http.ResponseWriter, r *http.Request) {
	code := codes.Normalise(r.PathValue("code"))
	origin := requestOrigin(r)
	w.Header().Set("Cache-Control", "no-store")
	w.Header().Set("Content-Type", "text/html; charset=utf-8")

	if !previewLimiter.Allow(clientIP(r)) {
		w.Header().Set("Retry-After", "60")
		w.WriteHeader(http.StatusTooManyRequests)
		_ = inviteTemplate.Execute(w, invitePageData{StatusMessage: "Too many invite previews. Try again in a minute."})
		return
	}
	if draining.Load() {
		w.Header().Set("Retry-After", "15")
		w.WriteHeader(http.StatusServiceUnavailable)
		_ = inviteTemplate.Execute(w, invitePageData{StatusMessage: "Sonora is restarting. Try opening this invite again shortly."})
		return
	}
	if !codes.IsValid(code) {
		w.WriteHeader(http.StatusBadRequest)
		_ = inviteTemplate.Execute(w, invitePageData{
			Code:     "",
			IsActive: false,
		})
		return
	}

	p := store.Find(code)
	if p == nil {
		w.WriteHeader(http.StatusNotFound)
		_ = inviteTemplate.Execute(w, invitePageData{
			Code:     code,
			IsActive: false,
		})
		return
	}

	deepLink := fmt.Sprintf("sonora://party/%s?server=%s", url.PathEscape(code), url.QueryEscape(origin))

	currentSongTitle := ""
	currentSongArtist := ""
	p.Lock()
	if p.Playback != nil && p.Playback.Track != nil {
		currentSongTitle = p.Playback.Track.Title
		currentSongArtist = p.Playback.Track.Artist
	}
	memberCount := len(p.Members)
	maxMembers := p.MaxMembers
	hostName := ""
	if host := p.Host(); host != nil { hostName = host.DisplayName }
	p.Unlock()

	w.WriteHeader(http.StatusOK)
	_ = inviteTemplate.Execute(w, invitePageData{
		Code:              code,
		SafeDeepLink:      template.URL(deepLink),
		CurrentSongTitle:  currentSongTitle,
		CurrentSongArtist: currentSongArtist,
		MemberCount:       memberCount,
		MaxMembers:        maxMembers,
		HostName:          hostName,
		IsFull:            maxMembers > 0 && memberCount >= maxMembers,
		InviteURL:         origin + "/invite/" + url.PathEscape(code),
		IsActive:          true,
	})
}

// WebSocket Handler

func handleWebSocket(w http.ResponseWriter, r *http.Request) {
	if !acceptRoomTraffic(w) { return }
	code := r.PathValue("code")
	token := parseSocketToken(r)
	if token == "" {
		http.Error(w, "missing token", http.StatusUnauthorized)
		return
	}

	p, err := store.Get(code)
	if err != nil {
		http.Error(w, "no such party", http.StatusNotFound)
		return
	}

	p.Lock()
	member, err := p.Authenticate(token)
	if err != nil {
		p.Unlock()
		http.Error(w, "bad token", http.StatusUnauthorized)
		return
	}
	p.Unlock()

	conn, err := upgrader.Upgrade(w, r, nil)
	if err != nil {
		log.Printf("WebSocket upgrade failed: %v", err)
		return
	}
	if draining.Load() {
		_ = conn.WriteControl(websocket.CloseMessage,websocket.FormatCloseMessage(websocket.CloseServiceRestart,"Sonora is restarting"),time.Now().Add(time.Second))
		_ = conn.Close()
		return
	}
	conn.SetReadLimit(config.WebSocketMaxBytes)
	_ = conn.SetReadDeadline(time.Now().Add(time.Duration(config.ConnectionIdleMs) * time.Millisecond))

	p.Lock()
	// A member may have left or been removed while the socket upgraded.
	if current, authErr := p.Authenticate(token); authErr != nil || current != member {
		p.Unlock()
		_ = conn.Close()
		return
	}
	if r.Pattern == "GET /ws/parties/{code}/chat" {
		previous, epoch := member.ChatPublic, p.ChatEpoch
		if !p.RegisterKey(member, r.Header.Get("X-Sonora-Key")) {
			p.Unlock()
			_ = conn.Close()
			return
		}
		chat := hubInst.AttachChat(p.Code, member.MemberId, r.URL.Query().Get("generation"), conn, map[string]interface{}{
			"receipts": p.ReceiptsFor(member.MemberId), "receiptSupport": true,
			"type": "chatWelcome", "social": p.Social, "whispers": p.HistoryFor(member.MemberId),
			"keys": p.ChatKeys(), "epoch": p.ChatEpoch,
		})
		if chat == nil {
			member.ChatPublic, p.ChatEpoch = previous, epoch
		} else if epoch != p.ChatEpoch {
			broadcastSocial(p)
		}
		p.Unlock()
		if chat == nil {
			_ = conn.Close()
			return
		}
		defer chat.Close()
		defer hubInst.DetachChat(p.Code, member.MemberId, chat)
		serveChat(p, member, chat, conn)
		return
	}
	p.MarkConnected(member, true)
	// Queue the welcome before publishing the socket to room broadcasts.
	welcome := map[string]interface{}{
		"type":           protocol.FrameWelcome,
		"you":            member.ToWire(),
		"party":          p.ToWire(),
		"serverMs":       clock.NowMs(),
	}
	key := ""
	if r.URL.Query().Get("split") == "1" && r.URL.Query().Get("cipher") == "hpke1" {
		key = rand.Text()
		welcome["chatKey"] = key
		welcome["cipher"] = "hpke1"
	}
	sc := hubInst.AttachPlayback(p.Code, member.MemberId, conn, r.URL.Query().Get("compact") == "1", key, welcome)
	hubInst.Broadcast(p.Code, membersFrame(p), "")
	p.Unlock()

	defer func() {
		_ = sc.Close()
		p.Lock()
		if hubInst.Detach(p.Code, member.MemberId, sc) {
			p.MarkConnected(member, false)
			hubInst.Broadcast(p.Code, membersFrame(p), "")
		}
		p.Unlock()
	}()

	for {
		var raw map[string]interface{}
		if err := conn.ReadJSON(&raw); err != nil {
			break
		}
		_ = conn.SetReadDeadline(time.Now().Add(time.Duration(config.ConnectionIdleMs) * time.Millisecond))
		if kind, _ := raw["type"].(string); isSocial(kind) {
			continue
		}
		handleSocketFrame(p, member, sc, raw)
	}
}

func broadcastSocial(p *party.Party) {
	sendSocial(p, nil)
}

func sendSocial(p *party.Party, patch interface{}) {
	hubInst.BroadcastSocial(p.Code, map[string]interface{}{
		"type": "social", "social": p.Social, "keys": p.ChatKeys(), "epoch": p.ChatEpoch,
	}, patch, "")
}

func handleSocketFrame(p *party.Party, member *party.Member, sc *hub.SafeConn, frame map[string]interface{}) {
	kind, _ := frame["type"].(string)
	if kind == "" {
		return
	}

	p.Lock()
	defer p.Unlock()
	if p.Members[member.MemberId] != member || !hubInst.Current(p.Code, member.MemberId, sc) {
		return
	}
	if isSocial(kind) {
		if !p.SpendSocialBudget(member) {
			throttled.Add(1)
			if now := clock.NowMs(); now-member.SocialNoticeMs >= 1000 {
				member.SocialNoticeMs = now
				id, _ := frame["clientId"].(string)
				if len(id) > 64 {
					id = ""
				}
				_ = sc.WriteSocial(map[string]string{"type": "whisperRejected", "id": id})
			}
			return
		}
	} else if !p.SpendFrameBudget(member) {
		_ = sc.WriteJSON(map[string]interface{}{
			"type": protocol.FrameError, "error": "rate_limited", "message": "Too many messages at once.",
		})
		return
	}

	member.LastSeenMs = clock.NowMs()

	switch kind {
	case "directAck":
		sender, _ := frame["sender"].(string)
		id, _ := frame["id"].(string)
		if r, ok := p.ConfirmDirect(member.MemberId, sender, id); ok {
			hubInst.SendTo(p.Code, sender, map[string]interface{}{"type": "directReceipt", "receipt": r})
		}
	case "social":
		action, _ := frame["action"].(string)
		value, _ := frame["value"].(string)
		id := member.MemberId
		if value != "" && ((action == "presence" && p.Social.Presence[id] == value) ||
			(action == "ballot" && frame["pollId"] == p.Social.PollID && p.Social.Ballots[id] == value)) {
			return
		}
		before := p.Playback.QueueSeq
		if !p.SocialAction(member, frame) {
			_ = sc.WriteSocial(map[string]string{"type": "whisperRejected"})
			return
		}
		if before != p.Playback.QueueSeq {
			hubInst.Broadcast(p.Code, queueFrame(p), "")
			hubInst.Broadcast(p.Code, stateFrame(p), "")
		}
		switch action {
		case "presence", "vote", "ballot":
			patch := map[string]interface{}{"type": "socialPatch", "action": action, "by": id, "value": value}
			if action == "vote" {
				patch["enabled"] = p.Social.Votes[value][id]
			} else if action == "ballot" {
				patch["pollId"] = p.Social.PollID
			}
			sendSocial(p, patch)
		default:
			broadcastSocial(p)
		}
	case "whisper", "direct":
		clientID, _ := frame["clientId"].(string)
		if kind == "direct" {
			for _, r := range p.ReceiptsFor(member.MemberId) {
				if r.ClientID == clientID {
					_ = sc.WriteSocial(map[string]interface{}{"type": "directReceipt", "receipt": r})
					return
				}
			}
		}
		if clientID != "" && kind == "whisper" {
			for _, previous := range p.Whispers {
				if previous.By == member.MemberId && previous.ClientID == clientID {
					_ = sc.WriteSocial(previous)
					return
				}
			}
		}
		if event, ok := p.Whisper(member, frame, clock.NowMs()); ok {
			if kind == "direct" {
				if hubInst.SendTo(p.Code, event.Recipient, event) {
					p.RememberDirect(event)
					_ = sc.WriteSocial(event)
				} else {
					_ = sc.WriteSocial(map[string]string{"type": "whisperRejected", "id": clientID})
				}
				return
			}
			effect := ""
			if event.Kind == "typing" || (event.Kind == "reaction" && event.Target == "") {
				effect = event.Kind
			}
			hubInst.BroadcastSocial(p.Code, event, nil, effect)
			if p.Social.Pin != "" && event.Kind != "typing" && event.Kind != "reaction" && p.PruneSocial() {
				broadcastSocial(p)
			}
		} else {
			_ = sc.WriteSocial(map[string]string{"type": "whisperRejected", "id": clientID})
		}

	case protocol.FramePing:
		if rtt, ok := frame["rttMs"].(float64); ok {
			p.RecordRTT(member, rtt, clock.NowMs())
		}
		_ = sc.WriteJSON(map[string]interface{}{
			"type":     protocol.FramePong,
			"clientMs": frame["clientMs"],
			"serverMs": clock.NowMs(),
		})

	case protocol.FrameSync:
		_ = sc.WriteJSON(stateFrame(p))

	case protocol.FrameSyncQueue:
		_ = sc.WriteJSON(queueFrame(p))

	case protocol.FrameReport:
		observeReport(frame, p.Playback.IsPlaying)

	case protocol.FrameControl:
		p.RefreshPlaybackLead(clock.NowMs())
		if !p.SpendControlBudget(member) {
			_ = sc.WriteJSON(map[string]interface{}{
				"type":    protocol.FrameError,
				"error":   "rate_limited",
				"message": "Too many controls at once.",
			})
			return
		}

		trackBefore := p.Playback.Track
		queueBefore := p.Playback.QueueSeq
		action, _ := frame["action"].(string)
		success, errCode, errMsg := applyControl(p, member, action, frame)
		if success {
			p.Touch()
			if queueBefore != p.Playback.QueueSeq || trackBefore != p.Playback.Track || action == protocol.ActionKick {
				changed := p.PruneSocial() || action == protocol.ActionKick
				if trackBefore != p.Playback.Track && p.Social.Question != "" {
					p.Social.Question = ""
					p.Social.Options = nil
					p.Social.Ballots = nil
					changed = true
				}
				if changed {
					broadcastSocial(p)
				}
			}
			// If queue changed, broadcast queue first
			if p.Playback.QueueSeq != queueBefore {
				hubInst.Broadcast(p.Code, queueFrame(p), "")
			}
			hubInst.Broadcast(p.Code, stateFrame(p), "")
			if action == protocol.ActionKick ||
				action == protocol.ActionSetMaxMembers ||
				action == protocol.ActionSetHostOnlyControl {
				hubInst.Broadcast(p.Code, membersFrame(p), "")
			}
			hubInst.Broadcast(p.Code, activityFrame(member, action, frame), "")
		} else if errCode != "" {
			_ = sc.WriteJSON(map[string]interface{}{
				"type":    protocol.FrameError,
				"error":   errCode,
				"message": errMsg,
			})
		}
	}
}

func applyControl(p *party.Party, member *party.Member, action string, frame map[string]interface{}) (bool, string, string) {
	// Enforced here rather than left to the clients. An app that hides its own
	// next button is a courtesy; this is what actually stops a listener's
	// device — a stale build, a backgrounded one still echoing an old intent,
	// or something else entirely — from moving the music for everybody.
	if protocol.ControlActions[action] && !p.MayControl(member) {
		return false, "host_only", "Only the host can control the music in this party."
	}

	var posPtr *int64
	if pos, ok := frame["positionMs"].(float64); ok {
		pVal := int64(pos)
		posPtr = &pVal
	}

	switch action {
	case protocol.ActionPlay:
		p.Playback.Play(&member.MemberId, posPtr)
		return true, "", ""

	case protocol.ActionPause:
		p.Playback.Pause(&member.MemberId, posPtr)
		return true, "", ""

	case protocol.ActionSeek:
		if posPtr == nil {
			return false, "missing_position", "seek requires positionMs"
		}
		p.Playback.Seek(&member.MemberId, *posPtr)
		return true, "", ""

	case protocol.ActionSetTrack:
		trackMap, _ := frame["track"].(map[string]interface{})
		t := party.TrackFromWire(trackMap)
		if t == nil {
			return false, "invalid_track", "Track must include videoId"
		}
		pos := int64(0)
		if posPtr != nil {
			pos = *posPtr
		}
		isPlaying := true
		if pVal, ok := frame["isPlaying"].(bool); ok {
			isPlaying = pVal
		}
		var qIndexPtr *int
		if qIndex, ok := frame["queueIndex"].(float64); ok {
			qi := int(qIndex)
			qIndexPtr = &qi
		}
		p.Playback.SetTrack(&member.MemberId, t, pos, isPlaying, qIndexPtr, &member.DisplayName)
		return true, "", ""

	case protocol.ActionSetQueue:
		itemsRaw, _ := frame["queue"].([]interface{})
		var tracks []*party.Track
		for _, item := range itemsRaw {
			if m, ok := item.(map[string]interface{}); ok {
				if tr := party.TrackFromWire(m); tr != nil {
					tracks = append(tracks, tr)
				}
			}
		}
		qIdx := -1
		if idxNum, ok := frame["queueIndex"].(float64); ok {
			qIdx = int(idxNum)
		}
		p.Playback.SetQueue(&member.MemberId, tracks, qIdx)
		return true, "", ""

	case protocol.ActionQueueAdd:
		var tracksToAdd []*party.Track
		if singleMap, ok := frame["track"].(map[string]interface{}); ok {
			if tr := party.TrackFromWire(singleMap); tr != nil {
				tracksToAdd = append(tracksToAdd, tr)
			}
		} else if itemsRaw, ok := frame["tracks"].([]interface{}); ok {
			for _, item := range itemsRaw {
				if m, ok := item.(map[string]interface{}); ok {
					if tr := party.TrackFromWire(m); tr != nil {
						tracksToAdd = append(tracksToAdd, tr)
					}
				}
			}
		}
		playNext, _ := frame["playNext"].(bool)
		for _, track := range tracksToAdd {
			if !track.FromAutoplay {
				track.AddedByName = member.DisplayName
			}
		}
		ok, reason := p.Playback.AddUpcoming(&member.MemberId, tracksToAdd, playNext)
		if !ok {
			if reason == "queue_full" {
				return false, "queue_full", fmt.Sprintf("Queue is full (maximum %d upcoming songs).", config.MaxUpcomingQueue)
			}
			return false, reason, "Could not add track to queue."
		}
		return true, "", ""

	case protocol.ActionQueueRemove:
		vid, _ := frame["videoId"].(string)
		if vid == "" {
			if idxNum, ok := frame["index"].(float64); ok {
				idx := int(idxNum)
				if idx >= 0 && idx < len(p.Playback.Queue) {
					vid = p.Playback.Queue[idx].VideoId
				}
			}
		}
		if vid == "" {
			return false, "missing_track", "queueRemove requires videoId or index"
		}
		if !p.Playback.RemoveUpcoming(&member.MemberId, vid) {
			return false, "not_found", "Track is not in the upcoming queue"
		}
		return true, "", ""

	case protocol.ActionQueueClear:
		if !p.Playback.ClearUpcoming(&member.MemberId) {
			return false, "no_upcoming", "No upcoming tracks to clear"
		}
		return true, "", ""

	case protocol.ActionQueueMove:
		fromNum, okFrom := frame["fromIndex"].(float64)
		toNum, okTo := frame["toIndex"].(float64)
		if !okFrom || !okTo {
			return false, "missing_indices", "queueMove requires fromIndex and toIndex"
		}
		var videoId string
		if v, ok := frame["videoId"].(string); ok {
			videoId = v
		}
		if !p.Playback.MoveUpcoming(&member.MemberId, int(fromNum), int(toNum), videoId) {
			return false, "invalid_move", "Invalid queue move indices"
		}
		return true, "", ""

	case protocol.ActionNext:
		if !p.Playback.Step(&member.MemberId, 1, &member.DisplayName) {
			return false, "end_of_queue", "Already at the end of the queue."
		}
		return true, "", ""

	case protocol.ActionPrevious:
		if !p.Playback.Step(&member.MemberId, -1, &member.DisplayName) {
			return false, "start_of_queue", "Already at the beginning of the queue."
		}
		return true, "", ""

	case protocol.ActionSetMaxMembers:
		value, ok := frame["maxMembers"].(float64)
		if !ok { return false, "invalid_capacity", "Choose a party size between 2 and 10." }
		if err := p.SetMaxMembers(member, int(value)); err != nil {
			pe := err.(*party.PartyError)
			return false, pe.Code, pe.Message
		}
		return true, "", ""

	case protocol.ActionSetAutoplay:
		enabled, ok := frame["enabled"].(bool)
		if !ok {
			return false, "invalid_autoplay", "AutoPlay must be enabled or disabled."
		}
		p.Playback.SetAutoplay(&member.MemberId, enabled)
		return true, "", ""

	case protocol.ActionSetHostOnlyControl:
		enabled, ok := frame["enabled"].(bool)
		if !ok {
			return false, "invalid_control_policy", "Host-only control must be enabled or disabled."
		}
		if err := p.SetHostOnlyControl(member, enabled); err != nil {
			pe := err.(*party.PartyError)
			return false, pe.Code, pe.Message
		}
		return true, "", ""

	case protocol.ActionKick:
		targetID, _ := frame["memberId"].(string)
		if !member.IsHost { return false, "host_only", "Only the host can remove listeners." }
		if targetID == "" || targetID == member.MemberId { return false, "invalid_member", "Choose another listener to remove." }
		if p.Remove(targetID) == nil { return false, "not_found", "That listener is no longer in this party." }
		hubInst.SendAndClose(p.Code, targetID, map[string]interface{}{
			"type":    protocol.FrameBye,
			"reason":  "kicked",
			"message": "The host removed you from this party.",
		})
		return true, "", ""

	default:
		return false, "unknown_action", fmt.Sprintf("Unknown control action '%s'", action)
	}
}

// Frame builders

func stateFrame(p *party.Party) map[string]interface{} {
	return map[string]interface{}{
		"type":     protocol.FrameState,
		"playback": p.Playback.ToWire(clock.NowMs()),
		"serverMs": clock.NowMs(),
	}
}

func activityFrame(member *party.Member, action string, frame map[string]interface{}) map[string]interface{} {
	detail := action
	trackTitle := func(raw interface{}) string {
		track, _ := raw.(map[string]interface{})
		title, _ := track["title"].(string)
		return title
	}
	switch action {
	case protocol.ActionSetTrack:
		if title := trackTitle(frame["track"]); title != "" { detail = "Changed the song to \"" + title + "\"" }
	case protocol.ActionQueueAdd:
		if tracks, ok := frame["tracks"].([]interface{}); ok && len(tracks) > 0 {
			title := trackTitle(tracks[0])
			if title != "" {
				if len(tracks) == 1 { detail = "Added \"" + title + "\" to the queue" } else { detail = fmt.Sprintf("Added \"%s\" and %d more to the queue", title, len(tracks)-1) }
			}
		}
	case protocol.ActionSetQueue:
		if tracks, ok := frame["queue"].([]interface{}); ok { detail = fmt.Sprintf("Replaced the queue with %d tracks", len(tracks)) }
	case protocol.ActionQueueRemove: detail = "Removed a track from the queue"
	case protocol.ActionQueueClear: detail = "Cleared upcoming tracks"
	case protocol.ActionQueueMove: detail = "Reordered the upcoming queue"
	case protocol.ActionNext: detail = "Skipped to the next song"
	case protocol.ActionPrevious: detail = "Went back to the previous song"
	case protocol.ActionPlay: detail = "Started playback"
	case protocol.ActionPause: detail = "Paused playback"
	case protocol.ActionSeek: detail = "Changed the playback position"
	case protocol.ActionKick: detail = "Removed a listener from the party"
	case protocol.ActionSetMaxMembers: detail = "Changed the party size"
	case protocol.ActionSetAutoplay: detail = "Changed AutoPlay"
	}
	return map[string]interface{}{"type": protocol.FrameActivity, "action": action, "by": member.DisplayName, "detail": detail, "atMs": clock.NowMs()}
}

func queueFrame(p *party.Party) map[string]interface{} {
	return map[string]interface{}{
		"type":     protocol.FrameQueue,
		"queue":    p.Playback.QueueToWire(),
		"serverMs": clock.NowMs(),
	}
}

func membersFrame(p *party.Party) map[string]interface{} {
	membersList := make([]map[string]interface{}, 0, len(p.Members))
	for _, m := range p.Members {
		membersList = append(membersList, m.ToWire())
	}
	return map[string]interface{}{
		"type":            protocol.FrameMembers,
		"members":         membersList,
		"maxMembers":      p.MaxMembers,
		"hostOnlyControl": p.HostOnlyControl,
		"serverMs":        clock.NowMs(),
	}
}

// Background Heartbeat Ticker

// startPresenceSweeper refreshes the live counts. A pass over 10k installs is
// well under a millisecond, and stats reads never wait on it.
func startPresenceSweeper() {
	ticker := time.NewTicker(15 * time.Second)
	defer ticker.Stop()
	for range ticker.C {
		presenceTracker.Sweep(clock.NowMs())
	}
}

func startHeartbeatTicker() {
	interval := time.Duration(config.StateHeartbeatMs) * time.Millisecond
	if interval < 1*time.Second {
		interval = 1 * time.Second
	}
	runHeartbeatPasses(interval, 0, heartbeatPass)
}

// runHeartbeatPasses drives [pass] from a ticker. Passes are strictly
// sequential: one that is waiting on a stalled socket still has to return before
// the next starts, so slow parties cannot make heartbeat passes pile up. A
// [limit] above zero runs that many passes and returns, which is how the
// scheduling is tested without waiting for the production interval.
func runHeartbeatPasses(interval time.Duration, limit int, pass func()) {
	ticker := time.NewTicker(interval)
	defer ticker.Stop()
	for {
		<-ticker.C
		pass()
		if limit > 0 {
			limit--
			if limit == 0 {
				return
			}
		}
	}
}

// heartbeatFanOut writes one party's heartbeat per goroutine, because a single
// broadcast waits for every target write and each of those is capped by the
// socket write deadline: sequentially, one client that stopped reading would hold
// the heartbeat of every party after it [SEC-13].
//
// A panic in one party's write is contained rather than fatal, since it now runs
// on a goroutine of its own.
func heartbeatFanOut(codes []string, beat func(code string)) {
	var wg sync.WaitGroup
	for _, code := range codes {
		wg.Add(1)
		go func(c string) {
			defer wg.Done()
			defer func() {
				if r := recover(); r != nil {
					log.Printf("heartbeat for party %s panicked: %v", c, r)
				}
			}()
			beat(c)
		}(code)
	}
	wg.Wait()
}

func heartbeatPass() {
	now := clock.NowMs()
	codes := make([]string, 0, 8)
	parties := make(map[string]*party.Party, 8)
	for _, p := range store.All() {
		if len(hubInst.MembersOnline(p.Code)) == 0 {
			continue
		}
		parties[p.Code] = p
		codes = append(codes, p.Code)
	}
	heartbeatFanOut(codes, func(code string) {
		p := parties[code]
		p.Lock()
		defer p.Unlock()
		hubInst.Broadcast(code, stateFrame(p), "")
	})

	changed := store.Sweep(now)
	for _, p := range changed {
		p.Lock()
		mf := membersFrame(p)
		broadcastSocial(p)
		p.Unlock()
		hubInst.Broadcast(p.Code, mf, "")
	}

	activeCodes := hubInst.ActiveCodes()
	liveParties := store.All()
	liveMap := make(map[string]bool)
	for _, lp := range liveParties {
		liveMap[lp.Code] = true
	}
	for _, code := range activeCodes {
		if !liveMap[code] {
			hubInst.DropParty(code)
		}
	}
}

