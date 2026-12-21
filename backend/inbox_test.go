package main

import (
    "bytes"
    "encoding/json"
    "net/http/httptest"
    "path/filepath"
    "strings"
    "testing"
)

func TestInboxFriendship(t *testing.T) {
    t.Setenv("SONORA_INBOX_FILE", filepath.Join(t.TempDir(), "mail.json"))
    payload := strings.Repeat("x", 340)
    call := func(action, name, peer, token string, want int) string {
        t.Helper()
        data, _ := json.Marshal(map[string]string{
            "name": name, "peer": peer, "action": action, "key": payload, "body": payload,
        })
        r := httptest.NewRequest("POST", "/api/inbox", bytes.NewReader(data))
        r.Header.Set("X-Sonora-Inbox", strings.Repeat(token, 64))
        w := httptest.NewRecorder()
        socialAPI(w, r)
        if w.Code != want {
            t.Fatalf("%s as %s got %d, want %d", action, name, w.Code, want)
        }
        return w.Body.String()
    }
    call("register","alice","","a",200)
    call("register","bob","","b",200)
    call("sync","alice","bob","b",403)
    call("request","alice","bob","a",200)
    call("send","alice","bob","a",403)
    call("accept","bob","alice","b",200)
    call("send","alice","bob","a",200)
    if !strings.Contains(call("sync","bob","alice","b",200), "Body") {
        t.Fatal("missing persisted message")
    }
    call("remove","alice","bob","a",409)
    call("block","bob","alice","b",200)
    call("request","alice","bob","a",404)
    call("remove","bob","alice","b",200)
    call("request","alice","bob","a",200)
    if strings.Contains(call("accept","bob","alice","b",200), "Body") {
        t.Fatal("blocked history returned")
    }
}
