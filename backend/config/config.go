package config

import (
	"fmt"
	"log"
	"net/url"
	"os"
	"strconv"
	"strings"
)

// Public signing certificate of the Sonora Android release distributed by GitHub Actions.
const sonoraAndroidReleaseSHA256 = "E9:64:14:7E:05:16:E4:7F:6C:3F:88:FF:CD:42:9F:AB:F2:71:67:51:00:3D:FB:34:9E:A9:39:DD:B0:A0:DE:F7"

func getInt(key string, fallback int) int {
	val := os.Getenv(key)
	if val == "" {
		return fallback
	}
	parsed, err := strconv.Atoi(strings.TrimSpace(val))
	if err != nil {
		return fallback
	}
	return parsed
}

func getCSV(key string, fallback string) []string {
	val := os.Getenv(key)
	if val == "" {
		val = fallback
	}
	if val == "" {
		return nil
	}
	var res []string
	for _, item := range strings.Split(val, ",") {
		trimmed := strings.TrimSpace(item)
		if trimmed != "" {
			res = append(res, trimmed)
		}
	}
	return res
}

func getBool(key string, fallback bool) bool {
	val := os.Getenv(key)
	if val == "" {
		return fallback
	}
	parsed, err := strconv.ParseBool(strings.TrimSpace(val))
	if err != nil {
		return fallback
	}
	return parsed
}

func getOrigin(key string) string {
	val := strings.TrimRight(strings.TrimSpace(os.Getenv(key)), "/")
	if val == "" {
		return ""
	}
	u, err := url.Parse(val)
	if err != nil || (u.Scheme != "http" && u.Scheme != "https") || u.Host == "" || u.Path != "" || u.RawQuery != "" || u.Fragment != "" || u.User != nil {
		log.Printf("%s %q is not an http(s) origin; ignoring", key, val)
		return ""
	}
	return val
}

// IsAllowedOrigin deliberately does not support a wildcard. Browser clients
// must be explicitly named; native clients send no Origin header.
func IsAllowedOrigin(origin string) bool {
	for _, allowed := range AllowedOrigins {
		if origin == allowed {
			return true
		}
	}
	return false
}

var (
	MaxMembers           = getInt("JAM_MAX_MEMBERS", 5)
	StateHeartbeatMs     = getInt("JAM_STATE_HEARTBEAT_MS", 5000)
	PlayLeadMs           = getInt("JAM_PLAY_LEAD_MS", 350)
	DisconnectGraceMs    = int64(getInt("JAM_DISCONNECT_GRACE_MS", 45000))
	EmptyPartyTTLMs      = int64(getInt("JAM_EMPTY_PARTY_TTL_MS", 120000))
	PartyMaxAgeMs        = int64(getInt("JAM_PARTY_MAX_AGE_MS", 12*60*60*1000))
	ControlRatePerSecond = float64(getInt("JAM_CONTROL_RATE_PER_SECOND", 25))
	MaxUpcomingQueue     = getInt("JAM_MAX_UPCOMING_QUEUE", 25)
	MaxQueueLength       = getInt("JAM_MAX_QUEUE_LENGTH", 1+MaxUpcomingQueue)
	MaxQueueHistory      = getInt("JAM_MAX_QUEUE_HISTORY", 100)
	// Render Free has 0.1 CPU. Fifty rooms (at most 250 sockets) is a safe
	// starting ceiling; raise it only after measuring CPU and memory usage.
	MaxParties           = getInt("JAM_MAX_PARTIES", 50)
	CreateRatePerMinute  = getInt("JAM_CREATE_RATE_PER_MINUTE", 2)
	JoinRatePerMinute    = getInt("JAM_JOIN_RATE_PER_MINUTE", 30)
	PreviewRatePerMinute = getInt("JAM_PREVIEW_RATE_PER_MINUTE", 120)
	RateLimitMaxEntries  = getInt("JAM_RATE_LIMIT_MAX_ENTRIES", 10000)
	RequestMaxBytes      = int64(getInt("JAM_REQUEST_MAX_BYTES", 16*1024))
	WebSocketMaxBytes    = int64(getInt("JAM_WEBSOCKET_MAX_BYTES", 16*1024))
	ConnectionIdleMs     = int64(getInt("JAM_CONNECTION_IDLE_MS", 15*60*1000))
	FrameRatePerSecond   = float64(getInt("JAM_FRAME_RATE_PER_SECOND", 30))
	AllowedOrigins       = getCSV("JAM_ALLOWED_ORIGINS", "")
	TrustProxy           = getBool("JAM_TRUST_PROXY", false)
	PublicOrigin         = getOrigin("JAM_PUBLIC_ORIGIN")
	AndroidCertificateFingerprints = getCSV("JAM_ANDROID_CERT_SHA256", sonoraAndroidReleaseSHA256)
	Port                 = getInt("PORT", 8000)
)

// Open-app heartbeats. The interval is handed back on every ping, so it can be
// raised here under load without an app update. An install stays counted for
// one interval plus the grace period after its last ping.
var (
	PresenceIntervalSec     = getInt("JAM_PRESENCE_INTERVAL_SEC", 300)
	PresenceGraceSec        = getInt("JAM_PRESENCE_GRACE_SEC", 90)
	PresenceMaxEntries      = getInt("JAM_PRESENCE_MAX_ENTRIES", 200000)
	PresencePingsPerMinute  = getInt("JAM_PRESENCE_PINGS_PER_MINUTE", 20)
	PresenceRateLimitMaxIPs = getInt("JAM_PRESENCE_RATE_LIMIT_MAX_IPS", 100000)
)

// Check allocation, slicing and timer limits before accepting traffic.
func Validate() error {
	type bound struct { key string; value, min, max int }
	checks := []bound{
		{"PORT", Port, 1, 65535}, {"JAM_MAX_MEMBERS", MaxMembers, 2, 10},
		{"JAM_STATE_HEARTBEAT_MS", StateHeartbeatMs, 1000, 60000},
		{"JAM_PLAY_LEAD_MS", PlayLeadMs, 0, 10000},
		{"JAM_DISCONNECT_GRACE_MS", int(DisconnectGraceMs), 0, 86400000},
		{"JAM_EMPTY_PARTY_TTL_MS", int(EmptyPartyTTLMs), 1000, 86400000},
		{"JAM_PARTY_MAX_AGE_MS", int(PartyMaxAgeMs), 1000, 604800000},
		{"JAM_CONTROL_RATE_PER_SECOND", int(ControlRatePerSecond), 1, 1000},
		{"JAM_FRAME_RATE_PER_SECOND", int(FrameRatePerSecond), 1, 1000},
		{"JAM_MAX_UPCOMING_QUEUE", MaxUpcomingQueue, 1, 1000},
		{"JAM_MAX_QUEUE_LENGTH", MaxQueueLength, 1, 1000},
		{"JAM_MAX_QUEUE_HISTORY", MaxQueueHistory, 0, 1000},
		{"JAM_MAX_PARTIES", MaxParties, 1, 10000},
		{"JAM_CREATE_RATE_PER_MINUTE", CreateRatePerMinute, 1, 10000},
		{"JAM_JOIN_RATE_PER_MINUTE", JoinRatePerMinute, 1, 10000},
		{"JAM_PREVIEW_RATE_PER_MINUTE", PreviewRatePerMinute, 1, 10000},
		{"JAM_RATE_LIMIT_MAX_ENTRIES", RateLimitMaxEntries, 1, 1000000},
		{"JAM_REQUEST_MAX_BYTES", int(RequestMaxBytes), 1024, 1048576},
		{"JAM_WEBSOCKET_MAX_BYTES", int(WebSocketMaxBytes), 1024, 1048576},
		{"JAM_CONNECTION_IDLE_MS", int(ConnectionIdleMs), 1000, 86400000},
		{"JAM_PRESENCE_INTERVAL_SEC", PresenceIntervalSec, 15, 86400},
		{"JAM_PRESENCE_GRACE_SEC", PresenceGraceSec, 0, 86400},
		{"JAM_PRESENCE_MAX_ENTRIES", PresenceMaxEntries, 1, 1000000},
		{"JAM_PRESENCE_PINGS_PER_MINUTE", PresencePingsPerMinute, 1, 10000},
		{"JAM_PRESENCE_RATE_LIMIT_MAX_IPS", PresenceRateLimitMaxIPs, 1, 1000000},
	}
	for _, b := range checks {
		if raw, exists := os.LookupEnv(b.key); exists && strings.TrimSpace(raw) != "" {
			if _, err := strconv.Atoi(strings.TrimSpace(raw)); err != nil { return fmt.Errorf("%s must be an integer", b.key) }
		}
		if b.value < b.min || b.value > b.max { return fmt.Errorf("%s must be between %d and %d", b.key, b.min, b.max) }
	}
	return nil
}
