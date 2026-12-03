package com.audiofy.app.data.finder

import com.audiofy.app.data.model.OnlineSearchItem
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import java.text.Normalizer
import kotlin.math.abs

/** Version markers that make two recordings of "the same song" different files. */
enum class VersionTag(val label: String) {
    REMIX("Remix"), SLOWED("Slowed"), REVERB("Reverb"), SPED_UP("Sped up"), NIGHTCORE("Nightcore"),
    LIVE("Live"), ACOUSTIC("Acoustic"), INSTRUMENTAL("Instrumental"), COVER("Cover"), LOFI("Lo-fi"),
    EXTENDED("Extended"), MASHUP("Mashup"), KARAOKE("Karaoke"), EIGHT_D("8D"), BASS_BOOSTED("Bass boosted"),
    RADIO_EDIT("Radio edit"), EDIT("Edit")
}

data class RankedCandidate(val item: OnlineSearchItem, val score: Int)

/**
 * Picks the YouTube upload that is the *same recording* the reel used: version tags (remix, slowed,
 * sped up, live, feat. artists…) must agree, then title/artist overlap, duration and official-ness.
 */
object VersionMatcher {
    const val EXACT_THRESHOLD = 70

    private val TAG_PATTERNS = listOf(
        VersionTag.REMIX to Regex("""\bremix(ed)?\b|\brmx\b|\bflip\b|\bbootleg\b|\bvip\b""", RegexOption.IGNORE_CASE),
        VersionTag.SLOWED to Regex("""\bslowed\b""", RegexOption.IGNORE_CASE),
        VersionTag.REVERB to Regex("""\breverb\b""", RegexOption.IGNORE_CASE),
        VersionTag.SPED_UP to Regex("""\bsped[\s-]?up\b|\bspeed[\s-]?up\b""", RegexOption.IGNORE_CASE),
        VersionTag.NIGHTCORE to Regex("""\bnightcore\b""", RegexOption.IGNORE_CASE),
        VersionTag.LIVE to Regex("""\blive\b(?!\s*(?:forever|again|your|it|it up|my|on|like|without|life|while))""", RegexOption.IGNORE_CASE),
        VersionTag.ACOUSTIC to Regex("""\bacoustic\b|\bunplugged\b""", RegexOption.IGNORE_CASE),
        VersionTag.INSTRUMENTAL to Regex("""\binstrumental\b""", RegexOption.IGNORE_CASE),
        VersionTag.COVER to Regex("""\bcover\b""", RegexOption.IGNORE_CASE),
        VersionTag.LOFI to Regex("""\blo-?fi\b""", RegexOption.IGNORE_CASE),
        VersionTag.EXTENDED to Regex("""\bextended\b""", RegexOption.IGNORE_CASE),
        VersionTag.MASHUP to Regex("""\bmash-?up\b""", RegexOption.IGNORE_CASE),
        VersionTag.KARAOKE to Regex("""\bkaraoke\b""", RegexOption.IGNORE_CASE),
        VersionTag.EIGHT_D to Regex("""\b8d\b""", RegexOption.IGNORE_CASE),
        VersionTag.BASS_BOOSTED to Regex("""\bbass[\s-]?boost(ed)?\b""", RegexOption.IGNORE_CASE),
        VersionTag.RADIO_EDIT to Regex("""\bradio edit\b""", RegexOption.IGNORE_CASE),
        VersionTag.EDIT to Regex("""\bedit\b""", RegexOption.IGNORE_CASE)
    )
    private val FEAT = Regex("""\b(?:feat\.?|ft\.?|featuring|with)\s+([^()\[\]\-|]+)""", RegexOption.IGNORE_CASE)
    private val REMIXER = Regex("""[(\[]\s*([^()\[\]]+?)\s+(?:remix|rmx|flip|edit)\s*[)\]]""", RegexOption.IGNORE_CASE)
    private val BRACKETS = Regex("""[(\[][^)\]]*[)\]]""")
    private val NOISE_WORDS = setOf(
        "official", "audio", "video", "music", "lyric", "lyrics", "visualizer", "hd", "hq", "4k", "the", "a",
        "topic", "full", "song", "mv", "m", "v", "version", "original", "mix", "prod", "by"
    )

    fun tags(text: String): Set<VersionTag> {
        val found = TAG_PATTERNS.filter { (_, re) -> re.containsMatchIn(text) }.map { it.first }.toMutableSet()
        if (VersionTag.RADIO_EDIT in found) found.remove(VersionTag.EDIT)
        return found
    }

    fun remixer(text: String): String? = REMIXER.find(text)?.groupValues?.get(1)?.let(::normalize)

    fun featuredArtists(text: String): Set<String> = FEAT.findAll(text)
        .flatMap { it.groupValues[1].split(",", "&", " and ", " x ") }
        .map(::normalize).filter { it.isNotBlank() }.toSet()

    fun normalize(s: String): String = Normalizer.normalize(s.lowercase(), Normalizer.Form.NFKD)
        .replace(Regex("""\p{M}"""), "")
        .replace(Regex("""[^\p{L}\p{N}\s]"""), " ")
        .replace(Regex("""\s+"""), " ").trim()

    private fun words(s: String): Set<String> = normalize(s).split(' ').filter { it.isNotBlank() && it !in NOISE_WORDS }.toSet()

    private fun overlap(a: Set<String>, b: Set<String>): Double =
        if (a.isEmpty() || b.isEmpty()) 0.0 else a.intersect(b).size.toDouble() / a.size

    /** 0..100-ish; higher = more likely the same recording. */
    fun score(song: IdentifiedSong, candidate: OnlineSearchItem, expectedDurationMs: Long = 0L): Int {
        val wantTags = tags(song.title)
        val haveTags = tags(candidate.title)
        val baseTitle = words(song.title.replace(BRACKETS, " "))
        val candWords = words(candidate.title + " " + candidate.subtitle)
        val artistWords = words(song.artist)

        var score = 0.0
        score += overlap(baseTitle, candWords) * 50
        score += overlap(artistWords, candWords) * 25

        // Version agreement is what separates "the song" from "the right recording of the song"
        for (t in wantTags) if (t !in haveTags) score -= 18
        for (t in haveTags) if (t !in wantTags) score -= when (t) {
            VersionTag.KARAOKE, VersionTag.COVER, VersionTag.INSTRUMENTAL -> 40
            VersionTag.EDIT, VersionTag.EXTENDED, VersionTag.RADIO_EDIT -> 8
            else -> 22
        }
        val wantRemixer = remixer(song.title)
        if (wantRemixer != null) {
            score += if (words(wantRemixer).all { it in candWords }) 10 else -15
        }
        val wantFeat = featuredArtists(song.title) + featuredArtists(song.artist)
        if (wantFeat.isNotEmpty()) {
            val featWords = wantFeat.flatMap { words(it) }.toSet()
            score += overlap(featWords, candWords) * 10
        }

        if (expectedDurationMs > 0 && candidate.durationMs > 0) {
            val diff = abs(candidate.durationMs - expectedDurationMs)
            score += when {
                diff <= 4_000 -> 10.0
                diff <= 12_000 -> 4.0
                diff >= 60_000 -> -10.0
                else -> 0.0
            }
        }
        val channel = candidate.subtitle.lowercase()
        if (channel.endsWith("- topic") || "official" in channel || "vevo" in channel) score += 6
        if (Regex("""\breaction\b|\btutorial\b|\bguitar lesson\b|\bpiano\b""", RegexOption.IGNORE_CASE)
                .containsMatchIn(candidate.title) && !Regex("""piano""", RegexOption.IGNORE_CASE).containsMatchIn(song.title)
        ) score -= 30
        return score.toInt()
    }

    fun rank(song: IdentifiedSong, candidates: List<OnlineSearchItem>, expectedDurationMs: Long = 0L): List<RankedCandidate> =
        candidates.distinctBy { it.id }
            .map { RankedCandidate(it, score(song, it, expectedDurationMs)) }
            .sortedByDescending { it.score }

    fun badges(song: IdentifiedSong): List<String> {
        val t = tags(song.title)
        val out = mutableListOf<String>()
        val rx = remixer(song.title)
        when {
            VersionTag.REMIX in t && rx != null -> out += "Remix by ${rx.replaceFirstChar { it.titlecase() }}"
            VersionTag.REMIX in t -> out += "Remix"
        }
        t.filter { it != VersionTag.REMIX }.forEach { out += it.label }
        featuredArtists(song.title).forEach { out += "feat. ${it.split(' ').joinToString(" ") { w -> w.replaceFirstChar { c -> c.titlecase() } }}" }
        if (out.isEmpty()) out += "Original"
        return out
    }
}

/** Reads the song a platform credits on a video: YouTube's "Music" section, Instagram's audio label. */
object PlatformCredits {
    private val ORIGINAL_AUDIO = Regex("""original (audio|sound)|son original|audio original""", RegexOption.IGNORE_CASE)

    /** YouTube InnerTube `next` response → credited song, if the video lists one. */
    fun parseYouTubeMusicCredit(root: JsonElement): IdentifiedSong? {
        val rows = mutableMapOf<String, String>()
        fun text(e: JsonElement?): String? {
            (e as? JsonPrimitive)?.contentOrNull?.let { return it }
            val o = e as? JsonObject ?: return null
            (o["simpleText"] as? JsonPrimitive)?.contentOrNull?.let { return it }
            (o["content"] as? JsonPrimitive)?.contentOrNull?.let { return it }
            return (o["runs"] as? JsonArray)?.joinToString("") { ((it as? JsonObject)?.get("text") as? JsonPrimitive)?.contentOrNull.orEmpty() }
        }
        fun walk(e: JsonElement) {
            when (e) {
                is JsonObject -> {
                    (e["infoRowRenderer"] as? JsonObject)?.let { row ->
                        val label = text(row["title"])?.trim()?.lowercase()
                        val value = (text(row["defaultMetadata"]) ?: text(row["expandedMetadata"]))?.trim()
                        if (label != null && !value.isNullOrBlank() && label !in rows) rows[label] = value
                    }
                    // Newer layout: videoAttributeViewModel { title, subtitle } inside the music section
                    (e["videoAttributeViewModel"] as? JsonObject)?.let { vm ->
                        val title = text(vm["title"])
                        val subtitle = text(vm["subtitle"])
                        if (!title.isNullOrBlank() && "song" !in rows) {
                            rows["song"] = title
                            if (!subtitle.isNullOrBlank()) rows["artist"] = subtitle
                            text(vm["secondarySubtitle"])?.takeIf { it.isNotBlank() }?.let { rows["album"] = it }
                        }
                    }
                    e.values.forEach(::walk)
                }
                is JsonArray -> e.forEach(::walk)
                else -> Unit
            }
        }
        walk(root)
        val song = rows["song"] ?: return null
        if (ORIGINAL_AUDIO.containsMatchIn(song)) return null
        return IdentifiedSong(title = song, artist = rows["artist"].orEmpty(), album = rows["album"].orEmpty())
    }

    /**
     * What the reel's embed page tells us.
     * [credit] is set only for a real, credited song; [originalAudio] is true when Instagram itself says
     * the reel uses the creator's own sound.
     */
    data class InstagramReel(
        val credit: IdentifiedSong?,
        val videoUrl: String?,
        val caption: String = "",
        val originalAudio: Boolean = false
    )

    // The embed page nests JSON inside JS strings, so keys/values may be escaped 1–3 levels deep.
    private val IG_ATTRIBUTION = Regex("""clips_music_attribution_info[\\"]*\s*:\s*(\{.*?\})""")
    private val IG_VIDEO_URL = Regex("""video_url[\\"]*\s*:\s*[\\"]*(https[^"]*?)\\*"""")
    private val IG_CAPTION = Regex("""<div class="Caption"[^>]*>(.*?)<div class="CaptionComments"""", RegexOption.DOT_MATCHES_ALL)
    private val IG_CAPTION_SHORT = Regex("""<div class="Caption"[^>]*>(.*?)</div>""", RegexOption.DOT_MATCHES_ALL)
    private val IG_USERNAME = Regex("""<a class="CaptionUsername"[^>]*>.*?</a>""", RegexOption.DOT_MATCHES_ALL)

    /** Instagram public embed page HTML → credited song, direct video URL and caption (all best effort). */
    fun parseInstagramEmbed(html: String): InstagramReel {
        var originalAudio = false
        val credit = IG_ATTRIBUTION.find(html)?.groupValues?.get(1)?.let { raw ->
            // Peel escaping only until the keys are bare JSON, then read each value with the
            // escape-aware regex and unescape that value alone. Unescaping the whole object
            // first would turn an escaped quote inside a song name into a bare one.
            val obj = peelToJsonLevel(raw)
            fun field(name: String) = Regex(""""$name"\s*:\s*"((?:[^"\\]|\\.)*)"""").find(obj)?.groupValues?.get(1)?.let(::unescapeOnce)
            val song = field("song_name")
            val artist = field("artist_name")
            originalAudio = Regex(""""uses_original_audio"\s*:\s*true""").containsMatchIn(obj) ||
                (song != null && ORIGINAL_AUDIO.containsMatchIn(song))
            if (song.isNullOrBlank() || originalAudio) null else IdentifiedSong(title = song, artist = artist.orEmpty())
        }
        val video = IG_VIDEO_URL.find(html)?.groupValues?.get(1)?.let(::deepUnescape)
        val caption = (IG_CAPTION.find(html) ?: IG_CAPTION_SHORT.find(html))?.groupValues?.get(1)?.let { inner ->
            decodeHtml(
                inner.replace(IG_USERNAME, " ")
                    .replace(Regex("""<br\s*/?>"""), "\n")
                    .replace(Regex("""<[^>]+>"""), " ")
            ).replace(Regex("""[ \t]+"""), " ").trim()
        }.orEmpty()
        return InstagramReel(credit, video?.takeIf { it.startsWith("http") }, caption, originalAudio)
    }

    /**
     * Reel/post shortcode from a canonical link. App share links (`/share/reel/<token>`) carry a
     * share token, not the shortcode, so they return null and the caller follows the redirect.
     */
    fun instagramShortcode(url: String): String? =
        Regex("""instagram\.com/(?:(?!share/)[^/]+/)?(?:reel|reels|p|tv)/([A-Za-z0-9_-]+)""").find(url)?.groupValues?.get(1)

    private val BARE_KEY = Regex("""(?:^|[^\\])"[a-z_]+"\s*:""")

    /** Undoes one escaping level at a time (max 5) until a `"key":` appears unescaped. */
    internal fun peelToJsonLevel(input: String): String {
        var s = input
        repeat(5) {
            if ('\\' !in s || BARE_KEY.containsMatchIn(s)) return s
            s = unescapeOnce(s)
        }
        return s
    }

    /** Undoes JSON string escaping repeatedly (max 5 passes) until no backslash escapes are left. */
    fun deepUnescape(input: String): String {
        var s = input
        repeat(5) {
            if ('\\' !in s) return s
            s = unescapeOnce(s)
        }
        return s
    }

    internal fun unescapeOnce(s: String): String {
        val out = StringBuilder(s.length)
        var i = 0
        while (i < s.length) {
            val c = s[i]
            if (c != '\\' || i + 1 >= s.length) {
                out.append(c); i++; continue
            }
            when (val n = s[i + 1]) {
                'u' -> {
                    val hex = s.substring(i + 2, minOf(s.length, i + 6))
                    val code = if (hex.length == 4) hex.toIntOrNull(16) else null
                    if (code != null) { out.append(code.toChar()); i += 6 } else { out.append(n); i += 2 }
                }
                'n' -> { out.append('\n'); i += 2 }
                't' -> { out.append('\t'); i += 2 }
                'r' -> { out.append('\r'); i += 2 }
                else -> { out.append(n); i += 2 } // \/ \" \\ and anything else: keep the character
            }
        }
        return out.toString()
    }

    private val HTML_ENTITY = Regex("""&(#x[0-9a-fA-F]+|#\d+|amp|lt|gt|quot|apos|nbsp);""")

    private fun decodeHtml(s: String): String = HTML_ENTITY.replace(s) { m ->
        val e = m.groupValues[1]
        when {
            e.startsWith("#x") -> e.drop(2).toIntOrNull(16)?.let { String(Character.toChars(it)) } ?: m.value
            e.startsWith("#") -> e.drop(1).toIntOrNull()?.let { String(Character.toChars(it)) } ?: m.value
            e == "amp" -> "&"
            e == "lt" -> "<"
            e == "gt" -> ">"
            e == "quot" -> "\""
            e == "apos" -> "'"
            e == "nbsp" -> " "
            else -> m.value
        }
    }
}

/**
 * Turns a reel caption or a Short's title into a search query for "possible songs":
 * drops links, @mentions, emoji and generic hashtags (#reels, #viral…), keeps the words.
 */
object CaptionQuery {
    private val GENERIC_TAGS = setOf(
        "reels", "reel", "reelsinstagram", "reelitfeelit", "instareels", "instagram", "insta", "instagood", "instadaily",
        "viral", "viralreels", "viralvideo", "viralvideos", "trending", "trendingreels", "trend", "fyp", "fy", "fypage",
        "foryou", "foryoupage", "explore", "explorepage", "love", "music", "song", "songs", "status",
        "whatsappstatus", "shorts", "short", "youtubeshorts", "ytshorts", "shortsvideo", "video", "videos", "like",
        "likes", "likeforlikes", "follow", "followme", "followforfollowback", "tiktok", "edit", "edits", "aesthetic",
        "vibes", "vibe", "lyrics", "lyric", "new", "newsong", "latest", "hd", "4k", "subscribe", "share", "comment",
        "photography", "photooftheday", "reelkarofeelkaro", "feelkaroreelkaro", "reelsvideo", "reelsviral"
    )

    /** A short query (max 8 words) or null when nothing useful is left. */
    fun from(text: String?): String? {
        if (text.isNullOrBlank()) return null
        val words = mutableListOf<String>()
        val seen = mutableSetOf<String>()
        val cleaned = text
            .replace(Regex("""https?://\S+"""), " ")
            .replace(Regex("""@[\w.]+"""), " ")
        for (raw in cleaned.split(Regex("""\s+"""))) {
            val isTag = raw.startsWith("#")
            val word = raw.trimStart('#').filter { it.isLetterOrDigit() || it == '\'' || it == '-' }.trim('-', '\'')
            if (word.isBlank()) continue
            val key = word.lowercase()
            if (isTag && key in GENERIC_TAGS) continue
            if (!seen.add(key)) continue
            words += word
            if (words.size == 8) break
        }
        return words.joinToString(" ").takeIf { it.length >= 3 }
    }
}
