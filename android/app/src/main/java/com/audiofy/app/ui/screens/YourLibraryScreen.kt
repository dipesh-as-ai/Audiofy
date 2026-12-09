package com.audiofy.app.ui.screens

import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.heading
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Download
import com.audiofy.app.data.model.TrackSource
import com.audiofy.app.data.model.AlbumSummary
import com.audiofy.app.data.model.ArtistSummary
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.List
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.audiofy.app.data.local.PlaylistWithCount
import com.audiofy.app.data.local.TrackEntity
import com.audiofy.app.data.model.PlaylistSource
import com.audiofy.app.ui.components.ArtworkImage
import com.audiofy.app.ui.theme.ObsidianBg
import com.audiofy.app.ui.theme.ObsidianBorder
import com.audiofy.app.ui.theme.ObsidianSurface
import com.audiofy.app.ui.theme.ObsidianSurfaceElevated
import com.audiofy.app.ui.theme.OnAccent
import com.audiofy.app.ui.theme.PurpleDeep
import com.audiofy.app.ui.theme.PurpleGlow
import com.audiofy.app.ui.theme.PurplePrimary
import com.audiofy.app.ui.theme.PurpleSoft
import com.audiofy.app.ui.theme.TextPrimary
import com.audiofy.app.ui.theme.TextSecondary
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import com.audiofy.app.ui.glass.ArtTile
import com.audiofy.app.ui.glass.GlassCard
import com.audiofy.app.ui.glass.GlassCircleButton
import com.audiofy.app.ui.glass.GlassPill
import com.audiofy.app.ui.glass.GlassPlayBubble
import com.audiofy.app.ui.glass.ScreenHeader
import com.audiofy.app.ui.glass.glass
import com.audiofy.app.ui.theme.Aqua

/** Library filter chips: playlists imported from a link/search vs. playlists the user made. */
enum class LibraryKind(val label: String) { IMPORTED("Imported"), MINE("Made by you") }
enum class LibrarySort(val id: String, val label: String) {
    RECENTS("recents", "Recents"), ADDED("added", "Recently added"), AZ("az", "Alphabetical");

    companion object { fun byId(id: String?) = entries.firstOrNull { it.id == id } ?: RECENTS }
}

data class LibraryEntry(
    val key: String,
    val kind: LibraryKind,
    val title: String,
    val subtitle: String,
    val artwork: String?,
    /** Last time anything in it was played or changed. */
    val recentAt: Long,
    /** When it first appeared in the library. */
    val addedAt: Long
)

/**
 * Pure builders/sorters for the library list, unit tested in LibrarySorterTest.
 * The library lists playlists only (imported + user-made); every song lives in the pinned "All songs".
 */
object LibrarySorter {
    fun isImported(source: PlaylistSource) =
        source == PlaylistSource.SPOTIFY_IMPORT || source == PlaylistSource.YOUTUBE_IMPORT

    fun build(playlists: List<PlaylistWithCount>): List<LibraryEntry> = playlists.map { p ->
        val imported = isImported(p.playlist.source)
        LibraryEntry(
            key = "playlist:${p.playlist.playlistId}",
            kind = if (imported) LibraryKind.IMPORTED else LibraryKind.MINE,
            title = p.playlist.name,
            subtitle = if (imported) "Playlist • Imported • ${p.trackCount} songs" else "Playlist • ${p.trackCount} songs",
            artwork = p.playlist.coverImagePath,
            recentAt = p.playlist.updatedAt,
            addedAt = p.playlist.createdAt
        )
    }

    fun filterAndSort(entries: List<LibraryEntry>, kind: LibraryKind?, query: String, sort: LibrarySort): List<LibraryEntry> {
        val q = query.trim().lowercase()
        val filtered = entries.filter { (kind == null || it.kind == kind) && (q.isEmpty() || it.title.lowercase().contains(q)) }
        return when (sort) {
            LibrarySort.RECENTS -> filtered.sortedWith(compareByDescending<LibraryEntry> { it.recentAt }.thenBy { it.title.lowercase() })
            LibrarySort.ADDED -> filtered.sortedWith(compareByDescending<LibraryEntry> { it.addedAt }.thenBy { it.title.lowercase() })
            LibrarySort.AZ -> filtered.sortedBy { it.title.lowercase() }
        }
    }
}

private data class PinnedCollection(val type: String, val title: String, val count: Int, val icon: ImageVector)

/** "Your Library": pinned collections, filter pills, Recents sort, list/grid, inline search. */
@Composable
fun YourLibraryScreen(
    playlists: List<PlaylistWithCount>,
    allTracks: List<TrackEntity>,
    sort: LibrarySort,
    isGrid: Boolean,
    onSortChange: (LibrarySort) -> Unit,
    onGridChange: (Boolean) -> Unit,
    onCreatePlaylist: () -> Unit,
    onOpenCollection: (type: String, value: String, label: String) -> Unit,
    onOpenPlaylist: (String) -> Unit,
    /** Play bubble / menu on a playlist row: (playlistId, shuffle). Hidden when null. */
    onPlayPlaylist: ((String, Boolean) -> Unit)? = null,
    /** Play bubble / menu on "All songs": (shuffle). Hidden when null. */
    onPlayAllSongs: ((Boolean) -> Unit)? = null,
    /** Browse by artist / album (opens that artist's or album's songs). */
    artists: List<ArtistSummary> = emptyList(),
    albums: List<AlbumSummary> = emptyList()
) {
    var kind by rememberSaveable { mutableStateOf<LibraryKind?>(null) }
    var searching by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    var sortMenu by remember { mutableStateOf(false) }
    val palette = Aqua

    val entries = remember(playlists) { LibrarySorter.build(playlists) }
    val shown = remember(entries, kind, query, sort) { LibrarySorter.filterAndSort(entries, kind, query, sort) }
    // Default collections: every song, then downloaded ones and the phone's own music
    val downloadedCount = remember(allTracks) {
        allTracks.count { it.source != TrackSource.LOCAL_STORAGE && it.source != TrackSource.STREAM }
    }
    val onPhoneCount = remember(allTracks) { allTracks.count { it.source == TrackSource.LOCAL_STORAGE } }
    val pinned = listOfNotNull(
        PinnedCollection("all", "All songs", allTracks.size, Icons.Rounded.LibraryMusic),
        PinnedCollection("downloads", "Downloaded", downloadedCount, Icons.Rounded.Download).takeIf { downloadedCount > 0 },
        PinnedCollection("local", "On this phone", onPhoneCount, Icons.Rounded.PhoneAndroid).takeIf { onPhoneCount > 0 }
    ).filter { kind == null && query.isBlank() }
    val browse = kind == null && query.isBlank()

    val open: (LibraryEntry) -> Unit = { e -> onOpenPlaylist(e.key.substringAfter(':')) }
    val playEntry: ((LibraryEntry, Boolean) -> Unit)? = onPlayPlaylist?.let { play -> { e, shuffle -> play(e.key.substringAfter(':'), shuffle) } }
    val playPinned: ((Boolean) -> Unit)? = onPlayAllSongs?.takeIf { allTracks.isNotEmpty() }

    Column(Modifier.fillMaxSize()) {
        ScreenHeader(title = "Your Library", subtitle = "Your music, playlists and collections") {
            GlassCircleButton(
                icon = if (searching) Icons.Rounded.Close else Icons.Rounded.Search,
                contentDescription = if (searching) "Close search" else "Search your library",
                onClick = { searching = !searching; if (!searching) query = "" }
            )
            Spacer(Modifier.width(10.dp))
            GlassCircleButton(icon = Icons.Rounded.Add, contentDescription = "Create playlist", onClick = onCreatePlaylist)
        }
        if (searching) {
            LibrarySearchField(query = query, onQueryChange = { query = it })
        }

        // Filter pills: tap again to show everything
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            LibraryKind.entries.forEach { k ->
                GlassPill(
                    text = k.label,
                    onClick = { kind = if (kind == k) null else k },
                    icon = if (k == LibraryKind.IMPORTED) Icons.Outlined.FileDownload else Icons.Outlined.Layers,
                    selected = kind == k,
                    height = 44.dp
                )
            }
        }

        // Sort + layout toggle
        Row(Modifier.fillMaxWidth().padding(start = 12.dp, end = 8.dp, top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) {
                Row(
                    modifier = Modifier.clip(RoundedCornerShape(12.dp)).clickable { sortMenu = true }.padding(horizontal = 6.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.SwapVert, null, tint = palette.textPrimary, modifier = Modifier.size(22.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(sort.label, style = MaterialTheme.typography.titleMedium)
                }
                DropdownMenu(expanded = sortMenu, onDismissRequest = { sortMenu = false }, modifier = Modifier.background(palette.surfaceElevated)) {
                    LibrarySort.entries.forEach { s ->
                        DropdownMenuItem(
                            text = {
                                Text(
                                    s.label,
                                    color = if (s == sort) palette.accentGlow else palette.textPrimary,
                                    fontWeight = if (s == sort) FontWeight.Bold else FontWeight.Normal
                                )
                            },
                            onClick = { sortMenu = false; onSortChange(s) }
                        )
                    }
                }
            }
            IconButton(onClick = { onGridChange(!isGrid) }) {
                Icon(
                    if (isGrid) Icons.AutoMirrored.Rounded.List else Icons.Outlined.GridView,
                    contentDescription = if (isGrid) "Show as list" else "Show as grid",
                    tint = palette.textPrimary
                )
            }
        }

        val empty = pinned.isEmpty() && shown.isEmpty()
        if (empty) {
            Text(
                if (query.isNotBlank()) "Nothing in your library matches \"$query\"." else "Nothing here yet. Create a playlist or import one from Search.",
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(24.dp)
            )
        } else if (isGrid) {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 148.dp),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 24.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                items(pinned, key = { "pin_${it.type}" }) { p ->
                    PinnedGridTile(p, onPlay = playPinned?.takeIf { p.type == "all" }?.let { { it(false) } }) { onOpenCollection(p.type, p.type, p.title) }
                }
                if (browse && (artists.isNotEmpty() || albums.isNotEmpty())) {
                    item(span = { GridItemSpan(maxLineSpan) }, key = "browse") {
                        BrowseRows(artists, albums, onOpenCollection)
                    }
                }
                items(shown, key = { it.key }) { e ->
                    EntryGridTile(e, onPlay = playEntry?.let { play -> { play(e, false) } }) { open(e) }
                }
                item(span = { GridItemSpan(maxLineSpan) }) { Spacer(Modifier.size(8.dp)) }
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(pinned, key = { "pin_${it.type}" }) { p ->
                    LibraryCard(
                        title = p.title,
                        seed = p.type.hashCode(),
                        onClick = { onOpenCollection(p.type, p.type, p.title) },
                        onPlay = playPinned?.takeIf { p.type == "all" },
                        art = { PinnedTile(p, Modifier.size(66.dp)) },
                        subtitle = {
                            Icon(Icons.Outlined.PushPin, contentDescription = "Pinned", tint = palette.textSecondary, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Collection  •  ${p.count} songs", style = MaterialTheme.typography.bodySmall, color = palette.textSecondary, maxLines = 1)
                        }
                    )
                }
                if (browse && (artists.isNotEmpty() || albums.isNotEmpty())) {
                    item(key = "browse") { BrowseRows(artists, albums, onOpenCollection) }
                }
                items(shown, key = { it.key }) { e ->
                    LibraryCard(
                        title = e.title,
                        seed = e.key.hashCode(),
                        onClick = { open(e) },
                        onPlay = playEntry?.let { play -> { shuffle: Boolean -> play(e, shuffle) } },
                        art = {
                            ArtTile(artUri = e.artwork, contentDescription = e.title, modifier = Modifier.size(66.dp), corner = 16.dp, seed = e.key.hashCode())
                        },
                        subtitle = {
                            Text(
                                e.subtitle.replace(" • ", "  •  "),
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    )
                }
            }
        }
    }
}

/** One library row: glass card with art, title, subtitle, play bubble and a ⋮ menu (play / shuffle / open). */
@Composable
private fun LibraryCard(
    title: String,
    seed: Int,
    onClick: () -> Unit,
    onPlay: ((Boolean) -> Unit)?,
    art: @Composable () -> Unit,
    subtitle: @Composable RowScope.() -> Unit
) {
    var menu by remember { mutableStateOf(false) }
    val palette = Aqua
    GlassCard(corner = 24.dp, water = 0.2f, seed = seed, onClick = onClick, contentPadding = 10.dp) {
        art()
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(2.dp))
            Row(verticalAlignment = Alignment.CenterVertically, content = subtitle)
        }
        if (onPlay != null) {
            Spacer(Modifier.width(8.dp))
            GlassPlayBubble(onClick = { onPlay(false) }, size = 38.dp, contentDescription = "Play $title")
            Box {
                IconButton(onClick = { menu = true }, modifier = Modifier.size(36.dp)) {
                    Icon(Icons.Rounded.MoreVert, contentDescription = "More options for $title", tint = palette.textPrimary)
                }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }, modifier = Modifier.background(palette.surfaceElevated)) {
                    DropdownMenuItem(
                        text = { Text("Play", color = palette.textPrimary) },
                        leadingIcon = { Icon(Icons.Rounded.PlayArrow, null, tint = palette.textSecondary) },
                        onClick = { menu = false; onPlay(false) }
                    )
                    DropdownMenuItem(
                        text = { Text("Shuffle play", color = palette.textPrimary) },
                        leadingIcon = { Icon(Icons.Rounded.Shuffle, null, tint = palette.textSecondary) },
                        onClick = { menu = false; onPlay(true) }
                    )
                    DropdownMenuItem(
                        text = { Text("Open", color = palette.textPrimary) },
                        leadingIcon = { Icon(Icons.AutoMirrored.Rounded.List, null, tint = palette.textSecondary) },
                        onClick = { menu = false; onClick() }
                    )
                }
            }
        }
    }
}

@Composable
private fun LibrarySearchField(query: String, onQueryChange: (String) -> Unit) {
    val palette = Aqua
    val shape = RoundedCornerShape(28.dp)
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    val textStyle = MaterialTheme.typography.bodyLarge.copy(color = palette.textPrimary)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .height(52.dp)
            .glass(shape, water = 0.22f, bubbles = false, seed = 9)
            .clip(shape)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(Icons.Rounded.Search, null, tint = palette.textPrimary, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(10.dp))
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            if (query.isEmpty()) Text("Search your playlists", style = textStyle, color = palette.textSecondary)
            BasicTextField(
                value = query,
                onValueChange = onQueryChange,
                singleLine = true,
                textStyle = textStyle,
                cursorBrush = SolidColor(palette.accentGlow),
                modifier = Modifier.fillMaxWidth().focusRequester(focus)
            )
        }
    }
}

/** "All songs" artwork: a glass tile with the library icon. */
@Composable
private fun PinnedTile(p: PinnedCollection, modifier: Modifier) {
    val palette = Aqua
    Box(
        modifier = modifier.glass(RoundedCornerShape(16.dp), water = 0.3f, seed = 13),
        contentAlignment = Alignment.Center
    ) {
        Icon(p.icon, contentDescription = null, tint = palette.accentGlow, modifier = Modifier.size(30.dp))
    }
}

@Composable
private fun PinnedGridTile(p: PinnedCollection, onPlay: (() -> Unit)?, onClick: () -> Unit) {
    Column(Modifier.clip(RoundedCornerShape(18.dp, 18.dp, 6.dp, 6.dp)).clickable(onClick = onClick)) {
        Box(Modifier.fillMaxWidth().aspectRatio(1f)) {
            PinnedTile(p, Modifier.fillMaxSize())
            if (onPlay != null) GlassPlayBubble(onClick = onPlay, size = 38.dp, modifier = Modifier.align(Alignment.BottomEnd).padding(10.dp))
        }
        Text(p.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, modifier = Modifier.padding(top = 8.dp))
        Text("Collection  •  ${p.count} songs", style = MaterialTheme.typography.bodySmall, color = Aqua.textSecondary, maxLines = 1)
    }
}

@Composable
private fun EntryGridTile(e: LibraryEntry, onPlay: (() -> Unit)?, onClick: () -> Unit) {
    Column(Modifier.clip(RoundedCornerShape(18.dp, 18.dp, 6.dp, 6.dp)).clickable(onClick = onClick)) {
        ArtTile(
            artUri = e.artwork,
            contentDescription = e.title,
            modifier = Modifier.fillMaxWidth().aspectRatio(1f),
            corner = 20.dp,
            seed = e.key.hashCode(),
            action = onPlay?.let { play -> { GlassPlayBubble(onClick = play, size = 38.dp) } }
        )
        Text(e.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 8.dp))
        Text(e.subtitle, style = MaterialTheme.typography.bodySmall, color = Aqua.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** Browse the library by artist and by album: two rows of tiles, each opening that artist's / album's songs. */
@Composable
private fun BrowseRows(
    artists: List<ArtistSummary>,
    albums: List<AlbumSummary>,
    onOpenCollection: (type: String, value: String, label: String) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (artists.isNotEmpty()) {
            Text("Artists", style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
            LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                items(artists.take(30), key = { "artist_${it.artistName}" }) { a ->
                    Column(Modifier.width(96.dp)) {
                        ArtTile(
                            artUri = a.artworkUri, contentDescription = a.artistName, modifier = Modifier.size(96.dp),
                            corner = 48.dp, seed = a.artistName.hashCode(),
                            onClick = { onOpenCollection("artist", a.artistName, a.artistName) }
                        )
                        Text(a.artistName, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
        if (albums.isNotEmpty()) {
            Text("Albums", style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
            LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                items(albums.take(30), key = { "album_${it.albumName}_${it.artistName}" }) { a ->
                    Column(Modifier.width(112.dp)) {
                        ArtTile(
                            artUri = a.artworkUri, contentDescription = a.albumName, modifier = Modifier.size(112.dp),
                            corner = 16.dp, seed = a.albumName.hashCode(),
                            onClick = { onOpenCollection("album", a.albumName, a.albumName) }
                        )
                        Text(a.albumName, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(a.artistName, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}

