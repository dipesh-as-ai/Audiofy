package com.audiofy.app.data.taste

import com.audiofy.app.data.recs.ExploreCategory
import com.audiofy.app.data.recs.SongCategory

/** The two groups of the taste picker's first step. */
enum class TasteGroup(val label: String) {
    REGIONS("Languages & regions"),
    GENRES("Genres & moods")
}

/**
 * One chip of the taste picker. A region maps to a [SongCategory] (the language recommendations
 * keep apart), a genre or mood to an [ExploreCategory] (its own row and Explore chip).
 */
enum class TasteOption(
    val label: String,
    val group: TasteGroup,
    val language: SongCategory? = null,
    val explore: ExploreCategory? = null
) {
    BOLLYWOOD("Bollywood / Hindi", TasteGroup.REGIONS, SongCategory.HINDI, ExploreCategory.BOLLYWOOD),
    PUNJABI("Punjabi", TasteGroup.REGIONS, SongCategory.PUNJABI, ExploreCategory.PUNJABI),
    SOUTH("South Indian", TasteGroup.REGIONS, SongCategory.SOUTH),
    ENGLISH("English / International", TasteGroup.REGIONS, SongCategory.ENGLISH),
    KPOP("K-Pop", TasteGroup.REGIONS, SongCategory.KPOP, ExploreCategory.KPOP),
    JAPANESE("Japanese / Anime", TasteGroup.REGIONS, SongCategory.JAPANESE),

    POP("Pop", TasteGroup.GENRES, explore = ExploreCategory.POP),
    HIP_HOP("Hip-Hop / Rap", TasteGroup.GENRES, explore = ExploreCategory.HIP_HOP),
    LOFI("Lo-fi", TasteGroup.GENRES, explore = ExploreCategory.LOFI),
    CHILL("Chill", TasteGroup.GENRES, explore = ExploreCategory.CHILL),
    ROMANCE("Romance", TasteGroup.GENRES, explore = ExploreCategory.ROMANCE),
    SAD("Sad", TasteGroup.GENRES, explore = ExploreCategory.SAD),
    PARTY("Party", TasteGroup.GENRES, explore = ExploreCategory.PARTY),
    WORKOUT("Workout", TasteGroup.GENRES, explore = ExploreCategory.WORKOUT),
    FOCUS("Focus", TasteGroup.GENRES, explore = ExploreCategory.FOCUS),
    PHONK("Phonk", TasteGroup.GENRES, SongCategory.PHONK, ExploreCategory.PHONK),
    EDM("EDM", TasteGroup.GENRES, explore = ExploreCategory.EDM),
    ROCK("Rock", TasteGroup.GENRES, explore = ExploreCategory.ROCK);

    companion object {
        fun inGroup(group: TasteGroup): List<TasteOption> = entries.filter { it.group == group }
    }
}

/** What the user told the taste picker. Empty = skipped (or never asked). */
data class MusicTaste(
    val options: Set<TasteOption> = emptySet(),
    val artists: List<String> = emptyList()
) {
    val isEmpty: Boolean get() = options.isEmpty() && artists.isEmpty()

    /** Languages picked (Bollywood → Hindi …), plus Phonk which recommendations treat as its own kind. */
    val languages: Set<SongCategory> get() = options.mapNotNullTo(LinkedHashSet()) { it.language }

    /** Genres and moods picked, as Explore categories (in the picker's order). */
    val genres: List<ExploreCategory>
        get() = TasteOption.entries.filter { it in options && it.group == TasteGroup.GENRES }.mapNotNull { it.explore }

    /** Every Explore chip this taste points to (regions and genres), picker order. */
    val exploreCategories: List<ExploreCategory>
        get() = TasteOption.entries.filter { it in options }.mapNotNull { it.explore }.distinct()

    /** Compact text for SharedPreferences: "OPTION,OPTION|Artist<TAB>Artist". */
    fun encode(): String = options.joinToString(",") { it.name } + "|" + artists.joinToString("\t")

    companion object {
        fun decode(raw: String?): MusicTaste {
            if (raw.isNullOrBlank()) return MusicTaste()
            val opts = raw.substringBefore('|').split(',')
                .mapNotNullTo(LinkedHashSet()) { n -> TasteOption.entries.firstOrNull { it.name == n.trim() } }
            val artists = raw.substringAfter('|', "").split('\t').map { it.trim() }.filter { it.isNotEmpty() }
            return MusicTaste(opts, artists)
        }
    }
}

/** Well-known artists offered in the picker's second step, per taste chip (pure data). */
object StarterArtists {
    private val BY_OPTION: Map<TasteOption, List<String>> = mapOf(
        TasteOption.BOLLYWOOD to listOf(
            "Arijit Singh", "Shreya Ghoshal", "Atif Aslam", "Pritam", "Jubin Nautiyal", "Neha Kakkar",
            "A.R. Rahman", "Vishal Mishra", "Sachet Tandon", "Darshan Raval", "Badshah", "Shilpa Rao"
        ),
        TasteOption.PUNJABI to listOf(
            "Diljit Dosanjh", "AP Dhillon", "Sidhu Moose Wala", "Karan Aujla", "Shubh", "Guru Randhawa",
            "Harrdy Sandhu", "B Praak", "Jassa Dhillon", "Ammy Virk"
        ),
        TasteOption.SOUTH to listOf(
            "Anirudh Ravichander", "Sid Sriram", "Devi Sri Prasad", "Thaman S", "Yuvan Shankar Raja",
            "Shreya Ghoshal", "Harris Jayaraj", "G. V. Prakash", "Dhanush", "Vijay Antony"
        ),
        TasteOption.ENGLISH to listOf(
            "Taylor Swift", "The Weeknd", "Ed Sheeran", "Billie Eilish", "Dua Lipa", "Justin Bieber",
            "Ariana Grande", "Bruno Mars", "Coldplay", "Olivia Rodrigo", "Post Malone", "Sabrina Carpenter"
        ),
        TasteOption.KPOP to listOf(
            "BTS", "BLACKPINK", "Stray Kids", "NewJeans", "TWICE", "SEVENTEEN", "Jungkook", "LE SSERAFIM", "IVE", "aespa"
        ),
        TasteOption.JAPANESE to listOf(
            "YOASOBI", "LiSA", "Kenshi Yonezu", "Aimer", "Official HIGE DANDism", "Ado", "RADWIMPS", "King Gnu", "Eve", "Fujii Kaze"
        ),
        TasteOption.POP to listOf(
            "Taylor Swift", "Dua Lipa", "Sabrina Carpenter", "Harry Styles", "Olivia Rodrigo", "Charli xcx",
            "Lady Gaga", "Chappell Roan", "Benson Boone", "Tate McRae"
        ),
        TasteOption.HIP_HOP to listOf(
            "Drake", "Kendrick Lamar", "Travis Scott", "Eminem", "J. Cole", "Future", "21 Savage", "Divine",
            "KR\$NA", "Seedhe Maut", "Raftaar", "Emiway Bantai"
        ),
        TasteOption.LOFI to listOf(
            "Lofi Girl", "Nujabes", "Kupla", "Idealism", "Jinsang", "Tomppabeats", "Kina", "eery", "Mondo Loops", "Philanthrope"
        ),
        TasteOption.CHILL to listOf(
            "Prateek Kuhad", "Lauv", "Cigarettes After Sex", "Joji", "Rex Orange County", "Clairo", "Daniel Caesar",
            "Anuv Jain", "Keshi", "Frank Ocean"
        ),
        TasteOption.ROMANCE to listOf(
            "Arijit Singh", "Ed Sheeran", "Atif Aslam", "Jubin Nautiyal", "Shawn Mendes", "Lewis Capaldi",
            "Armaan Malik", "Vishal Mishra", "John Legend", "Bruno Mars"
        ),
        TasteOption.SAD to listOf(
            "Arijit Singh", "Lewis Capaldi", "Billie Eilish", "Olivia Rodrigo", "Jagjit Singh", "Juice WRLD",
            "XXXTENTACION", "Adele", "Gracie Abrams", "B Praak"
        ),
        TasteOption.PARTY to listOf(
            "Badshah", "Yo Yo Honey Singh", "Pitbull", "David Guetta", "Calvin Harris", "Diljit Dosanjh",
            "Bad Bunny", "Neha Kakkar", "Black Eyed Peas", "Daddy Yankee"
        ),
        TasteOption.WORKOUT to listOf(
            "Eminem", "Imagine Dragons", "Kanye West", "Travis Scott", "Sidhu Moose Wala", "Linkin Park",
            "The Weeknd", "DJ Snake", "Drake", "Kavinsky"
        ),
        TasteOption.FOCUS to listOf(
            "Hans Zimmer", "Ludovico Einaudi", "Ólafur Arnalds", "Max Richter", "Lofi Girl", "Brian Eno",
            "Nils Frahm", "Joep Beving", "Yiruma", "ODESZA"
        ),
        TasteOption.PHONK to listOf(
            "Kordhell", "INTERWORLD", "PlayaPhonk", "DVRST", "Ghostface Playa", "MoonDeity", "Hensonn",
            "KSLV Noh", "Sxmpra", "Dxrk"
        ),
        TasteOption.EDM to listOf(
            "Alan Walker", "Martin Garrix", "Marshmello", "Avicii", "Calvin Harris", "David Guetta",
            "Kygo", "The Chainsmokers", "Zedd", "Tiësto"
        ),
        TasteOption.ROCK to listOf(
            "Linkin Park", "Imagine Dragons", "Arctic Monkeys", "Coldplay", "Queen", "Green Day",
            "Foo Fighters", "Red Hot Chili Peppers", "Nirvana", "The Local Train"
        )
    )

    fun forOption(option: TasteOption): List<String> = BY_OPTION[option].orEmpty()

    /** Artists for the chosen chips, taking turns between chips so every choice shows up early. */
    fun forTaste(options: Collection<TasteOption>, max: Int = 30): List<String> {
        val lists = TasteOption.entries.filter { it in options }.map { forOption(it) }
            .ifEmpty { listOf(forOption(TasteOption.BOLLYWOOD), forOption(TasteOption.ENGLISH)) }
        val out = LinkedHashSet<String>()
        val longest = lists.maxOf { it.size }
        for (i in 0 until longest) {
            for (l in lists) l.getOrNull(i)?.let(out::add)
            if (out.size >= max) break
        }
        return out.take(max)
    }
}
