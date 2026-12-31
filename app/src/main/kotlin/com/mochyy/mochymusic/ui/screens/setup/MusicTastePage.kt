package com.mochyy.mochymusic.ui.screens.setup

import android.content.Context
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.mochyy.mochymusic.R
import com.mochyy.mochymusic.backend.CatalogBackend
import com.mochyy.mochymusic.module.catalog.ArtistItem
import com.mochyy.mochymusic.module.catalog.SearchFilter
import com.mochyy.mochymusic.ui.screens.setup.onboarding.*
import com.mochyy.mochymusic.utils.OfflineMode
import kotlinx.coroutines.*
import org.json.JSONObject

internal const val TastePrefs = "sonora_music_taste"

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun MusicTastePage(next: () -> Unit) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences(TastePrefs, Context.MODE_PRIVATE) }
    var languages by remember { mutableStateOf(prefs.getStringSet("languages", null).orEmpty().toSet()) }
    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf(emptyList<ArtistItem>()) }
    var loading by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    var retry by remember { mutableIntStateOf(0) }
    val artists = remember {
        mutableStateMapOf<String, String>().apply {
            val stored = JSONObject(prefs.getString("artists", "{}") ?: "{}")
            for (id in stored.keys()) put(id, stored.getString(id))
        }
    }
    LaunchedEffect(query, retry) {
        results = emptyList()
        failed = false
        loading = query.isNotBlank()
        if (!loading) return@LaunchedEffect
        val term = query.trim()
        delay(300)
        try {
            results = withContext(Dispatchers.IO) {
                check(!OfflineMode.isOn)
                CatalogBackend.search(term, SearchFilter.FILTER_ARTIST).getOrThrow()
                    .items.filterIsInstance<ArtistItem>().distinctBy { it.id }.take(6)
            }
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (_: Exception) {
            failed = true
        }
        loading = false
    }
    OnboardingPage(
        title = stringResource(R.string.sonora_taste_title),
        subtitle = stringResource(R.string.sonora_taste_hint),
        badge = {},
        modifier = Modifier.imePadding(),
        footer = {
            val skip = languages.isEmpty() && artists.isEmpty()
            OnbButton(stringResource(if (skip) R.string.sonora_taste_skip else R.string.sonora_taste_continue), {
                prefs.edit().putStringSet("languages", languages.toSet())
                    .putString("artists", JSONObject(artists.toMap()).toString()).apply()
                next()
            })
        },
    ) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (language in listOf("Tamil", "English", "Hindi", "Malayalam", "Telugu", "Kannada", "Punjabi", "Bengali", "Korean", "Spanish")) {
                FilterChip(selected = language in languages, onClick = {
                    languages = if (language in languages) languages - language else languages + language
                }, label = { Text(language) })
            }
        }
        Spacer(Modifier.height(16.dp))
        OnbTextField(query, { query = it }, stringResource(R.string.sonora_taste_find))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for ((id, name) in artists) {
                FilterChip(selected = true, onClick = { artists.remove(id) }, label = { Text("$name ×") })
            }
        }
        when {
            loading -> CircularProgressIndicator(Modifier.size(24.dp))
            failed -> TextButton(onClick = { retry++ }) { Text(stringResource(R.string.sonora_taste_error)) }
            results.isEmpty() && query.isNotBlank() -> Text(stringResource(R.string.search_no_results), color = Color.White)
        }
        for (artist in results) {
            val selected = artist.id in artists
            Row(Modifier.fillMaxWidth().toggleable(selected, enabled = selected || artists.size < 5) {
                if (it) artists[artist.id] = artist.title else artists.remove(artist.id)
            }.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                AsyncImage(artist.thumbnail, null, Modifier.size(42.dp).clip(CircleShape))
                Text(artist.title, Modifier.weight(1f).padding(horizontal = 12.dp), color = Color.White)
                Checkbox(selected, null)
            }
        }
    }
}
