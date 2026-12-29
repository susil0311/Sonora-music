package moe.susil.sonora.playback.audio

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow

internal enum class StudioRuntime { IDLE, ACTIVE, DRY, UNSUPPORTED_FORMAT, LEGACY_OUTPUT }

internal enum class Scene(val title: String, val detail: String, val space: Float, val tone: Float) {
    STEREO("Stereo", "Original stereo image", 0f, 0f),
    AIR("Air", "Wide stereo with a bright top end", .22f, .12f),
    RESONANCE("Resonance", "Spacious reflections and a warm low end", .32f, -.08f),
    FOCUS("Focus", "A closer, clearer centre", -.15f, .08f),
    CINEMA("Cinema", "A broad stage with stronger bass", .36f, .04f),
    WARM("Warm", "Soft highs and a close stereo image", -.08f, -.16f),
    REFERENCE("Reference", "Gentle crossfeed for headphones", -.04f, 0f),
    BINAURAL("Binaural", "Simulated ear delay and head shadow for headphones", .12f, 0f)
}

internal enum class Bed { OFF, RAIN, WIND, VINYL }

internal enum class Dial(val label: String, val min: Float = 0f, val max: Float = 1f, val initial: Float = 0f) {
    BASS("Bass"), WIDTH("Width"), WARMTH("Tube warmth"), DEESS("Softer S sounds"),
    AIR("Add air"), SUB("Deeper sub-bass"), SPACE("Room width"), DEPTH("Room depth"),
    HEIGHT("Room height"), PUNCH("Punch"), TAIL("Ring-out", 0f, .75f, .35f),
    AZIMUTH("Left / right", -1f), ELEVATION("Elevation", -1f), DISTANCE("Distance"),
    HEAD("Head width", 13f, 20f, 16f), ORBIT("Orbit"), LOCK("Lock position"),
    CROSS("Crossfeed"), MONO("Mono"), VOICE("Centre vocal reduction"),
    NOISE("Ambience level", 0f, 1f, .25f), GAIN("Extra volume", 0f, 6f),
    PITCH("Pitch", .5f, 2f, 1f), DETAIL("Treble enhancement"),
    FREQ("Frequency", 40f, 16000f, 1000f), Q("Q", .3f, 6f, 1f), PEAK("Peak gain", -9f, 9f)
}

internal val frequencies = listOf(32, 63, 125, 250, 500, 1000, 2000, 4000, 8000, 16000)

internal data class StudioState(
    val enabled: Boolean = false,
    val comparing: Boolean = false,
    val scene: Scene = Scene.STEREO,
    val bed: Bed = Bed.OFF,
    val controls: Map<Dial, Float> = emptyMap(),
    val eq: List<Float> = List(10) { 0f },
) {
    operator fun get(d: Dial) = controls[d] ?: d.initial
    val active get() = enabled && !comparing
    val shapesAudio = scene != Scene.STEREO || bed != Bed.OFF || eq.any { it != 0f } ||
        controls.any { (d, v) -> v != d.initial && d !in listOf(Dial.PITCH, Dial.HEAD, Dial.LOCK, Dial.Q, Dial.FREQ, Dial.NOISE, Dial.TAIL) }
}

internal object SoundStudio {
    val state = MutableStateFlow(StudioState())
    @Volatile var runtime = StudioRuntime.IDLE
    @Volatile var treble = "Idle"
    @Volatile var playing = false
    private var prefs: SharedPreferences? = null

    @Synchronized fun load(context: Context) {
        if (prefs != null) return
        val p = context.applicationContext.getSharedPreferences("sonora_console_v2", 0)
        fun number(key: String, lo: Float, hi: Float, default: Float) =
            p.getFloat(key, default).takeIf { it.isFinite() }?.coerceIn(lo, hi) ?: default
        val restored = StudioState(
            enabled = p.getBoolean("enabled", false),
            scene = Scene.entries.firstOrNull { it.name == p.getString("scene", null) } ?: Scene.STEREO,
            bed = Bed.entries.firstOrNull { it.name == p.getString("bed", null) } ?: Bed.OFF,
            controls = Dial.entries.associateWith { number(it.name, it.min, it.max, it.initial) },
            eq = List(10) { number("band$it", -9f, 9f, 0f) },
        )
        prefs = p
        response.value = p.getString("hrir", null)?.let { runCatching { Response.parse(it) }.getOrNull() }
        state.value = restored
    }

    val response = MutableStateFlow<Response?>(null)

    @Synchronized fun install(raw: String?) {
        val next = raw?.let { Response.parse(it) }
        prefs?.edit()?.putString("hrir", raw)?.apply()
        response.value = next
    }

    @Synchronized fun change(save: Boolean = true, update: (StudioState) -> StudioState) {
        val next = update(state.value)
        state.value = next
        if (!save) return
        val edit = prefs?.edit() ?: return
        edit.putBoolean("enabled", next.enabled).putString("scene", next.scene.name).putString("bed", next.bed.name)
        Dial.entries.forEach { edit.putFloat(it.name, next[it]) }
        next.eq.forEachIndexed { i, value -> edit.putFloat("band$i", value) }
        edit.apply()
    }

    fun adjust(d: Dial, value: Float, save: Boolean = true) {
        if (!value.isFinite()) return
        change(save) { it.copy(controls = it.controls + (d to value.coerceIn(d.min, d.max))) }
    }

    fun statusText(s: StudioState, modeRequested: Boolean, directActive: Boolean,
                   status: StudioRuntime = runtime, isPlaying: Boolean = playing): String = when {
        directActive || modeRequested -> "Bypassed · direct or bit-perfect output"
        !s.enabled -> "Off"
        s.comparing -> "Studio effects bypassed"
        !isPlaying -> "Ready · playback paused"
        status == StudioRuntime.UNSUPPORTED_FORMAT -> "Requires stereo PCM at 16–96 kHz"
        status == StudioRuntime.LEGACY_OUTPUT -> "Bypassed · PCM unavailable"
        status == StudioRuntime.ACTIVE -> "Active · stereo processing"
        !s.shapesAudio -> "Flat · no tone effects"
        else -> "Waiting for PCM"
    }
}

internal fun StudioState.matchField(): StudioState {
    if (this[Dial.LOCK] >= .5f) return this
    val low = (eq[0]+eq[1]+eq[2])/3f
    val mid = (eq[4]+eq[5]+eq[6])/3f
    val high = (eq[7]+eq[8]+eq[9])/3f
    return copy(controls = controls + mapOf(
        Dial.AZIMUTH to 0f, Dial.ORBIT to 0f,
        Dial.WIDTH to (((low+high)*.5f-mid)/18f).coerceIn(0f,1f),
        Dial.ELEVATION to ((high-low)/18f).coerceIn(-1f,1f),
        Dial.DISTANCE to ((low-mid)/18f).coerceIn(0f,1f)
    ))
}
