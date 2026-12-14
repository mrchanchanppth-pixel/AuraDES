package com.aurades.app

import com.aurades.app.data.AiGenreProfile
import com.aurades.app.data.AuraPodUiState
import com.aurades.app.data.SoundMode
import com.aurades.app.data.SoundModeReducer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SoundModeLogicTest {

    @Test
    fun selectingAiAdaptive_enablesAiAutoTuneAndLocksManualSoundRows() {
        val manualState = SoundModeReducer.selectSoundMode(AuraPodUiState(), SoundMode.NATURAL)
        assertFalse(manualState.aiAutoTune)
        assertFalse(manualState.isManualSoundLocked)

        val aiState = SoundModeReducer.selectSoundMode(manualState, SoundMode.AI_ADAPTIVE)
        assertEquals(SoundMode.AI_ADAPTIVE, aiState.soundMode)
        assertTrue(aiState.aiAutoTune)
        assertTrue(aiState.isManualSoundLocked)

        // Manual slider changes must be ignored while locked in AI Adaptive mode
        val attemptManualEdit = SoundModeReducer.updateManualSubBass(aiState, 12)
        assertEquals(aiState.subBass, attemptManualEdit.subBass)
    }

    @Test
    fun selectingNaturalOrSpatial_turnsOffAiAutoTuneAndUnlocksManualControl() {
        val aiState = AuraPodUiState(soundMode = SoundMode.AI_ADAPTIVE, aiAutoTune = true)

        val naturalState = SoundModeReducer.selectSoundMode(aiState, SoundMode.NATURAL)
        assertEquals(SoundMode.NATURAL, naturalState.soundMode)
        assertFalse(naturalState.aiAutoTune)
        assertFalse(naturalState.isManualSoundLocked)

        val spatialState = SoundModeReducer.selectSoundMode(aiState, SoundMode.SPATIAL_3D)
        assertEquals(SoundMode.SPATIAL_3D, spatialState.soundMode)
        assertFalse(spatialState.aiAutoTune)
        assertFalse(spatialState.isManualSoundLocked)
    }

    @Test
    fun manualCustomTuning_isPreservedPerModeAcrossAiRoundTrips() {
        var state = SoundModeReducer.selectSoundMode(AuraPodUiState(), SoundMode.SPATIAL_3D)
        state = SoundModeReducer.updateManualSubBass(state, 74)
        state = SoundModeReducer.updateManualSurround(state, 92)
        state = SoundModeReducer.updateManualVocal(state, 68)

        // Switch to AI Adaptive and cycle genre
        state = SoundModeReducer.selectSoundMode(state, SoundMode.AI_ADAPTIVE)
        state = SoundModeReducer.applyAiGenre(state, AiGenreProfile.VOCAL_JIMEE)
        assertEquals(AiGenreProfile.VOCAL_JIMEE.subBass, state.subBass)

        // Toggle AI Auto-Tune OFF -> returns cleanly to 3D Spatial with user's exact tuning restored
        state = SoundModeReducer.setAiAutoTune(state, enabled = false)
        assertEquals(SoundMode.SPATIAL_3D, state.soundMode)
        assertFalse(state.aiAutoTune)
        assertEquals(74, state.subBass)
        assertEquals(92, state.surroundWidth)
        assertEquals(68, state.vocalClarity)
    }
}
