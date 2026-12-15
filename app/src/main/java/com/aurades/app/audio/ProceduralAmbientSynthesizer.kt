package com.aurades.app.audio

import com.aurades.app.data.FocusSoundOption
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Warm, zero-allocation procedural stereo PCM synthesizer (44.1 kHz, 16-bit stereo) for
 * AuraPod Pro Background Focus Sounds (`Soft Rain`, `Deep Brown Noise`, `Ocean Waves`,
 * `Night Breeze`).
 *
 * Uses multi-stage warm low-pass filtering (Paul Kellet pink-noise cores + 2-pole/3-pole
 * Butterworth-like warm roll-off + slow stereo breathing LFOs) to eliminate harsh/tinny
 * high-frequency static hiss while providing silky seamless looping and click-free fades.
 */
class ProceduralAmbientSynthesizer(
    seed: Long = 0x5DEECE66DL
) {
    @Volatile
    private var mode: FocusSoundOption = FocusSoundOption.OFF

    @Volatile
    private var targetGain: Float = 0.65f.pow(VOLUME_CURVE_EXP)

    @Volatile
    private var softwareBalance: Float = 0f

    private var currentGain: Float = 0f
    private var rngState: Long = if (seed == 0L) 0x5DEECE66DL else seed

    // Dual independent Paul Kellet pink-noise filter banks (Left & Right)
    private var pkL0 = 0f; private var pkL1 = 0f; private var pkL2 = 0f
    private var pkL3 = 0f; private var pkL4 = 0f; private var pkL5 = 0f; private var pkL6 = 0f
    private var pkR0 = 0f; private var pkR1 = 0f; private var pkR2 = 0f
    private var pkR3 = 0f; private var pkR4 = 0f; private var pkR5 = 0f; private var pkR6 = 0f

    // Shared 3-stage warm low-pass filter states (L & R)
    private var lp1L = 0f; private var lp2L = 0f; private var lp3L = 0f
    private var lp1R = 0f; private var lp2R = 0f; private var lp3R = 0f

    // Subtle DC / sub-rumble blocker states (keeps headroom clean on 13 mm dynamic drivers)
    private var dcPrevInL = 0f; private var dcPrevOutL = 0f
    private var dcPrevInR = 0f; private var dcPrevOutR = 0f

    // Deep Brown Noise warm integrators
    private var brown1L = 0f; private var brown2L = 0f
    private var brown1R = 0f; private var brown2R = 0f
    private var brownDriftPhase = 0.0

    // Soft Rain slow stereo breathing + soft low-passed rainfall patter texture
    private var rainBreathPhase = 0.0
    private var rainPatterEnvL = 0f
    private var rainPatterEnvR = 0f

    // Ocean Waves dual-LFO stereo surf swell
    private var oceanPrimaryPhase = 0.0
    private var oceanTidalPhase = 0.0

    // Night Breeze dual-band slow stereo pine wind
    private var breezePhase1 = 0.0
    private var breezePhase2 = 0.0
    private var breezeLp1L = 0f; private var breezeLp2L = 0f
    private var breezeLp1R = 0f; private var breezeLp2R = 0f

    fun setMode(newMode: FocusSoundOption) {
        if (mode != newMode) {
            mode = newMode
            // Smooth re-fade on preset switch so transitions never click
            currentGain = 0f
        }
    }

    fun getMode(): FocusSoundOption = mode

    fun setVolumePercent(volumePercent: Int) {
        val normalized = volumePercent.coerceIn(0, 100) / 100f
        targetGain = if (normalized <= 0f) 0f else normalized.pow(VOLUME_CURVE_EXP)
    }

    /**
     * Optional software balance fallback (-1.0f..+1.0f) used only when HAL DynamicsProcessing
     * is unavailable for the AudioTrack session. Keep at 0f when DynamicsProcessing is attached.
     */
    fun setSoftwareBalance(normalizedBalance: Float) {
        softwareBalance = normalizedBalance.coerceIn(-1f, 1f)
    }

    fun resetFadeIn() {
        currentGain = 0f
    }

    /**
     * Smoothly ramps [currentGain] down to 0 over the next chunk before pausing/stopping.
     */
    fun fadeOutIntoBuffer(output: ShortArray, frameCount: Int): Int {
        val savedTarget = targetGain
        targetGain = 0f
        val written = fillStereoPcm(output, frameCount, customGainAlpha = FADE_OUT_ALPHA)
        targetGain = savedTarget
        currentGain = 0f
        return written
    }

    /**
     * Synthesizes interleaved stereo PCM samples into [output] (`frames * 2` shorts).
     * Returns the number of shorts written.
     */
    fun fillStereoPcm(
        output: ShortArray,
        frameCount: Int,
        customGainAlpha: Float = GAIN_SMOOTHING_ALPHA
    ): Int {
        val frames = minOf(frameCount, output.size / 2)
        val activeMode = mode
        if (activeMode == FocusSoundOption.OFF) {
            for (i in 0 until frames * 2) {
                output[i] = 0
            }
            currentGain = 0f
            return frames * 2
        }

        val bal = softwareBalance
        val balLeft = if (bal > 0f) (1f - bal).coerceIn(0f, 1f) else 1f
        val balRight = if (bal < 0f) (1f + bal).coerceIn(0f, 1f) else 1f

        val tgtGain = targetGain
        var gain = currentGain

        for (f in 0 until frames) {
            gain += (tgtGain - gain) * customGainAlpha

            var sampleL = 0f
            var sampleR = 0f

            when (activeMode) {
                FocusSoundOption.SOFT_RAIN -> {
                    // Silky warm rainfall: Paul Kellet pink noise -> 2-pole ~1.3 kHz warm LP + gentle stereo breath
                    rainBreathPhase += RAIN_BREATH_INC
                    if (rainBreathPhase >= TWO_PI) rainBreathPhase -= TWO_PI

                    val breathL = 0.88f + 0.12f * sin(rainBreathPhase).toFloat()
                    val breathR = 0.88f + 0.12f * sin(rainBreathPhase + 0.85).toFloat()

                    val pinkL = nextPinkLeft()
                    val pinkR = nextPinkRight()

                    // Soft warm 2-stage low-pass eliminates all brittle 5-20 kHz static hiss
                    lp1L += 0.16f * (pinkL - lp1L)
                    lp2L += 0.19f * (lp1L - lp2L)
                    lp1R += 0.16f * (pinkR - lp1R)
                    lp2R += 0.19f * (lp1R - lp2R)

                    // Subtle low-passed patter modulation (soft drops on foliage, zero metallic pings)
                    if (nextUnitFloat() < SOFT_PATTER_PROBABILITY) {
                        val amp = 0.10f + nextUnitFloat() * 0.14f
                        if (nextUnitFloat() < 0.5f) {
                            rainPatterEnvL = maxOf(rainPatterEnvL, amp)
                        } else {
                            rainPatterEnvR = maxOf(rainPatterEnvR, amp)
                        }
                    }
                    rainPatterEnvL *= 0.9965f
                    rainPatterEnvR *= 0.9965f

                    val warmL = lp2L * (breathL + rainPatterEnvL)
                    val warmR = lp2R * (breathR + rainPatterEnvR)

                    // Gentle ~75 Hz high-pass keeps rain airy without muddy sub-bass buildup
                    sampleL = dcBlockLeft(warmL, 0.989f) * 0.85f
                    sampleR = dcBlockRight(warmR, 0.989f) * 0.85f
                }

                FocusSoundOption.DEEP_BROWN_NOISE -> {
                    // Velvety deep brown noise: 2-stage leaky Brownian + ~220 Hz warm LP + slow stereo warmth
                    brownDriftPhase += BROWN_DRIFT_INC
                    if (brownDriftPhase >= TWO_PI) brownDriftPhase -= TWO_PI

                    val driftL = 0.92f + 0.08f * sin(brownDriftPhase).toFloat()
                    val driftR = 0.92f + 0.08f * cos(brownDriftPhase).toFloat()

                    val wL = nextWhite()
                    val wR = nextWhite()

                    brown1L = (brown1L + 0.018f * wL) * 0.9935f
                    brown2L += 0.038f * (brown1L - brown2L)
                    brown1R = (brown1R + 0.018f * wR) * 0.9935f
                    brown2R += 0.038f * (brown1R - brown2R)

                    // Subtle cross-blend (20%) for cohesive warm binaural pillow
                    val monoCore = (brown2L + brown2R) * 0.10f
                    sampleL = dcBlockLeft((brown2L * 0.85f + monoCore) * driftL, 0.996f) * 2.15f
                    sampleR = dcBlockRight((brown2R * 0.85f + monoCore) * driftR, 0.996f) * 2.15f
                }

                FocusSoundOption.OCEAN_WAVES -> {
                    // Silky dual-LFO stereo surf: warm brown+pink bed modulated smoothly from 130 Hz to 820 Hz
                    oceanPrimaryPhase += OCEAN_PRIMARY_INC
                    oceanTidalPhase += OCEAN_TIDAL_INC
                    if (oceanPrimaryPhase >= TWO_PI) oceanPrimaryPhase -= TWO_PI
                    if (oceanTidalPhase >= TWO_PI) oceanTidalPhase -= TWO_PI

                    val tidal = (0.76 + 0.24 * sin(oceanTidalPhase)).toFloat()
                    val rawWaveL = 0.5 - 0.5 * cos(oceanPrimaryPhase)
                    val rawWaveR = 0.5 - 0.5 * cos(oceanPrimaryPhase - OCEAN_STEREO_PHASE_OFFSET)
                    val swellL = (0.16f + 0.84f * (rawWaveL * rawWaveL).toFloat()) * tidal
                    val swellR = (0.16f + 0.84f * (rawWaveR * rawWaveR).toFloat()) * tidal

                    val pinkL = nextPinkLeft()
                    val pinkR = nextPinkRight()

                    // 2-pole variable warm low-pass: deep calm rumble in trough -> silky surf on crest
                    val alphaL = 0.018f + 0.095f * swellL
                    val alphaR = 0.018f + 0.095f * swellR
                    lp1L += alphaL * (pinkL - lp1L)
                    lp2L += (alphaL * 1.15f) * (lp1L - lp2L)
                    lp1R += alphaR * (pinkR - lp1R)
                    lp2R += (alphaR * 1.15f) * (lp1R - lp2R)

                    sampleL = dcBlockLeft(lp2L * (0.55f + 1.15f * swellL), 0.995f) * 0.92f
                    sampleR = dcBlockRight(lp2R * (0.55f + 1.15f * swellR), 0.995f) * 0.92f
                }

                FocusSoundOption.NIGHT_BREEZE -> {
                    // Hypnotic warm night wind: dual slow stereo LFOs sweeping 170-560 Hz 2-pole warm LP
                    breezePhase1 += BREEZE_LFO_1_INC
                    breezePhase2 += BREEZE_LFO_2_INC
                    if (breezePhase1 >= TWO_PI) breezePhase1 -= TWO_PI
                    if (breezePhase2 >= TWO_PI) breezePhase2 -= TWO_PI

                    val gustL = (0.45 + 0.35 * sin(breezePhase1) + 0.20 * sin(breezePhase2)).toFloat().coerceIn(0.15f, 1.0f)
                    val gustR = (0.45 + 0.35 * sin(breezePhase1 + 1.1) + 0.20 * cos(breezePhase2)).toFloat().coerceIn(0.15f, 1.0f)

                    val pinkL = nextPinkLeft()
                    val pinkR = nextPinkRight()

                    val cutL = 0.024f + 0.058f * gustL
                    val cutR = 0.024f + 0.058f * gustR
                    breezeLp1L += cutL * (pinkL - breezeLp1L)
                    breezeLp2L += cutL * (breezeLp1L - breezeLp2L)
                    breezeLp1R += cutR * (pinkR - breezeLp1R)
                    breezeLp2R += cutR * (breezeLp1R - breezeLp2R)

                    // Extra smoothing stage guarantees velvety night air with zero high-frequency hiss
                    lp3L += 0.085f * (breezeLp2L - lp3L)
                    lp3R += 0.085f * (breezeLp2R - lp3R)

                    sampleL = dcBlockLeft(lp3L * (0.65f + 0.95f * gustL), 0.993f) * 1.25f
                    sampleR = dcBlockRight(lp3R * (0.65f + 0.95f * gustR), 0.993f) * 1.25f
                }

                FocusSoundOption.OFF -> Unit
            }

            val outL = softClip(sampleL * gain * balLeft)
            val outR = softClip(sampleR * gain * balRight)
            val idx = f * 2
            output[idx] = (outL * Short.MAX_VALUE).roundToInt()
                .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                .toShort()
            output[idx + 1] = (outR * Short.MAX_VALUE).roundToInt()
                .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                .toShort()
        }

        currentGain = gain
        return frames * 2
    }

    private fun nextPinkLeft(): Float {
        val w = nextWhite()
        pkL0 = 0.99886f * pkL0 + w * 0.0555179f
        pkL1 = 0.99332f * pkL1 + w * 0.0750759f
        pkL2 = 0.96900f * pkL2 + w * 0.1538520f
        pkL3 = 0.86650f * pkL3 + w * 0.3104856f
        pkL4 = 0.55000f * pkL4 + w * 0.5329522f
        pkL5 = -0.7616f * pkL5 - w * 0.0168980f
        val pink = (pkL0 + pkL1 + pkL2 + pkL3 + pkL4 + pkL5 + pkL6 + w * 0.5362f) * 0.13f
        pkL6 = w * 0.115926f
        return pink
    }

    private fun nextPinkRight(): Float {
        val w = nextWhite()
        pkR0 = 0.99886f * pkR0 + w * 0.0555179f
        pkR1 = 0.99332f * pkR1 + w * 0.0750759f
        pkR2 = 0.96900f * pkR2 + w * 0.1538520f
        pkR3 = 0.86650f * pkR3 + w * 0.3104856f
        pkR4 = 0.55000f * pkR4 + w * 0.5329522f
        pkR5 = -0.7616f * pkR5 - w * 0.0168980f
        val pink = (pkR0 + pkR1 + pkR2 + pkR3 + pkR4 + pkR5 + pkR6 + w * 0.5362f) * 0.13f
        pkR6 = w * 0.115926f
        return pink
    }

    private fun dcBlockLeft(input: Float, alpha: Float): Float {
        val out = alpha * (dcPrevOutL + input - dcPrevInL)
        dcPrevInL = input
        dcPrevOutL = out
        return out
    }

    private fun dcBlockRight(input: Float, alpha: Float): Float {
        val out = alpha * (dcPrevOutR + input - dcPrevInR)
        dcPrevInR = input
        dcPrevOutR = out
        return out
    }

    private fun softClip(x: Float): Float {
        val shaped = x / (1f + abs(x) * 0.35f)
        return shaped.coerceIn(-0.98f, 0.98f)
    }

    private fun nextRandomLong(): Long {
        var x = rngState
        x = x xor (x shl 13)
        x = x xor (x ushr 7)
        x = x xor (x shl 17)
        rngState = x
        return x
    }

    private fun nextUnitFloat(): Float {
        return (nextRandomLong() ushr 40).toInt() / 16_777_216.0f
    }

    private fun nextWhite(): Float {
        return nextUnitFloat() * 2.0f - 1.0f
    }

    companion object {
        const val SAMPLE_RATE = 44_100
        const val OCEAN_WAVE_LFO_HZ = 0.11

        private const val TWO_PI = 2.0 * PI
        private const val VOLUME_CURVE_EXP = 1.4f
        private const val GAIN_SMOOTHING_ALPHA = 0.0008f
        private const val FADE_OUT_ALPHA = 0.0035f

        private const val SOFT_PATTER_PROBABILITY = 0.00055f

        private const val RAIN_BREATH_INC = TWO_PI * 0.07 / SAMPLE_RATE
        private const val BROWN_DRIFT_INC = TWO_PI * 0.045 / SAMPLE_RATE
        private const val OCEAN_PRIMARY_INC = TWO_PI * OCEAN_WAVE_LFO_HZ / SAMPLE_RATE
        private const val OCEAN_TIDAL_INC = TWO_PI * 0.043 / SAMPLE_RATE
        private const val OCEAN_STEREO_PHASE_OFFSET = 0.42
        private const val BREEZE_LFO_1_INC = TWO_PI * 0.075 / SAMPLE_RATE
        private const val BREEZE_LFO_2_INC = TWO_PI * 0.125 / SAMPLE_RATE

        fun perceptualVolumeGain(volumePercent: Int): Float {
            val normalized = volumePercent.coerceIn(0, 100) / 100f
            return if (normalized <= 0f) 0f else normalized.pow(VOLUME_CURVE_EXP)
        }
    }
}
