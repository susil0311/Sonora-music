# Audio engine reliability — foreground playback first

This pass retains the existing user-selected codecs, source ranking, direct
source mode, AutoMix, EQ, normalization and bit-perfect routing.

- Automatic upgrades wait until playback is audible and has a three-second
  (unmetered) or six-second (metered) speed-adjusted buffer. The existing
  five-second progress sampler will retry when playback has a runway. An
  explicit Upgrade quality request bypasses this gate.
- A single upgrade swap/audition may run at any time, including the optional
  header warm-up and final rendition swap. A new candidate waits rather than
  allocating another silent decoder. The existing current-track, recording,
  format, source, cache and crossfade safety checks remain.
- The optional header warm-up has a five-second cancellation budget before
  starting the silent decoder; an in-flight blocking read can take until the
  next IO checkpoint to stop.
- CacheWriter receives cancellation as soon as cancellation is requested
  instead of waiting for job completion. Cancelling a read-ahead operation
  also prevents its next speculative fetch. Full-file next-track warming is
  limited to unmetered connections; the next track's opening and URL warmup
  remain available. Explicit downloads are unchanged.
- HTTP size probes cancel the OkHttp call on coroutine cancellation. Ranged
  transport retries include a transient failure when opening a range as well
  as when reading it, and retain the exact unread offset. HTTP status errors
  and interruption are still handled by the existing service recovery.
- Invalid normalization metadata/trim cannot poison DSP gain with NaN or
  infinity. The existing limiter and gapless track boundary behavior remain.

The buffer policy is a conservative heuristic, not a bandwidth estimator.
It can postpone automatic upgrades on slow networks, intentionally leaving
the currently audible track undisturbed. The existing source-replacement
mechanism is not a guarantee of uninterrupted or gapless mid-song upgrades.

Tests were added for buffering thresholds, invalid normalization input and
probe cancellation. No build, tests or device playback were run in this pass.
