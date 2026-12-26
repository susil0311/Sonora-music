# Sonora audit remediation

This pass is based on the original brutalist-style audit; it preserves the existing design choices, source preference rules and the Android package identity on this branch.

## Release identity (decision gate)
The application IDs on the older main line and this branch differ (`com.susil.sonora` vs. `moe.susil.sonora`). Neither changing the manifest nor re-signing can make these packages an in-place update of each other. Keep the existing flavor IDs and signing configuration until the supported release lineage is explicitly chosen. For existing installations, verify the signed upgrade path from the last published APK; if a separate install is intentional, offer a verified export and restore before removing the old app. Check the Wear and TV pairing and links against the release package. Never delete the older installation automatically.

## Verification checklist
- Build and lint the three prod release modules; run the JVM tests.
- Corrupt one local-playlist record and confirm the valid records and raw recovery copy remain. Remove the second of two identical tracks, and undo it; test a stale removal after an edit.
- Fail and retry a continuation, an add-on provider and a library source independently. Switch accounts mid-request and confirm there is no stale result.
- Test preview failure/skip/close, backgrounding, rapid swipes, metered network and cache eviction; verify the taste signal uses actual listening.
- Cancel backup consent, switch account/device before returning and confirm no unintended action.
- Kill the process on a nested route and verify account-scoped navigation restoration and scroll anchors; check offline fallback.
- Exercise screen-reader actions, D-pad/keyboard and touch on source reorder, equalizer, downloads and TV focus.
- Check unavailable refresh-rate preferences, reverse-direction player drags, video-catalog retries, and concurrent Explore mood/artwork requests.
- Profile the settings search, player transitions, Home/Explore artwork and scrolling on low-memory hardware: record frame timing and startup before/after. Static changes do not establish a measured speedup.

No package migration or release-signing change is included in this pass.
