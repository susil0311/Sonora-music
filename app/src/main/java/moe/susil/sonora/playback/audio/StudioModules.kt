package moe.susil.sonora.playback.audio

import kotlinx.serialization.json.*
import moe.susil.sonora.playback.audio.StudioEngine.*
import java.io.*
import java.security.MessageDigest
import java.util.zip.ZipInputStream

internal data class StudioControl(
    val id: String, val min: Float, val max: Float, val initial: Float,
    val label: String = id, val unit: String = "",
)
internal data class StudioModule(
    val id: String, val name: String, val version: String, val about: String,
    val controls: List<StudioControl>, val presets: Map<String, Map<String,Float>>, val source: String, val plan: Plan,
    val author: String = "",
)
internal data class StudioListing(val id: String, val name: String, val version: String, val url: String, val hash: String)

internal object StudioModules {
    private val identifier = Regex("[a-z][a-z0-9_-]{0,31}")
    private val versionPattern = Regex("[0-9]{1,5}(\\.[0-9]{1,5}){0,3}")
    private val image = Regex("[a-zA-Z0-9_-]{1,64}\\.(png|jpg|webp)")
    private const val MAX = 600000

    fun read(input: InputStream, max: Int = MAX): ByteArray {
        val out = ByteArrayOutputStream()
        val buf = ByteArray(8192)
        while (true) {
            val n = input.read(buf)
            if (n < 0) return out.toByteArray()
            require(out.size() + n <= max) { "File too large" }
            out.write(buf, 0, n)
        }
    }

    fun unpack(bytes: ByteArray, hash: String? = null): String {
        require(bytes.size in 1..MAX)
        if (hash != null) {
            val actual = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
            require(hash == actual) { "SHA-256 mismatch" }
        }
        if (bytes.first() != 80.toByte()) {
            require(bytes.size <= 32768)
            return bytes.decodeToString(throwOnInvalidSequence = true)
        }
        require(bytes.size >= 22 && bytes.copyOfRange(bytes.size-22, bytes.size-18)
            .contentEquals(byteArrayOf(80,75,5,6)))
        var source: String? = null
        var logo: String? = null
        ZipInputStream(bytes.inputStream()).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                when {
                    entry.name == "sound.json" && source == null ->
                        source = read(zip, 32768).decodeToString(throwOnInvalidSequence = true)
                    image.matches(entry.name) && logo == null -> {
                        logo = entry.name
                        read(zip, 524288) // Never decode untrusted image data.
                    }
                    else -> error("Unexpected or duplicate archive entry")
                }
            }
        }
        val manifest = requireNotNull(source)
        require(parse(manifest).jsonObject["logo"]?.jsonPrimitive?.content == logo)
        return manifest
    }

    private fun parse(source: String): JsonElement {
        var depth = 0
        var quoted = false
        var escaped = false
        for (c in source) {
            if (escaped) escaped = false
            else if (quoted && c == '\\') escaped = true
            else if (c == '"') quoted = !quoted
            else if (!quoted && (c == '[' || c == '{')) require(++depth <= 12)
            else if (!quoted && (c == ']' || c == '}')) require(--depth >= 0)
        }
        return Json.parseToJsonElement(source)
    }
    private fun JsonObject.only(vararg keys: String) {
        require(this.keys.all { it in keys }) { "Unsupported module field" }
    }
    private fun JsonObject.str(key: String, default: String? = null): String =
        get(key)?.jsonPrimitive?.let { require(it.isString); it.content } ?: requireNotNull(default)
    private fun JsonElement.number(): Float = jsonPrimitive.run {
        require(!isString)
        float.also { require(it.isFinite()) }
    }
    private fun JsonObject.num(key: String, default: Float) = get(key)?.number() ?: default
    private fun JsonObject.id() = str("id").also { require(identifier.matches(it)) }
    private fun JsonObject.version() = str("version").also { require(versionPattern.matches(it)) }
    private fun JsonObject.name() = str("name").also { require(it.isNotBlank() && it.length <= 80) }

    fun catalog(bytes: ByteArray): List<StudioListing> {
        require(bytes.size <= MAX)
        val items = parse(bytes.decodeToString(throwOnInvalidSequence = true)).jsonArray
        require(items.size <= 100)
        return items.map {
            val o = it.jsonObject
            require(o.num("format",1f) == 1f)
            StudioListing(o.id(),o.name(),o.version(),o.str("download"),
                o.str("sha256").also { hash -> require(hash.matches(Regex("[a-f0-9]{64}"))) })
        }.also { entries -> require(entries.distinctBy { it.id to it.version }.size == entries.size) }
    }

    fun newer(next: String, previous: String): Boolean {
        val a = next.split('.')
        val b = previous.split('.')
        for (i in 0..3) {
            val diff = (a.getOrNull(i)?.toInt() ?: 0) - (b.getOrNull(i)?.toInt() ?: 0)
            if (diff != 0) return diff > 0
        }
        return false
    }

    fun compile(source: String, settings: Map<String,Float> = emptyMap(), original: Boolean = false): StudioModule {
        require(source.length <= 32768)
        val root = parse(source).jsonObject
        root.only("id","name","author","version","about","logo","controls","presets","movers","blocks")
        root["logo"]?.let { require(image.matches(root.str("logo"))) }
        val author = root.str("author","").also { require(it.length <= 100) }
        val about = root.str("about","").also { require(it.length <= 160) }
        val controls = root["controls"]?.jsonArray.orEmpty().map {
            val o = it.jsonObject
            o.only("id","min","max","default","label","unit")
            val label = o.str("label","").also { require(it.length <= 60) }.ifBlank {
                o.id().replace('_',' ').replaceFirstChar { it.uppercaseChar() }
            }
            val unit = o.str("unit","").also { require(it.length <= 16) }
            val min = o.num("min",0f)
            val max = o.num("max",1f)
            val initial = o.getValue("default").number()
            require(min >= -20000 && max <= 20000 && min < max && initial in min..max)
            StudioControl(o.id(),min,max,initial,label,unit)
        }
        require(controls.size <= 8 && controls.distinctBy { it.id }.size == controls.size)
        val presets = mutableMapOf<String, Map<String,Float>>()
        for (entry in root["presets"]?.jsonArray.orEmpty()) {
            val preset = entry.jsonObject
            preset.only("name","values")
            val name = preset.name()
            require(name !in presets && presets.size < 12)
            presets[name] = preset.getValue("values").jsonObject.mapValues { (key,v) ->
                val control = controls.single { it.id == key }
                v.number().also { require(it in control.min..control.max) }
            }
        }
        val movers = mutableMapOf<String, Triple<Int,Float,Float>>()
        for (item in root["movers"]?.jsonArray.orEmpty()) {
            val o = item.jsonObject
            val kind = when (o.str("type")) {
                "wave" -> {
                    o.only("id","type","shape","rate","phase")
                    when (o.str("shape","sine")) {
                        "sine" -> SINE
                        "triangle" -> TRIANGLE
                        else -> error("Unsupported wave")
                    }
                }
                "level","beat" -> {
                    o.only("id","type","listen")
                    require(o.str("listen","song") == "song")
                    if (o.str("type") == "level") LEVEL else BEAT
                }
                "blend" -> {
                    o.only("id","type","when")
                    when (o.str("when")) {
                        "leaving" -> LEAVING
                        "arriving" -> ARRIVING
                        else -> error("Unsupported transition")
                    }
                }
                else -> error("Unsupported mover")
            }
            val rate = o.num("rate",0.2f)
            val phase = o.num("phase",0f)
            require(rate in 0f..12f && phase in 0f..1f && movers.size < 8)
            require(movers.put(o.id(),Triple(kind,rate,phase)) == null)
        }
        val routes = mutableMapOf("song" to 0)
        var delayCount = 0
        var cost = 0
        val blocks = root.getValue("blocks").jsonArray
        require(blocks.size in 1..12)
        val nodes = blocks.mapIndexed { index, item ->
            val o = item.jsonObject
            fun fields(vararg names: String) = o.only("type","id","in","mix",*names)
            fun constant(n: Float) = Param(n,n,0,0f,0f)
            fun param(key: String, default: Float, min: Float, max: Float): Param {
                val raw = o[key] ?: return constant(default)
                if (raw is JsonObject) {
                    raw.only("from","to","by")
                    val start = raw.getValue("from").number()
                    val end = raw.getValue("to").number()
                    require(start in min..max && end in min..max)
                    val (kind,rate,phase) = movers.getValue(raw.str("by"))
                    return Param(start,end,kind,rate,phase)
                }
                val value = if (raw.jsonPrimitive.isString) {
                    val control = controls.single { "$" + it.id == raw.jsonPrimitive.content }
                    require(control.min >= min && control.max <= max)
                    (settings[control.id] ?: control.initial).also { require(it in control.min..control.max) }
                } else raw.number()
                require(value in min..max)
                return constant(value)
            }
            val input = if ("in" in o) routes.getValue(o.str("in")) else index
            var other = 0
            var expression = ""
            var a = constant(1f)
            var b = constant(0f)
            var mix = param("mix",1f,0f,1f)
            cost++
            val op = when (o.str("type")) {
                "gain" -> { fields("level"); a = param("level",1f,0f,4f); GAIN }
                "pan" -> { fields("position"); a = param("position",0f,-1f,1f); PAN }
                "width" -> {
                    fields("centre","sides")
                    a = param("centre",1f,0f,4f); b = param("sides",1f,0f,4f); WIDTH
                }
                "mix" -> {
                    fields("with","level","withLevel")
                    other = routes.getValue(o.str("with"))
                    a = param("level",1f,-1f,1f); b = param("withLevel",1f,-1f,1f); MIX
                }
                "drive" -> {
                    fields("amount","shape"); require(o.str("shape","soft") == "soft")
                    a = param("amount",6f,0f,18f); cost += 4; DRIVE
                }
                "filter" -> {
                    fields("freq","shape"); a = param("freq",1000f,20f,20000f)
                    when (o.str("shape")) {
                        "lowpass" -> LOW
                        "highpass" -> HIGH
                        else -> error("Unsupported filter")
                    }
                }
                "delay" -> {
                    fields("time","feedback"); delayCount++; cost += 3
                    a = param("time",300f,1f,500f); b = param("feedback",0.3f,0f,0.85f); DELAY
                }
                "compressor" -> {
                    fields("threshold","ratio"); cost += 4
                    a = param("threshold",-18f,-60f,0f); b = param("ratio",3f,1f,16f); COMPRESS
                }
                "formula" -> {
                    fields("formula","a","b"); cost += 5
                    expression = o.str("formula").replace(" ","")
                    require(expression in setOf("in*a","in*a+other*b","tanh(in*a)","abs(in)"))
                    a = param("a",0f,-4f,4f); b = param("b",0f,-4f,4f); FORMULA
                }
                "reverb" -> {
                    fields("space","amount"); require("mix" !in o)
                    a = constant(when (o.str("space","room")) {
                        "room" -> 27f
                        "hall" -> 61f
                        "plate" -> 39f
                        else -> error("Unsupported room")
                    })
                    b = constant(0.64f); mix = param("amount",0.35f,0f,1f)
                    delayCount++; cost += 3; ROOM
                }
                "sonoraBass" -> {
                    require(original); fields("amount")
                    a = constant(95f); b = param("amount",0.45f,0f,1f); BASS
                }
                "sonoraPhase" -> {
                    require(original); fields("freq"); a = param("freq",800f,80f,5000f); PHASER
                }
                else -> error("Unsupported DSP block")
            }
            require(delayCount <= 1 && cost <= 16) { "DSP budget exceeded" }
            if ("id" in o) require(routes.put(o.id(),index+1) == null)
            Node(op,input,other,a,b,mix,expression)
        }
        return StudioModule(root.id(),root.name(),root.version(),about,controls,presets,source,Plan(nodes.toTypedArray(),source),author)
    }
}
