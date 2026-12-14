package com.aurades.app.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException

private val Context.auraPodDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "aurapod_pro_prefs"
)

class PreferencesRepository(private val context: Context) {

    private object Keys {
        val ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")
        val PERM_NEARBY = booleanPreferencesKey("perm_nearby_devices")
        val PERM_AUDIO = booleanPreferencesKey("perm_audio_processing")
        val PERM_ANALYZER = booleanPreferencesKey("perm_live_sound_analyzer")
        val ACCENT_COLOR = stringPreferencesKey("accent_color")
        val LANGUAGE = stringPreferencesKey("app_language")
        val DEVICE_NAME = stringPreferencesKey("device_name")
        val SOUND_MODE = stringPreferencesKey("sound_mode")
        val AI_AUTO_TUNE = booleanPreferencesKey("ai_auto_tune")
        val SELECTED_PRESET = stringPreferencesKey("selected_preset")
        val SUB_BASS = intPreferencesKey("sub_bass")
        val SURROUND_WIDTH = intPreferencesKey("surround_width")
        val VOCAL_CLARITY = intPreferencesKey("vocal_clarity")
        val MIC_BOOST_MODE = stringPreferencesKey("mic_boost_mode")
        val SIDETONE_ENABLED = booleanPreferencesKey("sidetone_enabled")
        val AUTO_CONNECT = booleanPreferencesKey("auto_connect")
        val FORCE_AAC_HD = booleanPreferencesKey("force_aac_hd")
        val BACKGROUND_SERVICE = booleanPreferencesKey("background_service")
    }

    val preferencesFlow: Flow<PersistedPrefs> = context.auraPodDataStore.data
        .catch { exception ->
            if (exception is IOException) {
                emit(emptyPreferences())
            } else {
                throw exception
            }
        }
        .map { prefs ->
            PersistedPrefs(
                onboardingCompleted = prefs[Keys.ONBOARDING_COMPLETED] ?: false,
                permNearbyDevices = prefs[Keys.PERM_NEARBY] ?: true,
                permAudioProcessing = prefs[Keys.PERM_AUDIO] ?: true,
                permLiveSoundAnalyzer = prefs[Keys.PERM_ANALYZER] ?: true,
                accentColor = AccentColorOption.fromId(prefs[Keys.ACCENT_COLOR]),
                language = AppLanguage.fromCode(prefs[Keys.LANGUAGE]),
                deviceName = prefs[Keys.DEVICE_NAME]?.takeIf { it.isNotBlank() }
                    ?: PersistedPrefs.DEFAULT_DEVICE_NAME,
                soundMode = SoundMode.fromId(prefs[Keys.SOUND_MODE]),
                aiAutoTune = prefs[Keys.AI_AUTO_TUNE] ?: true,
                selectedPreset = AudioPreset.fromId(prefs[Keys.SELECTED_PRESET]),
                subBass = (prefs[Keys.SUB_BASS] ?: 85).coerceIn(0, 100),
                surroundWidth = (prefs[Keys.SURROUND_WIDTH] ?: 75).coerceIn(0, 100),
                vocalClarity = (prefs[Keys.VOCAL_CLARITY] ?: 60).coerceIn(0, 100),
                micBoostMode = MicBoostMode.fromId(prefs[Keys.MIC_BOOST_MODE]),
                sidetoneEnabled = prefs[Keys.SIDETONE_ENABLED] ?: false,
                autoConnect = prefs[Keys.AUTO_CONNECT] ?: true,
                forceAacHd = prefs[Keys.FORCE_AAC_HD] ?: true,
                backgroundService = prefs[Keys.BACKGROUND_SERVICE] ?: true
            )
        }

    suspend fun setOnboardingCompleted(completed: Boolean) {
        context.auraPodDataStore.edit { it[Keys.ONBOARDING_COMPLETED] = completed }
    }

    suspend fun setPermissions(nearby: Boolean, audio: Boolean, analyzer: Boolean) {
        context.auraPodDataStore.edit {
            it[Keys.PERM_NEARBY] = nearby
            it[Keys.PERM_AUDIO] = audio
            it[Keys.PERM_ANALYZER] = analyzer
        }
    }

    suspend fun setAccentColor(option: AccentColorOption) {
        context.auraPodDataStore.edit { it[Keys.ACCENT_COLOR] = option.id }
    }

    suspend fun setLanguage(language: AppLanguage) {
        context.auraPodDataStore.edit { it[Keys.LANGUAGE] = language.code }
    }

    suspend fun setDeviceName(name: String) {
        val sanitized = name.trim().ifEmpty { PersistedPrefs.DEFAULT_DEVICE_NAME }
        context.auraPodDataStore.edit { it[Keys.DEVICE_NAME] = sanitized }
    }

    suspend fun setSoundMode(mode: SoundMode) {
        context.auraPodDataStore.edit { it[Keys.SOUND_MODE] = mode.id }
    }

    suspend fun setAiAutoTune(enabled: Boolean) {
        context.auraPodDataStore.edit { it[Keys.AI_AUTO_TUNE] = enabled }
    }

    suspend fun setTuning(
        subBass: Int? = null,
        surroundWidth: Int? = null,
        vocalClarity: Int? = null,
        preset: AudioPreset? = null
    ) {
        context.auraPodDataStore.edit { prefs ->
            subBass?.let { prefs[Keys.SUB_BASS] = it.coerceIn(0, 100) }
            surroundWidth?.let { prefs[Keys.SURROUND_WIDTH] = it.coerceIn(0, 100) }
            vocalClarity?.let { prefs[Keys.VOCAL_CLARITY] = it.coerceIn(0, 100) }
            preset?.let { prefs[Keys.SELECTED_PRESET] = it.id }
        }
    }

    suspend fun setMicBoostMode(mode: MicBoostMode) {
        context.auraPodDataStore.edit { it[Keys.MIC_BOOST_MODE] = mode.id }
    }

    suspend fun setSidetoneEnabled(enabled: Boolean) {
        context.auraPodDataStore.edit { it[Keys.SIDETONE_ENABLED] = enabled }
    }

    suspend fun setAutoConnect(enabled: Boolean) {
        context.auraPodDataStore.edit { it[Keys.AUTO_CONNECT] = enabled }
    }

    suspend fun setForceAacHd(enabled: Boolean) {
        context.auraPodDataStore.edit { it[Keys.FORCE_AAC_HD] = enabled }
    }

    suspend fun setBackgroundService(enabled: Boolean) {
        context.auraPodDataStore.edit { it[Keys.BACKGROUND_SERVICE] = enabled }
    }
}
