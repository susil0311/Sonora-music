package main

import (
	_ "embed"
	"encoding/json"
	"errors"
	"fmt"
	"html"
	"html/template"
	"io"
	"io/fs"
	"log"
	"net"
	"net/http"
	"net/url"
	"sort"
	"strings"
	"sync"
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

var serverPage = template.Must(template.New("server").Parse(serverPageHTML))

var (
	store    = party.NewPartyStore()
	hubInst  = hub.NewHub()
	createLimiter = newIPRateLimiter(time.Minute, config.CreateRatePerMinute, config.RateLimitMaxEntries)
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
	go startHeartbeatTicker()
	go startPresenceSweeper()

	mux := http.NewServeMux()

	// REST endpoints
	registerLanding(mux)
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
	if err := server.ListenAndServe(); err != nil {
		log.Fatalf("Server stopped: %v", err)
	}
}

func corsMiddleware(next http.Handler) http.Handler {
	return http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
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
	if r.URL.Path != "/" {
		http.NotFound(w, r)
		return
	}
	// Keep the machine-readable root for API clients and uptime checks.
	if strings.Contains(r.Header.Get("Accept"), "text/html") {
		w.Header().Set("Content-Type", "text/html; charset=utf-8")
		w.Header().Set("Cache-Control", "no-store")
		_, previewErr := fs.Stat(landingFiles, "assets/site/stan.mp3")
		_ = serverPage.Execute(w, struct {
			Parties, Members int
			Invalid          bool
			HasPreview       bool
		}{store.Len(), store.MemberCount(), r.URL.Query().Get("invalid") == "code", previewErr == nil})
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
	if !createLimiter.Allow(clientIP(r)) {
		jsonError(w, http.StatusTooManyRequests, "create_rate_limited", "You can create up to two parties per minute. Please try again shortly.")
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

	maxMembers := 5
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
// Not rate-limited beyond the service-wide limits: it takes no locks it does
// not release, allocates a short slice, and creates nothing.
func handlePreviewParty(w http.ResponseWriter, r *http.Request) {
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
	DeepLink          string
	IntentURI         template.URL
	SafeDeepLink      template.URL
	ServerOrigin      string
	CurrentSongTitle  string
	CurrentSongArtist string
	MemberCount       int
	IsActive          bool
}

var inviteTemplate = template.Must(template.New("invite").Parse(`<!DOCTYPE html>
<html lang="en">
<head>
    <meta charset="UTF-8">
    <meta name="viewport" content="width=device-width, initial-scale=1.0">
    <meta name="theme-color" content="#000000">
    <link rel="icon" type="image/png" href="/assets/sonora-logo.png">
    <title>Join a Sonora Jam - {{.Code}}</title>
    <style>
        *, *::before, *::after { box-sizing: border-box; margin: 0; padding: 0; }
        :root {
            --bg: #000000;
            --card-bg: rgba(12, 12, 14, 0.92);
            --card-border: rgba(255, 255, 255, 0.10);
            --inner-bg: rgba(255, 255, 255, 0.035);
            --inner-border: rgba(255, 255, 255, 0.08);
            --text: #ffffff;
            --muted: #8e8e93;
            --pill-bg: rgba(255, 255, 255, 0.06);
            --pill-border: rgba(255, 255, 255, 0.15);
        }
        html, body {
            min-height: 100%;
            background-color: var(--bg);
            color: var(--text);
            font-family: -apple-system, BlinkMacSystemFont, "Inter", "Segoe UI", Roboto, Helvetica, Arial, sans-serif;
            -webkit-font-smoothing: antialiased;
        }
        body {
            position: relative;
            min-height: 100vh;
            min-height: 100dvh;
            display: flex;
            flex-direction: column;
            background-image:
                linear-gradient(to right, rgba(255, 255, 255, 0.04) 1px, transparent 1px),
                linear-gradient(to bottom, rgba(255, 255, 255, 0.04) 1px, transparent 1px);
            background-size: 56px 56px;
            background-position: center top;
        }
        body::before {
            content: "";
            position: fixed;
            inset: 0;
            pointer-events: none;
            background: radial-gradient(circle at 50% 42%, rgba(255, 255, 255, 0.035) 0%, rgba(0, 0, 0, 0.45) 55%, rgba(0, 0, 0, 0.94) 100%);
        }
        .page {
            position: relative;
            z-index: 1;
            flex: 1;
            width: 100%;
            max-width: 1120px;
            margin: 0 auto;
            padding: 24px 20px 32px;
            display: flex;
            flex-direction: column;
        }
        .topbar {
            display: flex;
            align-items: center;
        }
        .brand {
            display: inline-flex;
            align-items: center;
            gap: 10px;
            color: var(--text);
            font-size: 18px;
            font-weight: 700;
            letter-spacing: -0.02em;
            text-decoration: none;
        }
        .brand img {
            width: 24px;
            height: 24px;
            display: block;
            flex-shrink: 0;
            object-fit: contain;
        }
        .center {
            flex: 1;
            display: flex;
            flex-direction: column;
            align-items: center;
            justify-content: center;
            padding: 36px 0 24px;
            text-align: center;
        }
        .icon-tile {
            width: 52px;
            height: 52px;
            border-radius: 14px;
            background: rgba(255, 255, 255, 0.03);
            border: 1px solid rgba(255, 255, 255, 0.12);
            display: grid;
            place-items: center;
            margin-bottom: 24px;
            box-shadow: 0 8px 24px rgba(0, 0, 0, 0.45);
        }
        .icon-tile svg {
            width: 22px;
            height: 22px;
            color: #e4e4e7;
        }
        .eyebrow {
            font-size: 11px;
            font-weight: 600;
            letter-spacing: 0.22em;
            text-transform: uppercase;
            color: var(--muted);
            margin-bottom: 14px;
        }
        h1 {
            max-width: 440px;
            font-size: clamp(29px, 5vw, 38px);
            font-weight: 700;
            line-height: 1.12;
            letter-spacing: -0.03em;
            color: var(--text);
            margin-bottom: 12px;
        }
        .subtitle {
            max-width: 410px;
            font-size: 14.5px;
            line-height: 1.5;
            color: var(--muted);
            margin-bottom: 32px;
        }
        .card {
            width: 100%;
            max-width: 440px;
            background: var(--card-bg);
            border: 1px solid var(--card-border);
            border-radius: 24px;
            padding: 18px;
            box-shadow: 0 24px 60px rgba(0, 0, 0, 0.65);
        }
        .code-box {
            display: flex;
            align-items: center;
            justify-content: space-between;
            gap: 12px;
            background: var(--inner-bg);
            border: 1px solid var(--inner-border);
            border-radius: 16px;
            padding: 16px 18px;
            text-align: left;
        }
        .code-meta {
            min-width: 0;
        }
        .code-label {
            font-size: 10.5px;
            font-weight: 600;
            letter-spacing: 0.16em;
            text-transform: uppercase;
            color: var(--muted);
            margin-bottom: 6px;
        }
        .code-val {
            font-family: ui-monospace, SFMono-Regular, Menlo, Monaco, Consolas, monospace;
            font-size: clamp(20px, 4.5vw, 24px);
            font-weight: 700;
            letter-spacing: 0.28em;
            color: var(--text);
            line-height: 1.2;
            white-space: nowrap;
        }
        .code-val.inactive {
            color: var(--muted);
        }
        .copy-btn {
            display: inline-flex;
            align-items: center;
            justify-content: center;
            gap: 7px;
            padding: 9px 14px;
            border-radius: 9999px;
            background: var(--pill-bg);
            border: 1px solid var(--pill-border);
            color: var(--text);
            font-family: inherit;
            font-size: 13px;
            font-weight: 600;
            cursor: pointer;
            white-space: nowrap;
            flex-shrink: 0;
            transition: background-color 0.15s ease, transform 0.12s ease;
        }
        .copy-btn:hover {
            background: rgba(255, 255, 255, 0.11);
        }
        .copy-btn:active {
            transform: scale(0.97);
        }
        .copy-btn svg {
            width: 15px;
            height: 15px;
            flex-shrink: 0;
        }
        .status-note {
            margin: 18px 4px 14px;
            font-size: 13px;
            line-height: 1.45;
            color: var(--muted);
            text-align: center;
        }
        .btn-primary {
            display: flex;
            align-items: center;
            justify-content: center;
            gap: 8px;
            width: 100%;
            min-height: 48px;
            padding: 12px 22px;
            border-radius: 9999px;
            background: #ffffff;
            color: #000000;
            font-size: 14.5px;
            font-weight: 600;
            text-decoration: none;
            border: none;
            cursor: pointer;
            transition: opacity 0.15s ease, transform 0.12s ease;
        }
        .btn-primary:hover {
            opacity: 0.92;
        }
        .btn-primary:active {
            transform: scale(0.985);
        }
        .btn-primary svg {
            width: 16px;
            height: 16px;
            flex-shrink: 0;
        }
        .secondary-link {
            display: inline-block;
            margin-top: 12px;
            font-size: 12.5px;
            color: var(--muted);
            text-decoration: none;
        }
        .secondary-link:hover {
            color: var(--text);
            text-decoration: underline;
        }
        .copy-btn:focus-visible,
        .btn-primary:focus-visible,
        .secondary-link:focus-visible {
            outline: 2px solid rgba(255, 255, 255, 0.75);
            outline-offset: 2px;
        }
        @media (max-width: 480px) {
            .page { padding: 18px 16px 24px; }
            .center { padding: 24px 0 16px; }
            .card { padding: 16px; border-radius: 22px; }
            .code-box { padding: 14px 15px; }
        }
        @media (prefers-reduced-motion: reduce) {
            .copy-btn, .btn-primary { transition: none; }
        }
    </style>
</head>
<body>
    <div class="page">
        <header class="topbar">
            <a class="brand" href="/" aria-label="Sonora home">
                <img src="/assets/sonora-logo.png" alt="" width="24" height="24">
                <span>Sonora</span>
            </a>
        </header>

        <main class="center">
            <div class="icon-tile" aria-hidden="true">
                <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round">
                    <path d="M9 18V5l10-2v11"/>
                    <circle cx="6.5" cy="18" r="2.5"/>
                    <circle cx="16.5" cy="14" r="2.5"/>
                </svg>
            </div>

            {{if .IsActive}}
                <p class="eyebrow">Sonora Jam Invite</p>
                <h1>You’re invited to listen together.</h1>
                <p class="subtitle">Open Sonora and enter this invite code to join the Jam.</p>

                <section class="card" aria-label="Jam invite">
                    <div class="code-box">
                        <div class="code-meta">
                            <div class="code-label">Invite Code</div>
                            <div class="code-val" id="inviteCode">{{.Code}}</div>
                        </div>
                        <button type="button" id="copyBtn" class="copy-btn" aria-label="Copy invite code">
                            <svg id="copyIcon" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.9" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">
                                <rect x="9" y="9" width="13" height="13" rx="2"/>
                                <path d="M5 15H4a2 2 0 0 1-2-2V4a2 2 0 0 1 2-2h9a2 2 0 0 1 2 2v1"/>
                            </svg>
                            <span id="copyLabel">Copy Code</span>
                        </button>
                    </div>

                    <p id="statusNote" class="status-note" aria-live="polite">Opening Sonora…</p>

                    <a id="joinBtn" href="{{.IntentURI}}" class="btn-primary">
                        <span>Open in Sonora</span>
                    </a>
                    <a id="fallbackOpen" href="{{.SafeDeepLink}}" class="secondary-link" style="display: none;">Open in Sonora</a>
                </section>

                <script>
                    (function () {
                        var code = {{.Code}};
                        var intentUri = {{.IntentURI}};
                        var deepLink = {{.SafeDeepLink}};
                        var installUrl = "https://github.com/susil0311/Sonora-music/releases/latest";
                        var isAndroid = /Android/i.test(navigator.userAgent);

                        var copyBtn = document.getElementById("copyBtn");
                        var copyLabel = document.getElementById("copyLabel");
                        var copyIcon = document.getElementById("copyIcon");
                        var statusNote = document.getElementById("statusNote");
                        var joinBtn = document.getElementById("joinBtn");
                        var fallbackOpen = document.getElementById("fallbackOpen");

                        var copySvg = '<rect x="9" y="9" width="13" height="13" rx="2"/><path d="M5 15H4a2 2 0 0 1-2-2V4a2 2 0 0 1 2-2h9a2 2 0 0 1 2 2v1"/>';
                        var checkSvg = '<polyline points="20 6 9 17 4 12"/>';
                        var extSvg = '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="M18 13v6a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2V8a2 2 0 0 1 2-2h6"/><polyline points="15 3 21 3 21 9"/><line x1="10" y1="14" x2="21" y2="3"/></svg>';

                        function copyCode() {
                            if (navigator.clipboard && navigator.clipboard.writeText) {
                                navigator.clipboard.writeText(code).then(showCopied, fallbackCopy);
                            } else {
                                fallbackCopy();
                            }
                        }

                        function fallbackCopy() {
                            var ta = document.createElement("textarea");
                            ta.value = code;
                            ta.setAttribute("readonly", "");
                            ta.style.position = "fixed";
                            ta.style.opacity = "0";
                            document.body.appendChild(ta);
                            ta.select();
                            try { document.execCommand("copy"); showCopied(); } catch (e) {}
                            document.body.removeChild(ta);
                        }

                        var copyTimer = null;
                        function showCopied() {
                            copyLabel.textContent = "Copied";
                            copyIcon.innerHTML = checkSvg;
                            clearTimeout(copyTimer);
                            copyTimer = setTimeout(function () {
                                copyLabel.textContent = "Copy Code";
                                copyIcon.innerHTML = copySvg;
                            }, 1800);
                        }

                        if (copyBtn) copyBtn.addEventListener("click", copyCode);

                        function showInstallState() {
                            statusNote.textContent = "Looks like Sonora is not installed on your device.";
                            joinBtn.href = installUrl;
                            joinBtn.target = "_blank";
                            joinBtn.rel = "noopener";
                            joinBtn.innerHTML = "<span>Install Sonora</span>" + extSvg;
                            if (fallbackOpen) fallbackOpen.style.display = "inline-block";
                        }

                        if (!isAndroid) {
                            showInstallState();
                        } else {
                            setTimeout(function () {
                                window.location.href = intentUri;
                            }, 120);
                            setTimeout(function () {
                                if (!document.hidden) showInstallState();
                            }, 1600);
                        }
                    })();
                </script>
            {{else}}
                <p class="eyebrow">Party Inactive</p>
                <h1>This invite is no longer active.</h1>
                <p class="subtitle">This party code has expired or does not exist on this server.</p>

                <section class="card" aria-label="Inactive party">
                    <div class="code-box">
                        <div class="code-meta">
                            <div class="code-label">Invite Code</div>
                            <div class="code-val inactive">{{.Code}}</div>
                        </div>
                    </div>

                    <p class="status-note">Ask the host for a new invite link to join the Jam.</p>

                    <a href="https://github.com/susil0311/Sonora-music/releases/latest" target="_blank" rel="noopener" class="btn-primary">
                        <span>Install Sonora</span>
                        <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">
                            <path d="M18 13v6a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2V8a2 2 0 0 1 2-2h6"/>
                            <polyline points="15 3 21 3 21 9"/>
                            <line x1="10" y1="14" x2="21" y2="3"/>
                        </svg>
                    </a>
                </section>
            {{end}}
        </main>
    </div>
</body>
</html>`))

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
			proto = strings.TrimSpace(strings.Split(forwardedProto, ",")[0])
		}
	}
	host := r.Host
	if host == "" {
		host = "localhost"
	}
	return fmt.Sprintf("%s://%s", proto, host)
}

func handleSonoraLogo(w http.ResponseWriter, r *http.Request) {
	w.Header().Set("Content-Type", "image/png")
	w.Header().Set("Cache-Control", "public, max-age=86400")
	w.WriteHeader(http.StatusOK)
	_, _ = w.Write(sonoraLogoPNG)
}

func handleInviteLanding(w http.ResponseWriter, r *http.Request) {
	code := codes.Normalise(r.PathValue("code"))
	origin := requestOrigin(r)
	w.Header().Set("Content-Type", "text/html; charset=utf-8")

	if len(code) != codes.CodeLength {
		w.WriteHeader(http.StatusBadRequest)
		_ = inviteTemplate.Execute(w, invitePageData{
			Code:     html.EscapeString(r.PathValue("code")),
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
	intentURI := fmt.Sprintf("intent://party/%s?server=%s#Intent;scheme=sonora;end", url.PathEscape(code), url.QueryEscape(origin))

	currentSongTitle := ""
	currentSongArtist := ""
	p.Lock()
	if p.Playback != nil && p.Playback.Track != nil {
		currentSongTitle = p.Playback.Track.Title
		currentSongArtist = p.Playback.Track.Artist
	}
	memberCount := len(p.Members)
	p.Unlock()

	w.WriteHeader(http.StatusOK)
	_ = inviteTemplate.Execute(w, invitePageData{
		Code:              code,
		DeepLink:          deepLink,
		IntentURI:         template.URL(intentURI),
		SafeDeepLink:      template.URL(deepLink),
		ServerOrigin:      origin,
		CurrentSongTitle:  currentSongTitle,
		CurrentSongArtist: currentSongArtist,
		MemberCount:       memberCount,
		IsActive:          true,
	})
}

// WebSocket Handler

func handleWebSocket(w http.ResponseWriter, r *http.Request) {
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
	conn.SetReadLimit(config.WebSocketMaxBytes)
	_ = conn.SetReadDeadline(time.Now().Add(time.Duration(config.ConnectionIdleMs) * time.Millisecond))

	p.Lock()
	p.MarkConnected(member, true)
	// Queue the welcome before publishing the socket to room broadcasts.
	welcome := map[string]interface{}{
		"type":     protocol.FrameWelcome,
		"you":      member.ToWire(),
		"party":    p.ToWire(),
		"serverMs": clock.NowMs(),
	}
	sc := hubInst.Attach(p.Code, member.MemberId, conn, welcome)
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
		handleSocketFrame(p, member, sc, raw)
	}
}

func handleSocketFrame(p *party.Party, member *party.Member, sc *hub.SafeConn, frame map[string]interface{}) {
	kind, _ := frame["type"].(string)
	if kind == "" {
		return
	}

	p.Lock()
	defer p.Unlock()
	if !p.SpendFrameBudget(member) {
		_ = sc.WriteJSON(map[string]interface{}{
			"type": protocol.FrameError, "error": "rate_limited", "message": "Too many messages at once.",
		})
		return
	}

	member.LastSeenMs = clock.NowMs()

	switch kind {
	case protocol.FramePing:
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
		// Playhead position report from client for monitoring
		if posNum, ok := frame["positionMs"].(float64); ok && p.Playback.IsPlaying {
			drift := int64(posNum) - p.Playback.PositionAt(clock.NowMs())
			if drift > 1500 || drift < -1500 {
				log.Printf("party %s: %s drifted %dms", p.Code, member.DisplayName, drift)
			}
		}

	case protocol.FrameControl:
		if !p.SpendControlBudget(member) {
			_ = sc.WriteJSON(map[string]interface{}{
				"type":    protocol.FrameError,
				"error":   "rate_limited",
				"message": "Too many controls at once.",
			})
			return
		}

		queueBefore := p.Playback.QueueSeq
		action, _ := frame["action"].(string)
		success, errCode, errMsg := applyControl(p, member, action, frame)
		if success {
			p.Touch()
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
