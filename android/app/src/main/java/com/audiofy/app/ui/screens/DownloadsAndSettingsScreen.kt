package com.audiofy.app.ui.screens

import androidx.compose.material.icons.rounded.Close
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.background
import com.audiofy.app.ui.components.AboutRow
import com.audiofy.app.data.feedback.FeedbackType
import com.audiofy.app.data.feedback.FeedbackClient
import com.audiofy.app.BuildConfig
import com.audiofy.app.ui.theme.AudiofyPalettes
import com.audiofy.app.ui.theme.AudiofyPalette
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.semantics.Role
import androidx.compose.material.icons.rounded.Check
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.audiofy.app.data.local.DownloadJobEntity
import com.audiofy.app.data.local.ScannerSettings
import com.audiofy.app.data.model.DownloadStatus
import com.audiofy.app.data.storage.ScanProgressState
import com.audiofy.app.ui.components.ArtworkImage
import com.audiofy.app.ui.theme.ObsidianBg
import com.audiofy.app.ui.theme.OnAccent
import com.audiofy.app.ui.theme.ObsidianBorder
import com.audiofy.app.ui.theme.ObsidianSurface
import com.audiofy.app.ui.theme.ObsidianSurfaceElevated
import com.audiofy.app.ui.theme.PurpleBadgeText
import com.audiofy.app.ui.theme.PurpleDeep
import com.audiofy.app.ui.theme.PurpleGlow
import com.audiofy.app.ui.theme.PurplePrimary
import com.audiofy.app.ui.theme.PurpleSoft
import com.audiofy.app.ui.theme.StatusCached
import com.audiofy.app.ui.theme.StatusError
import com.audiofy.app.ui.theme.TextPrimary
import com.audiofy.app.ui.theme.TextSecondary
import androidx.compose.foundation.Image
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import com.audiofy.app.ui.glass.AquaBackground
import com.audiofy.app.ui.glass.glass
import com.audiofy.app.ui.theme.LocalAudiofyPalette

@Composable
fun DownloadsScreen(
    jobs: List<DownloadJobEntity>,
    isIgnoringBatteryOptimizations: Boolean,
    onRequestBatteryUnrestricted: () -> Unit,
    onBack: () -> Unit,
    onRetryJob: (String) -> Unit,
    onRetryAllFailed: () -> Unit,
    onClearCompleted: () -> Unit,
    onCancelJob: (String) -> Unit = {}
) {
    val hasFailed = jobs.any { it.status == DownloadStatus.FAILED }

    Column(
        modifier = Modifier
            .fillMaxSize()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = TextPrimary)
            }
            Text("Downloads", style = MaterialTheme.typography.headlineMedium, modifier = Modifier.weight(1f))
            if (hasFailed) {
                TextButton(onClick = onRetryAllFailed) {
                    Text("Retry Failed", color = PurpleGlow, fontWeight = FontWeight.Bold)
                }
            }
            IconButton(onClick = onClearCompleted) {
                Icon(Icons.Rounded.DeleteSweep, contentDescription = "Clear completed", tint = PurpleSoft)
            }
        }

        if (!isIgnoringBatteryOptimizations) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(PurpleDeep.copy(alpha = 0.75f))
                    .border(1.dp, PurplePrimary.copy(alpha = 0.5f), RoundedCornerShape(12.dp))
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "Keep Downloads Alive in Background",
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary
                    )
                    Text(
                        "Allow unrestricted battery so downloads & music never pause when minimized.",
                        style = MaterialTheme.typography.bodySmall,
                        color = PurpleBadgeText
                    )
                }
                Spacer(Modifier.width(8.dp))
                Button(
                    onClick = onRequestBatteryUnrestricted,
                    colors = ButtonDefaults.buttonColors(containerColor = PurplePrimary)
                ) {
                    Text("Allow", color = OnAccent)
                }
            }
        }

        if (jobs.isEmpty()) {
            Text(
                text = "No downloads yet. Search a song or paste a playlist link in the Search tab.",
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(16.dp)
            )
        } else {
            LazyColumn(
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(jobs, key = { it.jobId }) { job ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .glass(RoundedCornerShape(22.dp), water = 0.12f, bubbles = false)
                            .clip(RoundedCornerShape(22.dp))
                            .padding(12.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            ArtworkImage(
                                uri = job.coverUrl,
                                contentDescription = job.title,
                                modifier = Modifier.size(48.dp),
                                cornerRadius = 8.dp
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(job.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("${job.artist} • ${job.playlistName}", style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            when (job.status) {
                                DownloadStatus.COMPLETED -> Icon(Icons.Rounded.CheckCircle, null, tint = PurpleSoft)
                                DownloadStatus.CACHED -> Icon(Icons.Rounded.CheckCircle, null, tint = StatusCached)
                                DownloadStatus.FAILED -> IconButton(onClick = { onRetryJob(job.jobId) }) {
                                    Icon(Icons.Rounded.Refresh, contentDescription = "Retry", tint = StatusError)
                                }
                                else -> Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        if (job.status == DownloadStatus.QUEUED) "Queued" else "${job.progressPercent}%",
                                        color = PurpleGlow,
                                        style = MaterialTheme.typography.labelMedium
                                    )
                                    IconButton(onClick = { onCancelJob(job.jobId) }) {
                                        Icon(Icons.Rounded.Close, contentDescription = "Cancel download of ${job.title}", tint = TextSecondary)
                                    }
                                }
                            }
                        }

                        if (job.status in listOf(
                                DownloadStatus.QUEUED,
                                DownloadStatus.RESOLVING,
                                DownloadStatus.DOWNLOADING,
                                DownloadStatus.TAGGING
                            )
                        ) {
                            Spacer(Modifier.height(8.dp))
                            LinearProgressIndicator(
                                progress = { (job.progressPercent / 100f).coerceIn(0f, 1f) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(4.dp)
                                    .clip(RoundedCornerShape(4.dp)),
                                color = PurpleGlow,
                                trackColor = ObsidianBorder
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = when (job.status) {
                                    DownloadStatus.QUEUED -> "Queued..."
                                    DownloadStatus.RESOLVING -> "Resolving audio stream..."
                                    DownloadStatus.DOWNLOADING -> "Downloading M4A (${job.progressPercent}%)..."
                                    DownloadStatus.TAGGING -> "Embedding cover art & tags..."
                                    else -> ""
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = PurpleSoft
                            )
                        }

                        if (job.status == DownloadStatus.FAILED && !job.errorMessage.isNullOrBlank()) {
                            Spacer(Modifier.height(6.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.ErrorOutline, null, tint = StatusError, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(job.errorMessage, style = MaterialTheme.typography.bodySmall, color = StatusError, modifier = Modifier.weight(1f))
                                TextButton(onClick = { onRetryJob(job.jobId) }) {
                                    Text("Retry", color = PurpleSoft)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SettingsScreen(
    settings: ScannerSettings,
    scanState: ScanProgressState,
    isIgnoringBatteryOptimizations: Boolean,
    onRequestBatteryUnrestricted: () -> Unit,
    onMinDurationChange: (Int) -> Unit,
    onExcludeVoiceChange: (Boolean) -> Unit,
    onConcurrencyChange: (Int) -> Unit,
    onRescanNow: () -> Unit,
    selectedThemeId: String,
    onThemeChange: (String) -> Unit,
    reduceEffects: Boolean = false,
    onReduceEffectsChange: (Boolean) -> Unit = {},
    onOpenFeedback: (FeedbackType) -> Unit,
    onCheckUpdates: () -> Unit,
    onOpenLink: (String) -> Unit,
    onBack: () -> Unit,
    /** "Bollywood, Punjabi, Hip-Hop · 3 artists", or blank when no taste is set. */
    tasteSummary: String = "",
    onEditTaste: () -> Unit = {},
    onBackupLibrary: () -> Unit = {},
    onRestoreLibrary: () -> Unit = {},
    onWifiOnlyChange: (Boolean) -> Unit = {}
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize(),
        contentPadding = PaddingValues(bottom = 24.dp)
    ) {
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = TextPrimary)
                }
                Text("Settings & Storage", style = MaterialTheme.typography.headlineMedium)
            }
        }

        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 12.dp)
                    .glass(RoundedCornerShape(22.dp), water = 0.12f, bubbles = false)
                    .clip(RoundedCornerShape(22.dp))
                    .clickable(onClick = onEditTaste)
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text("Your music taste", style = MaterialTheme.typography.titleLarge)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        tasteSummary.ifBlank { "Not set. Pick your languages and artists for better picks." },
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                Text("Edit", style = MaterialTheme.typography.titleSmall, color = PurpleGlow)
            }
        }

        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 16.dp, bottom = 12.dp)
                    .glass(RoundedCornerShape(22.dp), water = 0.12f, bubbles = false)
                    .clip(RoundedCornerShape(22.dp))
                    .padding(16.dp)
            ) {
                Text("Backup", style = MaterialTheme.typography.titleLarge)
                Spacer(Modifier.height(4.dp))
                Text(
                    "Save your playlists, likes and taste to a file, and bring them back on a new phone or after a reinstall.",
                    style = MaterialTheme.typography.bodySmall
                )
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(onClick = onBackupLibrary, colors = ButtonDefaults.buttonColors(containerColor = PurplePrimary)) {
                        Text("Back up library", color = OnAccent)
                    }
                    TextButton(onClick = onRestoreLibrary) { Text("Restore", color = PurpleGlow) }
                }
            }
        }

        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 16.dp, top = 4.dp)
                    .glass(RoundedCornerShape(22.dp), water = 0.12f, bubbles = false)
                    .clip(RoundedCornerShape(22.dp))
                    .padding(16.dp)
            ) {
                Text("Appearance", style = MaterialTheme.typography.titleLarge)
                Spacer(Modifier.height(14.dp))
                // Older stored ids (1.x looks, 2.0 Aqua) resolve to their calm glass theme
                val activeThemeId = AudiofyPalettes.byId(selectedThemeId).id
                val groups = listOf(
                    "Frosted glass, calm and still" to AudiofyPalettes.all.filterNot { it.solid },
                    "Solid colours, no gradients" to AudiofyPalettes.all.filter { it.solid }
                )
                groups.forEachIndexed { g, (label, group) ->
                    if (g > 0) Spacer(Modifier.height(16.dp))
                    Text(label, style = MaterialTheme.typography.bodySmall)
                    Spacer(Modifier.height(10.dp))
                    group.chunked(3).forEachIndexed { row, themes ->
                        if (row > 0) Spacer(Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            themes.forEach { palette ->
                                ThemePreview(
                                    palette = palette,
                                    selected = palette.id == activeThemeId,
                                    onClick = { onThemeChange(palette.id) },
                                    modifier = Modifier.weight(1f),
                                    compact = true
                                )
                            }
                            repeat(3 - themes.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }
                Spacer(Modifier.height(14.dp))
                // Less motion: calmer backgrounds, no animated water (also helps battery)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .toggleable(value = reduceEffects, role = Role.Switch, onValueChange = onReduceEffectsChange),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("Reduce effects", style = MaterialTheme.typography.titleMedium)
                        Text("Less motion and glow. Easier on the eyes and the battery.", style = MaterialTheme.typography.bodySmall)
                    }
                    Switch(checked = reduceEffects, onCheckedChange = null)
                }
            }
        }

        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp)
                    .glass(RoundedCornerShape(22.dp), water = 0.12f, bubbles = false)
                    .clip(RoundedCornerShape(22.dp))
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text("Internal Storage Scanner", style = MaterialTheme.typography.titleLarge)

                Column {
                    Text(
                        "Minimum track duration: ${settings.minDurationSeconds}s",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        "Ignores short UI sound effects and clips below this length.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Slider(
                        value = settings.minDurationSeconds.toFloat(),
                        onValueChange = { onMinDurationChange(it.toInt()) },
                        valueRange = 0f..60f,
                        colors = SliderDefaults.colors(
                            thumbColor = PurpleGlow,
                            activeTrackColor = PurplePrimary
                        )
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Exclude Voice & Ringtone Folders", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Skips WhatsApp Voice Notes, Call Recordings, and Alarms.",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    Switch(
                        checked = settings.excludeWhatsAppAndRecordings,
                        onCheckedChange = onExcludeVoiceChange,
                        colors = SwitchDefaults.colors(checkedThumbColor = OnAccent, checkedTrackColor = PurplePrimary)
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .toggleable(value = settings.wifiOnlyDownloads, role = Role.Switch, onValueChange = onWifiOnlyChange),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Download on Wi-Fi only", style = MaterialTheme.typography.titleMedium)
                        Text("Downloads wait for Wi-Fi instead of using mobile data.", style = MaterialTheme.typography.bodySmall)
                    }
                    Switch(
                        checked = settings.wifiOnlyDownloads,
                        onCheckedChange = null,
                        colors = SwitchDefaults.colors(checkedThumbColor = OnAccent, checkedTrackColor = PurplePrimary)
                    )
                }

                Button(
                    onClick = onRescanNow,
                    enabled = !scanState.isScanning,
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = PurplePrimary)
                ) {
                    Text(
                        text = if (scanState.isScanning) "Scanning Storage..." else "Rescan Internal Storage (${scanState.lastScanCount} tracks)",
                        color = OnAccent,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .glass(RoundedCornerShape(22.dp), water = 0.12f, bubbles = false)
                    .clip(RoundedCornerShape(22.dp))
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Download engine", style = MaterialTheme.typography.titleLarge)
                Text(
                    "Concurrent track downloads: ${settings.maxConcurrentDownloads}",
                    style = MaterialTheme.typography.titleMedium
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(2, 3, 4, 5).forEach { count ->
                        val selected = settings.maxConcurrentDownloads == count
                        FilterChip(
                            selected = selected,
                            onClick = { onConcurrencyChange(count) },
                            label = { Text("$count") },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = PurplePrimary,
                                selectedLabelColor = OnAccent,
                                containerColor = ObsidianSurfaceElevated,
                                labelColor = TextSecondary
                            )
                        )
                    }
                }
                Text(
                    "Primary Format: M4A (Music/Audiofy/<Playlist>/) • Fallback: Highest MP4 (Download/Audiofy/<Playlist>/).",
                    style = MaterialTheme.typography.bodySmall,
                    color = PurpleBadgeText
                )
            }
        }

        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp)
                    .glass(RoundedCornerShape(22.dp), water = 0.12f, bubbles = false)
                    .clip(RoundedCornerShape(22.dp))
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Background Playback & Downloads", style = MaterialTheme.typography.titleLarge)
                Text(
                    text = if (isIgnoringBatteryOptimizations) {
                        "Battery restriction: Unrestricted (Active in background)"
                    } else {
                        "Battery restriction: Optimized (OS may pause minimized downloads/audio)"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = if (isIgnoringBatteryOptimizations) PurpleSoft else StatusError
                )
                if (!isIgnoringBatteryOptimizations) {
                    Button(
                        onClick = onRequestBatteryUnrestricted,
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(containerColor = PurplePrimary)
                    ) {
                        Text("Allow Unrestricted Background Activity", color = OnAccent, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp)
                    .glass(RoundedCornerShape(22.dp), water = 0.12f, bubbles = false)
                    .clip(RoundedCornerShape(22.dp))
                    .padding(horizontal = 16.dp, vertical = 12.dp)
            ) {
                Text("About & feedback", style = MaterialTheme.typography.titleLarge)
                Spacer(Modifier.height(4.dp))
                AboutRow("Rate & review", "Takes 5 seconds and shapes the next update") { onOpenFeedback(FeedbackType.REVIEW) }
                AboutRow("Report a problem", "Something broken? Tell us and we'll fix it") { onOpenFeedback(FeedbackType.BUG) }
                AboutRow("Suggest a feature") { onOpenFeedback(FeedbackType.IDEA) }
                AboutRow("Check for updates", "You have Audiofy ${BuildConfig.VERSION_NAME}") { onCheckUpdates() }
                AboutRow("Community & announcements", "Ask questions and see what's coming") { onOpenLink(FeedbackClient.DISCUSSIONS_URL) }
                AboutRow("Website") { onOpenLink(FeedbackClient.WEBSITE_URL) }
                AboutRow("Privacy", "No trackers. Feedback is sent only when you tap Send.") { onOpenLink(FeedbackClient.PRIVACY_URL) }
            }
        }
    }
}

/** A theme choice drawn with that theme's own background, glass and text (independent of the active theme). */
@Composable
private fun ThemePreview(
    palette: AudiofyPalette,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    compact: Boolean = false
) {
    val shape = RoundedCornerShape(if (compact) 16.dp else 20.dp)
    Column(
        modifier = modifier
            .clip(shape)
            .border(if (selected) 2.dp else 1.dp, if (selected) PurpleGlow else ObsidianBorder, shape)
            .selectable(selected = selected, onClick = onClick, role = Role.RadioButton),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        CompositionLocalProvider(LocalAudiofyPalette provides palette) {
            Box(Modifier.fillMaxWidth().height(if (compact) 92.dp else 150.dp)) {
                AquaBackground(Modifier.matchParentSize())
                Column(Modifier.padding(if (compact) 9.dp else 12.dp)) {
                    Text(
                        "Aa",
                        style = if (compact) MaterialTheme.typography.titleMedium else MaterialTheme.typography.headlineMedium,
                        color = palette.textPrimary
                    )
                    Spacer(Modifier.height(if (compact) 6.dp else 8.dp))
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height(if (compact) 22.dp else 34.dp)
                            .glass(RoundedCornerShape(50), water = 0.3f, seed = palette.id.hashCode())
                    )
                    Spacer(Modifier.height(if (compact) 6.dp else 8.dp))
                    Box(
                        Modifier
                            .width(if (compact) 40.dp else 70.dp)
                            .height(if (compact) 18.dp else 26.dp)
                            .glass(RoundedCornerShape(50), water = 0.2f, selected = true, bubbles = false)
                    )
                }
            }
            Row(
                Modifier
                    .fillMaxWidth()
                    .background(palette.bg)
                    .padding(horizontal = if (compact) 9.dp else 12.dp, vertical = if (compact) 8.dp else 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    palette.displayName,
                    maxLines = 1,
                    style = if (compact) MaterialTheme.typography.labelLarge else MaterialTheme.typography.titleSmall,
                    color = palette.textPrimary,
                    modifier = Modifier.weight(1f)
                )
                if (selected) Icon(Icons.Rounded.CheckCircle, contentDescription = "Selected", tint = palette.accentGlow, modifier = Modifier.size(if (compact) 16.dp else 20.dp))
            }
        }
    }
}

@Composable
private fun ThemeSwatch(
    palette: AudiofyPalette,
    selected: Boolean,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .width(60.dp)
            .clip(RoundedCornerShape(12.dp))
            .selectable(selected = selected, onClick = onClick, role = Role.RadioButton)
            .padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(CircleShape)
                .background(palette.bg)
                .border(
                    width = if (selected) 3.dp else 1.dp,
                    color = if (selected) PurpleGlow else ObsidianBorder,
                    shape = CircleShape
                ),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(palette.accent),
                contentAlignment = Alignment.Center
            ) {
                if (selected) {
                    Icon(
                        Icons.Rounded.Check,
                        contentDescription = null,
                        tint = palette.onAccent,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = palette.displayName,
            style = MaterialTheme.typography.labelMedium,
            color = if (selected) TextPrimary else TextSecondary,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1,
            textAlign = TextAlign.Center
        )
    }
}
