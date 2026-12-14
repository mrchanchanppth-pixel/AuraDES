package com.aurades.app.audio

import com.aurades.app.data.FocusSoundOption
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Lightweight, zero-allocation procedural stereo PCM synthesizer (44.1 kHz, 16-bit stereo)
 * for AuraPod Pro Background Focus Sounds (White Noise, Rain, Ocean Waves, Soft Fireplace).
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

    // White Noise / shared filter states
    private var lp1L = 0f
    private var lp2L = 0f
    private var lp1R = 0f
    private var lp2R = 0f
    private var brownL = 0f
    private var brownR = 0f

    // Rain high-pass + droplet oscillator pool (fixed primitive arrays = zero GC pressure)
    private var rainHpL = 0f
    private var rainPrevLpL = 0f
    private var rainHpR = 0f
    private var rainPrevLpR = 0f
    private val dropPhase = FloatArray(DROPLET_POOL_SIZE)
    private val dropInc = FloatArray(DROPLET_POOL_SIZE)
    private val dropEnv = FloatArray(DROPLET_POOL_SIZE)
    private val dropDecay = FloatArray(DROPLET_POOL_SIZE)
    private val dropPanL = FloatArray(DROPLET_POOL_SIZE)
    private val dropPanR = FloatArray(DROPLET_POOL_SIZE)

    // Ocean Waves (~0.12 Hz LFO)
    private var oceanPhase = 0.0
    private var oceanLpL = 0f
    private var oceanLpR = 0f

    // Soft Fireplace (warm rumble + flame flicker + crackle transient pool)
    private var firePhase1 = 0.0
    private var firePhase2 = 0.0
    private var fireLp1L = 0f
    private var fireLp2L = 0f
    private var fireLp1R = 0f
    private var fireLp2R = 0f
    private val crackleEnv = FloatArray(CRACKLE_POOL_SIZE)
    private val crackleDecay = FloatArray(CRACKLE_POOL_SIZE)
    private val cracklePanL = FloatArray(CRACKLE_POOL_SIZE)
    private val cracklePanR = FloatArray(CRACKLE_POOL_SIZE)
    private val cracklePrev = FloatArray(CRACKLE_POOL_SIZE)

    fun setMode(newMode: FocusSoundOption) {
        if (mode != newMode) {
            mode = newMode
            // Smooth re-fade on mode transition so switching sounds never clicks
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
     * Synthesizes interleaved stereo PCM samples into [output] (`frames * 2` shorts).
     * Returns the number of shorts written.
     */
    fun fillStereoPcm(output: ShortArray, frameCount: Int): Int {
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
            gain += (tgtGain - gain) * GAIN_SMOOTHING_ALPHA

            var sampleL = 0f
            var sampleR = 0f

            when (activeMode) {
                FocusSoundOption.WHITE_NOISE -> {
                    val wL = nextWhite()
                    val wR = nextWhite()
                    lp1L += 0.42f * (wL - lp1L)
                    lp2L += 0.46f * (lp1L - lp2L)
                    lp1R += 0.42f * (wR - lp1R)
                    lp2R += 0.46f * (lp1R - lp2R)
                    brownL = (brownL + 0.03f * wL) * 0.992f
                    brownR = (brownR + 0.03f * wR) * 0.992f
                    sampleL = (lp2L * 0.56f + brownL * 0.40f) * 0.62f
                    sampleR = (lp2R * 0.56f + brownR * 0.40f) * 0.62f
                }

                FocusSoundOption.RAIN -> {
                    val wL = nextWhite()
                    val wR = nextWhite()
                    lp1L += 0.30f * (wL - lp1L)
                    lp1R += 0.30f * (wR - lp1R)
                    rainHpL = 0.955f * (rainHpL + lp1L - rainPrevLpL)
                    rainPrevLpL = lp1L
                    rainHpR = 0.955f * (rainHpR + lp1R - rainPrevLpR)
                    rainPrevLpR = lp1R

                    var dropSumL = 0f
                    var dropSumR = 0f
                    if (nextUnitFloat() < RAIN_DROP_PROBABILITY) {
                        spawnDroplet()
                    }
                    for (slot in 0 until DROPLET_POOL_SIZE) {
                        val env = dropEnv[slot]
                        if (env > 0.001f) {
                            val osc = sin(dropPhase[slot].toDouble()).toFloat() * env
                            dropSumL += osc * dropPanL[slot]
                            dropSumR += osc * dropPanR[slot]
                            dropPhase[slot] += dropInc[slot]
                            if (dropPhase[slot] > TWO_PI_F) dropPhase[slot] -= TWO_PI_F
                            dropEnv[slot] = env * dropDecay[slot]
                        } else if (env > 0f) {
                            dropEnv[slot] = 0f
                        }
                    }

                    sampleL = rainHpL * 0.68f + dropSumL
                    sampleR = rainHpR * 0.68f + dropSumR
                }

                FocusSoundOption.OCEAN_WAVES -> {
                    oceanPhase += OCEAN_LFO_INC
                    if (oceanPhase >= TWO_PI) oceanPhase -= TWO_PI

                    val waveL = 0.5 - 0.5 * cos(oceanPhase)
                    val waveR = 0.5 - 0.5 * cos(oceanPhase - OCEAN_STEREO_PHASE_OFFSET)
                    val swellL = 0.18f + 0.82f * (waveL * waveL).toFloat()
                    val swellR = 0.18f + 0.82f * (waveR * waveR).toFloat()

                    val wL = nextWhite()
                    val wR = nextWhite()
                    val alphaL = 0.035f + 0.155f * swellL
                    val alphaR = 0.035f + 0.155f * swellR
                    oceanLpL += alphaL * (wL - oceanLpL)
                    oceanLpR += alphaR * (wR - oceanLpR)

                    sampleL = oceanLpL * (0.45f + 1.05f * swellL)
                    sampleR = oceanLpR * (0.45f + 1.05f * swellR)
                }

                FocusSoundOption.SOFT_FIREPLACE -> {
                    firePhase1 += FIRE_FLICKER_INC_1
                    firePhase2 += FIRE_FLICKER_INC_2
                    if (firePhase1 >= TWO_PI) firePhase1 -= TWO_PI
                    if (firePhase2 >= TWO_PI) firePhase2 -= TWO_PI

                    val flicker = (0.82 + 0.12 * sin(firePhase1) + 0.06 * sin(firePhase2)).toFloat()

                    val wL = nextWhite()
                    val wR = nextWhite()
                    fireLp1L += 0.016f * (wL - fireLp1L)
                    fireLp2L += 0.022f * (fireLp1L - fireLp2L)
                    fireLp1R += 0.016f * (wR - fireLp1R)
                    fireLp2R += 0.022f * (fireLp1R - fireLp2R)

                    var crackleL = 0f
                    var crackleR = 0f
                    if (nextUnitFloat() < FIRE_CRACKLE_PROBABILITY) {
                        spawnCrackle()
                    }
                    for (slot in 0 until CRACKLE_POOL_SIZE) {
                        val env = crackleEnv[slot]
                        if (env > 0.001f) {
                            val burst = nextWhite()
                            val hp = burst - cracklePrev[slot] * 0.72f
                            cracklePrev[slot] = burst
                            val pop = hp * env
                            crackleL += pop * cracklePanL[slot]
                            crackleR += pop * cracklePanR[slot]
                            crackleEnv[slot] = env * crackleDecay[slot]
                        } else if (env > 0f) {
                            crackleEnv[slot] = 0f
                        }
                    }

                    sampleL = fireLp2L * 3.2f * flicker + crackleL
                    sampleR = fireLp2R * 3.2f * flicker + crackleR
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

    private fun spawnDroplet() {
        for (slot in 0 until DROPLET_POOL_SIZE) {
            if (dropEnv[slot] <= 0.001f) {
                val freqHz = 1150f + nextUnitFloat() * 2100f
                dropPhase[slot] = 0f
                dropInc[slot] = (TWO_PI_F * freqHz) / SAMPLE_RATE
                dropEnv[slot] = 0.06f + nextUnitFloat() * 0.12f
                dropDecay[slot] = 0.9974f + nextUnitFloat() * 0.0018f
                val pan = nextUnitFloat()
                dropPanL[slot] = 1f - pan * 0.75f
                dropPanR[slot] = 0.25f + pan * 0.75f
                return
            }
        }
    }

    private fun spawnCrackle() {
        for (slot in 0 until CRACKLE_POOL_SIZE) {
            if (crackleEnv[slot] <= 0.001f) {
                crackleEnv[slot] = 0.14f + nextUnitFloat() * 0.36f
                crackleDecay[slot] = 0.986f + nextUnitFloat() * 0.010f
                cracklePrev[slot] = 0f
                val pan = nextUnitFloat()
                cracklePanL[slot] = 1f - pan * 0.8f
                cracklePanR[slot] = 0.2f + pan * 0.8f
                return
            }
        }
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
        const val OCEAN_WAVE_LFO_HZ = 0.12

        private const val TWO_PI = 2.0 * PI
        private const val TWO_PI_F = (2.0 * PI).toFloat()
        private const val VOLUME_CURVE_EXP = 1.4f
        private const val GAIN_SMOOTHING_ALPHA = 0.0015f

        private const val DROPLET_POOL_SIZE = 3
        private const val CRACKLE_POOL_SIZE = 4
        private const val RAIN_DROP_PROBABILITY = 0.00038f
        private const val FIRE_CRACKLE_PROBABILITY = 0.00022f

        private const val OCEAN_LFO_INC = TWO_PI * OCEAN_WAVE_LFO_HZ / SAMPLE_RATE
        private const val OCEAN_STEREO_PHASE_OFFSET = 0.32
        private const val FIRE_FLICKER_INC_1 = TWO_PI * 0.29 / SAMPLE_RATE
        private const val FIRE_FLICKER_INC_2 = TWO_PI * 0.67 / SAMPLE_RATE
    }
}
