package main

import (
	"log"
	"sync/atomic"
	"time"

	"github.com/susil0311/Sonora-music/backend/hub"
)

var throttled, rttSamples, highRTT, driftSamples, highDrift atomic.Uint64

func observeReport(frame map[string]interface{}, playing bool) {
	if rtt, ok := frame["rttMs"].(float64); ok && rtt >= 0 {
		rttSamples.Add(1)
		if rtt > 250 {
			highRTT.Add(1)
		}
	}
	if drift, ok := frame["driftMs"].(float64); ok && playing {
		driftSamples.Add(1)
		if drift > 1500 || drift < -1500 {
			highDrift.Add(1)
		}
	}
}

func logPerformance() {
	ticker := time.NewTicker(time.Minute)
	defer ticker.Stop()
	for range ticker.C {
		drops, delays, saved := hub.DrainCounters()
		opens, shed, stalls := chatOpens.Swap(0), shedEffects.Swap(0), chatBacklogs.Swap(0)
		limits := throttled.Swap(0)
		rtt, slow := rttSamples.Swap(0), highRTT.Swap(0)
		drift, off := driftSamples.Swap(0), highDrift.Swap(0)
		if opens+shed+stalls+drops+delays+saved+limits+rtt+slow+drift+off > 0 {
			log.Printf("sync minute: rtt_gt250ms=%d/%d drift_gt1500ms=%d/%d queued_gt100ms=%d effects_dropped=%d frames_saved=%d social_throttled=%d chat_opens=%d chat_shed=%d chat_backlogs=%d",
				slow, rtt, off, drift, delays, drops, saved, limits, opens, shed, stalls)
		}
	}
}
