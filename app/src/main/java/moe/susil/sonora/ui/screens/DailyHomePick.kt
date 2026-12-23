package moe.susil.sonora.ui.screens

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import moe.susil.sonora.data.RecommendationPreferences
import moe.susil.sonora.data.model.Song
import moe.susil.sonora.data.stats.ListeningStats
import moe.susil.sonora.data.stats.ReplayPeriod
import java.time.LocalDate
import java.time.ZonedDateTime

/** Stable for a calendar day, including repeated launches and changing listen counts. */
internal fun chooseDailySong(songs: List<Song>, day: Long, previousId: String?): Song? {
    val candidates = songs.distinctBy { it.videoId }.take(20)
    return candidates.firstOrNull { it.videoId == previousId }
        ?: candidates.takeIf { it.isNotEmpty() }?.let {
            it[Math.floorMod(day, it.size.toLong()).toInt()]
        }
}

/** Read only while Home is visible; a month's local listening history is sufficient. */
@Composable
internal fun rememberDailyHomePick(
    active: Boolean,
    enabled: Boolean,
    profileKey: String,
    rules: RecommendationPreferences.Rules,
    hideVideos: Boolean,
): HomeDailyPick? {
    val context = LocalContext.current.applicationContext
    val prefs = remember(context) { context.getSharedPreferences("daily_home_pick", Context.MODE_PRIVATE) }
    var pick by remember(profileKey, rules, hideVideos) { mutableStateOf<HomeDailyPick?>(null) }
    var loadedDay by remember(profileKey, rules, hideVideos) { mutableStateOf<Long?>(null) }
    LaunchedEffect(active, enabled, profileKey, rules, hideVideos) {
        if (!active || !enabled) return@LaunchedEffect
        while (true) {
            val day = LocalDate.now().toEpochDay()
            if (loadedDay != day || pick == null) {
                // Let the first Home feed and playback UI settle before reading history.
                delay(850)
                val songs = try {
                    ListeningStats.summary(ReplayPeriod.THIS_MONTH).songs
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    emptyList()
                }
                val allowed = songs.filter { rules.allows(it.song) && (!hideVideos || !it.song.isVideo) }
                val saved = prefs.getString(profileKey, null)
                    ?.takeIf { it.startsWith("$day:") }?.substringAfter(':')
                val selected = chooseDailySong(allowed.map { it.song }, day, saved)
                pick = selected?.let { song ->
                    HomeDailyPick(song, allowed.first { it.song.videoId == song.videoId }.plays >= 5)
                }
                selected?.let { prefs.edit().putString(profileKey, "$day:${it.videoId}").apply() }
                loadedDay = day
            }
            // One wake-up at the next local midnight, no background polling.
            val now = ZonedDateTime.now()
            val midnight = now.toLocalDate().plusDays(1).atStartOfDay(now.zone)
            delay((midnight.toInstant().toEpochMilli() - now.toInstant().toEpochMilli()).coerceAtLeast(1_000L))
        }
    }
    return pick.takeIf { enabled }
}
