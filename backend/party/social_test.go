package party

import "testing"

func TestHostPrivateChatAndVoting(t *testing.T) {
	p := NewParty("TEST01")
	host := &Member{MemberId: "h", IsHost: true, Connected: true}
	guest := &Member{MemberId: "g", Connected: true}
	p.Members["h"], p.Members["g"] = host, guest
	host.ChatPublic, guest.ChatPublic, p.ChatEpoch = "host", "guest", "epoch"
	sendDirect := func() (Whisper, bool) {
		raw := testBox(p, "direct")
		raw["type"], raw["recipient"], raw["generation"] = "direct", "h", p.Social.Generation
		return p.Whisper(guest, raw, 5000)
	}
	action := func(m *Member, name, value string) bool {
		return p.SocialAction(m, map[string]interface{}{"action": name, "value": value})
	}
	if _, ok := sendDirect(); ok || action(guest, "privateChat", "true") {
		t.Fatal("private chat must require host opt-in")
	}
	if !action(host, "privateChat", "true") {
		t.Fatal("host toggle")
	}
	first := p.Social.Generation
	if dm, ok := sendDirect(); !ok || dm.Recipient != "h" || dm.By != "g" || len(p.Whispers) != 0 {
		t.Fatal("direct routing")
	}
	action(host, "privateChat", "false")
	if _, ok := sendDirect(); ok || first == p.Social.Generation {
		t.Fatal("revoked direct chat")
	}
	q := p.Playback
	q.Queue = []*Track{{VideoId: "current"}, {VideoId: "a"}, {VideoId: "b"}}
	q.QueueIndex, q.Track, q.PositionMs = 0, q.Queue[0], 5000
	if action(guest, "democracy", "true") || action(guest, "vote", "current") {
		t.Fatal("unauthorized change")
	}
	if !action(guest, "vote", "b") || q.Queue[1].VideoId != "a" {
		t.Fatal("suggestion changed playback order")
	}
	action(host, "democracy", "true")
	if q.Queue[1].VideoId != "b" || q.Queue[0] != q.Track || q.PositionMs != 5000 || q.QueueSeq != 1 {
		t.Fatal("ranking should change only upcoming queue")
	}
	if action(guest, "poll", "next") || !action(host, "poll", "next") {
		t.Fatal("poll ownership")
	}
	ballot := map[string]interface{}{"action": "ballot", "value": "a", "pollId": p.Social.PollID}
	if !p.SocialAction(guest, ballot) || p.Social.Ballots["g"] != "a" {
		t.Fatal("ballot missing")
	}
	action(host, "poll", "close")
	if p.SocialAction(guest, ballot) {
		t.Fatal("closed poll")
	}
}
