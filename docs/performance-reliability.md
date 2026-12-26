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


## Device measurement protocol (Windows / PowerShell)

Sonora already contains a release-like `benchmark` build type, a baseline profile
and first-audio timing in its playback service. Use the existing instrumentation
instead of adding per-frame logging to the production app.

Run these commands from the repository root with Android Platform Tools on
PATH, USB debugging enabled, an authorized phone, and Sonora installed.
The normal package is `moe.susil.sonora`; override it using `-Package` for
a different installed variant (such as `moe.susil.sonora.benchmark`).
Use `-Serial` if multiple devices are connected.

```powershell
adb devices -l
.\tools\measure-sonora.ps1 -SelfTest
.\tools\measure-sonora.ps1 -Scenario Startup -Iterations 5
.\tools\measure-sonora.ps1 -Scenario Home
.\tools\measure-sonora.ps1 -Scenario Search
.\tools\measure-sonora.ps1 -Scenario Lyrics
.\tools\measure-sonora.ps1 -Scenario Queue
.\tools\measure-sonora.ps1 -Scenario NowPlaying
.\tools\measure-sonora.ps1 -Scenario Library
.\tools\measure-sonora.ps1 -Scenario ListenTogether
```

Startup asks for explicit confirmation before force-stopping the app and
interrupts playback; it never clears application data. The measured
`am start -W` TotalTime is the activity launch timing, not time until
all network content or artwork has finished loading. For the interactive
scenarios, navigate to the requested screen before starting the sample,
then exercise it consistently for 30–60 seconds. The script resets only
the app's graphics statistics before sampling.

| Scenario | Reproduce consistently |
| --- | --- |
| Startup | Five process-cold launches; record median and range. |
| Home / Library | Scroll the same shelves and lists, then return to the top. |
| Search | Enter the same query, scroll results, return, and enter another query. |
| Now Playing | Open and close the player, skip tracks, and seek. |
| Lyrics | Scroll synced lyrics and return to the current line. |
| Queue | Reorder, remove and add items using the same queue length. |
| Listen Together | Join the same test room and exercise participant and queue UI. |
| Playback | Select the same songs from the same source and network, then test quality changes. |

For first-audio timings, supply a local text export of the relevant playback
diagnostics (or debug logcat containing Sonora's existing timing messages).
Production builds do not echo these diagnostics to logcat by default.
Use only a fresh export from the measured session; old or duplicate
entries distort results.

```powershell
.\tools\measure-sonora.ps1 -Scenario Playback -PlaybackLog .\session-timings.txt
```

The JSON report contains aggregate frame counts, Android's reported jank
percentage, frame-time percentiles when available, process PSS/RSS, and
optional numeric playback timing summaries. It does not store raw logs,
track IDs, account details or device serials. Missing OS metrics or absent
playback timings are null rather than zero; the script does not upload data.

### Compare fairly

- Use the same phone, Android version, screen refresh rate, theme, motion
  setting, app account, network and test content. Record this context alongside
  the reports. Avoid charging/thermal throttling differences.
- Compare the original branch and improvement branch under matching build
  configurations. A debug APK and release APK are not a fair comparison.
- Distinguish a cold process launch from a fresh install or a cold disk cache;
  force-stop does not erase caches. Compare cached and uncached playback
  separately.
- Frame counts and Android's jank metrics are not a measured FPS value.
  Compare the jank percentage and percentiles, not only the frame count.
  PSS is an estimate of proportionally shared process memory, not free RAM.
- Repeat each scenario at least three times and report every run, not just the
  best. Investigate regressions before tuning animations or caches further.
- Suggested initial goals (not measured results): lower median launch time,
  lower jank percentage and 95th percentile frame time, no sustained PSS
  growth across repeated sessions, and lower median selection-to-first-audio
  without degrading source/quality selection.

