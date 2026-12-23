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
	queued     time.Time
}

// One writer per socket. Welcome, transport and queue frames share a FIFO.
type SafeConn struct {
	conn     *websocket.Conn
	outbound chan outboundFrame
	done     chan struct{}
	close    sync.Once
}

func NewSafeConn(conn *websocket.Conn) *SafeConn {
	return newSafeConn(conn)
}

func newSafeConn(conn *websocket.Conn) *SafeConn {
	s := &SafeConn{
		conn: conn, done: make(chan struct{}),
		outbound: make(chan outboundFrame, outboundQueueSize),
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
		err = s.conn.Close()
	})
	return err
}

func (s *SafeConn) enqueue(frame outboundFrame) error {
	frame.queued = time.Now()
	return s.offer(s.outbound, frame)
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
		// Reconnection gets a fresh snapshot instead of replaying stale controls.
		_ = s.Close()
		return errConnectionClosed
	}
}

var delayed atomic.Uint64

// DrainCounters returns interval counts for the server log.
func DrainCounters() uint64 {
	return delayed.Swap(0)
}

func (s *SafeConn) write(frame outboundFrame) bool {
	now := time.Now()
	if !frame.queued.IsZero() && now.Sub(frame.queued) > 100*time.Millisecond {
		delayed.Add(1)
	}
	_ = s.conn.SetWriteDeadline(now.Add(5 * time.Second))
	return s.conn.WriteMessage(websocket.TextMessage, frame.data) == nil && !frame.closeAfter
}

// Prefer already queued playback before selecting any lower priority work.
func (s *SafeConn) next() (outboundFrame, bool) {
 select {
 case <-s.done: return outboundFrame{}, false
 case frame := <-s.outbound: return frame, true
 }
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
	sc := newSafeConn(conn)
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

func (h *Hub) Current(code, id string, sc *SafeConn) bool {
	h.mu.RLock()
	defer h.mu.RUnlock()
	primary := h.sockets[code][id]
	return primary == sc && sc != nil
}
