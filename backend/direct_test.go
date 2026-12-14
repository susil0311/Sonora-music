package main

import (
	"crypto/ecdh"
	"crypto/rand"
	"encoding/base64"
	"encoding/json"
	"net/http"
	"strings"
	"testing"
	"time"

	"github.com/gorilla/websocket"
)

func TestPrivateDeliveryAcrossReconnect(t *testing.T) {
	ts := setupTestServer()
	defer ts.Close()
	endpoint := ts.URL + "/api/parties"
	join := func(path, body string) (string, string) {
		t.Helper()
		res, err := http.Post(endpoint+path, "application/json", strings.NewReader(body))
		if err != nil {
			t.Fatal(err)
		}
		defer res.Body.Close()
		var result struct{ Code, Token string }
		if err := json.NewDecoder(res.Body).Decode(&result); err != nil || result.Token == "" {
			t.Fatalf("join: %d %v", res.StatusCode, err)
		}
		return result.Code, result.Token
	}
	code, host := join("", `{"userId":"u1","deviceId":"d1","displayName":"Host"}`)
	_, guest := join("/"+code+"/join", `{"userId":"u2","deviceId":"d2","displayName":"Guest"}`)
	base := "ws" + strings.TrimPrefix(ts.URL, "http") + "/ws/parties/" + code
	read := func(ws *websocket.Conn, kind string) map[string]interface{} {
		t.Helper()
		for {
			var frame map[string]interface{}
			if err := ws.ReadJSON(&frame); err != nil {
				t.Fatalf("waiting for %s: %v", kind, err)
			}
			if frame["type"] == kind {
				return frame
			}
			if frame["type"] != "social" && frame["type"] != "members" {
				t.Fatalf("unexpected %v while waiting for %s", frame["type"], kind)
			}
		}
	}
	connect := func(token string) (string, func() *websocket.Conn) {
		t.Helper()
		key, err := ecdh.X25519().GenerateKey(rand.Reader)
		if err != nil {
			t.Fatal(err)
		}
		dial := func(path string) *websocket.Conn {
			ws, _, err := websocket.DefaultDialer.Dial(base+path, http.Header{
				"Authorization": {"Bearer " + token},
				"X-Sonora-Key":  {base64.StdEncoding.EncodeToString(key.PublicKey().Bytes())},
			})
			if err != nil {
				t.Fatal(err)
			}
			t.Cleanup(func() { ws.Close() })
			_ = ws.SetReadDeadline(time.Now().Add(10 * time.Second))
			return ws
		}
		hello := read(dial("?compact=1&split=1&cipher=hpke1"), "welcome")
		id := hello["you"].(map[string]interface{})["memberId"].(string)
		return id, func() *websocket.Conn { return dial("/chat?generation=" + hello["chatKey"].(string)) }
	}
	from, openHost := connect(host)
	to, openGuest := connect(guest)
	a := openHost()
	read(a, "chatWelcome")
	b := openGuest()
	read(b, "chatWelcome")
	if err := a.WriteJSON(map[string]string{"type": "social", "action": "privateChat", "value": "true"}); err != nil {
		t.Fatal(err)
	}
	var epoch, generation string
	for generation == "" {
		frame := read(a, "social")
		s := frame["social"].(map[string]interface{})
		if s["privateChat"] == true {
			generation = s["generation"].(string)
			epoch = frame["epoch"].(string)
		}
	}
	box := base64.StdEncoding.EncodeToString(make([]byte, 80))
	dm := map[string]interface{}{
		"type": "direct", "kind": "direct", "recipient": to, "generation": generation, "epoch": epoch,
		"clientId": "12345678-1234-4567-89ab-123456789012", "boxes": map[string]string{from: box, to: box},
		"body": base64.StdEncoding.EncodeToString(make([]byte, 35)),
	}
	if err := a.WriteJSON(dm); err != nil {
		t.Fatal(err)
	}
	id := read(b, "direct")["id"].(string)
	if read(a, "direct")["id"] != id {
		t.Fatal("echo mismatch")
	}
	if err := a.WriteJSON(dm); err != nil {
		t.Fatal(err)
	}
	if read(a, "directReceipt")["receipt"].(map[string]interface{})["delivered"] != false {
		t.Fatal("retry counted as delivery")
	}
	// A subsequent ordered social update must reach the guest without a second DM.
	if err := a.WriteJSON(map[string]string{"type": "social", "action": "presence", "value": "listening"}); err != nil {
		t.Fatal(err)
	}
	read(b, "socialPatch")
	read(a, "socialPatch")
	if err := b.WriteJSON(map[string]string{"type": "directAck", "sender": from, "id": id}); err != nil {
		t.Fatal(err)
	}
	if read(a, "directReceipt")["receipt"].(map[string]interface{})["delivered"] != true {
		t.Fatal("missing acknowledgement")
	}
	a.Close()
	welcome := read(openHost(), "chatWelcome")
	rows := welcome["receipts"].([]interface{})
	if len(rows) != 1 || rows[0].(map[string]interface{})["id"] != id || len(welcome["whispers"].([]interface{})) != 0 {
		t.Fatal("reconnect lost receipt or leaked DM to room")
	}
}
