package com.audiofy.app.data.recs

/**
 * The languages a listener picks in the taste picker. Every song Audiofy suggests (up next, similar
 * songs, Home, Explore) must be in one of the allowed languages ([LanguageRule]).
 */
enum class TasteLanguage(val label: String) {
    HINDI("Hindi / Bollywood"),
    PUNJABI("Punjabi"),
    SOUTH("South Indian"),
    INTERNATIONAL("International / English"),
    KPOP("K-Pop"),
    JAPANESE("Japanese / Anime");

    companion object {
        /** The language a song category belongs to; null for "can't tell". */
        fun of(category: SongCategory?): TasteLanguage? = when (category) {
            SongCategory.HINDI -> HINDI
            SongCategory.PUNJABI -> PUNJABI
            SongCategory.SOUTH -> SOUTH
            SongCategory.KPOP -> KPOP
            SongCategory.JAPANESE -> JAPANESE
            // Phonk, English and other Latin / Western music are all "International"
            SongCategory.ENGLISH, SongCategory.PHONK -> INTERNATIONAL
            SongCategory.OTHER, null -> null
        }
    }
}

/**
 * Which songs may be suggested, by language (pure, unit-tested).
 *
 * Home / Explore use the languages you picked. Up next and "Similar songs" also allow the language of
 * the song you chose to play, so an English song is followed by English songs even if you picked Hindi.
 * A song whose language can't be told takes the language of the song or search it came from.
 */
object LanguageRule {

    /**
     * Allowed languages: the ones you picked, the ones you mostly listen to ([listened]: languages with a
     * big share of your listening, so a picked "Hindi" doesn't hide the English you actually play), and
     * the playing song's. Empty means "no rule yet" (nothing to go on).
     */
    fun allowed(
        selected: Set<TasteLanguage>,
        playing: TasteLanguage? = null,
        listened: Collection<SongCategory> = emptyList()
    ): Set<TasteLanguage> {
        val base = selected + listened.mapNotNullTo(LinkedHashSet()) { TasteLanguage.of(it) }
        return if (playing != null) base + playing else base
    }

    /** Share of listening a language needs before it counts as one you listen to ([allowed]). */
    const val MAIN_LANGUAGE_SHARE = 0.25

    /** The song's language: its own clear signs, else the language of the song / search it came from. */
    fun languageOf(title: String, artist: String, context: SongCategory? = null): TasteLanguage? {
        val guess = SongCategories.classify(title, artist)
        return if (guess.strong) TasteLanguage.of(guess.category) else TasteLanguage.of(context) ?: TasteLanguage.of(guess.category)
    }

    /**
     * True when the song may be suggested. An empty [allowed] set allows everything. A song whose
     * language can't be told at all is left out once there is a rule.
     */
    fun keep(language: TasteLanguage?, allowed: Set<TasteLanguage>): Boolean =
        allowed.isEmpty() || (language != null && language in allowed)

    /**
     * The song (or, when it can't be told, the song it came from) must be in an allowed language. When the
     * source song's language can't be told either, songs that can't be told are kept: they are songs like
     * the one you chose, and dropping them all would leave nothing.
     */
    fun keep(title: String, artist: String, context: SongCategory?, allowed: Set<TasteLanguage>): Boolean {
        if (allowed.isEmpty()) return true
        val language = languageOf(title, artist, context)
        return if (language == null) TasteLanguage.of(context) == null else language in allowed
    }
}
