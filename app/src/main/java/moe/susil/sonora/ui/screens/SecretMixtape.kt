package moe.susil.sonora.ui.screens

import moe.susil.sonora.ui.theme.MidnightTokens
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.Crossfade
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
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.style.LineBreak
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
import moe.susil.sonora.data.sources.readBounded
import moe.susil.sonora.playback.PlayerState
import moe.susil.sonora.ui.haptics.Haptic
import moe.susil.sonora.ui.haptics.rememberHaptics
import moe.susil.sonora.ui.icons.SfIcons
import moe.susil.sonora.ui.onboarding.OnboardingType
import moe.susil.sonora.ui.onboarding.rememberOnboardingReduceMotion
import moe.susil.sonora.ui.theme.rememberArtworkPalette
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Request


internal data class MixtapeEntry(
    val song: Song,
    val note: String? = null,
    val message: String? = null,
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

internal val SecretMixtapeState.hasSavedTracks: Boolean
    get() = (source == "cache" || source == "server") && entries.isNotEmpty()

private val soundtrackSuffix = Regex(
    """(?i)\s*(?:\(\s*from\s+[^()]+\)|\[\s*from\s+[^\[\]]+\])\s*$""",
)

internal fun sessionDisplayTitle(title: String): String =
    title.replace(soundtrackSuffix, "").trimEnd().ifBlank { title }

@Serializable
private data class RemoteMixtapeTrack(
    val videoId: String,
    val title: String = "",
    val artist: String = "",
    val note: String? = null,
    val message: String? = null,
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
    Song("dEppEN9N11E", "Oru Paarvaiyil", "Yuvan Shankar Raja, Ranjith, Na. Muthukumar", null),
    Song("lkMHudxfO0M", "Naan Un", "A.R. Rahman, Arijit Singh, Chinmayi", null),
    Song("-nBQFsq9UjQ", "Mudhal Mazhai", "Harris Jayaraj, R. Prasanna, Hariharan, Mahathi", null),
)

private val DefaultMixtapeEntries = MixtapeTracks.map { MixtapeEntry(song = it) }

private const val REMOTE_FETCH_TIMEOUT_SECONDS = 4L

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
    val ordered = state.shuffleAfter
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
            message = track.message?.trim()?.takeIf { it.isNotEmpty() },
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

/** Artwork loads separately. Verify only the selected stream before replacing the queue. */
internal suspend fun prepareMixtapeTrack(
    song: Song,
    verifyStream: suspend (String) -> Boolean = { StreamResolver.resolve(it).isNotBlank() },
): Song? = try {
    if (verifyStream(song.videoId)) song else null
} catch (cancelled: CancellationException) {
    throw cancelled
} catch (_: Exception) {
    null
}

internal object SecretMixtapeRepository {
    private val preloadMutex = Mutex()
    private var loadedEndpoint: String? = null
    private var persistedRaw: String? = null
    private val _state = MutableStateFlow(SecretMixtapeState())
    val state: StateFlow<SecretMixtapeState> = _state.asStateFlow()

    /** Refresh the profile and track list. Artwork is requested only when the tape opens. */
    suspend fun preload(
        endpointUrl: String = BuildConfig.SECRET_MIXTAPE_URL,
        context: android.content.Context? = null,
        onCached: (SecretMixtapeState) -> Unit = {},
        onReady: (SecretMixtapeState) -> Unit = {},
        fetchRemote: suspend (String) -> String? = ::fetchRemoteMixtapeJson,
    ) {
        preloadMutex.withLock {
            val url = normalizeMixtapeEndpointUrl(endpointUrl)
            if (url != loadedEndpoint) {
                loadedEndpoint = url
                persistedRaw = null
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
                // The current process already owns a valid copy after the
                // first opening. Don't parse preferences or downgrade a warm
                // server snapshot to "cache" on every visit.
                if (_state.value.hasSavedTracks) {
                    onCached(_state.value)
                } else if (preferences != null) {
                    val storedRaw = withContext(Dispatchers.IO) {
                        if (preferences.getString("endpoint", null) == url)
                            preferences.getString("published_v2", null)
                        else null
                    }
                    val cached = storedRaw?.let { withContext(Dispatchers.Default) { parseRemoteMixtapeJson(it) } }
                    if (cached != null) {
                        persistedRaw = storedRaw
                        publish(cached.copy(source = "cache"))
                        onCached(_state.value)
                    }
                }
                val raw = try {
                    fetchRemote(url)
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    null
                }
                val valid = raw?.let { withContext(Dispatchers.Default) { parseRemoteMixtapeJson(it) } }
                if (valid == null) {
                    _state.value = _state.value.copy(refreshFailed = true)
                } else {
                    publish(valid)
                    if (preferences != null && raw != persistedRaw) {
                        preferences.edit().putString("endpoint", url).putString("published_v2", raw).apply()
                        persistedRaw = raw
                    }
                }
            }
            onReady(_state.value)
        }
    }

    suspend fun loadArtwork(
        session: SecretMixtapeState,
        fetchSong: suspend (String) -> Song? = { YtMusicRepository.trackLinks(it).getOrNull() },
        onBatch: (Map<String, Song>) -> Unit,
    ) {
        val ids = session.entries.map { it.song.videoId }.distinct()
        val cached = _state.value.let { latest ->
            if (latest.entries == session.entries) latest.metadata else emptyMap()
        }
        val reused = cached.filter { (id, song) ->
            id in ids && song.videoId == id && session.metadata[id]?.videoId != id
        }
        if (reused.isNotEmpty()) onBatch(reused)
        val missingIds = ids.filter { id -> session.metadata[id]?.videoId != id && id !in reused }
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
            if (fetchedMetadata.isEmpty()) continue
            onBatch(fetchedMetadata)
            // Keep the current sheet intact if a refresh published a different tape.
            val latest = _state.value
            if (latest.entries == session.entries) {
                _state.value = latest.copy(metadata = latest.metadata + fetchedMetadata)
            }
        }
    }

    private val remoteClient by lazy {
        Http.transportClient.newBuilder()
            .callTimeout(REMOTE_FETCH_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .build()
    }

    private suspend fun fetchRemoteMixtapeJson(url: String): String? = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url(url)
            .header("Cache-Control", "no-cache")
            .get()
            .build()
        remoteClient.newCall(request).execute().use { response ->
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
internal fun rememberMixtapeReduceMotion(): Boolean = rememberOnboardingReduceMotion()

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AboutProfileModal(
    onDismiss: () -> Unit,
    sheetState: SheetState,
    dismissOnBack: Boolean,
    session: SecretMixtapeState?,
    inlineHandle: Boolean,
    content: @Composable ColumnScope.() -> Unit,
) {
    ProvideSessionsColors {
        val colors = sessionsColors
        val defaultHandle: @Composable () -> Unit = {
            BottomSheetDefaults.DragHandle(
                width = 32.dp, height = 3.dp, color = colors.mutedRose.copy(alpha = 0.55f),
            )
        }
        ModalBottomSheet(
            onDismissRequest = onDismiss,
            sheetState = sheetState,
            shape = RoundedCornerShape(topStart = MidnightTokens.sheetRadius, topEnd = MidnightTokens.sheetRadius),
            containerColor = colors.paper,
            contentColor = colors.ink,
            tonalElevation = 0.dp,
            properties = ModalBottomSheetProperties(shouldDismissOnBackPress = dismissOnBack),
            dragHandle = if (inlineHandle) null else defaultHandle,
            content = {
                val tape by SecretMixtapeRepository.state.collectAsStateWithLifecycle()
                val column = this
                CompositionLocalProvider(LocalSessionLabels provides (session ?: tape).labels) { content(column) }
            },
        )
    }
}

private val TrackMessageResources = mapOf(
    "_Z6wxp-WPjw" to R.string.sessions_liner_intro,
    "CTQvEx3ajJA" to R.string.sessions_message_ennamo_edho,
    "VuhgLQUE0aQ" to R.string.sessions_message_hosanna,
    "dEppEN9N11E" to R.string.sessions_message_oru_paarvaiyil,
    "lkMHudxfO0M" to R.string.sessions_message_naan_un,
    "-nBQFsq9UjQ" to R.string.sessions_message_mudhal_mazhai,
)

internal fun defaultTrackMessageResource(videoId: String): Int =
    TrackMessageResources[videoId] ?: R.string.sessions_message_fallback

/** A per-song edit wins; legacy collection introductions belong to the opening sleeve. */
internal fun trackMessageOverride(entry: MixtapeEntry, collectionIntro: String?, first: Boolean): String? {
    entry.message?.takeIf { it.isNotBlank() }?.let { return it }
    if (!first) return null
    return collectionIntro?.takeIf { it.isNotBlank() }?.takeUnless {
        val old = it.removeSuffix(" 😉").replace("He is pretty strict", "He's pretty strict")
        old == "My developer made me promise to keep his favourite songs a secret. He's pretty strict about that. But one song for you? I think I can risk it." ||
            old == "I was supposed to keep these songs a secret. But I think I can trust you."
    }
}

private val TrackNoteResources = mapOf(
    "_Z6wxp-WPjw" to R.string.sessions_note_munbe_vaa,
    "CTQvEx3ajJA" to R.string.sessions_note_ennamo_edho,
    "VuhgLQUE0aQ" to R.string.sessions_note_hosanna,
    "dEppEN9N11E" to R.string.sessions_note_oru_paarvaiyil,
    "lkMHudxfO0M" to R.string.sessions_note_naan_un,
    "-nBQFsq9UjQ" to R.string.sessions_note_mudhal_mazhai,
)

private val PlayButtonFill = Brush.linearGradient(
    listOf(Color(0xFF9C3653), Color(0xFF82233F), Color(0xFF63152F)),
)

@Composable
internal fun SecretMixtapeContent(
    session: SecretMixtapeState,
    refreshing: Boolean,
    newCollectionAvailable: Boolean,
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
    val foreground = moe.susil.sonora.ui.rememberIsForeground()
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
    // Reserve text space for a small personal collection; very long remote
    // descriptions or large tapes retain the scrollable, current-page layout.
    val stableSleeveText = remember(entries, mixtape.intro, mixtape.caption, mixtape.title) {
        shouldReserveSleeveText(entries, mixtape.intro, mixtape.caption, mixtape.title)
    }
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
    val sleeveReveal = remember { Animatable(if (reduceMotion) 1f else 0f) }
    LaunchedEffect(reduceMotion) {
        if (reduceMotion) sleeveReveal.snapTo(1f)
        else sleeveReveal.animateTo(1f, tween(520, easing = FastOutSlowInEasing))
    }
    val isCurrent = currentPage == page
    var includeRest by remember(party.code) { mutableStateOf(false) }
    val playing = isCurrent && player.isPlaying
    // One small sleeve accent on actual playback start, never on a buffering
    // callback or pause/resume. No extra sound or automatic playback is started.
    val playbackAccent = remember { Animatable(1f) }
    var accentedEntry by remember { mutableStateOf<String?>(null) }
    val playingEntry = player.song?.queueEntryId ?: player.song?.videoId
    LaunchedEffect(playing, playingEntry, active, foreground, reduceMotion) {
        if (!active || !foreground || reduceMotion || !playing || playingEntry == null) {
            playbackAccent.snapTo(1f)
        } else if (accentedEntry != playingEntry) {
            accentedEntry = playingEntry
            playbackAccent.snapTo(1f)
            playbackAccent.animateTo(1.025f, tween(130, easing = FastOutSlowInEasing))
            playbackAccent.animateTo(1f, tween(320, easing = FastOutSlowInEasing))
        }
    }
    val loading = preparing || (isCurrent && player.isLoading && player.error == null)
    val unavailable = unavailableId == song.videoId || (isCurrent && player.error != null)
    val canNavigate = active && !closing
    val canPlay = active && !loading && !party.controlsLocked && !closing && !pagerState.isScrollInProgress

    LaunchedEffect(page, song.videoId) {
        unavailableId = null
    }

    // Follow automatic advances only while the listener is looking at the playing sleeve.
    var lastPlayingPage by remember { mutableStateOf(currentPage) }
    var automaticPage by remember { mutableStateOf<Int?>(null) }
    LaunchedEffect(currentPage) {
        val previousPage = lastPlayingPage
        lastPlayingPage = currentPage
        if (!active || closing || preparing || pagerState.isScrollInProgress ||
            previousPage != page
        ) return@LaunchedEffect
        val next = currentPage ?: return@LaunchedEffect
        if (next >= 0 && next != page) {
            automaticPage = next
            if (reduceMotion || !foreground) pagerState.scrollToPage(next)
            else pagerState.animateScrollToPage(next, animationSpec = tween(MidnightTokens.standardMotionMs, easing = FastOutSlowInEasing))
        }
    }

    LaunchedEffect(pagerState, foreground, active) {
        var previous = pagerState.settledPage
        snapshotFlow { pagerState.settledPage }.collect { settled ->
            if (settled != previous) {
                if (settled != automaticPage && foreground && active) haptics.play(Haptic.Tick)
                automaticPage = null
                previous = settled
            }
        }
    }

    // Size the sheet from the window, never from the selected track or playback state.
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val fontScale = LocalDensity.current.fontScale.coerceAtLeast(1f)
        val sheetHeight = minOf(maxHeight, 714.dp * fontScale.coerceAtMost(1.3f))
        val headingSize = if (sheetHeight < 720.dp) 25 else 29
        Column(
            Modifier.fillMaxWidth().height(sheetHeight)
                .sessionsAtmosphere(colors.paper) { atmosphere }
                .navigationBarsPadding()
                .padding(horizontal = 24.dp),
        ) {
            Box(
                Modifier.align(Alignment.CenterHorizontally).padding(vertical = 8.dp)
                    .size(32.dp, 3.dp).background(colors.mutedRose.copy(alpha = 0.55f), CircleShape),
            )
            SessionBody(
                modifier = Modifier.weight(1f),
                header = {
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
                    val first = sessionText(R.string.sessions_heading_first)
                    val second = sessionText(R.string.sessions_heading_second)
                    val accent = sessionsDisplay(headingSize, headingSize + 3, italic = true)
                        .toSpanStyle().copy(color = colors.rose)
                    Text(
                        text = buildAnnotatedString {
                            append(first)
                            append(if (sheetHeight < 720.dp) " " else "\n")
                            withStyle(accent) { append(second) }
                        },
                        style = sessionsDisplay(headingSize, headingSize + 3),
                        color = colors.ink,
                        modifier = Modifier.semantics { heading() },
                    )
                    Text(
                        mixtape.subtitle?.takeUnless {
                            it.removeSuffix(" 👀") == "Psst... looking for the creator of Sonora?"
                        }
                            ?: stringResource(R.string.sessions_subtitle),
                        style = OnboardingType.ui(14),
                        color = colors.secondary,
                        modifier = Modifier.padding(top = 2.dp, bottom = 5.dp),
                    )
                    SessionsRuledLabel(
                        trackCounter(page + 1, entries.size),
                        centered = false,
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                    )
                },
                artwork = {
                    HorizontalPager(
                        state = pagerState,
                        key = { pageKeys[it] },
                        userScrollEnabled = canNavigate,
                        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                    ) { index ->
                        val entry = entries.getOrNull(index) ?: return@HorizontalPager
                        val track = mixtape.displaySong(entry.song)
                        val displayed = index == page
                        AlbumSleeve(
                            song = track,
                            labelTint = if (displayed) labelTint else Color(0xFF962B45),
                            spinning = displayed && playing,
                            motionActive = displayed && active && foreground && !closing && !reduceMotion,
                            progress = {
                                if (displayed && isCurrent && player.durationMs > 0L)
                                    (player.position.positionMs.toFloat() / player.durationMs).coerceIn(0f, 1f)
                                else null
                            },
                            revealProgress = { sleeveReveal.value },
                            closeProgress = { closeProgress.value },
                            modifier = Modifier.graphicsLayer {
                                if (!reduceMotion) {
                                    val distance = kotlin.math.abs(pagerState.currentPage - index + pagerState.currentPageOffsetFraction)
                                    val offset = distance.coerceIn(0f, 1f)
                                    alpha = 1f - offset
                                    scaleX = (1f - offset * 0.06f) * (if (displayed) playbackAccent.value else 1f)
                                    scaleY = scaleX
                                }
                            },
                        )
                    }
                },
                details = {
                    SessionPageText(page, entries.size, reduceMotion, stableSleeveText, centerVertically = true) { index ->
                        val entry = entries.getOrNull(index) ?: return@SessionPageText
                        val track = mixtape.displaySong(entry.song)
                        Column(Modifier.fillMaxWidth().padding(top = 3.dp).then(
                            if (index == page) Modifier else Modifier.clearAndSetSemantics { },
                        ), horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                sessionDisplayTitle(track.title), style = OnboardingType.ui(21, FontWeight.Bold), color = colors.ink,
                                textAlign = TextAlign.Center,
                            )
                            if (track.artist.isNotBlank()) {
                                Text(
                                    track.artist,
                                    style = OnboardingType.ui(13, FontWeight.Medium, 19)
                                        .copy(lineBreak = LineBreak.Heading),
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
                    SessionPageText(page, entries.size, reduceMotion, stableSleeveText, centerVertically = false) { index ->
                        val entry = entries.getOrNull(index) ?: return@SessionPageText
                        Column(if (index == page) Modifier else Modifier.clearAndSetSemantics { }) {
                            if (index == 0) {
                                mixtape.title?.let { title ->
                                    Text(
                                        title, style = OnboardingType.ui(13, FontWeight.SemiBold),
                                        color = colors.ink, modifier = Modifier.padding(top = 6.dp),
                                    )
                                }
                            }
                            Text(
                                trackMessageOverride(entry, mixtape.intro, first = index == 0)
                                    ?: stringResource(defaultTrackMessageResource(entry.song.videoId)),
                                style = OnboardingType.ui(13, lineHeight = 19),
                                color = colors.secondary,
                                modifier = Modifier.padding(top = 6.dp),
                            )
                            if (index == 0) {
                                mixtape.caption?.let { caption ->
                                    Text(caption, style = OnboardingType.ui(12), color = colors.mutedRose)
                                }
                            }
                            val note = entry.note?.takeUnless {
                                entry.song.videoId == "_Z6wxp-WPjw" && it == "He cares more than he shows. I have got proof."
                            } ?: mixtape.labels["sessions_note_fallback"] ?: sessionText(
                                TrackNoteResources[entry.song.videoId] ?: R.string.sessions_note_fallback,
                            )
                            Text(
                                note, style = sessionsDisplay(16, 21, italic = true), color = colors.rose,
                                modifier = Modifier.padding(top = 7.dp, bottom = 7.dp),
                            )
                        }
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

                    if (newCollectionAvailable || mixtape.refreshFailed) {
                        TextButton(onClick = onRefresh, enabled = canNavigate && !preparing && !refreshing) {
                            Text(
                                stringResource(
                                    when {
                                        refreshing -> R.string.polish_mixtape_refreshing
                                        newCollectionAvailable -> R.string.polish_mixtape_new_collection
                                        else -> R.string.polish_mixtape_retry
                                    },
                                ),
                                color = if (refreshing) colors.secondary else colors.rose,
                            )
                        }
                    } else if (refreshing) {
                        Text(
                            stringResource(R.string.polish_mixtape_refreshing),
                            style = OnboardingType.ui(12),
                            color = colors.secondary,
                            modifier = Modifier.padding(top = 4.dp).semantics { liveRegion = LiveRegionMode.Polite },
                        )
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
                },
            )
            Spacer(Modifier.height(6.dp))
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
                                prepareMixtapeTrack(song)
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
                Icon(SfIcons.Lock, contentDescription = null, modifier = Modifier.size(15.dp))
                Spacer(Modifier.size(7.dp))
                Text(sessionText(R.string.secret_mixtape_keep), style = OnboardingType.ui(14, FontWeight.Medium))
            }
        }
    }
}

// Measure text and navigation first. Only unusually long content or a short
// window needs the scroll fallback, and neither footer action scrolls away.
@Composable
private fun SessionBody(
    modifier: Modifier,
    header: @Composable () -> Unit,
    artwork: @Composable () -> Unit,
    details: @Composable () -> Unit,
) {
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val viewport = constraints.maxHeight
        Layout(
            modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
            content = {
                Column { header() }
                Box(contentAlignment = Alignment.Center) { artwork() }
                Column { details() }
            },
        ) { children, bounds ->
            val relaxed = bounds.copy(minHeight = 0)
            val top = children[0].measure(relaxed)
            val bottom = children[2].measure(relaxed)
            val remaining = viewport - top.height - bottom.height
            val art = children[1].measure(relaxed.copy(maxHeight = remaining.coerceAtLeast(88.dp.roundToPx())))
            val height = maxOf(viewport, top.height + art.height + bottom.height)
            val gap = height - top.height - bottom.height - art.height
            layout(bounds.maxWidth, height) {
                top.placeRelative(0, 0)
                art.placeRelative(0, top.height + gap / 2)
                bottom.placeRelative(0, height - bottom.height)
            }
        }
    }
}

internal fun shouldReserveSleeveText(entries: List<MixtapeEntry>, intro: String?, caption: String?, title: String?): Boolean =
    entries.size in 1..8 &&
        entries.all { (it.message?.length ?: 0) <= 240 && (it.note?.length ?: 0) <= 180 } &&
        listOfNotNull(intro, caption, title).sumOf { it.length } <= 240

/** Keep navigation and artwork anchored through changes of title or message. */
@Composable
private fun SessionPageText(
    page: Int,
    count: Int,
    reduceMotion: Boolean,
    stable: Boolean,
    centerVertically: Boolean,
    content: @Composable (Int) -> Unit,
) {
    if (stable) {
        TallestSessionBlock(page, count, reduceMotion, slide = true, centerVertically = centerVertically, content = content)
    } else {
        Crossfade(targetState = page, animationSpec = if (reduceMotion) snap() else tween(220),
            label = "Sleeve text", content = content)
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
    slide: Boolean = false,
    centerVertically: Boolean = true,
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
                    val y = if (centerVertically) (tallest - block.height) / 2 else 0
                    block.placeRelativeWithLayer(0, y) {
                        alpha = fade
                        if (slide) translationY = (1f - fade) * 6.dp.toPx()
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
        Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = { onSelect(page - 1) }, enabled = enabled && page > 0, modifier = Modifier.size(52.dp)) {
            Icon(
                Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                sessionText(R.string.secret_mixtape_previous_track),
                tint = if (page > 0) colors.rose else colors.mutedRose.copy(alpha = 0.45f),
            )
        }
        Row(
            Modifier.weight(1f, fill = false).widthIn(max = (minOf(7, count) * 24).dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // Keep the pagination legible for remotely configured collections of any length.
            val visible = minOf(7, count)
            val start = (page - visible / 2).coerceIn(0, count - visible)
            repeat(visible) { slot ->
                val selected = start + slot == page
                val width by animateDpAsState(
                    if (selected) 13.dp else 4.dp,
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
                    Box(Modifier.size(width, 4.dp).background(
                        if (selected) colors.rose else colors.mutedRose.copy(alpha = 0.40f), CircleShape,
                    ))
                }
            }
        }
        IconButton(onClick = { onSelect(page + 1) }, enabled = enabled && page < count - 1, modifier = Modifier.size(52.dp)) {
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
    val shape = RoundedCornerShape(MidnightTokens.artworkRadius)
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        if (pressed && !reduceMotion) 0.975f else 1f,
        animationSpec = if (reduceMotion) snap() else tween(if (pressed) 90 else 160),
        label = "Playback button press",
    )
    val glow by animateFloatAsState(
        targetValue = if (playing || pressed) 1f else 0f,
        animationSpec = if (reduceMotion) snap() else tween(420, easing = FastOutSlowInEasing),
        label = "Playback gradient",
    )
    val buttonText = Color(0xFFF8F3E9)
    Row(
        Modifier.fillMaxWidth().heightIn(min = 54.dp)
            .graphicsLayer { scaleX = pressScale; scaleY = pressScale }
            .clip(shape)
            .then(
                if (enabled) Modifier.background(PlayButtonFill).drawBehind {
                    val center = Offset(size.width * (0.18f + glow * 0.64f), 0f)
                    drawRect(Brush.radialGradient(
                        listOf(Color(0x21FF9DAB), Color.Transparent),
                        center = center,
                        radius = size.width.coerceAtLeast(1f) * 0.65f,
                    ))
                } else Modifier.background(sessionsColors.panel),
            )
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

