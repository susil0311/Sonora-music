package main

import (
	"context"
	"crypto/sha256"
	"crypto/subtle"
	"net/http"
	"net"
	"os"
	"path/filepath"
	"runtime"
	"runtime/debug"
	"strings"
	"sync/atomic"
	"time"
	"unicode/utf8"

	"github.com/susil0311/Sonora-music/backend/config"
)

// Operational information is aggregate only: never include room codes, account
// identifiers, message bodies, credentials, connection URLs, or filesystem paths.
var processStarted = time.Now()
var inboxConnections atomic.Int64
var adminLimiter = newIPRateLimiter(time.Minute, 12, 4096)

type storageHealth struct {
	State string `json:"state"`
	Mode string `json:"mode"`
	CheckedAt time.Time `json:"checkedAt"`
	Open int `json:"open"`
	InUse int `json:"inUse"`
	Idle int `json:"idle"`
	WaitCount int64 `json:"waitCount"`
	ProbeMs int64 `json:"probeMs"`
}

var lastStorage atomic.Pointer[storageHealth]

func roomMaintenance() bool {
	return strings.EqualFold(strings.TrimSpace(os.Getenv("SONORA_ROOM_MAINTENANCE")), "true")
}

func storageMode() string {
	if strings.TrimSpace(os.Getenv("SONORA_INBOX_DATABASE_URL")) != "" { return "postgres" }
	if os.Getenv("SONORA_INBOX_FILE") != "" { return "file" }
	return "disabled"
}

func currentStorage() storageHealth {
	mode := storageMode()
	if mode == "disabled" { return storageHealth{Mode:mode, State:"disabled"} }
	s := lastStorage.Load()
	if s == nil || s.Mode != mode || time.Since(s.CheckedAt) > 90*time.Second {
		return storageHealth{Mode:mode, State:"checking"}
	}
	return *s
}

// Probe outside the inbox request mutex; status visits never open connections or
// perform database queries. A failed/slow probe is independent of room readiness.
func probeStorage(ctx context.Context) storageHealth {
	start := time.Now()
	s := storageHealth{Mode: storageMode(), State:"unavailable"}
	switch s.Mode {
	case "disabled":
		s.State = "disabled"
	case "file":
		// This is a directory/file accessibility check, not a durable-write test.
		path := os.Getenv("SONORA_INBOX_FILE")
		dir, err := os.Stat(filepath.Dir(path))
		if err == nil && dir.IsDir() {
			fi, err := os.Stat(path)
			if os.IsNotExist(err) || (err == nil && fi.Mode().IsRegular()) { s.State = "configured" }
		}
	case "postgres":
		db, err := inboxDatabase(ctx)
		if err == nil {
			// Test the actual inbox tables, rather than just the TCP socket.
			var tables bool
			err = db.QueryRowContext(ctx, "SELECT to_regclass('sonora_inbox') IS NOT NULL AND to_regclass('sonora_inbox_attachments') IS NOT NULL").Scan(&tables)
			if err == nil && tables { s.State = "available" }
			stats := db.Stats()
			s.Open, s.InUse, s.Idle, s.WaitCount = stats.OpenConnections, stats.InUse, stats.Idle, stats.WaitCount
		}
	}
	s.CheckedAt = time.Now()
	s.ProbeMs = time.Since(start).Milliseconds()
	return s
}

func monitorStorage(ctx context.Context) {
	tick := time.NewTicker(30*time.Second)
	defer tick.Stop()
	for {
		probeCtx, cancel := context.WithTimeout(ctx, 8*time.Second)
		s := probeStorage(probeCtx)
		cancel()
		lastStorage.Store(&s)
		select {
		case <-ctx.Done(): return
		case <-tick.C:
		}
	}
}

type publicHealth struct {
	Website string `json:"website"`
	Rooms string `json:"rooms"`
	Whispers string `json:"whispers"`
	Parties int `json:"parties"`
	Members int `json:"members"`
	CheckedAt time.Time `json:"checkedAt"`
}

func serviceHealth() publicHealth {
	rooms := "available"
	if draining.Load() { rooms = "restarting" } else if roomMaintenance() { rooms = "maintenance" }
	inbox := currentStorage().State
	if draining.Load() && inbox != "disabled" { inbox = "restarting" }
	return publicHealth{Website:"available", Rooms:rooms, Whispers:inbox, Parties:store.Len(), Members:store.MemberCount(), CheckedAt:time.Now()}
}

func handleServiceHealth(w http.ResponseWriter, r *http.Request) {
	w.Header().Set("Cache-Control", "no-store")
	jsonResponse(w, http.StatusOK, serviceHealth())
}

type intervalMetrics struct {
	CheckedAt time.Time `json:"checkedAt"`
	RTTSamples uint64 `json:"rttSamples"`
	SlowRTT uint64 `json:"slowRtt"`
	DriftSamples uint64 `json:"driftSamples"`
	HighDrift uint64 `json:"highDrift"`
	Delayed uint64 `json:"delayed"`
	Dropped uint64 `json:"dropped"`
	Batched uint64 `json:"batched"`
	Throttled uint64 `json:"throttled"`
	ChatOpens uint64 `json:"chatOpens"`
	ChatShed uint64 `json:"chatShed"`
	ChatBacklogs uint64 `json:"chatBacklogs"`
	HeapBytes uint64 `json:"heapBytes"`
	RuntimeBytes uint64 `json:"runtimeBytes"`
	Goroutines int `json:"goroutines"`
}
var lastInterval atomic.Pointer[intervalMetrics]

func serverVersion() string {
	if v := os.Getenv("RAILWAY_GIT_COMMIT_SHA"); len(v) >= 12 { return v[:12] }
	if info, ok := debug.ReadBuildInfo(); ok {
		for _, setting := range info.Settings {
			if setting.Key == "vcs.revision" && len(setting.Value) >= 12 { return setting.Value[:12] }
		}
	}
	return "Unknown build"
}

// Railway/Caddy terminate TLS before Go. Trust their scheme header only when
// the operator has explicitly opted into the existing trusted-proxy setting.
func secureOperationsRequest(r *http.Request) bool {
 if r.TLS != nil { return true }
 if config.TrustProxy && strings.EqualFold(strings.TrimSpace(r.Header.Get("X-Forwarded-Proto")), "https") { return true }
 peer,_,err:=net.SplitHostPort(r.RemoteAddr)
 host:=r.URL.Hostname()
 if host=="" { host=r.Host; if h,_,e:=net.SplitHostPort(host);e==nil{host=h} }
 return err==nil && net.ParseIP(peer).IsLoopback() && (host=="localhost"||host=="127.0.0.1"||host=="::1")
}

// No password is shipped in the repository. The administrator sets a unique,
// high-entropy secret; digest comparisons avoid timing variation by length.
func authorizeOperations(w http.ResponseWriter, r *http.Request) bool {
	w.Header().Set("Cache-Control", "no-store")
	// Protected responses must never be reused across credentials.
	w.Header().Add("Vary", "Authorization")
	w.Header().Set("X-Content-Type-Options", "nosniff")
	w.Header().Set("Referrer-Policy", "no-referrer")
	w.Header().Set("X-Robots-Tag", "noindex, nofollow")
	w.Header().Set("X-Frame-Options", "DENY")
	w.Header().Set("Content-Security-Policy", "default-src 'self'; script-src 'self'; style-src 'self'; img-src 'self' data:; font-src 'self'; connect-src 'self'; frame-ancestors 'none'; base-uri 'none'; form-action 'none'")
	password := os.Getenv("SONORA_ADMIN_PASSWORD")
	if utf8.RuneCountInString(password) < 8 || !secureOperationsRequest(r) { http.NotFound(w,r); return false }
	if !adminLimiter.Allow(clientIP(r)) {
		w.Header().Set("Retry-After", "60")
		http.Error(w, "Try again later.", http.StatusTooManyRequests)
		return false
	}
	user, supplied, ok := r.BasicAuth()
	actual, expected := sha256.Sum256([]byte(supplied)), sha256.Sum256([]byte(password))
	if ok && user == "admin" && subtle.ConstantTimeCompare(actual[:],expected[:]) == 1 { return true }
	w.Header().Set("WWW-Authenticate", `Basic realm="Sonora Control Center", charset="UTF-8"`)
	http.Error(w, "Sign in to Sonora Control Center.", http.StatusUnauthorized)
	return false
}
func handleOperations(w http.ResponseWriter, r *http.Request) {
	if !authorizeOperations(w,r) { return }
	w.Header().Set("Content-Type", "text/html; charset=utf-8")
	_ = operationsPage.Execute(w,nil)
}

func handleOperationsAPI(w http.ResponseWriter, r *http.Request) {
	if !authorizeOperations(w,r) { return }
	req := inboxRequests.Load()
	var mean uint64
	if req > 0 { mean = inboxNanos.Load()/req/1000000 }
	jsonResponse(w,http.StatusOK,map[string]any{
		"services":serviceHealth(), "storage":currentStorage(), "version":serverVersion(),
		"uptimeSeconds":int64(time.Since(processStarted).Seconds()), "goVersion":runtime.Version(),
		"cpuCapacity":runtime.GOMAXPROCS(0), "interval":lastInterval.Load(),
		"inboxRequests":req, "inboxErrors":inboxFailures.Load(), "inboxMeanMs":mean,
		"inboxConnections":inboxConnections.Load(), "playbackSockets":hubInst.ConnectionCount(),
		"maintenance":roomMaintenance(),
	})
}
