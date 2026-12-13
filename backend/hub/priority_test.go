package hub

import (
	"encoding/json"
	"testing"
)

func queuedClient(compact bool) *SafeConn {
	return &SafeConn{
		outbound: make(chan outboundFrame, 32),
		social:   make(chan outboundFrame, 32),
		effects:  make(chan outboundFrame, 12),
		done:     make(chan struct{}),
		compact:  compact,
	}
}

func TestPlaybackBypassesChatInOrder(t *testing.T) {
	s := queuedClient(true)
	s.WriteSocial("message")
	s.WriteJSON("queue")
	s.WriteJSON("state")
	for _, want := range []string{`"queue"`, `"state"`, `"message"`} {
		f, ok := s.next()
		if !ok || string(f.data) != want {
			t.Fatalf("want %s, got %s", want, f.data)
		}
	}
}

func TestMixedClientsAndReactionOverflow(t *testing.T) {
	h := NewHub()
	old, current := queuedClient(false), queuedClient(true)
	h.sockets["room"] = map[string]*SafeConn{"old": old, "current": current}
	h.BroadcastSocial("room", "snapshot", "patch", "")
	if string((<-old.social).data) != `"snapshot"` || string((<-current.social).data) != `"patch"` {
		t.Fatal("incorrect protocol variant")
	}
	for i := 0; i < 20; i++ {
		h.BroadcastSocial("room", map[string]string{"kind": "reaction"}, nil, "reaction")
	}
	if len(current.effects) != 12 || len(old.effects) != 12 {
		t.Fatal("effect queues must be bounded")
	}
	f, ok := current.next()
	var batch struct {
		Events []json.RawMessage `json:"events"`
	}
	if !ok || json.Unmarshal(f.data, &batch) != nil || len(batch.Events) != 12 {
		t.Fatalf("unexpected batch %s", f.data)
	}
	if single, ok := old.next(); !ok || string(single.data) != `{"kind":"reaction"}` {
		t.Fatal("legacy client received a batch")
	}
}

func TestTypingBackpressurePreservesMessages(t *testing.T) {
	h := NewHub()
	s := queuedClient(true)
	h.sockets["room"] = map[string]*SafeConn{"a": s}
	for i := 0; i < 50; i++ {
		h.BroadcastSocial("room", "typing", nil, "typing")
	}
	if len(s.social) != 8 || !h.SendTo("room", "a", "private") || len(s.social) != 9 {
		t.Fatal("typing crowded out a direct message")
	}
}
