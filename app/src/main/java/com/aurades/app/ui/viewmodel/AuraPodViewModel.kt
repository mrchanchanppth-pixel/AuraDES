package com.aurades.app.ui.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.aurades.app.BuildConfig
import com.aurades.app.data.AccentColorOption
import com.aurades.app.data.AiGenreProfile
import com.aurades.app.data.AppLanguage
import com.aurades.app.data.AudioPreset
import com.aurades.app.data.AuraPodUiState
import com.aurades.app.data.ManualCheckStatus
import com.aurades.app.data.MicBoostMode
import com.aurades.app.data.PreferencesRepository
import com.aurades.app.data.SoundMode
import com.aurades.app.data.UpdateCheckResult
import com.aurades.app.data.UpdateDialogState
import com.aurades.app.data.UpdateInfo
import com.aurades.app.data.UpdateManager
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File

class AuraPodViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = PreferencesRepository(application.applicationContext)

    private val _uiState = MutableStateFlow(AuraPodUiState())
    val uiState: StateFlow<AuraPodUiState> = _uiState.asStateFlow()

    private var downloadJob: Job? = null
    private var connectJob: Job? = null
    private var statusClearJob: Job? = null

    init {
        observePreferences()
        checkForUpdates(isManual = false)
    }

    private fun observePreferences() {
        viewModelScope.launch {
            repository.preferencesFlow.collect { prefs ->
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
                        aiAutoTune = prefs.aiAutoTune,
                        selectedPreset = prefs.selectedPreset,
                        subBass = prefs.subBass,
                        surroundWidth = prefs.surroundWidth,
                        vocalClarity = prefs.vocalClarity,
                        micBoostMode = prefs.micBoostMode,
                        sidetoneEnabled = prefs.sidetoneEnabled,
                        autoConnect = prefs.autoConnect,
                        forceAacHd = prefs.forceAacHd,
                        backgroundService = prefs.backgroundService
                    )
                }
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
        onConnected()
    }

    fun forgetDevice(onForgotten: () -> Unit) {
        _uiState.update {
            it.copy(
                isConnected = false,
                isConnecting = false
            )
        }
        onForgotten()
    }

    // --- Screen 3: Connected Headphone Settings ---

    fun selectSoundMode(mode: SoundMode) {
        val current = _uiState.value
        when (mode) {
            SoundMode.NATURAL -> {
                _uiState.update {
                    it.copy(
                        soundMode = mode,
                        aiAutoTune = false,
                        subBass = 50,
                        surroundWidth = 35,
                        vocalClarity = 55,
                        selectedPreset = AudioPreset.AUTO
                    )
                }
                viewModelScope.launch {
                    repository.setSoundMode(mode)
                    repository.setAiAutoTune(false)
                    repository.setTuning(50, 35, 55, AudioPreset.AUTO)
                }
            }

            SoundMode.SPATIAL_3D -> {
                _uiState.update {
                    it.copy(
                        soundMode = mode,
                        aiAutoTune = false,
                        subBass = 74,
                        surroundWidth = 92,
                        vocalClarity = 68,
                        selectedPreset = AudioPreset.WEEKND_3D
                    )
                }
                viewModelScope.launch {
                    repository.setSoundMode(mode)
                    repository.setAiAutoTune(false)
                    repository.setTuning(74, 92, 68, AudioPreset.WEEKND_3D)
                }
            }

            SoundMode.AI_ADAPTIVE -> {
                val genre = current.activeAiGenre
                _uiState.update {
                    it.copy(
                        soundMode = mode,
                        aiAutoTune = true,
                        subBass = genre.subBass,
                        surroundWidth = genre.surroundWidth,
                        vocalClarity = genre.vocalClarity,
                        selectedPreset = genre.linkedPreset
                    )
                }
                viewModelScope.launch {
                    repository.setSoundMode(mode)
                    repository.setAiAutoTune(true)
                    repository.setTuning(
                        genre.subBass,
                        genre.surroundWidth,
                        genre.vocalClarity,
                        genre.linkedPreset
                    )
                }
            }
        }
    }

    fun setAiAutoTune(enabled: Boolean) {
        if (enabled) {
            val genre = _uiState.value.activeAiGenre
            _uiState.update {
                it.copy(
                    aiAutoTune = true,
                    soundMode = SoundMode.AI_ADAPTIVE,
                    subBass = genre.subBass,
                    surroundWidth = genre.surroundWidth,
                    vocalClarity = genre.vocalClarity,
                    selectedPreset = genre.linkedPreset
                )
            }
            viewModelScope.launch {
                repository.setAiAutoTune(true)
                repository.setSoundMode(SoundMode.AI_ADAPTIVE)
                repository.setTuning(
                    genre.subBass,
                    genre.surroundWidth,
                    genre.vocalClarity,
                    genre.linkedPreset
                )
            }
        } else {
            val nextMode = if (_uiState.value.soundMode == SoundMode.AI_ADAPTIVE) {
                SoundMode.SPATIAL_3D
            } else {
                _uiState.value.soundMode
            }
            _uiState.update {
                it.copy(
                    aiAutoTune = false,
                    soundMode = nextMode
                )
            }
            viewModelScope.launch {
                repository.setAiAutoTune(false)
                repository.setSoundMode(nextMode)
            }
        }
    }

    fun cycleActiveAiGenre() {
        val nextGenre = _uiState.value.activeAiGenre.next()
        _uiState.update {
            it.copy(
                activeAiGenre = nextGenre,
                aiAutoTune = true,
                soundMode = SoundMode.AI_ADAPTIVE,
                subBass = nextGenre.subBass,
                surroundWidth = nextGenre.surroundWidth,
                vocalClarity = nextGenre.vocalClarity,
                selectedPreset = nextGenre.linkedPreset
            )
        }
        viewModelScope.launch {
            repository.setAiAutoTune(true)
            repository.setSoundMode(SoundMode.AI_ADAPTIVE)
            repository.setTuning(
                nextGenre.subBass,
                nextGenre.surroundWidth,
                nextGenre.vocalClarity,
                nextGenre.linkedPreset
            )
        }
    }

    fun applyAudioPreset(preset: AudioPreset) {
        val matchingGenre = AiGenreProfile.entries.firstOrNull { it.linkedPreset == preset }
        _uiState.update {
            it.copy(
                selectedPreset = preset,
                subBass = preset.subBass,
                surroundWidth = preset.surroundWidth,
                vocalClarity = preset.vocalClarity,
                activeAiGenre = matchingGenre ?: it.activeAiGenre
            )
        }
        viewModelScope.launch {
            repository.setTuning(
                subBass = preset.subBass,
                surroundWidth = preset.surroundWidth,
                vocalClarity = preset.vocalClarity,
                preset = preset
            )
        }
    }

    fun setSubBass(value: Int) {
        val clamped = value.coerceIn(0, 100)
        _uiState.update { it.copy(subBass = clamped) }
        viewModelScope.launch { repository.setTuning(subBass = clamped) }
    }

    fun setSurroundWidth(value: Int) {
        val clamped = value.coerceIn(0, 100)
        _uiState.update { it.copy(surroundWidth = clamped) }
        viewModelScope.launch { repository.setTuning(surroundWidth = clamped) }
    }

    fun setVocalClarity(value: Int) {
        val clamped = value.coerceIn(0, 100)
        _uiState.update { it.copy(vocalClarity = clamped) }
        viewModelScope.launch { repository.setTuning(vocalClarity = clamped) }
    }

    fun setMicBoostMode(mode: MicBoostMode) {
        _uiState.update { it.copy(micBoostMode = mode) }
        viewModelScope.launch { repository.setMicBoostMode(mode) }
    }

    fun setSidetoneEnabled(enabled: Boolean) {
        _uiState.update { it.copy(sidetoneEnabled = enabled) }
        viewModelScope.launch { repository.setSidetoneEnabled(enabled) }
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

    // --- Screen 4: App Settings & Customization ---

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

    // --- Part 2: GitHub OTA Force Update ---

    fun checkForUpdates(isManual: Boolean) {
        viewModelScope.launch {
            if (isManual) {
                statusClearJob?.cancel()
                _uiState.update { it.copy(manualCheckStatus = ManualCheckStatus.CHECKING) }
            }

            when (
                val result = UpdateManager.checkForUpdate(
                    currentVersionCode = BuildConfig.VERSION_CODE,
                    currentVersionName = BuildConfig.VERSION_NAME
                )
            ) {
                is UpdateCheckResult.UpdateAvailable -> {
                    _uiState.update {
                        it.copy(
                            manualCheckStatus = ManualCheckStatus.IDLE,
                            updateDialogState = UpdateDialogState.Prompt(
                                info = result.info,
                                isPreview = false
                            )
                        )
                    }
                }

                is UpdateCheckResult.UpToDate -> {
                    if (isManual) {
                        _uiState.update { it.copy(manualCheckStatus = ManualCheckStatus.UP_TO_DATE) }
                        scheduleClearManualStatus()
                    }
                }

                is UpdateCheckResult.NetworkError -> {
                    if (isManual) {
                        _uiState.update { it.copy(manualCheckStatus = ManualCheckStatus.OFFLINE_ERROR) }
                        scheduleClearManualStatus()
                    }
                }
            }
        }
    }

    private fun scheduleClearManualStatus() {
        statusClearJob?.cancel()
        statusClearJob = viewModelScope.launch {
            delay(4500L)
            _uiState.update { it.copy(manualCheckStatus = ManualCheckStatus.IDLE) }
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
