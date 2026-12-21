package main

import (
 "crypto/sha256"
 "crypto/subtle"
 "fmt"
 "sort"
 "encoding/hex"
 "encoding/json"
 "strings"
 "net/http"
 "os"
 "path/filepath"
 "regexp"
 "sync"
 "time"
)

// Small, single-process deployment. Commit each mutation before acknowledging it.
type socialUser struct {
 Key, Auth, Topic, Display, Avatar, Push, Listening, Taste string
 Active int64
 Read map[string]int64
 Reports map[string]int64
 Links map[string]string
}
type socialLetter struct { From, To, Body string; At, Expires int64; ID string `json:",omitempty"` }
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
 if file=="" && os.Getenv("SONORA_INBOX_DATABASE_URL")=="" {fail(503);return}
 if !socialLimit.Allow(clientIP(r)){fail(429);return}
 var q struct{ Action,Name,Peer,Key,Body,Topic,Display,Avatar,Listening,Taste,Push,Revision,ID string; Summary,ThreadOnly bool; TTL,Seen int64 }
 if json.NewDecoder(http.MaxBytesReader(w,r.Body,300000)).Decode(&q)!=nil || !socialName.MatchString(q.Name){fail(400);return}
 token:=r.Header.Get("X-Sonora-Inbox")
 if !socialSecret.MatchString(token){fail(401);return}
 hash:=sha256.Sum256([]byte(token))
 auth:=hex.EncodeToString(hash[:])
 socialLock.Lock()
 locked:=true
 defer func(){if locked{socialLock.Unlock()}}()
 d:=socialData{map[string]*socialUser{},map[string][]socialLetter{}}
 if q.Peer!="" && !socialName.MatchString(q.Peer){fail(400);return}
 pair:=q.Name+":"+q.Peer
 if q.Peer<q.Name{pair=q.Peer+":"+q.Name}
 loadPair:=pair
 if q.Action=="typing"{loadPair=""}
 tx,err:=inboxLoad(file,q.Name,q.Peer,loadPair,&d)
 if tx!=nil{defer tx.Rollback()}
 if err!=nil || d.Users==nil || d.Mail==nil{fail(500);return}
 u:=d.Users[q.Name]
 if q.Action=="register" && u==nil {
  if !socialSignup.Allow(clientIP(r)) || (tx==nil && len(d.Users)>=100) {fail(429);return}
  if len(q.Key)<300 || len(q.Key)>1500 {fail(400);return}
  u=&socialUser{Key:q.Key,Auth:auth,Links:map[string]string{}}
  d.Users[q.Name]=u
 }
 if u==nil || subtle.ConstantTimeCompare([]byte(u.Auth),[]byte(auth))!=1 {fail(403);return}
 peer:=d.Users[q.Peer]
 now:=time.Now().UnixMilli()
 dirty:=false
 if q.Action!="typing"{dirty=inboxPrune(&d,pair)}
 notify:=""
 device:=""
 if u.Read==nil{u.Read=map[string]int64{}}
 if q.Action=="sync" && peer!=nil && u.Links[q.Peer]=="friend" && q.Seen>u.Read[q.Peer] && q.Seen<=now {
  u.Read[q.Peer]=q.Seen;dirty=true
 }
 switch q.Action {
 case "register":
  if u.Key!=q.Key {fail(409);return}
 case "sync":
 case "profile":
  if len(q.Display)>100 || len(q.Avatar)>48000 || len(q.Listening)>500 || len(q.Taste)>1000 {fail(400);return}
  u.Display=strings.TrimSpace(q.Display);u.Avatar=q.Avatar;u.Listening=q.Listening;u.Taste=q.Taste;u.Active=now
 case "device":
  if len(q.Push)>4096 {fail(400);return}
  u.Push=q.Push
 case "recover":
  if len(q.Key)<300 || len(q.Key)>1500{fail(400);return}
  if !socialSecret.MatchString(q.Body){fail(400);return}
  replacement:=sha256.Sum256([]byte(q.Body));u.Auth=hex.EncodeToString(replacement[:])
  u.Key=q.Key;u.Push="";u.Topic=""
 case "push":
  if q.Topic!="" && !socialSecret.MatchString(q.Topic){fail(400);return}
  u.Topic=q.Topic
 case "request","accept","remove","block","send","typing","report":
  if peer==nil || peer==u || peer.Links[q.Name]=="blocked" {fail(404);return}
  switch q.Action {
  case "typing":
   if u.Links[q.Peer]!="friend"{fail(403);return}
   for k,v:=range inboxTyping{if v<=now{delete(inboxTyping,k)}}
   if len(inboxTyping)>=10000 {fail(429);return}
   inboxTyping[q.Name+":"+q.Peer]=now+4500
   inboxSignal(q.Peer);w.Write([]byte("{}"));return
  case "report":
   if u.Links[q.Peer]!="friend" && u.Links[q.Peer]!="incoming"{fail(403);return}
   if u.Reports==nil{u.Reports=map[string]int64{}}
   u.Reports[q.Peer]=now
  case "request":
   if !inboxBurst.Allow(clientIP(r)){fail(429);return}
   if u.Links[q.Peer]!="" {fail(409);return}
   u.Links[q.Peer]="sent";peer.Links[q.Name]="incoming";notify=peer.Topic;device=peer.Push
  case "accept":
   if u.Links[q.Peer]!="incoming" || peer.Links[q.Name]!="sent"{fail(409);return}
   u.Links[q.Peer]="friend";peer.Links[q.Name]="friend";notify=peer.Topic;device=peer.Push
  case "remove","block":
   if q.Action=="remove" && u.Links[q.Peer]=="friend" {fail(409);return}
   delete(u.Read,q.Peer);delete(peer.Read,q.Name)
   delete(u.Links,q.Peer);delete(peer.Links,q.Name);delete(d.Mail,pair)
   if q.Action=="block"{u.Links[q.Peer]="blocked"}
  case "send":
   if u.Links[q.Peer]!="friend" || peer.Links[q.Name]!="friend"{fail(403);return}
   if len(q.Body)<300 || len(q.Body)>240000 || (q.TTL!=0 && q.TTL!=60 && q.TTL!=3600 && q.TTL!=86400) {fail(400);return}
   if q.Key!="" && q.Key!=peer.Key {fail(409);return}
   if q.ID!="" && !socialSecret.MatchString(q.ID){fail(400);return}
   duplicate:=false
   if q.ID!="" {for _,l:=range d.Mail[pair]{if l.From==q.Name && l.ID==q.ID{duplicate=true;break}}}
   if duplicate {break}
   if !inboxBurst.Allow(clientIP(r)){fail(429);return}
   expires:=int64(0)
   if q.TTL>0{expires=now+q.TTL*1000}
   d.Mail[pair]=append(d.Mail[pair],socialLetter{From:q.Name,To:q.Peer,Body:q.Body,At:now,Expires:expires,ID:q.ID})
   inboxPrune(&d,pair);notify=peer.Topic;device=peer.Push
  }
 default:fail(400);return
 }
 if q.Action!="sync" || dirty {
  if inboxCommit(tx,file,pair,d)!=nil {fail(500);return}
  if peer!=nil && q.Action!="report"{inboxSignal(q.Peer)}
  if q.Action=="recover"{for c:=range inboxSockets[q.Name]{close(c);delete(inboxSockets[q.Name],c)}}
  if q.Action=="profile" || q.Action=="recover"{for id,s:=range u.Links{if s=="friend"{inboxSignal(id)}}}
  if device!=""{go inboxFCM(device)}
  if notify!="" {go socialNotify(notify)}
 }
 result:=map[string]any{"links":u.Links,"display":u.Display,"avatar":u.Avatar,"taste":u.Taste,"history":inboxRetention(),"pushReady":os.Getenv("SONORA_FCM_CREDENTIALS")!=""}
 // Release the read transaction before querying summaries on the pool.
 if tx!=nil {tx.Rollback()}
 if !q.ThreadOnly || q.Peer=="" {
  unread, summaries, summaryErr:=inboxSummaries(q.Name,u,&d,tx!=nil,q.Summary && q.Peer=="",now)
  if summaryErr!=nil {fail(500);return}
  result["unread"]=unread
  if q.Summary && q.Peer==""{result["conversations"]=summaries}
 }
 if peer!=nil && u.Links[q.Peer]=="friend" {
  result["key"]=peer.Key
  result["peerDisplay"]=peer.Display;result["peerAvatar"]=peer.Avatar
  result["seen"]=peer.Read[q.Name];result["typing"]=inboxTyping[q.Peer+":"+q.Name]>now
  result["peerTaste"]=peer.Taste
  if now-peer.Active<90000{result["listening"]=peer.Listening}
  rev:=inboxRevision(d.Mail[pair],peer.Key)
  result["revision"]=rev
  if q.Action=="sync" && q.Revision!="" && q.Revision==rev {result["unchanged"]=true}else{result["mail"]=d.Mail[pair]}
 }
 // Snapshot under the lock, then let slow networks write independently.
 payload,err:=json.Marshal(result)
 if err!=nil{fail(500);return}
 socialLock.Unlock();locked=false
 w.Header().Set("Content-Type","application/json")
 w.Write(payload)
}

func inboxJSON(v any) string {b,_:=json.Marshal(v);return string(b)}

func inboxRevision(mail []socialLetter,key string)string{
 h:=sha256.New()
 fmt.Fprint(h,key,len(mail))
 for _,l:=range mail{
  fmt.Fprint(h,l.At,":",l.Expires,":",l.From,":",l.ID,":")
  // The signed envelope's tail uniquely identifies content, including legacy letters.
  start:=len(l.Body)-64;if start<0{start=0}
  fmt.Fprint(h,l.Body[start:])
 }
 return hex.EncodeToString(h.Sum(nil))
}
type inboxSummary struct{
 Display,Avatar,Key,Body,From string
 At,Expires int64
}
func inboxSummaries(name string,u *socialUser,d *socialData,postgres,details bool,now int64)(map[string]int,map[string]inboxSummary,error){
 unread:=map[string]int{}
 summaries:=map[string]inboxSummary{}
 ids:=make([]string,0,len(u.Links))
 for id,status:=range u.Links{if status=="friend"{ids=append(ids,id)}}
 sort.Strings(ids)
 if postgres{return inboxSQLSummaries(name,u,ids,details,now)}
 for _,id:=range ids{
  pair:=id+":"+name;if id>name{pair=name+":"+id}
  s:=inboxSummary{}
  if p:=d.Users[id];p!=nil && details{s.Display=p.Display;s.Avatar=p.Avatar;s.Key=p.Key}
  for _,l:=range d.Mail[pair]{
   if l.Expires>0 && l.Expires<=now{continue}
   if l.From==id && l.At>u.Read[id]{unread[id]++}
   if details{s.At=l.At;s.From=l.From;s.Expires=l.Expires;s.Body="";if l.Expires==0 && len(l.Body)<=12000{s.Body=l.Body}}
  }
  if details{summaries[id]=s}
 }
 return unread,summaries,nil
}
