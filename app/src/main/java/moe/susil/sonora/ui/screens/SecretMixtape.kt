package moe.susil.sonora.ui.screens

import android.provider.Settings
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalBottomSheetProperties
import androidx.compose.material3.SheetState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import moe.susil.sonora.playback.RESOLVE_TIMEOUT_MS
import java.util.UUID
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.runtime.key
import kotlinx.coroutines.withTimeoutOrNull
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import moe.susil.sonora.BuildConfig
import moe.susil.sonora.R
import moe.susil.sonora.data.Http
import moe.susil.sonora.data.YtMusicRepository
import moe.susil.sonora.data.innertube.StreamResolver
import moe.susil.sonora.data.listentogether.ListenTogether
import moe.susil.sonora.data.model.CARD_ART_PX
import moe.susil.sonora.data.model.Song
import moe.susil.sonora.data.model.artworkAt
import moe.susil.sonora.data.settings.AppSettings
import moe.susil.sonora.data.sources.readBounded
import moe.susil.sonora.playback.PlayerState
import moe.susil.sonora.ui.haptics.Haptic
import moe.susil.sonora.ui.haptics.rememberHaptics
import moe.susil.sonora.ui.onboarding.OnboardingType
import moe.susil.sonora.ui.theme.rememberArtworkPalette
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Request


internal data class MixtapeEntry(
    val song: Song,
    val note: String? = null,
)

internal data class SecretMixtapeState(
    val title: String? = null,
    val subtitle: String? = null,
    val intro: String? = null,
    val caption: String? = null,
    val labels: Map<String, String> = emptyMap(),
    val shuffleAfter: Int = -1,
    val entries: List<MixtapeEntry> = DefaultMixtapeEntries,
    val metadata: Map<String, Song> = emptyMap(),
    val source: String = "local",
    val refreshFailed: Boolean = false,
)

@Serializable
private data class RemoteMixtapeTrack(
    val videoId: String,
    val title: String = "",
    val artist: String = "",
    val note: String? = null,
)

@Serializable
private data class RemoteMixtapePayload(
    val title: String? = null,
    val subtitle: String? = null,
    val intro: String? = null,
    val caption: String? = null,
    val labels: Map<String, String> = emptyMap(),
    val shuffleAfter: Int = -1,
    val tracks: List<RemoteMixtapeTrack> = emptyList(),
)

private val MixtapeJson = Json { ignoreUnknownKeys = true }

private val MixtapeTracks = listOf(
    Song("_Z6wxp-WPjw", "Munbe Vaa", "A.R. Rahman, Shreya Ghoshal, Naresh Iyer", null),
    Song("CTQvEx3ajJA", "Ennamo Edho", "Harris Jayaraj, Aalap Raju, Prashanthini, Emcee Jesz, Sricharan", null),
    Song("VuhgLQUE0aQ", "Hosanna", "A.R. Rahman, Vijay Prakash, Suzanne D’Mello, Blaaze", null),
    Song("lkMHudxfO0M", "Naan Un", "A.R. Rahman, Arijit Singh, Chinmayi", null),
    Song("-nBQFsq9UjQ", "Mudhal Mazhai", "Harris Jayaraj, R. Prasanna, Hariharan, Mahathi", null),
)

private val DefaultMixtapeEntries = MixtapeTracks.map { MixtapeEntry(song = it) }

private const val REMOTE_FETCH_TIMEOUT_SECONDS = 4L

internal fun mixtapeQueue(
    metadata: Map<String, Song>,
    baseTracks: List<Song> = MixtapeTracks,
): List<Song> = baseTracks.map { track ->
    metadata[track.videoId]?.takeIf { it.videoId == track.videoId } ?: track
}

// Each queue entry gets its own identity, even when two sleeves share a video.
internal fun SecretMixtapeState.queuePrefix(): String {
    val sequence = entries.joinToString("|") { it.song.videoId }
    return "mix:${UUID.nameUUIDFromBytes(sequence.toByteArray())}:"
}

internal fun SecretMixtapeState.playingPage(current: Song?): Int? {
    val id = current?.queueEntryId ?: return null
    val prefix = queuePrefix()
    if (!id.startsWith(prefix)) return null
    val index = id.removePrefix(prefix).substringBefore(':').toIntOrNull() ?: return null
    return index.takeIf { entries.getOrNull(it)?.song?.videoId == current.videoId }
}

internal fun playbackTape(state: SecretMixtapeState, index: Int, selected: Song, session: UUID? = null): List<Song> {
    val tracks = state.entries.map { state.displaySong(it.song) }
    if (tracks.getOrNull(index)?.videoId != selected.videoId) return emptyList()
    val prefix = session?.let { state.queuePrefix() }
    fun entry(i: Int, track: Song) = if (prefix == null) track else
        track.copy(queueEntryId = "$prefix$i:$session")
    val tail = tracks.drop(index + 1).mapIndexed { offset, track -> entry(index + offset + 1, track) }
    val ordered = if (state.entries === DefaultMixtapeEntries) 3 else state.shuffleAfter
    val fixed = if (ordered < 0) tail.size else (ordered - index - 1).coerceAtLeast(0)
    return listOf(entry(index, selected)) + tail.take(fixed) + tail.drop(fixed).shuffled()
}

internal fun SecretMixtapeState.displaySong(seed: Song): Song {
    val enriched = resolveMixtapeSong(seed, metadata)
    if (entries === DefaultMixtapeEntries || enriched === seed) return enriched
    return enriched.copy(
        title = seed.title.takeUnless { it == seed.videoId || it.isBlank() } ?: enriched.title,
        artist = seed.artist.ifBlank { enriched.artist },
    )
}

internal val LocalSessionLabels = compositionLocalOf<Map<String, String>> { emptyMap() }

@Composable
internal fun sessionText(id: Int): String {
    val key = when (id) {
        R.string.sessions_behind_music -> "sessions_behind_music"
        R.string.sessions_creator_note -> "sessions_creator_note"
        R.string.sessions_creator_signature -> "sessions_creator_signature"
        R.string.sessions_unlock_hint -> "sessions_unlock_hint"
        R.string.sessions_unlock_curious -> "sessions_unlock_curious"
        R.string.sessions_unlock_intermediate -> "sessions_unlock_intermediate"
        R.string.sessions_unlock_found -> "sessions_unlock_found"
        R.string.sessions_unlock_private -> "sessions_unlock_private"
        R.string.sessions_open_envelope -> "sessions_open_envelope"
        R.string.sessions_private_collection -> "sessions_private_collection"
        R.string.sessions_heading_first -> "sessions_heading_first"
        R.string.sessions_heading_second -> "sessions_heading_second"
        R.string.sessions_between_us -> "sessions_between_us"
        R.string.sessions_note_fallback -> "sessions_note_fallback"
        R.string.sessions_play_track -> "sessions_play_track"
        R.string.sessions_pause_track -> "sessions_pause_track"
        R.string.sessions_resume_track -> "sessions_resume_track"
        R.string.sessions_loading_track -> "sessions_loading_track"
        R.string.sessions_confirmation_heading -> "sessions_confirmation_heading"
        R.string.sessions_confirmation_message -> "sessions_confirmation_message"
        R.string.sessions_confirmation_closing -> "sessions_confirmation_closing"
        R.string.sessions_confirmation_signature -> "sessions_confirmation_signature"
        R.string.sessions_dismiss_confirmation -> "sessions_dismiss_confirmation"
        R.string.secret_mixtape_keep -> "secret_mixtape_keep"
        R.string.secret_mixtape_unavailable -> "secret_mixtape_unavailable"
        R.string.secret_mixtape_previous_track -> "secret_mixtape_previous_track"
        R.string.secret_mixtape_next_track -> "secret_mixtape_next_track"
        R.string.secret_mixtape_host_locked -> "secret_mixtape_host_locked"
        R.string.secret_mixtape_retry -> "secret_mixtape_retry"
        else -> return stringResource(id)
    }
    return LocalSessionLabels.current[key] ?: stringResource(id)
}

@Composable
private fun trackCounter(index: Int, count: Int): String {
    val prefix = LocalSessionLabels.current["sessions_track_index"] ?: return stringResource(R.string.sessions_track_index, index, count)
    return "$prefix ${index.toString().padStart(2, '0')} / ${count.toString().padStart(2, '0')}"
}

internal fun resolveMixtapeSong(song: Song, metadata: Map<String, Song>): Song =
    metadata[song.videoId]?.takeIf { it.videoId == song.videoId } ?: song

/**
 * Accepts either the full `/api/mixtape` endpoint or a bare Vercel deployment
 * origin (which would otherwise return the HTML editor instead of JSON).
 */
internal fun normalizeMixtapeEndpointUrl(raw: String): String? {
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) return null
    val parsed = trimmed.toHttpUrlOrNull() ?: return null
    return if (parsed.pathSegments.all { it.isEmpty() }) {
        parsed.newBuilder().addPathSegments("api/mixtape").build().toString()
    } else {
        parsed.toString()
    }
}

internal fun parseRemoteMixtapeJson(raw: String): SecretMixtapeState? = runCatching {
    val payload = MixtapeJson.decodeFromString(RemoteMixtapePayload.serializer(), raw)
    val entries = payload.tracks.mapNotNull { track ->
        val id = track.videoId.trim()
        if (id.isEmpty()) return@mapNotNull null
        MixtapeEntry(
            song = Song(
                videoId = id,
                title = track.title.trim().ifEmpty { id },
                artist = track.artist.trim(),
                thumbnailUrl = null,
            ),
            note = track.note?.trim()?.takeIf { it.isNotEmpty() },
        )
    }
    if (entries.isEmpty()) return@runCatching null
    SecretMixtapeState(
        title = payload.title?.trim()?.takeIf { it.isNotEmpty() },
        subtitle = payload.subtitle?.trim()?.takeIf { it.isNotEmpty() },
        intro = payload.intro?.trim()?.takeIf { it.isNotEmpty() },
        caption = payload.caption?.trim()?.takeIf { it.isNotEmpty() },
        entries = entries,
        source = "server",
        labels = payload.labels.filterValues { it.isNotBlank() },
        shuffleAfter = payload.shuffleAfter.takeIf { it in -1..12 } ?: -1,
    )
}.getOrNull()

/**
 * Resolves metadata and verifies that the chosen song's stream resolves before
 * touching the active player queue.
 */
internal suspend fun prepareMixtapeTrack(
    song: Song,
    metadata: Map<String, Song>,
    fetchSong: suspend (String) -> Song? = { id ->
        YtMusicRepository.trackLinks(id).getOrNull()
    },
    verifyStream: suspend (String) -> Boolean = { id ->
        try {
            StreamResolver.resolve(id).isNotBlank()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            false
        }
    },
): Song? {
    var candidate = resolveMixtapeSong(song, metadata)
    if (candidate.thumbnailUrl.isNullOrBlank()) {
        val fetched = try {
            fetchSong(song.videoId)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            null
        }
        if (fetched != null && fetched.videoId == song.videoId) {
            candidate = fetched
        }
    }
    return if (verifyStream(candidate.videoId)) candidate else null
}

/**
 * Refreshes any missing track metadata and confirms the opener stream resolves
 * before the active playback queue is touched.
 */
internal suspend fun prepareMixtapeQueue(
    metadata: Map<String, Song>,
    fetchSong: suspend (String) -> Song? = { id ->
        YtMusicRepository.trackLinks(id).getOrNull()
    },
    verifyStream: suspend (String) -> Boolean = { id ->
        try {
            StreamResolver.resolve(id).isNotBlank()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            false
        }
    },
): List<Song>? {
    val enriched = metadata.toMutableMap()
    for (track in MixtapeTracks) {
        if (enriched[track.videoId]?.videoId != track.videoId) {
            val fetched = try {
                fetchSong(track.videoId)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                null
            }
            if (fetched != null && fetched.videoId == track.videoId) {
                enriched[track.videoId] = fetched
            }
        }
    }
    val queue = mixtapeQueue(enriched)
    val opener = queue.firstOrNull() ?: return null
    return if (verifyStream(opener.videoId)) queue else null
}

internal object SecretMixtapeRepository {
    private val preloadMutex = Mutex()
    private var loadedEndpoint: String? = null
    private val _state = MutableStateFlow(SecretMixtapeState())
    val state: StateFlow<SecretMixtapeState> = _state.asStateFlow()

    /**
     * Preloads remote mixtape config (when [endpointUrl] is configured) and
     * track metadata in parallel so the secret sheet opens ready to swipe and play.
     */
    suspend fun preload(
        endpointUrl: String = BuildConfig.SECRET_MIXTAPE_URL,
        context: android.content.Context? = null,
        loadMetadata: Boolean = true,
        onCached: (SecretMixtapeState) -> Unit = {},
        onReady: (SecretMixtapeState) -> Unit = {},
        fetchRemote: suspend (String) -> String? = ::fetchRemoteMixtapeJson,
        fetchSong: suspend (String) -> Song? = { id ->
            YtMusicRepository.trackLinks(id).getOrNull()
        },
    ) {
        preloadMutex.withLock {
            val url = normalizeMixtapeEndpointUrl(endpointUrl)
            if (url != loadedEndpoint) {
                loadedEndpoint = url
                _state.value = SecretMixtapeState()
            }
            val preferences = if (url != null && context != null) withContext(Dispatchers.IO) {
                context.getSharedPreferences("secret_mixtape", android.content.Context.MODE_PRIVATE)
            } else null
            fun publish(tape: SecretMixtapeState) {
                val ids = tape.entries.mapTo(hashSetOf()) { it.song.videoId }
                _state.value = tape.copy(metadata = _state.value.metadata.filterKeys { it in ids })
            }
            if (url == null) {
                publish(SecretMixtapeState())
            } else {
                val cached = withContext(Dispatchers.IO) {
                    if (preferences?.getString("endpoint", null) == url)
                        preferences?.getString("published_v2", null)?.let(::parseRemoteMixtapeJson)
                    else null
                }
                val raw = coroutineScope {
                    val response = async {
                        try {
                            fetchRemote(url)
                        } catch (cancelled: CancellationException) {
                            throw cancelled
                        } catch (_: Exception) {
                            null
                        }
                    }
                    val warmup = cached?.let {
                        publish(it.copy(source = "cache"))
                        val preview = _state.value
                        onCached(preview)
                        if (loadMetadata) launch { enrich(preview, fetchSong) } else null
                    }
                    val result = response.await()
                    // Finish or cancel the old batch before publishing a new track list.
                    warmup?.cancel()
                    result
                }
                val valid = raw?.let(::parseRemoteMixtapeJson)
                if (valid == null) {
                    _state.value = _state.value.copy(refreshFailed = true)
                } else {
                    publish(valid)
                    preferences?.edit()?.putString("endpoint", url)?.putString("published_v2", raw)?.apply()
                }
            }
            val base = _state.value
            onReady(base)

            if (loadMetadata) enrich(base, fetchSong)
        }
    }

    // A refresh can finish while the cached tape is open. Resolve the visible
    // sleeves even if the newly published mix has a different track list.
    suspend fun loadArtwork(session: SecretMixtapeState, onBatch: (Map<String, Song>) -> Unit) {
        enrich(session, { id -> YtMusicRepository.trackLinks(id).getOrNull() }) { batch ->
            onBatch(batch)
            val latest = _state.value
            if (latest.entries == session.entries) {
                _state.value = latest.copy(metadata = latest.metadata + batch)
            }
        }
    }

    private suspend fun enrich(
        base: SecretMixtapeState,
        fetchSong: suspend (String) -> Song?,
        onBatch: (Map<String, Song>) -> Unit = { batch ->
            val latest = _state.value
            _state.value = latest.copy(metadata = latest.metadata + batch)
        },
    ) {
        val missingIds = base.entries
            .map { it.song.videoId }
            .filter { id -> base.metadata[id]?.videoId != id }
            .distinct()
        if (missingIds.isEmpty()) return

        for (batch in missingIds.chunked(4)) {
            val fetchedMetadata = coroutineScope {
                batch.map { id ->
                    async {
                        val resolved = try {
                            fetchSong(id)
                        } catch (cancelled: CancellationException) {
                            throw cancelled
                        } catch (_: Exception) {
                            null
                        }
                        if (resolved != null && resolved.videoId == id) id to resolved else null
                    }
                }.awaitAll().filterNotNull().toMap()
            }
            if (fetchedMetadata.isNotEmpty()) onBatch(fetchedMetadata)
        }
    }

    private suspend fun fetchRemoteMixtapeJson(url: String): String? = withContext(Dispatchers.IO) {
        val client = Http.transportClient.newBuilder()
            .callTimeout(REMOTE_FETCH_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .build()
        val request = Request.Builder()
            .url(url)
            .header("Cache-Control", "no-cache")
            .get()
            .build()
        client.newCall(request).execute().use { response ->
            // A successful HTTP response may still be Vercel's bundled example.
            val source = response.header("X-Mixtape-Source")
            if (!response.isSuccessful || (source != "stored" && source != "stored-stale")) {
                return@withContext null
            }
            readBounded(response.body.byteStream(), 256 * 1024L).decodeToString()
        }
    }
}

@Composable
internal fun rememberMixtapeReduceMotion(): Boolean {
    val context = LocalContext.current
    val appReduceAnimation by AppSettings.reduceAnimation.collectAsStateWithLifecycle()
    val systemAnimationsOff = remember(context) {
        runCatching {
            Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
        }.getOrDefault(false)
    }
    return appReduceAnimation || systemAnimationsOff
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AboutProfileModal(
    onDismiss: () -> Unit,
    sheetState: SheetState,
    dismissOnBack: Boolean,
    session: SecretMixtapeState?,
    content: @Composable ColumnScope.() -> Unit,
) {
    ProvideSessionsColors {
        val colors = sessionsColors
        ModalBottomSheet(
            onDismissRequest = onDismiss,
            sheetState = sheetState,
            shape = RoundedCornerShape(topStart = 30.dp, topEnd = 30.dp),
            containerColor = colors.paper,
            contentColor = colors.ink,
            tonalElevation = 0.dp,
            properties = ModalBottomSheetProperties(shouldDismissOnBackPress = dismissOnBack),
            dragHandle = {
                BottomSheetDefaults.DragHandle(
                    width = 32.dp, height = 3.dp, color = colors.mutedRose.copy(alpha = 0.55f),
                )
            },
            content = {
                val tape by SecretMixtapeRepository.state.collectAsStateWithLifecycle()
                val column = this
                CompositionLocalProvider(LocalSessionLabels provides (session ?: tape).labels) { content(column) }
            },
        )
    }
}

private val TrackNoteResources = mapOf(
    "_Z6wxp-WPjw" to R.string.sessions_note_munbe_vaa,
    "lkMHudxfO0M" to R.string.sessions_note_naan_un,
    "-nBQFsq9UjQ" to R.string.sessions_note_mudhal_mazhai,
)

private val PlayButtonFill = Brush.linearGradient(
    listOf(Color(0xFFA1324D), Color(0xFF962B45), Color(0xFF822039)),
)

@Composable
internal fun SecretMixtapeContent(
    session: SecretMixtapeState,
    onRefresh: () -> Unit,
    player: PlayerState,
    active: Boolean,
    onBack: () -> Unit,
    onKeepSecret: () -> Unit,
    onTogglePlayback: (String) -> Boolean,
    onPlayTrack: suspend (List<Song>) -> Boolean,
) {
    val scope = rememberCoroutineScope()
    val reduceMotion = rememberMixtapeReduceMotion()
    val haptics = rememberHaptics()
    val playTrack by rememberUpdatedState(onPlayTrack)
    val keepSecret by rememberUpdatedState(onKeepSecret)
    val colors = sessionsColors
    var artworkById by remember(session.entries) { mutableStateOf(session.metadata) }
    LaunchedEffect(session.entries) {
        SecretMixtapeRepository.loadArtwork(session) { artworkById = artworkById + it }
    }
    val mixtape = remember(session, artworkById) { session.copy(metadata = session.metadata + artworkById) }
    LaunchedEffect(mixtape.source, mixtape.entries.size) {
        if (BuildConfig.DEBUG) android.util.Log.d("HiddenSessions", "source=${mixtape.source} tracks=${mixtape.entries.size}")
    }
    val party by ListenTogether.state.collectAsStateWithLifecycle()
    val entries = mixtape.entries.ifEmpty { DefaultMixtapeEntries }
    val pageKeys = remember(entries) {
        val occurrences = mutableMapOf<String, Int>()
        entries.map { entry ->
            val id = entry.song.videoId
            val occurrence = occurrences.getOrDefault(id, 0)
            occurrences[id] = occurrence + 1
            "${id}:$occurrence"
        }
    }
    val currentPage = remember(entries, player.song?.queueEntryId, player.song?.videoId) {
        mixtape.playingPage(player.song)
    }
    val pagerState = rememberPagerState(initialPage = currentPage ?: 0, pageCount = { entries.size })
    val page = pagerState.currentPage.coerceIn(entries.indices)
    val selectedEntry = entries[page]
    val song = mixtape.displaySong(selectedEntry.song)
    val artwork = song.artworkAt(CARD_ART_PX)
    val palette = rememberArtworkPalette(artwork)
    val atmosphere by animateColorAsState(
        targetValue = if (artwork == null) colors.wash else lerp(colors.wash, palette.accent, 0.17f),
        animationSpec = if (reduceMotion) snap() else tween(280),
        label = "Sleeve atmosphere",
    )
    val labelTint by animateColorAsState(
        targetValue = if (artwork == null) Color(0xFF962B45) else lerp(Color(0xFF962B45), palette.accent, 0.44f),
        animationSpec = if (reduceMotion) snap() else tween(280),
        label = "Record label",
    )


    var unavailableId by remember { mutableStateOf<String?>(null) }
    var closing by remember { mutableStateOf(false) }
    // Leaving the selected sleeve cancels its pending stream request.
    val playbackScope = key(page, entries, active, closing, party.controlsLocked, party.code) {
        rememberCoroutineScope()
    }
    var preparing by remember(playbackScope) { mutableStateOf(false) }
    val closeProgress = remember { Animatable(0f) }
    val isCurrent = currentPage == page
    var includeRest by remember(party.code) { mutableStateOf(false) }
    val playing = isCurrent && player.isPlaying
    val loading = preparing || (isCurrent && player.isLoading && player.error == null)
    val unavailable = unavailableId == song.videoId || (isCurrent && player.error != null)
    val canNavigate = active && !closing
    val canPlay = active && !loading && !party.controlsLocked && !closing && !pagerState.isScrollInProgress

    LaunchedEffect(page, song.videoId) {
        unavailableId = null
    }

    // Follow automatic advances only while the listener is looking at the playing sleeve.
    var lastPlayingPage by remember { mutableStateOf(currentPage) }
    LaunchedEffect(currentPage) {
        val previousPage = lastPlayingPage
        lastPlayingPage = currentPage
        if (!active || closing || preparing || pagerState.isScrollInProgress ||
            previousPage != page
        ) return@LaunchedEffect
        val next = currentPage ?: return@LaunchedEffect
        if (next >= 0 && next != page) {
            if (reduceMotion) pagerState.scrollToPage(next) else pagerState.animateScrollToPage(next)
        }
    }

    LaunchedEffect(pagerState) {
        var previous = pagerState.settledPage
        snapshotFlow { pagerState.settledPage }.collect { settled ->
            if (settled != previous) {
                haptics.play(Haptic.Tick)
                previous = settled
            }
        }
    }

    Column(
        Modifier.fillMaxWidth()
            .sessionsAtmosphere(colors.paper) { atmosphere }
            .verticalScroll(rememberScrollState())
            .padding(start = 24.dp, end = 24.dp, bottom = 20.dp),
    ) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    Icons.AutoMirrored.Rounded.ArrowBack,
                    stringResource(R.string.about_developer_profile_back),
                    tint = colors.rose,
                )
            }
            SessionsLabel(sessionText(R.string.sessions_private_collection))
        }
        Column(Modifier.semantics(mergeDescendants = true) { heading() }) {
            Text(sessionText(R.string.sessions_heading_first), style = sessionsDisplay(36, 39), color = colors.ink)
            Text(sessionText(R.string.sessions_heading_second), style = sessionsDisplay(36, 39, true), color = colors.rose)
        }
        Text(
            mixtape.subtitle
                ?: stringResource(R.string.sessions_subtitle),
            style = OnboardingType.ui(14),
            color = colors.secondary,
            modifier = Modifier.padding(top = 5.dp, bottom = 14.dp),
        )
        SessionsLabel(
            trackCounter(page + 1, entries.size),
            Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        )

        HorizontalPager(
            state = pagerState,
            key = { pageKeys[it] },
            userScrollEnabled = canNavigate,
            modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
        ) { index ->
            val entry = entries.getOrNull(index) ?: return@HorizontalPager
            val track = mixtape.displaySong(entry.song)
            val displayed = index == page
            AlbumSleeve(
                song = track,
                labelTint = if (displayed) labelTint else Color(0xFF962B45),
                spinning = displayed && playing && active && !closing && !reduceMotion,
                progress = {
                    if (displayed && isCurrent && player.durationMs > 0L)
                        (player.position.positionMs.toFloat() / player.durationMs).coerceIn(0f, 1f)
                    else null
                },
                closeProgress = { closeProgress.value },
                modifier = Modifier.graphicsLayer {
                    if (!reduceMotion) {
                        val distance = kotlin.math.abs(pagerState.currentPage - index + pagerState.currentPageOffsetFraction)
                        val offset = distance.coerceIn(0f, 1f)
                        alpha = 1f - offset * 0.42f
                        scaleX = 1f - offset * 0.06f
                        scaleY = scaleX
                    }
                },
            )
        }

        TallestSessionBlock(page, entries.size, reduceMotion, center = true) { index ->
            val track = mixtape.displaySong(entries[index].song)
            Column(Modifier.fillMaxWidth().padding(top = 9.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    track.title, style = OnboardingType.ui(21, FontWeight.Bold), color = colors.ink,
                    textAlign = TextAlign.Center,
                )
                if (track.artist.isNotBlank()) {
                    Text(
                        track.artist, style = OnboardingType.ui(13, FontWeight.Medium, 19),
                        color = colors.secondary, textAlign = TextAlign.Center,
                    )
                }
            }
        }

        if (entries.size > 1) {
            TrackNavigation(
                page, entries.size, canNavigate && !pagerState.isScrollInProgress, reduceMotion,
            ) { target ->
                scope.launch {
                    if (reduceMotion) pagerState.scrollToPage(target)
                    else pagerState.animateScrollToPage(target, animationSpec = tween(290, easing = FastOutSlowInEasing))
                }
            }
        } else {
            Spacer(Modifier.height(10.dp))
        }

        SessionsRuledLabel(sessionText(R.string.sessions_between_us), centered = false)
        TallestSessionBlock(page, entries.size, reduceMotion, center = false) { index ->
            val entry = entries[index]
            if (index == 0) {
                mixtape.title?.let { title ->
                    Text(
                        title, style = OnboardingType.ui(13, FontWeight.SemiBold),
                        color = colors.ink, modifier = Modifier.padding(top = 6.dp),
                    )
                }
                Text(
                    mixtape.intro
                        ?: stringResource(R.string.sessions_liner_intro),
                    style = OnboardingType.ui(13, lineHeight = 19),
                    color = colors.secondary,
                    modifier = Modifier.padding(top = 6.dp),
                )
                mixtape.caption?.let { caption ->
                    Text(caption, style = OnboardingType.ui(12), color = colors.mutedRose)
                }
            }
            val note = entry.note ?: mixtape.labels["sessions_note_fallback"] ?: sessionText(
                TrackNoteResources[entry.song.videoId] ?: R.string.sessions_note_fallback,
            )
            Text(
                note, style = sessionsDisplay(16, 23, italic = true), color = colors.rose,
                modifier = Modifier.padding(top = 5.dp, bottom = 12.dp),
            )
        }

        if (unavailable || party.controlsLocked) {
            Text(
                sessionText(
                    if (party.controlsLocked) R.string.secret_mixtape_host_locked
                    else R.string.secret_mixtape_unavailable,
                ),
                color = colors.secondary,
                style = OnboardingType.ui(13),
                modifier = Modifier.padding(bottom = 8.dp).semantics { liveRegion = LiveRegionMode.Polite },
            )
        }

        if (mixtape.refreshFailed) {
            TextButton(onClick = onRefresh, enabled = canNavigate && !preparing) {
                Text(stringResource(R.string.sessions_refresh_failed), color = colors.rose)
            }
        }
        if (party.inParty && !party.controlsLocked && entries.size > 1) {
            val canIncludeRest = !isCurrent && page < entries.lastIndex
            Row(verticalAlignment = Alignment.CenterVertically) {
                androidx.compose.material3.Checkbox(
                    checked = canIncludeRest && includeRest,
                    onCheckedChange = { includeRest = it },
                    enabled = canPlay && canIncludeRest,
                )
                Text(stringResource(R.string.sessions_party_tail), color = colors.ink)
            }
        }
        SessionPlaybackButton(
            enabled = canPlay,
            loading = loading,
            playing = playing,
            resumable = isCurrent && !unavailable,
            unavailable = unavailable,
            reduceMotion = reduceMotion,
        ) {
            if (!preparing && !closing && active && !ListenTogether.state.value.controlsLocked) {
                haptics.play(Haptic.Tap)
                unavailableId = null
                if (isCurrent && player.error == null && onTogglePlayback(player.song?.queueEntryId.orEmpty())) {
                    return@SessionPlaybackButton
                }
                preparing = true
                playbackScope.launch {
                    try {
                        // Preload owns artwork. Never delay playback for a second metadata request.
                        val resolved = withTimeoutOrNull(RESOLVE_TIMEOUT_MS) {
                            prepareMixtapeTrack(song, emptyMap(), fetchSong = { null })
                        }
                        if (!active || closing || pagerState.currentPage != page ||
                            pagerState.isScrollInProgress || ListenTogether.state.value.controlsLocked
                        ) return@launch
                        val room = ListenTogether.state.value
                        if (room.code != party.code) return@launch
                        val tape = resolved?.let { playbackTape(mixtape, page, it, UUID.randomUUID()) }.orEmpty()
                        val queue = if (room.inParty && !includeRest) tape.take(1) else tape
                        if (queue.isEmpty() || !playTrack(queue)) unavailableId = song.videoId
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (_: Exception) {
                        unavailableId = song.videoId
                    } finally {
                        preparing = false
                    }
                }
            }
        }
        TextButton(
            onClick = {
                if (!closing && active) {
                    haptics.play(Haptic.Tick)
                    closing = true
                    scope.launch {
                        if (!reduceMotion) closeProgress.animateTo(1f, tween(430, easing = LinearEasing))
                        keepSecret()
                    }
                }
            },
            enabled = active && !closing,
            colors = ButtonDefaults.textButtonColors(contentColor = colors.rose),
            modifier = Modifier.align(Alignment.CenterHorizontally).heightIn(min = 48.dp),
        ) {
            Text(sessionText(R.string.secret_mixtape_keep), style = OnboardingType.ui(14, FontWeight.Medium))
        }
    }
}

/**
 * Measure only the text for each sleeve at the real sheet width and font scale.
 * Reserve the tallest block from the first frame. Only the current and fading
 * sleeves are placed, and only the current one is exposed to accessibility.
 */
@Composable
internal fun TallestSessionBlock(
    page: Int,
    count: Int,
    reduceMotion: Boolean,
    center: Boolean,
    content: @Composable (Int) -> Unit,
) {
    val opacity = List(count) { index ->
        animateFloatAsState(
            targetValue = if (index == page) 1f else 0f,
            animationSpec = if (reduceMotion) snap() else tween(260),
            label = "Sleeve text",
        )
    }
    Layout(
        modifier = Modifier.fillMaxWidth(),
        content = {
            repeat(count) { index ->
                Column(if (index == page) Modifier else Modifier.clearAndSetSemantics { }) {
                    content(index)
                }
            }
        },
    ) { measurables, constraints ->
        val blocks = measurables.map { it.measure(constraints.copy(minHeight = 0)) }
        val tallest = blocks.maxOf { it.height }
        layout(constraints.maxWidth, tallest) {
            blocks.forEachIndexed { index, block ->
                val fade = opacity[index].value
                if (fade > 0f) {
                    val y = if (center) (tallest - block.height) / 2 else 0
                    block.placeRelativeWithLayer(0, y) {
                        alpha = fade
                        if (!center) translationY = (1f - fade) * 6.dp.toPx()
                    }
                }
            }
        }
    }
}

@Composable
private fun TrackNavigation(
    page: Int,
    count: Int,
    enabled: Boolean,
    reduceMotion: Boolean,
    onSelect: (Int) -> Unit,
) {
    val colors = sessionsColors
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = { onSelect(page - 1) }, enabled = enabled && page > 0, modifier = Modifier.size(48.dp)) {
            Icon(
                Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                sessionText(R.string.secret_mixtape_previous_track),
                tint = if (page > 0) colors.rose else colors.mutedRose.copy(alpha = 0.45f),
            )
        }
        Row(
            Modifier.weight(1f),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // Keep the pagination legible for remotely configured collections of any length.
            val visible = minOf(7, count)
            val start = (page - visible / 2).coerceIn(0, count - visible)
            repeat(visible) { slot ->
                val selected = start + slot == page
                val width by animateDpAsState(
                    if (selected) 16.dp else 5.dp,
                    animationSpec = if (reduceMotion) snap() else tween(260),
                    label = "Page indicator",
                )
                val label = trackCounter(start + slot + 1, count)
                Box(
                    Modifier.weight(1f).height(48.dp)
                        .semantics { contentDescription = label }
                        .clickable(enabled = enabled && !selected, role = Role.Button) { onSelect(start + slot) },
                    contentAlignment = Alignment.Center,
                ) {
                    Box(Modifier.size(width, 5.dp).background(
                        if (selected) colors.rose else colors.mutedRose.copy(alpha = 0.40f), CircleShape,
                    ))
                }
            }
        }
        IconButton(onClick = { onSelect(page + 1) }, enabled = enabled && page < count - 1, modifier = Modifier.size(48.dp)) {
            Icon(
                Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                sessionText(R.string.secret_mixtape_next_track),
                tint = if (page < count - 1) colors.rose else colors.mutedRose.copy(alpha = 0.45f),
            )
        }
    }
}

@Composable
private fun SessionPlaybackButton(
    enabled: Boolean,
    loading: Boolean,
    playing: Boolean,
    resumable: Boolean,
    unavailable: Boolean,
    reduceMotion: Boolean,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(17.dp)
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        if (pressed && !reduceMotion) 0.98f else 1f, tween(110), label = "Playback button press",
    )
    val buttonText = Color(0xFFF8F3E9)
    Row(
        Modifier.fillMaxWidth().heightIn(min = 54.dp)
            .graphicsLayer { scaleX = pressScale; scaleY = pressScale }
            .clip(shape)
            .then(if (enabled) Modifier.background(PlayButtonFill) else Modifier.background(sessionsColors.panel))
            .clickable(interactionSource = interaction, indication = ripple(), enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val foreground = if (enabled) buttonText else sessionsColors.secondary
        if (loading) {
            CircularProgressIndicator(Modifier.size(16.dp), color = foreground, strokeWidth = 2.dp)
        } else {
            Icon(if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, null, Modifier.size(20.dp), tint = foreground)
        }
        Text(
            sessionText(
                when {
                    loading -> R.string.sessions_loading_track
                    unavailable -> R.string.secret_mixtape_retry
                    playing -> R.string.sessions_pause_track
                    resumable -> R.string.sessions_resume_track
                    else -> R.string.sessions_play_track
                },
            ),
            style = OnboardingType.ui(15, FontWeight.SemiBold),
            color = foreground,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        )
    }
}

