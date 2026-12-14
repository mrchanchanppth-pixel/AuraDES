package com.aurades.app.ui.i18n

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import com.aurades.app.data.AppLanguage
import com.aurades.app.data.AudioPreset
import com.aurades.app.data.MicBoostMode
import com.aurades.app.data.SoundMode

@Immutable
data class AppStrings(
    // Common
    val appBrandTitle: String,
    val appFullName: String,
    val back: String,
    val devices: String,
    val cancel: String,
    val save: String,
    val done: String,
    val onLabel: String,
    val offLabel: String,

    // Screen 1: Onboarding
    val welcomeTitle: String,
    val welcomeSubtitle: String,
    val permNearbyTitle: String,
    val permNearbySubtitle: String,
    val permAudioTitle: String,
    val permAudioSubtitle: String,
    val permAnalyzerTitle: String,
    val permAnalyzerSubtitle: String,
    val allowAndContinue: String,
    val permissionsSectionHint: String,

    // Screen 2: Disconnected / Scanning
    val noHeadphonesConnected: String,
    val openCaseSubtitle: String,
    val scanningForDevices: String,
    val pairedDevicesHeader: String,
    val lastPairedPrefix: String,
    val connect: String,
    val connecting: String,
    val previewDemoMode: String,

    // Screen 3: Connected Headphone Settings
    val connectedBatteryTemplate: String,
    val soundModeHeader: String,
    val soundModeNatural: String,
    val soundModeSpatial: String,
    val soundModeAiAdaptive: String,
    val soundAndTuningHeader: String,
    val aiAutoTuneTitle: String,
    val aiAutoTuneSubtitle: String,
    val aiActivePrefix: String,
    val aiTapToCycleHint: String,
    val subBassTitle: String,
    val surroundWidthTitle: String,
    val vocalClarityTitle: String,
    val micBoostTitle: String,
    val deviceDetailsHeader: String,
    val deviceNameLabel: String,
    val audioCodecLabel: String,
    val codecAacHighQuality: String,
    val codecAacHdForced: String,
    val automaticConnectionLabel: String,
    val forgetThisDevice: String,
    val forgetConfirmTitle: String,
    val forgetConfirmMessage: String,
    val forgetAction: String,

    // Tuning labels & Bottom Sheets
    val levelOff: String,
    val levelBalanced: String,
    val levelPunchy: String,
    val levelDeepBass: String,
    val levelMaxThump: String,
    val surroundStudio: String,
    val surroundNatural: String,
    val surroundWide: String,
    val surroundCinema: String,
    val vocalWarm: String,
    val vocalNatural: String,
    val vocalEnhanced: String,
    val vocalStudioCrisp: String,
    val quickPresetsHeader: String,
    val presetAuto: String,
    val presetPhonkVannda: String,
    val presetWeeknd3d: String,
    val presetVocalJiMee: String,
    val micModeNormal: String,
    val micModeNormalDesc: String,
    val micModeClearVoice: String,
    val micModeClearVoiceDesc: String,
    val micModeOutdoorEnc: String,
    val micModeOutdoorEncDesc: String,
    val sidetoneTitle: String,
    val sidetoneSubtitle: String,
    val renameDeviceTitle: String,
    val renameDevicePlaceholder: String,

    // Screen 4: App Settings
    val appSettingsTitle: String,
    val appearanceThemeHeader: String,
    val appThemeLabel: String,
    val oledDarkValue: String,
    val accentColorLabel: String,
    val languageHeader: String,
    val languageLabel: String,
    val languageEnglish: String,
    val languageKhmer: String,
    val audioEngineHeader: String,
    val forceAacHdLabel: String,
    val backgroundServiceLabel: String,
    val systemAndUpdatesHeader: String,
    val checkForUpdatesLabel: String,
    val checkingUpdatesStatus: String,
    val upToDateStatus: String,
    val offlineErrorStatus: String,
    val previewForceUpdateLabel: String,
    val resetOnboardingLabel: String,
    val settingsFooter: String,

    // Part 2: Force Update Modal
    val updateRequiredTitle: String,
    val updatePreviewBadge: String,
    val updateSubtitle: String,
    val whatsNewHeader: String,
    val updateNowButton: String,
    val downloadingLabel: String,
    val installUpdateButton: String,
    val grantInstallPermissionButton: String,
    val installPermissionHint: String,
    val retryDownloadButton: String,
    val exitPreviewButton: String,
    val previewCompletedHint: String
) {
    fun soundModeLabel(mode: SoundMode): String = when (mode) {
        SoundMode.NATURAL -> soundModeNatural
        SoundMode.SPATIAL_3D -> soundModeSpatial
        SoundMode.AI_ADAPTIVE -> soundModeAiAdaptive
    }

    fun presetLabel(preset: AudioPreset): String = when (preset) {
        AudioPreset.AUTO -> presetAuto
        AudioPreset.PHONK_VANNDA -> presetPhonkVannda
        AudioPreset.WEEKND_3D -> presetWeeknd3d
        AudioPreset.VOCAL_JIMEE -> presetVocalJiMee
    }

    fun micModeLabel(mode: MicBoostMode): String = when (mode) {
        MicBoostMode.NORMAL -> micModeNormal
        MicBoostMode.CLEAR_VOICE -> micModeClearVoice
        MicBoostMode.OUTDOOR_ENC -> micModeOutdoorEnc
    }

    fun micModeDescription(mode: MicBoostMode): String = when (mode) {
        MicBoostMode.NORMAL -> micModeNormalDesc
        MicBoostMode.CLEAR_VOICE -> micModeClearVoiceDesc
        MicBoostMode.OUTDOOR_ENC -> micModeOutdoorEncDesc
    }

    fun formatSubBassValue(percent: Int): String {
        val label = when {
            percent <= 10 -> levelOff
            percent < 45 -> levelBalanced
            percent < 75 -> levelPunchy
            percent < 95 -> levelDeepBass
            else -> levelMaxThump
        }
        return "$label ($percent%)"
    }

    fun formatSurroundValue(percent: Int): String {
        val label = when {
            percent < 30 -> surroundStudio
            percent < 60 -> surroundNatural
            percent < 85 -> surroundWide
            else -> surroundCinema
        }
        return "$label ($percent%)"
    }

    fun formatVocalValue(percent: Int): String {
        val label = when {
            percent < 30 -> vocalWarm
            percent < 55 -> vocalNatural
            percent < 80 -> vocalEnhanced
            else -> vocalStudioCrisp
        }
        return "$label ($percent%)"
    }
}

val EnglishStrings = AppStrings(
    appBrandTitle = "AuraPod",
    appFullName = "AuraPod Pro",
    back = "Back",
    devices = "Devices",
    cancel = "Cancel",
    save = "Save",
    done = "Done",
    onLabel = "On",
    offLabel = "Off",

    welcomeTitle = "Welcome to AuraPod",
    welcomeSubtitle = "Configure your sound experience for Aura fit D02",
    permNearbyTitle = "Nearby Devices (Bluetooth)",
    permNearbySubtitle = "Detect Aura fit D02 & battery level",
    permAudioTitle = "Audio Processing",
    permAudioSubtitle = "Enable 3D Spatial & Sub-Bass tuning",
    permAnalyzerTitle = "Live Sound Analyzer",
    permAnalyzerSubtitle = "AI real-time genre adaptation",
    allowAndContinue = "Allow & Continue",
    permissionsSectionHint = "PERMISSIONS & AUDIO ENGINE",

    noHeadphonesConnected = "No Headphones Connected",
    openCaseSubtitle = "Open your charging case or connect via Bluetooth",
    scanningForDevices = "Scanning for devices...",
    pairedDevicesHeader = "PAIRED DEVICES",
    lastPairedPrefix = "Last paired",
    connect = "Connect",
    connecting = "Connecting...",
    previewDemoMode = "Preview Demo Mode",

    connectedBatteryTemplate = "Connected • %d%% Battery",
    soundModeHeader = "SOUND MODE",
    soundModeNatural = "Natural",
    soundModeSpatial = "3D Spatial",
    soundModeAiAdaptive = "AI Adaptive",
    soundAndTuningHeader = "SOUND & TUNING",
    aiAutoTuneTitle = "AI Auto-Tune",
    aiAutoTuneSubtitle = "Auto-adapts to VannDa, Phonk, The Weeknd, etc.",
    aiActivePrefix = "AI Active:",
    aiTapToCycleHint = "Tap to cycle",
    subBassTitle = "Sub-Bass (Chest Thump)",
    surroundWidthTitle = "3D Surround Width",
    vocalClarityTitle = "Vocal Clarity",
    micBoostTitle = "Microphone Boost",
    deviceDetailsHeader = "DEVICE DETAILS",
    deviceNameLabel = "Device Name",
    audioCodecLabel = "Audio Codec",
    codecAacHighQuality = "AAC High Quality",
    codecAacHdForced = "AAC HD (Forced)",
    automaticConnectionLabel = "Automatic Connection",
    forgetThisDevice = "Forget This Device",
    forgetConfirmTitle = "Forget This Device?",
    forgetConfirmMessage = "AuraPod Pro will disconnect from this device and return to scanning mode.",
    forgetAction = "Forget Device",

    levelOff = "Off",
    levelBalanced = "Balanced",
    levelPunchy = "Punchy",
    levelDeepBass = "Deep Bass",
    levelMaxThump = "Max Thump",
    surroundStudio = "Studio",
    surroundNatural = "Natural",
    surroundWide = "Wide",
    surroundCinema = "Cinema 3D",
    vocalWarm = "Warm",
    vocalNatural = "Natural",
    vocalEnhanced = "Enhanced",
    vocalStudioCrisp = "Studio Crisp",
    quickPresetsHeader = "QUICK PRESETS",
    presetAuto = "Auto",
    presetPhonkVannda = "Phonk / VannDa",
    presetWeeknd3d = "3D Weeknd",
    presetVocalJiMee = "Vocal / Ji Mee",
    micModeNormal = "Normal",
    micModeNormalDesc = "Balanced natural microphone pickup",
    micModeClearVoice = "Clear Voice",
    micModeClearVoiceDesc = "Isolates speech and boosts vocal clarity",
    micModeOutdoorEnc = "Outdoor ENC",
    micModeOutdoorEncDesc = "Aggressive wind & street noise cancellation",
    sidetoneTitle = "Sidetone (Hear Yourself)",
    sidetoneSubtitle = "Monitors your own voice naturally during calls",
    renameDeviceTitle = "Rename Device",
    renameDevicePlaceholder = "Enter headphone name",

    appSettingsTitle = "App Settings",
    appearanceThemeHeader = "APPEARANCE & THEME",
    appThemeLabel = "App Theme",
    oledDarkValue = "OLED Dark",
    accentColorLabel = "Accent Color",
    languageHeader = "LANGUAGE",
    languageLabel = "Language",
    languageEnglish = "English",
    languageKhmer = "ភាសាខ្មែរ (Khmer)",
    audioEngineHeader = "AUDIO ENGINE",
    forceAacHdLabel = "Force AAC HD Codec",
    backgroundServiceLabel = "Background Service",
    systemAndUpdatesHeader = "SYSTEM & UPDATES",
    checkForUpdatesLabel = "Check for Updates",
    checkingUpdatesStatus = "Checking GitHub...",
    upToDateStatus = "You are on the latest version",
    offlineErrorStatus = "Offline — unable to reach GitHub",
    previewForceUpdateLabel = "Preview Force Update Modal",
    resetOnboardingLabel = "Reset Onboarding",
    settingsFooter = "AuraPod Pro • Designed for Aura fit D02",

    updateRequiredTitle = "Update Available",
    updatePreviewBadge = "PREVIEW MODE",
    updateSubtitle = "A newer version of AuraPod Pro is required to continue using the app.",
    whatsNewHeader = "WHAT'S NEW",
    updateNowButton = "Update Now",
    downloadingLabel = "Downloading update...",
    installUpdateButton = "Install Update",
    grantInstallPermissionButton = "Allow App Installs",
    installPermissionHint = "Enable \"Install unknown apps\" for AuraPod Pro to complete the update.",
    retryDownloadButton = "Try Again",
    exitPreviewButton = "Exit Preview",
    previewCompletedHint = "Preview download completed (no APK installed in preview mode)."
)

val KhmerStrings = AppStrings(
    appBrandTitle = "AuraPod",
    appFullName = "AuraPod Pro",
    back = "ត្រឡប់ក្រោយ",
    devices = "ឧបករណ៍",
    cancel = "បោះបង់",
    save = "រក្សាទុក",
    done = "រួចរាល់",
    onLabel = "បើក",
    offLabel = "បិទ",

    welcomeTitle = "សូមស្វាគមន៍មកកាន់ AuraPod",
    welcomeSubtitle = "កំណត់បទពិសោធន៍សំឡេងរបស់អ្នកសម្រាប់ Aura fit D02",
    permNearbyTitle = "ឧបករណ៍នៅក្បែរ (Bluetooth)",
    permNearbySubtitle = "ស្វែងរក Aura fit D02 និងកម្រិតថ្ម",
    permAudioTitle = "ដំណើរការសំឡេង",
    permAudioSubtitle = "បើកសំឡេង 3D Spatial និងការលៃតម្រូវ Sub-Bass",
    permAnalyzerTitle = "ឧបករណ៍វិភាគសំឡេងផ្ទាល់",
    permAnalyzerSubtitle = "AI សម្របប្រភេទភ្លេងដោយស្វ័យប្រវត្តិ",
    allowAndContinue = "អនុញ្ញាត និងបន្ត",
    permissionsSectionHint = "ការអនុញ្ញាត និងប្រព័ន្ធសំឡេង",

    noHeadphonesConnected = "មិនមានកាសតភ្ជាប់ទេ",
    openCaseSubtitle = "បើកប្រអប់សាកថ្ម ឬភ្ជាប់តាមរយៈ Bluetooth",
    scanningForDevices = "កំពុងស្វែងរកឧបករណ៍...",
    pairedDevicesHeader = "ឧបករណ៍ដែលបានផ្គូផ្គង",
    lastPairedPrefix = "ភ្ជាប់ចុងក្រោយ",
    connect = "ភ្ជាប់",
    connecting = "កំពុងភ្ជាប់...",
    previewDemoMode = "សាកល្បងមុខងារគំរូ",

    connectedBatteryTemplate = "បានភ្ជាប់ • ថ្ម %d%%",
    soundModeHeader = "របៀបសំឡេង",
    soundModeNatural = "ធម្មជាតិ",
    soundModeSpatial = "3D Spatial",
    soundModeAiAdaptive = "AI សម្រប",
    soundAndTuningHeader = "សំឡេង និងការលៃតម្រូវ",
    aiAutoTuneTitle = "AI លៃតម្រូវស្វ័យប្រវត្តិ",
    aiAutoTuneSubtitle = "សម្របតាមបទ VannDa, Phonk, The Weeknd ជាដើម",
    aiActivePrefix = "AI កំពុងដំណើរការ៖",
    aiTapToCycleHint = "ចុចដើម្បីប្តូរ",
    subBassTitle = "បាសជ្រៅ (Chest Thump)",
    surroundWidthTitle = "ទទឹងសំឡេង 3D ជុំវិញ",
    vocalClarityTitle = "ភាពច្បាស់នៃសំឡេងច្រៀង",
    micBoostTitle = "បង្កើនសំឡេងមីក្រូហ្វូន",
    deviceDetailsHeader = "ព័ត៌មានលម្អិតឧបករណ៍",
    deviceNameLabel = "ឈ្មោះឧបករណ៍",
    audioCodecLabel = "កូដិកសំឡេង",
    codecAacHighQuality = "AAC គុណភាពខ្ពស់",
    codecAacHdForced = "AAC HD (បង្ខំ)",
    automaticConnectionLabel = "ភ្ជាប់ដោយស្វ័យប្រវត្តិ",
    forgetThisDevice = "បំភ្លេចឧបករណ៍នេះ",
    forgetConfirmTitle = "បំភ្លេចឧបករណ៍នេះមែនទេ?",
    forgetConfirmMessage = "AuraPod Pro នឹងផ្តាច់ការតភ្ជាប់ពីឧបករណ៍នេះ ហើយត្រឡប់ទៅអេក្រង់ស្វែងរកវិញ។",
    forgetAction = "បំភ្លេច",

    levelOff = "បិទ",
    levelBalanced = "មានតុល្យភាព",
    levelPunchy = "បុកណែន",
    levelDeepBass = "បាសជ្រៅ",
    levelMaxThump = "បាសខ្លាំងបំផុត",
    surroundStudio = "ស្ទូឌីយោ",
    surroundNatural = "ធម្មជាតិ",
    surroundWide = "ទូលាយ",
    surroundCinema = "រោងភាពយន្ត 3D",
    vocalWarm = "កក់ក្តៅ",
    vocalNatural = "ធម្មជាតិ",
    vocalEnhanced = "ច្បាស់ល្អ",
    vocalStudioCrisp = "ច្បាស់ដូចស្ទូឌីយោ",
    quickPresetsHeader = "ការកំណត់រហ័ស",
    presetAuto = "ស្វ័យប្រវត្តិ",
    presetPhonkVannda = "Phonk / VannDa",
    presetWeeknd3d = "3D Weeknd",
    presetVocalJiMee = "Vocal / Ji Mee",
    micModeNormal = "ធម្មតា",
    micModeNormalDesc = "ទទួលសំឡេងមីក្រូហ្វូនបែបធម្មជាតិ",
    micModeClearVoice = "សំឡេងច្បាស់",
    micModeClearVoiceDesc = "ញែកសំឡេងនិយាយ និងបង្កើនភាពច្បាស់",
    micModeOutdoorEnc = "កាត់សំឡេងរំខានក្រៅ",
    micModeOutdoorEncDesc = "កាត់បន្ថយសំឡេងខ្យល់ និងសំឡេងតាមដងផ្លូវ",
    sidetoneTitle = "Sidetone (ឮសំឡេងខ្លួនឯង)",
    sidetoneSubtitle = "ស្តាប់ឮសំឡេងខ្លួនឯងបែបធម្មជាតិពេលហៅទូរសព្ទ",
    renameDeviceTitle = "ប្តូរឈ្មោះឧបករណ៍",
    renameDevicePlaceholder = "បញ្ចូលឈ្មោះកាសថ្មី",

    appSettingsTitle = "ការកំណត់កម្មវិធី",
    appearanceThemeHeader = "រូបរាង និងពណ៌",
    appThemeLabel = "ផ្ទៃកម្មវិធី",
    oledDarkValue = "OLED ខ្មៅងងឹត",
    accentColorLabel = "ពណ៌សង្កត់",
    languageHeader = "ភាសា",
    languageLabel = "ភាសា",
    languageEnglish = "English",
    languageKhmer = "ភាសាខ្មែរ (Khmer)",
    audioEngineHeader = "ម៉ាស៊ីនសំឡេង",
    forceAacHdLabel = "បង្ខំប្រើ AAC HD Codec",
    backgroundServiceLabel = "សេវាកម្មដំណើរការផ្ទៃក្រោយ",
    systemAndUpdatesHeader = "ប្រព័ន្ធ និងការអាប់ដេត",
    checkForUpdatesLabel = "ពិនិត្យរកការអាប់ដេត",
    checkingUpdatesStatus = "កំពុងពិនិត្យលើ GitHub...",
    upToDateStatus = "អ្នកកំពុងប្រើជំនាន់ចុងក្រោយបំផុត",
    offlineErrorStatus = "គ្មានអ៊ីនធឺណិត — មិនអាចភ្ជាប់ GitHub បានទេ",
    previewForceUpdateLabel = "សាកល្បងផ្ទាំងបង្ខំអាប់ដេត",
    resetOnboardingLabel = "កំណត់ការចាប់ផ្តើមឡើងវិញ",
    settingsFooter = "AuraPod Pro • រចនាសម្រាប់ Aura fit D02",

    updateRequiredTitle = "មានកំណែអាប់ដេតថ្មី",
    updatePreviewBadge = "របៀបសាកល្បង",
    updateSubtitle = "តម្រូវឱ្យដំឡើងកំណែថ្មីរបស់ AuraPod Pro ដើម្បីបន្តប្រើប្រាស់កម្មវិធី។",
    whatsNewHeader = "អ្វីដែលថ្មី",
    updateNowButton = "អាប់ដេតឥឡូវនេះ",
    downloadingLabel = "កំពុងទាញយកការអាប់ដេត...",
    installUpdateButton = "ដំឡើងការអាប់ដេត",
    grantInstallPermissionButton = "អនុញ្ញាតការដំឡើងកម្មវិធី",
    installPermissionHint = "សូមបើក \"ដំឡើងកម្មវិធីមិនស្គាល់ប្រភព\" សម្រាប់ AuraPod Pro ដើម្បីបញ្ចប់ការអាប់ដេត។",
    retryDownloadButton = "សាកល្បងម្តងទៀត",
    exitPreviewButton = "ចាកចេញពីការសាកល្បង",
    previewCompletedHint = "ការសាកល្បងទាញយកបានបញ្ចប់ (មិនមានការដំឡើង APK ក្នុងរបៀបសាកល្បងទេ)។"
)

fun stringsForLanguage(language: AppLanguage): AppStrings = when (language) {
    AppLanguage.ENGLISH -> EnglishStrings
    AppLanguage.KHMER -> KhmerStrings
}

val LocalAppStrings = staticCompositionLocalOf { EnglishStrings }
