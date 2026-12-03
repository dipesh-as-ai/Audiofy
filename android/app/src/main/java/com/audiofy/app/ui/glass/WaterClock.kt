package com.audiofy.app.ui.glass

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle

/**
 * One clock (seconds) drives every water animation in the app: waves in glass, background
 * caustics, bubbles. Surfaces read it only while drawing, so it redraws without recomposing.
 * It runs only while the app is on screen and only with FULL effects; otherwise it stands still.
 */
val LocalWaterClock = staticCompositionLocalOf<State<Float>> { mutableFloatStateOf(0f) }

private const val WRAP_SECONDS = 3600f

@Composable
fun rememberWaterClock(running: Boolean): State<Float> {
    val seconds = remember { mutableFloatStateOf(0f) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(running, lifecycle) {
        if (!running) return@LaunchedEffect
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            val base = seconds.floatValue
            val start = withFrameNanos { it }
            while (true) {
                withFrameNanos { now -> seconds.floatValue = (base + (now - start) / 1_000_000_000f) % WRAP_SECONDS }
            }
        }
    }
    return seconds
}
