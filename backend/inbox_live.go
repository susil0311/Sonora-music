package main

import (
 "crypto/sha256"
 "encoding/hex"
 "net/http"
 "os"
 "time"
 "github.com/gorilla/websocket"
)

var inboxSockets=map[string]map[chan bool]bool{}
var inboxTyping=map[string]int64{}
var inboxBurst=newIPRateLimiter(time.Minute,35,4096)
func inboxSignal(name string) {
 for c:=range inboxSockets[name]{select{case c<-true:default:}}
}
func inboxLive(w http.ResponseWriter,r *http.Request){
 name:=r.Header.Get("X-Sonora-User")
 token:=r.Header.Get("X-Sonora-Inbox")
 if !socialName.MatchString(name)|| !socialSecret.MatchString(token)|| !socialLimit.Allow(clientIP(r)){w.WriteHeader(403);return}
 h:=sha256.Sum256([]byte(token))
 socialLock.Lock()
 d:=socialData{map[string]*socialUser{},map[string][]socialLetter{}}
 tx,e:=inboxLoad(os.Getenv("SONORA_INBOX_FILE"),name,"",name+":",&d)
 if tx!=nil{tx.Rollback()}
 if e!=nil||d.Users[name]==nil||d.Users[name].Auth!=hex.EncodeToString(h[:])||len(inboxSockets[name])>=4{
  socialLock.Unlock();w.WriteHeader(403);return
 }
 if inboxSockets[name]==nil{inboxSockets[name]=map[chan bool]bool{}}
 c:=make(chan bool,1)
 inboxSockets[name][c]=true
 socialLock.Unlock()
 defer func(){socialLock.Lock();delete(inboxSockets[name],c);if len(inboxSockets[name])==0{delete(inboxSockets,name)};socialLock.Unlock()}()
 up:=websocket.Upgrader{HandshakeTimeout:5*time.Second}
 ws,e:=up.Upgrade(w,r,nil)
 if e!=nil{return}
 defer ws.Close()
 ws.SetReadLimit(128)
 ws.SetReadDeadline(time.Now().Add(65*time.Second))
 ws.SetPongHandler(func(string)error{return ws.SetReadDeadline(time.Now().Add(65*time.Second))})
 done:=make(chan bool)
 go func(){defer close(done);for{if _,_,e:=ws.ReadMessage();e!=nil{return}}}()
 tick:=time.NewTicker(25*time.Second)
 defer tick.Stop()
 cSignal:=func()error{ws.SetWriteDeadline(time.Now().Add(5*time.Second));return ws.WriteMessage(websocket.TextMessage,[]byte("sync"))}
 if cSignal()!=nil{return}
 for{
  select{
  case <-done:return
  case _,ok:=<-c:if !ok || cSignal()!=nil{return}
  case <-tick.C:if ws.WriteControl(websocket.PingMessage,nil,time.Now().Add(5*time.Second))!=nil{return}
  }
 }
}
