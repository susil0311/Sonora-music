package moe.susil.sonora.playback.audio

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

internal data class StudioState(
    val installed: List<StudioModule> = emptyList(),
    val selected: String = "sonora_night",
    val enabled: Boolean = false,
    val amount: Float = 0.6f,
    val values: Map<String,Float> = emptyMap(),
    val comparing: Boolean = false,
) {
    val module = installed.firstOrNull { it.id == selected }
}

internal object SoundStudio {
    val state = MutableStateFlow(StudioState())
    @Volatile var processing = false
    @Volatile var overloaded = false
    private lateinit var prefs: SharedPreferences
    private var originals = emptySet<String>()
    fun builtIn(id: String) = id in originals

    // Called from IO only. No preference access, parsing or flow writes in process().
    @Synchronized fun load(context: Context) {
        if (::prefs.isInitialized) return
        val storage = context.applicationContext.getSharedPreferences("sound_studio_v1",0)
        val defaults = presets()
        originals = defaults.map { it.id }.toSet()
        val imports = storage.all.filterKeys { it.startsWith("module.") }.values.take(16)
            .mapNotNull { runCatching { StudioModules.compile(it as String) }.getOrNull() }
            .filterNot { builtIn(it.id) }
        val all = defaults + imports
        val selected = all.find { it.id == storage.getString("selected","sonora_night") }
        val values = selected?.controls.orEmpty().associate {
            it.id to storage.getFloat("control."+it.id,it.initial).coerceIn(it.min,it.max)
        }
        val restored = StudioState(all,selected?.id ?: "sonora_night",
            selected != null && storage.getBoolean("enabled",false),
            storage.getFloat("amount",0.6f).coerceIn(0f,1f),values)
        prefs = storage
        state.value = if (selected == null) restored else adjusted(restored,values)
    }

    private fun adjusted(s: StudioState, values: Map<String,Float>): StudioState {
        val updated = StudioModules.compile(requireNotNull(s.module).source,values,builtIn(s.selected))
        return s.copy(values=values,installed=s.installed.map { if(it.id==s.selected) updated else it })
    }

    @Synchronized fun change(transform: (StudioState)->StudioState) {
        val old = state.value
        val next = transform(old)
        val edit = prefs.edit().putString("selected",next.selected).putBoolean("enabled",next.enabled)
            .putFloat("amount",next.amount)
        old.values.keys.forEach { edit.remove("control."+it) }
        next.values.forEach { (key,value) -> edit.putFloat("control."+key,value) }
        old.installed.filter { m -> next.installed.none { it.id == m.id } }.forEach { edit.remove("module."+it.id) }
        next.installed.filter { m -> !builtIn(m.id) && old.installed.none { it.source == m.source } }
            .forEach { edit.putString("module."+it.id,it.source) }
        edit.apply()
        state.value = next
    }

    @Synchronized fun preview(value: Float) { state.value = state.value.copy(amount=value) }
    @Synchronized fun compare() { state.value = state.value.copy(comparing=!state.value.comparing) }
    @Synchronized fun endComparison() { state.value = state.value.copy(comparing=false) }
    fun select(id: String) = change { s ->
        adjusted(s.copy(selected=id, comparing=false),emptyMap())
    }
    fun applyPreset(values: Map<String,Float>) = change { s -> adjusted(s,values) }
    fun adjust(key: String, value: Float) = change { s -> adjusted(s,s.values + (key to value)) }
    fun reset() = change { s -> adjusted(s.copy(amount=0.6f,comparing=false),emptyMap()) }
    fun remove(id: String) = change { s ->
        require(!builtIn(id))
        val remaining = s.copy(installed=s.installed.filterNot { it.id==id })
        if(s.selected==id) remaining.copy(selected="sonora_night",enabled=false,values=emptyMap(),comparing=false)
        else remaining
    }
    fun install(bytes: ByteArray, listing: StudioListing? = null) {
        val module = StudioModules.compile(StudioModules.unpack(bytes,listing?.hash))
        if(listing != null) require(module.id==listing.id && module.version==listing.version)
        change { s ->
            require(!builtIn(module.id))
            val old = s.installed.find { it.id==module.id }
            require(old == null || StudioModules.newer(module.version,old.version)) { "Already installed or older version" }
            val rest = s.installed.filterNot { it.id==module.id }
            require(rest.size-originals.size < 16)
            val next = s.copy(installed=rest+module)
            if(s.selected==module.id) next.copy(enabled=false,values=emptyMap(),comparing=false) else next
        }
    }

    private val http by lazy {
        OkHttpClient.Builder().followRedirects(false).followSslRedirects(false)
            .callTimeout(15,TimeUnit.SECONDS).build()
    }
    fun download(address: String): ByteArray {
        var url = Request.Builder().url(address).build().url
        repeat(4) { hop ->
            require(url.isHttps && url.port==443 && url.username.isEmpty() && url.password.isEmpty())
            require(url.host=="raw.githubusercontent.com" ||
                (url.host=="github.com" && "/releases/download/" in url.encodedPath) ||
                (hop>0 && url.host=="release-assets.githubusercontent.com"))
            http.newCall(Request.Builder().url(url).build()).execute().use { response ->
                if (response.isRedirect) url = requireNotNull(url.resolve(requireNotNull(response.header("Location"))))
                else {
                    require(response.isSuccessful)
                    return StudioModules.read(requireNotNull(response.body).byteStream())
                }
            }
        }
        error("Too many redirects")
    }

    private fun presets(): List<StudioModule> {
        fun preset(id:String,name:String,about:String,blocks:String,movers:String="") =
            StudioModules.compile("""{"id":"sonora_$id","name":"$name","version":"1","about":"$about","blocks":[$blocks],"movers":[$movers]}""",original=true)
        val wave = """{"id":"wave","type":"wave","rate":0.12}"""
        return listOf(
            preset("night","Night Drive","Warm bass and gentler peaks.",
                """{"type":"sonoraBass","amount":0.4},{"type":"compressor","threshold":-10,"ratio":2}"""),
            preset("wide","Wide Stage","Lift the stereo sides.",
                """{"type":"width","centre":0.94,"sides":1.26}"""),
            preset("orbit","Orbit","A slow stereo pan with short room reflections.",
                """{"type":"pan","position":{"from":-0.85,"to":0.85,"by":"wave"}},{"type":"reverb","amount":0.12}""",wave),
            preset("tape","Tape","Soft saturation and a dark top end.",
                """{"type":"drive","amount":3,"mix":0.4},{"type":"filter","shape":"lowpass","freq":7500}"""),
            preset("sub","Low End","Add weight below 95 Hz.","""{"type":"sonoraBass"}"""),
            preset("vocal","Centre Cut","Reduce centred vocals and other mono sounds.","""{"type":"width","centre":0.08}"""),
            preset("phase","Phase Sweep","Moving all-pass filter blended with dry audio.",
                """{"type":"sonoraPhase","freq":{"from":200,"to":3200,"by":"wave"},"mix":0.5}""",wave),
            preset("chorus","Chorus","A modulated short delay.",
                """{"type":"delay","time":{"from":12,"to":19,"by":"wave"},"feedback":0.1,"mix":0.32}""",wave),
            preset("blend","DJ Fade","Echo the outgoing deck during a blend.",
                """{"type":"delay","time":240,"feedback":0.42,"mix":{"from":0,"to":0.55,"by":"fade"}}""",
                """{"type":"blend","id":"fade","when":"leaving"}""")
        )
    }
}
