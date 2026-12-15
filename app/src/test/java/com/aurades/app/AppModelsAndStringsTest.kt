package com.aurades.app

import com.aurades.app.data.AccentColorOption
import com.aurades.app.data.AiGenreProfile
import com.aurades.app.data.AppLanguage
import com.aurades.app.data.MicBoostMode
import com.aurades.app.data.SoundMode
import com.aurades.app.data.SubBassPreset
import com.aurades.app.data.SurroundPreset
import com.aurades.app.data.VocalPreset
import com.aurades.app.ui.components.EarbudStageMotionSpec
import com.aurades.app.ui.i18n.EnglishStrings
import com.aurades.app.ui.i18n.KhmerStrings
import com.aurades.app.ui.i18n.stringsForLanguage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppModelsAndStringsTest {

    @Test
    fun accentColors_containAllFiveRequiredIosPaletteOptions() {
        assertEquals(5, AccentColorOption.entries.size)
        assertEquals(0xFF0A84FF, AccentColorOption.IOS_BLUE.colorLong)
        assertEquals(0xFF30D158, AccentColorOption.EMERALD_GREEN.colorLong)
        assertEquals(0xFFFF9F0A, AccentColorOption.SUNSET_ORANGE.colorLong)
        assertEquals(0xFFBF5AF2, AccentColorOption.ROYAL_PURPLE.colorLong)
        assertEquals(0xFFFF375F, AccentColorOption.CRIMSON_RED.colorLong)
    }

    @Test
    fun aiGenreProfile_cyclesThroughAllProfilesAndWrapsAround() {
        var current = AiGenreProfile.PHONK_VANNDA
        val visited = mutableSetOf(current)
        repeat(AiGenreProfile.entries.size - 1) {
            current = current.next()
            visited.add(current)
        }
        assertEquals(AiGenreProfile.entries.size, visited.size)
        assertEquals(AiGenreProfile.PHONK_VANNDA, current.next())
    }

    @Test
    fun minimalistRowValues_neverContainBracketedPercentages() {
        val en = stringsForLanguage(AppLanguage.ENGLISH)
        val km = stringsForLanguage(AppLanguage.KHMER)

        assertEquals(EnglishStrings, en)
        assertEquals(KhmerStrings, km)

        assertEquals("Punchy", en.subBassValueLabel(74))
        assertEquals("Deep Bass", en.subBassValueLabel(85))
        assertEquals("Cinema 3D", en.surroundValueLabel(92))
        assertEquals("Wide", en.surroundValueLabel(75))
        assertEquals("Enhanced", en.vocalValueLabel(68))

        for (pct in 0..100 step 5) {
            listOf(
                en.subBassValueLabel(pct),
                en.surroundValueLabel(pct),
                en.vocalValueLabel(pct),
                km.subBassValueLabel(pct),
                km.surroundValueLabel(pct),
                km.vocalValueLabel(pct)
            ).forEach { label ->
                assertTrue("Expected non-blank label for $pct", label.isNotBlank())
                assertFalse("No brackets allowed in '$label'", label.contains("("))
                assertFalse("No brackets allowed in '$label'", label.contains(")"))
                assertFalse("No percentage sign in minimalist list label '$label'", label.contains("%"))
            }
        }
    }

    @Test
    fun localization_bothEnglishAndKhmerPopulateAllPresetsAndDescriptions() {
        val en = stringsForLanguage(AppLanguage.ENGLISH)
        val km = stringsForLanguage(AppLanguage.KHMER)

        SoundMode.entries.forEach { mode ->
            assertTrue(en.soundModeLabel(mode).isNotBlank())
            assertTrue(km.soundModeLabel(mode).isNotBlank())
        }
        assertEquals("Sub-Bass 3D", en.soundModeLabel(SoundMode.SUB_BASS_3D))
        assertEquals("Add Audio File", en.focusSoundUploadButton)
        assertFalse("Duplicate '+' must not appear in Add Audio File label", en.focusSoundUploadButton.contains("+"))
        assertFalse("Duplicate '+' must not appear in Khmer upload label", km.focusSoundUploadButton.contains("+"))
        SubBassPreset.entries.forEach { preset ->
            assertEquals(preset, SubBassPreset.fromPercent(preset.targetPercent))
            assertTrue(en.subBassPresetLabel(preset).isNotBlank())
            assertTrue(en.subBassPresetDesc(preset).isNotBlank())
            assertTrue(km.subBassPresetLabel(preset).isNotBlank())
            assertTrue(km.subBassPresetDesc(preset).isNotBlank())
        }
        SurroundPreset.entries.forEach { preset ->
            assertEquals(preset, SurroundPreset.fromPercent(preset.targetPercent))
            assertTrue(en.surroundPresetLabel(preset).isNotBlank())
            assertTrue(en.surroundPresetDesc(preset).isNotBlank())
            assertTrue(km.surroundPresetLabel(preset).isNotBlank())
            assertTrue(km.surroundPresetDesc(preset).isNotBlank())
        }
        VocalPreset.entries.forEach { preset ->
            assertEquals(preset, VocalPreset.fromPercent(preset.targetPercent))
            assertTrue(en.vocalPresetLabel(preset).isNotBlank())
            assertTrue(en.vocalPresetDesc(preset).isNotBlank())
            assertTrue(km.vocalPresetLabel(preset).isNotBlank())
            assertTrue(km.vocalPresetDesc(preset).isNotBlank())
        }
        MicBoostMode.entries.forEach { mode ->
            assertTrue(en.micModeLabel(mode).isNotBlank())
            assertTrue(en.micModeDescription(mode).isNotBlank())
            assertTrue(km.micModeLabel(mode).isNotBlank())
            assertTrue(km.micModeDescription(mode).isNotBlank())
        }
    }

    @Test
    fun dualEarbudStageMotionSpec_matchesAllFourSoundModeAnimationProfiles() {
        val natural = EarbudStageMotionSpec.forMode(SoundMode.NATURAL)
        assertEquals(1.04f, natural.baseScale, 0.001f)
        assertEquals(0f, natural.rotationYDeg, 0.001f)
        assertEquals(0f, natural.separationDp, 0.001f)

        val spatial = EarbudStageMotionSpec.forMode(SoundMode.SPATIAL_3D)
        assertEquals(12f, spatial.rotationYDeg, 0.001f)
        assertTrue("3D Spatial must expand earbud separation", spatial.separationDp > 0f)

        val ai = EarbudStageMotionSpec.forMode(SoundMode.AI_ADAPTIVE)
        assertEquals(0.99f, ai.pulseMinScale, 0.001f)
        assertEquals(1.02f, ai.pulseMaxScale, 0.001f)

        val subBass = EarbudStageMotionSpec.forMode(SoundMode.SUB_BASS_3D)
        assertEquals(0.97f, subBass.pulseMinScale, 0.001f)
        assertEquals(1.05f, subBass.pulseMaxScale, 0.001f)
        assertTrue("Sub-Bass 3D pulse span must exceed AI Adaptive micro-pulse",
            (subBass.pulseMaxScale - subBass.pulseMinScale) > (ai.pulseMaxScale - ai.pulseMinScale)
        )
    }
}
