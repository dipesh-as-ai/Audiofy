package com.audiofy.app.ui.glass

import android.graphics.BitmapShader
import android.graphics.Matrix
import android.graphics.Shader
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.CacheDrawScope
import androidx.compose.ui.draw.DrawResult
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.audiofy.app.ui.theme.Aqua
import com.audiofy.app.ui.theme.AudiofyPalette
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * The Aqua Glass surface: translucent fill, top sheen, flowing water in the bottom with a bright
 * crest, rising bubbles, a specular line, a gradient rim and (FULL effects) a luminous halo.
 *
 * Cost: the glass body is rasterised once per size into a bitmap. The water is two small
 * one-wavelength textures slid along the surface outline (shader offset only), so a frame of
 * flowing water is two path draws, no geometry rebuilt and no clipping.
 *
 * @param water fraction of the height filled with water at rest (0 = none)
 * @param pressable fill-and-drain: water rises to the top while pressed and drains on release
 * @param motion wave speed multiplier (the mini player flows faster while music plays)
 */
@Composable
fun Modifier.glass(
    shape: Shape,
    water: Float = 0.24f,
    bubbles: Boolean = true,
    glow: Boolean = true,
    selected: Boolean = false,
    overlay: Boolean = false,
    seed: Int = 0,
    pressable: Boolean = false,
    motion: Float = 1f
): Modifier {
    val palette = Aqua
    val effects = LocalEffects.current
    val clock = LocalWaterClock.current
    // Calm glass themes: no water, bubbles or halo, just frosted glass with a crisp rim
    val drawBubbles = bubbles && effects.bubbles && palette.liquid
    val drawGlow = glow && effects.glow && palette.liquid
    val fill: State<Float>? = if (pressable) rememberPressFill() else null
    val layered = if (fill != null) {
        // Own layer + a slight press-in scale; the scale is a layer property (no redraw)
        this.graphicsLayer {
            val s = 1f - 0.035f * fill.value
            scaleX = s
            scaleY = s
        }.then(fill.let { (it as PressFillState).detector })
    } else {
        // Own layer, so per-frame water only re-records this surface
        this.graphicsLayer()
    }
    return layered.drawWithCache {
        buildGlass(palette, shape, if (palette.liquid) water else 0f, drawBubbles, drawGlow, selected, overlay, seed, clock, motion, fill)
    }
}

/** Water level of a pressable surface: 0 at rest, 1 completely full. */
private class PressFillState(private val anim: Animatable<Float, *>, val detector: Modifier) : State<Float> {
    override val value: Float get() = anim.value
}

@Composable
private fun rememberPressFill(): State<Float> {
    val anim = remember { Animatable(0f) }
    var holding by remember { mutableStateOf(false) }
    var taps by remember { mutableIntStateOf(0) }
    LaunchedEffect(holding, taps) {
        if (holding) {
            anim.animateTo(1f, tween(520, easing = FastOutSlowInEasing))
        } else if (taps > 0 || anim.value > 0f) {
            // A quick tap still splashes visibly before draining
            if (anim.value < 0.55f) anim.animateTo(0.6f, tween(180, easing = FastOutSlowInEasing))
            anim.animateTo(0f, tween(760, easing = LinearOutSlowInEasing))
        }
    }
    val detector = remember {
        // Observes touches without consuming them, so clicks, long-presses and scrolling work as before
        Modifier.pointerInput(Unit) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                val slop = viewConfiguration.touchSlop
                // Wait a moment: if the finger starts scrolling, don't fill at all
                val early: Boolean? = withTimeoutOrNull(70L) {
                    var result: Boolean? = null
                    while (result == null) {
                        val change = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == down.id }
                        result = when {
                            change == null -> true
                            !change.pressed -> false
                            (change.position - down.position).getDistance() > slop -> true
                            else -> null
                        }
                    }
                    result
                }
                when (early) {
                    true -> Unit // scroll or cancel
                    false -> taps++ // quick tap
                    null -> {
                        holding = true
                        while (true) {
                            val change = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed || (change.position - down.position).getDistance() > slop) break
                        }
                        holding = false
                    }
                }
            }
        }
    }
    return remember(anim, detector) { PressFillState(anim, detector) }
}

private val DarkGlassBase = Color(0x99050607)

/** Bigger surfaces than this (≈ a full screen) are drawn live instead of cached. */
private const val MAX_CACHED_PIXELS = 2_600_000L

private fun CacheDrawScope.buildGlass(
    p: AudiofyPalette,
    shape: Shape,
    water: Float,
    bubbles: Boolean,
    glow: Boolean,
    selected: Boolean,
    overlay: Boolean,
    seed: Int,
    clock: State<Float>,
    motion: Float,
    fill: State<Float>?
): DrawResult {
    val surface = size
    val outline = shape.createOutline(size, layoutDirection, this)
    val path = Path().apply { addOutline(outline) }
    val nativePath = path.asAndroidPath()
    val rimWidth = if (p.liquid) 1.2.dp.toPx() else 1.dp.toPx()
    val fillBrush: Brush = when {
        p.solid -> SolidColor(if (selected) p.pillTop else p.glassTop)
        selected -> Brush.verticalGradient(listOf(p.pillTop, p.pillBottom))
        else -> Brush.verticalGradient(listOf(p.glassTop, p.glassBottom))
    }
    val sheen = Brush.verticalGradient(
        0f to p.highlight.copy(alpha = if (selected) 0.35f else if (p.liquid) 0.45f else 0.28f),
        0.42f to Color.Transparent,
        endY = size.height
    )
    val rim: Brush = if (p.solid) SolidColor(p.rimTop) else Brush.verticalGradient(listOf(p.rimTop, p.rimBottom))
    val specular = Brush.horizontalGradient(0.12f to Color.Transparent, 0.5f to p.highlight, 0.88f to Color.Transparent)
    val glowStrokes = if (glow) listOf(6.dp.toPx() to 0.14f, 2.5.dp.toPx() to 0.34f) else emptyList()

    // ---- Water geometry ----
    val amp = (size.height * 0.075f).coerceIn(2.dp.toPx(), 6.dp.toPx())
    // Tall content cards keep a thin band so the water never reaches their text
    val depth = if (!overlay && size.height > 120.dp.toPx()) min(size.height * water, 14.dp.toPx()) else size.height * water
    val restLevel = if (water > 0f) size.height - depth else size.height + amp * 3f
    val wavelength = (size.height * 1.35f).coerceIn(46.dp.toPx(), 150.dp.toPx())
    val waterColors = when {
        !selected -> listOf(p.waterTop, p.waterBottom)
        p.isLight -> listOf(Color.White.copy(alpha = 0.10f), Color.White.copy(alpha = 0.30f))
        else -> listOf(Color(0x1A8E979F), Color(0x998E979F))
    }
    val liquid = p.liquid
    val tex = if (!liquid) null else WaterTextures.get(
        this, wavelength.roundToInt().coerceAtLeast(8), amp, max(depth, 16.dp.toPx()),
        waterColors[0], waterColors[1], p.waterCrest
    )
    val backShader = tex?.let { BitmapShader(it.back.asAndroidBitmap(), Shader.TileMode.REPEAT, Shader.TileMode.CLAMP) }
    val frontShader = tex?.let { BitmapShader(it.front.asAndroidBitmap(), Shader.TileMode.REPEAT, Shader.TileMode.CLAMP) }
    val backPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG or android.graphics.Paint.FILTER_BITMAP_FLAG)
        .apply { shader = backShader; alpha = 140 }
    val frontPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG or android.graphics.Paint.FILTER_BITMAP_FLAG)
        .apply { shader = frontShader }
    val matrix = Matrix()
    val frontSpeed = 22.dp.toPx() * motion
    val backSpeed = 13.dp.toPx() * motion
    val bubbleSpecs = if (bubbles && water > 0f) BubbleLayout.specs(surface, seed, density) else emptyList()
    val bubbleStroke = Stroke(0.8.dp.toPx())

    fun wrap(x: Float, w: Int): Float = ((x % w) + w) % w

    fun DrawScope.drawWater() {
        val f = fill?.value ?: 0f
        if (tex == null || backShader == null || frontShader == null) {
            // Calm glass press: the pane brightens a little instead of filling with water
            if (f > 0.002f) drawPath(path, p.highlight, alpha = 0.16f * f)
            return
        }
        if (water <= 0f && f <= 0.002f) return
        val t = clock.value
        val level = restLevel + (-amp * 3f - restLevel) * f
        val bob = sin(t * 1.3f + seed) * amp * 0.22f
        val texTop = level - tex.midY
        drawIntoCanvas { c ->
            matrix.setTranslate(wrap(t * backSpeed + seed * 7f, tex.width), texTop - bob)
            backShader.setLocalMatrix(matrix)
            c.nativeCanvas.drawPath(nativePath, backPaint)
            matrix.setTranslate(wrap(-t * frontSpeed + seed * 13f, tex.width), texTop + bob)
            frontShader.setLocalMatrix(matrix)
            c.nativeCanvas.drawPath(nativePath, frontPaint)
        }
        // Bubbles rise from the bottom and pop at the surface
        val bottom = surface.height - 3.dp.toPx()
        for (b in bubbleSpecs) {
            val phase = ((t * b.speed + b.offset) % 1f + 1f) % 1f
            val y = bottom - (bottom - level) * phase
            if (y - b.radius < level) continue
            val fade = min(1f, phase * 5f) * min(1f, (1f - phase) * 3f)
            val x = b.x + sin(t * 2.2f + b.offset * 6.3f) * 1.4.dp.toPx()
            val center = Offset(x, y)
            drawCircle(p.bubble, b.radius, center, alpha = 0.22f * fade)
            drawCircle(p.bubble, b.radius, center, alpha = fade, style = bubbleStroke)
            drawCircle(p.bubble, b.radius * 0.28f, center + Offset(-b.radius * 0.35f, -b.radius * 0.35f), alpha = fade)
        }
    }

    fun DrawScope.drawRim() {
        if (!p.solid) drawLine(
            specular,
            Offset(surface.width * 0.14f, 1.8.dp.toPx()),
            Offset(surface.width * 0.86f, 1.8.dp.toPx()),
            strokeWidth = 1.4.dp.toPx(),
            cap = StrokeCap.Round
        )
        drawPath(path, rim, style = Stroke(rimWidth))
    }

    /** The static body: halo, base, fill and sheen (overlay surfaces: halo and sheen only). */
    fun DrawScope.drawBody() {
        for ((w, a) in glowStrokes) drawPath(path, p.glow, alpha = a, style = Stroke(w))
        if (!overlay) {
            // Dark: smoked base so the bright background streaks don't run through the text
            if (liquid && !p.isLight && !selected) drawPath(path, DarkGlassBase)
            drawPath(path, fillBrush)
        }
        if (!p.solid) drawPath(path, sheen)
    }

    val pad = if (glow) ceil(4.dp.toPx()) else 1f
    val body: ImageBitmap? = run {
        val bw = ceil(surface.width + 2 * pad).toInt()
        val bh = ceil(surface.height + 2 * pad).toInt()
        if (bw <= 2 || bh <= 2 || bw.toLong() * bh > MAX_CACHED_PIXELS) null
        else ImageBitmap(bw, bh).also { bmp ->
            CanvasDrawScope().draw(this, layoutDirection, Canvas(bmp), Size(bw.toFloat(), bh.toFloat())) {
                translate(pad, pad) { drawBody() }
            }
        }
    }

    return onDrawWithContent {
        if (overlay) drawContent()
        if (body != null) drawImage(body, Offset(-pad, -pad)) else drawBody()
        drawWater()
        drawRim()
        if (!overlay) drawContent()
    }
}

/** One wavelength of water, tiled sideways: back wave and front wave with its crest. */
internal class WaterTexture(val front: ImageBitmap, val back: ImageBitmap, val width: Int, val midY: Float)

internal object WaterTextures {
    private val cache = object : LinkedHashMap<String, WaterTexture>(32, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, WaterTexture>?) = size > 64
    }

    fun get(density: Density, width: Int, amp: Float, depth: Float, top: Color, bottom: Color, crest: Color): WaterTexture {
        val key = "$width|${amp.roundToInt()}|${depth.roundToInt()}|${top.toArgb()}|${bottom.toArgb()}|${crest.toArgb()}"
        synchronized(cache) { cache[key]?.let { return it } }
        val tex = build(density, width, amp, depth, top, bottom, crest)
        synchronized(cache) { cache[key] = tex }
        return tex
    }

    private fun build(density: Density, width: Int, amp: Float, depth: Float, top: Color, bottom: Color, crest: Color): WaterTexture {
        val midY = amp * 2.4f
        val height = ceil(midY + amp + depth).toInt().coerceAtLeast(4)
        val gradient = Brush.verticalGradient(listOf(top, bottom), startY = midY - amp * 1.5f, endY = height.toFloat())
        val crestWidth = with(density) { 1.4.dp.toPx() }
        val step = width / 36f

        fun wavePath(mid: Float, a: Float, shift: Float, closed: Boolean): Path = Path().apply {
            var x = -step
            moveTo(x, mid + a * sin((x / width * 2 * PI + shift).toFloat()))
            while (x <= width + step) {
                x += step
                lineTo(x, mid + a * sin((x / width * 2 * PI + shift).toFloat()))
            }
            if (closed) {
                lineTo(width + step, height.toFloat() + 1f)
                lineTo(-step, height.toFloat() + 1f)
                close()
            }
        }

        fun render(block: DrawScope.() -> Unit): ImageBitmap = ImageBitmap(width, height).also { bmp ->
            CanvasDrawScope().draw(density, LayoutDirection.Ltr, Canvas(bmp), Size(width.toFloat(), height.toFloat()), block)
        }

        val back = render { drawPath(wavePath(midY - amp * 0.9f, amp * 1.2f, 1.9f, closed = true), gradient) }
        val front = render {
            drawPath(wavePath(midY, amp, 0f, closed = true), gradient)
            drawPath(wavePath(midY, amp, 0f, closed = false), crest, style = Stroke(crestWidth, cap = StrokeCap.Round))
        }
        return WaterTexture(front, back, width, midY)
    }
}

internal class BubbleSpec(val x: Float, val radius: Float, val speed: Float, val offset: Float)

/** Deterministic bubbles near the right end of the water: position, size, rise speed. */
internal object BubbleLayout {
    fun specs(size: Size, seed: Int, density: Float): List<BubbleSpec> {
        if (size.width < 40 * density || size.height < 24 * density) return emptyList()
        var s = (seed * 1103515245 + 12345) and 0x7fffffff
        fun next(): Float {
            s = (s * 1103515245 + 12345) and 0x7fffffff
            return (s % 10_000) / 10_000f
        }
        val count = if (size.width > 200 * density) 4 else 2
        return List(count) {
            BubbleSpec(
                x = size.width * (0.58f + 0.36f * next()),
                radius = (1.6f + 2.4f * next()) * density,
                speed = 0.16f + 0.22f * next(),
                offset = next()
            )
        }
    }
}
