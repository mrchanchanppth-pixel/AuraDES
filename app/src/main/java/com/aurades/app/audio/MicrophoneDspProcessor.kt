package com.aurades.app.audio

import com.aurades.app.data.MicBoostMode
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Pure, zero-allocation real-time 16-bit mono PCM voice processor for Stage 5 Microphone Boost.
 *
 * Modes:
 * - NORMAL: Clean voice pass-through scaled smoothly by Microphone Gain (DC blocker only).
 * - CLEAR_VOICE: 100 Hz high-pass filter + gentle soft noise gate + subtle vocal clarity boost.
 * - OUTDOOR_ENC: Stronger 150 Hz 2nd-order wind/rumble HPF + tighter soft noise gate.
 */
class MicrophoneDspProcessor(
    private val sampleRateHz: Int = DEFAULT_SAMPLE_RATE
) {
    @Volatile
    private var mode: MicBoostMode = MicBoostMode.CLEAR_VOICE

    @Volatile
    private var targetGainLinear: Float = gainLinearForPercent(MicBoostMode.CLEAR_VOICE.defaultGain)

    private var currentGainLinear: Float = 0f

    // Filter state variables (zero allocations inside audio loop)
    private var dcPrevIn = 0f
    private var dcPrevOut = 0f

    private var hp1PrevIn = 0f
    private var hp1PrevOut = 0f
    private var hp2PrevIn = 0f
    private var hp2PrevOut = 0f

    private var presencePrevIn = 0f
    private var presencePrevOut = 0f

    private var gateEnvelope = 0f

    // Precomputed single-pole RC filter coefficients
    private val dcAlpha = highPassAlpha(20.0, sampleRateHz)
    private val hp100Alpha = highPassAlpha(CLEAR_VOICE_HPF_HZ, sampleRateHz)
    private val hp150Alpha = highPassAlpha(OUTDOOR_ENC_HPF_HZ, sampleRateHz)
    private val presenceAlpha = highPassAlpha(VOCAL_PRESENCE_HPF_HZ, sampleRateHz)

    private val gateAttackAlpha = envelopeAlpha(3.0, sampleRateHz)
    private val gateReleaseClearAlpha = envelopeAlpha(80.0, sampleRateHz)
    private val gateReleaseOutdoorAlpha = envelopeAlpha(55.0, sampleRateHz)

    fun setMode(newMode: MicBoostMode) {
        if (mode != newMode) {
            mode = newMode
        }
    }

    fun getMode(): MicBoostMode = mode

    fun setGainPercent(percent: Int) {
        targetGainLinear = gainLinearForPercent(percent)
    }

    fun resetState() {
        currentGainLinear = 0f
        dcPrevIn = 0f
        dcPrevOut = 0f
        hp1PrevIn = 0f
        hp1PrevOut = 0f
        hp2PrevIn = 0f
        hp2PrevOut = 0f
        presencePrevIn = 0f
        presencePrevOut = 0f
        gateEnvelope = 0f
    }

    /**
     * Processes [sampleCount] mono 16-bit PCM samples in-place inside [buffer].
     */
    fun processInPlace(buffer: ShortArray, sampleCount: Int) {
        val count = minOf(sampleCount, buffer.size)
        val activeMode = mode
        val tgtGain = targetGainLinear
        var gain = currentGainLinear

        for (i in 0 until count) {
            gain += (tgtGain - gain) * GAIN_SMOOTHING_ALPHA
            val raw = buffer[i].toFloat() / Short.MAX_VALUE.toFloat()

            val shaped = when (activeMode) {
                MicBoostMode.NORMAL -> {
                    val dcBlocked = dcAlpha * (dcPrevOut + raw - dcPrevIn)
                    dcPrevIn = raw
                    dcPrevOut = dcBlocked
                    dcBlocked
                }

                MicBoostMode.CLEAR_VOICE -> {
                    // 1. 100 Hz high-pass filter removes desk/room low-frequency rumble
                    val hp = hp100Alpha * (hp1PrevOut + raw - hp1PrevIn)
                    hp1PrevIn = raw
                    hp1PrevOut = hp

                    // 2. Gentle soft noise gate reduces steady background hum without choppy cuts
                    val gated = hp * computeSoftGateMultiplier(
                        level = abs(hp),
                        threshold = CLEAR_VOICE_GATE_THRESHOLD,
                        floorGain = CLEAR_VOICE_GATE_FLOOR,
                        releaseAlpha = gateReleaseClearAlpha
                    )

                    // 3. Subtle vocal clarity presence shelf (~1.6 kHz+)
                    val presenceHp = presenceAlpha * (presencePrevOut + gated - presencePrevIn)
                    presencePrevIn = gated
                    presencePrevOut = presenceHp
                    gated + presenceHp * 0.28f
                }

                MicBoostMode.OUTDOOR_ENC -> {
                    // 1. Stronger 150 Hz 2nd-order (cascaded) high-pass rejects wind gusts & street rumble
                    val stage1 = hp150Alpha * (hp1PrevOut + raw - hp1PrevIn)
                    hp1PrevIn = raw
                    hp1PrevOut = stage1

                    val stage2 = hp150Alpha * (hp2PrevOut + stage1 - hp2PrevIn)
                    hp2PrevIn = stage1
                    hp2PrevOut = stage2

                    // 2. Tighter soft noise gate attenuates traffic & outdoor wind between words
                    val gated = stage2 * computeSoftGateMultiplier(
                        level = abs(stage2),
                        threshold = OUTDOOR_ENC_GATE_THRESHOLD,
                        floorGain = OUTDOOR_ENC_GATE_FLOOR,
                        releaseAlpha = gateReleaseOutdoorAlpha
                    )

                    // 3. Focused speech intelligibility lift
                    val presenceHp = presenceAlpha * (presencePrevOut + gated - presencePrevIn)
                    presencePrevIn = gated
                    presencePrevOut = presenceHp
                    gated + presenceHp * 0.32f
                }
            }

            val boosted = softClip(shaped * gain)
            buffer[i] = (boosted * Short.MAX_VALUE).roundToInt()
                .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                .toShort()
        }

        currentGainLinear = gain
    }

    private fun computeSoftGateMultiplier(
        level: Float,
        threshold: Float,
        floorGain: Float,
        releaseAlpha: Float
    ): Float {
        val alpha = if (level > gateEnvelope) gateAttackAlpha else releaseAlpha
        gateEnvelope += alpha * (level - gateEnvelope)

        if (gateEnvelope >= threshold) return 1.0f
        val normalized = (gateEnvelope / threshold).coerceIn(0f, 1f)
        return floorGain + (1.0f - floorGain) * (normalized * normalized)
    }

    private fun softClip(sample: Float): Float {
        val shaped = sample / (1f + abs(sample) * 0.35f)
        return shaped.coerceIn(-0.98f, 0.98f)
    }

    companion object {
        const val DEFAULT_SAMPLE_RATE = 16_000
        const val CLEAR_VOICE_HPF_HZ = 100.0
        const val OUTDOOR_ENC_HPF_HZ = 150.0
        private const val VOCAL_PRESENCE_HPF_HZ = 1600.0

        const val CLEAR_VOICE_GATE_THRESHOLD = 0.014f
        const val CLEAR_VOICE_GATE_FLOOR = 0.12f
        const val OUTDOOR_ENC_GATE_THRESHOLD = 0.032f
        const val OUTDOOR_ENC_GATE_FLOOR = 0.04f

        private const val GAIN_SMOOTHING_ALPHA = 0.006f

        /**
         * Maps Microphone Gain UI slider (0..100%) to linear multiplier:
         * 0% -> 0.0x, 50% -> 1.0x (unity), 100% -> 2.4x (+7.6 dB boost).
         */
        fun gainLinearForPercent(percent: Int): Float {
            val clamped = percent.coerceIn(0, 100)
            return if (clamped <= 50) {
                clamped / 50f
            } else {
                1.0f + ((clamped - 50f) / 50f) * 1.4f
            }
        }

        private fun highPassAlpha(cutoffHz: Double, sampleRateHz: Int): Float {
            val dt = 1.0 / sampleRateHz.toDouble()
            val rc = 1.0 / (2.0 * PI * cutoffHz)
            return (rc / (rc + dt)).toFloat()
        }

        private fun envelopeAlpha(timeMs: Double, sampleRateHz: Int): Float {
            val samples = (timeMs * sampleRateHz / 1000.0).coerceAtLeast(1.0)
            return (1.0 / samples).toFloat().coerceIn(0.0001f, 1.0f)
        }
    }
}
