package com.aurades.app.service

import com.aurades.app.data.FocusSoundOption
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class FocusSoundServiceState(
    val sound: FocusSoundOption = FocusSoundOption.OFF,
    val customTrackId: String? = null,
    val customTrackName: String? = null,
    val isPlaying: Boolean = false,
    val volumePercent: Int = 65,
    val isServiceRunning: Boolean = false,
    val stoppedExternally: Boolean = false
)

/**
 * Shared process-wide reactive state bridge between [FocusSoundService] and [AuraPodViewModel].
 */
object FocusSoundStateHolder {

    private val _state = MutableStateFlow(FocusSoundServiceState())
    val state: StateFlow<FocusSoundServiceState> = _state.asStateFlow()

    fun isServiceRunning(): Boolean = _state.value.isServiceRunning

    fun update(
        sound: FocusSoundOption,
        isPlaying: Boolean,
        volumePercent: Int,
        isServiceRunning: Boolean,
        stoppedExternally: Boolean = false,
        customTrackId: String? = null,
        customTrackName: String? = null
    ) {
        val hasAudio = sound != FocusSoundOption.OFF || !customTrackId.isNullOrBlank()
        val effectivePlaying = hasAudio && isPlaying
        _state.value = FocusSoundServiceState(
            sound = sound,
            customTrackId = customTrackId,
            customTrackName = customTrackName,
            isPlaying = effectivePlaying,
            volumePercent = volumePercent.coerceIn(0, 100),
            isServiceRunning = isServiceRunning,
            stoppedExternally = stoppedExternally
        )
    }

    fun reset(stoppedExternally: Boolean = false) {
        _state.value = FocusSoundServiceState(
            sound = FocusSoundOption.OFF,
            customTrackId = null,
            customTrackName = null,
            isPlaying = false,
            volumePercent = _state.value.volumePercent,
            isServiceRunning = false,
            stoppedExternally = stoppedExternally
        )
    }
}
