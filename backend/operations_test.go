package main

import (
	"context"
	"encoding/json"
	"net/http"
	"net/http/httptest"
	"strings"
	"testing"
	"time"
)

func TestOperationsAuthenticationAndNoPrivateFields(t *testing.T) {
	mux := http.NewServeMux()
	registerLanding(mux)
	old := adminLimiter
	adminLimiter = newIPRateLimiter(time.Minute, 50, 4096)
	t.Cleanup(func(){ adminLimiter=old })
	for _, short := range []string{"", "1234567", strings.Repeat("é",7)} {
		t.Setenv("SONORA_ADMIN_PASSWORD",short)
		for _, path := range []string{"/control","/api/control"} {
			w:=httptest.NewRecorder()
			mux.ServeHTTP(w,httptest.NewRequest("GET","https://sonora.example"+path,nil))
			if w.Code!=http.StatusNotFound {t.Fatalf("disabled route %s: %d",path,w.Code)}
		}
	}
	secret:="s7!v9r3#"
	t.Setenv("SONORA_ADMIN_PASSWORD",secret)
	w:=httptest.NewRecorder()
	mux.ServeHTTP(w,httptest.NewRequest("GET","https://sonora.example/api/control",nil))
	if w.Code!=http.StatusUnauthorized || w.Header().Get("WWW-Authenticate")=="" {t.Fatalf("unauthenticated: %d",w.Code)}
	for _,path:=range []string{"/control","/api/control"} {
		req:=httptest.NewRequest("GET","https://sonora.example"+path,nil)
		req.SetBasicAuth("admin",secret)
		w=httptest.NewRecorder();mux.ServeHTTP(w,req)
		if w.Code!=http.StatusOK || w.Header().Get("Cache-Control")!="no-store" || strings.Contains(w.Body.String(),secret) {t.Fatalf("bad protected response %s: %d",path,w.Code)}
	}
	req:=httptest.NewRequest("GET","http://sonora.example/api/control",nil)
	req.SetBasicAuth("admin",secret)
	w=httptest.NewRecorder();mux.ServeHTTP(w,req)
	if w.Code!=http.StatusNotFound {t.Fatal("credentials accepted over cleartext")}
	w=httptest.NewRecorder();mux.ServeHTTP(w,httptest.NewRequest("GET","/assets/site/operations.html",nil))
	if w.Code!=http.StatusNotFound {t.Fatal("admin template served publicly")}
}

func TestPublicHealthIndependentOfRoomReadiness(t *testing.T) {
	t.Setenv("SONORA_ROOM_MAINTENANCE","true")
	t.Setenv("SONORA_INBOX_DATABASE_URL","")
	t.Setenv("SONORA_INBOX_FILE","")
	draining.Store(false)
	t.Cleanup(func(){draining.Store(false)})
	mux:=http.NewServeMux();registerLanding(mux)
	w:=httptest.NewRecorder()
	mux.ServeHTTP(w,httptest.NewRequest("GET","/api/site/status",nil))
	var h publicHealth
	if w.Code!=200 || json.Unmarshal(w.Body.Bytes(),&h)!=nil || h.Rooms!="maintenance" || h.Whispers!="disabled" {t.Fatalf("bad service state: %s",w.Body)}
	w=httptest.NewRecorder();handleReadyz(w,httptest.NewRequest("GET","/readyz",nil))
	if w.Code!=200 {t.Fatal("maintenance should not fail process readiness")}
	w=httptest.NewRecorder();handleCreateParty(w,httptest.NewRequest("POST","/api/parties",nil))
	if w.Code!=503 || w.Header().Get("Retry-After")=="" {t.Fatal("maintenance did not pause new rooms")}
	draining.Store(true)
	if serviceHealth().Rooms!="restarting" {t.Fatal("draining must take precedence")}
}
func TestStorageProbeFileAndDisabled(t *testing.T) {
	t.Setenv("SONORA_INBOX_DATABASE_URL","")
	t.Setenv("SONORA_INBOX_FILE","")
	if probeStorage(context.Background()).State!="disabled" {t.Fatal("expected disabled")}
	t.Setenv("SONORA_INBOX_FILE",t.TempDir()+"/inbox.json")
	if probeStorage(context.Background()).State!="configured" {t.Fatal("expected configured file storage")}
}
func TestEmbeddedAssetConditionalRequest(t *testing.T) {
	mux:=http.NewServeMux();registerLanding(mux)
	w:=httptest.NewRecorder();mux.ServeHTTP(w,httptest.NewRequest("GET","/assets/site/premium.css",nil))
	tag:=w.Header().Get("ETag")
	if w.Code!=200 || tag=="" {t.Fatal("asset did not include an ETag")}
	r:=httptest.NewRequest("GET","/assets/site/premium.css",nil);r.Header.Set("If-None-Match",tag)
	w=httptest.NewRecorder();mux.ServeHTTP(w,r)
	if w.Code!=304 || w.Body.Len()!=0 {t.Fatalf("conditional asset status %d",w.Code)}
}

func TestPublicSecurityHeaders(t *testing.T) {
	mux := http.NewServeMux()
	registerLanding(mux)
	handler := corsMiddleware(mux)
	req := httptest.NewRequest(http.MethodGet, "/", nil)
	req.Header.Set("Accept", "text/html")
	w := httptest.NewRecorder()
	handler.ServeHTTP(w, req)
	if w.Header().Get("X-Frame-Options") != "DENY" {
		t.Fatalf("X-Frame-Options = %q, want DENY", w.Header().Get("X-Frame-Options"))
	}
	if csp := w.Header().Get("Content-Security-Policy"); !strings.Contains(csp, "frame-ancestors 'none'") || !strings.Contains(csp, "https://api.github.com") {
		t.Fatalf("unexpected public CSP: %q", csp)
	}
	t.Setenv("SONORA_ADMIN_PASSWORD", "s7!v9r3#")
	creq := httptest.NewRequest(http.MethodGet, "https://sonora.example/control", nil)
	creq.SetBasicAuth("admin", "s7!v9r3#")
	cw := httptest.NewRecorder()
	handler.ServeHTTP(cw, creq)
	if csp := cw.Header().Get("Content-Security-Policy"); strings.Contains(csp, "unsafe-inline") || !strings.Contains(csp, "style-src 'self'") {
		t.Fatalf("unexpected /control CSP: %q", csp)
	}
}
