<div align="center">

<img src="Banner.png" alt="Sonora — music player" width="100%" />

**Your music. Your moments. Your way.**

An open-source music player for personal listening, with powerful audio controls,
expressive artwork, and shared listening experiences.

[![License: GPL-3.0](https://img.shields.io/github/license/susil0311/Sonora-music?style=flat-square)](LICENSE)
[![Android 8.0+](https://img.shields.io/badge/Android-8.0%2B-3DDC84?style=flat-square)](#download)
[![Service status](https://img.shields.io/badge/Listen_Together-Service_status-9B5DE5?style=flat-square)](https://sonora-listen-together.onrender.com/status)

[**Download**](#download) · [**Website**](https://sonora-listen-together.onrender.com/) · [Features](#features) · [Platforms](#platforms) · [Build from source](#build-from-source) · [Support](#support)

</div>

Sonora is an independent fork of [BitChord](https://github.com/kushagrasinghx/BitChord) by [Kushagra Singh](https://github.com/kushagrasinghx). The foundation is his work and that of the BitChord contributors. Sonora is maintained by [Susil Kumar](https://github.com/susil0311) as a personal open-source project.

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

## Features

### Discover and organize

- Browse, search and play YouTube Music; organize liked songs, artists and playlists.
- **Sonora Recognition (Android):** identify nearby music from Search, the recognition widget, Quick Settings tile or app shortcut. Matches can return early during a 12-second capture; play a confidently resolved catalogue track or choose a version. Clearable, searchable history stays on-device. Optional offline retry stores only a fingerprint (up to five, expiring after 24 hours); no microphone runs in the background. Default matching uses Shazam’s unofficial fingerprint endpoint; optional AudD fallback needs a user-supplied API token and explicit consent to send a short audio clip.
- Personalized Home with time-of-day greetings, recommendations and listening recap shortcuts.
- Connect your Spotify account to access playlists and Liked Songs; playback is resolved through supported audio sources, not through Spotify’s audio service.
- Play local files, offline downloads and cached music where available.

### A more capable audio player

- Gapless playback, adjustable crossfade and **Automix (beta)** for beat-matched transitions.
- YouTube streaming with shared stream resolution, cached URLs and queue read-ahead.
- Optional add-on audio sources, including Qobuz, Lossless FLAC and JioSaavn by Mornye, plus compatible add-on servers.
- Configure source priority, search timeout and Direct Source Stream according to your listening preferences.
- Set separate Wi-Fi and mobile quality limits, use the equalizer and sleep timer, or inspect the audio pipeline and playback format.
- Bit-perfect USB output with compatible equipment and an appropriate source and output configuration.
- HTTP or SOCKS5 proxy support, including authentication and per-source overrides. [Proxy configuration](docs/PROXY.md)

Lossless playback and audio output quality depend on the recording, available source, network, device and output settings. A displayed source format does not guarantee the same format at a physical audio endpoint.

### Lyrics and creative tools

- Word-synced lyrics when timing data is available, with artwork-driven visual treatments.
- **Karaoke (beta)** for compatible devices and tracks; optional models may be required.
- Share lyric cards as images or videos.
- **Sonora Canvas** — create Sonora-branded playlist cards with cover art, track previews, descriptions and author details when available.
- **Ringtone Studio** — choose a preset or custom duration, trim with a lightweight full-song timeline and preview the clip, and export or apply the clip. Choose 128, 192, 256 or 320 kbps AAC encoding targets. A higher encoding target does not improve the original recording.

### Listen Together

- Create a room, share a code or invite link, and listen with friends using synchronized playback.
- Share the queue and let the host choose who controls playback.
- Exchange room or private Whispers where enabled, react to messages and share playback moments.

[Join a room](https://sonora-listen-together.onrender.com/listen-together) · [Service status](https://sonora-listen-together.onrender.com/status) · [Server documentation](backend/README.md)

### Make it yours

- Artwork-driven themes, animated covers where available, translucent player controls and listening history.
- Discord Rich Presence, Last.fm and ListenBrainz scrobbling.
- Supported Cast receivers, Android Auto, Android TV and Wear OS integration.
- A few little surprises for curious listeners.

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
- **Sonora contributors:** Thank you to everyone who has helped build, test or improve the app. [Sonora contributors](https://github.com/susil0311/Sonora-music/graphs/contributors)

## Support

If Sonora has earned a place in your daily rotation, you can help support its development.

In Sonora, open **Settings → About → Feed Our Developer**.

<div align="center">

<img src="upi_support.png" alt="UPI QR code to support Sonora" width="230" />

<sub>Maintained by <a href="https://github.com/susil0311">Susil Kumar</a>.</sub>

</div>

- **Song recognition:** Shazam-compatible fingerprint implementation adapted from [SimpMusic](https://github.com/maxrave-dev/SimpMusic), [Metrolist](https://github.com/MetrolistGroup/Metrolist), [Audile](https://github.com/aleksey-saenko/MusicRecognizer) and [SongRec](https://github.com/marin-m/SongRec) (GPL-3.0). The default provider receives a fingerprint, request timing and network address; no raw recording, real location or Sonora account credentials are sent to it. Optional AudD fallback sends a short in-memory recording only when enabled by the listener with their own token; it is never used for offline retries. Artwork may be loaded from provider CDNs.

## Privacy and disclaimer

Sonora is an unofficial client. Google, YouTube, Spotify and the other services it connects to are operated by their respective owners. Sonora is not affiliated with or endorsed by those services or the BitChord project. Music availability, account access and third-party features can change independently of Sonora. Respect the applicable service terms and rights of content owners.

[Privacy policy](https://sonora-listen-together.onrender.com/privacy) · [Terms of service](https://sonora-listen-together.onrender.com/terms) · [Service status](https://sonora-listen-together.onrender.com/status)

## License

Sonora is released under the GNU General Public License v3.0. See [LICENSE](LICENSE).

