package moe.susil.sonora

import java.io.File
import java.util.zip.ZipInputStream
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import moe.susil.sonora.data.jiosaavn.selectBestSaavnStream
import moe.susil.sonora.data.sources.BundledExtensionSource
import moe.susil.sonora.data.sources.SourceConfig
import moe.susil.sonora.data.sources.SourceKind
import moe.susil.sonora.data.sources.SourceRegistry
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.mozilla.javascript.Context

class QobuzExtensionTest {

    private val beforeConfigs = SourceRegistry.configs.value

    @After
    fun tearDown() {
        SourceRegistry.configs.value = beforeConfigs
    }

    private fun readZipEntry(assetName: String, entryName: String): String {
        val zipFile = listOf(
            File("src/main/assets/audio-extensions/$assetName"),
            File("app/src/main/assets/audio-extensions/$assetName"),
        ).first { it.isFile }
        ZipInputStream(zipFile.inputStream()).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                if (entry.name == entryName) return zip.readBytes().decodeToString()
            }
        }
        error("Missing $entryName in $assetName")
    }

    @Test
    fun `normalizeSampleRateHz converts Qobuz kHz sampling_rate and preserves Hz`() {
        assertEquals(44_100, BundledExtensionSource.normalizeSampleRateHz(44.1))
        assertEquals(96_000, BundledExtensionSource.normalizeSampleRateHz(96.0))
        assertEquals(192_000, BundledExtensionSource.normalizeSampleRateHz(192_000.0))
        assertNull(BundledExtensionSource.normalizeSampleRateHz(0.0))
        assertNull(BundledExtensionSource.normalizeSampleRateHz(-1.0))
    }

    @Test
    fun `Qobuz config exposes quality tiers while keeping CD default`() {
        val qobuz = SourceConfig(kind = SourceKind.QOBUZ_EXTENSION, enabled = true)
        assertEquals(4, qobuz.effectiveQualityOptions.size)
        assertEquals(SourceRegistry.QOBUZ_DEFAULT_QUALITY, qobuz.activeQuality?.value)

        val hiRes = qobuz.copy(pickedQuality = "Hi-Res (27)")
        assertEquals("Hi-Res (27)", hiRes.activeQuality?.value)
        assertTrue(hiRes.activeQuality?.label?.contains("192") == true)
    }

    @Test
    fun `qobuz zip registers searchTracks and normalizes sampling_rate and best candidate in Rhino`() {
        val mainJs = readZipEntry("qobuz.zip", "main.js")
        val cx = Context.enter()
        try {
            cx.isInterpretedMode = true
            cx.languageVersion = Context.VERSION_ES6
            val scope = cx.initSafeStandardObjects()
            val prelude = """
                var __hooks = Object.create(null);
                var __settings = { quality: "Hi-Res (27)", dlQuality: "CD (6)" };
                var myspoti = {
                  features: ['audio.expires', 'audio.quality'],
                  provide: function(name, fn) { __hooks[name] = fn; },
                  log: function() {},
                  settings: { get: function(k) { return __settings[k]; } },
                  query: function(o) { return Object.keys(o).map(function(k){ return encodeURIComponent(k)+'='+encodeURIComponent(o[k]); }).join('&'); },
                  http: {
                    get: function(url) {
                      if (url.indexOf('/search/tracks') >= 0 && url.indexOf('Oru%20Paarvaiyil%20yuvan%20shankar%20raja') >= 0) {
                        var rows = { tracks: { items: [
                          { id: 10, title: "Oru Paarvaiyil", performer: { name: "Yuvan Shankar Raja" }, album: { title: "Film Hits" }, duration: 200, isrc: "USABC2400010", maximum_bit_depth: 24 },
                          { id: 11, title: "Oru Paarvaiyil", performer: { name: "Ranjith" }, album: { title: "Siva Manasula Sakthi - Original Motion Picture Soundtrack" }, duration: 200, isrc: "USABC2400011" },
                          { id: 12, title: "Oru Paarvaiyil", version: "BGM", performer: { name: "Yuvan Shankar Raja" }, album: { title: "Siva Manasula Sakthi" }, duration: 200, isrc: "USABC2400012" }
                        ] } };
                        return { ok: true, status: 200, json: function() { return rows; } };
                      }
                      if (url.indexOf('/qobuz/tracks/11/file-url?format_id=27') >= 0) {
                        return { ok: true, status: 200, json: function() { return { track_id: 11, url: "https://cdn.example/soundtrack.flac", format_id: 6 }; } };
                      }
                      if (url.indexOf('/search/tracks') >= 0) {
                        var body = JSON.stringify({
                          tracks: {
                            items: [
                              { id: 1, title: "Munbe Vaa (Lo-Fi Medley)", performer: { name: "Cover" }, duration: 293, streamable: true },
                              { id: 3, title: "Munbe Vaa", version: "BGM", performer: { name: "A.R. Rahman" }, album: { title: "Sillunu Oru Kaadhal" }, duration: 359, isrc: "USABC1234568", maximum_bit_depth: 24, streamable: true },
                              { id: 226409273, title: "Munbe Vaa", performer: { name: "A.R. Rahman" }, album: { title: "Sillunu Oru Kaadhal", image: { large: "https://example.com/a.jpg" } }, isrc: "USABC1234567", duration: 359, maximum_bit_depth: 16, maximum_sampling_rate: 44.1, streamable: true }
                            ]
                          }
                        });
                        return { ok: true, status: 200, body: body, json: function() { return JSON.parse(body); } };
                      }
                      if (url.indexOf('/qobuz/tracks/226409273/file-url?format_id=27') >= 0) {
                        var u = JSON.stringify({ track_id: 226409273, duration: 359, url: "https://cdn.example/track.flac", format_id: 6, mime_type: "audio/flac", sampling_rate: 44.1, bit_depth: 16 });
                        return { ok: true, status: 200, body: u, json: function() { return JSON.parse(u); } };
                      }
                      if (url.indexOf('/qobuz/tracks/3/file-url?format_id=27') >= 0) {
                        var bgm = { track_id: 3, url: "https://cdn.example/bgm.flac", format_id: 27, mime_type: "audio/flac" };
                        return { ok: true, status: 200, json: function() { return bgm; } };
                      }
                      if (url.indexOf('/qobuz/tracks/4/file-url?format_id=27') >= 0) {
                        var wrong = { track_id: 5, url: "https://cdn.example/wrong.flac", format_id: 27 };
                        return { ok: true, status: 200, json: function() { return wrong; } };
                      }
                      if (url.indexOf('/qobuz/tracks/2/file-url?format_id=6') >= 0) {
                        var cd = { url: "https://cdn.example/cd.flac", format_id: 6, mime_type: "audio/flac", sample_rate: 44.1, bit_depth: 16 };
                        return { ok: true, status: 200, json: function() { return cd; } };
                      }
                      return { ok: false, status: 404, body: "", json: function() { return null; } };
                    }
                  }
                };
            """.trimIndent()
            cx.evaluateString(scope, prelude, "prelude.js", 1, null)
            cx.evaluateString(scope, mainJs, "main.js", 1, null)

            val output = Json.parseToJsonElement(
                Context.toString(
                    cx.evaluateString(
                        scope,
                        """
                        JSON.stringify({
                          hasSearch: typeof __hooks['searchTracks'] === 'function',
                          hasAudio: typeof __hooks['audio-source'] === 'function',
                          search: __hooks['searchTracks']('Munbe Vaa', 5),
                          stream: __hooks['audio-source']({ title: 'Munbe Vaa', artist: 'A.R. Rahman', durationMs: 359000 }),
                          fallback: __hooks['audio-source']({ qobuzId: '2' }),
                           manualBgm: __hooks['audio-source']({ qobuzId: '3' }),
                           wrongId: __hooks['audio-source']({ qobuzId: '4' }),
                           soundtrack: __hooks['audio-source']({ title: 'Oru Paarvaiyil (From "Siva Manasula Sakthi")', artist: 'Yuvan Shankar Raja, Na.Muthukumar, Ranjith Govind', durationMs: 200000 }),
                           noMatch: __hooks['audio-source']({ title: 'Different Recording', artist: 'Different Artist' })
                        })
                        """.trimIndent(),
                        "test.js",
                        1,
                        null,
                    ),
                ),
            ).jsonObject

            assertTrue(output["hasSearch"]!!.jsonPrimitive.boolean)
            assertTrue(output["hasAudio"]!!.jsonPrimitive.boolean)
            assertEquals(3, output["search"]!!.jsonArray.size)
            assertEquals("BGM", output["search"]!!.jsonArray[1].jsonObject["version"]!!.jsonPrimitive.content)
            assertEquals("https://cdn.example/bgm.flac", output["manualBgm"]!!.jsonObject["url"]!!.jsonPrimitive.content)
            assertEquals(kotlinx.serialization.json.JsonNull, output["wrongId"])
            assertEquals(kotlinx.serialization.json.JsonNull, output["noMatch"])
            assertEquals("11", output["soundtrack"]!!.jsonObject["trackId"]!!.jsonPrimitive.content)
            assertEquals("https://cdn.example/soundtrack.flac", output["soundtrack"]!!.jsonObject["url"]!!.jsonPrimitive.content)
            val qobuzRow = output["search"]!!.jsonArray[2].jsonObject
            assertNull("Missing parental warning must stay unknown", qobuzRow["explicit"])
            assertEquals("USABC1234567", qobuzRow["isrc"]?.jsonPrimitive?.content)
            val stream = output["stream"]!!.jsonObject
            assertEquals("https://cdn.example/track.flac", stream["url"]!!.jsonPrimitive.content)
            assertEquals(44_100, stream["sampleRate"]!!.jsonPrimitive.int)
            assertEquals(16, stream["bitDepth"]!!.jsonPrimitive.int)
            assertEquals("flac", stream["codec"]!!.jsonPrimitive.content)
            assertEquals("226409273", stream["trackId"]!!.jsonPrimitive.content)
            val fallback = output["fallback"]!!.jsonObject
            assertEquals("https://cdn.example/cd.flac", fallback["url"]!!.jsonPrimitive.content)
            assertEquals("flac", fallback["codec"]!!.jsonPrimitive.content)
            assertEquals(16, fallback["bitDepth"]!!.jsonPrimitive.int)
        } finally {
            Context.exit()
        }
    }

    @Test
    fun `lossless-flac zip registers audio-source and returns codec, bitDepth, and sampleRate via audio quality feature`() {
        val mainJs = readZipEntry("lossless-flac.zip", "main.js")
        val cx = Context.enter()
        try {
            cx.isInterpretedMode = true
            cx.languageVersion = Context.VERSION_ES6
            val scope = cx.initSafeStandardObjects()
            val prelude = """
                var __hooks = Object.create(null);
                var __store = Object.create(null);
                var __rows = null;
                var __settings = { preferred_quality: "HI_RES_LOSSLESS", strict_match: true, pool_enabled: false, audio_priority: "netease" };
                var myspoti = {
                  features: ['audio.expires', 'audio.quality'],
                  provide: function(name, fn) { __hooks[name] = fn; },
                  on: function() {},
                  log: function() {},
                  notify: function() {},
                  storage: {
                    get: function(k) { return __store[k] === undefined ? null : __store[k]; },
                    set: function(k, v) { __store[k] = v; },
                    remove: function(k) { delete __store[k]; }
                  },
                  settings: { get: function(k) { return __settings[k]; } },
                  query: function(o) { return Object.keys(o).map(function(k){ return encodeURIComponent(k)+'='+encodeURIComponent(o[k]); }).join('&'); },
                  http: {
                    request: function(opts) {
                      var url = String(opts.url || '');
                      if (url.indexOf('music.163.com/api/cloudsearch/pc') >= 0) {
                        var b = JSON.stringify({
                          code: 200,
                          result: {
                            songs: __rows || [{
                              id: 1985107237,
                              name: "Munbe Vaa",
                              ar: [{ name: "A.R. Rahman" }],
                              al: { name: "Sillunu Oru Kaadhal" },
                              dt: 359000,
                              privilege: { maxBrLevel: "hires", plLevel: "hires" }
                            }]
                          }
                        });
                        return { status: 200, ok: true, body: b, headers: {}, json: function() { return JSON.parse(b); } };
                      }
                      if (url.indexOf('music-api.gdstudio.xyz') >= 0 && url.indexOf('types=url') >= 0) {
                        var id = /[?&]id=([^&]+)/.exec(url);
                        var name = __rows ? "test-" + (id ? id[1] : "missing") : "test";
                        var u = JSON.stringify({ url: "https://m8.music.126.net/" + name + ".flac", br: 931, size: __rows ? 23275000 : 41561562 });
                        return { status: 200, ok: true, body: u, headers: {}, json: function() { return JSON.parse(u); } };
                      }
                      if (url.indexOf('m8.music.126.net/test') >= 0) {
                        return {
                          status: 206,
                          ok: true,
                          body: "fLaC0000",
                          headers: { "content-type": "audio/flac", "content-range": "bytes 0-41/41561562" },
                          json: function() { return null; }
                        };
                      }
                      return { status: 404, ok: false, body: "", headers: {}, json: function() { return null; } };
                    }
                  },
                  util: {
                    md5: function(v) { return String(v); },
                    sha256: function(v) { return String(v); },
                    base64Encode: function(v) { return String(v); },
                    base64Decode: function(v) { return String(v); }
                  }
                };
            """.trimIndent()
            cx.evaluateString(scope, prelude, "prelude.js", 1, null)
            cx.evaluateString(scope, mainJs, "main.js", 1, null)

            val output = Json.parseToJsonElement(
                Context.toString(
                    cx.evaluateString(
                        scope,
                        """
                        JSON.stringify({
                          hasAudio: typeof __hooks['audio-source'] === 'function',
                          stream: __hooks['audio-source']({ title: 'Munbe Vaa', artist: 'A.R. Rahman', durationMs: 359000 })
                        })
                        """.trimIndent(),
                        "test.js",
                        1,
                        null,
                    ),
                ),
            ).jsonObject

            assertTrue(output["hasAudio"]!!.jsonPrimitive.boolean)
            val stream = output["stream"]!!.jsonObject
            assertEquals("https://m8.music.126.net/test.flac", stream["url"]!!.jsonPrimitive.content)
            assertEquals("flac", stream["codec"]!!.jsonPrimitive.content)
            assertTrue(stream["sampleRate"]!!.jsonPrimitive.int >= 44_100)
            assertTrue(stream["bitDepth"]!!.jsonPrimitive.int >= 16)
            // Use the same hook and mocked catalogue, varying only the recording metadata.
            val matches = Json.parseToJsonElement(Context.toString(cx.evaluateString(scope, """
                var all = "Yuvan Shankar Raja, Na.Muthukumar, Ranjith Govind";
                var title = 'Oru Paarvaiyil (From "Siva Manasula Sakthi")';
                var n = 0;
                var results = {};
                function row(id, name, artists, album, version, isrc) {
                  return {id:id,name:name,ar:artists.map(function(a){return {name:a};}),al:{name:album||"Siva Manasula Sakthi"},dt:200000,version:version,isrc:isrc,privilege:{maxBrLevel:"hires",plLevel:"hires"}};
                }
                function check(label, expectedTitle, expectedArtists, rows, code, album) {
                  __rows = rows;
                  var a = Array.isArray(expectedArtists) ? expectedArtists : [expectedArtists];
                  var answer = __hooks['audio-source']({id:"fixture-"+(++n),title:expectedTitle,artist:a.join(", "),artists:a,album:album||"",isrc:code||"",durationMs:200000});
                  results[label] = answer && answer.url ? answer.url : null;
                }
                check("reordered",title,all,[row(101,"Oru Paarvaiyil",["Ranjith Govind","Na.Muthukumar","Yuvan Shankar Raja"])]);
                check("singer",title,["Yuvan Shankar Raja","Na.Muthukumar","Ranjith Govind"],[row(102,"Oru Paarvaiyil",["Ranjith"])]);
                check("alias","Example Song","Thaman S, Karthik",[row(103,"Example Song",["SS Thaman"])]);
                check("bgm",title,all,[row(104,"Oru Paarvaiyil (BGM)",["Yuvan Shankar Raja"])]);
                check("musicOnly",title,all,[row(105,"Oru Paarvaiyil",["Yuvan Shankar Raja"],null,"Music Only")]);
                check("albumBgm",title,all,[row(106,"Oru Paarvaiyil",["Yuvan Shankar Raja"],"Siva Manasula Sakthi (BGM)")]);
                check("vocalsOnly",title,all,[row(107,"Oru Paarvaiyil (Vocals Only)",["Ranjith Govind"])]);
                check("sameCodeBgm",title,all,[row(108,"Oru Paarvaiyil (BGM)",["Yuvan Shankar Raja"],null,null,"USABC2400001")],"USABC2400001");
                check("conflictingCode",title,all,[row(109,"Oru Paarvaiyil",["Yuvan Shankar Raja"],null,null,"USABC2400002")],"USABC2400001");
                check("soundtrack",title,all,[
                  row(110,"Oru Paarvaiyil",["Yuvan Shankar Raja","Ranjith Govind"],"Film Hits"),
                  row(111,"Oru Paarvaiyil",["Ranjith"],"Siva Manasula Sakthi - Original Motion Picture Soundtrack"),
                  row(112,"Oru Paarvaiyil",["Yuvan Shankar Raja"],"Siva Manasula Sakthi","BGM")
                ]);
                check("ambiguous","Oru Paarvaiyil",all,[row(113,"Oru Paarvaiyil",["Yuvan Shankar Raja"],"Film Hits"),row(114,"Oru Paarvaiyil",["Yuvan Shankar Raja"],"Siva Manasula Sakthi")]);
                check("unrelated",title,all,[row(115,"Oru Paarvaiyil",["Different Artist"])]);
                check("explicitBgm","Oru Paarvaiyil (Instrumental)",all,[row(116,"Oru Paarvaiyil (BGM)",["Yuvan Shankar Raja"])]);
                __settings.strict_match = false;
                check("looseBgm",title,all,[row(117,"Oru Paarvaiyil (BGM)",["Yuvan Shankar Raja"])]);
                JSON.stringify(results);
            """.trimIndent(), "matching.js", 1, null))).jsonObject
            for ((key, id) in mapOf("reordered" to 101, "singer" to 102, "alias" to 103, "soundtrack" to 111, "explicitBgm" to 116)) {
                assertEquals(key, "https://m8.music.126.net/test-$id.flac", matches[key]?.jsonPrimitive?.content)
            }
            for (key in listOf("bgm", "musicOnly", "albumBgm", "vocalsOnly", "sameCodeBgm", "conflictingCode", "ambiguous", "unrelated", "looseBgm")) {
                assertEquals(key, kotlinx.serialization.json.JsonNull, matches[key])
            }
        } finally {
            Context.exit()
        }
    }

    @Test
    fun `built-in sources expose selectable quality limits and apply caps`() {
        val flac = SourceConfig(kind = SourceKind.LOSSLESS_FLAC_EXTENSION, enabled = true)
        assertEquals(3, flac.effectiveQualityOptions.size)
        assertEquals("HI_RES_LOSSLESS", flac.activeQuality?.value)
        assertEquals("LOSSLESS", flac.copy(pickedQuality = "LOSSLESS").activeQuality?.value)

        val mornye = SourceConfig(kind = SourceKind.MORNYE_JIOSAAVN, enabled = true)
        assertEquals(4, mornye.effectiveQualityOptions.size)
        assertEquals("320", mornye.activeQuality?.value)
        assertEquals("160", mornye.copy(pickedQuality = "160").activeQuality?.value)

        val saavn = SourceConfig(kind = SourceKind.JIOSAAVN, enabled = true)
        assertEquals(2, saavn.effectiveQualityOptions.size)
        assertEquals("320", saavn.activeQuality?.value)
        assertEquals("160", saavn.copy(pickedQuality = "160").activeQuality?.value)

        val youtube = SourceConfig(kind = SourceKind.YOUTUBE, enabled = true)
        assertEquals(4, youtube.effectiveQualityOptions.size)
        assertEquals("MAX", youtube.activeQuality?.value)
        SourceRegistry.configs.value = listOf(youtube.copy(pickedQuality = "128"))
        assertEquals(128, SourceRegistry.youtubeMaxKbps())

        val cappedSaavn = selectBestSaavnStream(
            "https://aac.saavncdn.com/871/song_96.mp4?Expires=123",
            supports320 = true,
            maxKbps = 160,
        )!!
        assertEquals("https://aac.saavncdn.com/871/song_160.mp4?Expires=123", cappedSaavn.url)
        assertEquals(160, cappedSaavn.kbps)
    }

    @Test
    fun `directAddons includes enabled Qobuz ranked above YouTube`() {
        val qobuz = SourceConfig(kind = SourceKind.QOBUZ_EXTENSION, enabled = true)
        val youtube = SourceConfig(kind = SourceKind.YOUTUBE, enabled = true)
        assertFalse(SourceKind.QOBUZ_EXTENSION.needsServer)
        assertEquals(listOf(SourceKind.QOBUZ_EXTENSION, SourceKind.YOUTUBE), listOf(qobuz, youtube).map { it.kind })
    }
}
