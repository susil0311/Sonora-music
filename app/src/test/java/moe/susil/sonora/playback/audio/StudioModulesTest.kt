package moe.susil.sonora.playback.audio

import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import java.security.MessageDigest

class StudioModulesTest {
    @Test fun requestedBypassWinsOverLastProcessedBlock() {
        fun status(state: StudioState) = SoundStudio.statusText(state, false, false, StudioRuntime.ACTIVE, true)
        val enabled = StudioState(enabled = true)
        assertEquals("Off", status(StudioState()))
        assertTrue(status(enabled.copy(comparing = true)).startsWith("Original"))
        assertTrue(status(enabled.copy(amount = 0f)).contains("zero intensity"))
        assertTrue(status(enabled).startsWith("Active"))
    }

    private val manifest = """{"id":"demo","version":"1.0","name":"Demo",
        "controls":[{"id":"volume","default":0.5}],
        "presets":[{"name":"Quiet","values":{"volume":0.25}}],
        "blocks":[{"id":"dry","type":"gain","level":"${'$'}volume"},
                  {"in":"song","type":"mix","with":"dry","level":0.5,"withLevel":0.5}]}"""

    private fun archive(vararg entries: Pair<String,String>): ByteArray {
        val bytes = ByteArrayOutputStream()
        ZipOutputStream(bytes).use { zip ->
            for ((name,data) in entries) {
                zip.putNextEntry(ZipEntry(name))
                zip.write(data.toByteArray())
                zip.closeEntry()
            }
        }
        return bytes.toByteArray()
    }

    @Test fun packageAndPresetRoundTrip() {
        val bytes = archive("sound.json" to manifest)
        val hash = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
        val module = StudioModules.compile(StudioModules.unpack(bytes,hash))
        val plan = StudioModules.compile(module.source,module.presets.getValue("Quiet")).plan
        val samples = FloatArray(2048) { 0.8f }
        val engine = StudioEngine()
        engine.configure(48000,2)
        engine.process(samples,samples.size,plan,1f,false,0f)
        assertEquals(0.5f,samples.last(),0.0001f)
        assertTrue(StudioModules.newer("1.10","1.9"))
        assertFalse(StudioModules.newer("2.0","2"))
    }

    @Test fun rejectsUntrustedArchives() {
        val good = "sound.json" to manifest
        for (bad in listOf("../logo.png","/logo.png","script.js","classes.dex","engine.so","dir/logo.jpg")) {
            assertThrows(Exception::class.java) { StudioModules.unpack(archive(good,bad to "x")) }
        }
        assertThrows(Exception::class.java) { StudioModules.unpack(archive(good),"0".repeat(64)) }
        assertThrows(Exception::class.java) { StudioModules.unpack(archive("sound.json" to "a".repeat(40000))) }
        assertThrows(Exception::class.java) { StudioModules.unpack(ByteArray(600001)) }
    }

    @Test fun rejectsUnsupportedGraphs() {
        val delay = """{"type":"delay"}"""
        for (blocks in listOf(
            "$delay,$delay", """{"type":"gain","level":1e999}""",
            """{"type":"gain","in":"later"}""", """{"type":"formula","formula":"fetch(url)"}""",
            """{"type":"gain","url":"x"}""", """{"type":"filter","shape":"unknown"}""",
            List(13) { """{"type":"gain"}""" }.joinToString(",")
        )) {
            assertThrows(Exception::class.java) {
                StudioModules.compile("""{"id":"demo","name":"Demo","version":"1","blocks":[$blocks]}""")
            }
        }
    }
    @Test fun retainsControlAndAuthorMetadata() {
        val source = manifest.replace("\"name\":\"Demo\"","\"name\":\"Demo\",\"author\":\"Sonora\"")
            .replace("\"default\":0.5","\"default\":0.5,\"label\":\"Volume level\",\"unit\":\"x\"")
        val module = StudioModules.compile(source)
        assertEquals("Sonora",module.author)
        assertEquals("Volume level",module.controls.single().label)
        assertEquals("x",module.controls.single().unit)
    }
}
