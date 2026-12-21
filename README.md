<div align="center">

<img src="Banner.png" alt="Sonora — music player" width="100%" />

**Your music. Your moments. Your way.**

An open-source music player for personal listening, with powerful audio controls,
expressive artwork, and shared listening experiences.

[![License: GPL-3.0](https://img.shields.io/github/license/susil0311/Sonora-music?style=flat-square)](LICENSE)
[![Android 8.0+](https://img.shields.io/badge/Android-8.0%2B-3DDC84?style=flat-square)](#download)
[![Service status](https://img.shields.io/badge/Listen_Together-Service_status-9B5DE5?style=flat-square)](https://sonora-music-production.up.railway.app/status)

[**Download**](#download) · [**Website**](https://sonora-music-production.up.railway.app/) · [Features](#features) · [What’s new](#sonora-20-development) · [Platforms](#platforms) · [Build from source](#build-from-source) · [Support](#support)

</div>

Sonora is an independent fork of [BitChord](https://github.com/kushagrasinghx/BitChord) by [Kushagra Singh](https://github.com/kushagrasinghx). The foundation is his work and that of the BitChord contributors. Sonora is maintained by [Susil Kumar](https://github.com/susil0311) as a personal open-source project.

## Website and service operations

The [Sonora website](https://sonora-music-production.up.railway.app/) includes interactive app previews, an online invite gateway and a [service status page](https://sonora-music-production.up.railway.app/status). The premium backend branch adds independent room and Whispers availability, cached database checks, a private read-only Control Center, bounded inbox work, and restart notifications. These changes are development features until deployed. See the [operator guide](backend/README.md#website-and-control-center) for Railway settings.

## A closer look

<table>
  <tr>
    <td align="center" width="33%"><strong>Home</strong></td>
    <td align="center" width="33%"><strong>Now Playing</strong></td>
    <td align="center" width="33%"><strong>Synced lyrics</strong></td>
  </tr>
  <tr>
    <td align="center"><img src="backend/assets/site/screen-home.webp" alt="Personalized Sonora home screen" width="230" /></td>
    <td align="center"><img src="backend/assets/site/screen-player.webp" alt="Artwork-driven Now Playing screen" width="230" /></td>
    <td align="center"><img src="backend/assets/site/lyrics-55.jpg" alt="Sonora synchronized lyrics view" width="230" /></td>
  </tr>
  <tr>
    <td align="center" width="33%"><strong>Library</strong></td>
    <td align="center" width="33%"><strong>Listen Together</strong></td>
    <td align="center" width="33%"><strong>Audio Pipeline</strong></td>
  </tr>
  <tr>
    <td align="center"><img src="backend/assets/site/screen-library.webp" alt="Library with listening activity and music collections" width="230" /></td>
    <td align="center"><img src="backend/assets/site/screen-together.webp" alt="Listen Together room creation screen" width="230" /></td>
    <td align="center"><img src="backend/assets/site/screen-pipeline.webp" alt="Inspecting source, decoder and audio pipeline information" width="230" /></td>
  </tr>
</table>

<sub>Existing Sonora website previews. Appearance and features may vary by build.</sub>

## Download

| Build | Where to get it |
| :--- | :--- |
| Android phone | [GitHub Releases](https://github.com/susil0311/Sonora-music/releases), when published |
| Development builds | [GitHub Actions](https://github.com/susil0311/Sonora-music/actions) — open a successful build and select its APK artifact |
| Android TV | [TV build and installation guide](tv/README.md) |
| Wear OS | [Wear OS build and installation guide](wearos/README.md) |

The phone app requires **Android 8.0 (API 26)** or newer.

For Android, download the appropriate APK, extract the ZIP first if it came from an Actions artifact, and open the APK from your device. Android may ask you to allow installation from your browser or file manager. Keep the same app variant and signing key when updating an existing installation.

Development builds may contain unfinished features or regressions. If no public release is published yet, the Actions artifacts and source build instructions below are the available development options.

## Sonora 2.0 development

The latest Android development line includes **Sonora Recognition**, nearby Listen Together,
Soundprint, the updated Ringtone Studio and portable Hidden Sessions backups. These are
development features, not a claim that every device or stable release supports them.

[Latest development branch](https://github.com/susil0311/Sonora-music/tree/sonora-recognition) ·
[Android build history](https://github.com/susil0311/Sonora-music/actions/workflows/android.yml)

## Features

### Discover and organize

- Browse, search and play YouTube Music; organize liked songs, artists and playlists.
- **Sonora Recognition (Android):** identify nearby music from Search, the recognition widget, Quick Settings tile or app shortcut. Matches can return early during a 12-second capture; play a confidently resolved catalogue track or choose a version. Clearable, searchable history stays on-device. Optional offline retry stores only a fingerprint (up to five, expiring after 24 hours); no microphone runs in the background. Default matching uses Shazam’s unofficial fingerprint endpoint; optional AudD fallback needs a user-supplied API token and explicit consent to send a short audio clip.
- Personalized Home with time-of-day greetings, recommendations and listening recap shortcuts.
- Organize playlists with list and grid layouts, custom order, offline downloads and local music collections.
- Connect your Spotify account to access playlists and Liked Songs; playback is resolved through supported audio sources, not through Spotify’s audio service.
- Play local files, offline downloads and cached music where available.

### A more capable audio player

- Gapless playback, adjustable crossfade and **Automix (beta)** for beat-matched transitions.
- YouTube streaming with shared stream resolution, cached URLs, queue read-ahead and improved selected-song startup.
- Resumable optional AutoMix and Karaoke model downloads, with independent download progress and retry.
- Optional add-on audio sources, including Qobuz, Lossless FLAC and JioSaavn by Mornye, plus compatible add-on servers.
- Configure source priority, search timeout and Direct Source Stream according to your listening preferences.
- Set separate Wi-Fi and mobile quality limits, use the equalizer and sleep timer, or inspect the audio pipeline and playback format.
- Bit-perfect USB output with compatible equipment and an appropriate source and output configuration.
- HTTP or SOCKS5 proxy support, including authentication and per-source overrides. [Proxy configuration](docs/PROXY.md)

Lossless playback and audio output quality depend on the recording, available source, network, device and output settings. A displayed source format does not guarantee the same format at a physical audio endpoint.

### Lyrics and creative tools

- Word-synced lyrics when timing data is available, with artwork-driven visual treatments and optional [lyrics translation](docs/LYRICS_TRANSLATION.md).
- **Karaoke (beta)** for compatible devices and tracks; optional models may be required.
- Share lyric cards as images or videos.
- **Sonora Canvas** — create Sonora-branded playlist cards with cover art, track previews, descriptions and author details when available.
- **Ringtone Studio** — choose a preset or custom duration, trim on a fixed full-song timeline with a thin unselected track and thick selected range (no waveform analysis or zoom), preview with optional looping and fades, and export or apply the clip. Choose 128, 192, 256 or 320 kbps AAC encoding targets. A higher encoding target does not improve the original recording.

### Listen Together

**Online rooms** use the configured Sonora server. **Nearby rooms (Android)** work on a directly connected local network or phone hotspot without a Google account or public room server.

- Create a room, share an invite, synchronize playback and choose who can control the shared queue.
- Chat in public room Whispers or, in supported online rooms, private Whispers. React, send playback moments, request songs, vote on the queue and run advisory polls.
- Keep personal local playback private; rejoin an online room safely when you are ready to sync again.
- Find nearby rooms using local-network discovery, optional Bluetooth discovery on supported Android devices, QR invitations or manual address entry. Verify the pairing code before admitting members.
- Nearby rooms use encrypted peer connections, adaptive playback scheduling and drift correction. Members can see whether others are listening, buffering or paused.
- Explicitly share a permitted local audio file with nearby listeners (temporary encrypted transfer, up to 24 MiB or one hour); each device resolves catalogue tracks through its own sources.
- Hand hosting off to a connected listener when supported, or review compact session summaries. Active shared local audio cannot be handed off; nearby chat is not end-to-end encrypted against the host.

[Join an online room](https://sonora-music-production.up.railway.app/listen-together) ·
[Service status](https://sonora-music-production.up.railway.app/status) ·
[Nearby setup and limitations](docs/nearby-listen-together.md) · [Server documentation](backend/README.md)

### Your listening identity

- **Soundprint** — a personal listener identity, separate from YouTube Music sign-in. The redesigned onboarding creates your signature, and Settings lets you revisit and save or share the card with optional listening statistics.
- **Sonora Replay** — explore your listening time, most-played tracks, artists and albums across this week, this month, this year or all time. Share visual recap cards and stories.
- Optional Google Drive backup and restore for supported configurations, including Replay history across connected devices. Local backup tools are also available.
- Artwork-driven themes, animated covers where available, translucent player controls and listening history.
- Discord Rich Presence, Last.fm and ListenBrainz scrobbling.
- Supported Cast receivers, Android Auto, Android TV and Wear OS integration.

### Hidden Sessions

Sonora includes an optional curated collection and a companion maintainer studio. The studio supports
drafts, text and track editing, version history, concurrent-publish protection, and versioned JSON
backup/import to move a collection between deployments without transferring the music files or admin
credentials. The app falls back to its bundled collection when the optional service is unavailable.

[Hidden Sessions deployment and backup guide](backend/secret-mixtape/README.md)

### Ideas for future versions

These are **proposed ideas**, not features available in current builds or release commitments:

- **Sonora Moments:** save and revisit labelled song timestamps, optionally opening a moment in Ringtone Studio.
- **Smart Playlists and Playlist Doctor:** rule-based collections and tools to identify duplicates or unavailable tracks.
- **Audio Profiles:** device-specific audio settings for different listening environments.
- **Sonora Time Capsule and Diary:** private, personal playlists and memories tied to dates and songs.

## Platforms

| Platform | Experience | Documentation |
| :--- | :--- | :--- |
| **Android** | Main music player and library | [Build guide](CONTRIBUTING.md) |
| **Android TV / Google TV** | Remote-first interface, playback and synced lyrics | [TV](tv/README.md) |
| **Wear OS** | Phone playback controls and compatible watch audio output | [Wear OS](wearos/README.md) |
| **Web** | Web player and companion browser extension source | [Web player](web/README.md) |

## Build from source

The Android phone app uses Kotlin, Jetpack Compose and Media3. The repository also includes shared playback and UI modules, native audio components, the Go Listen Together server and the companion platforms.

**Requirements for Android development**

- JDK 17
- Android SDK platform 37 (target SDK 36, minimum SDK 26)
- Android NDK and CMake 3.22.1 for native audio components

Clone or fork the repository, select the active development branch you intend to build, and open the project in Android Studio. From the repository root:

```bash
./gradlew :app:assembleDevDebug
./gradlew :app:testDevDebugUnitTest
```

On Windows, use `gradlew.bat` instead of `./gradlew`.

The development APK is written under `app/build/outputs/apk/dev/debug/`. Optional connected services may need their own configuration; release signing requires your own signing configuration.

<details>
<summary><strong>Repository guide</strong></summary>

| Directory | Purpose |
| :--- | :--- |
| [`app/`](app/) | Android phone app |
| [`shared/`](shared/) | Shared models, networking and playback logic |
| [`sharedUi/`](sharedUi/) | Shared UI components |
| [`native/`](native/) | Native audio components |
| [`tv/`](tv/) | Android TV app |
| [`wearos/`](wearos/) | Wear OS companion |
| [`web/`](web/) | Web player and browser extension |
| [`backend/`](backend/) | Website and Go Listen Together server |
| [`backend/secret-mixtape/`](backend/secret-mixtape/) | Optional Hidden Sessions backend and editor |

See the [backend guide](backend/README.md) for Go server configuration and the [web guide](web/README.md) for Node and browser extension setup.

</details>

## Contributing

Bug reports, thoughtful fixes and contributions are welcome. Please include your app version, device and reproduction steps when reporting an issue. Do not include account credentials, cookies, tokens or private room codes in public issues.

[Report an issue](https://github.com/susil0311/Sonora-music/issues) · [Contributing guide](CONTRIBUTING.md) · [Code of Conduct](CODE_OF_CONDUCT.md) · [Additional docs](ADDITIONAL.md)

## Credits

Sonora would not exist without [BitChord](https://github.com/kushagrasinghx/BitChord) and the open-source community.

- **BitChord:** The foundation of Sonora. Credit and thanks to Kushagra Singh and everyone who contributed upstream. [Upstream repository](https://github.com/kushagrasinghx/BitChord) · [BitChord contributors](https://github.com/kushagrasinghx/BitChord/graphs/contributors)
- **Audio extensions and USB audio:** Thanks to the UMtify project and extension authors for the Qobuz and Lossless FLAC packages, and to Mornye for its JioSaavn extension and USB audio reference. [Mornye extensions](https://github.com/mornyeapp/Mornye-Extension) · [Mornye](https://github.com/mornyeapp/Mornye)
- **Lyrics animation and providers:** Thanks to binimum for the lyrics animation reference and to lrc.red, BiniLyrics, BetterLyrics, LyricsPlus, SimpMusic, Unison, LastWave Lyrics, Megalobiz, KuGou, LRCLIB and Genius for their work on lyrics. [Lyrics animation reference](https://github.com/binimum/am-lyrics)
- **Ringtone feature inspiration:** Thanks to [Echo Music](https://github.com/EchoMusicApp/Echo-Music) for the ringtone editor reference; Sonora uses its own source resolver, trimming and design.
- **Song recognition:** Shazam-compatible fingerprint implementation adapted from [SimpMusic](https://github.com/maxrave-dev/SimpMusic), [Metrolist](https://github.com/MetrolistGroup/Metrolist), [Audile](https://github.com/aleksey-saenko/MusicRecognizer) and [SongRec](https://github.com/marin-m/SongRec) (GPL-3.0). The default provider receives a fingerprint, request timing and network address; no raw recording, real location or Sonora account credentials are sent to it. Optional AudD fallback sends a short in-memory recording only when enabled by the listener with their own token; it is never used for offline retries. Artwork may be loaded from provider CDNs.
- **Sonora contributors:** Thank you to everyone who has helped build, test or improve the app. [Sonora contributors](https://github.com/susil0311/Sonora-music/graphs/contributors)

## Support

If Sonora has earned a place in your daily rotation, you can help support its development.

In Sonora, open **Settings → About → Feed Our Developer**.

<div align="center">

<img src="upi_support.png" alt="UPI QR code to support Sonora" width="230" />

<sub>Maintained by <a href="https://github.com/susil0311">Susil Kumar</a>.</sub>

</div>

## Privacy and disclaimer

Sonora is an unofficial client. Google, YouTube, Spotify and the other services it connects to are operated by their respective owners. Sonora is not affiliated with or endorsed by those services or the BitChord project. Some optional features rely on connected providers, network availability and compatible devices. Recognition uses external matching, even though saved history and optional retry fingerprints are stored locally. Nearby rooms do not use the online room server. Music availability, account access and third-party features can change independently of Sonora. Respect the applicable service terms and rights of content owners.

[Website and service privacy policy](https://sonora-music-production.up.railway.app/privacy) · [Terms of service](https://sonora-music-production.up.railway.app/terms) · [Service status](https://sonora-music-production.up.railway.app/status)

## License

Sonora is released under the GNU General Public License v3.0. See [LICENSE](LICENSE).


