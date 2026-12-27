package moe.susil.sonora.ui.personality

import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf

enum class Voice { CLASSIC, PLAYFUL, MEME, FLIRTY }

// A null voice preserves the host's localized resources, including desktop.
val LocalVoice = compositionLocalOf<Voice?> { null }

/** Only editorial lines belong here. Keep permissions, transactions and errors literal. */
enum class VoiceLine(
    private val classic: String,
    private val playful: String,
    meme: String,
    private val flirty: String,
    alternateMeme: String? = null,
    private val classicVariants: List<String> = emptyList(),
    private val playfulVariants: List<String> = emptyList(),
    private val memeVariants: List<String> = emptyList(),
    private val flirtyVariants: List<String> = emptyList(),
) {
    SUPPORT_REMINDER_TITLE(
        "Enjoying Sonora?",
        "One slice for the dev? 🍕",
        "POV: the dev found the tip jar",
        "Glad you’re enjoying Sonora. ♡",
    ),
    SUPPORT_REMINDER_BODY(
        "Star Sonora on GitHub or help fund development. Both are optional.",
        "Sonora runs on code, music and the occasional pizza. A GitHub star is free, and tips are always optional.",
        "The app is free. The pizza guy has rejected exposure as payment. Tips are optional, and a GitHub star is free.",
        "Glad the music found you. If Sonora made your day, a GitHub star is free and a tip for the dev is always optional. ♡",
    ),
    SUPPORT_REMINDER_STAR(
        "Star on GitHub",
        "GitHub star ⭐",
        "Star on GitHub ⭐",
        "Star Sonora on GitHub ♡",
    ),
    SUPPORT_REMINDER_DONATE(
        "Support development",
        "Support development 🍕",
        "Support the dev 🍕",
        "Support the developer ♡",
    ),
    SUPPORT_REMINDER_LATER(
        "Maybe later (7 days)",
        "Maybe later (7 days)",
        "Not today, DJ (7 days)",
        "Rain check? (7 days)",
    ),
    SUPPORT_REMINDER_OPTOUT(
        "Don’t ask again",
        "No more reminders",
        "Don’t ask again",
        "No thanks, don’t ask again",
    ),
    ABOUT_FEED_DEVELOPER(
        "Support development",
        "Feed the developer 🍕",
        "The emergency pizza fund",
        "Show Sonora some love",
    ),
    ABOUT_FEED_DEVELOPER_SUBTITLE(
        "Optional tips help support Sonora’s development.",
        "Optional tips help fuel the next update.",
        "Turns out you can’t pay for pizza with bug fixes. Tips are optional.",
        "A little appreciation goes a long way. Tips are optional.",
    ),
    SOUNDPRINT_WELCOME_TITLE(
        "Welcome to Sonora",
        "Music that feels like you.",
        "Main character mode: on.",
        "Every great soundtrack starts somewhere.",
    ),
    SOUNDPRINT_WELCOME_BODY(
        "Search for music, build playlists and listen with friends.",
        "Find old favourites, new sounds and a reason to dance in the kitchen.",
        "Every main character needs a soundtrack. Pick yours.",
        "One good song and suddenly you’re thinking about someone. ♡",
    ),
    SOUNDPRINT_NAME_TITLE(
        "Choose a display name",
        "What should we call you?",
        "What’s your DJ name?",
        "What should I call you? ♡",
    ),
    SOUNDPRINT_NAME_BODY(
        "Your name personalizes your Aura.",
        "Give your Aura its first shape.",
        "Stage name or real name. The crowd is waiting.",
        "A name or a nickname. Make your Aura yours.",
    ),
    SOUNDPRINT_READY_TITLE(
        "Welcome, ~",
        "You’re all set, ~!",
        "DJ ~ has entered the chat.",
        "Your soundtrack is ready, ~ ♡",
    ),
    SOUNDPRINT_READY_BODY(
        "Your Aura changes as you listen.",
        "Your Aura grows with every song you play.",
        "Your listening stats are about to become lore.",
        "A little more you with every song. Your Aura grows with every play. ♡",
    ),
    TASTE_LANGUAGES_TITLE(
        "Choose your music languages",
        "What languages are on repeat?",
        "What language is your aux cable speaking?",
        "What languages have your heart?",
    ),
    TASTE_ARTISTS_TITLE(
        "Choose favourite artists",
        "Who is on your playlist?",
        "Who owns your queue?",
        "Which artists make your heart sing?",
    ),
    SOUNDPRINT_CARD_ONBOARDING_HINT(
        "Find your Aura in Settings.",
        "Watch your Aura grow in Settings.",
        "Your Aura lives in Settings. Rent-free.",
        "Meet your Aura in Settings.",
    ),
    SEARCH_EMPTY(
        "Search YouTube Music for songs, artists or albums.",
        "What’s that song stuck in your head?",
        "Go on, type the one lyric you know.",
        "Find the song you want to send to someone. A title or artist will do.",
    ),
    SEARCH_NO_MATCHES(
        "No matches. Try another search or filter.",
        "That one’s playing hide-and-seek. Try another spelling.",
        "The song pulled a disappearing act. Try another spelling.",
        "No match yet. Try a different spelling, or a shorter title.",
        alternateMeme = "Search party returned empty-handed. Check the spelling.",
    ),
    SEARCH_LIBRARY_EMPTY(
        "Search your local music.",
        "Let’s dig through your local collection.",
        "Time to raid the music folder.",
        "Find an old favourite in your local music.",
    ),
    SEARCH_ADDONS_EMPTY(
        "Search your enabled addons.",
        "Send your addons on a treasure hunt.",
        "Release the addons.",
        "Find your next favourite through your enabled addons.",
    ),
    SEARCH_ADDONS_NO_RESULTS(
        "No addon matches “~”.",
        "The addons came up empty for “~”.",
        "“~” dodged every addon. Try another search.",
        "No chemistry with “~”. Try another search.",
    ),
    SEARCH_LIBRARY_NO_RESULTS(
        "No local matches for “~”.",
        "“~” isn’t in your local collection.",
        "“~” has left the folder. Try another search.",
        "“~” isn’t saved here. Try another title.",
    ),
    SETTINGS_SEARCH_EMPTY(
        "No settings match “~”.",
        "No setting called “~”. Try another word.",
        "“~” isn’t a setting. Yet.",
        "“~” isn’t a match. Try another word.",
    ),
    LIBRARY_NO_ARTISTS(
        "No artists saved yet.",
        "Who gets the first spot in your library?",
        "No artists yet. The lineup is wide open.",
        "Whose voice stays with you? Save an artist here.",
    ),
    LIBRARY_FIRST_PLAYLIST_HINT(
        "Create your first playlist.",
        "Give your favourites a home.",
        "Make a playlist. Give it a wildly specific name.",
        "A playlist for someone special? Make it here. ♡",
    ),
    NO_PLAYLISTS_IN_FILTER(
        "No playlists match this filter.",
        "No playlists here yet. Try another filter.",
        "This filter understood the assignment a little too well.",
        "No matches here. Try another filter.",
    ),
    LIBRARY_PAGE_SEARCH_NO_MATCHES(
        "No results for “~”",
        "Couldn’t find “~”",
        "“~” went missing",
        "No match for “~”",
    ),
    LIBRARY_PAGE_SEARCH_NO_MATCHES_HINT(
        "Try another spelling or keyword.",
        "Try a different spelling or a shorter title.",
        "Time for Plan B. Try fewer words.",
        "Try a different spelling. First impressions are tricky.",
    ),
    HISTORY_EMPTY(
        "No listening history yet.",
        "Your first play starts the story.",
        "No history yet. The first track starts the lore.",
        "No history yet. Let the first song start your story.",
    ),
    NOTHING_DOWNLOADING(
        "No active downloads",
        "All quiet on the download front",
        "Downloads are on a tea break",
        "No downloads in the queue",
    ),
    NO_TRACKS_HERE(
        "No tracks here yet",
        "This spot needs a soundtrack.",
        "Zero tracks. Peak silence.",
        "An empty playlist? Go on, make the first move.",
    ),
    NOTHING_MATCHES(
        "No matches for “~”",
        "Couldn’t spot “~” here.",
        "“~” is missing in action.",
        "No sparks with “~” here.",
    ),
    SPOTIFY_LIBRARY_EMPTY(
        "Connected to Spotify. No playlists found.",
        "Spotify is connected. Your first playlist goes here.",
        "Spotify connected. Playlists left the chat.",
        "Connected to Spotify. Waiting for a playlist to catch your eye.",
    ),
    LISTEN_TOGETHER_NOTHING_PLAYING(
        "Nothing playing. Choose a song.",
        "Who’s taking the aux first?",
        "The aux is free. Nobody panic.",
        "Who’s brave enough to play a love song first? 👀",
    ),
    REPLAY_EMPTY_DESCRIPTION(
        "Keep listening to generate your Replay.",
        "Play a few more favourites to build your Replay.",
        "Your Replay needs more plot. Keep listening.",
        "Keep listening. Your Replay might give away who you’ve been thinking about.",
    ),
    PREVIEW_EMPTY(
        "No previews available",
        "No sneak peeks right now",
        "Preview reel took five",
        "No previews available just yet",
    ),
    PREVIEW_EMPTY_HINT(
        "Play a few songs or check your connection, then retry.",
        "Play a few tracks or check your connection and try again.",
        "Give the algorithm a snack. Play a few songs or check your connection.",
        "Play a few favourites or check your connection, then try again.",
    ),
    HOME_CHIP_EMPTY(
        "Nothing here yet. Try another category.",
        "Try a different vibe.",
        "This vibe is out of stock. Try another.",
        "No chemistry here. Try another mood.",
    ),
    HQ_EMPTY(
        "No recommendations yet",
        "Still picking your next favourite",
        "The algorithm needs a minute",
        "Still looking for a song you’ll love.",
    ),
    NO_LYRICS_FOR_TRACK(
        "No lyrics for this track",
        "No lyrics for this one",
        "Lyrics aren’t available for this track",
        "This song is speechless",
    ),
    NO_LYRICS_EMPTY_HINT(
        "No synced or plain lyrics are available.",
        "Time for a little freestyle karaoke.",
        "No lyrics available. Time for the unofficial freestyle.",
        "No lyrics available. Some songs speak for themselves.",
        alternateMeme = "No lyrics available. The chorus is yours to improvise.",
    ),
    NO_LYRICS_FOUND(
        "No lyrics found",
        "No words this time",
        "Lyrics are AFK",
        "No lyrics found this time.",
    ),
    QUEUE_IS_EMPTY(
        "Queue is empty",
        "Your pick, DJ",
        "The aux is free. Pick a song.",
        "Your move. Pick a song you love. ♡",
        alternateMeme = "The queue has no plot yet. Pick a song.",
    ),
    AUTOPLAY_EMPTY_DESCRIPTION(
        "Autoplay continues with similar songs.",
        "We’ll keep the music going with similar songs.",
        "The algorithm has the aux next.",
        "Autoplay’s playing matchmaker. More songs like this one are up next.",
    ),
    RECOGNITION_IDENTIFYING(
        "Identifying the song…",
        "Playing musical detective…",
        "Interrogating the beat…",
        "Finding that song…",
    ),
    RECOGNITION_NO_MATCH(
        "No match. Try again closer to the music.",
        "Almost! Move closer to the music and retry.",
        "Beat escaped. Move closer and try again.",
        "No match yet. Try again closer to the music.",
    ),
    SESSIONS_UNLOCK_HINT(
        "Tap to explore hidden sessions.",
        "There’s a secret behind the music.",
        "Nothing to see here. Definitely don’t tap.",
        "A secret playlist? Go on, sneak a peek.",
    ),
    SESSIONS_UNLOCK_CURIOUS(
        "Keep tapping to reveal the collection.",
        "Getting warmer…",
        "Achievement unlocked: curiosity",
        "Caught you looking. 😉",
    ),
    SESSIONS_UNLOCK_INTERMEDIATE(
        "Almost unlocked. Tap again.",
        "One step closer to the secret.",
        "The plot thickens. Tap again.",
        "Playing hard to get? Tap again.",
    ),
    SESSIONS_UNLOCK_FOUND(
        "Hidden sessions unlocked.",
        "You found the secret collection!",
        "Stealth level: questionable. Access granted.",
        "A secret playlist. Try not to blush. ♡",
    ),
    SESSIONS_UNLOCK_PRIVATE(
        "Hidden sessions are available.",
        "You’re in on the secret now.",
        "The secret playlist has been declassified.",
        "Some playlists are worth a second look.",
    ),
    SESSIONS_SUBTITLE(
        "A collection of the developer’s favourite songs.",
        "A peek at the developer’s favourites.",
        "You found the dev’s secret stash of songs.",
        "Some people send flowers. Others make suspiciously specific playlists.",
    ),
    MORNING(
        "Good morning",
        "Rise and vibe",
        "Brain buffering",
        "Rise and charm",
        classicVariants = listOf("Hello, good morning", "Time for some music"),
        playfulVariants = listOf("Morning tunes", "A fresh day, a fresh play"),
        memeVariants = listOf("Booting up the playlist", "Morning mode: loading"),
        flirtyVariants = listOf("Morning looks good on you", "A sweet morning"),
    ),
    AFTERNOON(
        "Good afternoon",
        "Afternoon grooves",
        "Side quest time",
        "Looking lovely",
        classicVariants = listOf("Hello, good afternoon", "Take a music break"),
        playfulVariants = listOf("Afternoon on repeat", "Time for a little groove"),
        memeVariants = listOf("Side quest: find a banger", "Afternoon soundtrack unlocked"),
        flirtyVariants = listOf("Afternoon looks good on you", "A little music for your day"),
    ),
    EVENING(
        "Good evening",
        "Evening tunes",
        "Cue the montage",
        "Hey, heartbreaker",
        classicVariants = listOf("Hello, good evening", "Time to unwind"),
        playfulVariants = listOf("Evening on shuffle", "Let the day wind down"),
        memeVariants = listOf("Evening arc activated", "Roll the end-of-day credits"),
        flirtyVariants = listOf("Evening looks good on you", "Let the music do the talking"),
    ),
    NIGHT(
        "Good night",
        "After hours",
        "Still online",
        "Still charming",
        classicVariants = listOf("Hello, good night", "Late-night listening"),
        playfulVariants = listOf("A soundtrack for the night", "One more song before sleep"),
        memeVariants = listOf("The repeat button demands a sequel", "Night mode: still vibing"),
        flirtyVariants = listOf("A sweet goodnight", "A quiet song for the night"),
    ),
    QUOTE1(
        "Pick a song to start listening.",
        "What’s today’s soundtrack?",
        "One more song. Famous last words.",
        "A song can say what words don’t.",
        classicVariants = listOf("Choose a favourite to get started.", "Find something new to listen to."),
        playfulVariants = listOf("Let the music set the mood.", "Turn an ordinary moment into a soundtrack."),
        memeVariants = listOf("Choose your soundtrack for this episode.", "The aux awaits its main character."),
        flirtyVariants = listOf("Let the music speak for you.", "A little melody can change the whole day. ♡"),
    ),
    QUOTE2(
        "Explore your recommendations.",
        "A new favourite could be one tap away.",
        "Your repeat button is requesting overtime.",
        "One shared earbud. A good song says enough.",
        classicVariants = listOf("Browse songs selected for you.", "Discover a different artist today."),
        playfulVariants = listOf("A song you don’t know could be your next favourite.", "Find the track you’ll want on repeat."),
        memeVariants = listOf("The algorithm has entered the chat.", "Your next obsession is probably one tap away."),
        flirtyVariants = listOf("Find a song worth sending to someone.", "Some favourites feel like home. ♡"),
    ),
    QUOTE3(
        "Listen to favourites or discover new songs.",
        "Give an old favourite another spin.",
        "Shuffle is a personality test.",
        "Some songs are worth sharing after midnight. ♡",
        classicVariants = listOf("Revisit a playlist or discover something new.", "Pick up where you left off."),
        playfulVariants = listOf("An old favourite sounds new on a good day.", "Give shuffle a chance."),
        memeVariants = listOf("Shuffle: the plot twist button.", "A suspiciously specific playlist fixes almost anything."),
        flirtyVariants = listOf("One good song can bring back a whole memory.", "Save a little music for someone special."),
    ),
    NO_PLAYLISTS_YET(
        "No playlists yet. Create one above.",
        "Every great playlist starts with one song. Create one above.",
        "Zero playlists. Time to fix the lore. Create one above.",
        "Create a playlist above. Naming it after your crush is optional.",
    ),
    NO_PLAYLISTS_MATCH(
        "No playlists match “~”.",
        "No playlist called “~” yet.",
        "“~” hasn’t dropped yet. Check the spelling.",
        "No playlist matches “~”. Try another name.",
    ),
    UPDATE_AVAILABLE_BODY(
        "Sonora ~ is available to download.",
        "Sonora ~ is ready for its encore. Download the update when you like.",
        "New build just dropped. Sonora ~ is ready to download.",
        "Sonora dressed up for the occasion. Version ~ is ready to download. ♡",
        alternateMeme = "Fresh build, same aux. Download Sonora ~ when you’re ready.",
    );

    // Each entry chooses independently once per process, including the settings preview.
    private val sessionMeme = if (alternateMeme != null && kotlin.random.Random.nextBoolean()) alternateMeme else meme

    fun render(voice: Voice, value: String = "", seed: Int? = null): String {
        val base = when (voice) {
            Voice.CLASSIC -> classic
            Voice.PLAYFUL -> playful
            Voice.MEME -> sessionMeme
            Voice.FLIRTY -> flirty
        }
        val variants = when (voice) {
            Voice.CLASSIC -> classicVariants
            Voice.PLAYFUL -> playfulVariants
            Voice.MEME -> memeVariants
            Voice.FLIRTY -> flirtyVariants
        }
        // The Home host supplies its app-session seed. No randomness at recomposition.
        val index = if (seed == null || variants.isEmpty()) 0 else Math.floorMod(seed, variants.size + 1)
        val template = if (index == 0) base else variants[index - 1]
        // Replace once so user text is never interpreted as a format string.
        return if ('~' in template) template.replace("~", value) else template
    }
}

@Composable
fun voiceText(line: VoiceLine, localized: String, value: String = "", seed: Int? = null): String =
    LocalVoice.current?.let { line.render(it, value, seed) } ?: localized

/** Event-specific extras. Keep other voices and localized strings unchanged. */
object MemeCopy {
    val EMPTY_PLAYLIST = if (kotlin.random.Random.nextBoolean()) {
        "A little quiet in here. Add a song to start the story."
    } else {
        VoiceLine.NO_TRACKS_HERE.render(Voice.MEME)
    }
    const val OFFLINE = "You’re offline. Your internet has left the chat."
    const val LOADING = "Cooking something good…"
    const val PLAYBACK_ERROR = "Well, that wasn't in the script."
    const val REMOVED = "Gone. Reduced to atoms."
    const val CLEARING = "Clearing cache… farewell, clutter."
    const val RECOVERED = "Let's pretend that never happened."
    const val DEVELOPER = "Touch something. I dare you."
}

@Composable
fun memeMode(): Boolean = LocalVoice.current == Voice.MEME
