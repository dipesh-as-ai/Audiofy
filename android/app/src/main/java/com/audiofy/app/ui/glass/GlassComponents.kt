package com.audiofy.app.ui.glass

import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.heading
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Waves
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.audiofy.app.ui.theme.Aqua
import com.audiofy.app.ui.theme.AudiofyPalette
import android.graphics.Matrix
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.unit.IntOffset
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

/**
 * The app backdrop. Aqua themes: the water image with drifting caustics and flowing wave lines.
 * Calm glass themes: a still backdrop of soft colour orbs for the frosted panels to sit on.
 */
@Composable
fun AquaBackground(modifier: Modifier = Modifier) {
    val palette = Aqua
    if (!palette.liquid) {
        CalmBackground(palette, modifier)
        return
    }
    val image = ImageBitmap.imageResource(palette.backgroundRes)
    val clock = LocalWaterClock.current
    val motion = LocalEffects.current.motion
    Spacer(
        modifier
            .fillMaxSize()
            .graphicsLayer()
            .drawWithCache {
                val scale = max(size.width / image.width, size.height / image.height)
                val dw = image.width * scale
                val dx = (size.width - dw) / 2f
                val base = Matrix().apply { setScale(scale, scale); postTranslate(dx, 0f) }
                val light = palette.isLight
                val screen = android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.SCREEN)
                fun layer(fadeFrom: Float, fadeTo: Float, alpha: Float): Pair<android.graphics.Paint, android.graphics.Shader> {
                    val bitmapShader = android.graphics.BitmapShader(
                        image.asAndroidBitmap(), android.graphics.Shader.TileMode.CLAMP, android.graphics.Shader.TileMode.CLAMP
                    ).apply { setLocalMatrix(base) }
                    // Soft mask so the moving copy has no visible edge
                    val mask = android.graphics.LinearGradient(
                        0f, fadeFrom, 0f, fadeTo,
                        android.graphics.Color.TRANSPARENT, android.graphics.Color.BLACK, android.graphics.Shader.TileMode.CLAMP
                    )
                    val shader = android.graphics.ComposeShader(bitmapShader, mask, android.graphics.PorterDuff.Mode.DST_IN)
                    val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG or android.graphics.Paint.FILTER_BITMAP_FLAG).apply {
                        this.shader = shader
                        this.alpha = (alpha * 255).toInt()
                        if (!light) xfermode = screen
                    }
                    return paint to shader
                }
                val h = size.height
                val causticA = layer(h * 0.58f, h * 0.74f, if (light) 0.34f else 0.55f)
                val causticB = layer(h * 0.58f, h * 0.74f, if (light) 0.26f else 0.45f)
                val rays = layer(h * 0.34f, h * 0.12f, if (light) 0.38f else 0.55f)
                val drift = Matrix()
                val lineColor = Color.White
                val wave = Path()
                val lines = listOf(
                    // y, amplitude dp, wavelength dp, speed dp/s, alpha, width dp
                    floatArrayOf(0.035f, 5f, 210f, 26f, 0.40f, 1.6f),
                    floatArrayOf(0.085f, 4f, 160f, -18f, 0.28f, 1.2f),
                    floatArrayOf(0.15f, 6f, 260f, 14f, 0.18f, 1.0f),
                    floatArrayOf(0.80f, 5f, 190f, -22f, 0.30f, 1.3f),
                    floatArrayOf(0.87f, 6f, 230f, 30f, 0.45f, 1.6f),
                    floatArrayOf(0.935f, 4f, 150f, -26f, 0.55f, 1.8f)
                )
                val nativeBg = android.graphics.Paint().apply { color = palette.bg.toArgb() }
                onDrawBehind {
                    drawIntoCanvas { c ->
                        val nc = c.nativeCanvas
                        nc.drawRect(0f, 0f, size.width, size.height, nativeBg)
                        nc.drawBitmap(image.asAndroidBitmap(), base, null)
                    }
                    if (!motion) return@onDrawBehind
                    val t = clock.value
                    drawIntoCanvas { c ->
                        val nc = c.nativeCanvas
                        // 1. Caustic water: two copies drifting against each other → light dances
                        drift.setTranslate(sin(t * 0.33f) * 16.dp.toPx(), cos(t * 0.27f) * 7.dp.toPx())
                        causticA.second.setLocalMatrix(drift)
                        nc.drawRect(0f, h * 0.55f, size.width, h, causticA.first)
                        drift.setTranslate(-sin(t * 0.29f + 2.1f) * 14.dp.toPx(), sin(t * 0.21f + 1.3f) * 6.dp.toPx())
                        causticB.second.setLocalMatrix(drift)
                        nc.drawRect(0f, h * 0.55f, size.width, h, causticB.first)
                        // 2. Light rays / silver smoke at the top sway slowly
                        drift.setTranslate(sin(t * 0.16f) * 22.dp.toPx(), cos(t * 0.13f) * 5.dp.toPx())
                        rays.second.setLocalMatrix(drift)
                        nc.drawRect(0f, 0f, size.width, h * 0.36f, rays.first)
                    }
                    // 3. Flowing wave lines: light currents at the top, ripples at the bottom
                    for (l in lines) {
                        val y0 = h * l[0]
                        val a = l[1].dp.toPx()
                        val k = (2 * PI / l[2].dp.toPx()).toFloat()
                        val shift = t * l[3].dp.toPx() * k
                        wave.reset()
                        var x = -8f
                        wave.moveTo(x, y0 + a * sin(x * k + shift))
                        val step = 14.dp.toPx()
                        while (x < size.width + 8f) {
                            x += step
                            wave.lineTo(x, y0 + a * sin(x * k + shift) + a * 0.35f * sin(x * k * 2.3f - shift * 0.7f))
                        }
                        drawPath(wave, lineColor, alpha = l[4] * (0.75f + 0.25f * sin(t * 0.8f + l[0] * 40f)), style = Stroke(l[5].dp.toPx(), cap = StrokeCap.Round))
                    }
                }
            }
    )
}

/** Still, soft colour orbs on the theme colour; drawn once per size, never animated. */
@Composable
private fun CalmBackground(palette: AudiofyPalette, modifier: Modifier) {
    Spacer(
        modifier
            .fillMaxSize()
            .drawWithCache {
                val w = size.width
                val h = size.height
                // (x, y, radius) as fractions of the width/height
                val spots = listOf(
                    Triple(0.92f * w, 0.06f * h, 0.95f * w),
                    Triple(0.02f * w, 0.48f * h, 0.85f * w),
                    Triple(0.75f * w, 0.98f * h, 1.0f * w)
                )
                val brushes = palette.orbs.zip(spots).map { (c, s) ->
                    Triple(Brush.radialGradient(listOf(c, c.copy(alpha = 0f)), Offset(s.first, s.second), s.third), Offset(s.first, s.second), s.third)
                }
                onDrawBehind {
                    drawRect(palette.bg)
                    for ((b, c, r) in brushes) drawCircle(b, r, c)
                }
            }
    )
}

/** Brush-stroke wave under screen titles: thick on the left, fading out to the right. */
@Composable
fun WaveUnderline(modifier: Modifier = Modifier, width: Dp = 120.dp) {
    val palette = Aqua
    val color = when {
        !palette.liquid -> palette.accentGlow
        palette.isLight -> Color(0xFF2BA6C6)
        else -> Color.White
    }
    val clock = LocalWaterClock.current
    Box(
        modifier
            .width(width)
            .height(14.dp)
            .drawWithCache {
                val brush: Brush = if (palette.solid) SolidColor(color) else Brush.horizontalGradient(
                    0f to color, 0.55f to color.copy(alpha = 0.75f), 1f to color.copy(alpha = 0f)
                )
                val path = Path()
                val stroke = Stroke(width = 3.6.dp.toPx(), cap = StrokeCap.Round)
                onDrawBehind {
                    // Brush-stroke curve with a small ripple travelling along it
                    val t = clock.value
                    path.reset()
                    val n = 28
                    for (i in 0..n) {
                        val u = i / n.toFloat()
                        val base = (1 - u) * (1 - u) * (1 - u) * 0.85f + 3 * (1 - u) * (1 - u) * u * 0.10f +
                            3 * (1 - u) * u * u * 0.15f + u * u * u * 0.35f
                        val y = size.height * base + sin(u * 9f - t * 3.2f) * 1.3.dp.toPx() * (1f - u * 0.5f)
                        val x = size.width * u
                        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                    }
                    drawPath(path, brush, style = stroke)
                }
            }
    )
}

/** Big screen title (34 sp), optional subtitle, wave underline, glass buttons on the right. */
@Composable
fun ScreenHeader(
    title: String,
    subtitle: String? = null,
    modifier: Modifier = Modifier,
    actions: @Composable RowScope.() -> Unit = {}
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = 20.dp, end = 16.dp, top = 14.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Screen titles and section titles are headings: TalkBack users jump between them
        Column(Modifier.weight(1f).semantics(mergeDescendants = false) { heading() }) {
            FitText(title, MaterialTheme.typography.displaySmall)
            if (subtitle != null) {
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodyLarge,
                    color = Aqua.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.height(4.dp))
            WaveUnderline()
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            actions()
        }
    }
}

/** Single-line title that shrinks (down to 70%) instead of being cut off. */
@Composable
private fun FitText(text: String, style: androidx.compose.ui.text.TextStyle, minScale: Float = 0.7f) {
    var scale by androidx.compose.runtime.remember(text) { androidx.compose.runtime.mutableFloatStateOf(1f) }
    Text(
        text,
        style = style.copy(fontSize = style.fontSize * scale, lineHeight = style.lineHeight * scale),
        maxLines = 1,
        softWrap = false,
        overflow = if (scale <= minScale) TextOverflow.Ellipsis else TextOverflow.Clip,
        onTextLayout = { r -> if (r.hasVisualOverflow && scale > minScale) scale = maxOf(minScale, scale - 0.04f) }
    )
}

/** Section title row: wave icon, 22 sp title, optional subtitle and "See all ›". */
@Composable
fun SectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    icon: ImageVector = Icons.Rounded.Waves,
    subtitle: String? = null,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null
) {
    val palette = Aqua
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = 18.dp, end = 12.dp, top = 20.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = palette.accentGlow.copy(alpha = 0.9f), modifier = Modifier.size(24.dp))
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(
                title,
                style = MaterialTheme.typography.headlineMedium,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.semantics { heading() }
            )
            if (subtitle != null) {
                Text(subtitle, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        if (actionLabel != null && onAction != null) {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .clickable(onClick = onAction)
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    actionLabel,
                    style = MaterialTheme.typography.labelLarge,
                    color = if (palette.isLight) palette.accentSoft else palette.textPrimary
                )
                Icon(
                    Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                    contentDescription = null,
                    tint = if (palette.isLight) palette.accentSoft else palette.textPrimary,
                    modifier = Modifier.size(20.dp)
                )
            }
        } else if (onAction != null) {
            GlassCircleButton(
                icon = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = "Open $title",
                onClick = onAction,
                size = 40.dp
            )
        }
    }
}

/** Round glass button (header actions). [badge] shows a small count; [spinning] rotates the icon. */
@Composable
fun GlassCircleButton(
    icon: ImageVector,
    contentDescription: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 46.dp,
    badge: String? = null,
    spinning: Boolean = false,
    tint: Color = Aqua.textPrimary
) {
    val angle = if (spinning && LocalEffects.current.motion) {
        val t = rememberInfiniteTransition(label = "spin")
        val a by t.animateFloat(0f, 360f, infiniteRepeatable(tween(1100, easing = LinearEasing), RepeatMode.Restart), label = "spin")
        a
    } else 0f
    Box(
        modifier = modifier
            // At least 48dp to tap, however small the bubble looks
            .minimumInteractiveComponentSize()
            .size(size)
            .glass(CircleShape, water = 0.3f, bubbles = size >= 44.dp, seed = icon.name.hashCode(), pressable = true)
            .clip(CircleShape)
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription, tint = tint, modifier = Modifier.size(size * 0.46f).rotate(angle))
        if (badge != null) {
            Box(
                Modifier
                    .align(Alignment.TopEnd)
                    .padding(4.dp)
                    .size(18.dp)
                    .clip(CircleShape)
                    .background(Aqua.tagBg),
                contentAlignment = Alignment.Center
            ) {
                Text(badge, color = Aqua.onTag, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

/** Glass chip / filter / button. Selected (or primary) uses the accent pill. */
@Composable
fun GlassPill(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    selected: Boolean = false,
    height: Dp = 46.dp,
    seed: Int = text.hashCode()
) {
    val palette = Aqua
    val compact = height <= 40.dp
    val content = if (selected) palette.onPill else palette.textPrimary
    Row(
        modifier = modifier
            .height(height)
            .glass(RoundedCornerShape(50), water = if (selected) 0.18f else 0.26f, selected = selected, bubbles = false, seed = seed, pressable = true)
            .clip(RoundedCornerShape(50))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = if (compact) 13.dp else 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = if (selected) content else palette.accentGlow, modifier = Modifier.size(if (compact) 18.dp else 20.dp))
            Spacer(Modifier.width(if (compact) 6.dp else 8.dp))
        }
        Text(
            text,
            style = if (compact) MaterialTheme.typography.labelMedium.copy(fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold)
            else MaterialTheme.typography.labelLarge,
            color = content,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

data class Segment(val label: String, val icon: ImageVector, val weight: Float = 1f)

/** 3-way glass switch (Search modes). The selected segment is the accent pill. */
@Composable
fun GlassSegmented(
    segments: List<Segment>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = Aqua
    val motion = LocalEffects.current.motion
    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(54.dp)
            .glass(RoundedCornerShape(50), water = 0.22f, seed = 3)
            .padding(4.dp)
    ) {
        val total = segments.sumOf { it.weight.toDouble() }.toFloat()
        val widths = segments.map { maxWidth * (it.weight / total) }
        val starts = widths.runningFold(0.dp) { acc, w -> acc + w }
        // The selected pill slides (and stretches) to the tapped segment
        val pillX by animateDpAsState(
            starts[selectedIndex.coerceIn(0, segments.lastIndex)],
            if (motion) spring(dampingRatio = 0.7f, stiffness = Spring.StiffnessMediumLow) else snap(),
            label = "segX"
        )
        val pillW by animateDpAsState(
            widths[selectedIndex.coerceIn(0, segments.lastIndex)],
            if (motion) spring(dampingRatio = 0.7f, stiffness = Spring.StiffnessMediumLow) else snap(),
            label = "segW"
        )
        Box(
            Modifier
                .offset { IntOffset(pillX.roundToPx(), 0) }
                .width(pillW)
                .fillMaxHeight()
                .glass(RoundedCornerShape(50), water = 0.2f, selected = true, bubbles = false, glow = false)
        )
        Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
            segments.forEachIndexed { i, s ->
                val selected = i == selectedIndex
                val press = remember { MutableInteractionSource() }
                val pressed by press.collectIsPressedAsState()
                val scale by animateFloatAsState(if (pressed) 0.92f else 1f, spring(dampingRatio = 0.5f), label = "segPress")
                Row(
                    modifier = Modifier
                        .width(widths[i])
                        .fillMaxHeight()
                        .graphicsLayer { scaleX = scale; scaleY = scale }
                        .clip(RoundedCornerShape(50))
                        .clickable(interactionSource = press, indication = null, role = Role.Tab) { onSelect(i) }
                        .padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    val tint by animateColorAsState(if (selected) palette.onPill else palette.textPrimary, tween(260), label = "segTint")
                    val iconTint by animateColorAsState(if (selected) palette.onPill else palette.accentGlow, tween(260), label = "segIcon")
                    Icon(s.icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(5.dp))
                    Text(
                        s.label,
                        color = tint,
                        style = MaterialTheme.typography.labelMedium.copy(fontSize = 13.sp, fontWeight = FontWeight.SemiBold),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        softWrap = false
                    )
                }
            }
        }
    }
}

/** Small dark tag with light text: PREVIEW, For you, Radio. */
@Composable
fun TagBadge(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        color = Aqua.onTag,
        style = MaterialTheme.typography.labelMedium,
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(Aqua.tagBg)
            .padding(horizontal = 10.dp, vertical = 4.dp)
    )
}

/** Small round glass play button used on tiles and cards. */
@Composable
fun GlassPlayBubble(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 40.dp,
    icon: ImageVector = Icons.Rounded.PlayArrow,
    contentDescription: String = "Play"
) {
    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .size(size)
            .glass(CircleShape, water = 0f, bubbles = false, pressable = true)
            .clip(CircleShape)
            .background(Color.White.copy(alpha = if (Aqua.isLight) 0.55f else 0.85f))
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription, tint = if (Aqua.isLight) Aqua.textPrimary else Color(0xFF0A0A0A), modifier = Modifier.size(size * 0.55f))
    }
}

/**
 * Artwork tile with water over the bottom of the art, an optional top-left tag and a bottom-right
 * action bubble (Imported playlists, Explore cards, Jump back in).
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ArtTile(
    artUri: String?,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    corner: Dp = 22.dp,
    badge: String? = null,
    seed: Int = 0,
    onClick: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
    /** Fill-and-drain on touch; on by default when the tile itself is clickable. */
    pressable: Boolean = onClick != null,
    action: (@Composable BoxScope.() -> Unit)? = null
) {
    val shape = RoundedCornerShape(corner)
    Box(
        modifier = modifier
            .glass(shape, water = 0.22f, overlay = true, seed = seed, pressable = pressable)
            .clip(shape)
            .then(
                if (onClick != null) Modifier.combinedClickable(onClick = onClick, onLongClick = onLongClick)
                else Modifier
            )
    ) {
        ArtOrPlaceholder(artUri, contentDescription, Modifier.fillMaxSize())
        if (badge != null) TagBadge(badge, Modifier.align(Alignment.TopStart).padding(10.dp))
        if (action != null) {
            Box(Modifier.align(Alignment.BottomEnd).padding(10.dp)) { action() }
        }
    }
}

@Composable
private fun ArtOrPlaceholder(uri: String?, contentDescription: String?, modifier: Modifier) {
    val palette = Aqua
    Box(
        modifier.background(if (palette.solid) SolidColor(palette.accentDeep) else Brush.linearGradient(listOf(palette.accentDeep, palette.surfaceElevated))),
        contentAlignment = Alignment.Center
    ) {
        Icon(Icons.Rounded.MusicNote, null, tint = palette.accentSoft.copy(alpha = 0.6f), modifier = Modifier.size(36.dp))
        if (!uri.isNullOrBlank()) {
            AsyncImage(model = uri, contentDescription = contentDescription, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        }
    }
}

/** Round artist photo inside a glass bubble with water across the bottom; name underneath. */
@Composable
fun BubbleAvatar(
    imageUrl: String?,
    name: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 80.dp
) {
    val palette = Aqua
    Column(
        modifier = modifier
            .width(size + 12.dp)
            .clip(RoundedCornerShape(16.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            Modifier
                .size(size)
                .glass(CircleShape, water = 0.26f, overlay = true, seed = name.hashCode(), pressable = true)
                .clip(CircleShape)
                .background(if (palette.solid) SolidColor(palette.accentDeep) else Brush.linearGradient(listOf(palette.accentDeep, palette.surfaceElevated))),
            contentAlignment = Alignment.Center
        ) {
            Text(
                name.trim().take(1).uppercase(),
                style = MaterialTheme.typography.headlineLarge,
                color = palette.accentSoft
            )
            if (!imageUrl.isNullOrBlank()) {
                AsyncImage(model = imageUrl, contentDescription = name, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            name,
            style = MaterialTheme.typography.titleSmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
    }
}

/** General glass card (Library rows, Spotify import, banners). */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    corner: Dp = 24.dp,
    water: Float = 0.22f,
    seed: Int = 0,
    onClick: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
    contentPadding: Dp = 12.dp,
    /** Accent fill in light, liquid-silver chrome in dark (dark Home quick picks). */
    selected: Boolean = false,
    content: @Composable RowScope.() -> Unit
) {
    val shape = RoundedCornerShape(corner)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .glass(shape, water = water, seed = seed, selected = selected, pressable = onClick != null || onLongClick != null)
            .clip(shape)
            .then(
                if (onClick != null) Modifier.combinedClickable(onClick = onClick, onLongClick = onLongClick)
                else Modifier
            )
            .padding(contentPadding),
        verticalAlignment = Alignment.CenterVertically,
        content = content
    )
}
