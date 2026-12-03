package com.audiofy.app.ui.glass

import android.app.ActivityManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.PowerManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalContext

/**
 * How much decoration the glass UI may draw.
 *
 * FULL: bubbles, luminous glow, the sliding nav bubble and the moving wave in the mini player.
 * LITE: glass is a gradient + rim only, nothing animates. Picked automatically on low-RAM phones,
 * phones under 4 GB, in Battery Saver, or when the user turns on "Reduce effects".
 */
@Immutable
data class Effects(val full: Boolean) {
    val bubbles: Boolean get() = full
    val glow: Boolean get() = full
    val motion: Boolean get() = full

    companion object {
        val Full = Effects(full = true)
        val Lite = Effects(full = false)

        /** Pure decision, unit-tested. */
        fun decide(userReduce: Boolean, lowRamDevice: Boolean, totalRamBytes: Long, powerSave: Boolean): Effects =
            if (userReduce || lowRamDevice || powerSave || (totalRamBytes in 1 until MIN_FULL_RAM_BYTES)) Lite else Full

        /** "4 GB" phones report a little less than 4 GiB of usable RAM. */
        const val MIN_FULL_RAM_BYTES = 4L * 1024 * 1024 * 1024 - 512L * 1024 * 1024
    }
}

val LocalEffects = staticCompositionLocalOf { Effects.Full }

/** Reads the device once and watches Battery Saver live. */
@Composable
fun rememberEffects(userReduce: Boolean): Effects {
    val context = LocalContext.current
    val device = remember {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val info = ActivityManager.MemoryInfo().also { am?.getMemoryInfo(it) }
        (am?.isLowRamDevice == true) to info.totalMem
    }
    val power = remember { context.getSystemService(Context.POWER_SERVICE) as? PowerManager }
    var powerSave by remember { mutableStateOf(power?.isPowerSaveMode == true) }
    DisposableEffect(context) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context?, i: Intent?) {
                powerSave = power?.isPowerSaveMode == true
            }
        }
        context.registerReceiver(receiver, IntentFilter(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED))
        onDispose { runCatching { context.unregisterReceiver(receiver) } }
    }
    return remember(userReduce, powerSave, device) {
        Effects.decide(userReduce, device.first, device.second, powerSave)
    }
}
