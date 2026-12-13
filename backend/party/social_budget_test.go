package party

import (
	"testing"
	"time"
)

func TestIndependentSocialBudget(t *testing.T) {
	p := NewParty("ABC123")
	now := time.Now().UnixMilli()
	m := &Member{FrameBudget: 1, FrameBudgetAtMs: now, SocialBudget: 1, SocialBudgetAtMs: now}
	if !p.SpendSocialBudget(m) || p.SpendSocialBudget(m) || !p.SpendFrameBudget(m) {
		t.Fatal("social flood consumed transport budget")
	}
	m.SocialBudgetAtMs -= 1000
	if !p.SpendSocialBudget(m) {
		t.Fatal("social tokens did not refill")
	}
}

func TestPruneSocialReportsOnlyChanges(t *testing.T) {
	p := NewParty("ABC123")
	p.Social.Pin = "expired"
	p.Social.Votes = map[string]map[string]bool{"removed": {"a": true}}
	if !p.PruneSocial() || p.PruneSocial() || p.Social.Pin != "" || len(p.Social.Votes) != 0 {
		t.Fatal("unexpected social snapshot invalidation")
	}
}
