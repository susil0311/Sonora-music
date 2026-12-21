# Playback upgrade and reliability follow-up

- Keep current audio playing while looking for a replacement; retain the
  existing recording, artist, runtime, quality and audition safeguards.
- A late CD-quality result is retained while other eligible sources get a
  maximum four-second comparison window. On a 24-bit/192 kHz or immersive
  result, collect near-ties for 1.6 seconds, bounded by the existing search
  timeout. A slower source may therefore not be considered after that window.
- Avoid overlapping second looks, cancel superseded startup lookups, discard
  stale requests and re-check source eligibility before a candidate is used.
- A failed startup lookup can fall through to the regular upgrade search.
  A failed upgrade remains disabled for that playback session unless the
  listener explicitly requests another attempt.
- Resume a bounded media range once at the exact unread byte after a socket
  timeout/reset. Repeated premature EOF now reaches Media3 recovery instead
  of being mistaken for a completed song.
- Reuse an active warmup for repeated selections of the same song; defer
  orphan cleanup briefly without deferring the persisted download restore.
- Cancel obsolete listening-history registration on track movement, ensure
  results belong to the current track/account, and reserve one progress report
  at a time. Progress retries back off and do not run when offline.
- Download recovery preserves cancellation, and the manager coalesces tiny
  progress increments and honors the existing reduced-motion preference.
- Whisper request admission now releases canceled lock waiters, including
  live socket authentication. Typing responses write outside the lock.
  PostgreSQL updates skip unchanged JSONB values.

## Validate on a device and staging server

No compilation, automated tests, benchmarks, or deployment verification was
performed for this change. Validate lossless and lossy fallback, source
disablement during an upgrade, rapid skips and repeats, manual retry, short
recordings, pause/seek, Wi-Fi/cellular handoff, and slow/downloaded playback.
Confirm history registration survives audio/video swaps without duplicate
entries, and that downloads continue after a canceled worker or app restart.
Check the Whisper inbox on a congested database and verify existing message
delivery, typing, and live connections. Compare actual startup, upgrade
latency, memory, and request rates against the previous build.
