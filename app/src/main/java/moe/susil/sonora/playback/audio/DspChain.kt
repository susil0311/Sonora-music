package moe.susil.sonora.playback.audio

import android.util.Log
import moe.susil.sonora.BuildConfig
import moe.susil.sonora.playback.EqualizerProcessor
import moe.susil.sonora.playback.KaraokeProcessor
import moe.susil.sonora.playback.ReverbProcessor
import moe.susil.sonora.playback.LoudnessProcessor
import moe.susil.sonora.playback.SpatialAudioProcessor
import moe.susil.sonora.playback.TransitionFilterProcessor

/**
 * Composite DSP chain executing Sonora's custom audio processors in their canonical sequence:
 *
 * AudioBlock(Float32) -> KaraokeProcessor -> SpatialAudioProcessor -> EqualizerProcessor
 *   -> ReverbProcessor -> StudioEngine -> TransitionFilterProcessor -> LoudnessProcessor -> AudioBlock(Float32)
 *
 * Operates purely on in-place Float32 audio blocks without intermediate fixed-point quantization,
 * preserving full dynamic range and headroom.
 *
 * Loudness normalization is the last stage, and per sink on purpose: each
 * player levels the track *it* is playing, so the two sides of a crossfade are
 * each levelled for their own song — see [LoudnessProcessor]. Last because its
 * limiter has to see the signal every other stage has finished shaping.
 * That limiter is also the equaliser's: [EqualizerProcessor] only takes back
 * half of a boost, and while it is shaping the signal the limiter stays on.
 *
 * ## Staying out of the way
 *
 * Every stage here self-bypasses when its own setting is off, returning before
 * it reads a single sample rather than multiplying through by unity. With all
 * three idle the block leaves this class byte-identical to how it arrived,
 * which is what lets [PcmBoundary]'s power-of-two scaling round-trip 16- and
 * 24-bit integers unchanged — see `PrecisionAudioSink.publishOutputExactness`.
 */
class DspChain(
    val spatial: SpatialAudioProcessor = SpatialAudioProcessor(),
    val equalizer: EqualizerProcessor = EqualizerProcessor(),
    val transition: TransitionFilterProcessor = TransitionFilterProcessor(),
    val loudness: LoudnessProcessor = LoudnessProcessor(),
    /** First: the vocal mask was computed from the track as decoded, before any shaping. */
    val karaoke: KaraokeProcessor = KaraokeProcessor(),
    val reverb: ReverbProcessor = ReverbProcessor(),
) : FloatAudioProcessor {

    internal val studio = StudioEngine().also(SoundStudio::attach)
    internal var studioActive = false
    internal var studioRuntime = StudioRuntime.IDLE
    private var currentSampleRate: Int = 0
    private var processCounter: Long = 0L

    override fun configure(sampleRate: Int, channelCount: Int) {
        this.currentSampleRate = sampleRate
        studio.configure(sampleRate, channelCount)
        studioActive = false
        studioRuntime = StudioRuntime.IDLE
        karaoke.configure(sampleRate, channelCount)
        spatial.configure(sampleRate, channelCount)
        equalizer.configure(sampleRate, channelCount)
        reverb.configure(sampleRate, channelCount)
        transition.configure(sampleRate, channelCount)
        loudness.configure(sampleRate, channelCount)
    }

    /** A new track has begun gaplessly on this sink; see [LoudnessProcessor.onStreamBoundary]. */
    fun onStreamBoundary() {
        karaoke.onStreamBoundary()
        studio.onStreamBoundary()
        loudness.onStreamBoundary()
    }

    override fun process(block: AudioBlock) {
        if (block.frameCount == 0) return

        if (BuildConfig.DEBUG) {
            processCounter++
            if (processCounter == 1L || processCounter % 500L == 0L) {
                try {
                    val count = processCounter
                    val frames = block.frameCount
                    val sr = currentSampleRate
                    val spatialOn = spatial.enabled
                    val eqOn = equalizer.isEnabled
                    val transitionOn = transition.isFiltering
                    Log.d(
                        TAG,
                        "process() #$count frames=$frames sr=$sr " +
                            "spatial=$spatialOn eq=$eqOn transition=$transitionOn",
                    )
                } catch (_: Throwable) {
                }
            }
        }

        karaoke.process(block)
        spatial.process(block)
        equalizer.process(block)
        reverb.process(block.samples, block.sampleCount)
        val state = SoundStudio.state.value
        val plan = if (state.enabled && state.amount > 0f) state.module?.plan else null
        val exactRequested = moe.susil.sonora.data.settings.AppSettings.bitPerfectMode.value !=
            moe.susil.sonora.data.settings.BitPerfectMode.OFF
        studioActive = studio.process(
            block.samples, block.sampleCount, plan, state.amount,
            exactRequested, transition.studioBlend, state.comparing, state.matchLevel,
        )
        studioRuntime = when {
            exactRequested -> StudioRuntime.DRY
            studioActive -> StudioRuntime.ACTIVE
            studio.overloaded() -> StudioRuntime.OVERLOADED
            plan != null && !studio.supportsFormat() -> StudioRuntime.UNSUPPORTED_FORMAT
            else -> StudioRuntime.DRY
        }
        transition.process(block)
        // The equaliser leaves its overs in place for the stages after it to
        // see; the loudness stage's limiter is what catches whatever survives.
        // Spatial width, transition filtering and echo can all push the mix
        // past full scale; keep the end-of-chain limiter engaged for them too.
        loudness.holdLimiter = dspNeedsLimiter(
            equalizerShaping = equalizer.isShaping,
            spatialEnabled = spatial.enabled,
            transitionFiltering = transition.isFiltering,
            echoEngaged = transition.isEchoing,
        ) || reverb.isActive || studioActive

        loudness.process(block)
    }

    @Suppress("DEPRECATION")
    override fun flush() {
        studio.reset()
        studioActive = false
        studioRuntime = StudioRuntime.IDLE
        karaoke.flush()
        spatial.flush()
        equalizer.flush()
        reverb.reset()
        transition.flush()
        loudness.flush()
    }

    override fun reset() {
        processCounter = 0L
        studio.reset()
        studioActive = false
        studioRuntime = StudioRuntime.IDLE
        karaoke.reset()
        spatial.reset()
        equalizer.reset()
        reverb.reset()
        transition.reset()
        loudness.reset()
    }

    companion object {
        private const val TAG = "DspChain"
    }
}

/** Whether any stage can lift the mix past full scale and needs the limiter. */
internal fun dspNeedsLimiter(
    equalizerShaping: Boolean,
    spatialEnabled: Boolean,
    transitionFiltering: Boolean,
    echoEngaged: Boolean,
): Boolean = equalizerShaping || spatialEnabled || transitionFiltering || echoEngaged
