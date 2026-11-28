package com.audiofy.app.playback

import android.media.audiofx.Equalizer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

data class EqualizerBandUi(
    val index: Short,
    val centerFreqHz: Int,
    val levelMb: Short
)

data class EqualizerState(
    val available: Boolean = false,
    val enabled: Boolean = false,
    val minLevelMb: Short = -1500,
    val maxLevelMb: Short = 1500,
    val bands: List<EqualizerBandUi> = emptyList(),
    val presets: List<String> = emptyList(),
    val activePresetIndex: Short = -1
)

@Singleton
class EqualizerManager @Inject constructor() {
    private var equalizer: Equalizer? = null
    private val _state = MutableStateFlow(EqualizerState())
    val state: StateFlow<EqualizerState> = _state.asStateFlow()

    fun attachToSession(audioSessionId: Int) {
        if (audioSessionId == 0) return
        runCatching {
            equalizer?.release()
            val eq = Equalizer(0, audioSessionId).apply {
                enabled = _state.value.enabled
            }
            equalizer = eq
            refreshState()
        }
    }

    fun setEnabled(enabled: Boolean) {
        runCatching {
            equalizer?.enabled = enabled
            _state.value = _state.value.copy(enabled = enabled)
        }
    }

    fun setBandLevel(bandIndex: Short, levelMb: Short) {
        val eq = equalizer ?: return
        runCatching {
            val range = eq.bandLevelRange
            val clamped = levelMb.coerceIn(range[0], range[1])
            eq.setBandLevel(bandIndex, clamped)
            refreshState(activePreset = -1)
        }
    }

    fun usePreset(presetIndex: Short) {
        val eq = equalizer ?: return
        runCatching {
            eq.usePreset(presetIndex)
            refreshState(activePreset = presetIndex)
        }
    }

    fun release() {
        runCatching { equalizer?.release() }
        equalizer = null
    }

    private fun refreshState(activePreset: Short = _state.value.activePresetIndex) {
        val eq = equalizer ?: return
        val range = eq.bandLevelRange
        val bandCount = eq.numberOfBands
        val bands = (0 until bandCount).map { idx ->
            val sIdx = idx.toShort()
            EqualizerBandUi(
                index = sIdx,
                centerFreqHz = eq.getCenterFreq(sIdx) / 1000,
                levelMb = eq.getBandLevel(sIdx)
            )
        }
        val presets = (0 until eq.numberOfPresets).map { idx ->
            eq.getPresetName(idx.toShort())
        }
        _state.value = EqualizerState(
            available = true,
            enabled = eq.enabled,
            minLevelMb = range[0],
            maxLevelMb = range[1],
            bands = bands,
            presets = presets,
            activePresetIndex = activePreset
        )
    }
}
