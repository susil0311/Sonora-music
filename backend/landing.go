package main

import (
	"bytes"
	"crypto/sha256"
	"embed"
	"fmt"
	"html/template"
	"io"
	"net/http"
	"net/url"
	"os"
	"strings"
	"sync"
	"time"

	"github.com/susil0311/Sonora-music/backend/codes"
)

// Serve the landing page from the same executable as the invite handler.
// Only the listed public files are available, never the editor or its API.
//
//go:embed assets/site/* secret-mixtape/public/fonts/plus-jakarta.ttf secret-mixtape/public/fonts/fraunces-semibold-italic.ttf
var landingFiles embed.FS

func publicTemplate(name string) *template.Template {
	labels := map[string]string{
		"available":   "Available",
		"maintenance": "New rooms paused",
		"restarting":  "Restarting",
		"configured":  "Configured",
		"checking":    "Checking",
		"unavailable": "Unavailable",
		"disabled":    "Not enabled",
	}
	return template.New(name).Funcs(template.FuncMap{
		"development": func() bool {
			return strings.EqualFold(strings.TrimSpace(os.Getenv("DEVELOPMENT")), "true")
		},
		"statusLabel": func(state string) string {
			if label, ok := labels[state]; ok {
				return label
			}
			return "Unverified"
		},
		"statusTitle": func(rooms string) string {
			switch rooms {
			case "available":
				return "Listen Together is available"
			case "maintenance":
				return "New rooms are paused"
			case "restarting":
				return "Sonora is restarting"
			default:
				return "Status could not be verified"
			}
		},
	})
}

var policyPage = template.Must(publicTemplate("policy.html").ParseFS(landingFiles, "assets/site/policy.html", "assets/site/site-chrome.html"))

func registerLanding(mux *http.ServeMux) {
	mux.HandleFunc("GET /{$}", handleRoot)
	mux.HandleFunc("GET /listen-together", handleRoot)
	mux.HandleFunc("GET /assets/site/{name}", handleLandingAsset)
	mux.HandleFunc("GET /join", handleJoinLink)
	mux.HandleFunc("GET /privacy", handlePolicy)
	mux.HandleFunc("GET /terms", handlePolicy)
	mux.HandleFunc("GET /status", handleStatusPage)
	mux.HandleFunc("GET /readyz", handleReadyz)
	mux.HandleFunc("GET /api/site/status", handleServiceHealth)
	mux.HandleFunc("GET /control", handleOperations)
	mux.HandleFunc("GET /api/control", handleOperationsAPI)
}

func handlePolicy(w http.ResponseWriter, r *http.Request) {
	w.Header().Set("Cache-Control", "no-store")
	title := "Privacy Policy"
	if r.URL.Path == "/terms" {
		title = "Terms of Service"
	}
	w.Header().Set("Content-Type", "text/html; charset=utf-8")
	_ = policyPage.Execute(w, title)
}

var landingETags sync.Map

func handleLandingAsset(w http.ResponseWriter, r *http.Request) {
	name := r.PathValue("name")
	dir := "assets/site/"
	switch name {
	case "plus-jakarta.ttf", "fraunces-semibold-italic.ttf":
		dir = "secret-mixtape/public/fonts/"
		w.Header().Set("Content-Type", "font/ttf")
	case "stan.mp3":
		w.Header().Set("Content-Type", "audio/mpeg")
	case "support.svg", "sonora-mark.svg", "sonora-favicon.svg":
		w.Header().Set("Content-Type", "image/svg+xml")
	case "apple-canvas.mp4", "mun-andhi.mp4", "lyrics-55.mp4":
		w.Header().Set("Content-Type", "video/mp4")
	case "screen-explore.webp", "screen-playlist.webp", "screen-queue.webp", "screen-radio.webp",
		"screen-search.webp", "screen-recognition.webp", "screen-aura.webp", "screen-appearance.webp",
		"screen-daylight.webp", "screen-artist.webp", "screen-verse.webp", "screen-chorus.webp", "soni.webp",
		"mun-andhi.webp", "screen-home.webp", "screen-integrations.webp", "screen-library.webp", "screen-pipeline.webp", "screen-player.webp", "screen-together.webp", "stan.webp":
		w.Header().Set("Content-Type", "image/webp")
	case "creator.jpg", "apple-canvas.jpg", "screen-player.jpg", "lyrics-55.jpg":
		w.Header().Set("Content-Type", "image/jpeg")
	case "home.css", "site-polish.css", "no-script.css", "premium.css":
		w.Header().Set("Content-Type", "text/css; charset=utf-8")
	case "experience.js", "invite-qr.js", "invite.js", "availability.js", "home.js", "theme.js", "status.js", "operations.js":
		w.Header().Set("Content-Type", "text/javascript; charset=utf-8")
	default:
		http.NotFound(w, r)
		return
	}
	file, err := landingFiles.Open(dir + name)
	if err != nil {
		http.NotFound(w, r)
		return
	}
	defer file.Close()
	var reader io.ReadSeeker
	if seekable, ok := file.(io.ReadSeeker); ok {
		reader = seekable
	} else {
		data, err := io.ReadAll(file)
		if err != nil { http.NotFound(w,r); return }
		reader = bytes.NewReader(data)
	}
	key := dir + name
	tag, ok := landingETags.Load(key)
	if !ok {
		hash := sha256.New()
		if _, err := io.Copy(hash,reader); err != nil { http.Error(w,"Asset unavailable",500); return }
		if _, err := reader.Seek(0,io.SeekStart); err != nil { http.Error(w,"Asset unavailable",500); return }
		tag, _ = landingETags.LoadOrStore(key,fmt.Sprintf(`"%x"`,hash.Sum(nil)))
	}
	w.Header().Set("ETag",tag.(string))
	w.Header().Set("Cache-Control", "public, max-age=3600")
	w.Header().Set("X-Content-Type-Options", "nosniff")
	http.ServeContent(w, r, name, time.Time{}, reader)
}

// Resolve only links for this service, not unrelated hosts that happen to use the same code.
func inviteCode(raw, origin string) string {
	raw = strings.TrimSpace(raw)
	if strings.ContainsAny(raw, ":/") {
		u, err := url.Parse(raw)
		if err != nil || u.User != nil { return "" }
		base, err := url.Parse(origin)
		if err != nil { return "" }
		if u.Scheme == "sonora" && u.Host == "party" {
			if server := u.Query().Get("server"); server != "" && strings.TrimRight(server, "/") != strings.TrimRight(origin, "/") { return "" }
			raw = strings.Trim(u.Path, "/")
		} else {
			if u.Scheme != base.Scheme || !strings.EqualFold(u.Host, base.Host) || !strings.HasPrefix(u.Path, "/invite/") { return "" }
			raw = strings.Trim(strings.TrimPrefix(u.Path, "/invite/"), "/")
		}
		if len(raw) != codes.CodeLength { return "" }
	}
	code := codes.Normalise(raw)
	if !codes.IsValid(code) { return "" }
	return code
}

func handleJoinLink(w http.ResponseWriter, r *http.Request) {
	code := inviteCode(r.URL.Query().Get("code"), requestOrigin(r))
	w.Header().Set("Cache-Control", "no-store")
	if code == "" {
		http.Redirect(w, r, "/listen-together?invalid=code#listen", http.StatusSeeOther)
		return
	}
	http.Redirect(w, r, "/invite/"+code, http.StatusSeeOther)
}

var statusPage = template.Must(publicTemplate("status.html").ParseFS(landingFiles, "assets/site/status.html", "assets/site/site-chrome.html"))

func handleStatusPage(w http.ResponseWriter, r *http.Request) {
	w.Header().Set("Cache-Control", "no-store")
	w.Header().Set("Content-Type", "text/html; charset=utf-8")
	_ = statusPage.Execute(w, serviceHealth())
}

var operationsPage = template.Must(publicTemplate("operations.html").ParseFS(landingFiles, "assets/site/operations.html", "assets/site/site-chrome.html"))
