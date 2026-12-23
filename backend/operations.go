package main

import (
	"crypto/sha256"
	"crypto/subtle"
	"net/http"
	"net"
	"os"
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
var adminLimiter = newIPRateLimiter(time.Minute, 12, 4096)

func roomMaintenance() bool {
	return strings.EqualFold(strings.TrimSpace(os.Getenv("SONORA_ROOM_MAINTENANCE")), "true")
}

type publicHealth struct {
	Website string `json:"website"`
	Rooms string `json:"rooms"`
	Parties int `json:"parties"`
	Members int `json:"members"`
	CheckedAt time.Time `json:"checkedAt"`
}

func serviceHealth() publicHealth {
	rooms := "available"
	if draining.Load() { rooms = "restarting" } else if roomMaintenance() { rooms = "maintenance" }
	return publicHealth{Website:"available", Rooms:rooms, Parties:store.Len(), Members:store.MemberCount(), CheckedAt:time.Now()}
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
	Throttled uint64 `json:"throttled"`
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
	jsonResponse(w,http.StatusOK,map[string]any{
		"services":serviceHealth(), "version":serverVersion(),
		"uptimeSeconds":int64(time.Since(processStarted).Seconds()), "goVersion":runtime.Version(),
		"cpuCapacity":runtime.GOMAXPROCS(0), "interval":lastInterval.Load(),
		"playbackSockets":hubInst.ConnectionCount(),
		"maintenance":roomMaintenance(),
	})
}
