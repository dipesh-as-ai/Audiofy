package com.audiofy.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarOutline
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import com.audiofy.app.data.update.UpdateState
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.audiofy.app.data.feedback.FeedbackReport
import com.audiofy.app.data.feedback.FeedbackType
import com.audiofy.app.data.update.AvailableUpdate
import com.audiofy.app.ui.theme.ObsidianBorder
import com.audiofy.app.ui.theme.ObsidianSurface
import com.audiofy.app.ui.theme.ObsidianSurfaceElevated
import com.audiofy.app.ui.theme.OnAccent
import com.audiofy.app.ui.theme.PurpleDeep
import com.audiofy.app.ui.theme.PurpleGlow
import com.audiofy.app.ui.theme.PurplePrimary
import com.audiofy.app.ui.theme.PurpleSoft
import com.audiofy.app.ui.theme.TextMuted
import com.audiofy.app.ui.theme.TextPrimary
import com.audiofy.app.ui.theme.TextSecondary

@Composable
private fun StarRow(rating: Int, onRate: (Int) -> Unit, size: Int = 36) {
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        (1..5).forEach { star ->
            IconButton(onClick = { onRate(star) }, modifier = Modifier.size((size + 8).dp)) {
                Icon(
                    imageVector = if (star <= rating) Icons.Rounded.Star else Icons.Rounded.StarOutline,
                    contentDescription = if (star == 1) "1 star" else "$star stars",
                    tint = if (star <= rating) PurpleGlow else TextMuted,
                    modifier = Modifier.size(size.dp)
                )
            }
        }
    }
}

/** Rate & feedback / report a problem. Everything is sent only when the user taps Send. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FeedbackSheet(
    initialType: FeedbackType,
    initialRating: Int,
    sending: Boolean,
    onSend: (FeedbackReport) -> Unit,
    onOpenGithub: () -> Unit,
    onDismiss: () -> Unit
) {
    var type by rememberSaveable { mutableStateOf(initialType) }
    var rating by rememberSaveable { mutableIntStateOf(initialRating) }
    var message by rememberSaveable { mutableStateOf("") }
    var contact by rememberSaveable { mutableStateOf("") }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    val canSend = !sending && if (type == FeedbackType.REVIEW) rating > 0 else message.isNotBlank()

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState, containerColor = ObsidianSurface) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .imePadding()
                .navigationBarsPadding()
        ) {
            Text(
                text = if (type == FeedbackType.REVIEW) "Rate Audiofy" else "Tell us what happened",
                style = MaterialTheme.typography.headlineMedium
            )
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(FeedbackType.REVIEW to "Review", FeedbackType.BUG to "Problem", FeedbackType.IDEA to "Idea")
                    .forEach { (t, label) ->
                        FilterChip(
                            selected = type == t,
                            onClick = { type = t },
                            label = { Text(label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = PurplePrimary,
                                selectedLabelColor = OnAccent,
                                containerColor = ObsidianSurfaceElevated,
                                labelColor = TextSecondary
                            )
                        )
                    }
            }
            Spacer(Modifier.height(12.dp))

            if (type == FeedbackType.REVIEW) {
                StarRow(rating = rating, onRate = { rating = it })
                Spacer(Modifier.height(8.dp))
            }

            OutlinedTextField(
                value = message,
                onValueChange = { message = it.take(4000) },
                label = {
                    Text(
                        when {
                            type == FeedbackType.BUG -> "What went wrong? What were you doing?"
                            type == FeedbackType.IDEA -> "What would make Audiofy better?"
                            rating in 1..3 -> "What should we fix first?"
                            else -> "Anything you'd like to tell us? (optional)"
                        }
                    )
                },
                minLines = 3,
                modifier = Modifier.fillMaxWidth(),
                colors = fieldColors()
            )
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = contact,
                onValueChange = { contact = it.take(200) },
                label = { Text("Email or Telegram, if you want a reply (optional)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                colors = fieldColors()
            )
            Spacer(Modifier.height(8.dp))
            Text(
                "We also send your app version, Android version and phone model so we can reproduce bugs. Nothing else.",
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary
            )
            Spacer(Modifier.height(14.dp))
            Button(
                onClick = {
                    onSend(
                        FeedbackReport(
                            type = type,
                            rating = rating.takeIf { type == FeedbackType.REVIEW && it > 0 },
                            message = message.trim(),
                            contact = contact.trim()
                        )
                    )
                },
                enabled = canSend,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
                colors = ButtonDefaults.buttonColors(containerColor = PurplePrimary)
            ) {
                if (sending) {
                    CircularProgressIndicator(color = OnAccent, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                } else {
                    Text("Send", color = OnAccent, fontWeight = FontWeight.Bold)
                }
            }
            TextButton(onClick = onOpenGithub, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                Text("Have a GitHub account? Open a detailed report", color = PurpleSoft)
            }
            Spacer(Modifier.height(12.dp))
        }
    }
}

@Composable
private fun fieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = PurpleGlow,
    unfocusedBorderColor = ObsidianBorder,
    focusedTextColor = TextPrimary,
    unfocusedTextColor = TextPrimary,
    focusedLabelColor = PurpleSoft,
    unfocusedLabelColor = TextSecondary,
    cursorColor = PurpleGlow
)

/** Slim card above the mini player when a newer release exists; shows download progress in place. */
@Composable
fun UpdateBanner(
    update: AvailableUpdate,
    state: UpdateState,
    onUpdate: () -> Unit,
    onWhatsNew: () -> Unit,
    onDismiss: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(PurpleDeep)
    ) {
        Row(
            modifier = Modifier.padding(start = 14.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Rounded.SystemUpdate, contentDescription = null, tint = PurpleGlow, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = when (state) {
                        is UpdateState.Downloading -> "Downloading ${update.version}… ${(state.progress * 100).toInt()}%"
                        UpdateState.Verifying -> "Checking the update is genuine…"
                        UpdateState.Installing -> "Installing ${update.version}…"
                        is UpdateState.Failed -> state.message
                        else -> "Audiofy ${update.version} is ready"
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = TextPrimary,
                    maxLines = 2
                )
                if (state is UpdateState.Idle || state is UpdateState.Failed) {
                    Text(
                        "What's new",
                        style = MaterialTheme.typography.bodySmall,
                        color = PurpleSoft,
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .selectable(selected = false, onClick = onWhatsNew, role = Role.Button)
                            .padding(vertical = 2.dp)
                    )
                }
            }
            when (state) {
                is UpdateState.Downloading, UpdateState.Verifying, UpdateState.Installing ->
                    CircularProgressIndicator(
                        color = PurpleGlow,
                        strokeWidth = 2.dp,
                        modifier = Modifier
                            .padding(12.dp)
                            .size(20.dp)
                    )
                else -> {
                    TextButton(onClick = onUpdate) {
                        Text(if (state is UpdateState.Failed) "Retry" else "Update", color = PurpleGlow, fontWeight = FontWeight.Bold)
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = "Dismiss update", tint = TextSecondary, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
        if (state is UpdateState.Downloading) {
            LinearProgressIndicator(
                progress = { state.progress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(3.dp),
                color = PurpleGlow,
                trackColor = PurpleDeep
            )
        }
    }
}

/** Release notes with an Update button. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WhatsNewSheet(update: AvailableUpdate, onUpdate: () -> Unit, onDismiss: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = ObsidianSurface) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .navigationBarsPadding()
        ) {
            Text("What's new in ${update.version}", style = MaterialTheme.typography.headlineMedium)
            Spacer(Modifier.height(12.dp))
            releaseNoteLines(update.notes).forEach { line ->
                Text(
                    text = line.text,
                    style = if (line.isHeading) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyMedium,
                    color = if (line.isHeading) TextPrimary else TextSecondary,
                    modifier = Modifier.padding(top = if (line.isHeading) 10.dp else 4.dp)
                )
            }
            Spacer(Modifier.height(18.dp))
            Button(
                onClick = onUpdate,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
                colors = ButtonDefaults.buttonColors(containerColor = PurplePrimary)
            ) {
                Text("Update now", color = OnAccent, fontWeight = FontWeight.Bold)
            }
            Text(
                "Your songs, playlists and settings stay as they are.",
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary,
                modifier = Modifier.padding(top = 8.dp, bottom = 16.dp)
            )
        }
    }
}

internal data class NoteLine(val text: String, val isHeading: Boolean)

/** Turns the release's markdown into plain readable lines, stopping at the install/verify sections. */
internal fun releaseNoteLines(markdown: String): List<NoteLine> {
    val out = mutableListOf<NoteLine>()
    for (raw in markdown.lines()) {
        val line = raw.trim()
        if (line.isBlank()) continue
        if (line.startsWith("## ") && out.isNotEmpty()) break
        val heading = line.startsWith("#")
        val text = line.trimStart('#', ' ')
            .replace(Regex("""\*\*(.+?)\*\*"""), "$1")
            .replace(Regex("""\[(.+?)]\(.+?\)"""), "$1")
            .replace("`", "")
            .let { if (it.startsWith("- ")) "•  " + it.removePrefix("- ") else it }
        out += NoteLine(text, heading)
    }
    return out.ifEmpty { listOf(NoteLine("Bug fixes and improvements.", false)) }
}

/** Android needs "Install unknown apps" allowed for Audiofy once before it can update itself. */
@Composable
fun InstallPermissionDialog(onOpenSettings: () -> Unit, onUseBrowser: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ObsidianSurface,
        title = { Text("Let Audiofy install its own updates?") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "Android asks this once for any app that updates itself outside the Play Store. " +
                        "The switch is called \"Allow from this source\".",
                    style = MaterialTheme.typography.bodyMedium
                )
                Text("What it allows", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                Text(
                    "•  Audiofy can install new versions of Audiofy, and only after you tap Update.\n" +
                        "•  Every update is checked first: it must be signed with Audiofy's own key and match the " +
                        "checksum published on GitHub. Anything else is blocked.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
                Text("What it doesn't do", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                Text(
                    "•  It gives no access to your photos, contacts, messages or other apps.\n" +
                        "•  It never installs anything without asking you. Android always shows its own Install screen.\n" +
                        "•  You can turn it off any time in Settings → Apps → Audiofy → Install unknown apps.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
                Text(
                    "Prefer not to? Use your browser to download the update instead. Nothing changes in Audiofy's permissions.",
                    style = MaterialTheme.typography.bodySmall,
                    color = PurpleSoft
                )
            }
        },
        confirmButton = {
            Button(onClick = onOpenSettings, colors = ButtonDefaults.buttonColors(containerColor = PurplePrimary)) {
                Text("Allow", color = OnAccent, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onUseBrowser) { Text("Use browser instead", color = TextSecondary) }
        }
    )
}

/** One-time "Enjoying Audiofy?" card; tapping a star opens the feedback sheet. */
@Composable
fun ReviewPromptCard(onRate: (Int) -> Unit, onDismiss: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(ObsidianSurfaceElevated)
            .border(1.dp, ObsidianBorder, RoundedCornerShape(14.dp))
            .padding(start = 14.dp, end = 4.dp, top = 8.dp, bottom = 4.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Enjoying Audiofy?", style = MaterialTheme.typography.titleMedium)
                Text("Tap a star. It takes 5 seconds and shapes the next update.", style = MaterialTheme.typography.bodySmall)
            }
            IconButton(onClick = onDismiss) {
                Icon(Icons.Rounded.Close, contentDescription = "Not now", tint = TextSecondary, modifier = Modifier.size(18.dp))
            }
        }
        StarRow(rating = 0, onRate = onRate, size = 28)
    }
}

/** Asked on the launch after a crash; the log stays on the phone unless the user taps Send. */
@Composable
fun CrashReportDialog(onSend: (note: String) -> Unit, onDismiss: () -> Unit) {
    var note by rememberSaveable { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ObsidianSurface,
        title = { Text("Audiofy closed unexpectedly") },
        text = {
            Column {
                Text(
                    "Send a crash report so we can fix it? It contains the technical error, app version, Android version and phone model, nothing personal.",
                    style = MaterialTheme.typography.bodyMedium
                )
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it.take(1000) },
                    label = { Text("What were you doing? (optional)") },
                    modifier = Modifier.fillMaxWidth(),
                    colors = fieldColors()
                )
            }
        },
        confirmButton = {
            Button(onClick = { onSend(note.trim()) }, colors = ButtonDefaults.buttonColors(containerColor = PurplePrimary)) {
                Text("Send report", color = OnAccent, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Don't send", color = TextSecondary) }
        }
    )
}

/** Simple tappable row used in Settings → About. */
@Composable
fun AboutRow(title: String, subtitle: String? = null, onClick: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .selectable(selected = false, onClick = onClick, role = Role.Button)
            .padding(vertical = 10.dp, horizontal = 4.dp)
    ) {
        Text(title, style = MaterialTheme.typography.titleMedium)
        if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodySmall)
    }
}
