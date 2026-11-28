package com.audiofy.app.data.explore

import com.audiofy.app.data.importer.SpotifyEmbedClient
import com.audiofy.app.data.model.ExploreDiscoveryBundle
import com.audiofy.app.data.model.ExploreTrackHighlight
import com.audiofy.app.data.model.MusicBlogPost
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import org.w3c.dom.Element
import org.xml.sax.InputSource
import java.io.StringReader
import java.net.URLEncoder
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton
import javax.xml.parsers.DocumentBuilderFactory

@Singleton
class ExploreDiscoveryClient @Inject constructor(
    private val httpClient: OkHttpClient,
    private val json: Json,
    private val spotifyEmbedClient: SpotifyEmbedClient
) {
    private data class ItunesTrackInfo(
        val coverUrl: String,
        val durationMs: Long
    )

    private val trackInfoCache = ConcurrentHashMap<String, ItunesTrackInfo>()

    suspend fun fetchAllDiscoveryRows(): ExploreDiscoveryBundle = coroutineScope {
        val mostPlayedDef = async(Dispatchers.IO) { runCatching { fetchMostPlayedOnSpotify(20) }.getOrDefault(emptyList()) }
        val favoritesDef = async(Dispatchers.IO) { runCatching { fetchAllTimeFavorites(20) }.getOrDefault(emptyList()) }
        val underratedDef = async(Dispatchers.IO) { runCatching { fetchUnderratedGems(20) }.getOrDefault(emptyList()) }
        val blogsDef = async(Dispatchers.IO) { runCatching { fetchPopularMusicBlogs(16) }.getOrDefault(emptyList()) }

        ExploreDiscoveryBundle(
            mostPlayedOnSpotify = mostPlayedDef.await(),
            allTimeFavorites = favoritesDef.await(),
            underratedGems = underratedDef.await(),
            blogHighlights = blogsDef.await()
        )
    }

    suspend fun fetchMostPlayedOnSpotify(limit: Int = 20): List<ExploreTrackHighlight> = withContext(Dispatchers.IO) {
        val html = fetchUrl(KWORB_SPOTIFY_SONGS_URL) ?: return@withContext emptyList()
        val parsed = parseKworbMostPlayed(html, limit)
        enrichTrackHighlights(parsed)
    }

    suspend fun fetchAllTimeFavorites(limit: Int = 20): List<ExploreTrackHighlight> =
        fetchInterleavedSpotifyPlaylists(
            playlists = ALL_TIME_FAVORITE_PLAYLISTS,
            limit = limit,
            idPrefix = "fav"
        )

    suspend fun fetchUnderratedGems(limit: Int = 20): List<ExploreTrackHighlight> =
        fetchInterleavedSpotifyPlaylists(
            playlists = UNDERRATED_GEM_PLAYLISTS,
            limit = limit,
            idPrefix = "und"
        )

    suspend fun fetchPopularMusicBlogs(limit: Int = 16): List<MusicBlogPost> = coroutineScope {
        val perFeed = BLOG_FEEDS.map { feed ->
            async(Dispatchers.IO) {
                runCatching {
                    val xml = fetchUrl(feed.url) ?: return@runCatching emptyList<MusicBlogPost>()
                    parseBlogRss(xml = xml, sourceName = feed.sourceName, maxItems = 6)
                }.getOrDefault(emptyList())
            }
        }.awaitAll()

        val interleaved = mutableListOf<MusicBlogPost>()
        val maxSize = perFeed.maxOfOrNull { it.size } ?: 0
        for (i in 0 until maxSize) {
            for (list in perFeed) {
                if (i < list.size) interleaved += list[i]
            }
        }
        val capped = interleaved.take(limit)
        val semaphore = Semaphore(4)
        capped.map { post ->
            async(Dispatchers.IO) {
                if (post.coverUrl.isNotBlank()) return@async post
                semaphore.withPermit {
                    val info = lookupItunesInfo(post.artistName, post.trackTitle)
                    if (info != null && info.coverUrl.isNotBlank()) {
                        post.copy(coverUrl = info.coverUrl)
                    } else post
                }
            }
        }.awaitAll()
    }

    private suspend fun fetchInterleavedSpotifyPlaylists(
        playlists: List<Pair<String, String>>,
        limit: Int,
        idPrefix: String
    ): List<ExploreTrackHighlight> = coroutineScope {
        val lists = playlists.map { (playlistId, badge) ->
            async(Dispatchers.IO) {
                runCatching {
                    val url = "https://open.spotify.com/playlist/$playlistId"
                    val meta = spotifyEmbedClient.extractMetadata(url, enrichTrackCovers = false)
                    meta.tracks.take(12).map { track ->
                        ExploreTrackHighlight(
                            id = track.trackId.ifBlank { "${idPrefix}_${playlistId}_${track.index}" },
                            title = track.title,
                            artist = track.artist,
                            badgeLabel = badge,
                            subtitle = track.artist,
                            coverUrl = track.coverUrl,
                            durationMs = track.durationMs,
                            sourceUrl = track.trackUrl,
                            rank = track.index
                        )
                    }
                }.getOrDefault(emptyList())
            }
        }.awaitAll()

        val interleaved = mutableListOf<ExploreTrackHighlight>()
        val seen = HashSet<String>()
        val maxLen = lists.maxOfOrNull { it.size } ?: 0
        for (i in 0 until maxLen) {
            for (bucket in lists) {
                val item = bucket.getOrNull(i) ?: continue
                val key = "${item.title.lowercase(Locale.US)}::${item.artist.lowercase(Locale.US)}"
                if (seen.add(key)) {
                    interleaved += item.copy(rank = interleaved.size + 1)
                }
                if (interleaved.size >= limit) break
            }
            if (interleaved.size >= limit) break
        }
        enrichTrackHighlights(interleaved)
    }

    private suspend fun enrichTrackHighlights(items: List<ExploreTrackHighlight>): List<ExploreTrackHighlight> =
        coroutineScope {
            val semaphore = Semaphore(4)
            items.map { item ->
                async(Dispatchers.IO) {
                    val needsCover = item.coverUrl.isBlank() || item.coverUrl.contains("scdn.co/image/ab67706f")
                    if (!needsCover && item.durationMs > 0L) return@async item
                    semaphore.withPermit {
                        val info = lookupItunesInfo(item.artist, item.title) ?: return@withPermit item
                        item.copy(
                            coverUrl = if (info.coverUrl.isNotBlank()) info.coverUrl else item.coverUrl,
                            durationMs = if (item.durationMs > 0L) item.durationMs else info.durationMs
                        )
                    }
                }
            }.awaitAll()
        }

    private fun lookupItunesInfo(artist: String, title: String): ItunesTrackInfo? {
        val cleanQuery = "$artist $title".trim()
        if (cleanQuery.isBlank()) return null
        trackInfoCache[cleanQuery.lowercase(Locale.US)]?.let { return it }

        val encoded = URLEncoder.encode(cleanQuery, "UTF-8")
        val raw = fetchUrl("https://itunes.apple.com/search?term=$encoded&media=music&limit=1") ?: return null
        val first = runCatching {
            val root = json.parseToJsonElement(raw).jsonObject
            root["results"]?.asArr()?.firstOrNull()?.asObj()
        }.getOrNull() ?: return null

        val cover = first.str("artworkUrl100").orEmpty()
            .replace("100x100bb", "600x600bb")
        val duration = first.long("trackTimeMillis") ?: 0L
        val info = ItunesTrackInfo(coverUrl = cover, durationMs = duration)
        trackInfoCache[cleanQuery.lowercase(Locale.US)] = info
        return info
    }

    private fun fetchUrl(url: String): String? = runCatching {
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", SpotifyEmbedClient.DEFAULT_USER_AGENT)
            .build()
        httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return null
            resp.body?.string()
        }
    }.getOrNull()

    companion object {
        private const val KWORB_SPOTIFY_SONGS_URL = "https://kworb.net/spotify/songs.html"

        private val ALL_TIME_FAVORITE_PLAYLISTS = listOf(
            "37i9dQZF1DXbTxeAdrVG2l" to "All Out 90s",
            "37i9dQZF1DX4o1oenSJRJd" to "All Out 2000s",
            "37i9dQZF1DX1spT6G94GFC" to "80s Classics"
        )

        private val UNDERRATED_GEM_PLAYLISTS = listOf(
            "37i9dQZF1DX2Nc3B70tvx0" to "Indie's Top 50",
            "37i9dQZF1DX2sUQwD7tbmL" to "Indie Gems"
        )

        private data class BlogFeed(val sourceName: String, val url: String)

        private val BLOG_FEEDS = listOf(
            BlogFeed("Stereogum", "https://www.stereogum.com/category/music/feed/"),
            BlogFeed("Pitchfork", "https://pitchfork.com/feed/feed-news/rss"),
            BlogFeed("NME", "https://www.nme.com/news/music/feed"),
            BlogFeed("Consequence", "https://consequence.net/feed/")
        )

        private val KWORB_ROW_REGEX = Regex(
            """<tr[^>]*>\s*<td class="text"><div>(.*?)</div></td>\s*<td[^>]*>([^<]+)</td>\s*<td[^>]*>([^<]+)</td>""",
            setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE)
        )

        private val HTML_TAG_REGEX = Regex("<[^>]+>")
        private val IMG_SRC_REGEX = Regex("""<img[^>]+src=["']([^"']+)["']""", RegexOption.IGNORE_CASE)

        fun parseKworbMostPlayed(html: String, limit: Int = 25): List<ExploreTrackHighlight> {
            val out = mutableListOf<ExploreTrackHighlight>()
            KWORB_ROW_REGEX.findAll(html).take(limit).forEachIndexed { idx, match ->
                val rawArtistTitle = decodeHtmlEntities(match.groupValues[1].replace(HTML_TAG_REGEX, "")).trim()
                val rawTotalStreams = match.groupValues[2].replace(",", "").trim().toLongOrNull() ?: 0L
                val dashPos = rawArtistTitle.indexOf(" - ")
                val artist = if (dashPos > 0) rawArtistTitle.substring(0, dashPos).trim() else "Various Artists"
                val title = if (dashPos > 0) rawArtistTitle.substring(dashPos + 3).trim() else rawArtistTitle
                if (title.isBlank()) return@forEachIndexed

                val streamsBadge = formatCompactStreams(rawTotalStreams)
                val stableId = "kworb_${idx + 1}_${(artist + title).hashCode()}"
                out += ExploreTrackHighlight(
                    id = stableId,
                    title = title,
                    artist = artist,
                    badgeLabel = streamsBadge.ifBlank { "Top Streamed" },
                    subtitle = "$artist • $streamsBadge",
                    rank = idx + 1
                )
            }
            return out
        }

        fun parseBlogRss(xml: String, sourceName: String, maxItems: Int = 8): List<MusicBlogPost> {
            val factory = DocumentBuilderFactory.newInstance().apply {
                isNamespaceAware = false
                runCatching { setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
            }
            val doc = factory.newDocumentBuilder().parse(InputSource(StringReader(xml)))
            val itemNodes = doc.getElementsByTagName("item")
            val out = mutableListOf<MusicBlogPost>()
            for (i in 0 until itemNodes.length) {
                if (out.size >= maxItems) break
                val el = itemNodes.item(i) as? Element ?: continue
                val headline = decodeHtmlEntities(el.firstChildText("title")).trim()
                val link = el.firstChildText("link").trim()
                if (headline.isBlank() || link.isBlank()) continue

                val pubDate = el.firstChildText("pubDate")
                    .substringBefore(" +")
                    .substringBefore(" GMT")
                    .take(16)
                    .trim()

                val coverUrl = extractRssImageUrl(el)
                val (artist, track) = extractBlogArtistAndTrack(headline)

                out += MusicBlogPost(
                    id = "${sourceName}_${link.hashCode()}",
                    sourceName = sourceName,
                    headline = headline,
                    trackTitle = track,
                    artistName = artist,
                    articleUrl = link,
                    coverUrl = coverUrl,
                    publishedLabel = pubDate
                )
            }
            return out
        }

        /**
         * Parses headlines like:
         * - Double Virgo – “City Zen”
         * - Artist Shares New Song “Title”
         * - Artist Releases ‘Title’
         */
        fun extractBlogArtistAndTrack(headline: String): Pair<String, String> {
            val clean = headline.trim()
            val dashSplit = Regex("""^(.+?)\s+[–—-]\s+[“"'‘](.+?)[”"'’]""").find(clean)
            if (dashSplit != null) {
                return dashSplit.groupValues[1].trim() to dashSplit.groupValues[2].trim()
            }

            val quoteMatch = Regex("""[“"]([^”"]+)[”"]""").find(clean)
            if (quoteMatch != null) {
                val track = quoteMatch.groupValues[1].trim()
                val beforeQuote = clean.substring(0, quoteMatch.range.first).trim()
                val artist = beforeQuote
                    .replace(
                        Regex(
                            """\s+(?:shares?|drops?|releases?|unveils?|debuts?|delivers?|recruits?.*|announces?.*|with\s+new\s+song|new\s+(?:song|single|track|album)|for\s+new\s+song).*$""",
                            RegexOption.IGNORE_CASE
                        ),
                        ""
                    )
                    .trim(':', ' ', '-', '–', '’', '\'')
                    .ifBlank { "New Release" }
                return artist to track
            }

            val listenPrefix = clean.removePrefix("Listen To ").removePrefix("Listen to ").trim()
            return "" to listenPrefix
        }

        private fun formatCompactStreams(streams: Long): String {
            if (streams <= 0L) return ""
            return when {
                streams >= 1_000_000_000L -> String.format(Locale.US, "%.2fB plays", streams / 1_000_000_000.0)
                streams >= 1_000_000L -> String.format(Locale.US, "%.0fM plays", streams / 1_000_000.0)
                else -> "$streams plays"
            }
        }

        private fun extractRssImageUrl(item: Element): String {
            for (tag in listOf("media:content", "media:thumbnail", "enclosure")) {
                val nodes = item.getElementsByTagName(tag)
                for (j in 0 until nodes.length) {
                    val mediaEl = nodes.item(j) as? Element ?: continue
                    val url = mediaEl.getAttribute("url").trim()
                    if (url.startsWith("http")) return url
                }
            }
            val descHtml = item.firstChildText("description") + " " + item.firstChildText("content:encoded")
            return IMG_SRC_REGEX.find(descHtml)?.groupValues?.getOrNull(1).orEmpty()
        }

        private fun Element.firstChildText(tag: String): String {
            val nodes = getElementsByTagName(tag)
            return if (nodes.length > 0) nodes.item(0).textContent.orEmpty() else ""
        }

        private fun decodeHtmlEntities(raw: String): String = raw
            .replace("&amp;", "&")
            .replace("&#39;", "'")
            .replace("&apos;", "'")
            .replace("&#8217;", "’")
            .replace("&#8216;", "‘")
            .replace("&#8220;", "“")
            .replace("&#8221;", "”")
            .replace("&#8211;", "–")
            .replace("&quot;", "\"")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
    }
}

private fun JsonElement.asObj(): JsonObject? = this as? JsonObject
private fun JsonElement.asArr(): JsonArray? = this as? JsonArray
private fun JsonObject.str(key: String): String? = this[key]?.jsonPrimitive?.contentOrNull
private fun JsonObject.long(key: String): Long? = this[key]?.jsonPrimitive?.longOrNull
