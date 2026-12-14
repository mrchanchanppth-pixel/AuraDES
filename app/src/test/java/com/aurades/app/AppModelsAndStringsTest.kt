package com.aurades.app

import com.aurades.app.data.AccentColorOption
import com.aurades.app.data.AiGenreProfile
import com.aurades.app.data.AppLanguage
import com.aurades.app.data.AudioPreset
import com.aurades.app.data.MicBoostMode
import com.aurades.app.data.SoundMode
import com.aurades.app.ui.i18n.EnglishStrings
import com.aurades.app.ui.i18n.KhmerStrings
import com.aurades.app.ui.i18n.stringsForLanguage
import org.junit.Assert.assertEquals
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
    fun localization_bothEnglishAndKhmerPopulateAllFormattedHelpers() {
        val en = stringsForLanguage(AppLanguage.ENGLISH)
        val km = stringsForLanguage(AppLanguage.KHMER)

        assertEquals(EnglishStrings, en)
        assertEquals(KhmerStrings, km)

        assertEquals("Deep Bass (85%)", en.formatSubBassValue(85))
        assertEquals("Wide (75%)", en.formatSurroundValue(75))
        assertEquals("Enhanced (60%)", en.formatVocalValue(60))

        assertTrue(km.formatSubBassValue(85).contains("85%"))
        assertTrue(km.formatSurroundValue(75).contains("75%"))
        assertTrue(km.formatVocalValue(60).contains("60%"))

        SoundMode.entries.forEach { mode ->
            assertTrue(en.soundModeLabel(mode).isNotBlank())
            assertTrue(km.soundModeLabel(mode).isNotBlank())
        }
        AudioPreset.entries.forEach { preset ->
            assertTrue(en.presetLabel(preset).isNotBlank())
            assertTrue(km.presetLabel(preset).isNotBlank())
        }
        MicBoostMode.entries.forEach { mode ->
            assertTrue(en.micModeLabel(mode).isNotBlank())
            assertTrue(km.micModeLabel(mode).isNotBlank())
            assertTrue(en.micModeDescription(mode).isNotBlank())
            assertTrue(km.micModeDescription(mode).isNotBlank())
        }
    }
}
