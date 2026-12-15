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
        val NATURAL_SUB_BASS = intPreferencesKey("natural_sub_bass")
        val NATURAL_SURROUND_WIDTH = intPreferencesKey("natural_surround_width")
        val NATURAL_VOCAL_CLARITY = intPreferencesKey("natural_vocal_clarity")
        val SPATIAL_SUB_BASS = intPreferencesKey("spatial_sub_bass")
        val SPATIAL_SURROUND_WIDTH = intPreferencesKey("spatial_surround_width")
        val SPATIAL_VOCAL_CLARITY = intPreferencesKey("spatial_vocal_clarity")
        val MIC_BOOST_MODE = stringPreferencesKey("mic_boost_mode")
        val MIC_GAIN = intPreferencesKey("mic_gain")
        val SIDETONE_ENABLED = booleanPreferencesKey("sidetone_enabled")
        val SMART_MIC_MODE = stringPreferencesKey("smart_mic_mode")
        val AUTO_CONNECT = booleanPreferencesKey("auto_connect")
        val UNIVERSAL_BT_ENABLED = booleanPreferencesKey("universal_bt_enabled")
        val FORCE_AAC_HD = booleanPreferencesKey("force_aac_hd")
        val BACKGROUND_SERVICE = booleanPreferencesKey("background_service")
        val BROWSER_BG_AUDIO = booleanPreferencesKey("browser_bg_audio")
        val BROWSER_DESKTOP_DEFAULT = booleanPreferencesKey("browser_desktop_default")
        val BROWSER_BOOKMARKS_JSON = stringPreferencesKey("browser_bookmarks_json")
        val BROWSER_HISTORY_JSON = stringPreferencesKey("browser_history_json")
        val BROWSER_DEVELOPER_MODE = booleanPreferencesKey("browser_developer_mode")
        val SAFE_VOLUME_ENABLED = booleanPreferencesKey("safe_volume_enabled")
        val SAFE_VOLUME_LIMIT = intPreferencesKey("safe_volume_limit")
        val FOCUS_SOUND = stringPreferencesKey("focus_sound")
        val FOCUS_SOUND_VOLUME = intPreferencesKey("focus_sound_volume")
        val CUSTOM_FOCUS_TRACKS_JSON = stringPreferencesKey("custom_focus_tracks_json")
        val ACTIVE_CUSTOM_FOCUS_TRACK_ID = stringPreferencesKey("active_custom_focus_track_id")
        val AUDIO_BALANCE = intPreferencesKey("audio_balance")
        val AUDIO_BALANCE_NORMALIZED = floatPreferencesKey("audio_balance_normalized")
        val BATTERY_OPT_PROMPTED = booleanPreferencesKey("battery_opt_prompted")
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
            val safeLastManual = if (storedLastManual != SoundMode.NATURAL) {
                SoundMode.NATURAL
            } else {
                storedLastManual
            }
            val micMode = MicBoostMode.fromId(prefs[Keys.MIC_BOOST_MODE])

            val persistedSubBass = (prefs[Keys.SUB_BASS] ?: 85).coerceIn(0, 100)
            val persistedSurround = (prefs[Keys.SURROUND_WIDTH] ?: 75).coerceIn(0, 100)
            val persistedVocal = (prefs[Keys.VOCAL_CLARITY] ?: 62).coerceIn(0, 100)

            val naturalSubBass = (prefs[Keys.NATURAL_SUB_BASS]
                ?: if (mode == SoundMode.NATURAL) persistedSubBass else SubBassPreset.OFF.targetPercent
                ).coerceIn(0, 100)
            val naturalSurround = (prefs[Keys.NATURAL_SURROUND_WIDTH]
                ?: if (mode == SoundMode.NATURAL) persistedSurround else 0
                ).coerceIn(0, 100)
            val naturalVocal = (prefs[Keys.NATURAL_VOCAL_CLARITY]
                ?: if (mode == SoundMode.NATURAL) persistedVocal else VocalPreset.NATURAL.targetPercent
                ).coerceIn(0, 100)

            val spatialSubBass = (prefs[Keys.SPATIAL_SUB_BASS]
                ?: if (mode == SoundMode.SPATIAL_3D) persistedSubBass else SubBassPreset.PUNCHY.targetPercent
                ).coerceIn(0, 100)
            val spatialSurround = (prefs[Keys.SPATIAL_SURROUND_WIDTH]
                ?: if (mode == SoundMode.SPATIAL_3D) persistedSurround else SurroundPreset.CINEMA_3D.targetPercent
                ).coerceIn(0, 100)
            val spatialVocal = (prefs[Keys.SPATIAL_VOCAL_CLARITY]
                ?: if (mode == SoundMode.SPATIAL_3D) persistedVocal else VocalPreset.ENHANCED.targetPercent
                ).coerceIn(0, 100)

            val customTracks = CustomFocusTrackCodec.decode(prefs[Keys.CUSTOM_FOCUS_TRACKS_JSON])
            val storedCustomId = prefs[Keys.ACTIVE_CUSTOM_FOCUS_TRACK_ID]?.takeIf { id ->
                id.isNotBlank() && customTracks.any { it.id == id }
            }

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
                subBass = persistedSubBass,
                surroundWidth = persistedSurround,
                vocalClarity = persistedVocal,
                naturalSubBass = naturalSubBass,
                naturalSurroundWidth = naturalSurround,
                naturalVocalClarity = naturalVocal,
                spatialSubBass = spatialSubBass,
                spatialSurroundWidth = spatialSurround,
                spatialVocalClarity = spatialVocal,
                micBoostMode = micMode,
                micGain = (prefs[Keys.MIC_GAIN] ?: micMode.defaultGain).coerceIn(0, 100),
                sidetoneEnabled = prefs[Keys.SIDETONE_ENABLED] ?: false,
                smartMicMode = SmartMicRoutingMode.fromId(prefs[Keys.SMART_MIC_MODE]),
                autoConnect = prefs[Keys.AUTO_CONNECT] ?: true,
                universalBluetoothEnabled = prefs[Keys.UNIVERSAL_BT_ENABLED] ?: false,
                forceAacHd = prefs[Keys.FORCE_AAC_HD] ?: true,
                backgroundService = prefs[Keys.BACKGROUND_SERVICE] ?: true,
                browserBackgroundAudio = prefs[Keys.BROWSER_BG_AUDIO] ?: true,
                browserDesktopDefault = prefs[Keys.BROWSER_DESKTOP_DEFAULT] ?: false,
                browserBookmarks = BrowserBookmarkCodec.decode(prefs[Keys.BROWSER_BOOKMARKS_JSON]),
                browserHistory = BrowserHistoryCodec.decode(prefs[Keys.BROWSER_HISTORY_JSON]),
                browserDeveloperMode = prefs[Keys.BROWSER_DEVELOPER_MODE] ?: false,
                safeVolumeEnabled = prefs[Keys.SAFE_VOLUME_ENABLED] ?: true,
                safeVolumeLimit = UtilityHelpers.clampSafeVolume(prefs[Keys.SAFE_VOLUME_LIMIT] ?: 85),
                focusSound = FocusSoundOption.fromId(prefs[Keys.FOCUS_SOUND]),
                focusSoundVolume = (prefs[Keys.FOCUS_SOUND_VOLUME] ?: 65).coerceIn(0, 100),
                customFocusTracks = customTracks,
                activeCustomFocusTrackId = storedCustomId,
                audioBalance = UtilityHelpers.snapAudioBalance(
                    prefs[Keys.AUDIO_BALANCE]
                        ?: prefs[Keys.AUDIO_BALANCE_NORMALIZED]?.let { (it * 50f).roundToInt() }
                        ?: 0
                ),
                batteryOptimizationPrompted = prefs[Keys.BATTERY_OPT_PROMPTED] ?: false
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
        vocalClarity: Int,
        naturalSubBass: Int = SubBassPreset.OFF.targetPercent,
        naturalSurroundWidth: Int = 0,
        naturalVocalClarity: Int = VocalPreset.NATURAL.targetPercent,
        spatialSubBass: Int = SubBassPreset.PUNCHY.targetPercent,
        spatialSurroundWidth: Int = SurroundPreset.CINEMA_3D.targetPercent,
        spatialVocalClarity: Int = VocalPreset.ENHANCED.targetPercent
    ) {
        context.auraPodDataStore.edit { prefs ->
            prefs[Keys.SOUND_MODE] = soundMode.id
            prefs[Keys.LAST_MANUAL_MODE] = if (lastManualSoundMode != SoundMode.NATURAL) {
                SoundMode.NATURAL.id
            } else {
                lastManualSoundMode.id
            }
            prefs[Keys.SUB_BASS] = subBass.coerceIn(0, 100)
            prefs[Keys.SURROUND_WIDTH] = surroundWidth.coerceIn(0, 100)
            prefs[Keys.VOCAL_CLARITY] = vocalClarity.coerceIn(0, 100)
            prefs[Keys.NATURAL_SUB_BASS] = naturalSubBass.coerceIn(0, 100)
            prefs[Keys.NATURAL_SURROUND_WIDTH] = naturalSurroundWidth.coerceIn(0, 100)
            prefs[Keys.NATURAL_VOCAL_CLARITY] = naturalVocalClarity.coerceIn(0, 100)
            prefs[Keys.SPATIAL_SUB_BASS] = spatialSubBass.coerceIn(0, 100)
            prefs[Keys.SPATIAL_SURROUND_WIDTH] = spatialSurroundWidth.coerceIn(0, 100)
            prefs[Keys.SPATIAL_VOCAL_CLARITY] = spatialVocalClarity.coerceIn(0, 100)
        }
    }

    suspend fun saveMicState(mode: MicBoostMode, gain: Int, sidetone: Boolean) {
        context.auraPodDataStore.edit { prefs ->
            prefs[Keys.MIC_BOOST_MODE] = mode.id
            prefs[Keys.MIC_GAIN] = gain.coerceIn(0, 100)
            prefs[Keys.SIDETONE_ENABLED] = sidetone
        }
    }

    suspend fun setSmartMicMode(mode: SmartMicRoutingMode) {
        context.auraPodDataStore.edit { it[Keys.SMART_MIC_MODE] = mode.id }
    }

    suspend fun saveSafeVolume(enabled: Boolean, limit: Int) {
        context.auraPodDataStore.edit { prefs ->
            prefs[Keys.SAFE_VOLUME_ENABLED] = enabled
            prefs[Keys.SAFE_VOLUME_LIMIT] = UtilityHelpers.clampSafeVolume(limit)
        }
    }

    suspend fun saveFocusSound(
        sound: FocusSoundOption,
        volume: Int,
        activeCustomTrackId: String? = null
    ) {
        context.auraPodDataStore.edit { prefs ->
            prefs[Keys.FOCUS_SOUND] = sound.id
            prefs[Keys.FOCUS_SOUND_VOLUME] = volume.coerceIn(0, 100)
            if (activeCustomTrackId.isNullOrBlank()) {
                prefs.remove(Keys.ACTIVE_CUSTOM_FOCUS_TRACK_ID)
            } else {
                prefs[Keys.ACTIVE_CUSTOM_FOCUS_TRACK_ID] = activeCustomTrackId
            }
        }
    }

    suspend fun saveCustomFocusTracks(tracks: List<CustomFocusTrack>) {
        context.auraPodDataStore.edit { prefs ->
            prefs[Keys.CUSTOM_FOCUS_TRACKS_JSON] = CustomFocusTrackCodec.encode(tracks)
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

    suspend fun setUniversalBluetoothEnabled(enabled: Boolean) {
        context.auraPodDataStore.edit { it[Keys.UNIVERSAL_BT_ENABLED] = enabled }
    }

    suspend fun setForceAacHd(enabled: Boolean) {
        context.auraPodDataStore.edit { it[Keys.FORCE_AAC_HD] = enabled }
    }

    suspend fun setBackgroundService(enabled: Boolean) {
        context.auraPodDataStore.edit { it[Keys.BACKGROUND_SERVICE] = enabled }
    }

    suspend fun setBrowserBackgroundAudio(enabled: Boolean) {
        context.auraPodDataStore.edit { it[Keys.BROWSER_BG_AUDIO] = enabled }
    }

    suspend fun setBrowserDesktopDefault(enabled: Boolean) {
        context.auraPodDataStore.edit { it[Keys.BROWSER_DESKTOP_DEFAULT] = enabled }
    }

    suspend fun saveBrowserBookmarks(bookmarks: List<BrowserBookmark>) {
        context.auraPodDataStore.edit {
            it[Keys.BROWSER_BOOKMARKS_JSON] = BrowserBookmarkCodec.encode(bookmarks)
        }
    }

    suspend fun saveBrowserHistory(history: List<BrowserHistoryEntry>) {
        context.auraPodDataStore.edit {
            it[Keys.BROWSER_HISTORY_JSON] = BrowserHistoryCodec.encode(history)
        }
    }

    suspend fun setBrowserDeveloperMode(enabled: Boolean) {
        context.auraPodDataStore.edit {
            it[Keys.BROWSER_DEVELOPER_MODE] = enabled
        }
    }

    suspend fun setBatteryOptimizationPrompted(prompted: Boolean) {
        context.auraPodDataStore.edit { it[Keys.BATTERY_OPT_PROMPTED] = prompted }
    }
}
