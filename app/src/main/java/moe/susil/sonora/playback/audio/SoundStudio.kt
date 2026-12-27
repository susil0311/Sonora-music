package moe.susil.sonora.playback.audio

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import okhttp3.OkHttpClient
import okhttp3.Request
import java.security.MessageDigest
import java.util.WeakHashMap
import java.util.concurrent.TimeUnit

internal data class StudioState(
    val installed: List<StudioModule> = emptyList(),
    val selected: String = "sonora_night",
    val enabled: Boolean = false,
    val amount: Float = 0.6f,
    val moduleValues: Map<String, Map<String, Float>> = emptyMap(),
    val comparing: Boolean = false,
    val matchLevel: Boolean = false,
    val favorites: Set<String> = emptySet(),
) {
    val module = installed.firstOrNull { it.id == selected }
    val values = moduleValues[selected].orEmpty()
}

internal enum class StudioRuntime {
    IDLE, ACTIVE, DRY, UNSUPPORTED_FORMAT, LEGACY_OUTPUT, OVERLOADED,
}

internal object SoundStudio {
    val state = MutableStateFlow(StudioState())
    // Audio thread publishes enum values only; UI polls only while a panel is open.
    @Volatile var runtime = StudioRuntime.IDLE
    @Volatile var playing = false
    private lateinit var prefs: SharedPreferences
    @Volatile private var originals = emptySet<String>()
    fun builtIn(id: String) = id in originals
    private val engines = WeakHashMap<StudioEngine, Unit>()

    @Synchronized fun attach(engine: StudioEngine) {
        engines[engine] = Unit
        val s=state.value
        if (s.enabled) engine.preparePlan(s.module?.plan)
    }

    private fun publish(next: StudioState) {
        if(next.enabled) engines.keys.forEach { it.preparePlan(next.module?.plan) }
        state.value = next
    }

    fun statusText(s: StudioState, modeRequested: Boolean, directActive: Boolean,
                   status: StudioRuntime = runtime, isPlaying: Boolean = playing): String = when {
        directActive -> "Bypassed · exclusive output active"
        modeRequested -> "Bypassed · bit-perfect mode requested"
        !isPlaying -> if (s.enabled) "Ready · playback paused or buffering" else "Off"
        status == StudioRuntime.OVERLOADED && s.enabled -> "Bypassed · processing load"
        status == StudioRuntime.ACTIVE -> "Active · DSP modifies samples"
        !s.enabled -> "Off"
        status == StudioRuntime.UNSUPPORTED_FORMAT -> "Bypassed · requires stereo 16–96 kHz PCM"
        status == StudioRuntime.LEGACY_OUTPUT -> "Bypassed · decoder output unavailable"
        s.comparing -> "Original · Studio bypassed"
        s.amount <= 0f -> "Bypassed · zero intensity"
        else -> "Ready · waiting for PCM"
    }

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
        val values = all.associate { m ->
            m.id to m.controls.associate { control ->
                val key = "control." + m.id + "." + control.id
                val legacy = if (m.id == selected?.id) storage.getFloat("control."+control.id,control.initial) else control.initial
                control.id to storage.getFloat(key,legacy).finiteIn(control.min,control.max,control.initial)
            }
        }
        val restored = StudioState(
            installed = all,
            selected = selected?.id ?: "sonora_night",
            enabled = selected != null && storage.getBoolean("enabled",false),
            amount = storage.getFloat("amount",0.6f).finiteIn(0f,1f,0.6f),
            moduleValues = values,
            matchLevel = storage.getBoolean("matchLevel",false),
            favorites = storage.getStringSet("favorites",emptySet()).orEmpty().intersect(all.map { it.id }.toSet()),
        )
        prefs = storage
        // Migrate the old single-module keys once. They cannot follow another module.
        val edit = storage.edit()
        values.forEach { (id, controls) -> controls.forEach { (key,value) -> edit.putFloat("control.$id.$key",value) } }
        storage.all.keys.filter { it.startsWith("control.") && it.count { c -> c=='.' } == 1 }.forEach { edit.remove(it) }
        edit.apply()
        publish(adjusted(restored,restored.values))
    }

    private fun Float.finiteIn(min: Float,max: Float,default: Float) =
        if (isFinite()) coerceIn(min,max) else default

    private fun adjusted(s: StudioState, values: Map<String,Float>): StudioState {
        val module = requireNotNull(s.module)
        val validated = module.controls.associate { c ->
            c.id to (values[c.id] ?: c.initial).finiteIn(c.min,c.max,c.initial)
        }
        val updated = StudioModules.compile(module.source,validated,builtIn(s.selected))
        return s.copy(
            moduleValues=s.moduleValues + (s.selected to validated),
            installed=s.installed.map { if(it.id==s.selected) updated else it },
        )
    }

    @Synchronized fun change(transform: (StudioState)->StudioState) {
        val old = state.value
        val next = transform(old)
        val edit = prefs.edit().putString("selected",next.selected).putBoolean("enabled",next.enabled)
            .putFloat("amount",next.amount).putBoolean("matchLevel",next.matchLevel)
            .putStringSet("favorites",next.favorites)
        old.moduleValues.forEach { (id, controls) ->
            controls.keys.filter { it !in next.moduleValues[id].orEmpty() }.forEach { edit.remove("control.$id.$it") }
        }
        next.moduleValues.forEach { (id, controls) ->
            controls.forEach { (key,value) ->
                if (old.moduleValues[id]?.get(key) != value) edit.putFloat("control.$id.$key",value)
            }
        }
        old.installed.filter { m -> next.installed.none { it.id == m.id } }.forEach { edit.remove("module."+it.id) }
        next.installed.filter { m -> !builtIn(m.id) && old.installed.none { it.id == m.id && it.source == m.source } }
            .forEach { edit.putString("module."+it.id,it.source) }
        edit.apply()
        publish(next)
    }

    @Synchronized fun preview(value: Float) { state.value = state.value.copy(amount=value.finiteIn(0f,1f,0.6f)) }
    @Synchronized fun compare(original: Boolean) { state.value = state.value.copy(comparing=original) }
    @Synchronized fun endComparison() { if(state.value.comparing) state.value = state.value.copy(comparing=false) }
    fun setEnabled(enabled: Boolean) = change { it.copy(enabled=enabled,comparing=false) }
    fun setMatchLevel(enabled: Boolean) = change { it.copy(matchLevel=enabled) }
    fun favorite(id: String) = change { s ->
        s.copy(favorites=if(id in s.favorites) s.favorites-id else s.favorites+id)
    }
    fun select(id: String) = change { s ->
        if (id == s.selected) s.copy(comparing=false)
        else adjusted(s.copy(selected=id, comparing=false),s.moduleValues[id].orEmpty())
    }
    fun applyPreset(values: Map<String,Float>) = change { s -> adjusted(s,values) }
    fun adjust(key: String, value: Float) = change { s -> adjusted(s,s.values + (key to value)) }
    fun reset() = change { s -> adjusted(s.copy(amount=0.6f,comparing=false),emptyMap()) }
    fun remove(id: String) = change { s ->
        require(!builtIn(id))
        val remaining = s.copy(installed=s.installed.filterNot { it.id==id },
            moduleValues=s.moduleValues-id,favorites=s.favorites-id)
        if(s.selected==id) adjusted(remaining.copy(selected="sonora_night",enabled=false,comparing=false),
            remaining.moduleValues["sonora_night"].orEmpty())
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
            val next = s.copy(installed=rest+module,moduleValues=s.moduleValues-module.id)
            if(s.selected==module.id) adjusted(next.copy(enabled=false,comparing=false),emptyMap()) else next
        }
    }

    // A saved profile is explicitly restored by the listener; connecting a device never
    // switches effects or changes volume unexpectedly. Hash the display identity locally.
    private fun profileKey(route: String): String =
        "profile." + MessageDigest.getInstance("SHA-256").digest(route.toByteArray())
            .take(12).joinToString("") { "%02x".format(it) } + "."

    @Synchronized fun saveProfile(route: String) {
        val key=profileKey(route)
        val s=state.value
        val edit=prefs.edit()
        // Retain at most 32 output profiles, dropping the oldest if necessary.
        val profiles=prefs.all.filterKeys { it.startsWith("profile.") && it.endsWith(".saved") }
        if (key+"saved" !in profiles && profiles.size>=32) {
            val oldest=profiles.minByOrNull { (it.value as? Long) ?: 0L }?.key?.removeSuffix("saved")
            if(oldest!=null) prefs.all.keys.filter { it.startsWith(oldest) }.forEach { edit.remove(it) }
        }
        prefs.all.keys.filter { it.startsWith(key) }.forEach { edit.remove(it) }
        edit.putString(key+"module",s.selected).putFloat(key+"amount",s.amount)
            .putBoolean(key+"enabled",s.enabled).putBoolean(key+"matchLevel",s.matchLevel)
            .putLong(key+"saved",System.currentTimeMillis())
        s.values.forEach { (id,value) -> edit.putFloat(key+"control."+id,value) }
        edit.apply()
    }

    @Synchronized fun restoreProfile(route: String): Boolean {
        val key=profileKey(route)
        val id=prefs.getString(key+"module",null) ?: return false
        val module=state.value.installed.firstOrNull { it.id==id } ?: return false
        val values=module.controls.associate { it.id to prefs.getFloat(key+"control."+it.id,it.initial) }
        change { s -> adjusted(s.copy(selected=id,enabled=prefs.getBoolean(key+"enabled",false),
            amount=prefs.getFloat(key+"amount",0.6f).finiteIn(0f,1f,0.6f),
            matchLevel=prefs.getBoolean(key+"matchLevel",false),comparing=false),values) }
        return true
    }

    private val http by lazy {
        OkHttpClient.Builder().followRedirects(false).followSslRedirects(false)
            .callTimeout(15,TimeUnit.SECONDS).build()
    }
    fun download(address: String): ByteArray {
        var url = Request.Builder().url(address).build().url
        val deadline = System.nanoTime()+TimeUnit.SECONDS.toNanos(15)
        repeat(4) { hop ->
            require(url.isHttps && url.port==443 && url.username.isEmpty() && url.password.isEmpty())
            require(url.host=="raw.githubusercontent.com" ||
                (url.host=="github.com" && "/releases/download/" in url.encodedPath) ||
                (hop>0 && url.host=="release-assets.githubusercontent.com"))
            val remaining = deadline-System.nanoTime()
            require(remaining > 0) { "Module download timed out" }
            val call = http.newCall(Request.Builder().url(url).build())
            call.timeout().timeout(remaining,TimeUnit.NANOSECONDS)
            call.execute().use { response ->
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
            StudioModules.compile("""{"id":"sonora_$id","name":"$name","version":"1","author":"Sonora","about":"$about","blocks":[$blocks],"movers":[$movers]}""",original=true)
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
