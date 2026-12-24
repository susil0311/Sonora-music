# Sonora Preview (Android)

A vertical, on-device music discovery feed with animated artwork, clip
progress, pause/resume, mute and double-tap liking. Preview has its own optional
navigation tab (Appearance → Show Preview tab).

It reads the existing Local Music repository and lets the listener explicitly
select local video documents using the Android picker. Only video documents with
a persistent read grant are added; removing one from the Preview list does not
delete it. The local video clip is displayed by the same temporary ExoPlayer.

The first tap starts playback; swiping selects the next 30-second excerpt.
Double-tap to like with a brief heart response. Play full hands the original
local file to the normal player. The menu offers the usual song actions.

Ordering uses local likes, the existing on-device listening summary, and
private bounded artist-affinity scores learned from Preview engagement and
quick skips. Every fifth card explores a lower-ranked artist. Preview feedback
does not upload history or create scrobbles.

Only one temporary ExoPlayer exists while a settled card is playing.
Neighbouring cards precompose artwork, not extra decoders. Pause or leaving
the card preserves the current clip position within the session; foreground
and player visibility gates prevent overlapping main playback, Cast or Listen
Together. Animation reduces under the existing motion settings.

No external music or copyrighted preview media is retrieved or included.
Licensed catalogue preview feeds, remote videos and remote recommendation
services would need separately authorized library access.

Unit tests cover URI eligibility, deduplication, duration and taste ordering;
verify on a device before release, including file permission revocation, video
surfaces, audio focus changes, rapid swipes, rotation and small screens.
