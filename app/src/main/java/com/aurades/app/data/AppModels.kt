package com.aurades.app.data

import androidx.compose.ui.graphics.Color
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.log10

enum class AccentColorOption(
    val id: String,
    val colorLong: Long,
    val displayNameEn: String,
    val displayNameKm: String
) {
    IOS_BLUE("ios_blue", 0xFF0A84FF, "iOS Blue", "ខៀវ iOS"),
    EMERALD_GREEN("emerald_green", 0xFF30D158, "Emerald Green", "បៃតងមរកត"),
    SUNSET_ORANGE("sunset_orange", 0xFFFF9F0A, "Sunset Orange", "ទឹកក្រូចថ្ងៃលិច"),
    ROYAL_PURPLE("royal_purple", 0xFFBF5AF2, "Royal Purple", "ស្វាយរាជវង្ស"),
    CRIMSON_RED("crimson_red", 0xFFFF375F, "Crimson Red", "ក្រហមឆ្អិនឆ្អៅ");

    val color: Color get() = Color(colorLong)

    companion object {
        fun fromId(id: String?): AccentColorOption =
            entries.firstOrNull { it.id == id } ?: IOS_BLUE
    }
}

enum class AppLanguage(val code: String) {
    ENGLISH("en"),
    KHMER("km");

    companion object {
        fun fromCode(code: String?): AppLanguage =
            entries.firstOrNull { it.code == code } ?: ENGLISH
    }
}

enum class SoundMode(val id: String) {
    NATURAL("natural"),
    SPATIAL_3D("spatial_3d"),
    AI_ADAPTIVE("ai_adaptive"),
    SUB_BASS_3D("sub_bass_3d");

    companion object {
        fun fromId(id: String?): SoundMode =
            entries.firstOrNull { it.id == id } ?: AI_ADAPTIVE
    }
}

enum class SubBassPreset(val id: String, val targetPercent: Int) {
    OFF("off", 0),
    BALANCED("balanced", 35),
    PUNCHY("punchy", 68),
    DEEP_BASS("deep_bass", 85),
    MAX_THUMP("max_thump", 100);

    companion object {
        fun fromPercent(percent: Int): SubBassPreset = when {
            percent <= 10 -> OFF
            percent < 50 -> BALANCED
            percent < 77 -> PUNCHY
            percent < 95 -> DEEP_BASS
            else -> MAX_THUMP
        }
    }
}

enum class SurroundPreset(val id: String, val targetPercent: Int) {
    STUDIO("studio", 20),
    NATURAL("natural", 50),
    WIDE("wide", 75),
    CINEMA_3D("cinema_3d", 92);

    companion object {
        fun fromPercent(percent: Int): SurroundPreset = when {
            percent < 35 -> STUDIO
            percent < 65 -> NATURAL
            percent < 85 -> WIDE
            else -> CINEMA_3D
        }
    }
}

enum class VocalPreset(val id: String, val targetPercent: Int) {
    WARM("warm", 25),
    NATURAL("natural", 48),
    ENHANCED("enhanced", 68),
    STUDIO_CRISP("studio_crisp", 90);

    companion object {
        fun fromPercent(percent: Int): VocalPreset = when {
            percent < 35 -> WARM
            percent < 60 -> NATURAL
            percent < 82 -> ENHANCED
            else -> STUDIO_CRISP
        }
    }
}

enum class AiGenreProfile(
    val id: String,
    val label: String,
    val subBass: Int,
    val surroundWidth: Int,
    val vocalClarity: Int
) {
    PHONK_VANNDA(
        id = "phonk_vannda",
        label = "Phonk / VannDa",
        subBass = 85,
        surroundWidth = 75,
        vocalClarity = 62
    ),
    WEEKND_3D(
        id = "weeknd_3d",
        label = "3D Weeknd",
        subBass = 72,
        surroundWidth = 92,
        vocalClarity = 68
    ),
    VOCAL_JIMEE(
        id = "vocal_jimee",
        label = "Vocal / Ji Mee",
        subBass = 42,
        surroundWidth = 54,
        vocalClarity = 88
    ),
    NIGHT_SYNTH(
        id = "night_synth",
        label = "Spatial Chill",
        subBass = 64,
        surroundWidth = 84,
        vocalClarity = 72
    );

    fun next(): AiGenreProfile {
        val list = entries
        return list[(ordinal + 1) % list.size]
    }
}

enum class MicBoostMode(val id: String, val defaultGain: Int) {
    NORMAL("normal", 50),
    CLEAR_VOICE("clear_voice", 72),
    OUTDOOR_ENC("outdoor_enc", 90);

    companion object {
        fun fromId(id: String?): MicBoostMode =
            entries.firstOrNull { it.id == id } ?: CLEAR_VOICE
    }
}

enum class SmartMicRoutingMode(val id: String) {
    AUTO_DISTANCE("auto_distance"),
    PHONE_MIC("phone_mic"),
    EARBUD_MIC("earbud_mic");

    companion object {
        fun fromId(id: String?): SmartMicRoutingMode =
            entries.firstOrNull { it.id == id } ?: AUTO_DISTANCE
    }
}

enum class ActiveVoiceInputRoute {
    PHONE_MIC,
    EARBUD_MIC
}

data class SmartDistanceMicStatus(
    val mode: SmartMicRoutingMode = SmartMicRoutingMode.AUTO_DISTANCE,
    val activeRoute: ActiveVoiceInputRoute = ActiveVoiceInputRoute.PHONE_MIC,
    val isNearPhone: Boolean = true,
    val lastRssiDbm: Int? = null,
    val rssiAvailable: Boolean = false
)

/**
 * Pure, unit-testable Bluetooth RSSI distance hysteresis & debounce state machine for
 * Smart Distance Auto-Switch Microphone (Discord / Messenger / Telegram / Gaming Calls).
 *
 * - Near Phone (`RSSI >= -65 dBm`, ~< 1.5 m): Routes voice input to phone's built-in bottom mic
 *   while playback stays on Monster Aura fit D02.
 * - Away From Phone (`RSSI <= -70 dBm`, ~2-3 m, confirmed over 1.5 s debounce): Seamlessly
 *   switches voice input to the Bluetooth earbud mic.
 * - Dead-band (`-69 dBm..-66 dBm`): Holds current route with zero rapid flipping.
 */
class SmartDistanceMicHysteresis(
    initialMode: SmartMicRoutingMode = SmartMicRoutingMode.AUTO_DISTANCE
) {
    private var mode: SmartMicRoutingMode = initialMode
    private var isNearPhone: Boolean = initialMode != SmartMicRoutingMode.EARBUD_MIC
    private var activeRoute: ActiveVoiceInputRoute = when (initialMode) {
        SmartMicRoutingMode.EARBUD_MIC -> ActiveVoiceInputRoute.EARBUD_MIC
        SmartMicRoutingMode.PHONE_MIC, SmartMicRoutingMode.AUTO_DISTANCE -> ActiveVoiceInputRoute.PHONE_MIC
    }
    private var pendingAwaySinceMs: Long? = null
    private var pendingNearSinceMs: Long? = null
    private var lastRssiDbm: Int? = null
    private var rssiAvailable: Boolean = false

    fun setMode(newMode: SmartMicRoutingMode): SmartDistanceMicStatus {
        mode = newMode
        pendingAwaySinceMs = null
        pendingNearSinceMs = null
        when (newMode) {
            SmartMicRoutingMode.PHONE_MIC -> {
                isNearPhone = true
                activeRoute = ActiveVoiceInputRoute.PHONE_MIC
            }

            SmartMicRoutingMode.EARBUD_MIC -> {
                isNearPhone = false
                activeRoute = ActiveVoiceInputRoute.EARBUD_MIC
            }

            SmartMicRoutingMode.AUTO_DISTANCE -> {
                val rssi = lastRssiDbm
                if (rssi != null && rssi <= AWAY_THRESHOLD_DBM) {
                    isNearPhone = false
                    activeRoute = ActiveVoiceInputRoute.EARBUD_MIC
                } else {
                    isNearPhone = true
                    activeRoute = ActiveVoiceInputRoute.PHONE_MIC
                }
            }
        }
        return snapshot()
    }

    fun onRssiSample(rssiDbm: Int?, timestampMs: Long): SmartDistanceMicStatus {
        if (rssiDbm == null) {
            rssiAvailable = false
            lastRssiDbm = null
            pendingAwaySinceMs = null
            pendingNearSinceMs = null
            if (mode == SmartMicRoutingMode.AUTO_DISTANCE) {
                // Safe default when RSSI is unavailable: crisp Phone Mic
                isNearPhone = true
                activeRoute = ActiveVoiceInputRoute.PHONE_MIC
            }
            return snapshot()
        }

        rssiAvailable = true
        lastRssiDbm = rssiDbm

        if (mode != SmartMicRoutingMode.AUTO_DISTANCE) {
            return snapshot()
        }

        when {
            rssiDbm <= AWAY_THRESHOLD_DBM -> {
                pendingNearSinceMs = null
                if (activeRoute == ActiveVoiceInputRoute.PHONE_MIC) {
                    val since = pendingAwaySinceMs
                    if (since == null) {
                        pendingAwaySinceMs = timestampMs
                    } else if (timestampMs - since >= AWAY_DEBOUNCE_MS) {
                        isNearPhone = false
                        activeRoute = ActiveVoiceInputRoute.EARBUD_MIC
                        pendingAwaySinceMs = null
                    }
                }
            }

            rssiDbm >= NEAR_THRESHOLD_DBM -> {
                pendingAwaySinceMs = null
                if (activeRoute == ActiveVoiceInputRoute.EARBUD_MIC) {
                    val since = pendingNearSinceMs
                    if (since == null) {
                        pendingNearSinceMs = timestampMs
                    } else if (timestampMs - since >= NEAR_DEBOUNCE_MS) {
                        isNearPhone = true
                        activeRoute = ActiveVoiceInputRoute.PHONE_MIC
                        pendingNearSinceMs = null
                    }
                } else {
                    isNearPhone = true
                }
            }

            else -> {
                // Inside hysteresis dead-band (-69..-66 dBm): cancel pending switches and hold steady
                pendingAwaySinceMs = null
                pendingNearSinceMs = null
            }
        }
        return snapshot()
    }

    fun resetConnection(): SmartDistanceMicStatus {
        pendingAwaySinceMs = null
        pendingNearSinceMs = null
        lastRssiDbm = null
        rssiAvailable = false
        return setMode(mode)
    }

    fun snapshot(): SmartDistanceMicStatus = SmartDistanceMicStatus(
        mode = mode,
        activeRoute = activeRoute,
        isNearPhone = isNearPhone,
        lastRssiDbm = lastRssiDbm,
        rssiAvailable = rssiAvailable
    )

    companion object {
        const val NEAR_THRESHOLD_DBM = -65
        const val AWAY_THRESHOLD_DBM = -70
        const val AWAY_DEBOUNCE_MS = 1_500L
        const val NEAR_DEBOUNCE_MS = 1_000L
    }
}

enum class SleepTimerPreset(val id: String, val minutes: Int) {
    OFF("off", 0),
    MIN_15("15m", 15),
    MIN_30("30m", 30),
    MIN_45("45m", 45),
    HOUR_1("60m", 60);

    val totalSeconds: Int get() = minutes * 60

    companion object {
        fun fromId(id: String?): SleepTimerPreset =
            entries.firstOrNull { it.id == id } ?: OFF
    }
}

enum class FocusSoundOption(val id: String) {
    OFF("off"),
    SOFT_RAIN("soft_rain"),
    DEEP_BROWN_NOISE("deep_brown_noise"),
    OCEAN_WAVES("ocean_waves"),
    NIGHT_BREEZE("night_breeze");

    companion object {
        fun fromId(id: String?): FocusSoundOption = when (id) {
            "soft_rain", "rain" -> SOFT_RAIN
            "deep_brown_noise", "white_noise" -> DEEP_BROWN_NOISE
            "ocean_waves" -> OCEAN_WAVES
            "night_breeze", "soft_fireplace" -> NIGHT_BREEZE
            "off", null -> OFF
            else -> entries.firstOrNull { it.id == id } ?: OFF
        }
    }
}

enum class MainTab {
    AURAPOD,
    BROWSER
}

data class BrowserBookmark(
    val id: String,
    val title: String,
    val url: String
)

data class BrowserHistoryEntry(
    val id: String,
    val title: String,
    val url: String,
    val visitedAtMs: Long
)

/**
 * Pure, R8-safe JSON codec and visit recorder for locally persisted browsing history.
 */
object BrowserHistoryCodec {
    const val MAX_HISTORY_ENTRIES = 200

    fun encode(entries: List<BrowserHistoryEntry>): String {
        val arr = org.json.JSONArray()
        for (item in entries.take(MAX_HISTORY_ENTRIES)) {
            val obj = org.json.JSONObject()
            obj.put("id", item.id)
            obj.put("title", item.title)
            obj.put("url", item.url)
            obj.put("visitedAtMs", item.visitedAtMs)
            arr.put(obj)
        }
        return arr.toString()
    }

    fun decode(rawJson: String?): List<BrowserHistoryEntry> {
        if (rawJson.isNullOrBlank()) return emptyList()
        return try {
            val arr = org.json.JSONArray(rawJson)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val id = obj.optString("id").trim()
                    val title = obj.optString("title").trim()
                    val url = obj.optString("url").trim()
                    val visitedAt = obj.optLong("visitedAtMs", 0L)
                    if (id.isNotEmpty() && url.isNotEmpty() && visitedAt > 0L) {
                        add(
                            BrowserHistoryEntry(
                                id = id,
                                title = title.ifEmpty { extractHostLabel(url) },
                                url = url,
                                visitedAtMs = visitedAt
                            )
                        )
                    }
                }
            }.take(MAX_HISTORY_ENTRIES)
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun recordVisit(
        existing: List<BrowserHistoryEntry>,
        title: String?,
        url: String,
        timestampMs: Long,
        idGenerator: () -> String = { java.util.UUID.randomUUID().toString() }
    ): List<BrowserHistoryEntry> {
        val trimmedUrl = url.trim()
        val lower = trimmedUrl.lowercase()
        if (!lower.startsWith("http://") && !lower.startsWith("https://")) {
            return existing
        }
        val cleanTitle = title?.trim()?.takeIf { it.isNotEmpty() && it != "about:blank" }
            ?: extractHostLabel(trimmedUrl)

        val head = existing.firstOrNull()
        if (head != null && head.url.equals(trimmedUrl, ignoreCase = true)) {
            val updatedHead = head.copy(
                title = cleanTitle.take(80),
                visitedAtMs = timestampMs
            )
            return listOf(updatedHead) + existing.drop(1)
        }

        val entry = BrowserHistoryEntry(
            id = idGenerator(),
            title = cleanTitle.take(80),
            url = trimmedUrl,
            visitedAtMs = timestampMs
        )
        return (listOf(entry) + existing).take(MAX_HISTORY_ENTRIES)
    }

    fun extractHostLabel(url: String): String {
        return try {
            val host = java.net.URI(url).host?.lowercase()?.trimEnd('.')
            host?.removePrefix("www.")?.removePrefix("m.")?.takeIf { it.isNotBlank() } ?: "Website"
        } catch (_: Exception) {
            "Website"
        }
    }

    fun formatTimestamp(timestampMs: Long): String {
        val formatter = java.text.SimpleDateFormat("MMM d, HH:mm", java.util.Locale.US)
        return formatter.format(java.util.Date(timestampMs))
    }
}

/**
 * Pure, R8-safe JSON codec for persisting user-added In-App Browser bookmarks in DataStore.
 */
object BrowserBookmarkCodec {
    fun encode(bookmarks: List<BrowserBookmark>): String {
        val arr = org.json.JSONArray()
        for (item in bookmarks) {
            val obj = org.json.JSONObject()
            obj.put("id", item.id)
            obj.put("title", item.title)
            obj.put("url", item.url)
            arr.put(obj)
        }
        return arr.toString()
    }

    fun decode(rawJson: String?): List<BrowserBookmark> {
        if (rawJson.isNullOrBlank()) return emptyList()
        return try {
            val arr = org.json.JSONArray(rawJson)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val id = obj.optString("id").trim()
                    val title = obj.optString("title").trim()
                    val url = obj.optString("url").trim()
                    if (id.isNotEmpty() && title.isNotEmpty() && url.isNotEmpty()) {
                        add(BrowserBookmark(id = id, title = title, url = url))
                    }
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun normalizeInputToUrl(rawInput: String): String {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty()) return "https://www.google.com"
        val lower = trimmed.lowercase()
        if (lower.startsWith("http://") || lower.startsWith("https://")) {
            return trimmed
        }
        val looksLikeDomain = !trimmed.contains(" ") && trimmed.contains(".")
        return if (looksLikeDomain) {
            "https://$trimmed"
        } else {
            val encoded = java.net.URLEncoder.encode(trimmed, "UTF-8")
            "https://www.google.com/search?q=$encoded"
        }
    }
}

/**
 * Pure, unit-testable back-navigation state machine preventing auto-redirect loops when
 * returning from the connected Sound Control screen to the Device Overview screen.
 */
object MainNavigationPolicy {
    fun shouldAutoOpenConnected(
        isBluetoothConnected: Boolean,
        userNavigatedBack: Boolean,
        currentRoute: String?,
        scanningRoute: String = "scanning"
    ): Boolean {
        return isBluetoothConnected && !userNavigatedBack && currentRoute == scanningRoute
    }

    fun shouldForceReturnToScanningOnDisconnect(
        isBluetoothConnected: Boolean,
        currentRoute: String?,
        connectedRoute: String = "connected"
    ): Boolean {
        if (isBluetoothConnected || currentRoute == null) return false
        return currentRoute == connectedRoute ||
            currentRoute.startsWith("tuning_") ||
            currentRoute.startsWith("utility_")
    }

    fun nextUserNavigatedBackFlag(
        wasConnected: Boolean,
        isConnectedNow: Boolean,
        currentFlag: Boolean
    ): Boolean {
        // Reset flag whenever Bluetooth physically disconnects so the next fresh connection auto-opens cleanly
        if (!isConnectedNow) return false
        if (!wasConnected && isConnectedNow) return false
        return currentFlag
    }
}

data class CustomFocusTrack(
    val id: String,
    val displayName: String,
    val uriString: String
)

/**
 * Pure, R8-safe JSON codec for persisting user-uploaded custom focus audio tracks in DataStore.
 */
object CustomFocusTrackCodec {
    fun encode(tracks: List<CustomFocusTrack>): String {
        val arr = org.json.JSONArray()
        for (track in tracks) {
            val obj = org.json.JSONObject()
            obj.put("id", track.id)
            obj.put("displayName", track.displayName)
            obj.put("uriString", track.uriString)
            arr.put(obj)
        }
        return arr.toString()
    }

    fun decode(rawJson: String?): List<CustomFocusTrack> {
        if (rawJson.isNullOrBlank()) return emptyList()
        return try {
            val arr = org.json.JSONArray(rawJson)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val id = obj.optString("id").trim()
                    val name = obj.optString("displayName").trim()
                    val uri = obj.optString("uriString").trim()
                    if (id.isNotEmpty() && name.isNotEmpty() && uri.isNotEmpty()) {
                        add(CustomFocusTrack(id = id, displayName = name, uriString = uri))
                    }
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }
}

enum class RequiredPermissionItem {
    BLUETOOTH,
    NOTIFICATIONS,
    UNRESTRICTED_BATTERY
}

/**
 * Pure, unit-testable gating rules for the Single-Screen Strict OS-Verified Permission Gate.
 * Zero bypass: all 3 real OS grants must be true to unlock AuraPod Pro.
 */
object PermissionGateLogic {
    fun allGranted(
        bluetoothGranted: Boolean,
        notificationsGranted: Boolean,
        batteryUnrestricted: Boolean
    ): Boolean = bluetoothGranted && notificationsGranted && batteryUnrestricted

    fun nextMissingPermission(
        bluetoothGranted: Boolean,
        notificationsGranted: Boolean,
        batteryUnrestricted: Boolean
    ): RequiredPermissionItem? = when {
        !bluetoothGranted -> RequiredPermissionItem.BLUETOOTH
        !notificationsGranted -> RequiredPermissionItem.NOTIFICATIONS
        !batteryUnrestricted -> RequiredPermissionItem.UNRESTRICTED_BATTERY
        else -> null
    }

    fun shouldShowPermissionGate(
        onboardingCompleted: Boolean,
        bluetoothGranted: Boolean,
        notificationsGranted: Boolean,
        batteryUnrestricted: Boolean
    ): Boolean {
        if (!allGranted(bluetoothGranted, notificationsGranted, batteryUnrestricted)) {
            return true
        }
        return !onboardingCompleted
    }
}

object UtilityHelpers {
    const val SAFE_VOLUME_MIN = 70
    const val SAFE_VOLUME_MAX = 100
    const val SPEAKER_CLEAN_DURATION_SEC = 15
    const val MAX_BALANCE_ATTENUATION_DB = -60f

    fun clampSafeVolume(percent: Int): Int =
        percent.coerceIn(SAFE_VOLUME_MIN, SAFE_VOLUME_MAX)

    fun calculateMaxAllowedVolumeIndex(
        maxVolume: Int,
        limitPercent: Int,
        minVolume: Int = 0
    ): Int {
        if (maxVolume <= 0) return 0
        val safeMin = minVolume.coerceIn(0, maxVolume)
        val safePercent = clampSafeVolume(limitPercent)
        return floor(maxVolume * safePercent / 100.0).toInt().coerceIn(safeMin, maxVolume)
    }

    fun computeClampedVolume(
        currentVolume: Int,
        maxVolume: Int,
        limitPercent: Int,
        minVolume: Int = 0
    ): Int? {
        val maxAllowed = calculateMaxAllowedVolumeIndex(
            maxVolume = maxVolume,
            limitPercent = limitPercent,
            minVolume = minVolume
        )
        return if (currentVolume > maxAllowed) maxAllowed else null
    }

    fun snapAudioBalance(raw: Int): Int {
        val clamped = raw.coerceIn(-50, 50)
        return if (clamped in -2..2) 0 else clamped
    }

    /**
     * Converts the persisted UI balance (-50..50) into a normalized stereo balance (-1.0f..+1.0f).
     */
    fun balanceToNormalized(audioBalance: Int): Float =
        (snapAudioBalance(audioBalance) / 50f).coerceIn(-1f, 1f)

    /**
     * Calculates per-channel input gain in dB (channel 0 = Left, channel 1 = Right) for DynamicsProcessing.
     * Center (0.0f) restores exact (0f dB, 0f dB); Left (< 0) attenuates Right; Right (> 0) attenuates Left.
     */
    fun calculateStereoBalanceGainsDb(normalizedBalance: Float): Pair<Float, Float> {
        val clamped = normalizedBalance.coerceIn(-1f, 1f)
        if (abs(clamped) < 0.001f) return 0f to 0f

        val oppositeAmplitude = (1f - abs(clamped)).coerceAtLeast(0.001f)
        val attenuationDb = (20.0 * log10(oppositeAmplitude.toDouble())).toFloat()
            .coerceIn(MAX_BALANCE_ATTENUATION_DB, 0f)

        return if (clamped < 0f) {
            0f to attenuationDb
        } else {
            attenuationDb to 0f
        }
    }

    fun formatCountdown(totalSeconds: Int): String {
        val safe = totalSeconds.coerceAtLeast(0)
        val mins = safe / 60
        val secs = safe % 60
        return String.format(java.util.Locale.US, "%02d:%02d", mins, secs)
    }
}

data class UpdateInfo(
    val tagName: String,
    val latestVersionName: String,
    val apkDownloadUrl: String,
    val releaseNotes: String,
    val assetName: String = "app-release.apk"
)

sealed interface UpdateCheckResult {
    data class UpdateAvailable(val info: UpdateInfo) : UpdateCheckResult
    data class UpToDate(val currentVersionName: String) : UpdateCheckResult
    data class NetworkError(val message: String) : UpdateCheckResult
}

sealed interface UpdateDialogState {
    data object Hidden : UpdateDialogState

    data class Prompt(
        val info: UpdateInfo,
        val isPreview: Boolean = false
    ) : UpdateDialogState

    data class Downloading(
        val info: UpdateInfo,
        val progressPercent: Int,
        val downloadedBytes: Long,
        val totalBytes: Long,
        val isPreview: Boolean = false
    ) : UpdateDialogState

    data class PermissionRequired(
        val info: UpdateInfo,
        val apkPath: String,
        val isPreview: Boolean = false
    ) : UpdateDialogState

    data class ReadyToInstall(
        val info: UpdateInfo,
        val apkPath: String,
        val isPreview: Boolean = false
    ) : UpdateDialogState

    data class Error(
        val info: UpdateInfo,
        val message: String,
        val isPreview: Boolean = false
    ) : UpdateDialogState
}

enum class ManualCheckStatus {
    IDLE,
    CHECKING,
    UP_TO_DATE,
    OFFLINE_ERROR
}

data class PersistedPrefs(
    val onboardingCompleted: Boolean = false,
    val permNearbyDevices: Boolean = true,
    val permAudioProcessing: Boolean = true,
    val permLiveSoundAnalyzer: Boolean = true,
    val accentColor: AccentColorOption = AccentColorOption.IOS_BLUE,
    val language: AppLanguage = AppLanguage.ENGLISH,
    val deviceName: String = DEFAULT_DEVICE_NAME,
    val soundMode: SoundMode = SoundMode.AI_ADAPTIVE,
    val lastManualSoundMode: SoundMode = SoundMode.NATURAL,
    val subBass: Int = 85,
    val surroundWidth: Int = 75,
    val vocalClarity: Int = 62,
    val naturalSubBass: Int = SubBassPreset.OFF.targetPercent,
    val naturalSurroundWidth: Int = 0,
    val naturalVocalClarity: Int = VocalPreset.NATURAL.targetPercent,
    val spatialSubBass: Int = SubBassPreset.PUNCHY.targetPercent,
    val spatialSurroundWidth: Int = SurroundPreset.CINEMA_3D.targetPercent,
    val spatialVocalClarity: Int = VocalPreset.ENHANCED.targetPercent,
    val micBoostMode: MicBoostMode = MicBoostMode.CLEAR_VOICE,
    val micGain: Int = 72,
    val sidetoneEnabled: Boolean = false,
    val smartMicMode: SmartMicRoutingMode = SmartMicRoutingMode.AUTO_DISTANCE,
    val autoConnect: Boolean = true,
    val universalBluetoothEnabled: Boolean = false,
    val forceAacHd: Boolean = true,
    val backgroundService: Boolean = true,
    val browserBackgroundAudio: Boolean = true,
    val browserDesktopDefault: Boolean = false,
    val browserBookmarks: List<BrowserBookmark> = emptyList(),
    val browserHistory: List<BrowserHistoryEntry> = emptyList(),
    val browserDeveloperMode: Boolean = false,
    val safeVolumeEnabled: Boolean = true,
    val safeVolumeLimit: Int = 85,
    val focusSound: FocusSoundOption = FocusSoundOption.OFF,
    val focusSoundVolume: Int = 65,
    val customFocusTracks: List<CustomFocusTrack> = emptyList(),
    val activeCustomFocusTrackId: String? = null,
    val audioBalance: Int = 0,
    val batteryOptimizationPrompted: Boolean = false
) {
    companion object {
        const val DEFAULT_DEVICE_NAME = "Aura fit D02"
    }
}

data class AuraPodUiState(
    val isLoaded: Boolean = false,
    val onboardingCompleted: Boolean = false,
    val permNearbyDevices: Boolean = true,
    val permAudioProcessing: Boolean = true,
    val permLiveSoundAnalyzer: Boolean = true,
    val accentColor: AccentColorOption = AccentColorOption.IOS_BLUE,
    val language: AppLanguage = AppLanguage.ENGLISH,
    val deviceName: String = PersistedPrefs.DEFAULT_DEVICE_NAME,
    val batteryLevel: Int? = null,
    val detectedAudioCodec: String? = null,
    val isConnecting: Boolean = false,
    val isConnected: Boolean = false,
    val isRealBluetoothConnected: Boolean = false,
    val batteryOptimizationPrompted: Boolean = false,
    val soundMode: SoundMode = SoundMode.AI_ADAPTIVE,
    val lastManualSoundMode: SoundMode = SoundMode.NATURAL,
    val aiAutoTune: Boolean = true,
    val activeAiGenre: AiGenreProfile = AiGenreProfile.PHONK_VANNDA,
    val subBass: Int = 85,
    val surroundWidth: Int = 75,
    val vocalClarity: Int = 62,
    val naturalSubBass: Int = SubBassPreset.OFF.targetPercent,
    val naturalSurroundWidth: Int = 0,
    val naturalVocalClarity: Int = VocalPreset.NATURAL.targetPercent,
    val spatialSubBass: Int = SubBassPreset.PUNCHY.targetPercent,
    val spatialSurroundWidth: Int = SurroundPreset.CINEMA_3D.targetPercent,
    val spatialVocalClarity: Int = VocalPreset.ENHANCED.targetPercent,
    val micBoostMode: MicBoostMode = MicBoostMode.CLEAR_VOICE,
    val micGain: Int = MicBoostMode.CLEAR_VOICE.defaultGain,
    val sidetoneEnabled: Boolean = false,
    val smartMicMode: SmartMicRoutingMode = SmartMicRoutingMode.AUTO_DISTANCE,
    val smartMicStatus: SmartDistanceMicStatus = SmartDistanceMicStatus(),
    val autoConnect: Boolean = true,
    val universalBluetoothEnabled: Boolean = false,
    val forceAacHd: Boolean = true,
    val backgroundService: Boolean = true,
    val browserBackgroundAudio: Boolean = true,
    val browserDesktopDefault: Boolean = false,
    val browserBookmarks: List<BrowserBookmark> = emptyList(),
    val browserHistory: List<BrowserHistoryEntry> = emptyList(),
    val browserDeveloperMode: Boolean = false,
    // Utilities & Care state
    val safeVolumeEnabled: Boolean = true,
    val safeVolumeLimit: Int = 85,
    val sleepTimerPreset: SleepTimerPreset = SleepTimerPreset.OFF,
    val sleepTimerRemainingSeconds: Int = 0,
    val sleepTimerPaused: Boolean = false,
    val focusSound: FocusSoundOption = FocusSoundOption.OFF,
    val focusSoundPlaying: Boolean = false,
    val focusSoundVolume: Int = 65,
    val customFocusTracks: List<CustomFocusTrack> = emptyList(),
    val activeCustomFocusTrackId: String? = null,
    val audioBalance: Int = 0,
    val isSpeakerCleaning: Boolean = false,
    val speakerCleanSecondsLeft: Int = 0,
    val speakerCleanCompleted: Boolean = false,
    // OTA Update state
    val updateDialogState: UpdateDialogState = UpdateDialogState.Hidden,
    val manualCheckStatus: ManualCheckStatus = ManualCheckStatus.IDLE,
    val manualCheckProgress: Float = 0f
) {
    val isManualSoundLocked: Boolean
        get() = soundMode != SoundMode.NATURAL

    val activeSubBassPreset: SubBassPreset
        get() = SubBassPreset.fromPercent(subBass)

    val activeSurroundPreset: SurroundPreset
        get() = SurroundPreset.fromPercent(surroundWidth)

    val activeVocalPreset: VocalPreset
        get() = VocalPreset.fromPercent(vocalClarity)

    val isSleepTimerActive: Boolean
        get() = sleepTimerPreset != SleepTimerPreset.OFF && sleepTimerRemainingSeconds > 0

    val activeCustomFocusTrack: CustomFocusTrack?
        get() = customFocusTracks.firstOrNull { it.id == activeCustomFocusTrackId }

    val hasActiveFocusAudio: Boolean
        get() = activeCustomFocusTrack != null || focusSound != FocusSoundOption.OFF
}

/**
 * Pure, deterministic state reducer enforcing strict mutual exclusivity across Sound Modes
 * so UI transitions never flicker or enter contradictory states.
 */
object SoundModeReducer {

    val SPATIAL_SUB_BASS: Int = SubBassPreset.PUNCHY.targetPercent
    val SPATIAL_SURROUND: Int = SurroundPreset.CINEMA_3D.targetPercent
    val SPATIAL_VOCAL: Int = VocalPreset.ENHANCED.targetPercent

    val SUB_BASS_3D_SUB_BASS: Int = SubBassPreset.DEEP_BASS.targetPercent
    val SUB_BASS_3D_SURROUND: Int = SurroundPreset.CINEMA_3D.targetPercent
    val SUB_BASS_3D_VOCAL: Int = VocalPreset.STUDIO_CRISP.targetPercent

    fun selectSoundMode(state: AuraPodUiState, targetMode: SoundMode): AuraPodUiState {
        if (state.soundMode == targetMode) {
            return state.copy(aiAutoTune = targetMode == SoundMode.AI_ADAPTIVE)
        }

        val preserved = when (state.soundMode) {
            SoundMode.NATURAL -> state.copy(
                naturalSubBass = state.subBass,
                naturalSurroundWidth = state.surroundWidth,
                naturalVocalClarity = state.vocalClarity
            )

            SoundMode.SPATIAL_3D,
            SoundMode.AI_ADAPTIVE,
            SoundMode.SUB_BASS_3D -> state
        }

        return when (targetMode) {
            SoundMode.NATURAL -> preserved.copy(
                soundMode = SoundMode.NATURAL,
                lastManualSoundMode = SoundMode.NATURAL,
                aiAutoTune = false,
                subBass = preserved.naturalSubBass,
                surroundWidth = preserved.naturalSurroundWidth,
                vocalClarity = preserved.naturalVocalClarity
            )

            SoundMode.SPATIAL_3D -> preserved.copy(
                soundMode = SoundMode.SPATIAL_3D,
                aiAutoTune = false,
                subBass = SPATIAL_SUB_BASS,
                surroundWidth = SPATIAL_SURROUND,
                vocalClarity = SPATIAL_VOCAL
            )

            SoundMode.AI_ADAPTIVE -> {
                val genre = preserved.activeAiGenre
                preserved.copy(
                    soundMode = SoundMode.AI_ADAPTIVE,
                    aiAutoTune = true,
                    subBass = genre.subBass,
                    surroundWidth = genre.surroundWidth,
                    vocalClarity = genre.vocalClarity
                )
            }

            SoundMode.SUB_BASS_3D -> preserved.copy(
                soundMode = SoundMode.SUB_BASS_3D,
                aiAutoTune = false,
                subBass = SUB_BASS_3D_SUB_BASS,
                surroundWidth = SUB_BASS_3D_SURROUND,
                vocalClarity = SUB_BASS_3D_VOCAL
            )
        }
    }

    fun setAiAutoTune(state: AuraPodUiState, enabled: Boolean): AuraPodUiState {
        return if (enabled) {
            selectSoundMode(state, SoundMode.AI_ADAPTIVE)
        } else {
            selectSoundMode(state, SoundMode.NATURAL)
        }
    }

    fun applyAiGenre(state: AuraPodUiState, genre: AiGenreProfile): AuraPodUiState {
        if (state.soundMode != SoundMode.AI_ADAPTIVE) return state
        return state.copy(
            activeAiGenre = genre,
            aiAutoTune = true,
            subBass = genre.subBass,
            surroundWidth = genre.surroundWidth,
            vocalClarity = genre.vocalClarity
        )
    }

    fun updateManualSubBass(state: AuraPodUiState, value: Int): AuraPodUiState {
        if (state.isManualSoundLocked) return state
        val clamped = value.coerceIn(0, 100)
        return when (state.soundMode) {
            SoundMode.NATURAL -> state.copy(subBass = clamped, naturalSubBass = clamped)
            SoundMode.SPATIAL_3D,
            SoundMode.AI_ADAPTIVE,
            SoundMode.SUB_BASS_3D -> state
        }
    }

    fun updateManualSurround(state: AuraPodUiState, value: Int): AuraPodUiState {
        if (state.isManualSoundLocked) return state
        val clamped = value.coerceIn(0, 100)
        return when (state.soundMode) {
            SoundMode.NATURAL -> state.copy(surroundWidth = clamped, naturalSurroundWidth = clamped)
            SoundMode.SPATIAL_3D,
            SoundMode.AI_ADAPTIVE,
            SoundMode.SUB_BASS_3D -> state
        }
    }

    fun updateManualVocal(state: AuraPodUiState, value: Int): AuraPodUiState {
        if (state.isManualSoundLocked) return state
        val clamped = value.coerceIn(0, 100)
        return when (state.soundMode) {
            SoundMode.NATURAL -> state.copy(vocalClarity = clamped, naturalVocalClarity = clamped)
            SoundMode.SPATIAL_3D,
            SoundMode.AI_ADAPTIVE,
            SoundMode.SUB_BASS_3D -> state
        }
    }
}
