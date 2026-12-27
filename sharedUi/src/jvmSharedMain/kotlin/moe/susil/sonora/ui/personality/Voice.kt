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
) {
    SUPPORT_REMINDER_TITLE(
        "Enjoying Sonora?",
        "One slice for the dev? 🍕",
        "POV: the dev found the tip jar",
        "Caught you enjoying Sonora again. 👀",
    ),
    SUPPORT_REMINDER_BODY(
        "Star Sonora on GitHub or help fund development. Both are optional.",
        "Sonora runs on code, music and the occasional pizza. A GitHub star is free, and tips are always optional.",
        "The app is free. The pizza guy has rejected exposure as payment. A GitHub star works too.",
        "Great music taste, questionable sleep schedule and that smile? Quite the combination.\n\nMeanwhile, my developer is still waiting for someone to sponsor his next pizza. 🍕",
    ),
    SUPPORT_REMINDER_STAR(
        "Star on GitHub",
        "GitHub star ⭐",
        "Star on GitHub ⭐",
        "⭐ Send a little love",
    ),
    SUPPORT_REMINDER_DONATE(
        "Support development",
        "Treat the dev 🍕",
        "Fund the pizza",
        "🍕 Treat the developer",
    ),
    SUPPORT_REMINDER_LATER(
        "Maybe later (7 days)",
        "Maybe later (7 days)",
        "Get this beggar outta here 😭\nSnooze 7 days",
        "Rain check? (7 days)",
    ),
    SUPPORT_REMINDER_OPTOUT(
        "Don’t ask again",
        "No more reminders",
        "NO! Never ask again",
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
        "Every slice helps fuel the next update.",
        "Turns out you can’t pay for pizza with bug fixes. Tips are optional.",
        "A little appreciation goes a long way. Tips are optional.",
    ),
    SOUNDPRINT_WELCOME_TITLE(
        "Welcome to Sonora",
        "Music that feels like you.",
        "Main character mode: on.",
        "Well, hello, heartbreaker.",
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
        "What’s your name, charmer?",
    ),
    SOUNDPRINT_NAME_BODY(
        "Your name personalizes your Echo.",
        "Give your Echo its first shape.",
        "Stage name or real name. The crowd is waiting.",
        "The one you’d sign at the end of a love note. Or just a nickname.",
    ),
    SOUNDPRINT_READY_TITLE(
        "Welcome, ~",
        "You’re all set, ~!",
        "DJ ~ has entered the chat.",
        "Looking cute, ~ ♡",
    ),
    SOUNDPRINT_READY_BODY(
        "Your Echo changes as you listen.",
        "Your Echo grows with every song you play.",
        "Your listening stats are about to become lore.",
        "That smile and that music taste? Unfair advantage. Your Echo grows with every play.",
    ),
    SOUNDPRINT_CARD_ONBOARDING_HINT(
        "Find your Echo in Settings.",
        "Watch your Echo grow in Settings.",
        "Your Echo lives in Settings. Rent-free.",
        "Meet your Echo in Settings.",
    ),
    SEARCH_EMPTY(
        "Search YouTube Music for songs, artists or albums.",
        "What’s that song stuck in your head?",
        "Go on, type the one lyric you know.",
        "Looking for a song, or an excuse to text someone? 😉",
    ),
    SEARCH_NO_MATCHES(
        "No matches. Try another search or filter.",
        "That one’s playing hide-and-seek. Try another spelling.",
        "Bro, does this song even exist?",
        "Even the search bar got butterflies. No matches yet. Try another spelling.",
        alternateMeme = "Search party returned empty-handed. Check the spelling.",
    ),
    SEARCH_LIBRARY_EMPTY(
        "Search your local music.",
        "Let’s dig through your local collection.",
        "Time to raid the music folder.",
        "Which old flame are we looking for in your local music?",
    ),
    SEARCH_ADDONS_EMPTY(
        "Search your enabled addons.",
        "Send your addons on a treasure hunt.",
        "Release the addons.",
        "Tell your addons your type. A title or artist will do.",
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
        "“~” isn’t saved here. Try another local crush.",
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
        "Whose voice gives you butterflies? Save an artist here.",
    ),
    LIBRARY_FIRST_PLAYLIST_HINT(
        "Create your first playlist.",
        "Give your favourites a home.",
        "Make a playlist. Give it a wildly specific name.",
        "A playlist for your crush? Very subtle. ♡",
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
        "No history. Absolutely no evidence.",
        "No history yet. Which song gets the first date?",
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
        "No sparks on the reel yet",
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
        "Still looking for a song worthy of that smile.",
    ),
    NO_LYRICS_FOR_TRACK(
        "No lyrics for this track",
        "No lyrics for this one",
        "Lyrics left the chat",
        "This song is speechless",
    ),
    NO_LYRICS_EMPTY_HINT(
        "No synced or plain lyrics are available.",
        "Time for a little freestyle karaoke.",
        "Time to confidently sing the wrong lyrics",
        "No lyrics. Did you just wink at the screen? 😉",
        alternateMeme = "Sing the wrong words with confidence.",
    ),
    NO_LYRICS_FOUND(
        "No lyrics found",
        "No words this time",
        "Lyrics are AFK",
        "No lyrics. Too shy, apparently.",
    ),
    QUEUE_IS_EMPTY(
        "Queue is empty",
        "Your pick, DJ",
        "DJ, you've got one job.",
        "Your move, charmer. Pick a song.",
        alternateMeme = "DJ, you had one job",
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
        "Finding the song that stole your heart…",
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
    ),
    AFTERNOON(
        "Good afternoon",
        "Afternoon grooves",
        "Side quest time",
        "Looking lovely",
    ),
    EVENING(
        "Good evening",
        "Evening tunes",
        "Cue the montage",
        "Hey, heartbreaker",
    ),
    NIGHT(
        "Good night",
        "After hours",
        "Still online",
        "Still charming",
    ),
    QUOTE1(
        "Pick a song to start listening.",
        "What’s today’s soundtrack?",
        "One more song. Famous last words.",
        "Be honest. Who did that first line remind you of?",
    ),
    QUOTE2(
        "Explore your recommendations.",
        "A new favourite could be one tap away.",
        "Your repeat button is requesting overtime.",
        "One shared earbud. Two people pretending to focus on the song.",
    ),
    QUOTE3(
        "Listen to favourites or discover new songs.",
        "Give an old favourite another spin.",
        "Shuffle is a personality test.",
        "Sending a song at midnight counts as flirting. Just saying. 😉",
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
        "Sonora ~ is available. We fixed some bugs. Probably introduced others.",
        "Sonora dressed up for the occasion. Version ~ is ready to download. ♡",
        alternateMeme = "New build just dropped. Sonora ~ is available to download.",
    );

    // Each entry chooses independently once per process, including the settings preview.
    private val sessionMeme = if (alternateMeme != null && kotlin.random.Random.nextBoolean()) alternateMeme else meme

    fun render(voice: Voice, value: String = ""): String {
        val template = when (voice) {
            Voice.CLASSIC -> classic
            Voice.PLAYFUL -> playful
            Voice.MEME -> sessionMeme
            Voice.FLIRTY -> flirty
        }
        // Replace once so user text is never interpreted as a format string.
        return if ('~' in template) template.replace("~", value) else template
    }
}

@Composable
fun voiceText(line: VoiceLine, localized: String, value: String = ""): String =
    LocalVoice.current?.let { line.render(it, value) } ?: localized

/** Event-specific extras. Keep other voices and localized strings unchanged. */
object MemeCopy {
    val EMPTY_PLAYLIST = if (kotlin.random.Random.nextBoolean()) {
        "Even my social life has more activity."
    } else {
        VoiceLine.NO_TRACKS_HERE.render(Voice.MEME)
    }
    const val OFFLINE = "Your internet has left the chat."
    const val LOADING = "Cooking something good…"
    const val PLAYBACK_ERROR = "Well, that wasn't in the script."
    const val REMOVED = "Gone. Reduced to atoms."
    const val CLEARING = "Evicting the unwanted guests…"
    const val RECOVERED = "Let's pretend that never happened."
    const val DEVELOPER = "Touch something. I dare you."
}

@Composable
fun memeMode(): Boolean = LocalVoice.current == Voice.MEME
