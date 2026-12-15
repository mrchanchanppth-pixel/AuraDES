package com.aurades.app.bluetooth

import android.media.AudioFormat
import android.os.Build

data class BluetoothDeviceSummary(
    val name: String,
    val address: String,
    val isAudioClass: Boolean = true
)

/**
 * Pure, unit-testable mapping helpers for Stage 4 real Bluetooth device selection,
 * battery level sanitization, and A2DP codec display naming.
 */
object BluetoothCodecMapper {

    private val MULTI_WHITESPACE_REGEX = Regex("""\s+""")

    /**
     * Normalizes raw Bluetooth device names (trimming and collapsing repeated spaces),
     * e.g., "Monster  Aura fit D02 " -> "Monster Aura fit D02".
     */
    fun normalizeDeviceName(raw: String?): String {
        if (raw.isNullOrBlank()) return ""
        return raw.trim().replace(MULTI_WHITESPACE_REGEX, " ")
    }

    /**
     * Case-insensitive, whitespace-normalized match for Monster Aura fit D02 / AuraPod earbuds.
     */
    fun isTargetAuraDevice(rawName: String?): Boolean {
        val normalized = normalizeDeviceName(rawName).lowercase()
        if (normalized.isEmpty()) return false
        return normalized.contains("aura fit d02") ||
            normalized.contains("monster aura") ||
            normalized.contains("aurapod") ||
            (normalized.contains("aura") && normalized.contains("d02")) ||
            normalized == "aura fit" ||
            normalized == "d02"
    }

    /**
     * Pure connection gate: DSP & persistent notification are strictly active ONLY when
     * Bluetooth is ON AND either Monster Aura fit D02 is connected or [universalMode] is enabled
     * with any connected Bluetooth audio device.
     */
    fun isTargetAuraConnected(
        isBluetoothEnabled: Boolean,
        connectedDeviceName: String?,
        universalMode: Boolean = false
    ): Boolean {
        if (!isBluetoothEnabled) return false
        if (universalMode) {
            return normalizeDeviceName(connectedDeviceName).isNotEmpty()
        }
        return isTargetAuraDevice(connectedDeviceName)
    }

    /**
     * Returns a valid percentage in 0..100, or null if Android/device reports -1 / unknown.
     * Never invents fake battery numbers.
     */
    fun sanitizeBatteryPercent(rawLevel: Int?): Int? {
        return rawLevel?.takeIf { it in 0..100 }
    }

    /**
     * Maps Android BluetoothCodecConfig SOURCE_CODEC_TYPE_* integers to user-friendly labels.
     */
    fun codecTypeIdToLabel(codecType: Int): String? {
        return when (codecType) {
            0 -> "SBC Standard"
            1 -> "AAC High Quality"
            2 -> "aptX"
            3 -> "aptX HD"
            4 -> "LDAC"
            5 -> "LC3"
            6 -> "Opus"
            else -> null
        }
    }

    /**
     * Maps public AudioDeviceInfo.encodings arrays (AudioFormat.ENCODING_*) to codec labels
     * when BluetoothA2dp hidden codec status introspection is restricted on Android 15.
     */
    fun audioFormatEncodingsToLabel(encodings: IntArray?): String? {
        if (encodings == null || encodings.isEmpty()) return null
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && encodings.contains(AudioFormat.ENCODING_OPUS)) {
            return "Opus"
        }
        val hasAac = encodings.any { enc ->
            enc == AudioFormat.ENCODING_AAC_LC ||
                enc == AudioFormat.ENCODING_AAC_HE_V1 ||
                enc == AudioFormat.ENCODING_AAC_HE_V2 ||
                enc == AudioFormat.ENCODING_AAC_ELD ||
                enc == AudioFormat.ENCODING_AAC_XHE
        }
        if (hasAac) return "AAC High Quality"
        if (encodings.contains(AudioFormat.ENCODING_MP3)) return "MP3"
        return null
    }

    /**
     * Picks the best matching earbud/headset from connected or bonded Bluetooth devices,
     * prioritizing Aura Fit D02 / Monster earbuds, then audio-class devices.
     */
    fun selectPreferredDevice(candidates: List<BluetoothDeviceSummary>): BluetoothDeviceSummary? {
        if (candidates.isEmpty()) return null
        return candidates.maxByOrNull { scoreCandidate(it) }
    }

    private fun scoreCandidate(device: BluetoothDeviceSummary): Int {
        val normalized = normalizeDeviceName(device.name)
        val lower = normalized.lowercase()
        var score = if (device.isAudioClass) 20 else 0
        if (isTargetAuraDevice(normalized)) score += 120
        if (lower.contains("aura") || lower.contains("d02")) score += 40
        if (lower.contains("monster")) score += 60
        if (lower.contains("pod") || lower.contains("bud") || lower.contains("ear") ||
            lower.contains("head") || lower.contains("tws")
        ) {
            score += 30
        }
        if (normalized.isNotBlank()) score += 5
        return score
    }
}
