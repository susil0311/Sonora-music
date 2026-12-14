package party

import (
	"crypto/ecdh"
	"crypto/rand"
	"encoding/base64"
	"testing"
)

func testBox(p *Party, kind string) map[string]interface{} {
	boxes := make(map[string]interface{})
	for id := range p.ChatKeys() {
		boxes[id] = base64.StdEncoding.EncodeToString(make([]byte, 80))
	}
	return map[string]interface{}{
		"type": "whisper", "kind": kind, "epoch": p.ChatEpoch, "boxes": boxes,
		"clientId": "12345678-1234-4567-89ab-123456789012",
		"body": base64.StdEncoding.EncodeToString(make([]byte, 35)),
	}
}

func TestEncryptedAudience(t *testing.T) {
	p := NewParty("TEST01")
	add := func(id string) *Member {
		m := &Member{MemberId: id, Connected: true}
		p.Members[id] = m
		key, err := ecdh.X25519().GenerateKey(rand.Reader)
		if err != nil || !p.RegisterKey(m, base64.StdEncoding.EncodeToString(key.PublicKey().Bytes())) {
			t.Fatal("registration")
		}
		return m
	}
	a := add("a")
	old := testBox(p, "message")
	first, ok := p.Whisper(a, old, 5000)
	if !ok {
		t.Fatal("valid envelope")
	}
	b := add("b")
	if p.RegisterKey(b, a.ChatPublic) || p.RegisterKey(b, base64.StdEncoding.EncodeToString(make([]byte, 32))) {
		t.Fatal("duplicate or low-order key")
	}
	if _, ok := p.Whisper(a, old, 5000); ok || len(p.HistoryFor("b")) != 0 || len(p.HistoryFor("a")) != 1 {
		t.Fatal("old audience")
	}
	raw := testBox(p, "message")
	raw["text"] = "plaintext"
	if _, ok := p.Whisper(a, raw, 5000); ok {
		t.Fatal("plaintext accepted")
	}
	delete(raw, "text")
	delete(raw["boxes"].(map[string]interface{}), "b")
	if _, ok := p.Whisper(a, raw, 5000); ok {
		t.Fatal("missing recipient")
	}
	del := testBox(p, "delete")
	del["target"] = first.ID
	if _, ok := p.Whisper(b, del, 5000); ok {
		t.Fatal("guest deleted another member's message")
	}
	if _, ok := p.Whisper(a, del, 5000); !ok || len(p.Whispers) != 0 {
		t.Fatal("sender delete")
	}
	for i := int64(1); i <= 41; i++ {
		if _, ok := p.Whisper(a, testBox(p, "message"), 5000+i*4000); !ok {
			t.Fatal("send")
		}
	}
	if len(p.Whispers) != 40 {
		t.Fatal("history limit")
	}
	for i := 0; i < 8; i++ {
		if _, ok := p.Whisper(a, testBox(p, "typing"), 169000); ok != (i < 7) {
			t.Fatal("rate limit")
		}
	}
}
