package com.aurades.app.ui.viewmodel

import android.Manifest
import android.app.Application
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.aurades.app.BuildConfig
import com.aurades.app.audio.AudioDiagnosticsSnapshot
import com.aurades.app.audio.AuraAudioEngine
import com.aurades.app.audio.AuraDiagnosticsLog
import com.aurades.app.audio.DiagnosticLogEntry
import com.aurades.app.audio.DiagnosticRingBuffer
import com.aurades.app.audio.DumpDiscoveryDiagnostic
import com.aurades.app.audio.DumpSessionDiscoverer
import com.aurades.app.audio.MicrophoneBoostEngine
import com.aurades.app.audio.PermissionsBatteryDiagnostic
import com.aurades.app.audio.SafeVolumeController
import com.aurades.app.audio.SmartDistanceMicController
import com.aurades.app.audio.SpeakerCleanerEngine
import com.aurades.app.bluetooth.BluetoothDeviceMonitor
import com.aurades.app.browser.GeckoBrowserManager
import com.aurades.app.data.AccentColorOption
import com.aurades.app.data.AiGenreProfile
import com.aurades.app.data.AppLanguage
import com.aurades.app.data.AuraPodUiState
import com.aurades.app.data.BrowserBookmark
import com.aurades.app.data.BrowserBookmarkCodec
import com.aurades.app.data.BrowserHistoryCodec
import com.aurades.app.data.CustomFocusTrack
import com.aurades.app.data.FocusSoundOption
import com.aurades.app.data.ManualCheckStatus
import com.aurades.app.data.MicBoostMode
import com.aurades.app.data.PreferencesRepository
import com.aurades.app.data.SleepTimerPreset
import com.aurades.app.data.SmartMicRoutingMode
import com.aurades.app.data.SoundMode
import com.aurades.app.data.SoundModeReducer
import com.aurades.app.data.SubBassPreset
import com.aurades.app.data.SurroundPreset
import com.aurades.app.data.UpdateCheckResult
import com.aurades.app.data.UpdateDialogState
import com.aurades.app.data.UpdateInfo
import com.aurades.app.data.UpdateManager
import com.aurades.app.data.UtilityHelpers
import com.aurades.app.data.VocalPreset
import com.aurades.app.service.AuraAudioService
import com.aurades.app.service.FocusSoundService
import com.aurades.app.service.FocusSoundStateHolder
import com.aurades.app.service.SleepTimerService
import com.aurades.app.service.SleepTimerStateHolder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File
import java.util.UUID

class AuraPodViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = PreferencesRepository(application.applicationContext)
    private val safeVolumeController = SafeVolumeController.getInstance(application.applicationContext)
    private val auraAudioEngine = AuraAudioEngine.getInstance()
    private val speakerCleanerEngine = SpeakerCleanerEngine()
    private val microphoneBoostEngine = MicrophoneBoostEngine(application.applicationContext)
    private val smartDistanceMicController = SmartDistanceMicController.getInstance(application.applicationContext)
    private val bluetoothMonitor = BluetoothDeviceMonitor.getInstance(application.applicationContext)

    private val _uiState = MutableStateFlow(AuraPodUiState())
    val uiState: StateFlow<AuraPodUiState> = _uiState.asStateFlow()

    private val _diagnosticsSnapshot = MutableStateFlow(AudioDiagnosticsSnapshot())
    val diagnosticsSnapshot: StateFlow<AudioDiagnosticsSnapshot> = _diagnosticsSnapshot.asStateFlow()
    val diagnosticsLogs: StateFlow<List<DiagnosticLogEntry>> = AuraDiagnosticsLog.entries

    private val _browserClearCacheToken = MutableStateFlow(0)
    val browserClearCacheToken: StateFlow<Int> = _browserClearCacheToken.asStateFlow()

    private var downloadJob: Job? = null
    private var statusClearJob: Job? = null
    private var tuningPersistJob: Job? = null
    private var micPersistJob: Job? = null
    private var safeVolumePersistJob: Job? = null
    private var focusVolumePersistJob: Job? = null
    private var balancePersistJob: Job? = null
    private var speakerCleanJob: Job? = null
    private var manualCheckProgressJob: Job? = null
    private var lastRealBtConnected: Boolean = false

    init {
        bluetoothMonitor.startMonitoring()
        observeBluetoothState()
        observeSleepTimerState()
        observeFocusSoundState()
        observeSmartDistanceMicState()
        hydrateInitialState()
        checkForUpdates(isManual = false)
    }

    private fun observeBluetoothState() {
        viewModelScope.launch {
            bluetoothMonitor.state.collect { bt ->
                val targetConnected = bt.isBluetoothEnabled && bt.isTargetAuraConnected
                val becameConnected = !lastRealBtConnected && targetConnected
                val becameDisconnected = lastRealBtConnected && !targetConnected
                lastRealBtConnected = targetConnected

                _uiState.update { current ->
                    val effectiveName = if (targetConnected && !bt.connectedDeviceName.isNullOrBlank()) {
                        bt.connectedDeviceName
                    } else {
                        current.deviceName
                    }

                    current.copy(
                        deviceName = effectiveName,
                        batteryLevel = if (targetConnected) bt.batteryPercent else null,
                        detectedAudioCodec = if (targetConnected) bt.activeCodecLabel else null,
                        isRealBluetoothConnected = targetConnected,
                        isConnected = targetConnected,
                        isConnecting = false
                    )
                }

                val appCtx = getApplication<Application>().applicationContext
                if (!targetConnected) {
                    auraAudioEngine.setDspProcessingEnabled(false)
                    smartDistanceMicController.stop()
                    AuraAudioService.stop(appCtx)
                    if (becameDisconnected) {
                        stopSidetoneAndRestoreBluetooth()
                        stopSpeakerCleanerIfRunning()
                    }
                } else if (becameConnected && _uiState.value.isLoaded) {
                    auraAudioEngine.setDspProcessingEnabled(true)
                    smartDistanceMicController.start(_uiState.value.smartMicMode)
                    if (_uiState.value.autoConnect) {
                        applyCurrentDspTuning()
                    }
                    // Freshly bind DSP sessions to the newly connected Monster Aura fit D02 A2DP mix
                    auraAudioEngine.reattachAllSessions()
                    auraAudioEngine.verifyAndHealActiveSessions()
                    safeVolumeController.enforceWithAbsoluteVolumeRetry()
                    if (_uiState.value.backgroundService) {
                        AuraAudioService.start(appCtx, _uiState.value.soundMode)
                    }
                }
            }
        }
    }

    private fun observeSleepTimerState() {
        viewModelScope.launch {
            SleepTimerStateHolder.state.collect { timerState ->
                _uiState.update { current ->
                    current.copy(
                        sleepTimerPreset = timerState.preset,
                        sleepTimerRemainingSeconds = timerState.remainingSeconds,
                        sleepTimerPaused = timerState.isPaused
                    )
                }
            }
        }
    }

    private fun observeFocusSoundState() {
        viewModelScope.launch {
            FocusSoundStateHolder.state.collect { focusState ->
                _uiState.update { current ->
                    when {
                        focusState.isServiceRunning -> current.copy(
                            focusSound = focusState.sound,
                            activeCustomFocusTrackId = focusState.customTrackId,
                            focusSoundPlaying = focusState.isPlaying,
                            focusSoundVolume = focusState.volumePercent
                        )

                        focusState.stoppedExternally -> current.copy(
                            focusSound = FocusSoundOption.OFF,
                            activeCustomFocusTrackId = null,
                            focusSoundPlaying = false
                        )

                        else -> current.copy(focusSoundPlaying = false)
                    }
                }
                if (focusState.stoppedExternally) {
                    repository.saveFocusSound(
                        sound = FocusSoundOption.OFF,
                        volume = _uiState.value.focusSoundVolume,
                        activeCustomTrackId = null
                    )
                }
            }
        }
    }

    private fun observeSmartDistanceMicState() {
        viewModelScope.launch {
            smartDistanceMicController.status.collect { status ->
                _uiState.update { current ->
                    current.copy(smartMicStatus = status)
                }
            }
        }
    }

    private fun hydrateInitialState() {
        viewModelScope.launch {
            val prefs = repository.loadInitialPreferences()
            bluetoothMonitor.setUniversalBluetoothEnabled(prefs.universalBluetoothEnabled)
            val isAi = prefs.soundMode == SoundMode.AI_ADAPTIVE
            val initialGenre = AiGenreProfile.PHONK_VANNDA

            val initialSubBass = when (prefs.soundMode) {
                SoundMode.AI_ADAPTIVE -> initialGenre.subBass
                SoundMode.NATURAL -> prefs.naturalSubBass
                SoundMode.SPATIAL_3D -> SoundModeReducer.SPATIAL_SUB_BASS
                SoundMode.SUB_BASS_3D -> SoundModeReducer.SUB_BASS_3D_SUB_BASS
            }
            val initialSurround = when (prefs.soundMode) {
                SoundMode.AI_ADAPTIVE -> initialGenre.surroundWidth
                SoundMode.NATURAL -> prefs.naturalSurroundWidth
                SoundMode.SPATIAL_3D -> SoundModeReducer.SPATIAL_SURROUND
                SoundMode.SUB_BASS_3D -> SoundModeReducer.SUB_BASS_3D_SURROUND
            }
            val initialVocal = when (prefs.soundMode) {
                SoundMode.AI_ADAPTIVE -> initialGenre.vocalClarity
                SoundMode.NATURAL -> prefs.naturalVocalClarity
                SoundMode.SPATIAL_3D -> SoundModeReducer.SPATIAL_VOCAL
                SoundMode.SUB_BASS_3D -> SoundModeReducer.SUB_BASS_3D_VOCAL
            }

            val btSnap = bluetoothMonitor.state.value
            val targetConnected = btSnap.isBluetoothEnabled && btSnap.isTargetAuraConnected
            lastRealBtConnected = targetConnected
            val hydratedName = if (targetConnected && !btSnap.connectedDeviceName.isNullOrBlank()) {
                btSnap.connectedDeviceName
            } else {
                prefs.deviceName
            }

            val focusRunning = FocusSoundStateHolder.isServiceRunning()
            val focusSvcState = FocusSoundStateHolder.state.value

            _uiState.update { current ->
                current.copy(
                    isLoaded = true,
                    onboardingCompleted = prefs.onboardingCompleted,
                    permNearbyDevices = prefs.permNearbyDevices,
                    permAudioProcessing = prefs.permAudioProcessing,
                    permLiveSoundAnalyzer = prefs.permLiveSoundAnalyzer,
                    accentColor = prefs.accentColor,
                    language = prefs.language,
                    deviceName = hydratedName,
                    batteryLevel = if (targetConnected) btSnap.batteryPercent else null,
                    detectedAudioCodec = if (targetConnected) btSnap.activeCodecLabel else null,
                    isRealBluetoothConnected = targetConnected,
                    isConnected = targetConnected,
                    batteryOptimizationPrompted = prefs.batteryOptimizationPrompted,
                    soundMode = prefs.soundMode,
                    lastManualSoundMode = prefs.lastManualSoundMode,
                    aiAutoTune = isAi,
                    activeAiGenre = initialGenre,
                    subBass = initialSubBass,
                    surroundWidth = initialSurround,
                    vocalClarity = initialVocal,
                    naturalSubBass = prefs.naturalSubBass,
                    naturalSurroundWidth = prefs.naturalSurroundWidth,
                    naturalVocalClarity = prefs.naturalVocalClarity,
                    spatialSubBass = prefs.spatialSubBass,
                    spatialSurroundWidth = prefs.spatialSurroundWidth,
                    spatialVocalClarity = prefs.spatialVocalClarity,
                    micBoostMode = prefs.micBoostMode,
                    micGain = prefs.micGain,
                    // Never auto-start Sidetone on cold launch so Bluetooth stays in AAC Stereo A2DP
                    sidetoneEnabled = false,
                    smartMicMode = prefs.smartMicMode,
                    smartMicStatus = smartDistanceMicController.status.value.copy(mode = prefs.smartMicMode),
                    autoConnect = prefs.autoConnect,
                    universalBluetoothEnabled = prefs.universalBluetoothEnabled,
                    forceAacHd = prefs.forceAacHd,
                    backgroundService = prefs.backgroundService,
                    browserBackgroundAudio = prefs.browserBackgroundAudio,
                    browserDesktopDefault = prefs.browserDesktopDefault,
                    browserBookmarks = prefs.browserBookmarks,
                    browserHistory = prefs.browserHistory,
                    browserDeveloperMode = prefs.browserDeveloperMode,
                    safeVolumeEnabled = prefs.safeVolumeEnabled,
                    safeVolumeLimit = prefs.safeVolumeLimit,
                    focusSound = if (focusRunning) focusSvcState.sound else prefs.focusSound,
                    focusSoundPlaying = focusRunning && focusSvcState.isPlaying,
                    focusSoundVolume = if (focusRunning) focusSvcState.volumePercent else prefs.focusSoundVolume,
                    customFocusTracks = prefs.customFocusTracks,
                    activeCustomFocusTrackId = if (focusRunning) focusSvcState.customTrackId else prefs.activeCustomFocusTrackId,
                    audioBalance = prefs.audioBalance
                )
            }

            safeVolumeController.updateConfig(
                enabled = prefs.safeVolumeEnabled,
                limitPercent = prefs.safeVolumeLimit,
                applyImmediately = false
            )
            microphoneBoostEngine.updateConfig(prefs.micBoostMode, prefs.micGain)
            val appCtx = getApplication<Application>().applicationContext
            GeckoBrowserManager.setDeveloperModeEnabled(appCtx, prefs.browserDeveloperMode)
            auraAudioEngine.setDumpDiscoveryEnabled(
                DumpSessionDiscoverer.isDumpPermissionGranted(appCtx)
            )
            // Strict connection gate: DSP & persistent notification activate ONLY when Monster Aura fit D02 is connected
            auraAudioEngine.setDspProcessingEnabled(targetConnected)
            auraAudioEngine.setStereoBalance(UtilityHelpers.balanceToNormalized(prefs.audioBalance))
            if (prefs.autoConnect || targetConnected) {
                applyCurrentDspTuning()
            }
            if (prefs.backgroundService && targetConnected) {
                smartDistanceMicController.start(prefs.smartMicMode)
                AuraAudioService.start(appCtx, prefs.soundMode)
            } else {
                if (targetConnected) {
                    smartDistanceMicController.start(prefs.smartMicMode)
                } else {
                    smartDistanceMicController.stop()
                }
                AuraAudioService.stop(appCtx)
            }
        }
    }

    // --- Screen 1: Onboarding ---

    fun setPermNearbyDevices(enabled: Boolean) {
        _uiState.update { it.copy(permNearbyDevices = enabled) }
        persistPermissions()
    }

    fun setPermAudioProcessing(enabled: Boolean) {
        _uiState.update { it.copy(permAudioProcessing = enabled) }
        persistPermissions()
    }

    fun setPermLiveSoundAnalyzer(enabled: Boolean) {
        _uiState.update { it.copy(permLiveSoundAnalyzer = enabled) }
        persistPermissions()
    }

    private fun persistPermissions() {
        val snapshot = _uiState.value
        viewModelScope.launch {
            repository.setPermissions(
                nearby = snapshot.permNearbyDevices,
                audio = snapshot.permAudioProcessing,
                analyzer = snapshot.permLiveSoundAnalyzer
            )
        }
    }

    fun completeOnboarding(onComplete: () -> Unit) {
        val snapshot = _uiState.value
        _uiState.update { it.copy(onboardingCompleted = true) }
        viewModelScope.launch {
            repository.setPermissions(
                nearby = snapshot.permNearbyDevices,
                audio = snapshot.permAudioProcessing,
                analyzer = snapshot.permLiveSoundAnalyzer
            )
            repository.setOnboardingCompleted(true)
        }
        onComplete()
    }

    fun resetOnboarding(onReset: () -> Unit) {
        cancelUtilityTimers()
        AuraAudioService.stop(getApplication<Application>().applicationContext)
        _uiState.update {
            it.copy(
                onboardingCompleted = false,
                isConnected = false,
                isConnecting = false
            )
        }
        viewModelScope.launch {
            repository.setOnboardingCompleted(false)
        }
        onReset()
    }

    // --- Screen 2 / 3: Real Bluetooth Device Management ---

    fun forgetDevice(onForgotten: () -> Unit) {
        cancelUtilityTimers()
        bluetoothMonitor.forgetCurrentDevice(getApplication<Application>().applicationContext)
        _uiState.update {
            it.copy(
                isConnected = false,
                isRealBluetoothConnected = false,
                isConnecting = false,
                batteryLevel = null,
                detectedAudioCodec = null
            )
        }
        onForgotten()
    }

    fun onRuntimePermissionsUpdated() {
        bluetoothMonitor.onPermissionStatusChanged()
        val snap = _uiState.value
        val appCtx = getApplication<Application>().applicationContext
        val connected = bluetoothMonitor.isTargetAuraConnectedNow()
        auraAudioEngine.setDumpDiscoveryEnabled(DumpSessionDiscoverer.isDumpPermissionGranted(appCtx))
        auraAudioEngine.setDspProcessingEnabled(connected)
        if (snap.isLoaded && snap.backgroundService && connected && !AuraAudioService.isRunning) {
            AuraAudioService.start(appCtx, snap.soundMode)
        } else if (!connected) {
            AuraAudioService.stop(appCtx)
        }
    }

    fun markBatteryOptimizationPrompted() {
        if (_uiState.value.batteryOptimizationPrompted) return
        _uiState.update { it.copy(batteryOptimizationPrompted = true) }
        viewModelScope.launch { repository.setBatteryOptimizationPrompted(true) }
    }

    private fun cancelUtilityTimers() {
        val context = getApplication<Application>().applicationContext
        stopSidetoneAndRestoreBluetooth()
        SleepTimerService.cancel(context)
        FocusSoundService.stop(context)
        speakerCleanerEngine.stop()
        speakerCleanJob?.cancel()
        _uiState.update {
            it.copy(
                sidetoneEnabled = false,
                sleepTimerPreset = SleepTimerPreset.OFF,
                sleepTimerRemainingSeconds = 0,
                sleepTimerPaused = false,
                focusSoundPlaying = false,
                isSpeakerCleaning = false,
                speakerCleanSecondsLeft = 0,
                speakerCleanCompleted = false
            )
        }
    }

    // --- Screen 3 & Tuning Sub-Pages: Strictly Mutually Exclusive Sound Modes + Real DSP ---

    fun selectSoundMode(mode: SoundMode) {
        _uiState.update { SoundModeReducer.selectSoundMode(it, mode) }
        applyCurrentDspTuning()
        AuraAudioService.updateMode(getApplication<Application>().applicationContext, mode)
        persistSoundStateDebounced(immediate = true)
    }

    fun selectSubBassPreset(preset: SubBassPreset) {
        _uiState.update { SoundModeReducer.updateManualSubBass(it, preset.targetPercent) }
        applyCurrentDspTuning()
        persistSoundStateDebounced(immediate = true)
    }

    fun setSubBass(value: Int) {
        _uiState.update { SoundModeReducer.updateManualSubBass(it, value) }
        applyCurrentDspTuning()
        persistSoundStateDebounced(immediate = false)
    }

    fun selectSurroundPreset(preset: SurroundPreset) {
        _uiState.update { SoundModeReducer.updateManualSurround(it, preset.targetPercent) }
        applyCurrentDspTuning()
        persistSoundStateDebounced(immediate = true)
    }

    fun setSurroundWidth(value: Int) {
        _uiState.update { SoundModeReducer.updateManualSurround(it, value) }
        applyCurrentDspTuning()
        persistSoundStateDebounced(immediate = false)
    }

    fun selectVocalPreset(preset: VocalPreset) {
        _uiState.update { SoundModeReducer.updateManualVocal(it, preset.targetPercent) }
        applyCurrentDspTuning()
        persistSoundStateDebounced(immediate = true)
    }

    fun setVocalClarity(value: Int) {
        _uiState.update { SoundModeReducer.updateManualVocal(it, value) }
        applyCurrentDspTuning()
        persistSoundStateDebounced(immediate = false)
    }

    private fun applyCurrentDspTuning() {
        val snap = _uiState.value
        auraAudioEngine.applySoundTuning(
            soundMode = snap.soundMode,
            subBassPercent = snap.subBass,
            surroundPercent = snap.surroundWidth,
            vocalPercent = snap.vocalClarity
        )
    }

    private fun persistSoundStateDebounced(immediate: Boolean) {
        tuningPersistJob?.cancel()
        tuningPersistJob = viewModelScope.launch {
            if (!immediate) delay(150L)
            val snap = _uiState.value
            repository.saveSoundState(
                soundMode = snap.soundMode,
                lastManualSoundMode = snap.lastManualSoundMode,
                subBass = snap.subBass,
                surroundWidth = snap.surroundWidth,
                vocalClarity = snap.vocalClarity,
                naturalSubBass = snap.naturalSubBass,
                naturalSurroundWidth = snap.naturalSurroundWidth,
                naturalVocalClarity = snap.naturalVocalClarity,
                spatialSubBass = snap.spatialSubBass,
                spatialSurroundWidth = snap.spatialSurroundWidth,
                spatialVocalClarity = snap.spatialVocalClarity
            )
        }
    }

    fun setMicBoostMode(mode: MicBoostMode) {
        _uiState.update {
            it.copy(
                micBoostMode = mode,
                micGain = mode.defaultGain
            )
        }
        microphoneBoostEngine.updateConfig(mode, mode.defaultGain)
        persistMicStateDebounced(immediate = true)
    }

    fun setSmartMicMode(mode: SmartMicRoutingMode) {
        _uiState.update { it.copy(smartMicMode = mode) }
        smartDistanceMicController.setMode(mode)
        viewModelScope.launch { repository.setSmartMicMode(mode) }
    }

    fun setMicGain(gain: Int) {
        val clamped = gain.coerceIn(0, 100)
        _uiState.update { it.copy(micGain = clamped) }
        microphoneBoostEngine.updateConfig(_uiState.value.micBoostMode, clamped)
        persistMicStateDebounced(immediate = false)
    }

    fun setSidetoneEnabled(enabled: Boolean) {
        if (!enabled) {
            stopSidetoneAndRestoreBluetooth()
            return
        }

        // Audio Conflict Guard: ensure Speaker Cleaner & Focus Sounds do not collide with live mic loop
        stopSpeakerCleanerIfRunning()
        FocusSoundService.pauseIfPlaying(getApplication<Application>().applicationContext)

        val snap = _uiState.value
        val started = microphoneBoostEngine.start(snap.micBoostMode, snap.micGain)
        _uiState.update { it.copy(sidetoneEnabled = started) }
    }

    fun stopSidetoneAndRestoreBluetooth() {
        val wasUiEnabled = _uiState.value.sidetoneEnabled
        if (wasUiEnabled) {
            _uiState.update { it.copy(sidetoneEnabled = false) }
        }
        if (wasUiEnabled || microphoneBoostEngine.isActive()) {
            microphoneBoostEngine.stopAndRestoreBluetoothA2dp(reattachMusicDsp = true)
        }
    }

    fun onAppBackgrounded() {
        stopSidetoneAndRestoreBluetooth()
    }

    private fun persistMicStateDebounced(immediate: Boolean) {
        micPersistJob?.cancel()
        micPersistJob = viewModelScope.launch {
            if (!immediate) delay(150L)
            val snap = _uiState.value
            repository.saveMicState(
                mode = snap.micBoostMode,
                gain = snap.micGain,
                sidetone = false
            )
        }
    }

    // --- Utilities & Care (Real AudioManager Limiter + Sleep Timer Foreground Service) ---

    fun setSafeVolumeEnabled(enabled: Boolean) {
        _uiState.update { it.copy(safeVolumeEnabled = enabled) }
        val limit = _uiState.value.safeVolumeLimit
        safeVolumeController.updateConfig(
            enabled = enabled,
            limitPercent = limit,
            applyImmediately = enabled
        )
        viewModelScope.launch { repository.saveSafeVolume(enabled, limit) }
    }

    fun setSafeVolumeLimit(limit: Int) {
        val clamped = UtilityHelpers.clampSafeVolume(limit)
        val previousLimit = _uiState.value.safeVolumeLimit
        val enabled = _uiState.value.safeVolumeEnabled
        _uiState.update { it.copy(safeVolumeLimit = clamped) }
        safeVolumeController.updateConfig(
            enabled = enabled,
            limitPercent = clamped,
            applyImmediately = enabled && clamped <= previousLimit
        )
        safeVolumePersistJob?.cancel()
        safeVolumePersistJob = viewModelScope.launch {
            delay(150L)
            val snap = _uiState.value
            repository.saveSafeVolume(snap.safeVolumeEnabled, snap.safeVolumeLimit)
        }
    }

    fun selectSleepTimer(preset: SleepTimerPreset) {
        val context = getApplication<Application>().applicationContext
        if (preset == SleepTimerPreset.OFF) {
            SleepTimerService.cancel(context)
            return
        }
        SleepTimerService.start(context, preset)
    }

    fun toggleSleepTimerPause() {
        if (!_uiState.value.isSleepTimerActive) return
        SleepTimerService.togglePause(getApplication<Application>().applicationContext)
    }

    fun cancelSleepTimer() {
        SleepTimerService.cancel(getApplication<Application>().applicationContext)
    }

    fun selectFocusSound(option: FocusSoundOption) {
        val context = getApplication<Application>().applicationContext
        val vol = _uiState.value.focusSoundVolume
        if (option != FocusSoundOption.OFF) {
            // Audio Conflict Guard: cleanly stop Sidetone & Speaker Cleaner before starting Focus Sounds
            stopSidetoneAndRestoreBluetooth()
            stopSpeakerCleanerIfRunning()
        }
        _uiState.update {
            it.copy(
                focusSound = option,
                activeCustomFocusTrackId = null,
                focusSoundPlaying = option != FocusSoundOption.OFF
            )
        }
        if (option == FocusSoundOption.OFF) {
            FocusSoundService.stop(context)
        } else {
            FocusSoundService.play(context, option, vol)
        }
        viewModelScope.launch {
            repository.saveFocusSound(option, vol, activeCustomTrackId = null)
        }
    }

    fun importCustomFocusTrack(displayName: String, uriString: String) {
        val cleanName = displayName.trim().ifEmpty { "Custom Audio" }
        val cleanUri = uriString.trim()
        if (cleanUri.isEmpty()) return

        val currentTracks = _uiState.value.customFocusTracks
        val existing = currentTracks.firstOrNull { it.uriString == cleanUri }
        if (existing != null) {
            selectCustomFocusTrack(existing.id)
            return
        }

        val newTrack = CustomFocusTrack(
            id = UUID.randomUUID().toString(),
            displayName = cleanName,
            uriString = cleanUri
        )
        val updatedList = currentTracks + newTrack
        _uiState.update { it.copy(customFocusTracks = updatedList) }
        viewModelScope.launch { repository.saveCustomFocusTracks(updatedList) }
        selectCustomFocusTrack(newTrack.id)
    }

    fun selectCustomFocusTrack(trackId: String) {
        val track = _uiState.value.customFocusTracks.firstOrNull { it.id == trackId } ?: return
        val context = getApplication<Application>().applicationContext
        val vol = _uiState.value.focusSoundVolume

        // Audio Conflict Guard against 165 Hz Speaker Cleaner & Microphone Sidetone
        stopSidetoneAndRestoreBluetooth()
        stopSpeakerCleanerIfRunning()

        _uiState.update {
            it.copy(
                focusSound = FocusSoundOption.OFF,
                activeCustomFocusTrackId = track.id,
                focusSoundPlaying = true
            )
        }
        FocusSoundService.playCustom(context, track, vol)
        viewModelScope.launch {
            repository.saveFocusSound(FocusSoundOption.OFF, vol, activeCustomTrackId = track.id)
        }
    }

    fun deleteCustomFocusTrack(trackId: String) {
        val current = _uiState.value
        val updatedList = current.customFocusTracks.filterNot { it.id == trackId }
        val wasActive = current.activeCustomFocusTrackId == trackId
        val context = getApplication<Application>().applicationContext

        _uiState.update {
            it.copy(
                customFocusTracks = updatedList,
                activeCustomFocusTrackId = if (wasActive) null else it.activeCustomFocusTrackId,
                focusSoundPlaying = if (wasActive) false else it.focusSoundPlaying
            )
        }
        if (wasActive) {
            FocusSoundService.stop(context)
        }
        viewModelScope.launch {
            repository.saveCustomFocusTracks(updatedList)
            if (wasActive) {
                repository.saveFocusSound(FocusSoundOption.OFF, current.focusSoundVolume, activeCustomTrackId = null)
            }
        }
    }

    fun toggleFocusSoundPreview() {
        val current = _uiState.value
        val activeCustom = current.activeCustomFocusTrack
        if (activeCustom == null && current.focusSound == FocusSoundOption.OFF) return
        if (!current.focusSoundPlaying) {
            stopSidetoneAndRestoreBluetooth()
            stopSpeakerCleanerIfRunning()
        }
        val context = getApplication<Application>().applicationContext
        FocusSoundService.togglePause(
            context = context,
            fallbackSound = current.focusSound,
            fallbackCustomTrack = activeCustom,
            volumePercent = current.focusSoundVolume
        )
    }

    fun setFocusSoundVolume(volume: Int) {
        val clamped = volume.coerceIn(0, 100)
        _uiState.update { it.copy(focusSoundVolume = clamped) }
        FocusSoundService.setVolume(getApplication<Application>().applicationContext, clamped)
        focusVolumePersistJob?.cancel()
        focusVolumePersistJob = viewModelScope.launch {
            delay(150L)
            val snap = _uiState.value
            repository.saveFocusSound(snap.focusSound, snap.focusSoundVolume, snap.activeCustomFocusTrackId)
        }
    }

    fun setAudioBalance(rawBalance: Int) {
        val snapped = UtilityHelpers.snapAudioBalance(rawBalance)
        _uiState.update { it.copy(audioBalance = snapped) }
        auraAudioEngine.setStereoBalance(UtilityHelpers.balanceToNormalized(snapped))
        balancePersistJob?.cancel()
        balancePersistJob = viewModelScope.launch {
            delay(150L)
            repository.saveAudioBalance(_uiState.value.audioBalance)
        }
    }

    fun resetAudioBalance() {
        _uiState.update { it.copy(audioBalance = 0) }
        auraAudioEngine.setStereoBalance(0f)
        balancePersistJob?.cancel()
        viewModelScope.launch { repository.saveAudioBalance(0) }
    }

    fun toggleSpeakerCleaner() {
        if (_uiState.value.isSpeakerCleaning) {
            stopSpeakerCleanerIfRunning()
            return
        }

        // Audio Conflict Guard: prevent Sidetone or Focus Sounds from colliding with 165 Hz pulse
        stopSidetoneAndRestoreBluetooth()
        FocusSoundService.pauseIfPlaying(getApplication<Application>().applicationContext)

        speakerCleanerEngine.stop()
        speakerCleanJob?.cancel()
        speakerCleanJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isSpeakerCleaning = true,
                    speakerCleanSecondsLeft = UtilityHelpers.SPEAKER_CLEAN_DURATION_SEC,
                    speakerCleanCompleted = false
                )
            }
            speakerCleanerEngine.runCleaningCycle(
                onSecondsRemaining = { remaining ->
                    _uiState.update { current ->
                        if (current.isSpeakerCleaning) {
                            current.copy(speakerCleanSecondsLeft = remaining)
                        } else {
                            current
                        }
                    }
                },
                onCompleted = {
                    _uiState.update {
                        it.copy(
                            isSpeakerCleaning = false,
                            speakerCleanSecondsLeft = 0,
                            speakerCleanCompleted = true
                        )
                    }
                }
            )
        }
    }

    fun stopSpeakerCleanerIfRunning() {
        speakerCleanerEngine.stop()
        speakerCleanJob?.cancel()
        speakerCleanJob = null
        if (_uiState.value.isSpeakerCleaning) {
            _uiState.update {
                it.copy(
                    isSpeakerCleaning = false,
                    speakerCleanSecondsLeft = 0,
                    speakerCleanCompleted = false
                )
            }
        }
    }

    override fun onCleared() {
        microphoneBoostEngine.destroy()
        speakerCleanerEngine.stop()
        super.onCleared()
    }

    fun renameDevice(newName: String) {
        val sanitized = newName.trim().ifEmpty { "Aura fit D02" }
        _uiState.update { it.copy(deviceName = sanitized) }
        viewModelScope.launch { repository.setDeviceName(sanitized) }
    }

    fun setAutoConnect(enabled: Boolean) {
        _uiState.update { it.copy(autoConnect = enabled) }
        viewModelScope.launch { repository.setAutoConnect(enabled) }
    }

    fun setUniversalBluetoothEnabled(enabled: Boolean) {
        _uiState.update { it.copy(universalBluetoothEnabled = enabled) }
        bluetoothMonitor.setUniversalBluetoothEnabled(enabled)
        viewModelScope.launch { repository.setUniversalBluetoothEnabled(enabled) }
    }

    fun openBluetoothSettings() {
        val context = getApplication<Application>().applicationContext
        try {
            val intent = Intent(Settings.ACTION_BLUETOOTH_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        } catch (_: Exception) {
            // Ignore on restricted builds
        }
    }

    // --- In-App Browser Preferences & Bookmarks ---

    fun setBrowserBackgroundAudio(enabled: Boolean) {
        _uiState.update { it.copy(browserBackgroundAudio = enabled) }
        viewModelScope.launch { repository.setBrowserBackgroundAudio(enabled) }
    }

    fun setBrowserDesktopDefault(enabled: Boolean) {
        _uiState.update { it.copy(browserDesktopDefault = enabled) }
        viewModelScope.launch { repository.setBrowserDesktopDefault(enabled) }
    }

    fun addBrowserBookmark(title: String, rawUrl: String) {
        val normalizedUrl = BrowserBookmarkCodec.normalizeInputToUrl(rawUrl)
        val cleanTitle = title.trim().ifEmpty { normalizedUrl }
        val current = _uiState.value.browserBookmarks
        if (current.any { it.url.equals(normalizedUrl, ignoreCase = true) }) {
            return
        }
        val updated = current + BrowserBookmark(
            id = UUID.randomUUID().toString(),
            title = cleanTitle.take(36),
            url = normalizedUrl
        )
        _uiState.update { it.copy(browserBookmarks = updated) }
        viewModelScope.launch { repository.saveBrowserBookmarks(updated) }
    }

    fun removeBrowserBookmark(id: String) {
        val updated = _uiState.value.browserBookmarks.filterNot { it.id == id }
        _uiState.update { it.copy(browserBookmarks = updated) }
        viewModelScope.launch { repository.saveBrowserBookmarks(updated) }
    }

    fun recordBrowserHistory(title: String?, url: String) {
        val current = _uiState.value.browserHistory
        val updated = BrowserHistoryCodec.recordVisit(
            existing = current,
            title = title,
            url = url,
            timestampMs = System.currentTimeMillis()
        )
        if (updated == current) return
        _uiState.update { it.copy(browserHistory = updated) }
        viewModelScope.launch { repository.saveBrowserHistory(updated) }
    }

    fun removeBrowserHistoryEntry(id: String) {
        val updated = _uiState.value.browserHistory.filterNot { it.id == id }
        _uiState.update { it.copy(browserHistory = updated) }
        viewModelScope.launch { repository.saveBrowserHistory(updated) }
    }

    fun clearBrowserHistory() {
        _uiState.update { it.copy(browserHistory = emptyList()) }
        viewModelScope.launch { repository.saveBrowserHistory(emptyList()) }
    }

    fun setBrowserDeveloperMode(enabled: Boolean) {
        _uiState.update { it.copy(browserDeveloperMode = enabled) }
        GeckoBrowserManager.setDeveloperModeEnabled(
            getApplication<Application>().applicationContext,
            enabled
        )
        viewModelScope.launch { repository.setBrowserDeveloperMode(enabled) }
    }

    fun clearBrowserCacheAndCookies() {
        GeckoBrowserManager.clearCacheAndCookies()
        _browserClearCacheToken.value = _browserClearCacheToken.value + 1
    }

    // --- Screen 4: App Settings & Language ---

    fun setAccentColor(option: AccentColorOption) {
        _uiState.update { it.copy(accentColor = option) }
        viewModelScope.launch { repository.setAccentColor(option) }
    }

    fun setLanguage(language: AppLanguage) {
        _uiState.update { it.copy(language = language) }
        viewModelScope.launch { repository.setLanguage(language) }
    }

    fun setForceAacHd(enabled: Boolean) {
        _uiState.update { it.copy(forceAacHd = enabled) }
        bluetoothMonitor.applyPreferredCodec(enabled)
        viewModelScope.launch { repository.setForceAacHd(enabled) }
    }

    fun setBackgroundService(enabled: Boolean) {
        _uiState.update { it.copy(backgroundService = enabled) }
        val context = getApplication<Application>().applicationContext
        if (enabled && bluetoothMonitor.isTargetAuraConnectedNow()) {
            AuraAudioService.start(context, _uiState.value.soundMode)
        } else {
            AuraAudioService.stop(context)
        }
        viewModelScope.launch { repository.setBackgroundService(enabled) }
    }

    fun refreshDiagnostics() {
        viewModelScope.launch(Dispatchers.IO) {
            val ctx = getApplication<Application>().applicationContext
            val adbCmd = DumpSessionDiscoverer.buildAdbGrantCommand(ctx.packageName)
            val dumpGranted = DumpSessionDiscoverer.isDumpPermissionGranted(ctx)
            auraAudioEngine.setDumpDiscoveryEnabled(dumpGranted)
            auraAudioEngine.verifyAndHealActiveSessions()

            val dumpResult = if (dumpGranted) {
                DumpSessionDiscoverer.discoverActiveSessions(ctx).also { result ->
                    auraAudioEngine.syncDumpDiscoveredSessions(result.sessions)
                }
            } else {
                null
            }

            val (globalDiag, trackedSessions, virtDiag) = auraAudioEngine.collectDiagnostics()
            val safeVolDiag = safeVolumeController.getDiagnosticsStatus()

            val btGranted = ContextCompat.checkSelfPermission(
                ctx,
                Manifest.permission.BLUETOOTH_CONNECT
            ) == PackageManager.PERMISSION_GRANTED
            val notifGranted = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                ContextCompat.checkSelfPermission(
                    ctx,
                    Manifest.permission.POST_NOTIFICATIONS
                ) == PackageManager.PERMISSION_GRANTED
            val batteryUnrestricted = try {
                val pm = ctx.getSystemService(Context.POWER_SERVICE) as? PowerManager
                pm?.isIgnoringBatteryOptimizations(ctx.packageName) == true
            } catch (_: Exception) {
                false
            }

            val dumpAttachedCount = trackedSessions.count {
                it.source == com.aurades.app.audio.SessionSource.DUMP_PLAYBACK_CALLBACK ||
                    it.source == com.aurades.app.audio.SessionSource.DUMP_AUDIO_FLINGER ||
                    it.source == com.aurades.app.audio.SessionSource.DUMP_AUDIO_SERVICE
            }

            _diagnosticsSnapshot.value = AudioDiagnosticsSnapshot(
                refreshedAt = DiagnosticRingBuffer.currentTimestamp(),
                globalSession0 = globalDiag,
                dumpDiscovery = DumpDiscoveryDiagnostic(
                    granted = dumpGranted,
                    adbCommand = adbCmd,
                    discoveredCount = dumpAttachedCount,
                    lastStatus = dumpResult?.statusDetail.orEmpty()
                ),
                activeSessions = trackedSessions,
                virtualizer = virtDiag,
                safeVolume = safeVolDiag,
                permissionsAndBattery = PermissionsBatteryDiagnostic(
                    bluetoothGranted = btGranted,
                    notificationsGranted = notifGranted,
                    batteryUnrestricted = batteryUnrestricted
                )
            )
        }
    }

    // --- Hardened GitHub Releases API Update Checker ---

    fun checkForUpdates(isManual: Boolean) {
        if (isManual && _uiState.value.manualCheckStatus == ManualCheckStatus.CHECKING) return
        viewModelScope.launch {
            if (isManual) {
                statusClearJob?.cancel()
                manualCheckProgressJob?.cancel()
                _uiState.update {
                    it.copy(
                        manualCheckStatus = ManualCheckStatus.CHECKING,
                        manualCheckProgress = 0.12f
                    )
                }
                manualCheckProgressJob = launch {
                    var progress = 0.12f
                    while (isActive && progress < 0.86f) {
                        delay(70L)
                        progress = (progress + 0.09f).coerceAtMost(0.86f)
                        _uiState.update { it.copy(manualCheckProgress = progress) }
                    }
                }
            }

            val startTime = System.currentTimeMillis()
            val result = UpdateManager.checkForUpdate(
                currentVersionName = BuildConfig.VERSION_NAME
            )

            if (isManual) {
                val elapsed = System.currentTimeMillis() - startTime
                if (elapsed < 550L) delay(550L - elapsed)
                manualCheckProgressJob?.cancel()
                _uiState.update { it.copy(manualCheckProgress = 1f) }
                delay(180L)
            }

            when (result) {
                is UpdateCheckResult.UpdateAvailable -> {
                    _uiState.update {
                        it.copy(
                            manualCheckStatus = ManualCheckStatus.IDLE,
                            manualCheckProgress = 0f,
                            updateDialogState = UpdateDialogState.Prompt(
                                info = result.info,
                                isPreview = false
                            )
                        )
                    }
                }

                is UpdateCheckResult.UpToDate -> {
                    if (isManual) {
                        _uiState.update {
                            it.copy(
                                manualCheckStatus = ManualCheckStatus.UP_TO_DATE,
                                manualCheckProgress = 1f
                            )
                        }
                        scheduleClearManualStatus()
                    }
                }

                is UpdateCheckResult.NetworkError -> {
                    if (isManual) {
                        _uiState.update {
                            it.copy(
                                manualCheckStatus = ManualCheckStatus.OFFLINE_ERROR,
                                manualCheckProgress = 0f
                            )
                        }
                        scheduleClearManualStatus()
                    }
                }
            }
        }
    }

    private fun scheduleClearManualStatus() {
        statusClearJob?.cancel()
        statusClearJob = viewModelScope.launch {
            delay(5000L)
            _uiState.update {
                it.copy(
                    manualCheckStatus = ManualCheckStatus.IDLE,
                    manualCheckProgress = 0f
                )
            }
        }
    }

    fun openForceUpdatePreview() {
        val sampleInfo = UpdateInfo(
            tagName = "v1.1.0",
            latestVersionName = "1.1.0",
            apkDownloadUrl = "${UpdateManager.TRUSTED_APK_URL_PREFIX}v1.1.0/AuraPodPro-v1.1.0.apk",
            releaseNotes = "• Upgraded 3D Spatial Audio Engine & Sub-Bass DSP\n" +
                "• Hardened R8 release security & verified HTTPS OTA downloads\n" +
                "• Improved Khmer & English localization polish",
            assetName = "AuraPodPro-v1.1.0.apk"
        )
        _uiState.update {
            it.copy(
                updateDialogState = UpdateDialogState.Prompt(
                    info = sampleInfo,
                    isPreview = true
                )
            )
        }
    }

    fun dismissPreviewUpdate() {
        val current = _uiState.value.updateDialogState
        val isPreview = when (current) {
            is UpdateDialogState.Prompt -> current.isPreview
            is UpdateDialogState.Downloading -> current.isPreview
            is UpdateDialogState.PermissionRequired -> current.isPreview
            is UpdateDialogState.ReadyToInstall -> current.isPreview
            is UpdateDialogState.Error -> current.isPreview
            UpdateDialogState.Hidden -> true
        }
        if (isPreview) {
            downloadJob?.cancel()
            _uiState.update { it.copy(updateDialogState = UpdateDialogState.Hidden) }
        }
    }

    fun startUpdateDownload() {
        val state = _uiState.value.updateDialogState
        val (info, isPreview) = when (state) {
            is UpdateDialogState.Prompt -> state.info to state.isPreview
            is UpdateDialogState.Error -> state.info to state.isPreview
            else -> return
        }

        downloadJob?.cancel()
        downloadJob = viewModelScope.launch {
            if (isPreview) {
                val simulatedTotalBytes = 14_800_000L
                for (pct in 0..100 step 2) {
                    _uiState.update {
                        it.copy(
                            updateDialogState = UpdateDialogState.Downloading(
                                info = info,
                                progressPercent = pct,
                                downloadedBytes = (simulatedTotalBytes * pct) / 100L,
                                totalBytes = simulatedTotalBytes,
                                isPreview = true
                            )
                        )
                    }
                    delay(42L)
                }
                _uiState.update {
                    it.copy(
                        updateDialogState = UpdateDialogState.ReadyToInstall(
                            info = info,
                            apkPath = "",
                            isPreview = true
                        )
                    )
                }
                return@launch
            }

            _uiState.update {
                it.copy(
                    updateDialogState = UpdateDialogState.Downloading(
                        info = info,
                        progressPercent = 0,
                        downloadedBytes = 0L,
                        totalBytes = -1L,
                        isPreview = false
                    )
                )
            }

            val context = getApplication<Application>().applicationContext
            val result = UpdateManager.downloadApk(
                context = context,
                apkUrl = info.apkDownloadUrl,
                onProgress = { percent, downloaded, total ->
                    _uiState.update {
                        it.copy(
                            updateDialogState = UpdateDialogState.Downloading(
                                info = info,
                                progressPercent = percent,
                                downloadedBytes = downloaded,
                                totalBytes = total,
                                isPreview = false
                            )
                        )
                    }
                }
            )

            result.fold(
                onSuccess = { apkFile ->
                    if (UpdateManager.canInstallPackages(context)) {
                        _uiState.update {
                            it.copy(
                                updateDialogState = UpdateDialogState.ReadyToInstall(
                                    info = info,
                                    apkPath = apkFile.absolutePath,
                                    isPreview = false
                                )
                            )
                        }
                        UpdateManager.launchApkInstaller(context, apkFile)
                    } else {
                        _uiState.update {
                            it.copy(
                                updateDialogState = UpdateDialogState.PermissionRequired(
                                    info = info,
                                    apkPath = apkFile.absolutePath,
                                    isPreview = false
                                )
                            )
                        }
                    }
                },
                onFailure = { error ->
                    _uiState.update {
                        it.copy(
                            updateDialogState = UpdateDialogState.Error(
                                info = info,
                                message = error.localizedMessage ?: "Download failed",
                                isPreview = false
                            )
                        )
                    }
                }
            )
        }
    }

    fun requestInstallPermissionAndInstall() {
        val context = getApplication<Application>().applicationContext
        val state = _uiState.value.updateDialogState
        when (state) {
            is UpdateDialogState.PermissionRequired -> {
                if (UpdateManager.canInstallPackages(context)) {
                    launchSavedApk(state.info, state.apkPath)
                } else {
                    context.startActivity(UpdateManager.createInstallPermissionIntent(context))
                }
            }

            is UpdateDialogState.ReadyToInstall -> {
                if (!state.isPreview && state.apkPath.isNotEmpty()) {
                    launchSavedApk(state.info, state.apkPath)
                }
            }

            else -> Unit
        }
    }

    fun onAppResumed() {
        bluetoothMonitor.refresh()
        safeVolumeController.enforceWithAbsoluteVolumeRetry()
        val snap = _uiState.value
        val appCtx = getApplication<Application>().applicationContext
        if (snap.isLoaded) {
            val connected = bluetoothMonitor.isTargetAuraConnectedNow()
            auraAudioEngine.setDspProcessingEnabled(connected)
            if (connected) {
                auraAudioEngine.verifyAndHealActiveSessions()
                smartDistanceMicController.start(snap.smartMicMode)
                if (snap.backgroundService && !AuraAudioService.isRunning) {
                    AuraAudioService.start(appCtx, snap.soundMode)
                }
            } else {
                smartDistanceMicController.stop()
                AuraAudioService.stop(appCtx)
            }
        }
        val state = snap.updateDialogState
        if (state is UpdateDialogState.PermissionRequired && !state.isPreview) {
            val context = getApplication<Application>().applicationContext
            if (UpdateManager.canInstallPackages(context)) {
                launchSavedApk(state.info, state.apkPath)
            }
        }
    }

    private fun launchSavedApk(info: UpdateInfo, apkPath: String) {
        val context = getApplication<Application>().applicationContext
        val apkFile = File(apkPath)
        if (!apkFile.exists()) {
            _uiState.update {
                it.copy(
                    updateDialogState = UpdateDialogState.Error(
                        info = info,
                        message = "Downloaded APK file is no longer available",
                        isPreview = false
                    )
                )
            }
            return
        }
        _uiState.update {
            it.copy(
                updateDialogState = UpdateDialogState.ReadyToInstall(
                    info = info,
                    apkPath = apkPath,
                    isPreview = false
                )
            )
        }
        UpdateManager.launchApkInstaller(context, apkFile).onFailure { err ->
            _uiState.update {
                it.copy(
                    updateDialogState = UpdateDialogState.Error(
                        info = info,
                        message = err.localizedMessage ?: "Unable to launch package installer",
                        isPreview = false
                    )
                )
            }
        }
    }
}
