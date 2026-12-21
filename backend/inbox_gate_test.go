package main

import (
	"context"
	"testing"
)

func TestInboxGateCancellationDoesNotConsumeSlot(t *testing.T) {
	gate := make(inboxGate, 1)
	gate.Lock()
	ctx, cancel := context.WithCancel(context.Background())
	cancel()
	if gate.LockContext(ctx) {
		t.Fatal("canceled request acquired gate")
	}
	gate.Unlock()
	if !gate.LockContext(context.Background()) {
		t.Fatal("released gate was unavailable")
	}
	gate.Unlock()

	// Even a free lock must reject an already canceled request.
	if gate.LockContext(ctx) {
		t.Fatal("canceled request acquired free gate")
	}
	if !gate.LockContext(context.Background()) {
		t.Fatal("cancellation leaked gate")
	}
	gate.Unlock()
}
