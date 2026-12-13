package main

import (
	"bytes"
	"embed"
	"net/http"
	"time"

	"github.com/susil0311/Sonora-music/backend/codes"
)

// Serve the landing page from the same executable as the invite handler.
// Only the listed public files are available, never the editor or its API.
//
//go:embed assets/site/* secret-mixtape/public/fonts/plus-jakarta.ttf secret-mixtape/public/fonts/fraunces-semibold-italic.ttf
var landingFiles embed.FS

func registerLanding(mux *http.ServeMux) {
	mux.HandleFunc("GET /{$}", handleRoot)
	mux.HandleFunc("GET /assets/site/{name}", handleLandingAsset)
	mux.HandleFunc("GET /join", handleJoinLink)
}

func handleLandingAsset(w http.ResponseWriter, r *http.Request) {
	name := r.PathValue("name")
	dir := "assets/site/"
	switch name {
	case "plus-jakarta.ttf", "fraunces-semibold-italic.ttf":
		dir = "secret-mixtape/public/fonts/"
		w.Header().Set("Content-Type", "font/ttf")
	case "afterglow.mp3":
		w.Header().Set("Content-Type", "audio/mpeg")
	case "afterglow.webp":
		w.Header().Set("Content-Type", "image/webp")
	case "home.css", "home.js":
	default:
		http.NotFound(w, r)
		return
	}
	data, err := landingFiles.ReadFile(dir + name)
	if err != nil {
		http.NotFound(w, r)
		return
	}
	w.Header().Set("Cache-Control", "public, max-age=3600")
	w.Header().Set("X-Content-Type-Options", "nosniff")
	http.ServeContent(w, r, name, time.Time{}, bytes.NewReader(data))
}

// Let the existing invite handler check the room and build the app link.
func handleJoinLink(w http.ResponseWriter, r *http.Request) {
	code := codes.Normalise(r.URL.Query().Get("code"))
	w.Header().Set("Cache-Control", "no-store")
	if !codes.IsValid(code) {
		http.Redirect(w, r, "/?invalid=code#listen", http.StatusSeeOther)
		return
	}
	http.Redirect(w, r, "/invite/"+code, http.StatusSeeOther)
}
