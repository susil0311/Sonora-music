package moe.susil.sonora

import android.app.Application
import android.app.ActivityManager
import android.content.Context
import androidx.annotation.OptIn
import androidx.compose.ui.ComposeUiFlags
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.media3.common.util.UnstableApi
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.disk.DiskCache
import coil3.disk.directory
import coil3.memory.MemoryCache
import coil3.request.allowHardware
import coil3.request.crossfade
import coil3.svg.SvgDecoder
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import okhttp3.OkHttpClient
import moe.susil.sonora.auth.AuthStore
import moe.susil.sonora.data.DebugLog
import moe.susil.sonora.data.Http
import moe.susil.sonora.data.YouTubeThumbnailFallback
import moe.susil.sonora.data.lyrics.LyricsTranslation
import androidx.appcompat.app.AppCompatDelegate
import moe.susil.sonora.ui.player.AndroidPlayerHost
import moe.susil.sonora.ui.player.PlayerPlatform
import moe.susil.sonora.data.canvas.CanvasCache
import moe.susil.sonora.data.smb.SmbCoverFetcher
import moe.susil.sonora.data.webdav.WebDavCoilAuth
import moe.susil.sonora.data.canvas.SpotifyToken
import moe.susil.sonora.data.spotify.SpotifyLibrary
import moe.susil.sonora.playback.AudioCache
import moe.susil.sonora.playback.LastPlayed
import moe.susil.sonora.playback.BoundedContextPersistence
import moe.susil.sonora.playback.OriginalVersion
import moe.susil.sonora.data.innertube.Innertube
import moe.susil.sonora.data.innertube.AndroidStreamHooks
import moe.susil.sonora.data.listentogether.ListenTogether
import moe.susil.sonora.data.scrobbling.LastFM
import moe.susil.sonora.data.scrobbling.ScrobbleRetry
import moe.susil.sonora.data.settings.AppSettings
import moe.susil.sonora.data.settings.SearchHistory
import moe.susil.sonora.data.sources.SourceRegistry
import moe.susil.sonora.data.stats.ArtistFacts
import moe.susil.sonora.data.stats.ListeningStats
import moe.susil.sonora.download.Downloads
import moe.susil.sonora.download.PlaylistSync
import androidx.work.Configuration
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlin.concurrent.thread

class SonoraApplication : Application(), SingletonImageLoader.Factory, Configuration.Provider {
    private var motionPressure: moe.susil.sonora.ui.navigation.RuntimeMotionPressure? = null

    @Suppress("DEPRECATION")
    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        motionPressure?.onTrimMemory(level)
    }


    init {
        // SLF4J (through Ktor) has no provider here and says so on System.err, which
        // R8's Log stripping cannot reach. Only errors from its own setup in a release
        // build. In the constructor, ahead of the content providers that can reach it first.
        if (!BuildConfig.DEBUG) System.setProperty("slf4j.internal.verbosity", "ERROR")
    }

    /** Asked for on first use rather than at launch; see [PlaylistSync.init]. */
    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder().build()

    @OptIn(UnstableApi::class)
    @kotlin.OptIn(ExperimentalComposeUiApi::class)
    override fun onCreate() {
        super.onCreate()
        AppIcon.migrateLegacySelection(this)
        // The player is drawn by the shared UI module; this is what it reads
        // underneath — settings, the Canvas decoder, outputs, the party.
        AndroidStreamHooks.installEarly()
        PlayerPlatform.install(AndroidPlayerHost(this))
        // Speed Dial is rendered by the newer 3x3 HomeDialSection; leave the
        // legacy SpeedDialShelf off so Home never shows two Speed Dial grids.
        moe.susil.sonora.ui.AppUi.install(moe.susil.sonora.ui.AndroidAppUiHost)
        // Sonora Connect: the desktop app on the same network finds this
        // phone while the process is up. Keys are read lazily off disk here;
        // the server itself starts on IO.
        moe.susil.sonora.connect.LanConnect.init(this)
        // The shared data layer (lyrics, the YouTube Music client) logs to
        // logcat on debug builds only, as the app's own DebugLog always has.
        if (BuildConfig.DEBUG) {
            DebugLog.sink = DebugLog.Sink { level, tag, message, error ->
                when (level) {
                    'D' -> android.util.Log.d(tag, message, error)
                    'I' -> android.util.Log.i(tag, message, error)
                    'W' -> android.util.Log.w(tag, message, error)
                    else -> android.util.Log.e(tag, message, error)
                }
            }
        } else {
            // R8 strips android.util.Log from a release build (proguard-rules.pro);
            // this stops Media3 composing the lines it would have handed it.
            androidx.media3.common.util.Log.setLogLevel(androidx.media3.common.util.Log.LOG_LEVEL_OFF)
            // java.util.logging reaches logcat without android.util.Log, through
            // the handler Android installs on its root logger — the Discord
            // gateway's connection chatter went out that way.
            java.util.logging.LogManager.getLogManager().reset()
            java.util.logging.Logger.getLogger("").level = java.util.logging.Level.OFF
        }
        // Compose re-votes the window's frame rate from dispatchDraw on every
        // frame (API 35+), and Samsung's View logs each vote together with a
        // stack walk of its caller: measured on an S22, 8,000 lines in two
        // minutes, two stack traces built on the main thread per frame. The app
        // asks for its refresh rate itself (MainActivity.applyPerformanceMode),
        // so those votes buy nothing — and they kept resetting that request.
        ComposeUiFlags.isAdaptiveRefreshRateEnabled = false
        // The Spotify library and import live in the shared module; the tokens are the WebView's.
        SpotifyLibrary.auth = SpotifyLibrary.Auth {
            SpotifyToken.accessToken()?.let { SpotifyLibrary.Tokens(it, SpotifyToken.clientToken()) }
        }
        // The per-app language picker, which YouTube Music's `hl` follows.
        // Full tag (zh-Hant / zh-Hans preserved); Innertube maps to hl/gl.
        Innertube.appLanguage = { AppCompatDelegate.getApplicationLocales().get(0)?.toLanguageTag() }
        migrateScriptOnlyAppLocale()
        LyricsTranslation.cacheDir = cacheDir
        moe.susil.sonora.data.aifilter.AiSongs.warmUp()
        moe.susil.sonora.data.LocalSongInfo.install(this)
        moe.susil.sonora.playback.ModelDownloads.install(java.io.File(filesDir, "models"))
        moe.susil.sonora.data.preview.PreviewReset.profileFile = java.io.File(filesDir, "preview_profile.tsv")
        moe.susil.sonora.ui.screens.PreviewFeed.isMetered = {
            getSystemService(android.net.ConnectivityManager::class.java)?.isActiveNetworkMetered == true
        }
        // PlaybackService shares this process, so seeding the cookie here means
        // stream resolution is authenticated from the first play onwards.
        authStore = AuthStore(this)
        // Opened off the main thread, alongside everything below: none of these
        // reads a setting or the session, and between them they are the slowest
        // opens at startup — SourceRegistry's encrypted store most of all.
        // Started only once [AuthStore] exists, because both encrypted stores
        // share one keystore master key and a first launch must not have two
        // threads racing to create it. Joined before onCreate returns, so
        // nothing that runs after startup can see any of them half open.
        val backgroundInit = thread(name = "startup-init") {
            SourceRegistry.init(this)
            AndroidStreamHooks.initInnerTubeX(this)
            // Register only the context; the video cache opens on its first
            // data-source request, rather than competing with startup IO.
            CanvasCache.init(this)
        }
        // Migration-safe: an old single cookie becomes the first encrypted
        // session, while newer installs restore the profile the listener chose.
        val restoredSession = authStore.activeSession
        if (restoredSession != null && authStore.activeAccountId == null) {
            authStore.select(restoredSession.accountId, restoredSession.activeProfileId)
        }
        authStore.cookie = restoredSession?.cookie
        Innertube.cookie = restoredSession?.cookie
        // Which account that cookie actually acts as. Read here rather than on
        // demand so the answer is usually in hand before the first request needs
        // it: a play registered under the wrong account is indistinguishable, to
        // the listener, from one that was never registered at all. Fire and
        // forget — every caller works without it, just less precisely.
        if (restoredSession != null) {
            // After the cookie, never before: setting the cookie clears any
            // channel the last session was acting as, so restoring the choice
            // first would restore it into the value about to be wiped.
            restoredSession.profiles.firstOrNull { it.profileId == restoredSession.activeProfileId }
                ?.let { Innertube.selectChannel(it.pageId, it.dataSyncId, it.authUser) }
            CoroutineScope(Dispatchers.IO).launch { Innertube.ensureSessionScope() }
        }
        AppSettings.init(this, authStore)
        moe.susil.sonora.data.MusicTastePreferences.init(this)
        // Cache index opening, directory migration and metadata invalidation are
        // disk work. Start them alongside the remaining independent setup, with
        // the settings already loaded and a join at the old readiness boundary.
        val audioCacheInit = thread(name = "startup-audio-cache") {
            AudioCache.init(this)
        }
        motionPressure = moe.susil.sonora.ui.navigation.RuntimeMotionPressure(this).also { it.install() }
        moe.susil.sonora.data.RecommendationPreferences.init(this, authStore)
        // The durable scrobble queue: it has to be open before the first listen
        // can be accepted, and delivery starts from the flush below.
        ScrobbleRetry.install(this)
        // After AppSettings: fetches Automix's models as soon as Automix is on,
        // rather than waiting for the first song it would mix.
        moe.susil.sonora.playback.karaoke.KaraokeDevice.install(this)
        moe.susil.sonora.playback.smart.AutomixModels.install(this)
        // Restores the addon token, so the first search after a process restart
        // doesn't have to attest the device again.
        moe.susil.sonora.data.sources.addon.AddonAuth.init(this)
        // Before anything resolves a track: an addon with `checkValidLossless`
        // is gated on this, and the gate reads "no" until it has looked.
        moe.susil.sonora.playback.audio.LosslessOutput.init(this)
        // Restores a party this device is still a member of, so a process death
        // mid-session is something the rest of the party never sees. The socket
        // and the clock offset are not restored — both are re-established on
        // the next connect, which is the only way to be sure they are current.
        ListenTogether.init(this)
        SearchHistory.init(this)
        LastPlayed.init(this)
        BoundedContextPersistence.init(this)
        // Which tracks the listener has reverted to YouTube's own upload. Read
        // by [Song.toMediaItem], so it has to be open before the restart
        // snapshot below is turned back into queue items.
        OriginalVersion.init(this)
        // What's already saved to Downloads, and the playlist sync that reads
        // it. Both parsed on their own thread: [Downloads.init] decodes three
        // JSON blobs whose size follows the size of someone's download library,
        // and doing that between process start and the first frame is a cost
        // that only grows with use.
        //
        // Started here rather than in [backgroundInit] because PlaylistSync
        // reads a setting as well as the record, so it has to follow
        // [AppSettings.init] above; joined below, so everything after startup —
        // including the orphan reclamation, which treats the record as its list
        // of live files — still sees a fully loaded one.
        val recordInit = thread(name = "startup-records") {
            moe.susil.sonora.data.lyrics.LyricsPicks.install(java.io.File(filesDir, "lyrics_picks.tsv"))
            Downloads.init(this)
        }
        // The device's own listening record. Opened here rather than in
        // PlaybackService because the Replay page reads it from the UI side and
        // both live in this process — one owner, one directory.
        ListeningStats.init(this)
        // After AppSettings, whose switch decides whether half of it runs.
        ArtistFacts.init(this)
        // PlaybackService and the app share this single cache. Keep the
        // previous readiness boundary: nothing below sees a half-open index.
        audioCacheInit.join()
        // The offscreen WebView that mints a Spotify access token from the
        // listener's own session cookie needs a Context, and nothing in the
        // suspend call chain that reaches it (a track's canvas lookup) has
        // one to hand — see SpotifyToken's doc for why.
        SpotifyToken.init(this)
        // Record the installed version, but keep ordinary artwork across updates.
        // Coil keys its cached content by request; if a future release changes
        // the on-disk format it can explicitly migrate the image cache directory.
        AppSettings.consumeVersionUpdate(BuildConfig.VERSION_CODE)
        recordInit.join()
        // Deliberately still on the main thread: init registers a lifecycle
        // observer, and Android refuses addObserver off it. The join above is
        // what lets it read a record that is already loaded rather than racing
        // the decode.
        PlaylistSync.init(this)
        // Before anything could run a scheduled backup: its worker reads the
        // account and the schedule this loads.
        moe.susil.sonora.data.backup.DriveBackup.init(this)
        // Initialize LastFM with saved settings if available
        initLastfm()
        // The public "apps open right now" count; see Presence.
        moe.susil.sonora.data.presence.AndroidPresence.install(this)
        backgroundInit.join()
        // Offline packages no record points at are reclaimed away from the
        // startup path: a save interrupted by process death, or a re-download
        // whose directory moved, leaves the whole package — segments, lyrics
        // and cover — with nothing that will ever read it. Deliberately after
        // [Downloads.init] (the record is the reference) and off the joined
        // thread, because deleting files is not something the first frame should
        // wait for, and the age guard means nothing in flight can match.
        CoroutineScope(Dispatchers.IO).launch {
            // Large libraries can enumerate directories and artwork files for
            // seconds. Let the first screen and initial audio open settle first.
            delay(5_000L)
            Downloads.reclaimOrphanedPackages(this@SonoraApplication)
            Downloads.reclaimOrphanedArtwork(this@SonoraApplication)
        }
        // Listens queued before the app was killed go out now rather than
        // waiting for the next play to trigger a flush. Off the joined thread:
        // a service that is slow to answer must not delay the first frame.
        ScrobbleRetry.flushAsync()
    }

    /**
     * Coil's own transport, separate from [Http][moe.susil.sonora.data.Http]'s
     * playback-tuned client.
     *
     * Wikimedia (which serves signature art) answers generic clients with
     * HTTP 403 under its User-Agent policy, so every image request carries an
     * identifying agent. Anything else falls through to Coil's own fetchers.
     */
    private val coilHttpClient: OkHttpClient by lazy {
        // Artwork follows the same proxy route as the music it illustrates.
        // The transport client, since WebDAV covers carry their credential
        // per request (WebDavCoilAuth); and a dispatcher of its own, as
        // before, so a screen of artwork never queues audio requests.
        Http.transportClient.newBuilder()
            .dispatcher(okhttp3.Dispatcher().apply {
                // Keep artwork bursts from competing with audio and UI work,
                // particularly on devices with little RAM.
                maxRequests = if (lowRamDevice) 8 else 16
                maxRequestsPerHost = if (lowRamDevice) 3 else 5
            })
            .addInterceptor { chain ->
                chain.proceed(
                    chain.request().newBuilder()
                        .header(
                            "User-Agent",
                            "Sonora/${BuildConfig.VERSION_NAME} (Android; +https://github.com/susil0311/Sonora-music)",
                        )
                        .build(),
                )
            }
            .build()
    }

    /**
     * Artwork loading, which was previously left entirely on Coil's defaults.
     *
     * The defaults aren't unreasonable, but the disk cache is sized at 2% of
     * free space — which on a full phone is the 10MB floor, a few screens of
     * covers, and covers are exactly the thing worth still having tomorrow.
     * Naming a directory alongside it keeps that cache somewhere identifiable
     * rather than in the process's temp dir.
     */
    private val lowRamDevice: Boolean by lazy {
        (getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager)?.isLowRamDevice == true
    }

    override fun newImageLoader(context: PlatformContext): ImageLoader =
        ImageLoader.Builder(context)
            // Covers on the WebDAV server need the credential or every one
            // of them 401s — which reads as "this track has no artwork".
            // Coil's own transport never sees Http.client's interceptor, so
            // the header is attached per request instead. See WebDavCoilAuth.
            .components {
                add(WebDavCoilAuth())
                // A larger YouTube cover than the video has 404s; this
                // falls back to the size every video has. See the class.
                add(YouTubeThumbnailFallback())
                // Covers filed on the SMB share; anything else falls
                // through to Coil's own fetchers. See SmbCoverFetcher.
                add(SmbCoverFetcher.Factory())
                // Artist signatures are usually SVG, which Coil can't
                // decode without this. See ArtistSignatureRepository.
                add(SvgDecoder.Factory())
                // Wikimedia 403s Coil's default client; see [coilHttpClient].
                add(OkHttpNetworkFetcherFactory(callFactory = { coilHttpClient }))
            }
            .memoryCache {
                MemoryCache.Builder()
                    .maxSizePercent(context, if (lowRamDevice) 0.10 else 0.20)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(cacheDir.resolve("image_cache"))
                    .maxSizeBytes(100L * 1024 * 1024)
                    .build()
            }
            // Covers arriving with a hard cut read as the list flickering as
            // it scrolls; a short fade reads as them developing.
            .crossfade(if (lowRamDevice) 0 else 200)
            .allowHardware(!emulatedGpu)
            .build()

    /**
     * Whether graphics here go through an emulator's GL translator rather than
     * a real GPU driver — see [newImageLoader].
     *
     * On BlueStacks (Android 9) uploading a hardware bitmap aborts the whole
     * process: the renderer turns a cover into a texture, the translator
     * answers GL_INVALID_ENUM, and hwui's own error check kills the app —
     * `glGenTextures error! GL_INVALID_ENUM`, from RenderThread, each time the
     * app came back to the foreground with a 640px cover to decode. Covers in
     * ordinary bitmaps never take that path.
     *
     * Asked of the driver on disk rather than of build properties, because
     * emulators spoof those — BlueStacks reports itself as a Qualcomm Galaxy
     * S22. `libEGL_emulation` is the AOSP emulator's translator, which no
     * phone ships.
     */
    private val emulatedGpu: Boolean by lazy {
        listOf("/vendor/lib64", "/vendor/lib", "/system/lib64", "/system/lib")
            .any { java.io.File("$it/egl/libEGL_emulation.so").exists() }
    }

    private fun initLastfm() {
        val sessionKey = AppSettings.lastfmSessionKey.value
        if (sessionKey.isBlank()) return
        val endpoint = AppSettings.lastfmEndpoint.value.ifBlank { LastFM.DEFAULT_API_ENDPOINT }
        val apiKey = AppSettings.lastfmApiKey.value.trim()
        val secret = AppSettings.lastfmSecret.value.trim()
        if (apiKey.isBlank() || secret.isBlank()) return
        LastFM.configure(
            endpoint = endpoint,
            apiKey = apiKey,
            secret = secret,
            sessionKey = sessionKey,
        )
    }

    companion object {
        lateinit var authStore: AuthStore
            private set

        /**
         * One-time move from region-less script tags to regional ones.
         *
         * Early builds of the Simplified/Traditional picker stored `zh-Hant` /
         * `zh-Hans`. Android Views resolve those (script qualifiers), but the
         * shared Compose resources only match language + region — so Settings
         * read Traditional while the player read Simplified. Regional tags
         * match on both systems. Bare `zh` is left alone: it historically
         * meant Simplified.
         */
        private fun migrateScriptOnlyAppLocale() {
            val current = AppCompatDelegate.getApplicationLocales().get(0)?.toLanguageTag()
            val replacement = when (current) {
                "zh-Hant" -> "zh-TW"
                "zh-Hans" -> "zh-CN"
                else -> return
            }
            AppCompatDelegate.setApplicationLocales(
                androidx.core.os.LocaleListCompat.forLanguageTags(replacement),
            )
        }
    }
}
