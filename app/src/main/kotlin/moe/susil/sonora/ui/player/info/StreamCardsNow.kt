// StreamCardsNow.kt

package moe.susil.sonora.ui.player.info

import android.content.Context
import android.media.AudioManager
import moe.susil.sonora.R
import moe.susil.sonora.constants.AudioNormalizationKey
import moe.susil.sonora.constants.CrossmixMode
import moe.susil.sonora.constants.CrossmixModeKey
import moe.susil.sonora.constants.DefaultTransitionMode
import moe.susil.sonora.constants.HiResOutputKey
import moe.susil.sonora.constants.MusicHapticsEnabledKey
import moe.susil.sonora.constants.SkipSilenceKey
import moe.susil.sonora.playback.MusicService
import moe.susil.sonora.playback.StreamDetails
import moe.susil.sonora.utils.dataStore
import moe.susil.sonora.utils.get

// the stream info cards from what the player holds right now, for a device steering this phone; the sheet's own version collects the same values as flows
fun streamCardsNow(context: Context, service: MusicService, mediaId: String, durationMs: Long): List<StatCard> {
    val player = service.playerFlow.value
    val details = player?.let(service::inspectorOf)?.details?.value?.takeIf { it.mediaId == null || it.mediaId == mediaId } ?: StreamDetails(mediaId = mediaId)
    val lab = service.audioLab
    val eq = lab.eq.value
    val spatial = lab.spatial.value
    val playback = lab.playback.value
    val store = context.dataStore
    val transitions = when (runCatching { CrossmixMode.valueOf(store.get(CrossmixModeKey, DefaultTransitionMode.name)) }.getOrNull()) {
        CrossmixMode.CROSSMIX -> context.getString(R.string.pc_stat_crossmix)
        CrossmixMode.AUTO_CROSSFADE, CrossmixMode.MANUAL_CROSSFADE -> context.getString(R.string.pc_stat_crossfade)
        else -> null
    }
    val cast = service.castConnectionHandler
    val input = StatsInput(
        mediaId = mediaId,
        details = details,
        // the song's facts and youtube's record come from the database as flows, so the controller goes without those few lines
        facts = null,
        youtubeFormat = null,
        from = service.playingFrom.value[mediaId],
        durationMs = durationMs,
        playerVolume = service.playerVolume.value,
        decoderHardware = null,
        device = service.audioOutputs.devices.value.firstOrNull { it.isActive },
        mixer = service.audioOutputs.mixer.value,
        systemMixerRate = (context.getSystemService(Context.AUDIO_SERVICE) as AudioManager).getProperty(AudioManager.PROPERTY_OUTPUT_SAMPLE_RATE)?.toIntOrNull(),
        castingTo = cast?.castDeviceName?.value?.takeIf { cast.isCasting.value },
        effects = EffectsSnapshot(
            equalizerBands = eq.nodes.size.takeIf { eq.enabled },
            spatial = spatial.enabled,
            mono = spatial.mono,
            reverb = lab.reverb.value.enabled,
            loudness = lab.loudness.value.enabled,
            volumeCurve = lab.volume.value.enabled,
            normalize = store.get(AudioNormalizationKey, true),
            skipSilence = store.get(SkipSilenceKey, false),
            haptics = store.get(MusicHapticsEnabledKey, false),
            transitions = transitions,
            speed = playback.speed,
            pitch = playback.pitch,
            hiResWanted = store.get(HiResOutputKey, false),
            floatAllowed = service.audioOutputs.floatAllowed,
        ),
    )
    return buildStatCards(context, input)
}
