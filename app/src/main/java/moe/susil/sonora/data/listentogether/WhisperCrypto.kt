package moe.susil.sonora.data.listentogether

import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.*
import org.bouncycastle.crypto.hpke.HPKE

@Serializable
private data class WhisperContent(
    val text: String = "",
    val requestId: String = "",
    val title: String = "",
    val artist: String = "",
)

internal data class ChatDirectory(
    val epoch: String,
    val keys: Map<String, String>,
    val safetyCode: String,
)

// One in-memory identity per party membership. Every message has its own
// AES key. Authenticated RFC 9180 HPKE wraps that key once per recipient.
// Binding the ciphertext to every wrap prevents a recipient who knows the
// content key from rewriting another sender's message for other listeners.
internal class WhisperCrypto(private val code: String, private val me: String) {
    private fun hpke() = HPKE(HPKE.mode_auth, HPKE.kem_X25519_SHA256, HPKE.kdf_HKDF_SHA256, HPKE.aead_AES_GCM128)
    private val identity = hpke().generatePrivateKey()
    val publicKey = encode(hpke().serializePublicKey(identity.getPublic()))
    private val random = SecureRandom()
    private val directory = MutableStateFlow<ChatDirectory?>(null)
    val roster = directory.asStateFlow()
    private val seen = LinkedHashSet<String>()
    private val json = Json { ignoreUnknownKeys = true }

    private fun encode(bytes: ByteArray) = Base64.getEncoder().encodeToString(bytes)
    private fun decode(value: String) = Base64.getDecoder().decode(value)
    private fun hash(bytes: ByteArray) = MessageDigest.getInstance("SHA-256").digest(bytes)

    fun install(frame: JsonObject) {
        val epoch = frame.getValue("epoch").jsonPrimitive.content
        val keys = frame.getValue("keys").jsonObject.mapValues { it.value.jsonPrimitive.content }.toSortedMap()
        require(epoch.matches(Regex("[0-9a-f]{32}")) && keys[me] == publicKey && keys.size in 1..10)
        require(keys.values.toSet().size == keys.size)
        require(keys.all { (id, key) ->
            id.matches(Regex("[0-9a-f]{16}")) && decode(key).size == 32 && encode(decode(key)) == key
        })
        val description = "Sonora/Whispers/1/$code/" + keys.entries.joinToString("|") { "${it.key}:${it.value}" }
        val fingerprint = hash(description.toByteArray()).take(16).joinToString("") { "%02X".format(it) }
        directory.value = ChatDirectory(epoch, keys, fingerprint.chunked(4).joinToString(" "))
    }

    private fun header(w: Whisper, epoch: String, generation: String, recipients: Set<String>): ByteArray {
        val fields = listOf("Sonora/Whispers/1", code, epoch, generation, w.by, w.clientId,
            w.kind, w.target, w.recipient, w.trackId, w.burst.toString(), recipients.sorted().joinToString(","))
        return JsonArray(fields.map { JsonPrimitive(it) }).toString().toByteArray()
    }

    private fun aes(mode: Int, key: ByteArray, iv: ByteArray, aad: ByteArray, input: ByteArray): ByteArray {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(mode, SecretKeySpec(key, "AES"), GCMParameterSpec(128, iv))
        cipher.updateAAD(aad)
        return cipher.doFinal(input)
    }

    fun seal(event: Whisper, generation: String, audience: ChatDirectory): JsonObject {
        require(directory.value == audience)
        val direct = event.kind == "direct"
        val recipients = if (direct) setOf(me, event.recipient) else audience.keys.keys
        if (direct) require(recipients.size == 2 && generation.isNotBlank())
        val request = event.kind == "request"
        val content = if (request) WhisperContent("", event.trackId, event.title, event.artist)
            else WhisperContent(event.text)
        val meta = event.copy(by = me, trackId = if (request) "" else event.trackId)
        val aad = header(meta, audience.epoch, generation, recipients)
        val clear = json.encodeToString(WhisperContent.serializer(), content).toByteArray()
        require(clear.size <= 4400)
        val key = ByteArray(32).also(random::nextBytes)
        val iv = ByteArray(12).also(random::nextBytes)
        try {
            val body = iv + aes(Cipher.ENCRYPT_MODE, key, iv, aad, clear)
            val binding = hash(body)
            val boxes = buildJsonObject {
                for (id in recipients) {
                    val suite = hpke()
                    val peer = suite.deserializePublicKey(decode(audience.keys.getValue(id)))
                    val sender = suite.setupAuthS(peer, aad, identity)
                    put(id, encode(sender.getEncapsulation() + sender.seal(binding, key)))
                }
            }
            return buildJsonObject {
                put("type", if (direct) "direct" else "whisper")
                put("kind", meta.kind)
                put("clientId", meta.clientId)
                put("target", meta.target)
                put("trackId", meta.trackId)
                put("recipient", meta.recipient)
                put("burst", meta.burst)
                put("generation", generation)
                put("epoch", audience.epoch)
                put("body", encode(body))
                put("boxes", boxes)
            }
        } finally {
            key.fill(0)
            clear.fill(0)
        }
    }

    // Only the chat reader calls open. Never interpret a failed envelope as text.
    @Synchronized
    fun open(frame: JsonObject, generation: String, history: Boolean = false): Whisper? = runCatching {
        val audience = requireNotNull(directory.value)
        val w = json.decodeFromJsonElement(Whisper.serializer(), frame)
        val direct = w.kind == "direct"
        require(frame["type"]?.jsonPrimitive?.content == if (direct) "direct" else "whisper")
        val epoch = frame.getValue("epoch").jsonPrimitive.content
        val privateGeneration = frame["generation"]?.jsonPrimitive?.content.orEmpty()
        val boxes = frame.getValue("boxes").jsonObject
        if (direct) {
            require(!history && generation.isNotBlank() && generation == privateGeneration)
            require(boxes.keys == setOf(w.by, w.recipient) && boxes.size == 2)
        } else {
            require(privateGeneration.isEmpty())
            if (!history) require(boxes.keys == audience.keys.keys)
        }
        if (!history) require(epoch == audience.epoch)
        val aad = header(w, epoch, privateGeneration, boxes.keys)
        val body = decode(frame.getValue("body").jsonPrimitive.content)
        val box = decode(boxes.getValue(me).jsonPrimitive.content)
        require(box.size == 80 && body.size in 29..4500)
        val suite = hpke()
        val sender = suite.deserializePublicKey(decode(audience.keys.getValue(w.by)))
        val receiver = suite.setupAuthR(box.copyOfRange(0, 32), identity, aad, sender)
        val key = receiver.open(hash(body), box.copyOfRange(32, box.size))
        val clear = try {
            aes(Cipher.DECRYPT_MODE, key, body.copyOfRange(0, 12), aad, body.copyOfRange(12, body.size))
        } finally { key.fill(0) }
        val content = try {
            json.decodeFromString(WhisperContent.serializer(), clear.decodeToString())
        } finally { clear.fill(0) }
        when (w.kind) {
            "message", "direct", "lyric" -> require(content.text.isNotBlank() && content.text.codePointCount(0, content.text.length) <= 280)
            "reaction" -> require(content.text in setOf("❤️", "🔥", "😭", "🫶", "✨", "🎶", "😂"))
            "request" -> require(content.requestId.matches(Regex("[A-Za-z0-9_-]{11}")) &&
                content.title.isNotBlank() && content.title.length + content.artist.length <= 900)
            "typing", "delete" -> require(!history)
            else -> error("Unknown chat event")
        }
        val nonce = w.by + ":" + w.clientId
        if (!seen.add(nonce) && !history) return null
        if (seen.size > 2048) seen.remove(seen.first())
        if (w.kind == "request") w.copy(text = "", title = content.title, artist = content.artist,
            trackId = content.requestId, reactions = emptyMap())
        else w.copy(text = content.text, reactions = emptyMap())
    }.getOrNull()
}
