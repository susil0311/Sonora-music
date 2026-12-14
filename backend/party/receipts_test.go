package party

import (
	"strconv"
	"testing"
)

func TestDirectReceiptScope(t *testing.T) {
	p := NewParty("ABC123")
	p.RememberDirect(Whisper{ID: "one", By: "a", Recipient: "b", ClientID: "first"})
	if _, ok := p.ConfirmDirect("c", "a", "one"); ok || len(p.ReceiptsFor("b")) != 0 {
		t.Fatal("unrelated listener confirmed or received a receipt")
	}
	if r, ok := p.ConfirmDirect("b", "a", "one"); !ok || !r.Delivered || r.ClientID != "first" {
		t.Fatal("missing delivery")
	}
	if _, ok := p.ConfirmDirect("b", "a", "one"); ok {
		t.Fatal("duplicate delivery")
	}
	for i := 0; i < 300; i++ {
		p.RememberDirect(Whisper{ID: strconv.Itoa(i), By: "a", Recipient: "b"})
	}
	if len(p.ReceiptsFor("a")) != 128 || len(p.Whispers) != 0 {
		t.Fatal("receipt retention")
	}
	p.forgetDirect("b")
	if len(p.ReceiptsFor("a")) != 0 {
		t.Fatal("departed peer retained")
	}
}

func BenchmarkDirectReceipt(b *testing.B) {
	p := NewParty("ABC123")
	for i := 0; i < b.N; i++ {
		id := strconv.Itoa(i)
		p.RememberDirect(Whisper{ID: id, By: "a", Recipient: "b"})
		p.ConfirmDirect("b", "a", id)
	}
}
