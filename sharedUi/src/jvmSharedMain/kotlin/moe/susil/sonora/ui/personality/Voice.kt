package moe.susil.sonora.ui.personality

import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf

// Keep FLIRTY as the internal identifier used by Home's greeting decoration.
enum class Voice(val preference: String) {
    SONORA("SONORA"), FLIRTY("CRUSH");

    companion object {
        // Older settings never opt a listener into Crush.
        fun fromPreference(value: String?): Voice = if (value == FLIRTY.preference) FLIRTY else SONORA
    }
}

val LocalVoice = compositionLocalOf<Voice?> { null }

/** Shared instructions stay literal in both voices. Only editorial lines vary. */
enum class VoiceLine(
    private val sonora: String,
    private val crush: String = sonora,
    private val sonoraVariants: List<String> = emptyList(),
    private val crushVariants: List<String> = emptyList(),
) {
    SUPPORT_REMINDER_TITLE("Enjoying Sonora Music?", "Did Sonora steal your heart yet?"),
    SUPPORT_HEADLINE("Support Sonora’s development!", "Show Sonora some love!"),
    SUPPORT_REMINDER_BODY(
        "Thanks for giving Sonora a little space on your phone. Hope it earned a permanent spot. <3\n\nBuilt with love, questionable sleep schedules and an unreasonable amount of music. A GitHub star is plenty. Tips are optional.",
        "Some people send flowers. Some send playlists. You clearly have excellent taste. <3\n\nIf Sonora made your day a little sweeter, a GitHub star is more than enough. Tips are optional.",
    ),
    SUPPORT_REMINDER_STAR("Star the repo!", "Send a GitHub star"),
    SUPPORT_REMINDER_DONATE("Feed the developer!", "Buy the dev a coffee"),
    SUPPORT_REMINDER_LATER("Get this broke dev outta here · Snooze 7 days", "Sorry, we’re just friends · Snooze 7 days"),
    SUPPORT_REMINDER_OPTOUT("Don’t ask again"),
    ABOUT_FEED_DEVELOPER("Feed the developer", "Buy the dev a coffee"),
    ABOUT_FEED_DEVELOPER_SUBTITLE("Optional tips help fuel the next update.", "A little coffee for the next update. Tips are optional."),
    SOUNDPRINT_WELCOME_TITLE("Hey, you found Sonora.", "Some songs feel like a first crush."),
    SOUNDPRINT_WELCOME_BODY("You get the aux. We’ll handle the rest.", "Let’s find one worth sending."),
    SOUNDPRINT_NAME_TITLE("What should we call you?", "Who’s this mixtape for?"),
    SOUNDPRINT_NAME_BODY("It goes on your Aura card. Tap the card to change its finish.", "Put your name on the card. Tap it to switch finishes."),
    SOUNDPRINT_READY_TITLE("You’re in, ~!", "This one’s for you, ~"),
    SOUNDPRINT_READY_BODY("Enough paperwork. Pick the first song.", "A whole soundtrack, and you get the first dance."),
    TASTE_LANGUAGES_TITLE("Which languages are on repeat?", "Which languages make you sing along?"),
    TASTE_ARTISTS_TITLE("Who gets a spot on the lineup?", "Whose voice gives you butterflies?"),
    SOUNDPRINT_CARD_ONBOARDING_HINT("Your Aura lives in Settings.", "Find your Aura in Settings whenever you like."),
    SEARCH_EMPTY("Got a song stuck in your head? Search by song, artist or album.", "Looking for a song to send someone? Try a title or artist."),
    SEARCH_NO_MATCHES("No luck. Try fewer words or a different filter.", "No sparks yet. Try a shorter title or another filter."),
    SEARCH_LIBRARY_EMPTY("Search the music you’ve saved.", "Find an old favourite in your library."),
    SEARCH_ADDONS_EMPTY("Search your enabled add-ons."),
    SEARCH_ADDONS_NO_RESULTS("No add-on found “~”. Try another spelling."),
    SEARCH_LIBRARY_NO_RESULTS("No luck finding “~” in your library.", "“~” isn’t in your library yet."),
    SETTINGS_SEARCH_EMPTY("No setting called “~”. Try a shorter word."),
    LIBRARY_NO_ARTISTS("Empty stage. Save an artist to book the first act.", "Whose voice would you recognise in a crowd? Save them here."),
    LIBRARY_FIRST_PLAYLIST_HINT("Make a playlist. Give it a suspiciously specific name.", "Make a playlist for someone. The title can be a hint."),
    NO_PLAYLISTS_IN_FILTER("No playlists here. Try another filter."),
    LIBRARY_PAGE_SEARCH_NO_MATCHES("Nothing here for “~”"),
    LIBRARY_PAGE_SEARCH_NO_MATCHES_HINT("Try a shorter title or another spelling."),
    HISTORY_EMPTY("Nothing played yet. The first song gets the whole page.", "No history yet. What song will remind you of today?"),
    NOTHING_DOWNLOADING("All quiet. No downloads running."),
    NO_TRACKS_HERE("No songs yet. Who’s opening?", "No songs yet. Start with one that reminds you of someone."),
    NOTHING_MATCHES("No matches for “~”"),
    SPOTIFY_LIBRARY_EMPTY("Spotify is connected, but there are no playlists here."),
    LISTEN_TOGETHER_NOTHING_PLAYING("The room’s quiet. Pick a song to get things going.", "Nothing playing yet. Pick a song for the room."),
    REPLAY_EMPTY_DESCRIPTION("Replay needs a few more listens. Go give that favourite another spin.", "Keep listening. Replay will collect the songs you keep coming back to."),
    PREVIEW_EMPTY("No previews ready yet"),
    PREVIEW_EMPTY_HINT("Play a few songs or check your connection, then try again."),
    HOME_CHIP_EMPTY("A little quiet here. Try another category."),
    HQ_EMPTY("No recommendations yet. Try again in a bit."),
    NO_LYRICS_FOR_TRACK("No lyrics for this track"),
    NO_LYRICS_EMPTY_HINT("Neither synced nor plain lyrics are available."),
    NO_LYRICS_FOUND("No lyrics found"),
    QUEUE_IS_EMPTY("The queue’s wide open. What’s first?", "Nothing queued. Pick a song worth sharing."),
    AUTOPLAY_EMPTY_DESCRIPTION("Autoplay keeps the music going with similar songs."),
    RECOGNITION_IDENTIFYING("Listening for a match…", "Trying to catch that tune…"),
    RECOGNITION_NO_MATCH("That one got away. Try again closer to the music.", "No match yet. Try moving closer to the music."),
    SESSIONS_UNLOCK_HINT("Psst. Tap for hidden sessions.", "Tap for a secret mixtape."),
    SESSIONS_UNLOCK_CURIOUS("Oh, you’re curious. Keep tapping.", "A little closer. Keep tapping."),
    SESSIONS_UNLOCK_INTERMEDIATE("Almost there. Tap again.", "Nearly there. Tap again."),
    SESSIONS_UNLOCK_FOUND("Found the secret stash!", "You found the hidden sessions."),
    SESSIONS_UNLOCK_PRIVATE("Hidden sessions unlocked."),
    SESSIONS_SUBTITLE("A peek at the developer’s favourite songs.", "The developer’s favourites, in mixtape form."),
    MORNING("Morning", "Good morning",
        sonoraVariants = listOf("Good morning", "Hey there"),
        crushVariants = listOf("Morning", "Rise and shine")),
    AFTERNOON("Music break", "Hey there",
        sonoraVariants = listOf("Good afternoon", "Hey there"),
        crushVariants = listOf("Good afternoon", "Hey")),
    EVENING("Evening", "Good evening",
        sonoraVariants = listOf("Good evening", "Welcome back"),
        crushVariants = listOf("Good evening", "Hey there")),
    NIGHT("After hours", "Under the stars",
        sonoraVariants = listOf("Night shift", "Still up"),
        crushVariants = listOf("Late night tunes", "Still up")),
    QUOTE1("What’s the soundtrack for today?", "What song would you send instead of saying hi?",
        sonoraVariants = listOf("Start with a song you know by heart.", "The aux is yours."),
        crushVariants = listOf("Some songs sound like a smile.", "Let the chorus do the talking.")),
    QUOTE2("Give a new artist one song to win you over.", "One shared earbud. You pick the song.",
        sonoraVariants = listOf("Your next favourite might be hiding in here.", "Try something outside your usual mix."),
        crushVariants = listOf("Find a song for the walk home together.", "Save a song for someone special.")),
    QUOTE3("Shuffle has opinions. Want to hear them?", "A playlist is a pretty good way to drop a hint.",
        sonoraVariants = listOf("One more song. Famous last words.", "Give an old favourite another spin."),
        crushVariants = listOf("Some songs bring a whole day back.", "A three-minute song can say a lot.")),
    NO_PLAYLISTS_YET("No playlists yet. Start one above.", "Make your first mixtape above."),
    NO_PLAYLISTS_MATCH("No playlists match “~”."),
    UPDATE_AVAILABLE_BODY("Sonora ~ is ready to download.");

    fun render(voice: Voice, value: String = "", seed: Int? = null): String {
        val base = if (voice == Voice.FLIRTY) crush else sonora
        val variants = if (voice == Voice.FLIRTY) crushVariants else sonoraVariants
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

/** Existing event hooks use short English copy only for the default voice. */
object MemeCopy {
    const val EMPTY_PLAYLIST = "No songs yet. Pick the opening track."
    const val OFFLINE = "You’re offline. Check your connection."
    const val LOADING = "Warming up the speakers…"
    const val PLAYBACK_ERROR = "Try playing the song again."
    const val REMOVED = "Off the list."
    const val CLEARING = "Making a little room…"
    const val RECOVERED = "Back on track."
    const val DEVELOPER = "There’s music hiding in here."
}

@Composable
fun memeMode(): Boolean = LocalVoice.current == Voice.SONORA
