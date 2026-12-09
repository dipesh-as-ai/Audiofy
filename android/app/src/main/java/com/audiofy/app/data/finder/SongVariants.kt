package com.audiofy.app.data.finder

import com.audiofy.app.data.recs.RecKeys
import com.audiofy.app.data.search.TextMatch
import com.audiofy.app.data.storage.TrackTextHeuristics

/**
 * Tells "the song" apart from fan re-uploads of it (slowed, reverb, sped up, nightcore, 8D, lo-fi flips).
 *
 * Recommendations use it two ways: similar-song lists and Explore drop these re-uploads, and the
 * player's "Other versions" row collects them on purpose. Pure, unit-tested.
 */
object SongVariants {

    /** Tags that mean "the same recording, re-edited by an uploader" rather than a different song. */
    val SPEED_VARIANTS = setOf(
        VersionTag.SLOWED, VersionTag.REVERB, VersionTag.SPED_UP,
        VersionTag.NIGHTCORE, VersionTag.EIGHT_D, VersionTag.BASS_BOOSTED
    )

    // A lo-fi *flip of a song* ("Kesariya (Lofi)", "Tum Hi Ho - Lofi", "Kesariya lofi mix") is a variant;
    // a lo-fi *genre* track ("lofi hip hop beats to study to") is not.
    private val LOFI_FLIP = Regex(
        """[(\[][^)\]]*\blo-?fi\b[^)\]]*[)\]]""" +
            """|[-–—|:]\s*lo-?fi\b""" +
            """|\blo-?fi\s+(?:version|flip|mix|remix|cover|edit)\b""" +
            """|\S\s+lo-?fi\s*$""",
        RegexOption.IGNORE_CASE
    )
    private val LOFI_GENRE = Regex("""\blo-?fi\s+(?:hip[\s-]?hop|beats?|girl|chill|study|jazz|radio)\b""", RegexOption.IGNORE_CASE)

    private val UPLOADER_CHANNEL = Regex(
        """\bslowed\b|\breverb\b|\bsped[\s-]?up\b|\bspeed[\s-]?up\b|\bnightcore\b|\b8d\b|\bbass[\s-]?boost""",
        RegexOption.IGNORE_CASE
    )

    // Parts of a title that don't change which song it is.
    private val FEAT_BRACKET = Regex("""\s*[(\[]\s*(?:feat\.?|ft\.?|featuring|with)\s[^)\]]*[)\]]""", RegexOption.IGNORE_CASE)
    private val FEAT_TAIL = Regex("""\s+(?:feat\.?|ft\.?|featuring)\s.*$""", RegexOption.IGNORE_CASE)
    private val VARIANT_BRACKET = Regex(
        """\s*[(\[「【][^)\]」】]*(?:slowed|reverb|sped|speed|nightcore|8d|lo-?fi|bass|remaster(?:ed)?|live|acoustic|unplugged|instrumental|karaoke|cover|remix|version|edit)[^)\]」】]*[)\]」】]""",
        RegexOption.IGNORE_CASE
    )
    private val VARIANT_TAIL = Regex(
        """\s*(?:[-–—|:+]\s*|\s)(?:super\s+)?(?:slowed|reverb|sped[\s-]?up|speed[\s-]?up|nightcore|8d|lo-?fi|bass[\s-]?boost(?:ed)?|remaster(?:ed)?)\b.*$""",
        RegexOption.IGNORE_CASE
    )
    private val FROM_MOVIE = Regex("""\s*[-–—]\s*from\s+["'“‘].*$|\s*[(\[]\s*from\s+[^)\]]*[)\]]""", RegexOption.IGNORE_CASE)
    private val SEPARATOR = Regex("""\s+[-–—|]\s+""")

    /** True for slowed / reverb / sped-up / nightcore / 8D / bass-boosted / lo-fi re-uploads of a song. */
    fun isSpeedVariant(title: String): Boolean {
        if (VersionMatcher.tags(title).any { it in SPEED_VARIANTS }) return true
        return LOFI_FLIP.containsMatchIn(title) && !LOFI_GENRE.containsMatchIn(title)
    }

    /** True when the "artist" is really a re-upload channel ("Slowed Vibes", "Nightcore Hub"). */
    fun isUploaderChannel(artist: String): Boolean = UPLOADER_CHANNEL.containsMatchIn(artist)

    /** Either signal: the track is a re-upload rather than the song itself. */
    fun isReupload(title: String, artist: String): Boolean = isSpeedVariant(title) || isUploaderChannel(artist)

    /** A query that asks for variants on purpose ("kesariya slowed") turns the filtering off. */
    fun queryWantsVariant(query: String): Boolean = isSpeedVariant(query) || UPLOADER_CHANNEL.containsMatchIn(query)

    /**
     * Keys naming the song regardless of version or uploader. Usually one; a title written as
     * "Artist - Song" also yields the bare song so a re-upload still matches the original.
     */
    fun titleKeys(title: String): Set<String> {
        val base = strip(title)
        val keys = LinkedHashSet<String>()
        TextMatch.normalize(base).takeIf { it.isNotBlank() }?.let(keys::add)
        val sep = SEPARATOR.find(base)
        if (sep != null) {
            val after = TextMatch.normalize(base.substring(sep.range.last + 1))
            if (after.length >= 3) keys += after
        }
        if (keys.isEmpty()) TextMatch.normalize(title).takeIf { it.isNotBlank() }?.let(keys::add)
        return keys
    }

    /**
     * Keys naming one song by one artist, whatever the upload: "kesariya|arijit singh" matches "Kesariya" by
     * Arijit Singh and "Kesariya (From "Brahmastra")" by Pritam, Arijit Singh, but not a different "Stay" by
     * someone else. Artists named in the title ("Arijit Singh - Kesariya") count too. For a re-upload channel
     * (no real artist) the title alone is the key.
     */
    fun songKeys(title: String, artist: String): Set<String> {
        val titles = titleKeys(title)
        val artists = LinkedHashSet<String>()
        if (!isUploaderChannel(artist)) artists += RecKeys.artistKeys(artist)
        TrackTextHeuristics.splitArtistTitle(title)?.first?.let { artists += RecKeys.artistKeys(it) }
        if (artists.isEmpty()) return titles
        return titles.flatMapTo(LinkedHashSet()) { t -> artists.map { a -> "$t|$a" } }
    }

    /** The main key of [titleKeys]: the whole cleaned title. */
    fun baseTitleKey(title: String): String = titleKeys(title).firstOrNull().orEmpty()

    /** True when two titles name the same song (any version of it). */
    fun sameSong(a: String, b: String): Boolean {
        val ka = titleKeys(a)
        return ka.isNotEmpty() && titleKeys(b).any { it in ka }
    }

    /** Short label for a version: "Slowed", "Sped up", "Remix", "Live"… or "Original". */
    fun versionLabel(title: String): String {
        val tags = VersionMatcher.tags(title)
        if (VersionTag.SLOWED in tags && VersionTag.REVERB in tags) return "Slowed + Reverb"
        val order = listOf(
            VersionTag.SLOWED, VersionTag.SPED_UP, VersionTag.NIGHTCORE, VersionTag.REVERB, VersionTag.EIGHT_D,
            VersionTag.BASS_BOOSTED, VersionTag.REMIX, VersionTag.LIVE, VersionTag.ACOUSTIC, VersionTag.INSTRUMENTAL,
            VersionTag.COVER, VersionTag.KARAOKE, VersionTag.MASHUP, VersionTag.EXTENDED, VersionTag.RADIO_EDIT,
            VersionTag.LOFI, VersionTag.EDIT
        )
        order.firstOrNull { it in tags }?.let { return it.label }
        if (isSpeedVariant(title)) return VersionTag.LOFI.label
        return ORIGINAL
    }

    const val ORIGINAL = "Original"

    /**
     * (artist, title) of the song a re-upload is of: "XXXTENTACION - Moonlight (Slowed)" by
     * "Slowed Vibes" → ("XXXTENTACION", "Moonlight"). The artist is "" when the upload doesn't say.
     */
    fun originalOf(title: String, artist: String): Pair<String, String> {
        val channel = isUploaderChannel(artist) || TrackTextHeuristics.isUnknownArtist(artist)
        val split = if (channel) TrackTextHeuristics.splitArtistTitle(title) else null
        val realArtist = split?.first ?: if (channel) "" else artist
        val song = strip(split?.second ?: title).ifBlank { TrackTextHeuristics.searchTitle(title) }
        return realArtist to song
    }

    private fun strip(title: String): String {
        var t = TrackTextHeuristics.cleanTitle(title)
        repeat(3) { t = t.replace(VARIANT_BRACKET, "").replace(FEAT_BRACKET, "") }
        t = t.replace(FROM_MOVIE, "").replace(VARIANT_TAIL, "").replace(FEAT_TAIL, "")
        t = TrackTextHeuristics.searchTitle(t)
        return t.replace(Regex("""\s+"""), " ").trim().trim('-', '–', '—', '|', ':', '+', ' ')
    }
}
