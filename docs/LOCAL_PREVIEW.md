# Sonora Preview (Android)

A vertical, on-device music discovery feed. It uses the existing Local Music
repository and accessible content/file URIs, never the streaming URL resolver.
It orders locally liked tracks and their artists first, rotates across artists,
and removes duplicate file URIs. Preview has its own optional navigation tab
(Appearance → Show Preview tab).

The first tap starts playback; swiping selects the next 30-second excerpt.
Tap again to stop it, double-tap to like, or use the ordinary track menu to
access other actions. Opening full playback hands the original song to Sonora's
normal player. Preview never mutates the playback queue by itself.

Only one temporary ExoPlayer exists while a settled card is actively playing.
The neighbouring pager card precomposes artwork (not audio). Playback is
blocked during existing playback, Cast and Listen Together, and cleans up
when the screen is covered or the app is backgrounded. No stream is retrieved
for a preview and no additional audio is included in the app.

This is the local-media implementation; licensed catalogue preview URLs,
music-video reels, and network-powered recommendations are not included.
The unit tests cover eligibility, deduplication and the duration cap; verify
swiping, permission refusal, player teardown, rotation, small screens,
navigation and audio focus on a physical device before release.
