package main

import (
	"encoding/base64"
	"encoding/json"
	"net/http"
	"strings"
	"testing"
	"time"

	"github.com/gorilla/websocket"
)

func TestSplitChatLifecycle(t *testing.T) {
	ts := setupTestServer()
	defer ts.Close()
	res, err := http.Post(ts.URL+"/api/parties", "application/json",
		strings.NewReader(`{"userId":"u1","deviceId":"d1","displayName":"Host"}`))
	if err != nil {
		t.Fatal(err)
	}
	defer res.Body.Close()
	var created struct{ Code, Token string }
	if err := json.NewDecoder(res.Body).Decode(&created); err != nil || created.Token == "" {
		t.Fatalf("create %d: %v", res.StatusCode, err)
	}
	base := "ws" + strings.TrimPrefix(ts.URL, "http") + "/ws/parties/" + created.Code
	dial := func(path string) *websocket.Conn {
		t.Helper()
		ws, _, err := websocket.DefaultDialer.Dial(base+path, http.Header{
			"Authorization": {"Bearer " + created.Token},
			"X-Sonora-Key":  {base64.StdEncoding.EncodeToString(append([]byte{9}, make([]byte, 31)...))},
		})
		if err != nil {
			t.Fatal(err)
		}
		_ = ws.SetReadDeadline(time.Now().Add(5 * time.Second))
		return ws
	}
	read := func(ws *websocket.Conn, kind string) map[string]interface{} {
		t.Helper()
		var data map[string]interface{}
		if err := ws.ReadJSON(&data); err != nil || data["type"] != kind {
			t.Fatalf("expected %s, got %v (%v)", kind, data["type"], err)
		}
		return data
	}
	primary := dial("?compact=1&split=1&cipher=hpke1")
	defer primary.Close()
	welcome := read(primary, "welcome")
	key, _ := welcome["chatKey"].(string)
	if key == "" || welcome["whispers"] != nil {
		t.Fatal("expected separate chat snapshot")
	}
	read(primary, "members")
	chat := dial("/chat?generation=" + key)
	defer chat.Close()
	snapshot := read(chat, "chatWelcome")
	read(chat, "social")
	id := welcome["you"].(map[string]interface{})["memberId"].(string)
	if err := chat.WriteJSON(map[string]interface{}{
		"type": "whisper", "kind": "message", "epoch": snapshot["epoch"],
		"clientId": "12345678-1234-4567-89ab-123456789012",
		"body": base64.StdEncoding.EncodeToString(make([]byte, 35)),
		"boxes": map[string]string{id: base64.StdEncoding.EncodeToString(make([]byte, 80))},
	}); err != nil {
		t.Fatal(err)
	}
	read(chat, "whisper")
	// Playback frames on chat must close only that channel.
	if err := chat.WriteJSON(map[string]string{"type": "control", "action": "pause"}); err != nil {
		t.Fatal(err)
	}
	expectClosed(t, chat)
	if err := primary.WriteJSON(map[string]string{"type": "ping"}); err != nil {
		t.Fatal(err)
	}
	read(primary, "pong")
	retry := dial("/chat?generation=" + key)
	defer retry.Close()
	history, _ := read(retry, "chatWelcome")["whispers"].([]interface{})
	if len(history) != 1 {
		t.Fatal("chat reconnect lost history")
	}
	replacement := dial("?split=1&cipher=hpke1")
	defer replacement.Close()
	read(replacement, "welcome")
	expectClosed(t, retry)
	stale := dial("/chat?generation=" + key)
	defer stale.Close()
	expectClosed(t, stale)
}

func expectClosed(t *testing.T, ws *websocket.Conn) {
	t.Helper()
	_, _, err := ws.ReadMessage()
	if err == nil {
		t.Fatal("unexpected data after chat invalidation")
	}
	if timeout, ok := err.(interface{ Timeout() bool }); ok && timeout.Timeout() {
		t.Fatal("chat socket stayed open")
	}
}

func TestPressureOnlyShedsTransientEffects(t *testing.T) {
	for _, kind := range []string{"typing", "reaction", "message", "request", "lyric", "delete"} {
		frame := map[string]interface{}{"type": "whisper", "kind": kind}
		if disposable(frame) != (kind == "typing" || kind == "reaction") {
			t.Fatalf("wrong pressure policy for %s", kind)
		}
	}
	if disposable(map[string]interface{}{"type": "whisper", "kind": "reaction", "target": "msg"}) {
		t.Fatal("targeted reaction must stay ordered")
	}
}
