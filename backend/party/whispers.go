package party

import (
	"crypto/ecdh"
	"encoding/base64"
	"regexp"
)

// Only authenticated room sockets receive these. Never include chat in a preview.
type Whisper struct {
	Recipient string            `json:"recipient,omitempty"`
	Dedicatee string            `json:"dedicatee,omitempty"`
	ClientID  string            `json:"clientId,omitempty"`
	SentAt    int64             `json:"sentAt,omitempty"`
	Avatar    *string           `json:"avatarUrl,omitempty"`
	Host      bool              `json:"host,omitempty"`
	Cover     *string           `json:"cover,omitempty"`
	Playing   string            `json:"playing,omitempty"`
	Song      string            `json:"song,omitempty"`
	Body       string            `json:"body"`
	Boxes      map[string]string `json:"boxes"`
	Epoch      string            `json:"epoch"`
	Generation string            `json:"generation,omitempty"`
	Type      string            `json:"type"`
	ID        string            `json:"id"`
	Kind      string            `json:"kind"`
	By        string            `json:"by"`
	Name      string            `json:"name"`
	Target    string            `json:"target,omitempty"`
	TrackID   string            `json:"trackId,omitempty"`
	Title     string            `json:"title,omitempty"`
	Artist    string            `json:"artist,omitempty"`
	Position  int64             `json:"position"`
	Burst     bool              `json:"burst,omitempty"`
}

var whisperID = regexp.MustCompile(`^[a-f0-9-]{36}$`)

// Chat keys are scoped to an authenticated membership. Neither keys nor
// encrypted history belong in the public party preview or playback welcome.
func (p *Party) ChatKeys() map[string]string {
	keys := make(map[string]string)
	for id, m := range p.Members {
		if m.ChatPublic != "" {
			keys[id] = m.ChatPublic
		}
	}
	return keys
}

func (p *Party) RegisterKey(m *Member, key string) bool {
	data, err := base64.StdEncoding.Strict().DecodeString(key)
	if err != nil || len(data) != 32 || base64.StdEncoding.EncodeToString(data) != key || p.Members[m.MemberId] != m {
		return false
	}
	// Reject low-order points before publishing them to every sender.
	curve := ecdh.X25519()
	public, err := curve.NewPublicKey(data)
	if err != nil {
		return false
	}
	probe, err := curve.NewPrivateKey(make([]byte, 32))
	if err != nil {
		return false
	}
	if _, err := probe.ECDH(public); err != nil {
		return false
	}
	for _, other := range p.Members {
		if other != m && other.ChatPublic == key {
			return false
		}
	}
	if m.ChatPublic != key {
		m.ChatPublic, p.ChatEpoch = key, randomHex(16)
	}
	return true
}

func (p *Party) HistoryFor(id string) []Whisper {
	history := make([]Whisper, 0, len(p.Whispers))
	for _, w := range p.Whispers {
		if w.Boxes[id] != "" {
			history = append(history, w)
		}
	}
	return history
}

// Check the routing envelope only. A 32-byte content key wrapped with
// X25519 HPKE has a 32-byte encapsulation and a 16-byte authentication tag.
func (p *Party) Whisper(m *Member, raw map[string]interface{}, now int64) (Whisper, bool) {
	if p.Members[m.MemberId] != m || !m.Connected || m.ChatPublic == "" || !m.spendChat(now) {
		return Whisper{}, false
	}
	field := func(k string) string { v, _ := raw[k].(string); return v }
	w := Whisper{
		Type: field("type"), Kind: field("kind"), ClientID: field("clientId"), ID: randomHex(8),
		By: m.MemberId, Name: m.DisplayName, Avatar: m.AvatarUrl, Host: m.IsHost, SentAt: now,
		Body: field("body"), Epoch: field("epoch"), Generation: field("generation"),
		Recipient: field("recipient"), Target: field("target"), Position: -1,
		Boxes: make(map[string]string),
	}
	w.Burst, _ = raw["burst"].(bool)
	if w.Epoch != p.ChatEpoch || !whisperID.MatchString(w.ClientID) || len(w.Body) > 6000 ||
		raw["text"] != nil || raw["title"] != nil || raw["artist"] != nil {
		return Whisper{}, false
	}
	payload, err := base64.StdEncoding.Strict().DecodeString(w.Body)
	if err != nil || len(payload) < 29 {
		return Whisper{}, false
	}
	boxes, ok := raw["boxes"].(map[string]interface{})
	if !ok || len(boxes) == 0 || len(boxes) > len(p.Members) {
		return Whisper{}, false
	}
	for id, value := range boxes {
		box, _ := value.(string)
		data, err := base64.StdEncoding.Strict().DecodeString(box)
		if err != nil || len(data) != 80 || len(box) != 108 {
			return Whisper{}, false
		}
		w.Boxes[id] = box
	}
	if w.Type == "direct" {
		dst := p.Members[w.Recipient]
		if w.Kind != "direct" || !p.Social.Private || w.Generation != p.Social.Generation ||
			dst == nil || dst == m || !dst.Connected || dst.ChatPublic == "" ||
			len(boxes) != 2 || w.Boxes[m.MemberId] == "" || w.Boxes[w.Recipient] == "" {
			return Whisper{}, false
		}
		return w, true
	}
	if w.Type != "whisper" || w.Generation != "" || (w.Kind != "lyric" && w.Recipient != "") {
		return Whisper{}, false
	}
	keys := p.ChatKeys()
	if len(keys) != len(boxes) {
		return Whisper{}, false
	}
	for id := range keys {
		if w.Boxes[id] == "" {
			return Whisper{}, false
		}
	}
	index := -1
	if w.Target != "" {
		for i, entry := range p.Whispers {
			if entry.ID == w.Target {
				index = i
				break
			}
		}
		if index < 0 {
			return Whisper{}, false
		}
	}
	switch w.Kind {
	case "typing", "reaction":
		return w, true
	case "delete":
		if index < 0 || (!m.IsHost && p.Whispers[index].By != m.MemberId) {
			return Whisper{}, false
		}
		p.Whispers = append(p.Whispers[:index], p.Whispers[index+1:]...)
		return w, true
	case "request":
		// Requested track details are encrypted until explicitly queued.
	case "message", "lyric":
		if w.Recipient != "" {
			dst := p.Members[w.Recipient]
			if dst == nil || dst == m {
				return Whisper{}, false
			}
			w.Dedicatee = dst.DisplayName
		}
		if w.Kind == "lyric" || field("trackId") != "" {
			t := p.Playback.Track
			if t == nil || t.VideoId != field("trackId") {
				return Whisper{}, false
			}
			w.Artist, w.Cover = t.Artist, t.ThumbnailUrl
			w.TrackID, w.Title, w.Position = t.VideoId, t.Title, p.Playback.PositionAt(now)
		}
	default:
		return Whisper{}, false
	}
	if t := p.Playback.Track; t != nil {
		w.Playing, w.Song = t.VideoId, t.Title
	}
	if len(p.Whispers) >= 40 {
		p.Whispers = p.Whispers[1:]
	}
	p.Whispers = append(p.Whispers, w)
	return w, true
}

func (m *Member) spendChat(now int64) bool {
	if now-m.whisperWindow >= 4000 {
		m.whisperWindow, m.whisperCount = now, 0
	}
	if m.whisperCount >= 8 {
		return false
	}
	m.whisperCount++
	return true
}
