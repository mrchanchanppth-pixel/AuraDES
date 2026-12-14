package com.aurades.app.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.io.IOException
import kotlin.math.roundToInt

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
        val LAST_MANUAL_MODE = stringPreferencesKey("last_manual_sound_mode")
        val SUB_BASS = intPreferencesKey("sub_bass")
        val SURROUND_WIDTH = intPreferencesKey("surround_width")
        val VOCAL_CLARITY = intPreferencesKey("vocal_clarity")
        val MIC_BOOST_MODE = stringPreferencesKey("mic_boost_mode")
        val MIC_GAIN = intPreferencesKey("mic_gain")
        val SIDETONE_ENABLED = booleanPreferencesKey("sidetone_enabled")
        val AUTO_CONNECT = booleanPreferencesKey("auto_connect")
        val FORCE_AAC_HD = booleanPreferencesKey("force_aac_hd")
        val BACKGROUND_SERVICE = booleanPreferencesKey("background_service")
        val SAFE_VOLUME_ENABLED = booleanPreferencesKey("safe_volume_enabled")
        val SAFE_VOLUME_LIMIT = intPreferencesKey("safe_volume_limit")
        val FOCUS_SOUND = stringPreferencesKey("focus_sound")
        val FOCUS_SOUND_VOLUME = intPreferencesKey("focus_sound_volume")
        val AUDIO_BALANCE = intPreferencesKey("audio_balance")
        val AUDIO_BALANCE_NORMALIZED = floatPreferencesKey("audio_balance_normalized")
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
            val mode = SoundMode.fromId(prefs[Keys.SOUND_MODE])
            val storedLastManual = SoundMode.fromId(prefs[Keys.LAST_MANUAL_MODE])
            val safeLastManual = if (storedLastManual == SoundMode.AI_ADAPTIVE) {
                SoundMode.SPATIAL_3D
            } else {
                storedLastManual
            }
            val micMode = MicBoostMode.fromId(prefs[Keys.MIC_BOOST_MODE])

            PersistedPrefs(
                onboardingCompleted = prefs[Keys.ONBOARDING_COMPLETED] ?: false,
                permNearbyDevices = prefs[Keys.PERM_NEARBY] ?: true,
                permAudioProcessing = prefs[Keys.PERM_AUDIO] ?: true,
                permLiveSoundAnalyzer = prefs[Keys.PERM_ANALYZER] ?: true,
                accentColor = AccentColorOption.fromId(prefs[Keys.ACCENT_COLOR]),
                language = AppLanguage.fromCode(prefs[Keys.LANGUAGE]),
                deviceName = prefs[Keys.DEVICE_NAME]?.takeIf { it.isNotBlank() }
                    ?: PersistedPrefs.DEFAULT_DEVICE_NAME,
                soundMode = mode,
                lastManualSoundMode = safeLastManual,
                subBass = (prefs[Keys.SUB_BASS] ?: 85).coerceIn(0, 100),
                surroundWidth = (prefs[Keys.SURROUND_WIDTH] ?: 75).coerceIn(0, 100),
                vocalClarity = (prefs[Keys.VOCAL_CLARITY] ?: 62).coerceIn(0, 100),
                micBoostMode = micMode,
                micGain = (prefs[Keys.MIC_GAIN] ?: micMode.defaultGain).coerceIn(0, 100),
                sidetoneEnabled = prefs[Keys.SIDETONE_ENABLED] ?: false,
                autoConnect = prefs[Keys.AUTO_CONNECT] ?: true,
                forceAacHd = prefs[Keys.FORCE_AAC_HD] ?: true,
                backgroundService = prefs[Keys.BACKGROUND_SERVICE] ?: true,
                safeVolumeEnabled = prefs[Keys.SAFE_VOLUME_ENABLED] ?: true,
                safeVolumeLimit = UtilityHelpers.clampSafeVolume(prefs[Keys.SAFE_VOLUME_LIMIT] ?: 85),
                focusSound = FocusSoundOption.fromId(prefs[Keys.FOCUS_SOUND]),
                focusSoundVolume = (prefs[Keys.FOCUS_SOUND_VOLUME] ?: 65).coerceIn(0, 100),
                audioBalance = UtilityHelpers.snapAudioBalance(
                    prefs[Keys.AUDIO_BALANCE]
                        ?: prefs[Keys.AUDIO_BALANCE_NORMALIZED]?.let { (it * 50f).roundToInt() }
                        ?: 0
                )
            )
        }

    suspend fun loadInitialPreferences(): PersistedPrefs = preferencesFlow.first()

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

    suspend fun saveSoundState(
        soundMode: SoundMode,
        lastManualSoundMode: SoundMode,
        subBass: Int,
        surroundWidth: Int,
        vocalClarity: Int
    ) {
        context.auraPodDataStore.edit { prefs ->
            prefs[Keys.SOUND_MODE] = soundMode.id
            prefs[Keys.LAST_MANUAL_MODE] = if (lastManualSoundMode == SoundMode.AI_ADAPTIVE) {
                SoundMode.SPATIAL_3D.id
            } else {
                lastManualSoundMode.id
            }
            prefs[Keys.SUB_BASS] = subBass.coerceIn(0, 100)
            prefs[Keys.SURROUND_WIDTH] = surroundWidth.coerceIn(0, 100)
            prefs[Keys.VOCAL_CLARITY] = vocalClarity.coerceIn(0, 100)
        }
    }

    suspend fun saveMicState(mode: MicBoostMode, gain: Int, sidetone: Boolean) {
        context.auraPodDataStore.edit { prefs ->
            prefs[Keys.MIC_BOOST_MODE] = mode.id
            prefs[Keys.MIC_GAIN] = gain.coerceIn(0, 100)
            prefs[Keys.SIDETONE_ENABLED] = sidetone
        }
    }

    suspend fun saveSafeVolume(enabled: Boolean, limit: Int) {
        context.auraPodDataStore.edit { prefs ->
            prefs[Keys.SAFE_VOLUME_ENABLED] = enabled
            prefs[Keys.SAFE_VOLUME_LIMIT] = UtilityHelpers.clampSafeVolume(limit)
        }
    }

    suspend fun saveFocusSound(sound: FocusSoundOption, volume: Int) {
        context.auraPodDataStore.edit { prefs ->
            prefs[Keys.FOCUS_SOUND] = sound.id
            prefs[Keys.FOCUS_SOUND_VOLUME] = volume.coerceIn(0, 100)
        }
    }

    suspend fun saveAudioBalance(balance: Int) {
        val snapped = UtilityHelpers.snapAudioBalance(balance)
        context.auraPodDataStore.edit { prefs ->
            prefs[Keys.AUDIO_BALANCE] = snapped
            prefs[Keys.AUDIO_BALANCE_NORMALIZED] = UtilityHelpers.balanceToNormalized(snapped)
        }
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
