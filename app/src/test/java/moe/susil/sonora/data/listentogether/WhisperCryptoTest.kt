package moe.susil.sonora.data.listentogether

import java.util.UUID
import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Test

class WhisperCryptoTest {
    private val a = "a".repeat(16)
    private val b = "b".repeat(16)
    private val c = "c".repeat(16)
    private val alice = WhisperCrypto("ABC123", a)
    private val bob = WhisperCrypto("ABC123", b)
    private val carol = WhisperCrypto("ABC123", c)

    private fun install(third: Boolean) {
        val frame = buildJsonObject {
            put("epoch", (if (third) "1" else "0").repeat(32))
            putJsonObject("keys") {
                put(a, alice.publicKey)
                put(b, bob.publicKey)
                if (third) put(c, carol.publicKey)
            }
        }
        alice.install(frame)
        bob.install(frame)
        if (third) carol.install(frame)
        assertEquals(alice.roster.value!!.safetyCode, bob.roster.value!!.safetyCode)
    }

    private fun relay(kind: String, peer: String = "", generation: String = ""): JsonObject {
        val event = Whisper("", kind, text = "secret test", recipient = peer, clientId = UUID.randomUUID().toString())
        val sealedFrame = alice.seal(event, generation, alice.roster.value!!)
        assertFalse(sealedFrame.toString().contains("secret test"))
        return JsonObject(sealedFrame + mapOf("by" to JsonPrimitive(a), "id" to JsonPrimitive("msg")))
    }

    @Test fun authenticatedGroupAndLateJoin() {
        install(false)
        val old = alice.roster.value!!
        val frame = relay("message")
        assertNull(bob.open(JsonObject(frame + ("target" to JsonPrimitive("modified"))), ""))
        assertNull(bob.open(JsonObject(frame + ("body" to JsonPrimitive("A".repeat(80)))), ""))
        assertEquals("secret test", bob.open(frame, "")?.text)
        assertNull(bob.open(frame, ""))
        install(true)
        assertNotEquals(old.safetyCode, alice.roster.value!!.safetyCode)
        assertNull(carol.open(frame, "", history = true))
        assertEquals("secret test", bob.open(frame, "", history = true)?.text)
        assertEquals("secret test", carol.open(relay("message"), "")?.text)
        install(false)
        assertNull(carol.open(relay("message"), "", history = true))
    }

    @Test fun directOnlyForSenderAndPeer() {
        install(true)
        val frame = relay("direct", b, "session")
        assertEquals(setOf(a, b), frame.getValue("boxes").jsonObject.keys)
        assertNull(carol.open(frame, "session"))
        assertNull(bob.open(frame, "revoked"))
        assertEquals("secret test", bob.open(frame, "session")?.text)
        assertEquals("secret test", alice.open(frame, "session")?.text)
    }
}
