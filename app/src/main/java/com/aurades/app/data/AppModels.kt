package com.aurades.app.data

import androidx.compose.ui.graphics.Color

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
    AI_ADAPTIVE("ai_adaptive");

    companion object {
        fun fromId(id: String?): SoundMode =
            entries.firstOrNull { it.id == id } ?: AI_ADAPTIVE
    }
}

enum class AudioPreset(
    val id: String,
    val subBass: Int,
    val surroundWidth: Int,
    val vocalClarity: Int
) {
    AUTO("auto", subBass = 72, surroundWidth = 68, vocalClarity = 62),
    PHONK_VANNDA("phonk_vannda", subBass = 85, surroundWidth = 75, vocalClarity = 60),
    WEEKND_3D("weeknd_3d", subBass = 74, surroundWidth = 92, vocalClarity = 68),
    VOCAL_JIMEE("vocal_jimee", subBass = 52, surroundWidth = 56, vocalClarity = 88);

    companion object {
        fun fromId(id: String?): AudioPreset =
            entries.firstOrNull { it.id == id } ?: PHONK_VANNDA
    }
}

enum class AiGenreProfile(
    val id: String,
    val label: String,
    val subBass: Int,
    val surroundWidth: Int,
    val vocalClarity: Int,
    val linkedPreset: AudioPreset
) {
    PHONK_VANNDA(
        id = "phonk_vannda",
        label = "Phonk / VannDa",
        subBass = 85,
        surroundWidth = 75,
        vocalClarity = 60,
        linkedPreset = AudioPreset.PHONK_VANNDA
    ),
    WEEKND_3D(
        id = "weeknd_3d",
        label = "3D Weeknd",
        subBass = 74,
        surroundWidth = 92,
        vocalClarity = 68,
        linkedPreset = AudioPreset.WEEKND_3D
    ),
    VOCAL_JIMEE(
        id = "vocal_jimee",
        label = "Vocal / Ji Mee",
        subBass = 52,
        surroundWidth = 56,
        vocalClarity = 88,
        linkedPreset = AudioPreset.VOCAL_JIMEE
    ),
    NIGHT_SYNTH(
        id = "night_synth",
        label = "Spatial Chill",
        subBass = 66,
        surroundWidth = 84,
        vocalClarity = 72,
        linkedPreset = AudioPreset.AUTO
    );

    fun next(): AiGenreProfile {
        val list = entries
        return list[(ordinal + 1) % list.size]
    }
}

enum class MicBoostMode(val id: String) {
    NORMAL("normal"),
    CLEAR_VOICE("clear_voice"),
    OUTDOOR_ENC("outdoor_enc");

    companion object {
        fun fromId(id: String?): MicBoostMode =
            entries.firstOrNull { it.id == id } ?: CLEAR_VOICE
    }
}

data class UpdateInfo(
    val latestVersionCode: Int,
    val latestVersionName: String,
    val apkDownloadUrl: String,
    val releaseNotes: String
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
    val aiAutoTune: Boolean = true,
    val selectedPreset: AudioPreset = AudioPreset.PHONK_VANNDA,
    val subBass: Int = 85,
    val surroundWidth: Int = 75,
    val vocalClarity: Int = 60,
    val micBoostMode: MicBoostMode = MicBoostMode.CLEAR_VOICE,
    val sidetoneEnabled: Boolean = false,
    val autoConnect: Boolean = true,
    val forceAacHd: Boolean = true,
    val backgroundService: Boolean = true
) {
    companion object {
        const val DEFAULT_DEVICE_NAME = "Aura fit D02"
        const val DEFAULT_DEVICE_MAC = "37:E1:F5:19:48:91"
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
    val deviceMac: String = PersistedPrefs.DEFAULT_DEVICE_MAC,
    val batteryLevel: Int = 60,
    val isConnecting: Boolean = false,
    val isConnected: Boolean = false,
    val soundMode: SoundMode = SoundMode.AI_ADAPTIVE,
    val aiAutoTune: Boolean = true,
    val activeAiGenre: AiGenreProfile = AiGenreProfile.PHONK_VANNDA,
    val selectedPreset: AudioPreset = AudioPreset.PHONK_VANNDA,
    val subBass: Int = 85,
    val surroundWidth: Int = 75,
    val vocalClarity: Int = 60,
    val micBoostMode: MicBoostMode = MicBoostMode.CLEAR_VOICE,
    val sidetoneEnabled: Boolean = false,
    val autoConnect: Boolean = true,
    val forceAacHd: Boolean = true,
    val backgroundService: Boolean = true,
    val updateDialogState: UpdateDialogState = UpdateDialogState.Hidden,
    val manualCheckStatus: ManualCheckStatus = ManualCheckStatus.IDLE
)
