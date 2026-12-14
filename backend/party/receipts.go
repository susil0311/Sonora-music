package party

// Caller holds the party lock. Store routing metadata only, never DM content
// or key boxes. Receipt snapshots are scoped to one authenticated sender.
type DirectReceipt struct {
	ID        string `json:"id"`
	ClientID  string `json:"clientId"`
	Recipient string `json:"recipient"`
	SentAt    int64  `json:"sentAt"`
	Delivered bool   `json:"delivered"`
}

func (p *Party) ReceiptsFor(sender string) []DirectReceipt {
	return p.directReceipts[sender]
}

func (p *Party) RememberDirect(w Whisper) {
	if p.directReceipts == nil {
		p.directReceipts = make(map[string][]DirectReceipt)
	}
	rows := p.directReceipts[w.By]
	if len(rows) >= 128 {
		rows = rows[1:]
	}
	p.directReceipts[w.By] = append(rows, DirectReceipt{
		ID: w.ID, ClientID: w.ClientID, Recipient: w.Recipient, SentAt: w.SentAt,
	})
}

func (p *Party) ConfirmDirect(recipient, sender, id string) (DirectReceipt, bool) {
	rows := p.directReceipts[sender]
	for i, r := range rows {
		if r.ID == id && r.Recipient == recipient && !r.Delivered {
			rows[i].Delivered = true
			return rows[i], true
		}
	}
	return DirectReceipt{}, false
}

func (p *Party) forgetDirect(id string) {
	delete(p.directReceipts, id)
	for sender, rows := range p.directReceipts {
		kept := rows[:0]
		for _, r := range rows {
			if r.Recipient != id {
				kept = append(kept, r)
			}
		}
		p.directReceipts[sender] = kept
	}
}
