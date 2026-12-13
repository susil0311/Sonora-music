package party

import (
	"regexp"
	"strings"
	"unicode/utf8"
)

// Only authenticated room sockets receive these. Never include chat in a preview.
type Whisper struct {
	Type     string `json:"type"`
	ID       string `json:"id"`
	Kind     string `json:"kind"`
	By       string `json:"by"`
	Name     string `json:"name"`
	Text     string `json:"text"`
	Target   string `json:"target,omitempty"`
	TrackID  string `json:"trackId,omitempty"`
	Title    string `json:"title,omitempty"`
	Artist   string `json:"artist,omitempty"`
	Position int64  `json:"position"`
	Burst    bool   `json:"burst,omitempty"`
}

var songID = regexp.MustCompile(`^[A-Za-z0-9_-]{11}$`)

// Caller holds the party lock. No chat action can mutate the playback queue.
func (p *Party) Whisper(m *Member, raw map[string]interface{}, now int64) (Whisper, bool) {
	if p.Members[m.MemberId] != m || !m.Connected {
		return Whisper{}, false
	}
	if now-m.whisperWindow >= 4000 {
		m.whisperWindow, m.whisperCount = now, 0
	}
	if m.whisperCount >= 8 {
		return Whisper{}, false
	}
	m.whisperCount++
	field := func(key string) string {
		value, _ := raw[key].(string)
		return strings.Join(strings.Fields(value), " ")
	}
	w := Whisper{Type: "whisper", ID: randomHex(8), Kind: field("kind"), By: m.MemberId, Name: m.DisplayName, Position: -1}
	w.Target = field("target")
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
	case "typing":
		return w, true
	case "delete":
		if index < 0 || (!m.IsHost && p.Whispers[index].By != m.MemberId) {
			return Whisper{}, false
		}
		p.Whispers = append(p.Whispers[:index], p.Whispers[index+1:]...)
		return w, true
	case "reaction":
		w.Text = field("text")
		w.Burst, _ = raw["burst"].(bool)
		switch w.Text {
		case "❤️", "🔥", "😭", "🫶", "✨", "🎶", "😂":
			return w, true
		}
		return Whisper{}, false
	case "request":
		w.TrackID, w.Title, w.Artist = field("trackId"), field("title"), field("artist")
		if !songID.MatchString(w.TrackID) || w.Title == "" || len(w.Title)+len(w.Artist) > 900 {
			return Whisper{}, false
		}
	case "message", "lyric":
		w.Text = field("text")
		if w.Text == "" || utf8.RuneCountInString(w.Text) > 280 {
			return Whisper{}, false
		}
		if w.Kind == "lyric" || field("trackId") != "" {
			t := p.Playback.Track
			if t == nil || t.VideoId != field("trackId") {
				return Whisper{}, false
			}
			w.TrackID, w.Title, w.Position = t.VideoId, t.Title, p.Playback.PositionAt(now)
		}
	default:
		return Whisper{}, false
	}
	if len(p.Whispers) >= 40 {
		p.Whispers = p.Whispers[1:]
	}
	p.Whispers = append(p.Whispers, w)
	return w, true
}
