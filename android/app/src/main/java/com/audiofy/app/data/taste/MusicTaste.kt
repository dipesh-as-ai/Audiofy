package com.audiofy.app.data.taste

import com.audiofy.app.data.recs.ExploreCategory
import com.audiofy.app.data.recs.SongCategory
import com.audiofy.app.data.recs.TasteLanguage

/**
 * One chip of the taste picker: a language. Each maps to the [TasteLanguage] that decides which songs
 * may be suggested, and (where there is one) the Explore chip for it.
 * Names are stored, so they never change (genre chips from 2.4.0 are simply dropped when read).
 */
enum class TasteOption(
    val label: String,
    val language: SongCategory,
    val tasteLanguage: TasteLanguage,
    val explore: ExploreCategory? = null
) {
    BOLLYWOOD("Hindi / Bollywood", SongCategory.HINDI, TasteLanguage.HINDI, ExploreCategory.BOLLYWOOD),
    PUNJABI("Punjabi", SongCategory.PUNJABI, TasteLanguage.PUNJABI, ExploreCategory.PUNJABI),
    SOUTH("South Indian", SongCategory.SOUTH, TasteLanguage.SOUTH),
    ENGLISH("International / English", SongCategory.ENGLISH, TasteLanguage.INTERNATIONAL, ExploreCategory.POP),
    KPOP("K-Pop", SongCategory.KPOP, TasteLanguage.KPOP, ExploreCategory.KPOP),
    JAPANESE("Japanese / Anime", SongCategory.JAPANESE, TasteLanguage.JAPANESE)
}

/** What the user told the taste picker. Empty = skipped (or never asked). */
data class MusicTaste(
    val options: Set<TasteOption> = emptySet(),
    val artists: List<String> = emptyList()
) {
    val isEmpty: Boolean get() = options.isEmpty() && artists.isEmpty()

    /** Song categories of the languages picked (Hindi, Punjabi …), for recommendations. */
    val languages: Set<SongCategory> get() = options.mapTo(LinkedHashSet()) { it.language }

    /** The languages picked: every suggestion must be in one of these. */
    val tasteLanguages: Set<TasteLanguage> get() = options.mapTo(LinkedHashSet()) { it.tasteLanguage }

    /** Explore chips for the languages picked, picker order. */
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
            "Harrdy Sandhu", "Babbu Maan", "Jassa Dhillon", "Ammy Virk"
        ),
        TasteOption.SOUTH to listOf(
            "Anirudh Ravichander", "Sid Sriram", "Devi Sri Prasad", "Thaman S", "Yuvan Shankar Raja",
            "Chinmayi", "Harris Jayaraj", "G. V. Prakash", "Dhanush", "Vijay Antony"
        ),
        TasteOption.ENGLISH to listOf(
            "Taylor Swift", "The Weeknd", "Ed Sheeran", "Billie Eilish", "Dua Lipa", "Justin Bieber",
            "Ariana Grande", "Bruno Mars", "Coldplay", "Olivia Rodrigo", "Post Malone", "Sabrina Carpenter"
        ),
        TasteOption.KPOP to listOf(
            "BTS", "BLACKPINK", "Stray Kids", "NewJeans", "TWICE", "SEVENTEEN", "Jungkook", "LE SSERAFIM", "IVE", "aespa"
        ),
        TasteOption.JAPANESE to listOf(
            "YOASOBI", "Yorushika", "Kenshi Yonezu", "Aimer", "Official HIGE DANDism", "Ado", "RADWIMPS", "King Gnu", "Eve", "Fujii Kaze"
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
