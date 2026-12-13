package party

import "testing"

func TestWhisperRoom(t *testing.T) {
	p := NewParty("ABC123")
	host := &Member{MemberId: "h", IsHost: true, Connected: true}
	guest := &Member{MemberId: "g", Connected: true}
	p.Members["h"], p.Members["g"] = host, guest
	p.Playback.Track = &Track{VideoId: "abcdefghijk", Title: "Original"}
	p.Playback.PositionMs = 42000
	send := func(m *Member, raw map[string]interface{}, want bool) Whisper {
		t.Helper()
		w, ok := p.Whisper(m, raw, 50000)
		if ok != want {
			t.Fatalf("unexpected acceptance %v for %v", ok, raw)
		}
		return w
	}
	msg := send(host, map[string]interface{}{"kind": "lyric", "text": " line ", "by": "g", "trackId": "abcdefghijk"}, true)
	if msg.By != "h" || msg.Position != 42000 || msg.Text != "line" || msg.Title != "Original" {
		t.Fatal(msg)
	}
	remove := map[string]interface{}{"kind": "delete", "target": msg.ID}
	send(guest, remove, false)
	send(guest, map[string]interface{}{"kind": "typing"}, true)
	send(guest, map[string]interface{}{"kind": "reaction", "text": "🔥"}, true)
	send(guest, map[string]interface{}{"kind": "lyric", "text": "x", "trackId": "wrong"}, false)
	send(guest, map[string]interface{}{"kind": "request", "trackId": "12345678901", "title": "Next"}, true)
	if len(p.Whispers) != 2 || p.Playback.Track.Title != "Original" || p.Playback.PositionMs != 42000 {
		t.Fatal("unexpected history or playback change")
	}
	remove["target"] = p.Whispers[1].ID
	send(host, remove, true)
	delete(p.Members, "g")
	send(guest, map[string]interface{}{"kind": "typing"}, false)
	if len(p.Whispers) != 1 {
		t.Fatal("moderation failed")
	}
}

func TestWhisperLimits(t *testing.T) {
	p := NewParty("ABC123")
	m := &Member{MemberId: "h", Connected: true}
	p.Members["h"] = m
	raw := map[string]interface{}{"kind": "message", "text": "hello"}
	for i := 0; i < 48; i++ {
		now := int64(4000 * (1 + i/8))
		if _, ok := p.Whisper(m, raw, now); !ok {
			t.Fatal(i)
		}
		if i%8 == 7 {
			if _, ok := p.Whisper(m, raw, now); ok {
				t.Fatal("rate limit bypassed")
			}
		}
	}
	if len(p.Whispers) != 40 {
		t.Fatal(len(p.Whispers))
	}
}

func TestWhisperProfileAndReactions(t *testing.T) {
	p := NewParty("ABC123")
	photo, cover := "https://example.com/me", "https://example.com/art"
	m := &Member{MemberId: "host", Connected: true, IsHost: true, AvatarUrl: &photo}
	p.Members[m.MemberId] = m
	p.Playback.Track = &Track{VideoId: "abcdefghijk", Title: "Title", Artist: "Artist", ThumbnailUrl: &cover}
	w, ok := p.Whisper(m, map[string]interface{}{
		"kind": "message", "trackId": "abcdefghijk", "text": "here", "avatarUrl": "spoof",
	}, 5000)
	if !ok || !w.Host || w.SentAt != 5000 || w.Avatar != &photo || w.Cover != &cover || w.Artist != "Artist" {
		t.Fatalf("wrong snapshot: %+v", w)
	}
	reaction := map[string]interface{}{"kind": "reaction", "text": "🔥", "target": w.ID}
	first, ok := p.Whisper(m, reaction, 5100)
	if !ok || first.Reactions["host"] != "🔥" {
		t.Fatal("missing reaction")
	}
	_, ok = p.Whisper(m, reaction, 5200)
	delete(p.Members, "host")
	if !ok || len(p.Whispers[0].Reactions) != 0 || first.Reactions["host"] != "🔥" || p.Whispers[0].Avatar != &photo {
		t.Fatal("incorrect toggle or lost profile")
	}
}
