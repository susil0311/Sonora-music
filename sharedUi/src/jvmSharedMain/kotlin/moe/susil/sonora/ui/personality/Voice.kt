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
    SUPPORT_REMINDER_DONATE("Feed the developer!", "Treat the dev to pizza"),
    SUPPORT_REMINDER_LATER("Get this broke dev outta here · Snooze 7 days", "Sorry, we’re just friends · Snooze 7 days"),
    SUPPORT_REMINDER_OPTOUT("Don’t ask again"),
    ABOUT_FEED_DEVELOPER("One more slice?", "The last slice is yours"),
    SUPPORT_PIZZA_CTA("Chip in for pizza 🍕", "Share a slice 🍕"),
    ABOUT_FEED_DEVELOPER_SUBTITLE("My dev said “one more bug fix” three hours ago. Dinner’s still buffering.\n\nTips are optional. Thanks for listening either way.", "Sharing a playlist is cute. Saving someone the last slice? That’s serious.\n\nTips are optional. Thanks for listening either way."),
    SOUNDPRINT_WELCOME_TITLE("oh hey, it’s Sonora!", "so… we meet on a music app?"),
    SOUNDPRINT_WELCOME_BODY("Made by a dev who said “just one more song” three hours ago.", "Cute. Let’s find a song to remember this by."),
    SOUNDPRINT_NAME_TITLE("what goes on the VIP pass?", "who’s getting the mixtape?"),
    SOUNDPRINT_NAME_BODY("Real name or stage name. We won’t check. Tap the card to swap finishes.", "Put a name on your Aura card. Tap it to try the other finish."),
    SOUNDPRINT_READY_TITLE("all yours, ~!", "for ~, with love"),
    SOUNDPRINT_READY_BODY("The paperwork is over. The aux is officially yours.", "First song, first impression. No pressure. <3"),
    TASTE_LANGUAGES_TITLE("what languages do you sing in?", "which languages make you sing along?"),
    TASTE_ARTISTS_TITLE("who’s hogging the aux?", "who’s your musical crush?"),
    SOUNDPRINT_CARD_ONBOARDING_HINT("Your Aura lives in Settings. Rent-free.", "Your Aura’s tucked away in Settings, like a little note."),
    SEARCH_EMPTY("Remember the artist but forgot the song? That still counts.", "Looking for a song to send with “this reminded me of you”?"),
    SEARCH_NO_MATCHES("Well, that search flopped. Try fewer words or another filter.", "No chemistry. Try a shorter title or another filter."),
    SEARCH_LIBRARY_EMPTY("Dig through your saved music. Yes, even that phase.", "Which old favourite are we falling for again?"),
    SEARCH_ADDONS_EMPTY("Put your enabled add-ons to work. Search here.", "Looking for the one? Search your enabled add-ons."),
    SEARCH_ADDONS_NO_RESULTS("Your add-ons drew a blank on “~”. Try another spelling.", "No matches for “~” in your add-ons. Give the spelling a second chance."),
    SEARCH_LIBRARY_NO_RESULTS("“~” isn’t in your library. Checked twice.", "“~” hasn’t made it into your library yet."),
    SETTINGS_SEARCH_EMPTY("No setting called “~”. The dev owes you one. Try a shorter word.", "“~” and Settings didn’t click. Try a shorter word."),
    LIBRARY_NO_ARTISTS("Big stage. Zero bookings. Save an artist to fix that.", "Whose name makes you tap before you even see the song? Save them here."),
    LIBRARY_FIRST_PLAYLIST_HINT("Make a playlist. “final FINAL v3” has a nice ring to it.", "Name your first playlist after them. Or, for subtlety, “study mix”."),
    NO_PLAYLISTS_IN_FILTER("This filter’s a bit picky. Try another.", "No playlists here. Give another filter a chance."),
    LIBRARY_PAGE_SEARCH_NO_MATCHES("No sign of “~” in here", "No luck with “~” this time"),
    LIBRARY_PAGE_SEARCH_NO_MATCHES_HINT("Try the bit of the title you’re sure about.", "Try a nickname, a shorter title or another spelling."),
    HISTORY_EMPTY("No history yet. Whatever you play first gets the whole page.", "No history yet. What’s our first song?"),
    NOTHING_DOWNLOADING("No downloads running. The Wi-Fi gets a break.", "No downloads in progress. All caught up."),
    NO_TRACKS_HERE("No songs yet. Saving room for a grand entrance?", "No songs yet. Start with the one that reminds you of them."),
    NOTHING_MATCHES("“~” came up empty.", "No match for “~”. It happens."),
    SPOTIFY_LIBRARY_EMPTY("Spotify’s connected. The playlists didn’t show up.", "Spotify’s connected, but the playlists stood us up."),
    LISTEN_TOGETHER_NOTHING_PLAYING("Awkward silence. Someone grab the aux.", "Quiet room. Who’s making the first move? Pick a song."),
    REPLAY_EMPTY_DESCRIPTION("Replay needs more listens. Go on, play that one again.", "Give Replay a few more listens. Let’s see which song you keep coming back to."),
    PREVIEW_EMPTY("No previews. Tough crowd.", "No sneak peeks just yet."),
    PREVIEW_EMPTY_HINT("Play a few songs or check your connection, then try again.", "Try a few songs first, or check your connection and retry."),
    HOME_CHIP_EMPTY("Nothing in this one. Try the next category.", "No sparks here. Try another category."),
    HQ_EMPTY("No picks yet. The DJ needs a minute.", "No picks yet. Finding a match takes a minute."),
    NO_LYRICS_FOR_TRACK("No lyrics. Time to improvise.", "No lyrics for this one. A duet of hums?"),
    NO_LYRICS_EMPTY_HINT("No synced or plain lyrics are available.", "Neither synced nor plain lyrics are available for this song."),
    NO_LYRICS_FOUND("No lyrics found. Humming it is.", "No lyrics found. Let the melody do the talking."),
    QUEUE_IS_EMPTY("The queue’s empty. Add a song.", "Empty queue. Two earbuds. Your move."),
    AUTOPLAY_EMPTY_DESCRIPTION("Autoplay picks similar songs when you run out of requests.", "Autoplay finds similar songs to keep the mood going."),
    RECOGNITION_IDENTIFYING("Shh, I know this one…", "Trying to catch the name of this one…"),
    RECOGNITION_NO_MATCH("Okay, I didn’t know that one. Try again closer to the music.", "That one played hard to get. Try again closer to the music."),
    SESSIONS_UNLOCK_HINT("psst. tap here. don’t tell the dev.", "psst. there’s a secret mixtape here. tap to peek."),
    SESSIONS_UNLOCK_CURIOUS("oh, you actually tapped. keep going.", "curious, huh? keep tapping."),
    SESSIONS_UNLOCK_INTERMEDIATE("nearly in. tap again.", "almost there. one more tap?"),
    SESSIONS_UNLOCK_FOUND("welp. you found the dev’s stash.", "a secret mixtape, just like that. <3"),
    SESSIONS_UNLOCK_PRIVATE("Hidden sessions unlocked. Act natural.", "Hidden sessions unlocked. Our little secret."),
    SESSIONS_SUBTITLE("The dev’s favourite songs, suspiciously well hidden.", "The dev made a mixtape. Read into that what you will."),
    NO_PLAYLISTS_YET("Zero playlists so far. Make one above and call it “stuff”.", "Make your first playlist above. Dedications optional."),
    NO_PLAYLISTS_MATCH("No playlists called “~” around here.", "“~” didn’t match any playlists. Try a shorter name."),
    UPDATE_AVAILABLE_BODY("The dev shipped something! Sonora ~ is ready to download.", "A little something for you. Sonora ~ is ready to download."),
    SETUP_BEGIN("Let’s get started!", "Let’s hit it off"),
    SETUP_APPEARANCE("Give Sonora a makeover", "What’s Sonora wearing?"),
    SETUP_LATER("Nah, I’ll sign in later", "Sign in later, maybe?"),
    SETUP_FINISH("Start listening!", "Start listening ♡"),
    ARTIST_PICK_HINT("Pick up to ~. Each pick brings a few friends along.", "Pick up to ~. We’ll introduce you to similar artists."),
    ARTIST_EMPTY("No artist found. Try a stage name?", "No match yet. Try another spelling?"),
    MORNING("Morning", "Good morning",
        sonoraVariants = listOf("Look who’s up", "Hey, early bird"),
        crushVariants = listOf("Rise and shine", "Morning, sunshine")),
    AFTERNOON("Hey, DJ", "Hey there",
        sonoraVariants = listOf("Lunch break", "Look who’s back"),
        crushVariants = listOf("Good afternoon", "Fancy seeing you")),
    EVENING("Evening", "Good evening",
        sonoraVariants = listOf("Clocking out", "Hey, superstar"),
        crushVariants = listOf("Hey, you", "Hello again")),
    NIGHT("Still up", "Hey, stargazer",
        sonoraVariants = listOf("Hey, night owl", "Oh hey"),
        crushVariants = listOf("Evening", "Hello again")),
    QUOTE1("The dev made a music app to avoid making a playlist.", "“Just friends” is a funny name for a 47-song playlist.",
        sonoraVariants = listOf("Your headphones called. They miss the drum solo.", "Today’s plan? Pretend the bus ride is a music video."),
        crushVariants = listOf("Two earbuds. One very good excuse to sit together.", "What song would you send instead of saying hi?")),
    QUOTE2("The skip button’s right there. Give a new artist a shot.", "Send a song. Blame shuffle if they ask.",
        sonoraVariants = listOf("Try a new song. Your usual three will survive.", "The aux is yours. No committee approval needed."),
        crushVariants = listOf("For the walk home that somehow takes the long way.", "What if they’re making you a playlist too?")),
    QUOTE3("One more song. Famous last words.", "That song came on and you thought of who, exactly?",
        sonoraVariants = listOf("Shuffle thinks it’s funny today.", "Play it again. The repeat button trained for this."),
        crushVariants = listOf("The playlist says “study”. The songs say otherwise.", "A three-minute song. A very obvious hint."));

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
    const val EMPTY_PLAYLIST = "No songs yet. Saving room for a grand entrance?"
    const val OFFLINE = "You’re offline. Check your connection."
    const val LOADING = "One sec, the DJ’s untangling cables…"
    const val PLAYBACK_ERROR = "Try playing the song again."
    const val REMOVED = "Poof. Gone."
    const val CLEARING = "Taking out the digital trash…"
    const val RECOVERED = "Aaaand we’re back."
    const val DEVELOPER = "psst. the dev hid a mixtape in here."
}

@Composable
fun memeMode(): Boolean = LocalVoice.current == Voice.SONORA
