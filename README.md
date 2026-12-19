<div align="center">

<img src="app/src/main/res/drawable-nodpi/ic_sonora_logo.png" alt="Sonora app icon" width="144" />

# Sonora

**An independent music app built for personal listening**

[![License](https://img.shields.io/github/license/susil0311/Sonora-music?style=for-the-badge&labelColor=0d1117)](LICENSE)
[![Listening now](https://sonora-listen-together.onrender.com/api/stats/live/badge.svg)](https://sonora-listen-together.onrender.com/api/stats/live)

[Download](#download) · [Features](#features) · [Credits](#credits) · [Contributing](#contributing) · [Support](#support)

</div>

Sonora is an independent fork of [BitChord](https://github.com/kushagrasinghx/BitChord) by [Kushagra Singh](https://github.com/kushagrasinghx). The original app is his work, and credit belongs to him and the BitChord contributors. Sonora is maintained by [Susil Kumar](https://github.com/susil0311) as a personal project.

## Features

### Listen and organize

- **Your music in one place.** Browse YouTube Music, organize playlists and liked songs, and play local files or offline downloads.
- **A more personal Home.** Time-of-day greetings, rotating messages, personalized recommendations, and a shortcut to your listening recap when it’s available.
- **Spotify playlists and Liked Songs.** Connect your account to bring your collection into Sonora.

### Playback and audio

- **Continuous playback.** Gapless playback, adjustable crossfade, and beta Automix for beat-matched transitions.
- **Optional audio sources.** Enable Qobuz, Lossless FLAC, or JioSaavn by Mornye from Audio Sources. You can also connect a compatible add-on server. Lossless playback depends on the source and recording.
- **Proxy support.** Configure an HTTP or SOCKS5 proxy for Sonora, with optional authentication and per-source overrides. [Proxy configuration](docs/PROXY.md)
- **Audio controls.** Set separate Wi-Fi and mobile quality limits, use the equalizer or sleep timer, and inspect the active codec, sample rate, and bit depth. Bit-perfect USB output is available with compatible hardware.

### Lyrics, sharing, and listening together

- **Lyrics that follow the music.** Sing along with word-synced lyrics where timing is available, or share a lyric card as an image or video.
- **Set songs as ringtones.** Pick a section, preview it, and save it as your phone ringtone with a dedicated audio quality choice.
- **Share playlists as images.** Export a Sonora-branded card with cover art, author and description where available, track count, and a preview of the first four tracks.
- **Listen Together.** Start a room, invite friends with a link or code, and listen in sync. [Server documentation](backend/README.md)
- **Listening activity.** Revisit your listening history and recap, scrobble to Last.fm or ListenBrainz, and share what’s playing through Discord Rich Presence.

### The Sonora experience

- **Artwork-driven design.** Album colors carry through to Now Playing, with animated artwork where available and translucent controls.
- **Beyond your phone.** The project includes an Android TV app and a Wear OS companion.

## Download

Get the Android APK from a successful run on [GitHub Actions](https://github.com/susil0311/Sonora-music/actions). Open the run and look under **Artifacts**.

## Credits

- **BitChord.** The foundation of Sonora. Credit and thanks to Kushagra Singh and everyone who contributed upstream. [Upstream repository](https://github.com/kushagrasinghx/BitChord) · [BitChord contributors](https://github.com/kushagrasinghx/BitChord/graphs/contributors)
- **Audio extensions and USB audio.** Thanks to the UMtify project and extension authors for the Qobuz and Lossless FLAC packages, and to Mornye for its JioSaavn extension and USB audio reference. [Mornye extensions](https://github.com/mornyeapp/Mornye-Extension) · [Mornye](https://github.com/mornyeapp/Mornye)
- **Lyrics animation and providers.** Thanks to binimum for the lyrics animation reference and to lrc.red, BiniLyrics, BetterLyrics, LyricsPlus, SimpMusic, Unison, LastWave Lyrics, Megalobiz, KuGou, LRCLIB, and Genius for their work on lyrics. [Lyrics animation reference](https://github.com/binimum/am-lyrics)
- **Ringtone feature inspiration.** Thanks to [Echo Music](https://github.com/EchoMusicApp/Echo-Music) for the ringtone editor reference; Sonora uses its own source resolver, trimming and design.
- **Sonora contributors.** Thank you to everyone who has helped build, test, or improve the app. [Sonora contributors](https://github.com/susil0311/Sonora-music/graphs/contributors)

## Contributing

For changes and project documentation, see the [Contributing Guide](CONTRIBUTING.md), [Code of Conduct](CODE_OF_CONDUCT.md), and [Additional Docs](ADDITIONAL.md).

## Support

In Sonora, open **Settings → About → Feed Our Developer**.

<img src="upi_support.png" alt="UPI QR code to support Sonora" width="300" />

## Disclaimer

Sonora is an unofficial client. Google, YouTube, Spotify, and the other services it connects to are operated by their respective owners. Sonora’s development and maintenance are independent of those services and the BitChord project.

## License

Sonora is released under the GNU General Public License v3.0. See [LICENSE](LICENSE).
