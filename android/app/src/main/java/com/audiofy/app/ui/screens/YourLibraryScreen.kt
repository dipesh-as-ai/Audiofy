package com.audiofy.app.ui.screens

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

/** "Your Library": pinned collections, filter chips, Recents sort, list/grid, inline search. */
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
    onOpenPlaylist: (String) -> Unit
) {
    var kind by rememberSaveable { mutableStateOf<LibraryKind?>(null) }
    var searching by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    var sortMenu by remember { mutableStateOf(false) }

    val entries = remember(playlists) { LibrarySorter.build(playlists) }
    val shown = remember(entries, kind, query, sort) { LibrarySorter.filterAndSort(entries, kind, query, sort) }
    // The one default collection: every song on the phone, downloaded or not.
    val pinned = listOf(
        PinnedCollection("all", "All songs", allTracks.size, Icons.Rounded.LibraryMusic)
    ).filter { kind == null && query.isBlank() }

    val open: (LibraryEntry) -> Unit = { e -> onOpenPlaylist(e.key.substringAfter(':')) }

    Column(Modifier.fillMaxSize().background(ObsidianBg)) {
        // Header
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 6.dp, top = 14.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Your Library", style = MaterialTheme.typography.headlineLarge, modifier = Modifier.weight(1f))
            IconButton(onClick = { searching = !searching; if (!searching) query = "" }) {
                Icon(if (searching) Icons.Rounded.Close else Icons.Rounded.Search, contentDescription = if (searching) "Close search" else "Search your library", tint = TextPrimary)
            }
            IconButton(onClick = onCreatePlaylist) {
                Icon(Icons.Rounded.Add, contentDescription = "Create playlist", tint = TextPrimary)
            }
        }
        if (searching) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Search your playlists", color = TextSecondary) },
                leadingIcon = { Icon(Icons.Rounded.Search, null, tint = PurpleSoft) },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = PurpleGlow, unfocusedBorderColor = ObsidianBorder,
                    focusedContainerColor = ObsidianSurface, unfocusedContainerColor = ObsidianSurface,
                    focusedTextColor = TextPrimary, unfocusedTextColor = TextPrimary, cursorColor = PurpleGlow
                )
            )
        }

        // Filter chips
        LazyRow(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (kind != null) item {
                IconButton(onClick = { kind = null }, modifier = Modifier.size(36.dp).clip(CircleShape).background(ObsidianSurfaceElevated)) {
                    Icon(Icons.Rounded.Close, contentDescription = "Show everything", tint = TextPrimary, modifier = Modifier.size(18.dp))
                }
            }
            items(LibraryKind.entries.filter { kind == null || it == kind }) { k ->
                FilterChip(
                    selected = kind == k,
                    onClick = { kind = if (kind == k) null else k },
                    label = { Text(k.label, fontWeight = if (kind == k) FontWeight.Bold else FontWeight.Medium) },
                    shape = CircleShape,
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = PurplePrimary, selectedLabelColor = OnAccent,
                        containerColor = ObsidianSurfaceElevated, labelColor = TextPrimary
                    ),
                    border = FilterChipDefaults.filterChipBorder(enabled = true, selected = kind == k, borderColor = ObsidianBorder, selectedBorderColor = PurplePrimary)
                )
            }
        }

        // Sort + layout toggle
        Row(Modifier.fillMaxWidth().padding(start = 12.dp, end = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) {
                Row(
                    modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable { sortMenu = true }.padding(horizontal = 6.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.SwapVert, null, tint = TextPrimary, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(sort.label, style = MaterialTheme.typography.labelLarge, color = TextPrimary, fontWeight = FontWeight.SemiBold)
                }
                DropdownMenu(expanded = sortMenu, onDismissRequest = { sortMenu = false }, modifier = Modifier.background(ObsidianSurfaceElevated)) {
                    LibrarySort.entries.forEach { s ->
                        DropdownMenuItem(
                            text = { Text(s.label, color = if (s == sort) PurpleGlow else TextPrimary, fontWeight = if (s == sort) FontWeight.Bold else FontWeight.Normal) },
                            onClick = { sortMenu = false; onSortChange(s) }
                        )
                    }
                }
            }
            IconButton(onClick = { onGridChange(!isGrid) }) {
                Icon(
                    if (isGrid) Icons.AutoMirrored.Rounded.List else Icons.Rounded.GridView,
                    contentDescription = if (isGrid) "Show as list" else "Show as grid",
                    tint = TextPrimary
                )
            }
        }

        val empty = pinned.isEmpty() && shown.isEmpty()
        if (empty) {
            Text(
                if (query.isNotBlank()) "Nothing in your library matches \"$query\"." else "Nothing here yet. Create a playlist or import one from Search.",
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary,
                modifier = Modifier.padding(24.dp)
            )
        } else if (isGrid) {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 148.dp),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 24.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                items(pinned, key = { "pin_${it.type}" }) { p -> PinnedGridTile(p) { onOpenCollection(p.type, p.type, p.title) } }
                items(shown, key = { it.key }) { e -> EntryGridTile(e) { open(e) } }
                item(span = { GridItemSpan(maxLineSpan) }) { Spacer(Modifier.size(8.dp)) }
            }
        } else {
            LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
                items(pinned, key = { "pin_${it.type}" }) { p -> PinnedRow(p) { onOpenCollection(p.type, p.type, p.title) } }
                items(shown, key = { it.key }) { e -> EntryRow(e) { open(e) } }
            }
        }
    }
}

@Composable
private fun PinnedTile(p: PinnedCollection, modifier: Modifier) {
    Box(
        modifier = modifier.clip(RoundedCornerShape(8.dp)).background(Brush.linearGradient(listOf(PurplePrimary, PurpleDeep))),
        contentAlignment = Alignment.Center
    ) { Icon(p.icon, contentDescription = null, tint = OnAccent, modifier = Modifier.size(30.dp)) }
}

@Composable
private fun PinnedRow(p: PinnedCollection, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        PinnedTile(p, Modifier.size(64.dp))
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(p.title, style = MaterialTheme.typography.titleMedium, color = TextPrimary, maxLines = 1)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.PushPin, contentDescription = "Pinned", tint = PurpleGlow, modifier = Modifier.size(14.dp))
                Spacer(Modifier.width(4.dp))
                Text("Collection • ${p.count} songs", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
            }
        }
    }
}

@Composable
private fun EntryRow(e: LibraryEntry, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        ArtworkImage(
            uri = e.artwork,
            contentDescription = e.title,
            modifier = Modifier.size(64.dp),
            cornerRadius = 8.dp
        )
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(e.title, style = MaterialTheme.typography.titleMedium, color = TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(e.subtitle, style = MaterialTheme.typography.bodySmall, color = TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun PinnedGridTile(p: PinnedCollection, onClick: () -> Unit) {
    Column(Modifier.clickable(onClick = onClick)) {
        PinnedTile(p, Modifier.fillMaxWidth().aspectRatio(1f))
        Text(p.title, style = MaterialTheme.typography.titleSmall, color = TextPrimary, maxLines = 1, modifier = Modifier.padding(top = 6.dp))
        Text("Collection • ${p.count} songs", style = MaterialTheme.typography.bodySmall, color = TextSecondary, maxLines = 1)
    }
}

@Composable
private fun EntryGridTile(e: LibraryEntry, onClick: () -> Unit) {
    Column(Modifier.clickable(onClick = onClick)) {
        ArtworkImage(
            uri = e.artwork,
            contentDescription = e.title,
            modifier = Modifier.fillMaxWidth().aspectRatio(1f),
            cornerRadius = 8.dp
        )
        Text(e.title, style = MaterialTheme.typography.titleSmall, color = TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp))
        Text(e.subtitle, style = MaterialTheme.typography.bodySmall, color = TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
