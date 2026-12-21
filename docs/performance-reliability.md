# Playback and browsing performance

This pass targets avoidable work while preserving the current Sonora design.

- Resolved stream URLs and temporary playback refusals use access-ordered,
  bounded caches instead of clearing the entire cache at capacity.
- Track credits and genre shelf lookups share concurrent requests and use
  short-lived, account-scoped caches. Unsuccessful lookups are not cached.
- Audio/video version resolution caches genuine negative results briefly,
  avoiding the null insertion crash in the previous video lookup cache.
- Remote artwork file checks and extraction run off the UI thread. Concurrent
  asks share work, no-cover results have a short retry cooldown, and up to
  three lookups run concurrently. Existing hashed cover names remain valid.
  HTTP range reads have a per-call timeout and extracted files are published
  by rename only after a completed write.
- Home/Search pagination emits changes to the near-tail zone and item count
  rather than every visible-row index. The loading transition still rechecks
  the remaining rows when a short page settles.
- Listening metadata enrichment is bounded, and elapsed listening time uses
  a monotonic clock. Radio queue construction avoids allocating unused filters.

## Validation checklist

No build, test suite or performance benchmark was executed for this pass.
When validating on a device:

- Play and skip many songs, revisit earlier queue entries, change quality,
  and retry a refused stream after choosing another rendition.
- Switch audio/video on a song with no matching video, then retry after a
  temporary network failure. Check that the app remains responsive.
- Switch YouTube accounts and reopen genres, credits and the audio/video switch.
- Scroll a large HTTP/SMB library, including tracks without embedded art.
  Verify cached artwork, offline fallbacks, and re-entry after a cancelled scroll.
- Scroll Home and Search through multiple short pages, including a failed page.
- Play, pause, seek, change device clock, and reopen Replay listening statistics.
- Compare frame timing, time to first audio, memory over a long session, and
  network request counts against the previous build rather than assuming gains.
