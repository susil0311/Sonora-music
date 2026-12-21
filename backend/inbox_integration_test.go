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
 call:=func(name,peer,action string) map[string]any{
  t.Helper()
  q:=map[string]string{"name":name,"peer":peer,"action":action,"key":strings.Repeat("k",320),"body":strings.Repeat("z",500)}
  req:=httptest.NewRequest("POST","/api/inbox",strings.NewReader(inboxJSON(q)))
  req.Header.Set("X-Sonora-Inbox",strings.Repeat(name[:1],64))
  w:=httptest.NewRecorder()
  socialAPI(w,req)
  var data map[string]any
  if w.Code!=200||json.Unmarshal(w.Body.Bytes(),&data)!=nil{t.Fatalf("%s returned %d",action,w.Code)}
  return data
 }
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
 call("cedar","daisy","send")
 read()
 check(2)
}
