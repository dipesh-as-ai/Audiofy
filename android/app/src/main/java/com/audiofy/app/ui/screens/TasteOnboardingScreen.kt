package com.audiofy.app.ui.screens

import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.disabled
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.audiofy.app.data.taste.MusicTaste
import com.audiofy.app.data.taste.StarterArtists
import com.audiofy.app.data.taste.TasteOption
import com.audiofy.app.ui.glass.AquaBackground
import com.audiofy.app.ui.glass.BubbleAvatar
import com.audiofy.app.ui.glass.GlassPill
import com.audiofy.app.ui.theme.Aqua

/**
 * "Which languages do you listen to?": shown once on first open (and from Settings). Step 1 picks
 * languages, step 2 a few artists in them. Suggestions then stay in those languages. Skip is allowed.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TasteOnboardingScreen(
    initial: MusicTaste,
    /** Artist key → photo URL. */
    artistImages: Map<String, String>,
    imageKey: (String) -> String,
    onNeedImages: (List<String>) -> Unit,
    onDone: (MusicTaste) -> Unit,
    onSkip: () -> Unit,
    /** From Settings the close button reads "Cancel" instead of "Skip". */
    fromSettings: Boolean = false
) {
    val palette = Aqua
    var step by rememberSaveable { mutableStateOf(1) }
    // Saved across rotation (a plain remember lost the picks, and Done then saved nothing)
    var optionNames by rememberSaveable { mutableStateOf(initial.options.map { it.name }) }
    var artistList by rememberSaveable { mutableStateOf(initial.artists) }
    val options: Set<TasteOption> = optionNames.mapNotNullTo(LinkedHashSet()) { n -> TasteOption.entries.firstOrNull { it.name == n } }
    val artists: Set<String> = artistList.toSet()
    val suggested = remember(options) { (initial.artists + StarterArtists.forTaste(options)).distinct() }

    BackHandler(enabled = step == 2) { step = 1 }
    LaunchedEffect(step, suggested) { if (step == 2) onNeedImages(suggested) }

    Box(Modifier.fillMaxSize()) {
        AquaBackground()
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
            // Top bar: back on step 2, Skip / Cancel on the right
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (step == 2) {
                    IconButton(onClick = { step = 1 }) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = palette.textPrimary)
                    }
                }
                Spacer(Modifier.weight(1f))
                TextButton(onClick = onSkip) {
                    Text(if (fromSettings) "Cancel" else "Skip", color = palette.textSecondary)
                }
            }

            Column(Modifier.padding(horizontal = 22.dp)) {
                Text(
                    text = if (step == 1) "Which languages do you listen to?" else "Pick a few artists you like",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    color = palette.textPrimary
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = if (step == 1) {
                        "Pick one or more. Home, Explore and the songs that play next stay in these languages."
                    } else {
                        "Tap the ones you love. You can skip this."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.textSecondary
                )
                Spacer(Modifier.height(16.dp))
            }

            Box(Modifier.weight(1f).fillMaxWidth()) {
                if (step == 1) {
                    Column(
                        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp)
                    ) {
                        run {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                TasteOption.entries.forEach { opt ->
                                    val on = opt in options
                                    GlassPill(
                                        text = opt.label,
                                        onClick = { optionNames = TasteOption.entries.filter { it in (if (on) options - opt else options + opt) }.map { it.name } },
                                        selected = on,
                                        icon = if (on) Icons.Rounded.Check else null,
                                        height = 42.dp
                                    )
                                }
                            }
                            Spacer(Modifier.height(14.dp))
                        }
                    }
                } else {
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(3),
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(suggested, key = { it }) { name ->
                            val on = name in artists
                            Box(contentAlignment = Alignment.TopEnd) {
                                BubbleAvatar(
                                    imageUrl = artistImages[imageKey(name)],
                                    name = name,
                                    onClick = { artistList = if (on) artistList - name else artistList + name },
                                    size = 84.dp,
                                    modifier = Modifier.alpha(if (on || artists.isEmpty()) 1f else 0.75f)
                                )
                                if (on) {
                                    Box(
                                        Modifier.padding(top = 2.dp, end = 6.dp).size(26.dp).background(palette.accentGlow, CircleShape),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(Icons.Rounded.CheckCircle, contentDescription = "Selected", tint = palette.onPill, modifier = Modifier.size(22.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Bottom: Continue / Done
            Column(
                Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 14.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                val count = if (step == 1) options.size else artists.size
                Text(
                    text = when {
                        step == 1 && count == 0 -> "Pick at least one to continue"
                        step == 1 -> "$count picked"
                        count == 0 -> "No artists picked: that's fine"
                        else -> "$count artist${if (count == 1) "" else "s"} picked"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textSecondary
                )
                Spacer(Modifier.height(8.dp))
                GlassPill(
                    text = if (step == 1) "Continue" else "Done",
                    onClick = {
                        if (step == 1) {
                            if (options.isNotEmpty()) step = 2
                        } else {
                            // Keep the picked artists in the order they're shown
                            onDone(MusicTaste(options, suggested.filter { it in artists }))
                        }
                    },
                    selected = true,
                    height = 50.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .alpha(if (step == 1 && options.isEmpty()) 0.5f else 1f)
                        .semantics { if (step == 1 && options.isEmpty()) disabled() }
                )
            }
        }
    }
}
