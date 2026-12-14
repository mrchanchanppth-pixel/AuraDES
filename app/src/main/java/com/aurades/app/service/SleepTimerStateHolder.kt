package com.aurades.app.service

import com.aurades.app.data.SleepTimerPreset
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class SleepTimerState(
    val preset: SleepTimerPreset = SleepTimerPreset.OFF,
    val remainingSeconds: Int = 0,
    val isPaused: Boolean = false,
    val isServiceRunning: Boolean = false
) {
    val isActive: Boolean
        get() = preset != SleepTimerPreset.OFF && remainingSeconds > 0
}

/**
 * Shared process-wide reactive state bridge between [SleepTimerService] and [AuraPodViewModel].
 */
object SleepTimerStateHolder {

    private val _state = MutableStateFlow(SleepTimerState())
    val state: StateFlow<SleepTimerState> = _state.asStateFlow()

    fun isServiceRunning(): Boolean = _state.value.isServiceRunning

    fun update(
        preset: SleepTimerPreset,
        remainingSeconds: Int,
        isPaused: Boolean,
        isServiceRunning: Boolean
    ) {
        val clampedSeconds = remainingSeconds.coerceAtLeast(0)
        val effectivePreset = if (clampedSeconds == 0) SleepTimerPreset.OFF else preset
        _state.value = SleepTimerState(
            preset = effectivePreset,
            remainingSeconds = clampedSeconds,
            isPaused = if (effectivePreset == SleepTimerPreset.OFF) false else isPaused,
            isServiceRunning = isServiceRunning
        )
    }

    fun reset() {
        _state.value = SleepTimerState()
    }
}
