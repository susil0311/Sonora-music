package main

import (
 "crypto/sha256"
 "encoding/hex"
 "encoding/json"
 "errors"
 "net/http"
 "os"
 "path/filepath"
 "regexp"
 "sync"
 "time"
)

// Small, single-process deployment. Commit each mutation before acknowledging it.
type socialUser struct {
 Key, Auth, Topic string
 Links map[string]string
}
type socialLetter struct { From, To, Body string }
type socialData struct {
 Users map[string]*socialUser
 Mail map[string][]socialLetter
}
var socialName = regexp.MustCompile("^[a-z][a-z0-9_]{2,23}$")
var socialSecret = regexp.MustCompile("^[a-f0-9]{64}$")
var socialLock sync.Mutex
var socialLimit = newIPRateLimiter(time.Minute, 90, 4096)
var socialSignup = newIPRateLimiter(time.Hour, 10, 4096)
var socialPush = &http.Client{Timeout: 5*time.Second, CheckRedirect:func(*http.Request, []*http.Request) error{return http.ErrUseLastResponse}}

func socialNotify(topic string) {
 if !socialSecret.MatchString(topic) {return}
 req, err := http.NewRequest("POST","https://ntfy.sh/"+topic,nil)
 if err!=nil{return}
 req.Header.Set("Title","Sonora Whispers")
 req.Header.Set("Message","New activity in your inbox")
 if resp,err:=socialPush.Do(req);err==nil {resp.Body.Close()}
}
func socialSave(file string,d socialData) error {
 f,e:=os.CreateTemp(filepath.Dir(file),".whispers-*")
 if e!=nil{return e}
 defer os.Remove(f.Name())
 e=json.NewEncoder(f).Encode(d)
 if e==nil {e=f.Sync()}
 if closeErr:=f.Close();e==nil{e=closeErr}
 if e!=nil{return e}
 return os.Rename(f.Name(),file)
}
func socialAPI(w http.ResponseWriter,r *http.Request) {
 w.Header().Set("Cache-Control","no-store")
 file:=os.Getenv("SONORA_INBOX_FILE")
 fail:=func(code int){http.Error(w,http.StatusText(code),code)}
 if file=="" {fail(503);return}
 if !socialLimit.Allow(clientIP(r)){fail(429);return}
 var q struct{ Action,Name,Peer,Key,Body,Topic string }
 if json.NewDecoder(http.MaxBytesReader(w,r.Body,24576)).Decode(&q)!=nil || !socialName.MatchString(q.Name){fail(400);return}
 token:=r.Header.Get("X-Sonora-Inbox")
 if !socialSecret.MatchString(token){fail(401);return}
 hash:=sha256.Sum256([]byte(token))
 auth:=hex.EncodeToString(hash[:])
 socialLock.Lock()
 defer socialLock.Unlock()
 d:=socialData{map[string]*socialUser{},map[string][]socialLetter{}}
 raw,err:=os.ReadFile(file)
 if err==nil {
  if json.Unmarshal(raw,&d)!=nil || d.Users==nil || d.Mail==nil {fail(500);return}
 } else if !errors.Is(err,os.ErrNotExist){fail(500);return}
 u:=d.Users[q.Name]
 if q.Action=="register" && u==nil {
  if !socialSignup.Allow(clientIP(r)) || len(d.Users)>=100 {fail(429);return}
  if len(q.Key)<300 || len(q.Key)>1500 {fail(400);return}
  u=&socialUser{Key:q.Key,Auth:auth,Links:map[string]string{}}
  d.Users[q.Name]=u
 }
 if u==nil || u.Auth!=auth {fail(403);return}
 peer:=d.Users[q.Peer]
 pair:=q.Name+":"+q.Peer
 if q.Peer<q.Name{pair=q.Peer+":"+q.Name}
 notify:=""
 switch q.Action {
 case "register":
  if u.Key!=q.Key {fail(409);return}
 case "sync":
 case "push":
  if q.Topic!="" && !socialSecret.MatchString(q.Topic){fail(400);return}
  u.Topic=q.Topic
 case "request","accept","remove","block","send":
  if peer==nil || peer==u || peer.Links[q.Name]=="blocked" {fail(404);return}
  switch q.Action {
  case "request":
   if u.Links[q.Peer]!="" {fail(409);return}
   u.Links[q.Peer]="sent";peer.Links[q.Name]="incoming";notify=peer.Topic
  case "accept":
   if u.Links[q.Peer]!="incoming" || peer.Links[q.Name]!="sent"{fail(409);return}
   u.Links[q.Peer]="friend";peer.Links[q.Name]="friend";notify=peer.Topic
  case "remove","block":
   if q.Action=="remove" && u.Links[q.Peer]=="friend" {fail(409);return}
   delete(u.Links,q.Peer);delete(peer.Links,q.Name);delete(d.Mail,pair)
   if q.Action=="block"{u.Links[q.Peer]="blocked"}
  case "send":
   if u.Links[q.Peer]!="friend" || peer.Links[q.Name]!="friend"{fail(403);return}
   if len(q.Body)<300 || len(q.Body)>12000 {fail(400);return}
   letters:=append(d.Mail[pair],socialLetter{q.Name,q.Peer,q.Body})
   if len(letters)>100 {letters=letters[len(letters)-100:]}
   d.Mail[pair]=letters;notify=peer.Topic
  }
 default:fail(400);return
 }
 if q.Action!="sync" {
  if socialSave(file,d)!=nil {fail(500);return}
  if notify!="" {go socialNotify(notify)}
 }
 result:=map[string]any{"links":u.Links}
 if peer!=nil && u.Links[q.Peer]=="friend" {
  result["key"]=peer.Key
  result["mail"]=d.Mail[pair]
 }
 w.Header().Set("Content-Type","application/json")
 if err:=json.NewEncoder(w).Encode(result);err!=nil{return}
}
