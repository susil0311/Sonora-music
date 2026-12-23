package hub
import "testing"
func TestPlaybackFIFO(t *testing.T) {
 s := &SafeConn{outbound:make(chan outboundFrame, 32), done:make(chan struct{})}
 for _,v := range []string{"welcome","queue","state"} { if err:=s.WriteJSON(v);err!=nil{t.Fatal(err)} }
 for _,want := range []string{`"welcome"`,`"queue"`,`"state"`} {
  frame,ok:=s.next(); if !ok || string(frame.data)!=want {t.Fatalf("want %s, got %s",want,frame.data)}
 }
}
