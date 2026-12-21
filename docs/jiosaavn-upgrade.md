# JioSaavn upgrade reliability

The built-in JioSaavn and bundled JioSaavn by Mornye sources are optional.
Enable the intended source, prefer it above YouTube Music, and select its
320 kbps tier. High or Lossless streaming settings permit these lossy sources;
Medium/Low intentionally use YouTube. Neither Saavn source supplies lossless
audio. True lossless wins the background upgrade race when available.

Changes in this pass:
- Mornye participates as a lossy fallback even with Lossless requested; it
  does not represent AAC as FLAC. The extension's returned URL rate is checked
  instead of copying its requested quality label.
- The built-in source selects only discrete supported bitrate tiers and obtains
  song details by the exact requested ID. Simultaneous searches or detail
  requests share work; canceled lookups do not look like missing songs.
- For matched Saavn rows, stop when the configured ceiling is reached, but
  compare other eligible rows if the first returns a lesser rendition.
- Preserve the runtime returned by details rather than overwriting it with the
  search row when available. Reject contradictory duration on strict swaps.
- Patient Saavn candidates (and late startup candidates considered for a
  mid-play swap) receive a bounded one-byte range check. Reject HTTP refusal,
  HTML/JSON errors, and a file length clearly inconsistent with the nominal
  bitrate. A successful response lacking a measurable length still requires
  the player's existing audition. The size check is deliberately approximate
  and embraces variable bitrate; it cannot prove studio-master quality.
- Do not change enabled sources, source ranking, or the user's bitrate ceiling.

No build, device playback, network/CDN probe or automated test was run as part
of this commit. Validate both independently with an enabled 320 tier, a
recording lacking 320, a low-quality or unavailable result, duplicate releases,
a track already on lossless, and a transient connection failure.
