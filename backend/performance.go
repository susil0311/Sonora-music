package main

import (
	"log"
 "runtime"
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
		delays := hub.DrainCounters()
		limits := throttled.Swap(0)
		rtt, slow := rttSamples.Swap(0), highRTT.Swap(0)
		drift, off := driftSamples.Swap(0), highDrift.Swap(0)
		var mem runtime.MemStats
		runtime.ReadMemStats(&mem)
		lastInterval.Store(&intervalMetrics{CheckedAt:time.Now(), RTTSamples:rtt, SlowRTT:slow,
			DriftSamples:drift, HighDrift:off, Delayed:delays, Throttled:limits,
			HeapBytes:mem.HeapAlloc, RuntimeBytes:mem.Sys,
			Goroutines:runtime.NumGoroutine()})
		if delays+limits+rtt+slow+drift+off > 0 {
			log.Printf("sync minute: rtt_gt250ms=%d/%d drift_gt1500ms=%d/%d queued_gt100ms=%d throttled=%d",
				slow, rtt, off, drift, delays, limits)
		}
	}
}
