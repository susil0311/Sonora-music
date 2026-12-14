package main

import (
	"runtime"
	"sync/atomic"
	"time"

	"github.com/gorilla/websocket"
	"github.com/susil0311/Sonora-music/backend/config"
	"github.com/susil0311/Sonora-music/backend/hub"
	"github.com/susil0311/Sonora-music/backend/party"
)

// Limit concurrent chat work across rooms. One FIFO consumer per chat
// connection preserves sender ordering without blocking the playback reader.
var chatSlots = make(chan struct{}, max(2, runtime.GOMAXPROCS(0)))
var chatOpens, shedEffects, chatBacklogs atomic.Uint64

func isSocial(kind string) bool {
	return kind == "directAck" || kind == "social" || kind == "direct" || kind == "whisper"
}

func disposable(frame map[string]interface{}) bool {
	if frame["type"] != "whisper" {
		return false
	}
	return frame["kind"] == "typing" || (frame["kind"] == "reaction" &&
		(frame["target"] == nil || frame["target"] == ""))
}

type chatJob struct {
	frame   map[string]interface{}
	arrived time.Time
}

func serveChat(p *party.Party, member *party.Member, sc *hub.SafeConn, conn *websocket.Conn) {
	chatOpens.Add(1)
	jobs := make(chan chatJob, 16)
	stop := make(chan struct{})
	defer close(stop)
	go func() {
		for {
			select {
			case <-stop:
				return
			case job := <-jobs:
				if disposable(job.frame) && (time.Since(job.arrived) > 500*time.Millisecond || len(chatSlots) == cap(chatSlots)) {
					shedEffects.Add(1)
					continue
				}
				select {
				case <-stop:
					return
				case chatSlots <- struct{}{}:
				}
				handleSocketFrame(p, member, sc, job.frame)
				<-chatSlots
			}
		}
	}()

	// OkHttp already sends WebSocket pings. Quiet rooms need no app heartbeat.
	refresh := func() {
		_ = conn.SetReadDeadline(time.Now().Add(time.Duration(config.ConnectionIdleMs) * time.Millisecond))
	}
	pong := conn.PingHandler()
	conn.SetPingHandler(func(data string) error {
		refresh()
		return pong(data)
	})
	for {
		var frame map[string]interface{}
		if conn.ReadJSON(&frame) != nil {
			return
		}
		refresh()
		kind, _ := frame["type"].(string)
		if !isSocial(kind) {
			return
		}
		if len(jobs) >= cap(jobs)/2 && disposable(frame) {
			shedEffects.Add(1)
			continue
		}
		job := chatJob{frame, time.Now()}
		select {
		case jobs <- job:
		default:
			// Backpressure durable messages. Only the chat reader waits.
			chatBacklogs.Add(1)
			select {
			case jobs <- job:
			case <-sc.Done():
				return
			}
		}
	}
}
