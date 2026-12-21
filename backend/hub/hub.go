package hub

import (
	"encoding/json"
	"errors"
	"sync"
	"sync/atomic"
	"time"

	"github.com/gorilla/websocket"
)

const outboundQueueSize = 32

var errConnectionClosed = errors.New("websocket connection closed")

type outboundFrame struct {
	data       []byte
	closeAfter bool
	expires    time.Time
	queued     time.Time
}

// One writer per socket. Welcome, transport and queue frames share a FIFO.
// Chat has its own bounded FIFO. Only disposable effects may be dropped.
type SafeConn struct {
	playbackOnly bool
	conn     *websocket.Conn
	outbound chan outboundFrame
	social   chan outboundFrame
	effects  chan outboundFrame
	chatKey  string
	chat     atomic.Pointer[SafeConn]
	compact  bool
	done     chan struct{}
	close    sync.Once
}

func NewSafeConn(conn *websocket.Conn) *SafeConn {
	return newSafeConn(conn, false)
}

func newSafeConn(conn *websocket.Conn, compact bool) *SafeConn {
	s := &SafeConn{
		conn: conn, compact: compact, done: make(chan struct{}),
		outbound: make(chan outboundFrame, outboundQueueSize),
		social:   make(chan outboundFrame, outboundQueueSize),
		effects:  make(chan outboundFrame, 12),
	}
	go s.writeFrames()
	return s
}

func (s *SafeConn) WriteJSON(v interface{}) error {
	data, err := json.Marshal(v)
	if err != nil {
		return err
	}
	return s.enqueue(outboundFrame{data: data})
}

func (s *SafeConn) Done() <-chan struct{} { return s.done }

func (s *SafeConn) Close() error {
	var err error
	s.close.Do(func() {
		close(s.done)
		s.closeChat()
		err = s.conn.Close()
	})
	return err
}

func (s *SafeConn) enqueue(frame outboundFrame) error {
	frame.queued = time.Now()
	return s.offer(s.outbound, frame)
}

func (s *SafeConn) WriteSocial(v interface{}) error {
	data, err := json.Marshal(v)
	if err != nil {
		return err
	}
	return s.offer(s.social, outboundFrame{data: data})
}

func (s *SafeConn) offer(queue chan outboundFrame, frame outboundFrame) error {
	select {
	case <-s.done:
		return errConnectionClosed
	default:
	}
	select {
	case queue <- frame:
		return nil
	default:
		if !frame.expires.IsZero() {
			dropped.Add(1)
			return nil
		}
		// Reconnection gets a fresh snapshot instead of replaying stale controls.
		_ = s.Close()
		return errConnectionClosed
	}
}

var dropped, delayed, batched atomic.Uint64

// DrainCounters returns interval counts for the server log.
func DrainCounters() (uint64, uint64, uint64) {
	return dropped.Swap(0), delayed.Swap(0), batched.Swap(0)
}

func (s *SafeConn) write(frame outboundFrame) bool {
	now := time.Now()
	if !frame.expires.IsZero() && now.After(frame.expires) {
		dropped.Add(1)
		return true
	}
	if !frame.queued.IsZero() && now.Sub(frame.queued) > 100*time.Millisecond {
		delayed.Add(1)
	}
	_ = s.conn.SetWriteDeadline(now.Add(5 * time.Second))
	return s.conn.WriteMessage(websocket.TextMessage, frame.data) == nil && !frame.closeAfter
}

// Prefer already queued playback before selecting any lower priority work.
func (s *SafeConn) next() (outboundFrame, bool) {
	select {
	case <-s.done:
		return outboundFrame{}, false
	case frame := <-s.outbound:
		return frame, true
	default:
	}
	select {
	case <-s.done:
		return outboundFrame{}, false
	case frame := <-s.outbound:
		return frame, true
	case frame := <-s.social:
		return frame, true
	case frame := <-s.effects:
		if !s.compact || time.Now().After(frame.expires) {
			return frame, true
		}
		return s.reactionBatch(frame)
	}
}

// Never sleep the socket writer for a batch. Controls and durable chat can
// interrupt the collection window. Only untargeted emoji use this path.
func (s *SafeConn) reactionBatch(first outboundFrame) (outboundFrame, bool) {
	events := []json.RawMessage{first.data}
	timer := time.NewTimer(45 * time.Millisecond)
	defer timer.Stop()
collect:
	for len(events) < cap(s.effects) {
		select {
		case <-s.done:
			return outboundFrame{}, false
		case <-timer.C:
			break collect
		case frame := <-s.outbound:
			if !s.write(frame) {
				return outboundFrame{}, false
			}
		case frame := <-s.social:
			if !s.write(frame) {
				return outboundFrame{}, false
			}
		case effect := <-s.effects:
			if time.Now().After(first.expires) {
				dropped.Add(uint64(len(events)))
				first = effect
				events = events[:0]
			}
			events = append(events, effect.data)
		}
	}
	if len(events) > 1 {
		first.data, _ = json.Marshal(map[string]interface{}{"type": "reactions", "events": events})
		batched.Add(uint64(len(events) - 1))
	}
	return first, true
}

func (s *SafeConn) writeFrames() {
	defer s.Close()
	for {
		frame, ok := s.next()
		if !ok || !s.write(frame) {
			return
		}
	}
}

// Hub coordinates active WebSocket connections across rooms.
type Hub struct {
	mu      sync.RWMutex
	sockets map[string]map[string]*SafeConn // code -> memberId -> SafeConn
}

func NewHub() *Hub {
	return &Hub{
		sockets: make(map[string]map[string]*SafeConn),
	}
}

func (h *Hub) Attach(code, memberId string, conn *websocket.Conn, welcome ...interface{}) *SafeConn {
	return h.AttachClient(code, memberId, conn, false, welcome...)
}

func (h *Hub) AttachClient(code, memberId string, conn *websocket.Conn, compact bool, welcome ...interface{}) *SafeConn {
	return h.AttachPlayback(code, memberId, conn, compact, "", welcome...)
}

func (h *Hub) AttachPlayback(code, memberId string, conn *websocket.Conn, compact bool, key string, welcome ...interface{}) *SafeConn {
	sc := newSafeConn(conn, compact)
	sc.chatKey = key
	sc.playbackOnly = key == ""
	for _, frame := range welcome {
		_ = sc.WriteJSON(frame)
	}
	h.mu.Lock()
	room, ok := h.sockets[code]
	if !ok {
		room = make(map[string]*SafeConn)
		h.sockets[code] = room
	}
	prev := room[memberId]
	room[memberId] = sc
	h.mu.Unlock()

	// Close previous connection outside lock so it doesn't stall other parties
	if prev != nil && prev != sc {
		_ = prev.Close()
	}
	return sc
}

func (h *Hub) Detach(code, memberId string, sc *SafeConn) bool {
	h.mu.Lock()
	defer h.mu.Unlock()

	room, ok := h.sockets[code]
	if !ok || room[memberId] != sc {
		return false
	}
	delete(room, memberId)
	if len(room) == 0 {
		delete(h.sockets, code)
	}
	return true
}

func (h *Hub) DropParty(code string) {
	h.mu.Lock()
	room := h.sockets[code]
	delete(h.sockets, code)
	h.mu.Unlock()

	if room != nil {
		for _, sc := range room {
			_ = sc.Close()
		}
	}
}

// Send the standard service-restart close code using a shared deadline. One
// stalled peer cannot extend the shutdown deadline for every other socket.
func (h *Hub) CloseForRestart() {
 h.mu.RLock()
 targets := make([]*SafeConn,0)
 for _, room := range h.sockets {
  for _, sc := range room { targets=append(targets,sc) }
 }
 h.mu.RUnlock()
 deadline:=time.Now().Add(750*time.Millisecond)
 payload:=websocket.FormatCloseMessage(websocket.CloseServiceRestart,"Sonora is restarting")
 for _,sc:=range targets {
  if chat:=sc.chat.Load();chat!=nil { _=chat.conn.WriteControl(websocket.CloseMessage,payload,deadline) }
  _=sc.conn.WriteControl(websocket.CloseMessage,payload,deadline)
  _=sc.Close()
 }
}

func (h *Hub) MembersOnline(code string) []string {
	h.mu.RLock()
	defer h.mu.RUnlock()

	room := h.sockets[code]
	if room == nil {
		return nil
	}
	members := make([]string, 0, len(room))
	for mid := range room {
		members = append(members, mid)
	}
	return members
}

// ConnectionCount returns the number of playback transports, not member identities.
func (h *Hub) ConnectionCount() int {
	h.mu.RLock()
	defer h.mu.RUnlock()
	count := 0
	for _, room := range h.sockets { count += len(room) }
	return count
}

func (h *Hub) ActiveCodes() []string {
	h.mu.RLock()
	defer h.mu.RUnlock()

	codes := make([]string, 0, len(h.sockets))
	for c := range h.sockets {
		codes = append(codes, c)
	}
	return codes
}

func (h *Hub) SendAndClose(code, memberId string, payload interface{}) {
	h.mu.RLock()
	room := h.sockets[code]
	var target *SafeConn
	if room != nil {
		target = room[memberId]
	}
	h.mu.RUnlock()

	if target != nil {
		target.closeChat()
		data, err := json.Marshal(payload)
		if err != nil {
			_ = target.Close()
			return
		}
		_ = target.enqueue(outboundFrame{data: data, closeAfter: true})
	}
}

func (h *Hub) targets(code, skipMemberId string) []*SafeConn {
	h.mu.RLock()
	room := h.sockets[code]
	if len(room) == 0 {
		h.mu.RUnlock()
		return nil
	}
	targets := make([]*SafeConn, 0, len(room))
	for mid, sc := range room {
		if mid != skipMemberId {
			targets = append(targets, sc)
		}
	}
	h.mu.RUnlock()
	return targets
}

func (h *Hub) Broadcast(code string, payload interface{}, skipMemberId string) {
	targets := h.targets(code, skipMemberId)
	if len(targets) == 0 {
		return
	}
	data, err := json.Marshal(payload)
	if err != nil {
		return
	}
	for _, sc := range targets {
		_ = sc.enqueue(outboundFrame{data: data})
	}
}

// SendTo queues a frame only for the named member of this room.
func (h *Hub) SendTo(code, memberID string, payload interface{}) bool {
	h.mu.RLock()
	sc := h.sockets[code][memberID]
	h.mu.RUnlock()
	sc = sc.socialTarget()
	return sc != nil && sc.WriteSocial(payload) == nil
}

// BroadcastSocial encodes each protocol variant at most once per room.
// A nil patch means all clients receive the same frame.
func (h *Hub) BroadcastSocial(code string, full, patch interface{}, effect string) {
	var legacy, compact []byte
	for _, primary := range h.targets(code, "") {
		sc := primary.socialTarget()
		if sc == nil {
			continue
		}
		buf, value := &legacy, full
		if sc.compact && patch != nil {
			buf, value = &compact, patch
		}
		if *buf == nil {
			data, err := json.Marshal(value)
			if err != nil {
				return
			}
			*buf = data
		}
		frame := outboundFrame{data: *buf}
		switch effect {
		case "typing":
			if len(sc.social) >= 8 {
				dropped.Add(1)
				continue
			}
			frame.expires = time.Now().Add(750 * time.Millisecond)
		case "reaction":
			frame.expires = time.Now().Add(time.Second)
			_ = sc.offer(sc.effects, frame)
			continue
		}
		_ = sc.offer(sc.social, frame)
	}
}

// An unattached split client recovers room history on chat welcome. Never
// redirect its traffic back to the playback connection during retries.
func (s *SafeConn) socialTarget() *SafeConn {
	if s == nil || s.playbackOnly {
		return nil
	}
	if s.chatKey == "" {
		return s
	}
	return s.chat.Load()
}

func (s *SafeConn) closeChat() {
	if chat := s.chat.Swap(nil); chat != nil {
		_ = chat.Close()
	}
}

// The authenticated member and playback generation must both match.
// The caller holds the room lock across snapshot creation and attachment.
func (h *Hub) AttachChat(code, id, key string, conn *websocket.Conn, welcome interface{}) *SafeConn {
	h.mu.RLock()
	defer h.mu.RUnlock()
	primary := h.sockets[code][id]
	if primary == nil || key == "" || primary.chatKey != key {
		return nil
	}
	chat := newSafeConn(conn, true)
	if err := chat.WriteJSON(welcome); err != nil {
		_ = chat.Close()
		return nil
	}
	if previous := primary.chat.Swap(chat); previous != nil {
		_ = previous.Close()
	}
	select {
	case <-primary.done:
		primary.closeChat()
		return nil
	default:
		return chat
	}
}

func (h *Hub) DetachChat(code, id string, chat *SafeConn) {
	h.mu.RLock()
	defer h.mu.RUnlock()
	if primary := h.sockets[code][id]; primary != nil {
		primary.chat.CompareAndSwap(chat, nil)
	}
}

func (h *Hub) Current(code, id string, sc *SafeConn) bool {
	h.mu.RLock()
	defer h.mu.RUnlock()
	primary := h.sockets[code][id]
	return primary != nil && (primary == sc || primary.chat.Load() == sc)
}
