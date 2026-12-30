package moe.susil.sonora.ui.player

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.datastore.preferences.core.Preferences
import moe.susil.sonora.constants.AiProviderKey
import moe.susil.sonora.constants.DeeplApiKey
import moe.susil.sonora.constants.DeeplFormalityKey
import moe.susil.sonora.constants.LyricsRomanizeBelarusianKey
import moe.susil.sonora.constants.LyricsRomanizeBulgarianKey
import moe.susil.sonora.constants.LyricsRomanizeChineseKey
import moe.susil.sonora.constants.LyricsRomanizeHindiKey
import moe.susil.sonora.constants.LyricsRomanizeJapaneseKey
import moe.susil.sonora.constants.LyricsRomanizeKoreanKey
import moe.susil.sonora.constants.LyricsRomanizeKyrgyzKey
import moe.susil.sonora.constants.LyricsRomanizeMacedonianKey
import moe.susil.sonora.constants.LyricsRomanizePunjabiKey
import moe.susil.sonora.constants.LyricsRomanizeRussianKey
import moe.susil.sonora.constants.LyricsRomanizeSerbianKey
import moe.susil.sonora.constants.LyricsRomanizeUkrainianKey
import moe.susil.sonora.constants.OpenRouterApiKey
import moe.susil.sonora.constants.OpenRouterBaseUrlKey
import moe.susil.sonora.constants.OpenRouterModelKey
import moe.susil.sonora.constants.TranslateLanguageKey
import moe.susil.sonora.constants.TranslateLyricsKey
import moe.susil.sonora.constants.TranslateModeKey
import moe.susil.sonora.constants.TranslateSourceLanguageKey
import moe.susil.sonora.constants.YouTubeCaptionTranslationKey
import moe.susil.sonora.db.MusicDatabase
import moe.susil.sonora.lyrics.LyricsEntry
import moe.susil.sonora.lyrics.LyricsTranslationHelper
import moe.susil.sonora.lyrics.LyricsUtils
import moe.susil.sonora.lyrics.RubyToken
import moe.susil.sonora.lyrics.WordTimestamp
import moe.susil.sonora.lyrics.YouTubeCaptionTranslation
import moe.susil.sonora.utils.rememberPreference
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import timber.log.Timber

// fills the lines with their readings and translations the way the lyrics page shows them, the romanisation or ruby the settings ask for and the translation when it's on from the database or translated now, each line carries them in its own flows so whoever draws the lines just collects those, shared by the lyrics page and the player styles that perform the lyrics
@Composable
fun LyricsReadings(
    lines: List<LyricsEntry>,
    songId: String?,
    database: MusicDatabase,
    /** the stored row, for a translation saved with it */
    lyricsEntity: moe.susil.sonora.db.entities.LyricsEntity?,
) {
    val context = LocalContext.current
    // every language switch, in the order of RomanizeLanguageKeys; the list never changes, so reading them in a loop is safe
    val switches = RomanizeLanguageKeys.map { key -> rememberPreference(key, defaultValue = moe.susil.sonora.constants.defaultRomanize(key)).value }
    val (readingScript) = rememberPreference(moe.susil.sonora.constants.LyricsReadingScriptKey, defaultValue = moe.susil.sonora.constants.defaultReadingScript())

    LaunchedEffect(lines, switches, readingScript) {
        val allowed = RomanizeLanguageKeys.zip(switches).toMap()
        readSong(lines, allowed = { allowed[it] != false }, hangul = readingScript == "hangul") { index, reading ->
            val entry = lines[index]
            // the pieces first, so whoever sees the reading land finds its timing already there
            entry.romanizedWordsFlow.value = reading?.words
            entry.rubyFlow.value = reading?.ruby
            entry.romanizedTextFlow.value = reading?.text
        }
    }

    // translations, one effect owns them and whenever the lyrics, the toggle or any translation setting changes it shows the stored translation if one matches and otherwise translates, before it translated inside a collector that had captured the language when the screen opened so switching language kept translating into the old one
    val (translateLanguage) = rememberPreference(TranslateLanguageKey, defaultValue = moe.susil.sonora.constants.defaultTranslateLanguage())
    val (translateSourceLanguage) = rememberPreference(TranslateSourceLanguageKey, defaultValue = "auto")
    val (translateMode) = rememberPreference(TranslateModeKey, defaultValue = "line")
    val (translateSessionWide) = rememberPreference(TranslateLyricsKey, defaultValue = false)
    val translationOn by LyricsTranslationHelper.translationOn.collectAsState()

    val (aiProvider) = rememberPreference(AiProviderKey, defaultValue = "OpenRouter")
    val (openRouterKey) = rememberPreference(OpenRouterApiKey, defaultValue = "")
    val (openRouterBaseUrl) = rememberPreference(
        OpenRouterBaseUrlKey,
        defaultValue = "https://openrouter.ai/api/v1",
    )
    val (openRouterModel) = rememberPreference(OpenRouterModelKey, defaultValue = "")
    val (deeplKey) = rememberPreference(DeeplApiKey, defaultValue = "")
    val (deeplFormality) = rememberPreference(DeeplFormalityKey, defaultValue = "default")
    val (translateInstructions) = rememberPreference(moe.susil.sonora.constants.TranslateInstructionsKey, defaultValue = "")
    val (youtubeTranslations) = rememberPreference(YouTubeCaptionTranslationKey, defaultValue = true)
    val playerConnection = moe.susil.sonora.LocalPlayerConnection.current

    LaunchedEffect(songId, translateSessionWide) {
        LyricsTranslationHelper.onSongChanged(songId, translateSessionWide)
    }

    // read and not keyed, saving a translation writes this row and restarting on that write would cancel the translation that just finished
    val latestLyricsEntity by androidx.compose.runtime.rememberUpdatedState(lyricsEntity)

    LaunchedEffect(
        lines, translationOn, translateLanguage, translateSourceLanguage, translateMode,
        aiProvider, openRouterKey, deeplKey, youtubeTranslations, openRouterModel, openRouterBaseUrl, translateInstructions,
    ) {
        if (lines.isEmpty()) return@LaunchedEffect
        if (!translationOn) {
            lines.forEach { it.translatedTextFlow.value = null }
            return@LaunchedEffect
        }
        val target = translateLanguage.ifBlank { moe.susil.sonora.constants.defaultTranslateLanguage() }

        // a translation someone uploaded to the video beats any machine one, so it's tried first
        val metadata = playerConnection?.mediaMetadata?.value?.takeIf { it.id == songId }
        if (youtubeTranslations && metadata != null &&
            LyricsTranslationHelper.translateWithYouTubeCaptions(
                lyrics = lines,
                request = YouTubeCaptionTranslation.Request(
                    songId = metadata.id,
                    title = metadata.title,
                    artist = metadata.artists.joinToString { it.name },
                    isVideo = metadata.isVideoSong,
                    lines = lines,
                    targetLanguage = target,
                    matchAudio = { videoId -> playerConnection?.service?.matchSongToVideo(metadata.id, videoId) },
                ),
                lyricsEntity = latestLyricsEntity,
                mode = translateMode,
                database = database,
            )
        ) return@LaunchedEffect
        if (LyricsTranslationHelper.loadTranslationsFromDatabase(
                lyrics = lines,
                lyricsEntity = latestLyricsEntity,
                targetLanguage = if (hasAiKeyFor(aiProvider, openRouterKey, deeplKey)) {
                    target
                } else {
                    LyricsTranslationHelper.languageTag(translateSourceLanguage, target)
                },
                mode = translateMode,
            )
        ) return@LaunchedEffect

        // google translate needs no account so its used whenever the chosen ai provider has no key, this used to check for any key so deepl picked with only an openrouter key saved went to deepl and failed
        if (!hasAiKeyFor(aiProvider, openRouterKey, deeplKey)) {
            LyricsTranslationHelper.translateWithGoogle(
                lyrics = lines,
                targetLanguage = target,
                mode = translateMode,
                sourceLanguage = translateSourceLanguage,
                scope = this,
                songId = songId.orEmpty(),
                database = database,
            )
        } else {
            LyricsTranslationHelper.translateLyrics(
                lyrics = lines,
                targetLanguage = target,
                apiKey = openRouterKey,
                baseUrl = openRouterBaseUrl,
                model = openRouterModel,
                mode = translateMode,
                scope = this,
                context = context,
                provider = aiProvider,
                deeplApiKey = deeplKey,
                deeplFormality = deeplFormality,
                songId = songId.orEmpty(),
                database = database,
                extraInstructions = translateInstructions,
            )
        }
    }

    LaunchedEffect(lines) {
        LyricsTranslationHelper.clearTranslationsTrigger.collect {
            lines.forEach { it.translatedTextFlow.value = null }
        }
    }
}

// one line's romanisation: the whole line read out, its timed pieces when the line has timing, and the ruby over japanese and chinese words
class LineReading(val text: String?, val words: List<WordTimestamp>?, val ruby: List<RubyToken>?)

// the switch for the language a song is sung in, or null when it's in nothing mochy can romanise
fun romanizeSwitchFor(lines: List<LyricsEntry>): Preferences.Key<Boolean>? {
    val body = lines.joinToString(" ") { it.text }
    return switchFor(body, LyricsUtils.romanizableScript(body))
}

private fun switchFor(body: String, script: LyricsUtils.Script): Preferences.Key<Boolean>? = when (script) {
    LyricsUtils.Script.KANA -> LyricsRomanizeJapaneseKey
    LyricsUtils.Script.HANGUL -> LyricsRomanizeKoreanKey
    LyricsUtils.Script.HAN -> LyricsRomanizeChineseKey
    LyricsUtils.Script.DEVANAGARI -> LyricsRomanizeHindiKey
    // the cyrillic languages share one alphabet, so the words tell them apart
    LyricsUtils.Script.CYRILLIC -> when {
        LyricsUtils.isUkrainian(body) -> LyricsRomanizeUkrainianKey
        LyricsUtils.isSerbian(body) -> LyricsRomanizeSerbianKey
        LyricsUtils.isBelarusian(body) -> LyricsRomanizeBelarusianKey
        LyricsUtils.isKyrgyz(body) -> LyricsRomanizeKyrgyzKey
        LyricsUtils.isMacedonian(body) -> LyricsRomanizeMacedonianKey
        LyricsUtils.isBulgarian(body) -> LyricsRomanizeBulgarianKey
        else -> LyricsRomanizeRussianKey
    }
    else -> null
}

// every line's reading in one pass off the main thread, each handed to onLine as it's done; a language that isn't allowed gets null for every line
suspend fun readSong(
    lines: List<LyricsEntry>,
    allowed: (Preferences.Key<Boolean>) -> Boolean,
    // japanese and chinese readings in hangul instead of romaji and pinyin
    hangul: Boolean = false,
    onLine: (index: Int, reading: LineReading?) -> Unit,
) = withContext(Dispatchers.Default) {
    // the whole song decides the language: a kanji line alone looks chinese, and an english verse alone looks like nothing
    val body = lines.joinToString(" ") { it.text }
    val script = LyricsUtils.romanizableScript(body)
    val switch = switchFor(body, script)
    if (switch == null || !allowed(switch)) {
        lines.indices.forEach { onLine(it, null) }
        return@withContext
    }
    val punjabi = LyricsUtils.isPunjabi(body) && allowed(LyricsRomanizePunjabiKey)

    suspend fun romanizeOne(text: String): String? = when {
        punjabi -> LyricsUtils.romanizePunjabi(text)
        script == LyricsUtils.Script.KANA -> LyricsUtils.romanizeJapanese(text)
        script == LyricsUtils.Script.HANGUL -> LyricsUtils.romanizeKorean(text)
        script == LyricsUtils.Script.HAN -> LyricsUtils.romanizeChinese(text)
        script == LyricsUtils.Script.DEVANAGARI -> LyricsUtils.romanizeHindi(text)
        script == LyricsUtils.Script.CYRILLIC -> LyricsUtils.romanizeCyrillic(text)
        else -> null
    }

    suspend fun readLine(entry: LyricsEntry): LineReading {
        // japanese and chinese get ruby over each word like furigana; alphabets only get a line underneath
        val ruby = LyricsUtils.rubyFor(entry.text, script, spoken = hangul)?.let { tokens ->
            if (hangul) tokens.map { it.copy(text = moe.susil.sonora.lyrics.HangulReading.convert(it.text, script)) } else tokens
        }
        // the whole line's reading too, ruby or not: it's what the line says when the romanisation is shown as the line itself
        val romanized = if (ruby != null) LyricsUtils.readingLine(entry.text, ruby) else romanizeOne(entry.text)
        val reading = romanized?.takeIf { it.isNotBlank() && it != entry.text }
        val pieces = entry.syllables ?: entry.words
        val words = if (reading != null && !pieces.isNullOrEmpty()) {
            LyricsUtils.romanizedWords(entry.text, pieces, ruby) { romanizeOne(it) }
        } else {
            null
        }
        return LineReading(reading, words, ruby)
    }

    // one line after another, never a coroutine each: sixty kuromoji runs at once stalled the player opening a japanese song
    var outOfMemory = false
    lines.forEachIndexed { index, entry ->
        if (entry.text.isBlank() || outOfMemory) {
            onLine(index, null)
            return@forEachIndexed
        }
        // a line the reader trips over just goes without its reading, it used to take the whole app down mid-song
        val reading = try {
            readLine(entry)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Timber.w(e, "No reading for a lyric line")
            null
        } catch (e: OutOfMemoryError) {
            // the japanese dictionary alone is tens of megabytes; a phone short on memory skips the readings rather than crashing
            Timber.w(e, "Out of memory reading lyrics")
            outOfMemory = true
            null
        }
        onLine(index, reading)
    }
}

// google translate is used when this is false, so Google itself and a preset still missing its key both land there
internal fun hasAiKeyFor(provider: String, openRouterKey: String, deeplKey: String): Boolean =
    moe.susil.sonora.api.TranslationProviders.hasKeyFor(provider, openRouterKey, deeplKey)

// every language the readings can be switched off for; the style page's one switch sets them all
val RomanizeLanguageKeys = listOf(
    LyricsRomanizeJapaneseKey,
    LyricsRomanizeKoreanKey,
    LyricsRomanizeChineseKey,
    LyricsRomanizeRussianKey,
    LyricsRomanizeUkrainianKey,
    LyricsRomanizeSerbianKey,
    LyricsRomanizeBulgarianKey,
    LyricsRomanizeBelarusianKey,
    LyricsRomanizeKyrgyzKey,
    LyricsRomanizeMacedonianKey,
    LyricsRomanizeHindiKey,
    LyricsRomanizePunjabiKey,
)

// a line as the settings want it drawn: the original with its readings, or the romanisation as the line with the original underneath
@androidx.compose.runtime.Immutable
class ShownLyric(
    val entry: LyricsEntry,
    val subLine: String?,
    val ruby: List<moe.susil.sonora.lyrics.RubyToken>?,
    val translation: String?,
)

// what to draw for [entry] right now; the same on the lyrics page, the card, the video mode and a share, so they all agree
@Composable
fun rememberShownLyric(entry: LyricsEntry): ShownLyric {
    val (asMain) = rememberPreference(moe.susil.sonora.constants.LyricsRomanizeAsMainKey, defaultValue = false)
    return rememberShownLyric(entry, asMain)
}

// hoisted overload for list screens so each visible lyric row doesn't attach its own preference collector
@Composable
fun rememberShownLyric(entry: LyricsEntry, asMain: Boolean): ShownLyric {
    val romanized by entry.romanizedTextFlow.collectAsState()
    val romanizedWords by entry.romanizedWordsFlow.collectAsState()
    val ruby by entry.rubyFlow.collectAsState()
    val translated by entry.translatedTextFlow.collectAsState()
    val translation = translated?.takeIf { it.isNotBlank() }
    return remember(entry, asMain, romanized, romanizedWords, ruby, translation) {
        val reading = romanized?.takeIf { it.isNotBlank() }
        if (asMain && reading != null) {
            // the romanised pieces carry the timing, so the line sings letter by letter the same way; without them it rises whole
            ShownLyric(entry.copy(text = reading, words = romanizedWords, syllables = null), subLine = entry.text, ruby = null, translation = translation)
        } else {
            // ruby carries the reading over the words, so a line under it would only say it twice
            ShownLyric(entry, subLine = if (ruby.isNullOrEmpty()) reading else null, ruby = ruby, translation = translation)
        }
    }
}
