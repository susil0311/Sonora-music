package main

import (
	"net/http"
	"net/http/httptest"
	"strings"
	"testing"
)

func TestSoundOrbitPublicAssets(t *testing.T) {
	mux := http.NewServeMux()
	mux.HandleFunc("GET /assets/site/{name}", handleLandingAsset)
	for _, name := range []string{"sonora-mark.svg", "sonora-favicon.svg"} {
		t.Run(name, func(t *testing.T) {
			req := httptest.NewRequest(http.MethodGet, "/assets/site/"+name+"?v=orbit", nil)
			res := httptest.NewRecorder()
			mux.ServeHTTP(res, req)

			if res.Code != http.StatusOK {
				t.Fatalf("status = %d, want 200", res.Code)
			}
			if got := res.Header().Get("Content-Type"); !strings.HasPrefix(got, "image/svg+xml") {
				t.Fatalf("Content-Type = %q, want image/svg+xml", got)
			}
			if !strings.Contains(res.Body.String(), "#F0003C") ||
				!strings.Contains(res.Body.String(), "<svg") {
				t.Fatal("expected the crimson Sound Orbit SVG")
			}
			if got := res.Header().Get("X-Content-Type-Options"); got != "nosniff" {
				t.Fatalf("X-Content-Type-Options = %q, want nosniff", got)
			}
		})
	}
}

func TestPublicPagesUseSoundOrbitBranding(t *testing.T) {
	pages := map[string]string{"server.html": serverPageHTML}
	for _, name := range []string{"invite.html", "status.html", "policy.html"} {
		data, err := landingFiles.ReadFile("assets/site/" + name)
		if err != nil {
			t.Fatal(err)
		}
		pages[name] = string(data)
	}
	for name, html := range pages {
		if !strings.Contains(html, "/assets/site/sonora-mark.svg?v=orbit") ||
			!strings.Contains(html, "/assets/site/sonora-favicon.svg?v=orbit") {
			t.Errorf("%s lacks versioned public Sound Orbit branding", name)
		}
	}
}
