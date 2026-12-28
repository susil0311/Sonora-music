package moe.susil.sonora.ui.soundprint

import moe.susil.sonora.ui.personality.CrushAside
import moe.susil.sonora.ui.personality.occasional

import android.content.Intent
import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.IosShare
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import moe.susil.sonora.R
import moe.susil.sonora.data.model.Song
import moe.susil.sonora.data.settings.AppSettings
import moe.susil.sonora.data.stats.ListeningStats
import moe.susil.sonora.data.stats.ReplayPeriod
import moe.susil.sonora.data.stats.ReplaySummary
import moe.susil.sonora.ui.components.IosSwitch
import moe.susil.sonora.ui.replay.cacheForSharing
import moe.susil.sonora.ui.replay.localizedChip
import moe.susil.sonora.ui.replay.saveToGallery
import moe.susil.sonora.ui.replay.sendIntent

/** Opens and reads history only when the user explicitly visits Soundprint in Settings. */
@Composable
internal fun SoundprintDialog(nickname: String, onDismiss: () -> Unit, onPlayEcho: (List<Song>) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val colors = MaterialTheme.colorScheme
    val guest = stringResource(R.string.polish_guest_listener)
    var includeStats by rememberSaveable { mutableStateOf(true) }
    val includeGenres by AppSettings.replayGenres.collectAsStateWithLifecycle()
    var period by rememberSaveable { mutableStateOf(ReplayPeriod.THIS_MONTH) }
    var periodMenuOpen by remember { mutableStateOf(false) }
    var statsRetry by remember(period) { mutableIntStateOf(0) }
    // A new period or retry starts empty immediately, before the launched effect runs.
    // This prevents a previous period's poster from being exported under a new selection.
    var summary by remember(period, statsRetry) { mutableStateOf<ReplaySummary?>(null) }
    var statsLoading by remember(period, statsRetry) { mutableStateOf(true) }
    var statsFailed by remember(period, statsRetry) { mutableStateOf(false) }

    LaunchedEffect(period, statsRetry) {
        statsLoading = true
        statsFailed = false
        try {
            summary = ListeningStats.summary(period)
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (_: Exception) {
            statsFailed = true
            summary = null
        } finally {
            statsLoading = false
        }
    }

    val taste by moe.susil.sonora.data.MusicTastePreferences.state.collectAsStateWithLifecycle()
    fun currentCard(): SoundprintCardModel {
        val base = soundprintCardModel(nickname, guest, summary, includeStats, includeGenres)
        return if (includeStats) base.copy(waveform = auraSamples(base.waveform, taste)) else base
    }
    val model = remember(nickname, guest, summary, includeStats, includeGenres, taste) { currentCard() }
    val mix = remember(summary) { echoMix(summary) }
    val statsAvailable = summary?.let { it.totalMs > 0 || it.totalPlays > 0 } == true
    // A changed model gets a fresh state immediately, so Share can never send a
    // stale image from before the listener hid their stats.
    var poster by remember(model) { mutableStateOf<Bitmap?>(null) }
    var renderFailed by remember(model) { mutableStateOf(false) }
    var renderRetry by remember(model) { mutableIntStateOf(0) }
    var actionBusy by remember { mutableStateOf(false) }
    var actionFailed by remember(model) { mutableStateOf(false) }
    var saved by remember(model) { mutableStateOf(false) }
    val canExport = poster != null && (!includeStats || !statsLoading) && !actionBusy
    LaunchedEffect(model, renderRetry, context) {
        poster = null
        renderFailed = false
        try {
            poster = renderSoundprintCard(context.applicationContext, model)
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (_: Exception) {
            renderFailed = true
        }
    }

    Dialog(
        onDismissRequest = { if (!actionBusy) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 12.dp)
                .widthIn(max = 440.dp).fillMaxWidth(),
            shape = RoundedCornerShape(28.dp),
            color = colors.surface,
            contentColor = colors.onSurface,
        ) {
            Column(
                Modifier.verticalScroll(rememberScrollState()).padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        stringResource(R.string.soundprint_signature_label),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(onClick = onDismiss, enabled = !actionBusy) {
                        Icon(Icons.Rounded.Close, stringResource(R.string.close))
                    }
                }
                Text(
                    CrushAside.AURA.occasional(stringResource(R.string.echo_tagline)),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceVariant,
                )
                Box(Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = { periodMenuOpen = true },
                        enabled = !actionBusy,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                        shape = RoundedCornerShape(16.dp),
                    ) {
                        Text(
                            stringResource(R.string.soundprint_card_period),
                            modifier = Modifier.weight(1f),
                        )
                        Text(period.localizedChip(context), fontWeight = FontWeight.SemiBold)
                        Icon(Icons.Rounded.ArrowDropDown, contentDescription = null)
                    }
                    DropdownMenu(
                        expanded = periodMenuOpen,
                        onDismissRequest = { periodMenuOpen = false },
                    ) {
                        ReplayPeriod.entries.forEach { option ->
                            DropdownMenuItem(
                                text = { Text(option.localizedChip(context)) },
                                onClick = {
                                    periodMenuOpen = false
                                    period = option
                                },
                            )
                        }
                    }
                }
                Box(
                    Modifier.align(Alignment.CenterHorizontally).widthIn(max = 420.dp).fillMaxWidth().aspectRatio(AURA_ASPECT)
                        .clip(RoundedCornerShape(18.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    val current = poster
                    if (current != null) {
                        Image(
                            bitmap = current.asImageBitmap(),
                            contentDescription = stringResource(R.string.soundprint_card_preview),
                            modifier = Modifier.fillMaxWidth(),
                            contentScale = ContentScale.Fit,
                        )
                    } else if (renderFailed) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(stringResource(R.string.couldnt_draw_picture), textAlign = TextAlign.Center)
                            TextButton(onClick = { renderRetry++ }) { Text(stringResource(R.string.retry)) }
                        }
                    } else {
                        CircularProgressIndicator(Modifier.size(28.dp), strokeWidth = 2.dp)
                    }
                }
                if (mix.isNotEmpty()) {
                    Button(
                        enabled = !actionBusy && !statsLoading,
                        onClick = {
                            onDismiss()
                            onPlayEcho(mix)
                        },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                        shape = RoundedCornerShape(18.dp),
                    ) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                        Text(stringResource(R.string.echo_play_mix, mix.size), modifier = Modifier.padding(start = 8.dp))
                    }
                }
                if (includeStats && statsAvailable) Text(
                    stringResource(model.persona.explanation),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceVariant,
                )
                Row(
                    Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(R.string.soundprint_card_include_stats),
                            style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
                        Text(
                            stringResource(
                                if (includeStats) R.string.soundprint_card_stats_help
                                else R.string.soundprint_card_private_help,
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onSurfaceVariant,
                        )
                    }
                    IosSwitch(checked = includeStats, onCheckedChange = { includeStats = it }, enabled = !actionBusy)
                }
                if (includeStats) {
                    when {
                        statsFailed -> Row(
                            Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(stringResource(R.string.soundprint_card_stats_unavailable),
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.onSurfaceVariant, modifier = Modifier.weight(1f))
                            TextButton(onClick = { statsRetry++ }, enabled = !actionBusy) {
                                Text(stringResource(R.string.retry))
                            }
                        }
                        statsLoading -> Text(
                            stringResource(R.string.soundprint_card_stats_loading),
                            style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant,
                        )
                        !statsAvailable -> Text(
                            stringResource(R.string.soundprint_card_no_stats),
                            style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant,
                        )
                        else -> Unit
                    }
                }
                if (nickname.isBlank()) Text(
                    stringResource(R.string.soundprint_card_guest_help),
                    style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant,
                )
                if (actionFailed) Text(
                    stringResource(R.string.soundprint_card_action_failed),
                    style = MaterialTheme.typography.bodySmall, color = colors.error,
                )

                Button(
                    enabled = canExport,
                    onClick = {
                        val image = poster ?: return@Button
                        if (model != currentCard()) return@Button
                        actionBusy = true
                        actionFailed = false
                        scope.launch {
                            try {
                                val uri = cacheForSharing(context, image, "sonora-aura.png")
                                    ?: error("Cannot cache Aura")
                                context.startActivity(Intent.createChooser(sendIntent(uri), context.getString(R.string.soundprint_signature_label)))
                            } catch (cancel: CancellationException) {
                                throw cancel
                            } catch (_: Exception) {
                                actionFailed = true
                            } finally {
                                actionBusy = false
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                    shape = RoundedCornerShape(18.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.onSurface, contentColor = colors.surface,
                    ),
                ) {
                    Icon(Icons.Rounded.IosShare, contentDescription = null, modifier = Modifier.size(20.dp))
                    Text(stringResource(R.string.soundprint_card_share), modifier = Modifier.padding(start = 8.dp))
                }
                OutlinedButton(
                    enabled = canExport && !saved,
                    onClick = {
                        val image = poster ?: return@OutlinedButton
                        if (model != currentCard()) return@OutlinedButton
                        actionBusy = true
                        actionFailed = false
                        scope.launch {
                            try {
                                saved = saveToGallery(context, image, "card", prefix = "sonora-aura")
                                actionFailed = !saved
                            } catch (cancel: CancellationException) {
                                throw cancel
                            } catch (_: Exception) {
                                actionFailed = true
                            } finally {
                                actionBusy = false
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                    shape = RoundedCornerShape(18.dp),
                ) {
                    Text(stringResource(if (saved) R.string.soundprint_card_saved else R.string.soundprint_card_save))
                }
            }
        }
    }
}
