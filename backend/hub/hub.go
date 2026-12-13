package hub

import (
	"encoding/json"
	"errors"
	"sync"
	"time"

	"github.com/gorilla/websocket"
)

const outboundQueueSize = 32

var errConnectionClosed = errors.New("websocket connection closed")

type outboundFrame struct {
	data       []byte
	closeAfter bool
}

// SafeConn uses one ordered writer so a slow socket never holds a room lock.
type SafeConn struct {
	conn     *websocket.Conn
	outbound chan outboundFrame
	done     chan struct{}
	close    sync.Once
}

func NewSafeConn(conn *websocket.Conn) *SafeConn {
	s := &SafeConn{conn: conn, outbound: make(chan outboundFrame, outboundQueueSize), done: make(chan struct{})}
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

func (s *SafeConn) Close() error {
	var err error
	s.close.Do(func() {
		close(s.done)
		err = s.conn.Close()
	})
	return err
}

func (s *SafeConn) enqueue(frame outboundFrame) error {
	select {
	case <-s.done:
		return errConnectionClosed
	default:
	}
	select {
	case s.outbound <- frame:
		return nil
	default:
		// Reconnection gets a fresh snapshot instead of replaying stale controls.
		_ = s.Close()
		return errConnectionClosed
	}
}

func (s *SafeConn) writeFrames() {
	defer s.Close()
	for {
		select {
		case <-s.done:
			return
		case frame := <-s.outbound:
			_ = s.conn.SetWriteDeadline(time.Now().Add(5 * time.Second))
			if err := s.conn.WriteMessage(websocket.TextMessage, frame.data); err != nil || frame.closeAfter {
				return
			}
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
	sc := NewSafeConn(conn)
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

func (h *Hub) Broadcast(code string, payload interface{}, skipMemberId string) {
	h.mu.RLock()
	room := h.sockets[code]
	if room == nil || len(room) == 0 {
		h.mu.RUnlock()
		return
	}
	targets := make([]*SafeConn, 0, len(room))
	for mid, sc := range room {
		if mid != skipMemberId {
			targets = append(targets, sc)
		}
	}
	h.mu.RUnlock()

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
	return sc != nil && sc.WriteJSON(payload) == nil
}
