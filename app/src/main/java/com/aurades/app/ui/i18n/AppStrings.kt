package com.aurades.app.ui.i18n

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import com.aurades.app.data.ActiveVoiceInputRoute
import com.aurades.app.data.AppLanguage
import com.aurades.app.data.FocusSoundOption
import com.aurades.app.data.MicBoostMode
import com.aurades.app.data.SleepTimerPreset
import com.aurades.app.data.SmartDistanceMicStatus
import com.aurades.app.data.SmartMicRoutingMode
import com.aurades.app.data.SoundMode
import com.aurades.app.data.SubBassPreset
import com.aurades.app.data.SurroundPreset
import com.aurades.app.data.UtilityHelpers
import com.aurades.app.data.VocalPreset
import kotlin.math.abs

@Immutable
data class BrowserUiStrings(
    // Connected Device Overview
    val connectedDeviceOverviewHeader: String,
    val openSoundControlsButton: String,
    val scanAndSwitchBluetoothLabel: String,

    // Floating Tab Switcher & Minimalist GeckoView Browser
    val tabBrowserLabel: String,
    val browserSearchPlaceholder: String,
    val browserQuickYouTube: String,
    val browserQuickTikTok: String,
    val browserQuickMovies: String,
    val browserQuickGoogle: String,
    val browserBookmarksHeader: String,
    val browserAddSiteButton: String,
    val browserAddSiteDialogTitle: String,
    val browserSiteNamePlaceholder: String,
    val browserSiteUrlPlaceholder: String,

    // Three-Dot Menu (⋮)
    val browserMenuDesktopSite: String,
    val browserMenuHistory: String,
    val browserMenuDownloads: String,
    val browserMenuExtensions: String,
    val browserMenuDevTools: String,
    val browserMenuAddBookmark: String,
    val browserMenuHome: String,
    val browserMenuClearCache: String,

    // History Overlay, Downloads, Kiwi Extensions Manager & Eruda DevTools
    val browserHistoryTitle: String,
    val browserHistorySearchPlaceholder: String,
    val browserHistoryClearAction: String,
    val browserHistoryClearConfirmTitle: String,
    val browserHistoryClearConfirmMessage: String,
    val browserHistoryEmptyLabel: String,
    val browserDownloadStartedLabel: String,
    val browserBookmarkSavedLabel: String,
    val browserCacheClearedLabel: String,
    val extensionsTitle: String,
    val extensionsDevModeLabel: String,
    val extensionsAddXpiZipButton: String,
    val extensionsLoadUnpackedButton: String,
    val extensionsUpdateButton: String,
    val extensionsUpdatingStatus: String,
    val extensionsUpdatedTemplate: String,
    val extensionsOptionsButton: String,
    val extensionsRemoveButton: String,
    val extensionsActiveBadge: String,
    val extensionsDisabledBadge: String,
    val extensionsEmptyLabel: String,
    val extensionsInstalledTemplate: String,
    val extensionsInstallFailedLabel: String,
    val extensionsUnpackedFailedLabel: String,
    val extensionsRemovedLabel: String,
    val extensionsRemoveConfirmTitle: String,
    val extensionsRemoveConfirmMessage: String,
    val devToolsInspectBadge: String,
    val devToolsEnabledToast: String,
    val devToolsDisabledToast: String,

    // Upgraded App Settings sections
    val deviceConnectivityHeader: String,
    val universalBluetoothLabel: String,
    val universalBluetoothSubtitle: String,
    val inAppBrowserHeader: String,
    val browserBgAudioLabel: String,
    val browserBgAudioSubtitle: String,
    val browserDesktopDefaultLabel: String,
    val browserDesktopDefaultSubtitle: String,
    val clearBrowserDataLabel: String,
    val clearBrowserDataConfirmTitle: String,
    val clearBrowserDataConfirmMessage: String,
    val clearBrowserDataAction: String,
    val browserDataClearedStatus: String,
    val batteryAndServiceHeader: String,
    val batteryUnrestrictedGuardLabel: String,
    val batteryUnrestrictedAllowedValue: String,
    val batteryUnrestrictedConfigureValue: String,
    val audioEngineAndSystemHeader: String
)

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
    val offValue: String,
    val resetLabel: String,

    // Screen 1: Single-Screen Strict OS-Verified Permission Gate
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
    val permGateSectionHeader: String,
    val permGateBluetoothTitle: String,
    val permGateBluetoothSubtitle: String,
    val permGateNotificationTitle: String,
    val permGateNotificationSubtitle: String,
    val permGateBatteryTitle: String,
    val permGateBatterySubtitle: String,
    val permGateAllowedBadge: String,
    val permGateRequiredBadge: String,
    val permGateAllowEnableButton: String,
    val permGateContinueButton: String,
    val permGateFooterHint: String,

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
    val connectedStatusOnly: String,
    val connectedBatteryTemplate: String,
    val soundModeHeader: String,
    val soundModeNatural: String,
    val soundModeSpatial: String,
    val soundModeAiAdaptive: String,
    val soundModeSubBass3d: String,
    val soundAndTuningHeader: String,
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

    // Utilities & Care Section + 4 Sub-Pages
    val utilitiesAndCareHeader: String,
    val safeVolumeTitle: String,
    val safeVolumeMaxTemplate: String,
    val safeVolumeToggleTitle: String,
    val safeVolumeToggleSubtitle: String,
    val safeVolumeLimitHeader: String,
    val safeVolumeLimitLabel: String,
    val safeVolumeBadgeSafe: String,
    val safeVolumeBadgeHigh: String,
    val safeVolumeFooterDesc: String,

    val sleepTimerTitle: String,
    val sleepTimerDurationHeader: String,
    val sleepTimer15Min: String,
    val sleepTimer30Min: String,
    val sleepTimer45Min: String,
    val sleepTimer1Hour: String,
    val sleepTimerActiveSubtitle: String,
    val sleepTimerPausedSubtitle: String,
    val sleepTimerPauseButton: String,
    val sleepTimerResumeButton: String,
    val sleepTimerCancelButton: String,
    val sleepTimerFooterDesc: String,

    val focusSoundsTitle: String,
    val focusSoundsShortTitle: String,
    val focusSoundsAmbientHeader: String,
    val focusSoundOffDesc: String,
    val focusSoundSoftRain: String,
    val focusSoundSoftRainDesc: String,
    val focusSoundDeepBrown: String,
    val focusSoundDeepBrownDesc: String,
    val focusSoundOcean: String,
    val focusSoundOceanDesc: String,
    val focusSoundNightBreeze: String,
    val focusSoundNightBreezeDesc: String,
    val focusSoundUploadedHeader: String,
    val focusSoundUploadButton: String,
    val focusSoundUploadHint: String,
    val focusSoundPreviewHeader: String,
    val focusSoundPlayingStatus: String,
    val focusSoundPausedStatus: String,
    val focusSoundVolumeLabel: String,
    val focusSoundFooterDesc: String,

    val balanceCleanerTitle: String,
    val balanceCleanerShortTitle: String,
    val balanceHeader: String,
    val balanceChannelLabel: String,
    val balanceCenter: String,
    val balanceLeftShort: String,
    val balanceRightShort: String,
    val balanceLeftFull: String,
    val balanceRightFull: String,
    val speakerCleanerHeader: String,
    val speakerCleanerTitle: String,
    val speakerCleanerReadyDesc: String,
    val speakerCleanerRunningTemplate: String,
    val speakerCleanerDoneDesc: String,
    val speakerCleanerStartButton: String,
    val speakerCleanerStopButton: String,
    val speakerCleanerCleaningBadge: String,
    val balanceCleanerFooterDesc: String,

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

    // Sub-Bass Presets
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

    // 3D Surround Presets
    val surroundStudio: String,
    val surroundStudioDesc: String,
    val surroundNatural: String,
    val surroundNaturalDesc: String,
    val surroundWide: String,
    val surroundWideDesc: String,
    val surroundCinema: String,
    val surroundCinemaDesc: String,

    // Vocal Clarity Presets
    val vocalWarm: String,
    val vocalWarmDesc: String,
    val vocalNatural: String,
    val vocalNaturalDesc: String,
    val vocalEnhanced: String,
    val vocalEnhancedDesc: String,
    val vocalStudioCrisp: String,
    val vocalStudioCrispDesc: String,

    // Microphone Boost Modes & Smart Distance Mic (Discord / Call Clear)
    val micModeNormal: String,
    val micModeNormalDesc: String,
    val micModeClearVoice: String,
    val micModeClearVoiceDesc: String,
    val micModeOutdoorEnc: String,
    val micModeOutdoorEncDesc: String,
    val smartMicHeader: String,
    val smartMicAutoTitle: String,
    val smartMicAutoDesc: String,
    val smartMicPhoneTitle: String,
    val smartMicPhoneDesc: String,
    val smartMicEarbudTitle: String,
    val smartMicEarbudDesc: String,
    val smartMicStatusNearPhone: String,
    val smartMicStatusAwayEarbud: String,
    val smartMicStatusPhoneLocked: String,
    val smartMicStatusEarbudLocked: String,
    val smartMicFooterDesc: String,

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
    val audioDiagnosticsLabel: String,
    val audioDiagnosticsHealthHeader: String,
    val audioDiagnosticsTerminalHeader: String,
    val audioDiagnosticsRefreshButton: String,
    val audioDiagnosticsCopyLogsButton: String,
    val audioDiagnosticsCopyAdbButton: String,
    val audioDiagnosticsCopiedLabel: String,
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
    val previewCompletedHint: String,

    // Nested browser, device overview & upgraded settings copy (keeps AppStrings below JVM 255-arg limit)
    val browser: BrowserUiStrings
) {
    fun soundModeLabel(mode: SoundMode): String = when (mode) {
        SoundMode.NATURAL -> soundModeNatural
        SoundMode.SPATIAL_3D -> soundModeSpatial
        SoundMode.AI_ADAPTIVE -> soundModeAiAdaptive
        SoundMode.SUB_BASS_3D -> soundModeSubBass3d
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

    fun smartMicModeLabel(mode: SmartMicRoutingMode): String = when (mode) {
        SmartMicRoutingMode.AUTO_DISTANCE -> smartMicAutoTitle
        SmartMicRoutingMode.PHONE_MIC -> smartMicPhoneTitle
        SmartMicRoutingMode.EARBUD_MIC -> smartMicEarbudTitle
    }

    fun smartMicModeDesc(mode: SmartMicRoutingMode): String = when (mode) {
        SmartMicRoutingMode.AUTO_DISTANCE -> smartMicAutoDesc
        SmartMicRoutingMode.PHONE_MIC -> smartMicPhoneDesc
        SmartMicRoutingMode.EARBUD_MIC -> smartMicEarbudDesc
    }

    fun smartMicLiveStatusLabel(status: SmartDistanceMicStatus): String = when (status.mode) {
        SmartMicRoutingMode.AUTO_DISTANCE -> if (status.activeRoute == ActiveVoiceInputRoute.PHONE_MIC) {
            smartMicStatusNearPhone
        } else {
            smartMicStatusAwayEarbud
        }

        SmartMicRoutingMode.PHONE_MIC -> smartMicStatusPhoneLocked
        SmartMicRoutingMode.EARBUD_MIC -> smartMicStatusEarbudLocked
    }

    fun sleepTimerPresetLabel(preset: SleepTimerPreset): String = when (preset) {
        SleepTimerPreset.OFF -> offValue
        SleepTimerPreset.MIN_15 -> sleepTimer15Min
        SleepTimerPreset.MIN_30 -> sleepTimer30Min
        SleepTimerPreset.MIN_45 -> sleepTimer45Min
        SleepTimerPreset.HOUR_1 -> sleepTimer1Hour
    }

    fun sleepTimerRowValue(preset: SleepTimerPreset, remainingSeconds: Int): String {
        if (preset == SleepTimerPreset.OFF || remainingSeconds <= 0) return offValue
        return UtilityHelpers.formatCountdown(remainingSeconds)
    }

    fun safeVolumeRowValue(enabled: Boolean, limitPercent: Int): String {
        return if (enabled) safeVolumeMaxTemplate.format(limitPercent) else offValue
    }

    fun focusSoundLabel(option: FocusSoundOption): String = when (option) {
        FocusSoundOption.OFF -> offValue
        FocusSoundOption.SOFT_RAIN -> focusSoundSoftRain
        FocusSoundOption.DEEP_BROWN_NOISE -> focusSoundDeepBrown
        FocusSoundOption.OCEAN_WAVES -> focusSoundOcean
        FocusSoundOption.NIGHT_BREEZE -> focusSoundNightBreeze
    }

    fun focusSoundDesc(option: FocusSoundOption): String = when (option) {
        FocusSoundOption.OFF -> focusSoundOffDesc
        FocusSoundOption.SOFT_RAIN -> focusSoundSoftRainDesc
        FocusSoundOption.DEEP_BROWN_NOISE -> focusSoundDeepBrownDesc
        FocusSoundOption.OCEAN_WAVES -> focusSoundOceanDesc
        FocusSoundOption.NIGHT_BREEZE -> focusSoundNightBreezeDesc
    }

    fun balanceRowValue(balance: Int, isCleaning: Boolean): String {
        if (isCleaning) return speakerCleanerCleaningBadge
        return when {
            balance == 0 -> balanceCenter
            balance < 0 -> "$balanceLeftShort ${abs(balance)}%"
            else -> "$balanceRightShort ${abs(balance)}%"
        }
    }

    fun balanceDetailedLabel(balance: Int): String = when {
        balance == 0 -> balanceCenter
        balance < 0 -> "$balanceLeftFull ${abs(balance)}%"
        else -> "$balanceRightFull ${abs(balance)}%"
    }

    // Minimalist main-list values without percentage parentheses
    fun subBassValueLabel(percent: Int): String = subBassPresetLabel(SubBassPreset.fromPercent(percent))
    fun surroundValueLabel(percent: Int): String = surroundPresetLabel(SurroundPreset.fromPercent(percent))
    fun vocalValueLabel(percent: Int): String = vocalPresetLabel(VocalPreset.fromPercent(percent))
}

val EnglishBrowserStrings = BrowserUiStrings(
    connectedDeviceOverviewHeader = "CONNECTED DEVICE",
    openSoundControlsButton = "Open Sound Controls",
    scanAndSwitchBluetoothLabel = "Bluetooth Devices",

    tabBrowserLabel = "Browser",
    browserSearchPlaceholder = "Search Google or type URL",
    browserQuickYouTube = "YouTube",
    browserQuickTikTok = "TikTok",
    browserQuickMovies = "Movies",
    browserQuickGoogle = "Google",
    browserBookmarksHeader = "BOOKMARKS",
    browserAddSiteButton = "Add Site",
    browserAddSiteDialogTitle = "Add Bookmark",
    browserSiteNamePlaceholder = "Site name (e.g. Twitch)",
    browserSiteUrlPlaceholder = "https://example.com",

    browserMenuDesktopSite = "Desktop Site",
    browserMenuHistory = "History",
    browserMenuDownloads = "Downloads",
    browserMenuExtensions = "Extensions",
    browserMenuDevTools = "Developer Tools (Inspect)",
    browserMenuAddBookmark = "Add to Bookmarks",
    browserMenuHome = "Home",
    browserMenuClearCache = "Clear Page Cache",

    browserHistoryTitle = "History",
    browserHistorySearchPlaceholder = "Search history",
    browserHistoryClearAction = "Clear History",
    browserHistoryClearConfirmTitle = "Clear Browsing History?",
    browserHistoryClearConfirmMessage = "Remove all locally saved browsing history entries.",
    browserHistoryEmptyLabel = "No browsing history yet",
    browserDownloadStartedLabel = "Download started",
    browserBookmarkSavedLabel = "Added to Bookmarks",
    browserCacheClearedLabel = "Page cache cleared",
    extensionsTitle = "Extensions",
    extensionsDevModeLabel = "Developer mode",
    extensionsAddXpiZipButton = "+ (from .xpi / .zip)",
    extensionsLoadUnpackedButton = "Load unpacked",
    extensionsUpdateButton = "Update",
    extensionsUpdatingStatus = "Checking for extension updates...",
    extensionsUpdatedTemplate = "Checked %d • Updated %d",
    extensionsOptionsButton = "Options",
    extensionsRemoveButton = "Remove",
    extensionsActiveBadge = "Active",
    extensionsDisabledBadge = "Off",
    extensionsEmptyLabel = "No extensions installed yet",
    extensionsInstalledTemplate = "Installed %s ✓",
    extensionsInstallFailedLabel = "Unable to install extension package",
    extensionsUnpackedFailedLabel = "Folder must contain a valid manifest.json",
    extensionsRemovedLabel = "Extension removed",
    extensionsRemoveConfirmTitle = "Remove Extension?",
    extensionsRemoveConfirmMessage = "This will uninstall the extension from AuraPod Browser.",
    devToolsInspectBadge = "Inspect",
    devToolsEnabledToast = "Developer Tools active",
    devToolsDisabledToast = "Developer Tools closed",

    deviceConnectivityHeader = "DEVICE CONNECTIVITY",
    universalBluetoothLabel = "Universal Bluetooth Devices",
    universalBluetoothSubtitle = "Detect & control any connected Bluetooth headphones or earbuds",
    inAppBrowserHeader = "IN-APP BROWSER",
    browserBgAudioLabel = "Browser Background Audio",
    browserBgAudioSubtitle = "Keep YouTube & web audio playing when screen is locked",
    browserDesktopDefaultLabel = "Desktop Mode Default",
    browserDesktopDefaultSubtitle = "Open websites in full PC Desktop view by default",
    clearBrowserDataLabel = "Clear Browser Cache & Cookies",
    clearBrowserDataConfirmTitle = "Clear Browser Data?",
    clearBrowserDataConfirmMessage = "This removes cached web files, site storage, and saved logins inside the In-App Browser.",
    clearBrowserDataAction = "Clear Data",
    browserDataClearedStatus = "Cleared ✓",
    batteryAndServiceHeader = "BATTERY & BACKGROUND SERVICE",
    batteryUnrestrictedGuardLabel = "Battery Unrestricted Guard",
    batteryUnrestrictedAllowedValue = "Unrestricted ✓",
    batteryUnrestrictedConfigureValue = "Configure",
    audioEngineAndSystemHeader = "AUDIO ENGINE & SYSTEM"
)

val KhmerBrowserStrings = BrowserUiStrings(
    connectedDeviceOverviewHeader = "ឧបករណ៍ដែលបានភ្ជាប់",
    openSoundControlsButton = "បើកការគ្រប់គ្រងសំឡេង",
    scanAndSwitchBluetoothLabel = "ឧបករណ៍ Bluetooth",

    tabBrowserLabel = "កម្មវិធីរុករក",
    browserSearchPlaceholder = "ស្វែងរក Google ឬវាយអាសយដ្ឋាន URL",
    browserQuickYouTube = "YouTube",
    browserQuickTikTok = "TikTok",
    browserQuickMovies = "ភាពយន្ត",
    browserQuickGoogle = "Google",
    browserBookmarksHeader = "គេហទំព័រចូលចិត្ត",
    browserAddSiteButton = "បន្ថែមគេហទំព័រ",
    browserAddSiteDialogTitle = "បន្ថែមគេហទំព័រចូលចិត្ត",
    browserSiteNamePlaceholder = "ឈ្មោះគេហទំព័រ",
    browserSiteUrlPlaceholder = "https://example.com",

    browserMenuDesktopSite = "គេហទំព័រកុំព្យូទ័រ",
    browserMenuHistory = "ប្រវត្តិរុករក",
    browserMenuDownloads = "ការទាញយក",
    browserMenuExtensions = "កម្មវិធីបន្ថែម (Extensions)",
    browserMenuDevTools = "Developer Tools (Inspect)",
    browserMenuAddBookmark = "រក្សាទុកគេហទំព័រ",
    browserMenuHome = "ទំព័រដើម",
    browserMenuClearCache = "សម្អាតឃ្លាំងសម្ងាត់ទំព័រ",

    browserHistoryTitle = "ប្រវត្តិរុករក",
    browserHistorySearchPlaceholder = "ស្វែងរកប្រវត្តិ",
    browserHistoryClearAction = "សម្អាតប្រវត្តិ",
    browserHistoryClearConfirmTitle = "សម្អាតប្រវត្តិរុករកមែនទេ?",
    browserHistoryClearConfirmMessage = "លុបប្រវត្តិគេហទំព័រទាំងអស់ដែលបានរក្សាទុក។",
    browserHistoryEmptyLabel = "មិនទាន់មានប្រវត្តិរុករកទេ",
    browserDownloadStartedLabel = "បានចាប់ផ្តើមទាញយក",
    browserBookmarkSavedLabel = "បានរក្សាទុកគេហទំព័រ",
    browserCacheClearedLabel = "បានសម្អាតឃ្លាំងសម្ងាត់ទំព័រ",
    extensionsTitle = "Extensions",
    extensionsDevModeLabel = "Developer mode",
    extensionsAddXpiZipButton = "+ (ពី .xpi / .zip)",
    extensionsLoadUnpackedButton = "Load unpacked",
    extensionsUpdateButton = "អាប់ដេត",
    extensionsUpdatingStatus = "កំពុងពិនិត្យការអាប់ដេត...",
    extensionsUpdatedTemplate = "បានពិនិត្យ %d • អាប់ដេត %d",
    extensionsOptionsButton = "ការកំណត់",
    extensionsRemoveButton = "លុបចេញ",
    extensionsActiveBadge = "សកម្ម",
    extensionsDisabledBadge = "បិទ",
    extensionsEmptyLabel = "មិនទាន់មាន Extension ដំឡើងទេ",
    extensionsInstalledTemplate = "បានដំឡើង %s ✓",
    extensionsInstallFailedLabel = "មិនអាចដំឡើងឯកសារ Extension បានទេ",
    extensionsUnpackedFailedLabel = "ថតត្រូវតែមានឯកសារ manifest.json ត្រឹមត្រូវ",
    extensionsRemovedLabel = "បានលុប Extension ចេញ",
    extensionsRemoveConfirmTitle = "លុប Extension មែនទេ?",
    extensionsRemoveConfirmMessage = "សកម្មភាពនេះនឹងលុប Extension ចេញពី AuraPod Browser។",
    devToolsInspectBadge = "Inspect",
    devToolsEnabledToast = "បានបើក Developer Tools",
    devToolsDisabledToast = "បានបិទ Developer Tools",

    deviceConnectivityHeader = "ការតភ្ជាប់ឧបករណ៍",
    universalBluetoothLabel = "ឧបករណ៍ Bluetooth ទូទៅ",
    universalBluetoothSubtitle = "ស្វែងរក និងគ្រប់គ្រងកាស Bluetooth ណាមួយដែលបានភ្ជាប់",
    inAppBrowserHeader = "កម្មវិធីរុករកក្នុងកម្មវិធី",
    browserBgAudioLabel = "សំឡេងផ្ទៃក្រោយកម្មវិធីរុករក",
    browserBgAudioSubtitle = "រក្សាសំឡេង YouTube និងគេហទំព័រឱ្យនៅតែចាក់ពេលបិទអេក្រង់",
    browserDesktopDefaultLabel = "របៀបកុំព្យូទ័រតាមលំនាំដើម",
    browserDesktopDefaultSubtitle = "បើកគេហទំព័រក្នុងទម្រង់កុំព្យូទ័រដោយស្វ័យប្រវត្តិ",
    clearBrowserDataLabel = "សម្អាតឃ្លាំងសម្ងាត់ និង Cookies",
    clearBrowserDataConfirmTitle = "សម្អាតទិន្នន័យកម្មវិធីរុករក?",
    clearBrowserDataConfirmMessage = "សកម្មភាពនេះនឹងលុបឃ្លាំងសម្ងាត់ ទិន្នន័យគេហទំព័រ និងការចូលគណនីដែលបានរក្សាទុក។",
    clearBrowserDataAction = "សម្អាតទិន្នន័យ",
    browserDataClearedStatus = "បានសម្អាត ✓",
    batteryAndServiceHeader = "ថ្ម និងសេវាកម្មផ្ទៃក្រោយ",
    batteryUnrestrictedGuardLabel = "ការពារថ្មគ្មានដែនកំណត់",
    batteryUnrestrictedAllowedValue = "គ្មានដែនកំណត់ ✓",
    batteryUnrestrictedConfigureValue = "កំណត់រចនាសម្ព័ន្ធ",
    audioEngineAndSystemHeader = "ម៉ាស៊ីនសំឡេង និងប្រព័ន្ធ"
)

val EnglishStrings = AppStrings(
    appBrandTitle = "AuraPod",
    appFullName = "AuraPod Pro",
    back = "Back",
    devices = "Devices",
    cancel = "Cancel",
    save = "Save",
    done = "Done",
    offValue = "Off",
    resetLabel = "Reset",

    welcomeTitle = "Welcome to AuraPod",
    welcomeSubtitle = "Configure your sound experience for Aura fit D02",
    permNearbyTitle = "Nearby Devices",
    permNearbySubtitle = "Detect Aura fit D02 & live battery level",
    permAudioTitle = "Audio Processing",
    permAudioSubtitle = "Enable 3D Spatial & Sub-Bass tuning",
    permAnalyzerTitle = "Live Sound Analyzer",
    permAnalyzerSubtitle = "Real-time AI music genre adaptation",
    allowAndContinue = "Allow & Enable",
    permissionsSectionHint = "REQUIRED PERMISSIONS",
    permGateSectionHeader = "REQUIRED PERMISSIONS",
    permGateBluetoothTitle = "Nearby Devices (Bluetooth)",
    permGateBluetoothSubtitle = "Detect Monster Aura fit D02 & live battery percentage",
    permGateNotificationTitle = "Live Status Notification",
    permGateNotificationSubtitle = "Show active Sound Mode only while earbuds are connected",
    permGateBatteryTitle = "Unrestricted Background Audio",
    permGateBatterySubtitle = "Keep AirPods Pro 3 DSP active with screen off on Android 15",
    permGateAllowedBadge = "Allowed ✓",
    permGateRequiredBadge = "Required",
    permGateAllowEnableButton = "Allow & Enable",
    permGateContinueButton = "Continue to AuraPod",
    permGateFooterHint = "All three system permissions are verified directly with Android before unlocking AuraPod Pro.",

    noHeadphonesConnected = "No Headphones Connected",
    openCaseSubtitle = "Open your charging case or connect via Bluetooth",
    scanningForDevices = "Scanning for devices...",
    pairedDevicesHeader = "PAIRED DEVICES",
    lastPairedPrefix = "Last paired",
    connect = "Connect",
    connecting = "Connecting...",
    previewDemoMode = "Preview Demo Mode",

    connectedStatusOnly = "Connected",
    connectedBatteryTemplate = "Connected • %d%% Battery",
    soundModeHeader = "SOUND MODE",
    soundModeNatural = "Natural",
    soundModeSpatial = "3D Spatial",
    soundModeAiAdaptive = "AI Adaptive",
    soundModeSubBass3d = "Sub-Bass 3D",
    soundAndTuningHeader = "SOUND & TUNING",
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

    utilitiesAndCareHeader = "UTILITIES & CARE",
    safeVolumeTitle = "Safe Volume Limiter",
    safeVolumeMaxTemplate = "%d%% Max",
    safeVolumeToggleTitle = "Limit Maximum Volume",
    safeVolumeToggleSubtitle = "Protect hearing during extended listening sessions",
    safeVolumeLimitHeader = "MAXIMUM OUTPUT CEILING",
    safeVolumeLimitLabel = "Volume Ceiling",
    safeVolumeBadgeSafe = "Safe Listening Level",
    safeVolumeBadgeHigh = "High Output Level",
    safeVolumeFooterDesc = "Caps peak earbud output between 70% and 100% to help prevent listening fatigue and protect long-term hearing health.",

    sleepTimerTitle = "Sleep Timer",
    sleepTimerDurationHeader = "TIMER DURATION",
    sleepTimer15Min = "15 min",
    sleepTimer30Min = "30 min",
    sleepTimer45Min = "45 min",
    sleepTimer1Hour = "1 hour",
    sleepTimerActiveSubtitle = "Audio will pause automatically when timer ends",
    sleepTimerPausedSubtitle = "Countdown paused",
    sleepTimerPauseButton = "Pause",
    sleepTimerResumeButton = "Resume",
    sleepTimerCancelButton = "Cancel Timer",
    sleepTimerFooterDesc = "Ideal for falling asleep to music, podcasts, or focus sounds without draining your Aura fit D02 battery overnight.",

    focusSoundsTitle = "Background Focus Sounds",
    focusSoundsShortTitle = "Focus Sounds",
    focusSoundsAmbientHeader = "OFFLINE AMBIENT SOUNDS",
    focusSoundOffDesc = "No ambient background layer active",
    focusSoundSoftRain = "Soft Rain",
    focusSoundSoftRainDesc = "Warm, low-pass rainfall with zero static hiss",
    focusSoundDeepBrown = "Deep Brown Noise",
    focusSoundDeepBrownDesc = "Velvety low-frequency rumble for deep focus & sleep",
    focusSoundOcean = "Ocean Waves",
    focusSoundOceanDesc = "Silky rhythmic coastal surf for calm relaxation",
    focusSoundNightBreeze = "Night Breeze",
    focusSoundNightBreezeDesc = "Gentle stereo wind drifting softly through night pines",
    focusSoundUploadedHeader = "MY UPLOADED SOUNDS",
    focusSoundUploadButton = "Add Audio File",
    focusSoundUploadHint = "Import MP3, WAV, M4A, OGG, or FLAC tracks for seamless looping",
    focusSoundPreviewHeader = "AMBIENT PREVIEW",
    focusSoundPlayingStatus = "Preview Playing • Offline",
    focusSoundPausedStatus = "Preview Paused",
    focusSoundVolumeLabel = "Ambient Level",
    focusSoundFooterDesc = "Offline ambient previews let you layer calming textures underneath calls, reading, or deep work sessions.",

    balanceCleanerTitle = "Audio Balance & Speaker Cleaner",
    balanceCleanerShortTitle = "Balance & Cleaner",
    balanceHeader = "LEFT / RIGHT AUDIO BALANCE",
    balanceChannelLabel = "Stereo Balance",
    balanceCenter = "Center",
    balanceLeftShort = "L",
    balanceRightShort = "R",
    balanceLeftFull = "Left",
    balanceRightFull = "Right",
    speakerCleanerHeader = "SPEAKER CLEANER",
    speakerCleanerTitle = "165 Hz Acoustic Pulse",
    speakerCleanerReadyDesc = "Uses low-frequency vibration waves to help clear dust and moisture from earbud mesh grilles.",
    speakerCleanerRunningTemplate = "Emitting cleaning wave • %ds remaining",
    speakerCleanerDoneDesc = "Acoustic cleaning cycle complete. Wipe speaker mesh gently with a dry cloth.",
    speakerCleanerStartButton = "Eject Dust & Moisture",
    speakerCleanerStopButton = "Stop Cleaning",
    speakerCleanerCleaningBadge = "Cleaning",
    balanceCleanerFooterDesc = "Remove earbuds from your ears before running the acoustic speaker cleaner for best moisture and lint ejection.",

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
    smartMicHeader = "SMART DISTANCE MIC (DISCORD / CALL CLEAR)",
    smartMicAutoTitle = "Auto (Distance)",
    smartMicAutoDesc = "Phone mic near phone (<1.5m), switches to earbud mic when away (>2m)",
    smartMicPhoneTitle = "Phone Mic",
    smartMicPhoneDesc = "Always use phone bottom mic for crisp Discord & gaming calls",
    smartMicEarbudTitle = "Earbud Mic",
    smartMicEarbudDesc = "Always use Monster Aura fit D02 microphone during voice calls",
    smartMicStatusNearPhone = "Near Phone • Phone Mic Active",
    smartMicStatusAwayEarbud = "Away • Earbud Mic Active",
    smartMicStatusPhoneLocked = "Phone Mic Active",
    smartMicStatusEarbudLocked = "Earbud Mic Active",
    smartMicFooterDesc = "Keeps call audio in your earbuds while routing voice input to your phone's crisp bottom mic for Discord Krisp AI, Messenger, Telegram, and gaming.",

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
    audioDiagnosticsLabel = "Audio Engine Diagnostics",
    audioDiagnosticsHealthHeader = "ENGINE HEALTH CHECK",
    audioDiagnosticsTerminalHeader = "LIVE DIAGNOSTIC TERMINAL",
    audioDiagnosticsRefreshButton = "Refresh",
    audioDiagnosticsCopyLogsButton = "Copy Logs",
    audioDiagnosticsCopyAdbButton = "Copy ADB Command",
    audioDiagnosticsCopiedLabel = "Copied",
    resetOnboardingLabel = "Run Setup Wizard",
    settingsFooterTemplate = "AuraPod Pro • Designed for Aura fit D02 • v%s",

    updateRequiredTitle = "Software Update",
    updatePreviewBadge = "PREVIEW",
    updateSubtitle = "A newer version of AuraPod Pro is ready to download and install.",
    whatsNewHeader = "WHAT'S NEW",
    updateNowButton = "Download Update",
    downloadingLabel = "Downloading update...",
    installUpdateButton = "Install Now",
    grantInstallPermissionButton = "Allow App Installs",
    installPermissionHint = "Enable \"Install unknown apps\" for AuraPod Pro to complete installation.",
    retryDownloadButton = "Try Again",
    exitPreviewButton = "Exit Preview",
    previewCompletedHint = "Preview download completed. No APK is installed in preview mode.",
    browser = EnglishBrowserStrings
)

val KhmerStrings = AppStrings(
    appBrandTitle = "AuraPod",
    appFullName = "AuraPod Pro",
    back = "ត្រឡប់",
    devices = "ឧបករណ៍",
    cancel = "បោះបង់",
    save = "រក្សាទុក",
    done = "រួចរាល់",
    offValue = "បិទ",
    resetLabel = "កំណត់ដើម",

    welcomeTitle = "សូមស្វាគមន៍មកកាន់ AuraPod",
    welcomeSubtitle = "កំណត់បទពិសោធន៍សំឡេងសម្រាប់ Aura fit D02",
    permNearbyTitle = "ឧបករណ៍នៅក្បែរ",
    permNearbySubtitle = "ស្វែងរក Aura fit D02 និងកម្រិតថ្មផ្ទាល់",
    permAudioTitle = "ដំណើរការសំឡេង",
    permAudioSubtitle = "បើកសំឡេង 3D Spatial និងការលៃតម្រូវ Sub-Bass",
    permAnalyzerTitle = "ឧបករណ៍វិភាគសំឡេងផ្ទាល់",
    permAnalyzerSubtitle = "AI សម្របប្រភេទភ្លេងដោយស្វ័យប្រវត្តិ",
    allowAndContinue = "អនុញ្ញាត និងបើកប្រើ",
    permissionsSectionHint = "ការអនុញ្ញាតចាំបាច់",
    permGateSectionHeader = "ការអនុញ្ញាតចាំបាច់",
    permGateBluetoothTitle = "ឧបករណ៍នៅក្បែរ (Bluetooth)",
    permGateBluetoothSubtitle = "ស្វែងរក Monster Aura fit D02 និងកម្រិតថ្មផ្ទាល់",
    permGateNotificationTitle = "ការជូនដំណឹងស្ថានភាពផ្ទាល់",
    permGateNotificationSubtitle = "បង្ហាញរបៀបសំឡេងតែពេលភ្ជាប់កាសប៉ុណ្ណោះ",
    permGateBatteryTitle = "សំឡេងផ្ទៃក្រោយគ្មានដែនកំណត់",
    permGateBatterySubtitle = "រក្សា AirPods Pro 3 DSP ឱ្យដំណើរការពេលបិទអេក្រង់លើ Android 15",
    permGateAllowedBadge = "បានអនុញ្ញាត ✓",
    permGateRequiredBadge = "ចាំបាច់",
    permGateAllowEnableButton = "អនុញ្ញាត និងបើកប្រើ",
    permGateContinueButton = "បន្តទៅកាន់ AuraPod",
    permGateFooterHint = "ការអនុញ្ញាតទាំង ៣ ត្រូវបានផ្ទៀងផ្ទាត់ផ្ទាល់ជាមួយប្រព័ន្ធ Android មុនពេលដោះសោ AuraPod Pro។",

    noHeadphonesConnected = "មិនមានកាសតភ្ជាប់ទេ",
    openCaseSubtitle = "បើកប្រអប់សាកថ្ម ឬភ្ជាប់តាមរយៈ Bluetooth",
    scanningForDevices = "កំពុងស្វែងរកឧបករណ៍...",
    pairedDevicesHeader = "ឧបករណ៍ដែលបានផ្គូផ្គង",
    lastPairedPrefix = "ភ្ជាប់ចុងក្រោយ",
    connect = "ភ្ជាប់",
    connecting = "កំពុងភ្ជាប់...",
    previewDemoMode = "សាកល្បងមុខងារគំរូ",

    connectedStatusOnly = "បានភ្ជាប់",
    connectedBatteryTemplate = "បានភ្ជាប់ • ថ្ម %d%%",
    soundModeHeader = "របៀបសំឡេង",
    soundModeNatural = "ធម្មជាតិ",
    soundModeSpatial = "3D Spatial",
    soundModeAiAdaptive = "AI សម្រប",
    soundModeSubBass3d = "Sub-Bass 3D",
    soundAndTuningHeader = "សំឡេង និងការលៃតម្រូវ",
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

    utilitiesAndCareHeader = "ឧបករណ៍ជំនួយ និងការថែទាំ",
    safeVolumeTitle = "កំណត់កម្រិតសំឡេងសុវត្ថិភាព",
    safeVolumeMaxTemplate = "អតិបរមា %d%%",
    safeVolumeToggleTitle = "បើកការកំណត់សំឡេងអតិបរមា",
    safeVolumeToggleSubtitle = "ការពារត្រចៀកពេលស្តាប់រយៈពេលយូរ",
    safeVolumeLimitHeader = "កម្រិតសំឡេងអតិបរមា",
    safeVolumeLimitLabel = "កម្រិតកំណត់",
    safeVolumeBadgeSafe = "កម្រិតសុវត្ថិភាពត្រចៀក",
    safeVolumeBadgeHigh = "កម្រិតសំឡេងខ្លាំង",
    safeVolumeFooterDesc = "កំណត់សំឡេងអតិបរមាចន្លោះ 70% ដល់ 100% ដើម្បីការពារសុខភាពត្រចៀក និងកាត់បន្ថយការឈឺត្រចៀក។",

    sleepTimerTitle = "ម៉ោងកំណត់គេង",
    sleepTimerDurationHeader = "រយៈពេលកំណត់",
    sleepTimer15Min = "15 នាទី",
    sleepTimer30Min = "30 នាទី",
    sleepTimer45Min = "45 នាទី",
    sleepTimer1Hour = "1 ម៉ោង",
    sleepTimerActiveSubtitle = "សំឡេងនឹងផ្អាកដោយស្វ័យប្រវត្តិពេលអស់ម៉ោង",
    sleepTimerPausedSubtitle = "បានផ្អាកការរាប់ថយក្រោយ",
    sleepTimerPauseButton = "ផ្អាក",
    sleepTimerResumeButton = "បន្ត",
    sleepTimerCancelButton = "បោះបង់ម៉ោង",
    sleepTimerFooterDesc = "ស័ក្តិសមសម្រាប់ការស្តាប់ភ្លេង ឬ Podcast មុនពេលគេង ដើម្បីសន្សំសំចៃថ្ម Aura fit D02។",

    focusSoundsTitle = "សំឡេងផ្តោតអារម្មណ៍ផ្ទៃក្រោយ",
    focusSoundsShortTitle = "សំឡេងផ្តោតអារម្មណ៍",
    focusSoundsAmbientHeader = "សំឡេងធម្មជាតិក្រៅបណ្តាញ",
    focusSoundOffDesc = "មិនមានសំឡេងផ្ទៃក្រោយសកម្មទេ",
    focusSoundSoftRain = "ភ្លៀងធ្លាក់ទន់ៗ",
    focusSoundSoftRainDesc = "សំឡេងភ្លៀងកក់ក្តៅ គ្មានសំឡេងរំខានស្រួយ",
    focusSoundDeepBrown = "Deep Brown Noise",
    focusSoundDeepBrownDesc = "សំឡេងប្រេកង់ទាបទន់ភ្លន់ សម្រាប់ការផ្តោតអារម្មណ៍ និងគេង",
    focusSoundOcean = "រលកសមុទ្រ",
    focusSoundOceanDesc = "សំឡេងរលកសមុទ្របក់បោក សម្រាប់ការសម្រាក",
    focusSoundNightBreeze = "ខ្យល់រាត្រី",
    focusSoundNightBreezeDesc = "សំឡេងខ្យល់បក់ល្វើយៗពេលយប់ ជួយឱ្យស្ងប់អារម្មណ៍",
    focusSoundUploadedHeader = "សំឡេងដែលបានបង្ហោះផ្ទាល់ខ្លួន",
    focusSoundUploadButton = "បន្ថែមឯកសារសំឡេង",
    focusSoundUploadHint = "ជ្រើសរើសឯកសារ MP3, WAV, M4A, OGG ឬ FLAC ដើម្បីចាក់វិលជុំ",
    focusSoundPreviewHeader = "សាកល្បងសំឡេងផ្ទៃក្រោយ",
    focusSoundPlayingStatus = "កំពុងចាក់សាកល្បង • ក្រៅបណ្តាញ",
    focusSoundPausedStatus = "បានផ្អាកការសាកល្បង",
    focusSoundVolumeLabel = "កម្រិតសំឡេងផ្ទៃក្រោយ",
    focusSoundFooterDesc = "សាកល្បងសំឡេងធម្មជាតិក្រៅបណ្តាញ ដើម្បីជួយផ្តោតអារម្មណ៍ពេលអាន ឬធ្វើការ។",

    balanceCleanerTitle = "តុល្យភាពសំឡេង និងសម្អាតឧបករណ៍បំពង",
    balanceCleanerShortTitle = "តុល្យភាព និងសម្អាត",
    balanceHeader = "តុល្យភាពសំឡេង ឆ្វេង / ស្តាំ",
    balanceChannelLabel = "តុល្យភាពឆានែល",
    balanceCenter = "កណ្តាល",
    balanceLeftShort = "ឆ្វេង",
    balanceRightShort = "ស្តាំ",
    balanceLeftFull = "ឆ្វេង",
    balanceRightFull = "ស្តាំ",
    speakerCleanerHeader = "មុខងារសម្អាតឧបករណ៍បំពងសំឡេង",
    speakerCleanerTitle = "រលកសំឡេង 165 Hz",
    speakerCleanerReadyDesc = "ប្រើរលករំញ័រប្រេកង់ទាបដើម្បីជួយដេញធូលី និងសំណើមចេញពីសំណាញ់កាស។",
    speakerCleanerRunningTemplate = "កំពុងបញ្ចេញរលកសម្អាត • នៅសល់ %ds",
    speakerCleanerDoneDesc = "ការសម្អាតបានបញ្ចប់។ សូមជូតសំណាញ់កាសថ្នមៗដោយក្រណាត់ស្ងួត។",
    speakerCleanerStartButton = "បញ្ចេញធូលី និងសំណើម",
    speakerCleanerStopButton = "បញ្ឈប់ការសម្អាត",
    speakerCleanerCleaningBadge = "កំពុងសម្អាត",
    balanceCleanerFooterDesc = "សូមដោះកាសចេញពីត្រចៀកមុនពេលចុចសម្អាត ដើម្បីទទួលបានប្រសិទ្ធភាពខ្ពស់បំផុត។",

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
    smartMicHeader = "មីក្រូហ្វូនឆ្លាតវៃតាមចម្ងាយ (DISCORD / CALL)",
    smartMicAutoTitle = "ស្វ័យប្រវត្តិ (តាមចម្ងាយ)",
    smartMicAutoDesc = "ប្រើមីក្រូហ្វូនទូរសព្ទពេលនៅជិត (<1.5m) និងប្តូរទៅកាសពេលដើរឆ្ងាយ (>2m)",
    smartMicPhoneTitle = "មីក្រូហ្វូនទូរសព្ទ",
    smartMicPhoneDesc = "ប្រើមីក្រូហ្វូនទូរសព្ទជានិច្ច សម្រាប់ Discord និងហ្គេមច្បាស់ល្អ",
    smartMicEarbudTitle = "មីក្រូហ្វូនកាស",
    smartMicEarbudDesc = "ប្រើមីក្រូហ្វូន Monster Aura fit D02 ជានិច្ចពេលហៅសំឡេង",
    smartMicStatusNearPhone = "នៅជិតទូរសព្ទ • កំពុងប្រើមីក្រូហ្វូនទូរសព្ទ",
    smartMicStatusAwayEarbud = "នៅឆ្ងាយ • កំពុងប្រើមីក្រូហ្វូនកាស",
    smartMicStatusPhoneLocked = "កំពុងប្រើមីក្រូហ្វូនទូរសព្ទ",
    smartMicStatusEarbudLocked = "កំពុងប្រើមីក្រូហ្វូនកាស",
    smartMicFooterDesc = "រក្សាសំឡេងហៅក្នុងកាស ខណៈបញ្ជូនសំឡេងនិយាយតាមមីក្រូហ្វូនទូរសព្ទសម្រាប់ Discord Krisp AI, Messenger, Telegram និងហ្គេម។",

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
    audioDiagnosticsLabel = "ការពិនិត្យម៉ាស៊ីនសំឡេង",
    audioDiagnosticsHealthHeader = "ស្ថានភាពសុខភាពម៉ាស៊ីនសំឡេង",
    audioDiagnosticsTerminalHeader = "កំណត់ហេតុផ្ទាល់ (TERMINAL)",
    audioDiagnosticsRefreshButton = "ធ្វើបច្ចុប្បន្នភាព",
    audioDiagnosticsCopyLogsButton = "ចម្លងកំណត់ហេតុ",
    audioDiagnosticsCopyAdbButton = "ចម្លងពាក្យបញ្ជា ADB",
    audioDiagnosticsCopiedLabel = "បានចម្លង",
    resetOnboardingLabel = "ដំណើរការការណែនាំដំឡើងឡើងវិញ",
    settingsFooterTemplate = "AuraPod Pro • រចនាសម្រាប់ Aura fit D02 • v%s",

    updateRequiredTitle = "ការអាប់ដេតកម្មវិធី",
    updatePreviewBadge = "សាកល្បង",
    updateSubtitle = "មានកំណែថ្មីរបស់ AuraPod Pro រួចរាល់សម្រាប់ទាញយក និងដំឡើង។",
    whatsNewHeader = "អ្វីដែលថ្មី",
    updateNowButton = "ទាញយកការអាប់ដេត",
    downloadingLabel = "កំពុងទាញយកការអាប់ដេត...",
    installUpdateButton = "ដំឡើងឥឡូវនេះ",
    grantInstallPermissionButton = "អនុញ្ញាតការដំឡើងកម្មវិធី",
    installPermissionHint = "សូមបើក \"ដំឡើងកម្មវិធីមិនស្គាល់ប្រភព\" សម្រាប់ AuraPod Pro ដើម្បីបញ្ចប់។",
    retryDownloadButton = "សាកល្បងម្តងទៀត",
    exitPreviewButton = "ចាកចេញពីការសាកល្បង",
    previewCompletedHint = "ការសាកល្បងទាញយកបានបញ្ចប់។ មិនមានការដំឡេង APK ក្នុងរបៀបសាកល្បងទេ។",
    browser = KhmerBrowserStrings
)

fun stringsForLanguage(language: AppLanguage): AppStrings = when (language) {
    AppLanguage.ENGLISH -> EnglishStrings
    AppLanguage.KHMER -> KhmerStrings
}

val LocalAppStrings = staticCompositionLocalOf { EnglishStrings }
