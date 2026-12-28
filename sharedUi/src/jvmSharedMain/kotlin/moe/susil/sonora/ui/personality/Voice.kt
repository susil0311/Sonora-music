package moe.susil.sonora.ui.personality

import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf

// Keep FLIRTY as the internal identifier used by Home's greeting decoration.
enum class Voice(val preference: String) {
    CLASSIC("classic_v2"), FRIENDLY("friendly_v2"), SONORA("SONORA"),
    CHAOTIC("chaotic_v2"), FLIRTY("CRUSH");

    companion object {
        // Older settings never opt a listener into Crush.
        fun fromPreference(value: String?): Voice = entries.firstOrNull { it.preference == value } ?: SONORA
    }
}

val LocalVoice = compositionLocalOf<Voice?> { null }

/** Shared instructions stay literal across voices. Only editorial lines vary. */
enum class VoiceLine(
    private val sonora: String,
    private val crush: String = sonora,
    private val sonoraVariants: List<String> = emptyList(),
    private val crushVariants: List<String> = emptyList(),
    private val classic: List<String> = emptyList(),
    private val friendly: List<String> = emptyList(),
    private val chaotic: List<String> = emptyList(),
) {
    SUPPORT_REMINDER_TITLE("Enjoying Sonora?", "Was it love at first listen?"),
    SUPPORT_HEADLINE("Help keep Sonora going", "A little love for Sonora"),
    SUPPORT_REMINDER_BODY("A GitHub star helps other listeners find Sonora. The dev also accepts pizza money.\n\nTips are optional. Thanks for giving this little app a spin.", "Flowers are lovely, but a GitHub star lasts longer. It helps other listeners find Sonora.\n\nTips are optional. Thanks for listening."),
    SUPPORT_REMINDER_STAR("Star on GitHub", "Send a GitHub star"),
    SUPPORT_REMINDER_DONATE("Support the dev", "Support Sonora"),
    SUPPORT_REMINDER_LATER("Maybe later", "Another time ♡"),
    SUPPORT_REMINDER_OPTOUT("Don’t ask again"),
    ABOUT_FEED_DEVELOPER("Support Sonora", "Show Sonora some love"),
    SUPPORT_PIZZA_CTA("Chip in for pizza 🍕", "Share a slice 🍕"),
    ABOUT_FEED_DEVELOPER_SUBTITLE("Chip in for the dev’s next pizza. Totally optional.", "Share a slice with the dev, if you like."),
    SUPPORT_PAGE_TITLE("One more slice?", "The last slice is yours"),
    SUPPORT_PAGE_BODY("My dev said “one more bug fix” three hours ago. Dinner’s still buffering.\n\nTips are optional. Thanks for listening either way.", "Sharing a playlist is cute. Saving someone the last slice? That’s serious.\n\nTips are optional. Thanks for listening either way."),
    SOUNDPRINT_WELCOME_TITLE("Hey, it’s Sonora!", "So we meet on a music app…"),
    SOUNDPRINT_WELCOME_BODY("Let’s find a song you’ll restart before it ends.", "Let’s find a song that says what a text can’t."),
    SOUNDPRINT_NAME_TITLE("What should we call you?", "Who’s this mixtape for?"),
    SOUNDPRINT_NAME_BODY("Real name or stage name. We won’t check. Tap the card to swap finishes.", "Put a name on your Aura card. Tap it to try the other finish."),
    SOUNDPRINT_READY_TITLE("All yours, ~!", "A little something for ~",
        classic = listOf("Setup complete, ~"),
        friendly = listOf("Welcome aboard, ~!"),
        chaotic = listOf("~ has the aux!"),
    ),
    SOUNDPRINT_READY_BODY("Your Aura card is ready. First song’s your call.", "Your Aura card is ready. Pick a song to remember today by."),
    TASTE_LANGUAGES_TITLE("Which languages do you listen to?", "Which languages make you sing along?"),
    TASTE_ARTISTS_TITLE("Who’s always on repeat?", "Which artists have your heart?"),
    SOUNDPRINT_CARD_ONBOARDING_HINT("Your Aura lives in Settings. Rent-free.", "Your Aura’s tucked away in Settings, like a little note."),
    SEARCH_EMPTY("Remember the artist but forgot the song? That still counts.", "Which song says “this reminded me of you”?",
        sonoraVariants = listOf("Try a song, an artist or that album you meant to save.", "Only remember half the title? Start there."),
        classic = listOf("Search for music.", "Enter a song title.", "Search by artist."),
        friendly = listOf("What’s stuck in your head?", "Try a favourite artist.", "A few words from the title will do."),
        chaotic = listOf("Type the title before it escapes.", "Which song has taken your brain hostage?", "Try the artist. “Dum dum da” is tricky."),
        crushVariants = listOf("Looking for the song they played on the bus?", "Start with a title. The dedication can wait.", "Looking for a song or an excuse to text someone?"),
    ),
    SEARCH_NO_MATCHES("No matches. Try a shorter title or remove a filter.", "No sparks yet. Try a shorter title or remove a filter.",
        classic = listOf("No results. Try fewer words."),
        friendly = listOf("No luck yet. Try a shorter title."),
        chaotic = listOf("Even the detective gave up. Try fewer words."),
        crushVariants = listOf("Missed connection. Try the artist’s name instead.", "No match this time. Try just the words you remember."),
    ),
    SEARCH_LIBRARY_EMPTY("Dig through your saved music. Yes, even that phase.", "Which old favourite are we falling for again?"),
    SEARCH_ADDONS_EMPTY("Put your enabled add-ons to work. Search here.", "Looking for the one? Search your enabled add-ons."),
    SEARCH_ADDONS_NO_RESULTS("Your add-ons drew a blank on “~”. Try another spelling.", "No matches for “~” in your add-ons. Give the spelling a second chance."),
    SEARCH_LIBRARY_NO_RESULTS("“~” isn’t in your library. Checked twice.", "“~” hasn’t made it into your library yet."),
    SETTINGS_SEARCH_EMPTY("No setting matches “~”. Try a shorter word.", "“~” and Settings didn’t click. Try a shorter word."),
    LIBRARY_NO_ARTISTS("Big stage. Zero bookings. Save an artist to fix that.", "Whose name makes you tap before you even see the song? Save them here.",
        classic = listOf("No artists saved."),
        friendly = listOf("Your saved artists will appear here."),
        chaotic = listOf("Empty stage. Save an artist."),
    ),
    LIBRARY_FIRST_PLAYLIST_HINT("Make a playlist. “final FINAL v3” has a nice ring to it.", "Name your first playlist after them. Or, for subtlety, “study mix”.",
        classic = listOf("Create your first playlist."),
        friendly = listOf("Start a playlist with a song you love."),
        chaotic = listOf("Name it “Untitled 7”. Keep everyone guessing."),
        crushVariants = listOf("Make a mixtape. Put the obvious hint on track four.", "Start a playlist with the song you’d share an earbud for."),
    ),
    NO_PLAYLISTS_IN_FILTER("This filter’s a bit picky. Try another.", "No playlists here. Give another filter a chance."),
    LIBRARY_PAGE_SEARCH_NO_MATCHES("No sign of “~” in here", "No luck with “~” this time"),
    LIBRARY_PAGE_SEARCH_NO_MATCHES_HINT("Try the bit of the title you’re sure about.", "Try a nickname, a shorter title or another spelling."),
    HISTORY_EMPTY("No history yet. Your first song gets the whole page.", "No history yet. Which song gets the first dance?",
        sonoraVariants = listOf("Nothing played yet. Your opening track gets top billing.", "No plays yet. Even the repeat button is curious."),
        classic = listOf("No listening history.", "Your listening history is empty.", "Played songs will appear here."),
        friendly = listOf("Your first song will show up here.", "What will you play first?", "Your listening history starts with a song."),
        chaotic = listOf("No history. The evidence locker is empty.", "Zero plays. An impeccable alibi.", "No songs yet. The archives are collecting dust."),
        crushVariants = listOf("No plays yet. Pick a song to remember today by.", "Your listening history starts with track one. Make it a keeper.", "No history yet. What’s the opening song?"),
    ),
    NOTHING_DOWNLOADING("No downloads running. The Wi-Fi gets a break.", "No downloads in progress. All caught up.",
        classic = listOf("No active downloads."),
        friendly = listOf("You’re all caught up on downloads."),
        chaotic = listOf("No downloads running. The progress bar is on holiday."),
    ),
    NO_TRACKS_HERE("No songs here yet. Plenty of room for a grand entrance.", "No songs here yet. Saving space for a favourite?",
        classic = listOf("No tracks here."),
        friendly = listOf("Songs will appear here."),
        chaotic = listOf("No tracks. Just imaginary elevator music."),
    ),
    NOTHING_MATCHES("“~” came up empty.", "No match for “~”. It happens."),
    SPOTIFY_LIBRARY_EMPTY("Spotify’s connected. The playlists didn’t show up.", "Spotify’s connected, but the playlists stood us up."),
    LISTEN_TOGETHER_NOTHING_PLAYING("Awkward silence. Someone grab the aux.", "Quiet room. Who’s making the first move? Pick a song.",
        classic = listOf("Nothing playing."),
        friendly = listOf("Pick a song for the room."),
        chaotic = listOf("Everyone brought ears. Nobody brought a song."),
        crushVariants = listOf("Nothing playing yet. Pick a song and let someone else choose the next.", "An empty dance floor. Start the room with a song."),
    ),
    REPLAY_EMPTY_DESCRIPTION("Replay needs more listens. Go on, play that one again.", "Give Replay a few more listens. Let’s see which song you keep coming back to."),
    PREVIEW_EMPTY("No previews. Tough crowd.", "No sneak peeks just yet.",
        classic = listOf("No previews available."),
        friendly = listOf("No previews here yet."),
        chaotic = listOf("No previews. The trailer missed its cue."),
    ),
    PREVIEW_EMPTY_HINT("Play a few songs or check your connection, then try again.", "Try a few songs first, or check your connection and retry."),
    HOME_CHIP_EMPTY("Nothing in this one. Try the next category.", "No sparks here. Try another category."),
    HQ_EMPTY("No picks yet. The DJ needs a minute.", "No picks yet. Finding a match takes a minute."),
    NO_LYRICS_FOR_TRACK("No lyrics for this one. Time to improvise.", "No lyrics yet. A duet of hums?",
        classic = listOf("Lyrics unavailable."),
        friendly = listOf("No lyrics yet. Hum along for now."),
        chaotic = listOf("No lyrics. Time to confidently sing the wrong words."),
        crushVariants = listOf("No lyrics here. The backing vocals are all yours.", "Lyrics unavailable. A little humming counts."),
    ),
    NO_LYRICS_EMPTY_HINT("No synced or plain lyrics are available.", "Neither synced nor plain lyrics are available for this song."),
    NO_LYRICS_FOUND("No lyrics found. Humming it is.", "No lyrics found. Let the melody do the talking.",
        classic = listOf("No lyrics found."),
        friendly = listOf("We couldn’t find lyrics for this one."),
        chaotic = listOf("No lyrics found. Deploy the emergency la-la-las."),
        crushVariants = listOf("No lyrics found. A chorus of la-la-las will do.", "No lyrics found. Cue the instrumental daydream."),
    ),
    QUEUE_IS_EMPTY("Who stole the music? Add a song to the queue.", "Two earbuds. Zero songs. Add one to the queue.",
        classic = listOf("The queue is empty."),
        friendly = listOf("Pick a song to start your queue."),
        chaotic = listOf("The queue has left the building. Add a song."),
        crushVariants = listOf("The queue’s empty. Which song gets the first dance?", "A blank side B. Add a song to the queue."),
    ),
    AUTOPLAY_EMPTY_DESCRIPTION("Autoplay picks similar songs when you run out of requests.", "Autoplay finds similar songs to keep the mood going."),
    RECOGNITION_IDENTIFYING("Wait, I know this one…", "Trying to put a name to that chorus…",
        classic = listOf("Identifying song…"),
        friendly = listOf("Let’s find that song…"),
        chaotic = listOf("Putting my detective hat on…"),
        crushVariants = listOf("Finding the song that caught your ear…", "Finding the soundtrack to your next imaginary scenario…"),
    ),
    RECOGNITION_NO_MATCH("Okay, I didn’t know that one. Try again closer to the music.", "That one got away. Try again closer to the music.",
        classic = listOf("No match. Try closer to the music."),
        friendly = listOf("No luck yet. Try moving closer to the music."),
        chaotic = listOf("Mystery unsolved. Try closer to the music."),
        crushVariants = listOf("No match yet. Try again when the chorus comes around.", "Couldn’t place that tune. Move closer to the music and retry."),
    ),
    SESSIONS_UNLOCK_HINT("psst. tap here. don’t tell the dev.", "psst. there’s a secret mixtape here. tap to peek."),
    SESSIONS_UNLOCK_CURIOUS("oh, you actually tapped. keep going.", "curious, huh? keep tapping."),
    SESSIONS_UNLOCK_INTERMEDIATE("nearly in. tap again.", "almost there. one more tap?"),
    SESSIONS_UNLOCK_FOUND("Well played. You found the dev’s mixtape.", "A secret mixtape. Someone’s been paying attention."),
    SESSIONS_UNLOCK_PRIVATE("Hidden sessions unlocked. Act natural.", "Hidden sessions unlocked. Side B is yours."),
    SESSIONS_SUBTITLE("The dev’s favourite songs, suspiciously well hidden.", "The dev made a mixtape. Read into that what you will."),
    NO_PLAYLISTS_YET("Zero playlists so far. Make one above and call it “stuff”.", "Make your first playlist above. Dedications optional.",
        classic = listOf("No playlists yet."),
        friendly = listOf("Ready to make your first mix?"),
        chaotic = listOf("Zero playlists. The DJ is on lunch break."),
    ),
    NO_PLAYLISTS_MATCH("No playlists called “~” around here.", "“~” didn’t match any playlists. Try a shorter name."),
    UPDATE_AVAILABLE_BODY("Sonora ~ is ready. See what the dev’s been up to.", "A little surprise just dropped. Sonora ~ is ready."),
    SETUP_BEGIN("Let’s get started!", "Start the mixtape"),
    SETUP_APPEARANCE("Give Sonora a makeover", "Pick Sonora’s look"),
    SETUP_LATER("Sign in later", "Maybe later"),
    SETUP_FINISH("Start listening", "Start listening ♡"),
    ARTIST_PICK_HINT("Pick up to ~. Each pick brings a few friends along.", "Pick up to ~. We’ll introduce you to similar artists."),
    ARTIST_EMPTY("No artist found. Try a stage name?", "No match yet. Try another spelling?"),
    MORNING("Morning", "Good morning",
        sonoraVariants = listOf("Look who’s up", "Hey, early bird"),
        classic = listOf("Good morning", "Welcome back", "Morning"),
        friendly = listOf("Morning, sunshine", "Good morning", "Hello there"),
        chaotic = listOf("Rise and shuffle", "Booting up", "Alarm survived"),
        crushVariants = listOf("Morning, mixtape maker", "Hey, early bird", "Rise and shine", "Morning, daydreamer"),
    ),
    AFTERNOON("Hey, DJ", "Afternoon",
        sonoraVariants = listOf("Lunch break", "Look who’s back"),
        classic = listOf("Good afternoon", "Welcome back", "Hello"),
        friendly = listOf("Afternoon", "Time for a break", "Good to see you"),
        chaotic = listOf("Lunch concert", "Snooze defeated", "Aux acquired"),
        crushVariants = listOf("Hey, daydreamer", "Hello again", "Hey, playlist poet", "Hey there"),
    ),
    EVENING("Evening", "Good evening",
        sonoraVariants = listOf("Clocking out", "Hey, superstar"),
        classic = listOf("Good evening", "Welcome back", "Hello"),
        friendly = listOf("Evening", "Time to unwind", "Welcome back"),
        chaotic = listOf("Cue the sunset", "Encore time", "Day shift over"),
        crushVariants = listOf("Hey, daydreamer", "Hello, night DJ", "Evening, mixtape maker", "Hey there"),
    ),
    NIGHT("Still up", "Hey, stargazer",
        sonoraVariants = listOf("Hey, night owl", "Oh hey"),
        classic = listOf("Hello", "Welcome back", "Good evening"),
        friendly = listOf("Quiet hours", "Late night", "Evening"),
        chaotic = listOf("Night shift", "Moon mode", "Night owl"),
        crushVariants = listOf("Hey, night owl", "Hello again", "Hey, moonwatcher", "Evening"),
    ),
    QUOTE1("The dev made a music app to avoid making a playlist.", "“Just friends” is a funny name for a 47-song playlist.",
        sonoraVariants = listOf("Your headphones called. They miss the drum solo.", "Today’s plan? Pretend the bus ride is a music video."),
        classic = listOf("Choose a song to play.", "Browse your music.", "Explore new releases."),
        friendly = listOf("What’s today’s soundtrack?", "Start with an old favourite.", "Pick something for the walk home."),
        chaotic = listOf("The shampoo bottle is your microphone.", "Today’s forecast is loud air guitar.", "The neighbours have declined the encore."),
        crushVariants = listOf("You spent longer picking the first song than naming the playlist.", "One earbud each. A very short cable. Excellent planning.", "What song would you send instead of saying hi?", "Somewhere between track two and track three, it became a mixtape."),
    ),
    QUOTE2("The skip button’s right there. Give a new artist a shot.", "Send a song. Blame shuffle if they ask.",
        sonoraVariants = listOf("Try a new song. Your usual three will survive.", "The aux is yours. No committee approval needed."),
        classic = listOf("Explore an artist.", "Try a new playlist.", "Find a new song."),
        friendly = listOf("Give a new artist a listen.", "Try a song a friend loves.", "Find a new favourite today."),
        chaotic = listOf("Shuffle has seized the aux.", "Your usual three songs filed for leave.", "New artist. Same dramatic window stare."),
        crushVariants = listOf("For the walk home that somehow takes the long way.", "What if they’re making you a playlist too?", "“Listen at 1:42” is a whole conversation.", "They remembered your favourite B-side. Interesting."),
    ),
    QUOTE3("One more song. Famous last words.", "That song came on and you thought of who, exactly?",
        sonoraVariants = listOf("Shuffle thinks it’s funny today.", "Play it again. The repeat button trained for this."),
        classic = listOf("Resume listening.", "Play a favourite.", "Browse your playlists."),
        friendly = listOf("What would you like to hear again?", "Make a mix for tomorrow.", "A familiar tune sounds good."),
        chaotic = listOf("Repeat has hired a personal trainer.", "Your playlist has a plot twist.", "One more song, said the entire album."),
        crushVariants = listOf("The playlist says “study”. The songs say otherwise.", "A three-minute song. A very obvious hint.", "You can change the playlist cover. The song titles give it away.", "The best part of a shared playlist is seeing what they add next."),
    );

    internal fun rotatesForCrush() = crushVariants.isNotEmpty()

    internal fun alternatives(voice: Voice): List<String> = when (voice) {
        Voice.CLASSIC -> classic
        Voice.FRIENDLY -> friendly
        Voice.CHAOTIC -> chaotic
        Voice.SONORA, Voice.FLIRTY -> emptyList()
    }

    fun render(voice: Voice, value: String = "", seed: Int? = null): String {
        val options = alternatives(voice)
        if (options.isNotEmpty()) {
            return options[Math.floorMod(seed ?: 0, options.size)].replace("~", value)
        }
        val base = if (voice == Voice.FLIRTY) crush else sonora
        val variants = if (voice == Voice.FLIRTY) crushVariants else sonoraVariants
        // The Home host supplies its app-session seed. No randomness at recomposition.
        val index = if (seed == null || variants.isEmpty()) 0 else Math.floorMod(seed, variants.size + 1)
        val template = if (index == 0) base else variants[index - 1]
        // Replace once so user text is never interpreted as a format string.
        return if ('~' in template) template.replace("~", value) else template
    }
}

// A separate sequence per line and voice keeps siblings independent.
internal object VoiceRotation {
    private val counters = java.util.concurrent.ConcurrentHashMap<Pair<Voice, VoiceLine>, java.util.concurrent.atomic.AtomicInteger>()

    fun next(voice: Voice, line: VoiceLine): Int =
        counters.getOrPut(voice to line) {
            java.util.concurrent.atomic.AtomicInteger(kotlin.random.Random.nextInt(120))
        }.getAndIncrement()
}

@Composable
fun voiceText(line: VoiceLine, localized: String, value: String = "", seed: Int? = null): String =
    LocalVoice.current?.let { voice ->
        if ((voice == Voice.CLASSIC || voice == Voice.FRIENDLY) && line.alternatives(voice).isEmpty()) {
            return@let localized
        }
        val rotate = line == VoiceLine.SEARCH_EMPTY || line == VoiceLine.HISTORY_EMPTY ||
            (voice == Voice.FLIRTY && line.rotatesForCrush())
        val visitSeed = if (rotate && seed == null) {
            androidx.compose.runtime.remember(voice, line) { VoiceRotation.next(voice, line) }
        } else seed
        line.render(voice, value, visitSeed)
    } ?: localized

/** Existing event hooks use short English copy only for the default voice. */
object MemeCopy {
    const val OFFLINE = "You’re offline. Check your connection."
    const val LOADING = "One sec, the DJ’s untangling cables…"
    const val CLEARING = "Clearing the cache…"
    const val RECOVERED = "Sonora reopened after a crash."
    const val DEVELOPER = "psst. the dev hid a mixtape in here."
}

@Composable
fun memeMode(): Boolean = LocalVoice.current == Voice.SONORA
