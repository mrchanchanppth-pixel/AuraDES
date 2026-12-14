package com.aurades.app.ui.i18n

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import com.aurades.app.data.AppLanguage
import com.aurades.app.data.MicBoostMode
import com.aurades.app.data.SoundMode
import com.aurades.app.data.SubBassPreset
import com.aurades.app.data.SurroundPreset
import com.aurades.app.data.VocalPreset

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

    // Screen 2: Home / Scanning
    val noHeadphonesConnected: String,
    val openCaseSubtitle: String,
    val scanningForDevices: String,
    val pairedDevicesHeader: String,
    val lastPairedPrefix: String,
    val connect: String,
    val connecting: String,
    val previewDemoMode: String,

    // Screen 3: Device Control ("Aura fit D02")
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
    val aiManagedFooter: String,
    val subBassTitle: String,
    val subBassShortTitle: String,
    val surroundWidthTitle: String,
    val surroundShortTitle: String,
    val vocalClarityTitle: String,
    val micBoostTitle: String,
    val deviceDetailsHeader: String,
    val deviceNameLabel: String,
    val audioCodecLabel: String,
    val codecAacHighQuality: String,
    val codecSbcStandard: String,
    val automaticConnectionLabel: String,
    val forgetThisDevice: String,
    val forgetConfirmTitle: String,
    val forgetConfirmMessage: String,
    val forgetAction: String,
    val renameDeviceTitle: String,
    val renameDevicePlaceholder: String,

    // Tuning Sub-Pages (Smart Presets + Custom Fine-Tuning)
    val smartPresetsHeader: String,
    val customFineTuningHeader: String,
    val intensityLabel: String,
    val micGainLabel: String,
    val sidetoneHeader: String,
    val sidetoneTitle: String,
    val sidetoneSubtitle: String,
    val subBassFooterDesc: String,
    val surroundFooterDesc: String,
    val vocalFooterDesc: String,
    val micFooterDesc: String,

    // Sub-Bass Presets (no bracketed percentages)
    val subBassOff: String,
    val subBassOffDesc: String,
    val subBassBalanced: String,
    val subBassBalancedDesc: String,
    val subBassPunchy: String,
    val subBassPunchyDesc: String,
    val subBassDeep: String,
    val subBassDeepDesc: String,
    val subBassMax: String,
    val subBassMaxDesc: String,

    // 3D Surround Presets (no bracketed percentages)
    val surroundStudio: String,
    val surroundStudioDesc: String,
    val surroundNatural: String,
    val surroundNaturalDesc: String,
    val surroundWide: String,
    val surroundWideDesc: String,
    val surroundCinema: String,
    val surroundCinemaDesc: String,

    // Vocal Clarity Presets (no bracketed percentages)
    val vocalWarm: String,
    val vocalWarmDesc: String,
    val vocalNatural: String,
    val vocalNaturalDesc: String,
    val vocalEnhanced: String,
    val vocalEnhancedDesc: String,
    val vocalStudioCrisp: String,
    val vocalStudioCrispDesc: String,

    // Microphone Boost Modes
    val micModeNormal: String,
    val micModeNormalDesc: String,
    val micModeClearVoice: String,
    val micModeClearVoiceDesc: String,
    val micModeOutdoorEnc: String,
    val micModeOutdoorEncDesc: String,

    // Screen 4: App Settings & Language Sub-Page
    val appSettingsTitle: String,
    val appearanceThemeHeader: String,
    val appThemeLabel: String,
    val oledDarkValue: String,
    val accentColorLabel: String,
    val languageHeader: String,
    val languageLabel: String,
    val languageEnglish: String,
    val languageEnglishSubtitle: String,
    val languageKhmer: String,
    val languageKhmerShort: String,
    val languageKhmerSubtitle: String,
    val languageFooterDesc: String,
    val audioEngineHeader: String,
    val forceAacHdLabel: String,
    val backgroundServiceLabel: String,
    val systemAndUpdatesHeader: String,
    val checkForUpdatesLabel: String,
    val checkingUpdatesStatus: String,
    val upToDateStatusTemplate: String,
    val offlineErrorStatus: String,
    val resetOnboardingLabel: String,
    val settingsFooterTemplate: String,

    // Force Update Modal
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

    fun subBassPresetLabel(preset: SubBassPreset): String = when (preset) {
        SubBassPreset.OFF -> subBassOff
        SubBassPreset.BALANCED -> subBassBalanced
        SubBassPreset.PUNCHY -> subBassPunchy
        SubBassPreset.DEEP_BASS -> subBassDeep
        SubBassPreset.MAX_THUMP -> subBassMax
    }

    fun subBassPresetDesc(preset: SubBassPreset): String = when (preset) {
        SubBassPreset.OFF -> subBassOffDesc
        SubBassPreset.BALANCED -> subBassBalancedDesc
        SubBassPreset.PUNCHY -> subBassPunchyDesc
        SubBassPreset.DEEP_BASS -> subBassDeepDesc
        SubBassPreset.MAX_THUMP -> subBassMaxDesc
    }

    fun surroundPresetLabel(preset: SurroundPreset): String = when (preset) {
        SurroundPreset.STUDIO -> surroundStudio
        SurroundPreset.NATURAL -> surroundNatural
        SurroundPreset.WIDE -> surroundWide
        SurroundPreset.CINEMA_3D -> surroundCinema
    }

    fun surroundPresetDesc(preset: SurroundPreset): String = when (preset) {
        SurroundPreset.STUDIO -> surroundStudioDesc
        SurroundPreset.NATURAL -> surroundNaturalDesc
        SurroundPreset.WIDE -> surroundWideDesc
        SurroundPreset.CINEMA_3D -> surroundCinemaDesc
    }

    fun vocalPresetLabel(preset: VocalPreset): String = when (preset) {
        VocalPreset.WARM -> vocalWarm
        VocalPreset.NATURAL -> vocalNatural
        VocalPreset.ENHANCED -> vocalEnhanced
        VocalPreset.STUDIO_CRISP -> vocalStudioCrisp
    }

    fun vocalPresetDesc(preset: VocalPreset): String = when (preset) {
        VocalPreset.WARM -> vocalWarmDesc
        VocalPreset.NATURAL -> vocalNaturalDesc
        VocalPreset.ENHANCED -> vocalEnhancedDesc
        VocalPreset.STUDIO_CRISP -> vocalStudioCrispDesc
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

    // Minimalist main-list values without percentage parentheses
    fun subBassValueLabel(percent: Int): String = subBassPresetLabel(SubBassPreset.fromPercent(percent))
    fun surroundValueLabel(percent: Int): String = surroundPresetLabel(SurroundPreset.fromPercent(percent))
    fun vocalValueLabel(percent: Int): String = vocalPresetLabel(VocalPreset.fromPercent(percent))
}

val EnglishStrings = AppStrings(
    appBrandTitle = "AuraPod",
    appFullName = "AuraPod Pro",
    back = "Back",
    devices = "Devices",
    cancel = "Cancel",
    save = "Save",
    done = "Done",

    welcomeTitle = "Welcome to AuraPod",
    welcomeSubtitle = "Configure your sound experience for Aura fit D02",
    permNearbyTitle = "Nearby Devices",
    permNearbySubtitle = "Detect Aura fit D02 & live battery level",
    permAudioTitle = "Audio Processing",
    permAudioSubtitle = "Enable 3D Spatial & Sub-Bass tuning",
    permAnalyzerTitle = "Live Sound Analyzer",
    permAnalyzerSubtitle = "Real-time AI music genre adaptation",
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
    aiManagedFooter = "Sound tuning is managed automatically while AI Adaptive is active. Switch to Natural or 3D Spatial for manual adjustments.",
    subBassTitle = "Sub-Bass (Chest Thump)",
    subBassShortTitle = "Sub-Bass",
    surroundWidthTitle = "3D Surround Width",
    surroundShortTitle = "3D Surround",
    vocalClarityTitle = "Vocal Clarity",
    micBoostTitle = "Microphone Boost",
    deviceDetailsHeader = "DEVICE DETAILS",
    deviceNameLabel = "Device Name",
    audioCodecLabel = "Audio Codec",
    codecAacHighQuality = "AAC High Quality",
    codecSbcStandard = "SBC Standard",
    automaticConnectionLabel = "Automatic Connection",
    forgetThisDevice = "Forget This Device",
    forgetConfirmTitle = "Forget This Device?",
    forgetConfirmMessage = "AuraPod Pro will disconnect from this device and return to scanning mode.",
    forgetAction = "Forget Device",
    renameDeviceTitle = "Rename Device",
    renameDevicePlaceholder = "Enter headphone name",

    smartPresetsHeader = "SMART PRESETS",
    customFineTuningHeader = "CUSTOM FINE-TUNING",
    intensityLabel = "Intensity",
    micGainLabel = "Microphone Gain",
    sidetoneHeader = "VOICE MONITORING",
    sidetoneTitle = "Sidetone",
    sidetoneSubtitle = "Hear your own voice naturally during calls",
    subBassFooterDesc = "Sub-Bass controls low-frequency punch between 20 Hz and 80 Hz so kick drums and 808s feel full without muddying vocals.",
    surroundFooterDesc = "3D Surround Width expands stereo imaging around your head for a wider, concert-like spatial soundstage.",
    vocalFooterDesc = "Vocal Clarity lifts midrange speech and singing frequencies so lyrics, podcasts, and voices cut cleanly through dense mixes.",
    micFooterDesc = "Choose how aggressively your earbuds isolate speech from background noise, then fine-tune input gain for calls and voice notes.",

    subBassOff = "Off",
    subBassOffDesc = "Flat low end with zero bass enhancement",
    subBassBalanced = "Balanced",
    subBassBalancedDesc = "Clean, controlled bass for acoustic & everyday listening",
    subBassPunchy = "Punchy",
    subBassPunchyDesc = "Tight, energetic kick ideal for pop, R&B & 3D Weeknd",
    subBassDeep = "Deep Bass",
    subBassDeepDesc = "Heavy chest-thumping 808s tuned for Phonk & VannDa",
    subBassMax = "Max Thump",
    subBassMaxDesc = "Maximum low-end impact for bass-heavy club tracks",

    surroundStudio = "Studio",
    surroundStudioDesc = "Direct, intimate stereo monitoring with minimal reverb",
    surroundNatural = "Natural",
    surroundNaturalDesc = "Balanced open room feel suited for all genres",
    surroundWide = "Wide",
    surroundWideDesc = "Expanded surround stage with crisp instrument separation",
    surroundCinema = "Cinema 3D",
    surroundCinemaDesc = "Immersive 360° theatrical soundstage for movies & spatial mixes",

    vocalWarm = "Warm",
    vocalWarmDesc = "Smooth, relaxed upper-mids for fatigue-free long sessions",
    vocalNatural = "Natural",
    vocalNaturalDesc = "True-to-recording vocal balance across all instruments",
    vocalEnhanced = "Enhanced",
    vocalEnhancedDesc = "Forward, articulate vocals that stay clear over heavy bass",
    vocalStudioCrisp = "Studio Crisp",
    vocalStudioCrispDesc = "Maximum air and detail for podcasts & Vocal / Ji Mee tracks",

    micModeNormal = "Normal",
    micModeNormalDesc = "Balanced natural microphone pickup in quiet rooms",
    micModeClearVoice = "Clear Voice",
    micModeClearVoiceDesc = "Isolates speech and boosts vocal clarity on calls",
    micModeOutdoorEnc = "Outdoor ENC",
    micModeOutdoorEncDesc = "Strong wind and street traffic noise suppression",

    appSettingsTitle = "App Settings",
    appearanceThemeHeader = "APPEARANCE & THEME",
    appThemeLabel = "App Theme",
    oledDarkValue = "OLED Dark",
    accentColorLabel = "Accent Color",
    languageHeader = "LANGUAGE",
    languageLabel = "Language",
    languageEnglish = "English",
    languageEnglishSubtitle = "Default English interface",
    languageKhmer = "ភាសាខ្មែរ",
    languageKhmerShort = "ភាសាខ្មែរ",
    languageKhmerSubtitle = "ចំណុចប្រទាក់ភាសាខ្មែរ (Khmer)",
    languageFooterDesc = "Changes apply immediately across every screen, tuning sub-page, and dialog without restarting the app.",
    audioEngineHeader = "AUDIO ENGINE",
    forceAacHdLabel = "Force AAC HD Codec",
    backgroundServiceLabel = "Background Service",
    systemAndUpdatesHeader = "SYSTEM & UPDATES",
    checkForUpdatesLabel = "Check for Updates",
    checkingUpdatesStatus = "Checking for updates...",
    upToDateStatusTemplate = "AuraPod Pro v%s is up to date",
    offlineErrorStatus = "Offline — unable to reach GitHub",
    resetOnboardingLabel = "Reset Onboarding",
    settingsFooterTemplate = "AuraPod Pro • Designed for Aura fit D02 • v%s",

    updateRequiredTitle = "Software Update",
    updatePreviewBadge = "PREVIEW",
    updateSubtitle = "A newer version of AuraPod Pro is ready to download and install.",
    whatsNewHeader = "WHAT'S NEW",
    updateNowButton = "Download & Install",
    downloadingLabel = "Downloading update...",
    installUpdateButton = "Install Update",
    grantInstallPermissionButton = "Allow App Installs",
    installPermissionHint = "Enable \"Install unknown apps\" for AuraPod Pro to complete installation.",
    retryDownloadButton = "Try Again",
    exitPreviewButton = "Exit Preview",
    previewCompletedHint = "Preview download completed. No APK is installed in preview mode."
)

val KhmerStrings = AppStrings(
    appBrandTitle = "AuraPod",
    appFullName = "AuraPod Pro",
    back = "ត្រឡប់",
    devices = "ឧបករណ៍",
    cancel = "បោះបង់",
    save = "រក្សាទុក",
    done = "រួចរាល់",

    welcomeTitle = "សូមស្វាគមន៍មកកាន់ AuraPod",
    welcomeSubtitle = "កំណត់បទពិសោធន៍សំឡេងសម្រាប់ Aura fit D02",
    permNearbyTitle = "ឧបករណ៍នៅក្បែរ",
    permNearbySubtitle = "ស្វែងរក Aura fit D02 និងកម្រិតថ្មផ្ទាល់",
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
    aiAutoTuneSubtitle = "សម្របតាម VannDa, Phonk, The Weeknd ជាដើម",
    aiActivePrefix = "AI សកម្ម៖",
    aiTapToCycleHint = "ចុចប្តូរ",
    aiManagedFooter = "ការលៃតម្រូវសំឡេងត្រូវបានគ្រប់គ្រងដោយស្វ័យប្រវត្តិពេល AI សម្រប កំពុងដំណើរការ។ ប្តូរទៅ ធម្មជាតិ ឬ 3D Spatial ដើម្បីកំណត់ដោយខ្លួនឯង។",
    subBassTitle = "បាសជ្រៅ (Chest Thump)",
    subBassShortTitle = "បាសជ្រៅ",
    surroundWidthTitle = "ទទឹងសំឡេង 3D",
    surroundShortTitle = "សំឡេង 3D",
    vocalClarityTitle = "ភាពច្បាស់សំឡេងច្រៀង",
    micBoostTitle = "បង្កើនសំឡេងមីក្រូហ្វូន",
    deviceDetailsHeader = "ព័ត៌មានលម្អិតឧបករណ៍",
    deviceNameLabel = "ឈ្មោះឧបករណ៍",
    audioCodecLabel = "កូដិកសំឡេង",
    codecAacHighQuality = "AAC គុណភាពខ្ពស់",
    codecSbcStandard = "SBC ស្តង់ដារ",
    automaticConnectionLabel = "ភ្ជាប់ដោយស្វ័យប្រវត្តិ",
    forgetThisDevice = "បំភ្លេចឧបករណ៍នេះ",
    forgetConfirmTitle = "បំភ្លេចឧបករណ៍នេះមែនទេ?",
    forgetConfirmMessage = "AuraPod Pro នឹងផ្តាច់ការតភ្ជាប់ពីឧបករណ៍នេះ ហើយត្រឡប់ទៅអេក្រង់ស្វែងរកវិញ។",
    forgetAction = "បំភ្លេច",
    renameDeviceTitle = "ប្តូរឈ្មោះឧបករណ៍",
    renameDevicePlaceholder = "បញ្ចូលឈ្មោះកាសថ្មី",

    smartPresetsHeader = "ការកំណត់ឆ្លាតវៃ",
    customFineTuningHeader = "ការលៃតម្រូវដោយផ្ទាល់",
    intensityLabel = "កម្រិតខ្លាំង",
    micGainLabel = "កម្រិតសំឡេងមីក្រូហ្វូន",
    sidetoneHeader = "ការត្រួតពិនិត្យសំឡេង",
    sidetoneTitle = "Sidetone",
    sidetoneSubtitle = "ឮសំឡេងខ្លួនឯងបែបធម្មជាតិពេលហៅទូរសព្ទ",
    subBassFooterDesc = "Sub-Bass គ្រប់គ្រងសំឡេងបាសជ្រៅចន្លោះ 20 Hz ដល់ 80 Hz ឱ្យបុកណែនល្អដោយមិនបាំងសំឡេងច្រៀង។",
    surroundFooterDesc = "ទទឹងសំឡេង 3D ពង្រីកបរិយាកាសសំឡេងជុំវិញក្បាលឱ្យទូលាយដូចនៅក្នុងរោងប្រគំតន្ត្រី។",
    vocalFooterDesc = "ភាពច្បាស់សំឡេងច្រៀងជួយលើកសំឡេងនិយាយ និងទំនុកច្រៀងឱ្យច្បាស់ល្អទោះមានភ្លេងបាសខ្លាំង។",
    micFooterDesc = "ជ្រើសរើសរបៀបញែកសំឡេងនិយាយចេញពីសំឡេងរំខាន ហើយលៃតម្រូវកម្រិតមីក្រូហ្វូនតាមត្រូវការ។",

    subBassOff = "បិទ",
    subBassOffDesc = "សំឡេងដើមធម្មតា មិនបន្ថែមបាស",
    subBassBalanced = "មានតុល្យភាព",
    subBassBalancedDesc = "បាសស្រាលស្អាត សមសម្រាប់ស្តាប់ប្រចាំថ្ងៃ",
    subBassPunchy = "បុកណែន",
    subBassPunchyDesc = "បាសណែនរហ័ស សមសម្រាប់ Pop, R&B និង 3D Weeknd",
    subBassDeep = "បាសជ្រៅ",
    subBassDeepDesc = "បាស 808 ជ្រៅខ្លាំង សមសម្រាប់ Phonk និង VannDa",
    subBassMax = "បាសខ្លាំងបំផុត",
    subBassMaxDesc = "កម្លាំងបាសអតិបរមា សម្រាប់បទភ្លេងបាសធ្ងន់",

    surroundStudio = "ស្ទូឌីយោ",
    surroundStudioDesc = "សំឡេងត្រង់ច្បាស់បែបស្ទូឌីយោ មិនមានអេកូ",
    surroundNatural = "ធម្មជាតិ",
    surroundNaturalDesc = "ទំហំសំឡេងធម្មជាតិ សមសម្រាប់គ្រប់ប្រភេទភ្លេង",
    surroundWide = "ទូលាយ",
    surroundWideDesc = "ឆាកសំឡេងទូលាយ ញែកឧបករណ៍ភ្លេងបានច្បាស់",
    surroundCinema = "រោងភាពយន្ត 3D",
    surroundCinemaDesc = "បរិយាកាស 360° ជុំវិញខ្លួន សម្រាប់ភាពយន្ត និង 3D",

    vocalWarm = "កក់ក្តៅ",
    vocalWarmDesc = "សំឡេងទន់ស្រួលត្រចៀក សម្រាប់ស្តាប់បានយូរ",
    vocalNatural = "ធម្មជាតិ",
    vocalNaturalDesc = "តុល្យភាពសំឡេងច្រៀងតាមធម្មជាតិដើម",
    vocalEnhanced = "ច្បាស់ល្អ",
    vocalEnhancedDesc = "សំឡេងច្រៀងលេចធ្លោច្បាស់ ទោះបាសខ្លាំង",
    vocalStudioCrisp = "ច្បាស់ដូចស្ទូឌីយោ",
    vocalStudioCrispDesc = "លម្អិតច្បាស់បំផុត សម្រាប់ Podcast និង Vocal / Ji Mee",

    micModeNormal = "ធម្មតា",
    micModeNormalDesc = "ទទួលសំឡេងមីក្រូហ្វូនបែបធម្មជាតិក្នុងបន្ទប់ស្ងាត់",
    micModeClearVoice = "សំឡេងច្បាស់",
    micModeClearVoiceDesc = "ញែកសំឡេងនិយាយ និងបង្កើនភាពច្បាស់ពេលហៅ",
    micModeOutdoorEnc = "កាត់សំឡេងក្រៅ",
    micModeOutdoorEncDesc = "កាត់បន្ថយសំឡេងខ្យល់ និងសំឡេងរំខានតាមផ្លូវ",

    appSettingsTitle = "ការកំណត់កម្មវិធី",
    appearanceThemeHeader = "រូបរាង និងពណ៌",
    appThemeLabel = "ផ្ទៃកម្មវិធី",
    oledDarkValue = "OLED ខ្មៅ",
    accentColorLabel = "ពណ៌សង្កត់",
    languageHeader = "ភាសា",
    languageLabel = "ភាសា",
    languageEnglish = "English",
    languageEnglishSubtitle = "ចំណុចប្រទាក់ភាសាអង់គ្លេស",
    languageKhmer = "ភាសាខ្មែរ",
    languageKhmerShort = "ភាសាខ្មែរ",
    languageKhmerSubtitle = "ចំណុចប្រទាក់ភាសាខ្មែរ (Khmer)",
    languageFooterDesc = "ការប្តូរភាសានឹងអនុវត្តភ្លាមៗលើគ្រប់អេក្រង់ទាំងអស់ដោយមិនបាច់បិទបើកកម្មវិធីឡើងវិញទេ។",
    audioEngineHeader = "ម៉ាស៊ីនសំឡេង",
    forceAacHdLabel = "បង្ខំប្រើ AAC HD Codec",
    backgroundServiceLabel = "សេវាកម្មផ្ទៃក្រោយ",
    systemAndUpdatesHeader = "ប្រព័ន្ធ និងការអាប់ដេត",
    checkForUpdatesLabel = "ពិនិត្យរកការអាប់ដេត",
    checkingUpdatesStatus = "កំពុងពិនិត្យរកការអាប់ដេត...",
    upToDateStatusTemplate = "AuraPod Pro v%s គឺជាជំនាន់ចុងក្រោយបំផុត",
    offlineErrorStatus = "គ្មានអ៊ីនធឺណិត — មិនអាចភ្ជាប់ GitHub បានទេ",
    resetOnboardingLabel = "កំណត់ការចាប់ផ្តើមឡើងវិញ",
    settingsFooterTemplate = "AuraPod Pro • រចនាសម្រាប់ Aura fit D02 • v%s",

    updateRequiredTitle = "ការអាប់ដេតកម្មវិធី",
    updatePreviewBadge = "សាកល្បង",
    updateSubtitle = "មានកំណែថ្មីរបស់ AuraPod Pro រួចរាល់សម្រាប់ទាញយក និងដំឡើង។",
    whatsNewHeader = "អ្វីដែលថ្មី",
    updateNowButton = "ទាញយក និងដំឡើង",
    downloadingLabel = "កំពុងទាញយកការអាប់ដេត...",
    installUpdateButton = "ដំឡើងការអាប់ដេត",
    grantInstallPermissionButton = "អនុញ្ញាតការដំឡើងកម្មវិធី",
    installPermissionHint = "សូមបើក \"ដំឡើងកម្មវិធីមិនស្គាល់ប្រភព\" សម្រាប់ AuraPod Pro ដើម្បីបញ្ចប់។",
    retryDownloadButton = "សាកល្បងម្តងទៀត",
    exitPreviewButton = "ចាកចេញពីការសាកល្បង",
    previewCompletedHint = "ការសាកល្បងទាញយកបានបញ្ចប់។ មិនមានការដំឡើង APK ក្នុងរបៀបសាកល្បងទេ។"
)

fun stringsForLanguage(language: AppLanguage): AppStrings = when (language) {
    AppLanguage.ENGLISH -> EnglishStrings
    AppLanguage.KHMER -> KhmerStrings
}

val LocalAppStrings = staticCompositionLocalOf { EnglishStrings }
