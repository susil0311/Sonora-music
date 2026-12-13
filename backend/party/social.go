package party

import (
	"sort"
	"strings"
	"unicode/utf8"
)

// The caller holds the party lock. Never put direct messages in this snapshot.
type Social struct {
	Generation string                     `json:"generation"`
	Private    bool                       `json:"privateChat"`
	Democracy  bool                       `json:"democracy"`
	Pin        string                     `json:"pin"`
	Question   string                     `json:"question"`
	Options    []string                   `json:"options,omitempty"`
	Ballots    map[string]string          `json:"ballots,omitempty"`
	Votes      map[string]map[string]bool `json:"votes,omitempty"`
	Presence   map[string]string          `json:"presence,omitempty"`
	PollID     string                     `json:"pollId"`
}

func (s *Social) forget(id string) {
	delete(s.Presence, id)
	delete(s.Ballots, id)
	for _, voters := range s.Votes {
		delete(voters, id)
	}
}

func (p *Party) Upcoming() []*Track {
	q := p.Playback
	if q.QueueIndex < 0 || q.QueueIndex >= len(q.Queue) || q.Track == nil || q.Queue[q.QueueIndex].VideoId != q.Track.VideoId {
		return nil
	}
	return q.Queue[q.QueueIndex+1:]
}

func (p *Party) PruneSocial() bool {
	changed := false
	for id := range p.Social.Votes {
		found := false
		for _, t := range p.Upcoming() {
			if id == t.VideoId {
				found = true
				break
			}
		}
		if !found {
			delete(p.Social.Votes, id)
			changed = true
		}
	}
	if p.Social.Pin == "" {
		return changed
	}
	for _, w := range p.Whispers {
		if w.ID == p.Social.Pin {
			return changed
		}
	}
	p.Social.Pin = ""
	return true
}

func (p *Party) rank(m *Member) {
	q := p.Upcoming()
	if !p.Social.Democracy || len(q) < 2 {
		return
	}
	weight := func(t *Track) int { return len(p.Social.Votes[t.VideoId]) }
	ahead := func(i, j int) bool { return weight(q[i]) > weight(q[j]) }
	if !sort.SliceIsSorted(q, ahead) {
		sort.SliceStable(q, ahead)
		p.Playback.touchQueue(&m.MemberId)
	}
}

func (p *Party) SocialAction(m *Member, frame map[string]interface{}) bool {
	if p.Members[m.MemberId] != m || !m.Connected {
		return false
	}
	s := &p.Social
	action, _ := frame["action"].(string)
	value, _ := frame["value"].(string)
	switch action {
	case "presence":
		if value != "listening" && value != "buffering" && value != "paused" {
			return false
		}
		if s.Presence == nil {
			s.Presence = make(map[string]string)
		}
		s.Presence[m.MemberId] = value
	case "vote":
		for _, t := range p.Upcoming() {
			if t.VideoId != value {
				continue
			}
			if s.Votes == nil {
				s.Votes = make(map[string]map[string]bool)
			}
			if s.Votes[value] == nil {
				s.Votes[value] = make(map[string]bool)
			}
			voters := s.Votes[value]
			if voters[m.MemberId] {
				delete(voters, m.MemberId)
			} else {
				voters[m.MemberId] = true
			}
			p.rank(m)
			return true
		}
		return false
	case "ballot":
		if s.Question == "" || frame["pollId"] != s.PollID {
			return false
		}
		for _, option := range s.Options {
			if option == value {
				s.Ballots[m.MemberId] = option
				return true
			}
		}
		return false
	default:
		if !m.IsHost {
			return false
		}
		switch action {
		case "privateChat":
			if s.Private != (value == "true") {
				s.Generation = randomHex(8)
				s.Private = value == "true"
			}
		case "democracy":
			s.Democracy = value == "true"
			p.rank(m)
		case "pin":
			for _, w := range p.Whispers {
				if w.ID == value {
					s.Pin = value
					return true
				}
			}
			if value != "" {
				return false
			}
			s.Pin = ""
		case "poll":
			var options []string
			switch value {
			case "skip":
				options = []string{"Skip", "Keep playing"}
				s.Question = "Skip this song?"
			case "next":
				for _, t := range p.Upcoming() {
					if len(options) == 4 {
						break
					}
					title := strings.TrimSpace(t.Title)
					if title == "" {
						title = t.VideoId
					}
					unique := true
					for _, existing := range options {
						if title == existing {
							unique = false
						}
					}
					if unique {
						options = append(options, title)
					}
				}
				if len(options) < 2 {
					return false
				}
				s.Question = "What should we play next?"
			case "close":
				s.Question = ""
			default:
				return false
			}
			s.Options, s.Ballots, s.PollID = options, make(map[string]string), randomHex(8)
		default:
			return false
		}
	}
	return true
}

func (p *Party) Direct(m *Member, to, text string, now int64) (Whisper, bool) {
	dst := p.Members[to]
	text = strings.TrimSpace(text)
	if !p.Social.Private || p.Members[m.MemberId] != m || !m.Connected || dst == nil ||
		!dst.Connected || dst == m || text == "" || utf8.RuneCountInString(text) > 280 || !m.spendChat(now) {
		return Whisper{}, false
	}
	return Whisper{Type: "direct", ID: randomHex(8), Kind: "direct", By: m.MemberId, Name: m.DisplayName,
		Avatar: m.AvatarUrl, SentAt: now, Recipient: to, Text: text, Position: -1}, true
}
