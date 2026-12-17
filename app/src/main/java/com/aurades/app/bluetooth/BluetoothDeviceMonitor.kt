package com.aurades.app.bluetooth

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothA2dp
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothClass
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothHeadset
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.core.content.ContextCompat
import com.aurades.app.qa.QaTestHooks
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.ConcurrentHashMap

data class BluetoothConnectionSnapshot(
    val hasPermission: Boolean = false,
    val isBluetoothEnabled: Boolean = false,
    val isConnected: Boolean = false,
    val isTargetAuraConnected: Boolean = false,
    val connectedDeviceName: String? = null,
    val batteryPercent: Int? = null,
    val activeCodecLabel: String? = null
)

/**
 * Real Android Bluetooth monitor for Stage 4:
 * - Tracks BluetoothA2dp / BluetoothHeadset proxies, ACL/A2DP broadcasts, and AudioDeviceCallback
 * - Reads real connected earbud name, MAC address, battery % (0..100 or null when unknown), and codec
 * - Handles Connect and Forget This Device safely with Android 15 system settings fallbacks
 */
class BluetoothDeviceMonitor private constructor(context: Context) {

    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val bluetoothManager = appContext.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
    private val batteryCacheByAddress = ConcurrentHashMap<String, Int>()

    @Volatile
    private var a2dpProxy: BluetoothA2dp? = null

    @Volatile
    private var headsetProxy: BluetoothHeadset? = null

    @Volatile
    private var activeDeviceAddressInternal: String? = null

    @Volatile
    private var isStarted: Boolean = false

    @Volatile
    private var universalBluetoothEnabled: Boolean = false

    fun setUniversalBluetoothEnabled(enabled: Boolean) {
        if (universalBluetoothEnabled == enabled) return
        universalBluetoothEnabled = enabled
        refresh()
    }

    private val _state = MutableStateFlow(BluetoothConnectionSnapshot())
    val state: StateFlow<BluetoothConnectionSnapshot> = _state.asStateFlow()

    init {
        if (QaTestHooks.ENABLED) {
            QaTestHooks.setOnOverrideChanged {
                mainHandler.post { refresh() }
            }
        }
    }

    private val profileListener = object : BluetoothProfile.ServiceListener {
        override fun onServiceConnected(profile: Int, proxy: BluetoothProfile?) {
            when (profile) {
                BluetoothProfile.A2DP -> a2dpProxy = proxy as? BluetoothA2dp
                BluetoothProfile.HEADSET -> headsetProxy = proxy as? BluetoothHeadset
            }
            refresh()
        }

        override fun onServiceDisconnected(profile: Int) {
            when (profile) {
                BluetoothProfile.A2DP -> a2dpProxy = null
                BluetoothProfile.HEADSET -> headsetProxy = null
            }
            refresh()
        }
    }

    private val bluetoothReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            val action = intent?.action ?: return
            when (action) {
                ACTION_BATTERY_LEVEL_CHANGED -> {
                    val device = intent.getBluetoothDeviceExtra()
                    val rawLevel = intent.getIntExtra(EXTRA_BATTERY_LEVEL, -1)
                    val clean = BluetoothCodecMapper.sanitizeBatteryPercent(rawLevel)
                    val address = device?.address
                    if (address != null) {
                        if (clean != null) {
                            batteryCacheByAddress[address] = clean
                        } else {
                            batteryCacheByAddress.remove(address)
                        }
                    }
                    refresh()
                }

                BluetoothDevice.ACTION_ACL_DISCONNECTED -> {
                    intent.getBluetoothDeviceExtra()?.address?.let { batteryCacheByAddress.remove(it) }
                    refresh()
                }

                BluetoothA2dp.ACTION_CONNECTION_STATE_CHANGED,
                BluetoothHeadset.ACTION_CONNECTION_STATE_CHANGED,
                BluetoothDevice.ACTION_ACL_CONNECTED,
                BluetoothAdapter.ACTION_STATE_CHANGED,
                BluetoothDevice.ACTION_BOND_STATE_CHANGED -> {
                    refresh()
                }
            }
        }
    }

    private val audioDeviceCallback = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>?) {
            if (addedDevices?.any { isBluetoothAudioOutput(it) } == true) {
                refresh()
            }
        }

        override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>?) {
            if (removedDevices?.any { isBluetoothAudioOutput(it) } == true) {
                refresh()
            }
        }
    }

    fun hasBluetoothConnectPermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.BLUETOOTH_CONNECT
        ) == PackageManager.PERMISSION_GRANTED
    }

    /**
     * Synchronous live check verifying Bluetooth is ON and Monster Aura fit D02 is actively connected.
     */
    fun isTargetAuraConnectedNow(): Boolean {
        if (QaTestHooks.ENABLED) {
            QaTestHooks.currentBluetoothOverride()?.let { override ->
                if (_state.value != override) {
                    _state.value = override
                }
                return override.isBluetoothEnabled && override.isTargetAuraConnected
            }
        }
        val btOn = try {
            bluetoothManager?.adapter?.isEnabled == true
        } catch (_: Exception) {
            false
        }
        if (!btOn) {
            if (_state.value.isTargetAuraConnected || _state.value.isConnected || _state.value.isBluetoothEnabled) {
                refresh()
            }
            return false
        }
        if (!isStarted) {
            refresh()
        }
        val snap = _state.value
        return snap.isBluetoothEnabled && snap.isTargetAuraConnected
    }

    @Synchronized
    fun startMonitoring() {
        if (!isStarted) {
            val filter = IntentFilter().apply {
                addAction(BluetoothA2dp.ACTION_CONNECTION_STATE_CHANGED)
                addAction(BluetoothHeadset.ACTION_CONNECTION_STATE_CHANGED)
                addAction(BluetoothDevice.ACTION_ACL_CONNECTED)
                addAction(BluetoothDevice.ACTION_ACL_DISCONNECTED)
                addAction(ACTION_BATTERY_LEVEL_CHANGED)
                addAction(BluetoothAdapter.ACTION_STATE_CHANGED)
                addAction(BluetoothDevice.ACTION_BOND_STATE_CHANGED)
            }
            try {
                ContextCompat.registerReceiver(
                    appContext,
                    bluetoothReceiver,
                    filter,
                    ContextCompat.RECEIVER_EXPORTED
                )
            } catch (_: Exception) {
                // AudioDeviceCallback fallback below remains active
            }

            try {
                audioManager.registerAudioDeviceCallback(audioDeviceCallback, mainHandler)
            } catch (_: Exception) {
                // Ignore if unavailable
            }

            isStarted = true
        }

        bindProfileProxiesIfPermitted()
        refresh()
    }

    @Synchronized
    fun stopMonitoring() {
        mainHandler.removeCallbacksAndMessages(null)
        if (isStarted) {
            try {
                appContext.unregisterReceiver(bluetoothReceiver)
            } catch (_: IllegalArgumentException) {
                // Already unregistered
            }
            try {
                audioManager.unregisterAudioDeviceCallback(audioDeviceCallback)
            } catch (_: Exception) {
                // Ignore
            }
            isStarted = false
        }
        val adapter = bluetoothManager?.adapter
        a2dpProxy?.let { proxy ->
            try {
                adapter?.closeProfileProxy(BluetoothProfile.A2DP, proxy)
            } catch (_: Exception) {
                // Ignore
            }
            a2dpProxy = null
        }
        headsetProxy?.let { proxy ->
            try {
                adapter?.closeProfileProxy(BluetoothProfile.HEADSET, proxy)
            } catch (_: Exception) {
                // Ignore
            }
            headsetProxy = null
        }
    }

    @Synchronized
    fun onPermissionStatusChanged() {
        bindProfileProxiesIfPermitted()
        refresh()
    }

    @SuppressLint("MissingPermission")
    fun refresh() {
        if (QaTestHooks.ENABLED) {
            QaTestHooks.currentBluetoothOverride()?.let { override ->
                activeDeviceAddressInternal = null
                _state.value = override
                return
            }
        }
        val adapter = bluetoothManager?.adapter
        val hasPerm = hasBluetoothConnectPermission()
        val btEnabled = try {
            adapter?.isEnabled == true
        } catch (_: Exception) {
            false
        }

        val audioBtOutput = findActiveBluetoothAudioOutput()

        if (!btEnabled || adapter == null) {
            activeDeviceAddressInternal = null
            _state.value = BluetoothConnectionSnapshot(
                hasPermission = hasPerm,
                isBluetoothEnabled = btEnabled,
                isConnected = false,
                isTargetAuraConnected = false
            )
            return
        }

        if (!hasPerm) {
            // Even before BLUETOOTH_CONNECT is granted, AudioDeviceInfo can report an active BT audio route
            if (audioBtOutput != null) {
                val routeName = BluetoothCodecMapper.normalizeDeviceName(audioBtOutput.productName?.toString())
                    .takeIf { it.isNotBlank() }
                val routeAddress = audioBtOutput.address.takeIf { it.isNotBlank() && it != "00:00:00:00:00:00" }
                val targetAura = BluetoothCodecMapper.isTargetAuraConnected(
                    isBluetoothEnabled = true,
                    connectedDeviceName = routeName,
                    universalMode = universalBluetoothEnabled
                )
                activeDeviceAddressInternal = routeAddress
                val codec = BluetoothCodecMapper.audioFormatEncodingsToLabel(audioBtOutput.encodings)
                _state.value = BluetoothConnectionSnapshot(
                    hasPermission = false,
                    isBluetoothEnabled = true,
                    isConnected = targetAura,
                    isTargetAuraConnected = targetAura,
                    connectedDeviceName = routeName,
                    batteryPercent = routeAddress?.let {
                        BluetoothCodecMapper.sanitizeBatteryPercent(batteryCacheByAddress[it])
                    },
                    activeCodecLabel = codec
                )
            } else {
                activeDeviceAddressInternal = null
                _state.value = BluetoothConnectionSnapshot(
                    hasPermission = false,
                    isBluetoothEnabled = true,
                    isConnected = false,
                    isTargetAuraConnected = false
                )
            }
            return
        }

        val connectedDevices = collectConnectedBluetoothDevices()
        val connectedSummaries = connectedDevices.map { device ->
            BluetoothDeviceSummary(
                name = BluetoothCodecMapper.normalizeDeviceName(safeDeviceName(device)),
                address = device.address.orEmpty(),
                isAudioClass = isAudioBluetoothDevice(device)
            )
        }
        val preferredConnectedSummary = BluetoothCodecMapper.selectPreferredDevice(connectedSummaries)
        val activeConnectedDevice = preferredConnectedSummary?.let { summary ->
            connectedDevices.firstOrNull { it.address == summary.address }
        }

        val isConnected = activeConnectedDevice != null || audioBtOutput != null
        val connectedName = activeConnectedDevice?.let {
            BluetoothCodecMapper.normalizeDeviceName(safeDeviceName(it)).takeIf { n -> n.isNotBlank() }
        } ?: audioBtOutput?.productName?.toString()?.let {
            BluetoothCodecMapper.normalizeDeviceName(it).takeIf { n -> n.isNotBlank() }
        }
        val targetAuraConnected = isConnected && BluetoothCodecMapper.isTargetAuraConnected(
            isBluetoothEnabled = true,
            connectedDeviceName = connectedName,
            universalMode = universalBluetoothEnabled
        )
        val connectedAddress = activeConnectedDevice?.address
            ?: audioBtOutput?.address?.takeIf { it.isNotBlank() && it != "00:00:00:00:00:00" }
        activeDeviceAddressInternal = if (targetAuraConnected) connectedAddress else null

        val batteryPercent = if (targetAuraConnected) {
            activeConnectedDevice?.let { readDeviceBatteryLevel(it) }
                ?: connectedAddress?.let { BluetoothCodecMapper.sanitizeBatteryPercent(batteryCacheByAddress[it]) }
        } else {
            null
        }

        val codecLabel = if (targetAuraConnected) {
            readActiveCodecLabel(activeConnectedDevice, audioBtOutput)
        } else {
            null
        }

        _state.value = BluetoothConnectionSnapshot(
            hasPermission = true,
            isBluetoothEnabled = true,
            isConnected = targetAuraConnected,
            isTargetAuraConnected = targetAuraConnected,
            connectedDeviceName = connectedName,
            batteryPercent = batteryPercent,
            activeCodecLabel = codecLabel
        )
    }

    /**
     * Safely returns the currently connected target Monster Aura fit D02 [BluetoothDevice] when
     * `BLUETOOTH_CONNECT` is granted, or `null` if disconnected or unpermitted.
     */
    @SuppressLint("MissingPermission")
    fun getConnectedTargetBluetoothDevice(): BluetoothDevice? {
        if (!hasBluetoothConnectPermission()) return null
        val targetAddress = activeDeviceAddressInternal ?: return null
        return try {
            collectConnectedBluetoothDevices().firstOrNull { it.address == targetAddress }
                ?: bluetoothManager?.adapter?.let { safeBondedDevices(it) }
                    ?.firstOrNull { it.address == targetAddress }
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Attempts to unpair the active Bluetooth device safely, falling back cleanly to
     * Android Bluetooth Settings when Android 15 restricts removeBond().
     */
    @SuppressLint("MissingPermission")
    fun forgetCurrentDevice(context: Context) {
        val adapter = bluetoothManager?.adapter
        var removed = false

        if (hasBluetoothConnectPermission() && adapter != null) {
            val targetAddress = activeDeviceAddressInternal
            val targetDevice = safeBondedDevices(adapter).firstOrNull { it.address == targetAddress }
            if (targetDevice != null) {
                targetAddress?.let { batteryCacheByAddress.remove(it) }
                removed = try {
                    val method = targetDevice.javaClass.getMethod("removeBond")
                    (method.invoke(targetDevice) as? Boolean) == true
                } catch (_: Throwable) {
                    false
                }
            }
        }

        if (!removed && _state.value.isConnected) {
            openBluetoothSettings(context)
        }
        refresh()
    }

    /**
     * Safely attempts to request AAC HD (type 1) or SBC (type 0) A2DP codec preference on the
     * active connected Bluetooth device via guarded reflection, then refreshes codec readout.
     */
    @SuppressLint("MissingPermission")
    fun applyPreferredCodec(forceAacHd: Boolean) {
        val proxy = a2dpProxy
        val adapter = bluetoothManager?.adapter
        val targetAddress = activeDeviceAddressInternal
        if (proxy != null && adapter != null && targetAddress != null && hasBluetoothConnectPermission()) {
            val device = collectConnectedBluetoothDevices().firstOrNull { it.address == targetAddress }
            if (device != null) {
                try {
                    val codecConfigClass = Class.forName("android.bluetooth.BluetoothCodecConfig")
                    val builderClass = Class.forName("android.bluetooth.BluetoothCodecConfig\$Builder")
                    val builder = builderClass.getDeclaredConstructor().newInstance()
                    val codecType = if (forceAacHd) 1 else 0 // 1 = AAC, 0 = SBC
                    val codecPriority = 1_000_000 // CODEC_PRIORITY_HIGHEST
                    builderClass.getMethod("setCodecType", Int::class.javaPrimitiveType).invoke(builder, codecType)
                    builderClass.getMethod("setCodecPriority", Int::class.javaPrimitiveType).invoke(builder, codecPriority)
                    val builtConfig = builderClass.getMethod("build").invoke(builder)
                    proxy.javaClass.getMethod(
                        "setCodecConfigPreference",
                        BluetoothDevice::class.java,
                        codecConfigClass
                    ).invoke(proxy, device, builtConfig)
                } catch (_: Throwable) {
                    // Android 15 restricts setCodecConfigPreference for non-system apps; safe no-op
                }
            }
        }
        refresh()
    }

    fun openBluetoothSettings(context: Context) {
        try {
            val intent = Intent(Settings.ACTION_BLUETOOTH_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        } catch (_: Exception) {
            // Ignore if settings activity unavailable
        }
    }

    @SuppressLint("MissingPermission")
    private fun bindProfileProxiesIfPermitted() {
        val adapter = bluetoothManager?.adapter ?: return
        if (!hasBluetoothConnectPermission()) return
        try {
            if (a2dpProxy == null) {
                adapter.getProfileProxy(appContext, profileListener, BluetoothProfile.A2DP)
            }
            if (headsetProxy == null) {
                adapter.getProfileProxy(appContext, profileListener, BluetoothProfile.HEADSET)
            }
        } catch (_: Exception) {
            // Ignore on restricted profiles
        }
    }

    @SuppressLint("MissingPermission")
    private fun collectConnectedBluetoothDevices(): List<BluetoothDevice> {
        val result = LinkedHashMap<String, BluetoothDevice>()
        try {
            a2dpProxy?.connectedDevices?.forEach { device ->
                result[device.address] = device
            }
        } catch (_: Exception) {
            // Ignore proxy errors
        }
        try {
            headsetProxy?.connectedDevices?.forEach { device ->
                result.putIfAbsent(device.address, device)
            }
        } catch (_: Exception) {
            // Ignore proxy errors
        }
        return result.values.toList()
    }

    @SuppressLint("MissingPermission")
    private fun safeBondedDevices(adapter: BluetoothAdapter): List<BluetoothDevice> {
        return try {
            adapter.bondedDevices?.toList().orEmpty()
        } catch (_: SecurityException) {
            emptyList()
        } catch (_: Exception) {
            emptyList()
        }
    }

    @SuppressLint("MissingPermission")
    private fun safeDeviceName(device: BluetoothDevice): String? {
        return try {
            device.name?.takeIf { it.isNotBlank() }
        } catch (_: SecurityException) {
            null
        } catch (_: Exception) {
            null
        }
    }

    @SuppressLint("MissingPermission")
    private fun isAudioBluetoothDevice(device: BluetoothDevice): Boolean {
        return try {
            val btClass = device.bluetoothClass ?: return true
            btClass.majorDeviceClass == BluetoothClass.Device.Major.AUDIO_VIDEO ||
                btClass.hasService(BluetoothClass.Service.AUDIO) ||
                btClass.hasService(BluetoothClass.Service.RENDER)
        } catch (_: Exception) {
            true
        }
    }

    private fun readDeviceBatteryLevel(device: BluetoothDevice): Int? {
        val cached = BluetoothCodecMapper.sanitizeBatteryPercent(batteryCacheByAddress[device.address])
        if (cached != null) return cached

        val queried = try {
            val method = device.javaClass.getMethod("getBatteryLevel")
            method.invoke(device) as? Int
        } catch (_: Throwable) {
            null
        }
        return BluetoothCodecMapper.sanitizeBatteryPercent(queried)
    }

    private fun readActiveCodecLabel(
        device: BluetoothDevice?,
        audioOutput: AudioDeviceInfo?
    ): String? {
        val proxy = a2dpProxy
        if (proxy != null && device != null) {
            val reflectedCodecType = try {
                val statusMethod = proxy.javaClass.getMethod("getCodecStatus", BluetoothDevice::class.java)
                val codecStatus = statusMethod.invoke(proxy, device)
                val configMethod = codecStatus?.javaClass?.getMethod("getCodecConfig")
                val codecConfig = configMethod?.invoke(codecStatus)
                val typeMethod = codecConfig?.javaClass?.getMethod("getCodecType")
                typeMethod?.invoke(codecConfig) as? Int
            } catch (_: Throwable) {
                null
            }
            if (reflectedCodecType != null) {
                BluetoothCodecMapper.codecTypeIdToLabel(reflectedCodecType)?.let { return it }
            }
        }

        return BluetoothCodecMapper.audioFormatEncodingsToLabel(audioOutput?.encodings)
    }

    private fun findActiveBluetoothAudioOutput(): AudioDeviceInfo? {
        return try {
            audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
                .firstOrNull { isBluetoothAudioOutput(it) }
        } catch (_: Exception) {
            null
        }
    }

    private fun isBluetoothAudioOutput(device: AudioDeviceInfo): Boolean {
        return device.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ||
            device.type == AudioDeviceInfo.TYPE_BLE_HEADSET
    }

    private fun Intent.getBluetoothDeviceExtra(): BluetoothDevice? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
        } else {
            @Suppress("DEPRECATION")
            getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
        }
    }

    companion object {
        const val ACTION_BATTERY_LEVEL_CHANGED = "android.bluetooth.device.action.BATTERY_LEVEL_CHANGED"
        const val EXTRA_BATTERY_LEVEL = "android.bluetooth.device.extra.BATTERY_LEVEL"

        @Volatile
        private var instance: BluetoothDeviceMonitor? = null

        fun getInstance(context: Context): BluetoothDeviceMonitor {
            return instance ?: synchronized(this) {
                instance ?: BluetoothDeviceMonitor(context.applicationContext).also { instance = it }
            }
        }
    }
}
