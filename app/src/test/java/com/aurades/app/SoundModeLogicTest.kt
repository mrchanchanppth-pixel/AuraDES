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
    fun soundModeEntries_exposeAllFourTabsInOrderAndRoundTripIds() {
        assertEquals(
            listOf(
                SoundMode.NATURAL,
                SoundMode.SPATIAL_3D,
                SoundMode.AI_ADAPTIVE,
                SoundMode.SUB_BASS_3D
            ),
            SoundMode.entries
        )
        SoundMode.entries.forEach { mode ->
            assertEquals(mode, SoundMode.fromId(mode.id))
        }
        assertEquals(SoundMode.SUB_BASS_3D, SoundMode.fromId("sub_bass_3d"))
    }

    @Test
    fun naturalMode_isUnlockedWhileSpatialAiAdaptiveAndSubBass3dLockManualRows() {
        val naturalState = SoundModeReducer.selectSoundMode(AuraPodUiState(), SoundMode.NATURAL)
        assertFalse(naturalState.aiAutoTune)
        assertFalse(naturalState.isManualSoundLocked)

        // Manual edits succeed in Natural mode
        val editedNatural = SoundModeReducer.updateManualSubBass(naturalState, 42)
        assertEquals(42, editedNatural.subBass)
        assertEquals(42, editedNatural.naturalSubBass)

        // 3D Spatial locks tuning rows to studio-calibrated presets
        val spatialState = SoundModeReducer.selectSoundMode(editedNatural, SoundMode.SPATIAL_3D)
        assertEquals(SoundMode.SPATIAL_3D, spatialState.soundMode)
        assertFalse(spatialState.aiAutoTune)
        assertTrue(spatialState.isManualSoundLocked)
        assertEquals(SoundModeReducer.SPATIAL_SUB_BASS, spatialState.subBass)
        assertEquals(SoundModeReducer.SPATIAL_SURROUND, spatialState.surroundWidth)
        assertEquals(SoundModeReducer.SPATIAL_VOCAL, spatialState.vocalClarity)
        assertEquals(spatialState.subBass, SoundModeReducer.updateManualSubBass(spatialState, 10).subBass)

        // AI Adaptive locks tuning rows and activates aiAutoTune
        val aiState = SoundModeReducer.selectSoundMode(spatialState, SoundMode.AI_ADAPTIVE)
        assertEquals(SoundMode.AI_ADAPTIVE, aiState.soundMode)
        assertTrue(aiState.aiAutoTune)
        assertTrue(aiState.isManualSoundLocked)
        assertEquals(aiState.subBass, SoundModeReducer.updateManualSubBass(aiState, 12).subBass)

        // Sub-Bass 3D locks tuning rows to studio-calibrated presets
        val subBass3dState = SoundModeReducer.selectSoundMode(aiState, SoundMode.SUB_BASS_3D)
        assertEquals(SoundMode.SUB_BASS_3D, subBass3dState.soundMode)
        assertFalse(subBass3dState.aiAutoTune)
        assertTrue(subBass3dState.isManualSoundLocked)
        assertEquals(SoundModeReducer.SUB_BASS_3D_SUB_BASS, subBass3dState.subBass)
        assertEquals(SoundModeReducer.SUB_BASS_3D_SURROUND, subBass3dState.surroundWidth)
        assertEquals(SoundModeReducer.SUB_BASS_3D_VOCAL, subBass3dState.vocalClarity)
        assertEquals(subBass3dState.subBass, SoundModeReducer.updateManualSubBass(subBass3dState, 15).subBass)
        assertEquals(subBass3dState.surroundWidth, SoundModeReducer.updateManualSurround(subBass3dState, 15).surroundWidth)
        assertEquals(subBass3dState.vocalClarity, SoundModeReducer.updateManualVocal(subBass3dState, 15).vocalClarity)
    }

    @Test
    fun naturalCustomTuning_isPreservedAcrossAllLockedStudioModesAndAiRoundTrips() {
        var state = SoundModeReducer.selectSoundMode(AuraPodUiState(), SoundMode.NATURAL)
        state = SoundModeReducer.updateManualSubBass(state, 74)
        state = SoundModeReducer.updateManualSurround(state, 58)
        state = SoundModeReducer.updateManualVocal(state, 66)

        // Visit all three locked studio modes
        state = SoundModeReducer.selectSoundMode(state, SoundMode.SPATIAL_3D)
        state = SoundModeReducer.selectSoundMode(state, SoundMode.SUB_BASS_3D)
        state = SoundModeReducer.selectSoundMode(state, SoundMode.AI_ADAPTIVE)
        state = SoundModeReducer.applyAiGenre(state, AiGenreProfile.VOCAL_JIMEE)
        assertEquals(AiGenreProfile.VOCAL_JIMEE.subBass, state.subBass)

        // Returning to Natural restores exact user manual tuning
        state = SoundModeReducer.setAiAutoTune(state, enabled = false)
        assertEquals(SoundMode.NATURAL, state.soundMode)
        assertFalse(state.aiAutoTune)
        assertFalse(state.isManualSoundLocked)
        assertEquals(74, state.subBass)
        assertEquals(58, state.surroundWidth)
        assertEquals(66, state.vocalClarity)
    }
}
