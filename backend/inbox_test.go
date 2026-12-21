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
    t.Setenv("SONORA_INBOX_DATABASE_URL","")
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

func TestInboxRetention(t *testing.T) {
    t.Setenv("SONORA_INBOX_HISTORY","2")
    d:=socialData{Mail:map[string][]socialLetter{"a:b":{{At:1},{At:2},{At:3,Expires:1},{At:4}}}}
    if !inboxPrune(&d,"a:b") || len(d.Mail["a:b"])!=2 || d.Mail["a:b"][0].At!=2 || d.Mail["a:b"][1].At!=4 {
        t.Fatal("expected last two unexpired letters")
    }
}

func TestInboxRecovery(t *testing.T) {
    t.Setenv("SONORA_INBOX_DATABASE_URL","")
    t.Setenv("SONORA_INBOX_FILE",filepath.Join(t.TempDir(),"inbox.json"))
    attempt:=func(action,token string,want int){
        t.Helper()
        q:=map[string]string{"action":action,"name":"recovery","key":strings.Repeat("k",320),"body":strings.Repeat("c",64)}
        r:=httptest.NewRequest("POST","/api/inbox",strings.NewReader(inboxJSON(q)))
        r.Header.Set("X-Sonora-Inbox",strings.Repeat(token,64))
        w:=httptest.NewRecorder()
        socialAPI(w,r)
        if w.Code!=want{t.Fatalf("%s got %d want %d",action,w.Code,want)}
    }
    attempt("register","a",200)
    attempt("recover","b",403)
    attempt("recover","a",200)
    attempt("sync","a",403)
    attempt("sync","c",200)
}
