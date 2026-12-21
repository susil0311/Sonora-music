package main

import (
 "encoding/json"
 "net/http"
 "net/http/httptest"
 "os"
 "path/filepath"
 "strings"
 "testing"
 "time"

 "github.com/gorilla/websocket"
)

func TestWhispersLiveAndMigration(t *testing.T) {
 file:=filepath.Join(t.TempDir(),"chat.json")
 t.Setenv("SONORA_INBOX_FILE",file)
 t.Setenv("SONORA_INBOX_DATABASE_URL","")
 callWith:=func(name,peer,action string,extra map[string]any) map[string]any{
  t.Helper()
  q:=map[string]any{"name":name,"peer":peer,"action":action,"key":strings.Repeat("k",320),"body":strings.Repeat("z",500)}
  for k,v:=range extra{q[k]=v}
  req:=httptest.NewRequest("POST","/api/inbox",strings.NewReader(inboxJSON(q)))
  req.Header.Set("X-Sonora-Inbox",strings.Repeat(name[:1],64))
  w:=httptest.NewRecorder()
  socialAPI(w,req)
  var data map[string]any
  if w.Code!=200||json.Unmarshal(w.Body.Bytes(),&data)!=nil{t.Fatalf("%s returned %d",action,w.Code)}
  return data
 }
 call:=func(name,peer,action string)map[string]any{return callWith(name,peer,action,nil)}
 call("cedar","","register")
 call("daisy","","register")
 call("cedar","daisy","request")
 call("daisy","cedar","accept")
 call("cedar","daisy","send")
 if url:=os.Getenv("WHISPERS_TEST_DATABASE");url!=""{
  t.Setenv("SONORA_INBOX_DATABASE_URL",url)
  t.Setenv("SONORA_INBOX_IMPORT",file)
  defer func(){if inboxDB!=nil{inboxDB.Close();inboxDB=nil}}()
 }
 check:=func(n float64){
  t.Helper()
  data:=call("daisy","cedar","sync")
  if data["unread"].(map[string]any)["cedar"]!=n || len(data["mail"].([]any))!=int(n){t.Fatal("history or unread count mismatch")}
 }
 check(1)
 summary:=callWith("daisy","","sync",map[string]any{"summary":true})
 c:=summary["conversations"].(map[string]any)["cedar"].(map[string]any)
 if c["From"]!="cedar" || c["Body"]!=strings.Repeat("z",500){t.Fatal("missing conversation summary")}
 rev:=call("daisy","cedar","sync")["revision"].(string)
 unchanged:=callWith("daisy","cedar","sync",map[string]any{"revision":rev})
 if unchanged["unchanged"]!=true || unchanged["mail"]!=nil{t.Fatal("unchanged thread resent")}
 compact:=callWith("daisy","cedar","sync",map[string]any{"threadOnly":true,"revision":rev})
 if compact["unread"]!=nil || compact["unchanged"]!=true{t.Fatal("compact sync included inbox summaries")}
 server:=httptest.NewServer(http.HandlerFunc(inboxLive))
 defer server.Close()
 header:=http.Header{}
 header.Set("X-Sonora-User","daisy")
 header.Set("X-Sonora-Inbox",strings.Repeat("d",64))
 conn,_,e:=websocket.DefaultDialer.Dial("ws"+strings.TrimPrefix(server.URL,"http"),header)
 if e!=nil{t.Fatal(e)}
 defer conn.Close()
 read:=func(){
  t.Helper()
  conn.SetReadDeadline(time.Now().Add(3*time.Second))
  _,b,e:=conn.ReadMessage()
  if e!=nil||string(b)!="sync"{t.Fatal("missing live refresh",e)}
 }
 read()
 id:=strings.Repeat("e",64)
 callWith("cedar","daisy","send",map[string]any{"id":id})
 read()
 callWith("cedar","daisy","send",map[string]any{"id":id})
 check(2)
 changed:=callWith("daisy","cedar","sync",map[string]any{"revision":rev})
 if changed["unchanged"]==true || len(changed["mail"].([]any))!=2{t.Fatal("changed history missing")}
 // New per-message operations preserve the existing conversation.
 page:=callWith("daisy","cedar","sync",map[string]any{"limit":1})
 if page["more"]!=true || len(page["mail"].([]any))!=1{t.Fatal("message window incorrect")}
 newer:=strings.Repeat("f",64)
 large:=strings.Repeat("a",13500)
 callWith("cedar","daisy","send",map[string]any{"id":newer,"body":large})
 delta:=callWith("daisy","cedar","sync",map[string]any{"revision":changed["revision"],"after":id})
 if delta["delta"]!=true || len(delta["mail"].([]any))!=1 || delta["mail"].([]any)[0].(map[string]any)["Body"]!=large{t.Fatal("delta or attachment hydration failed")}
 edited:=callWith("cedar","daisy","edit",map[string]any{"target":id,"body":strings.Repeat("y",500)})
 if edited["mail"].([]any)[1].(map[string]any)["Edited"]==nil{t.Fatal("edit not recorded")}
 reacted:=callWith("daisy","cedar","react",map[string]any{"target":id,"body":strings.Repeat("r",500)})
 if reacted["mail"].([]any)[1].(map[string]any)["Reactions"]==nil{t.Fatal("reaction missing")}
 deleted:=callWith("cedar","daisy","deleteMessage",map[string]any{"target":newer})
 letter:=deleted["mail"].([]any)[2].(map[string]any)
 if letter["Deleted"]!=true || letter["Body"]!=""{t.Fatal("deletion retained body")}
 muted:=callWith("daisy","cedar","mute",map[string]any{"muted":true})
 if muted["muted"].(map[string]any)["cedar"]!=true{t.Fatal("mute not saved")}
 callWith("daisy","","privacy",map[string]any{"showOnline":true,"showLastSeen":true})
 if call("cedar","daisy","sync")["peerOnline"]!=true{t.Fatal("opt-in presence missing")}
 if call("daisy","","deleteAccount")["deleted"]!=true{t.Fatal("account deletion failed")}
 if call("cedar","","sync")["links"].(map[string]any)["daisy"]!=nil{t.Fatal("deleted account link retained")}
}
