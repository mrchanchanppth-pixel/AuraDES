package com.aurades.app.ui.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.aurades.app.BuildConfig
import com.aurades.app.data.AccentColorOption
import com.aurades.app.data.AiGenreProfile
import com.aurades.app.data.AppLanguage
import com.aurades.app.data.AuraPodUiState
import com.aurades.app.data.ManualCheckStatus
import com.aurades.app.data.MicBoostMode
import com.aurades.app.data.PreferencesRepository
import com.aurades.app.data.SoundMode
import com.aurades.app.data.SoundModeReducer
import com.aurades.app.data.SubBassPreset
import com.aurades.app.data.SurroundPreset
import com.aurades.app.data.UpdateCheckResult
import com.aurades.app.data.UpdateDialogState
import com.aurades.app.data.UpdateInfo
import com.aurades.app.data.UpdateManager
import com.aurades.app.data.VocalPreset
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File

class AuraPodViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = PreferencesRepository(application.applicationContext)

    private val _uiState = MutableStateFlow(AuraPodUiState())
    val uiState: StateFlow<AuraPodUiState> = _uiState.asStateFlow()

    private var downloadJob: Job? = null
    private var connectJob: Job? = null
    private var statusClearJob: Job? = null
    private var tuningPersistJob: Job? = null
    private var micPersistJob: Job? = null
    private var aiAdaptationJob: Job? = null
    private var manualCheckProgressJob: Job? = null

    init {
        hydrateInitialState()
        checkForUpdates(isManual = false)
    }

    /**
     * Hydrates in-memory StateFlow once from DataStore so interactive edits never race with
     * asynchronous disk emissions (zero flickering, 100% offline-first responsiveness).
     */
    private fun hydrateInitialState() {
        viewModelScope.launch {
            val prefs = repository.loadInitialPreferences()
            val isAi = prefs.soundMode == SoundMode.AI_ADAPTIVE
            val initialGenre = AiGenreProfile.PHONK_VANNDA

            val initialSubBass = if (isAi) initialGenre.subBass else prefs.subBass
            val initialSurround = if (isAi) initialGenre.surroundWidth else prefs.surroundWidth
            val initialVocal = if (isAi) initialGenre.vocalClarity else prefs.vocalClarity

            _uiState.update { current ->
                current.copy(
                    isLoaded = true,
                    onboardingCompleted = prefs.onboardingCompleted,
                    permNearbyDevices = prefs.permNearbyDevices,
                    permAudioProcessing = prefs.permAudioProcessing,
                    permLiveSoundAnalyzer = prefs.permLiveSoundAnalyzer,
                    accentColor = prefs.accentColor,
                    language = prefs.language,
                    deviceName = prefs.deviceName,
                    soundMode = prefs.soundMode,
                    lastManualSoundMode = prefs.lastManualSoundMode,
                    aiAutoTune = isAi,
                    activeAiGenre = initialGenre,
                    subBass = initialSubBass,
                    surroundWidth = initialSurround,
                    vocalClarity = initialVocal,
                    naturalSubBass = if (prefs.soundMode == SoundMode.NATURAL) prefs.subBass else current.naturalSubBass,
                    naturalSurroundWidth = if (prefs.soundMode == SoundMode.NATURAL) prefs.surroundWidth else current.naturalSurroundWidth,
                    naturalVocalClarity = if (prefs.soundMode == SoundMode.NATURAL) prefs.vocalClarity else current.naturalVocalClarity,
                    spatialSubBass = if (prefs.soundMode == SoundMode.SPATIAL_3D) prefs.subBass else current.spatialSubBass,
                    spatialSurroundWidth = if (prefs.soundMode == SoundMode.SPATIAL_3D) prefs.surroundWidth else current.spatialSurroundWidth,
                    spatialVocalClarity = if (prefs.soundMode == SoundMode.SPATIAL_3D) prefs.vocalClarity else current.spatialVocalClarity,
                    micBoostMode = prefs.micBoostMode,
                    micGain = prefs.micGain,
                    sidetoneEnabled = prefs.sidetoneEnabled,
                    autoConnect = prefs.autoConnect,
                    forceAacHd = prefs.forceAacHd,
                    backgroundService = prefs.backgroundService
                )
            }

            syncAiAdaptationLoop(enabled = isAi)
        }
    }

    private fun syncAiAdaptationLoop(enabled: Boolean) {
        aiAdaptationJob?.cancel()
        if (!enabled) return
        aiAdaptationJob = viewModelScope.launch {
            while (isActive) {
                delay(5500L)
                val snapshot = _uiState.value
                if (snapshot.soundMode != SoundMode.AI_ADAPTIVE) break
                val nextGenre = snapshot.activeAiGenre.next()
                _uiState.update { SoundModeReducer.applyAiGenre(it, nextGenre) }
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
        aiAdaptationJob?.cancel()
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

    // --- Screen 2: Scanning & Connection ---

    fun connectToPairedDevice(onConnected: () -> Unit) {
        if (_uiState.value.isConnecting) return
        connectJob?.cancel()
        connectJob = viewModelScope.launch {
            _uiState.update { it.copy(isConnecting = true) }
            delay(800L)
            _uiState.update {
                it.copy(
                    isConnecting = false,
                    isConnected = true
                )
            }
            syncAiAdaptationLoop(enabled = _uiState.value.soundMode == SoundMode.AI_ADAPTIVE)
            onConnected()
        }
    }

    fun openDemoMode(onConnected: () -> Unit) {
        connectJob?.cancel()
        _uiState.update {
            it.copy(
                isConnecting = false,
                isConnected = true
            )
        }
        syncAiAdaptationLoop(enabled = _uiState.value.soundMode == SoundMode.AI_ADAPTIVE)
        onConnected()
    }

    fun forgetDevice(onForgotten: () -> Unit) {
        aiAdaptationJob?.cancel()
        _uiState.update {
            it.copy(
                isConnected = false,
                isConnecting = false
            )
        }
        onForgotten()
    }

    // --- Screen 3 & Tuning Sub-Pages: Strictly Mutually Exclusive Sound Modes ---

    fun selectSoundMode(mode: SoundMode) {
        _uiState.update { SoundModeReducer.selectSoundMode(it, mode) }
        val updated = _uiState.value
        syncAiAdaptationLoop(enabled = updated.soundMode == SoundMode.AI_ADAPTIVE)
        persistSoundStateDebounced(immediate = true)
    }

    fun setAiAutoTune(enabled: Boolean) {
        _uiState.update { SoundModeReducer.setAiAutoTune(it, enabled) }
        val updated = _uiState.value
        syncAiAdaptationLoop(enabled = updated.soundMode == SoundMode.AI_ADAPTIVE)
        persistSoundStateDebounced(immediate = true)
    }

    fun cycleActiveAiGenre() {
        val current = _uiState.value
        if (current.soundMode != SoundMode.AI_ADAPTIVE) return
        val nextGenre = current.activeAiGenre.next()
        _uiState.update { SoundModeReducer.applyAiGenre(it, nextGenre) }
        // Reset the auto-cycle timer cleanly so user taps never clash with background ticks
        syncAiAdaptationLoop(enabled = true)
        persistSoundStateDebounced(immediate = true)
    }

    fun selectSubBassPreset(preset: SubBassPreset) {
        _uiState.update { SoundModeReducer.updateManualSubBass(it, preset.targetPercent) }
        persistSoundStateDebounced(immediate = true)
    }

    fun setSubBass(value: Int) {
        _uiState.update { SoundModeReducer.updateManualSubBass(it, value) }
        persistSoundStateDebounced(immediate = false)
    }

    fun selectSurroundPreset(preset: SurroundPreset) {
        _uiState.update { SoundModeReducer.updateManualSurround(it, preset.targetPercent) }
        persistSoundStateDebounced(immediate = true)
    }

    fun setSurroundWidth(value: Int) {
        _uiState.update { SoundModeReducer.updateManualSurround(it, value) }
        persistSoundStateDebounced(immediate = false)
    }

    fun selectVocalPreset(preset: VocalPreset) {
        _uiState.update { SoundModeReducer.updateManualVocal(it, preset.targetPercent) }
        persistSoundStateDebounced(immediate = true)
    }

    fun setVocalClarity(value: Int) {
        _uiState.update { SoundModeReducer.updateManualVocal(it, value) }
        persistSoundStateDebounced(immediate = false)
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
                vocalClarity = snap.vocalClarity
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
        persistMicStateDebounced(immediate = true)
    }

    fun setMicGain(gain: Int) {
        val clamped = gain.coerceIn(0, 100)
        _uiState.update { it.copy(micGain = clamped) }
        persistMicStateDebounced(immediate = false)
    }

    fun setSidetoneEnabled(enabled: Boolean) {
        _uiState.update { it.copy(sidetoneEnabled = enabled) }
        persistMicStateDebounced(immediate = true)
    }

    private fun persistMicStateDebounced(immediate: Boolean) {
        micPersistJob?.cancel()
        micPersistJob = viewModelScope.launch {
            if (!immediate) delay(150L)
            val snap = _uiState.value
            repository.saveMicState(
                mode = snap.micBoostMode,
                gain = snap.micGain,
                sidetone = snap.sidetoneEnabled
            )
        }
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
        viewModelScope.launch { repository.setForceAacHd(enabled) }
    }

    fun setBackgroundService(enabled: Boolean) {
        _uiState.update { it.copy(backgroundService = enabled) }
        viewModelScope.launch { repository.setBackgroundService(enabled) }
    }

    // --- GitHub OTA Force Update & Inline Check ---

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
                currentVersionCode = BuildConfig.VERSION_CODE,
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
            latestVersionCode = BuildConfig.VERSION_CODE + 1,
            latestVersionName = "1.1.0",
            apkDownloadUrl = "https://github.com/mrchanchanppth-pixel/AuraDES/releases/download/v1.1.0/app-debug.apk",
            releaseNotes = "• Upgraded 3D Spatial Audio Engine & Sub-Bass DSP\n" +
                "• Faster Bluetooth auto-connect for Aura fit D02\n" +
                "• Improved Khmer & English localization polish"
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
        val state = _uiState.value.updateDialogState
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
