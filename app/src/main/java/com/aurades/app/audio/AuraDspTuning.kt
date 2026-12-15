package com.aurades.app.audio

import com.aurades.app.data.SoundMode
import com.aurades.app.data.SubBassPreset
import com.aurades.app.data.SurroundPreset
import com.aurades.app.data.VocalPreset
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.roundToInt

/**
 * Parameters for one Multi-Band Compressor (MBC) band inside Android's DynamicsProcessing.
 */
data class MbcBandSpec(
    val enabled: Boolean,
    val cutoffFrequencyHz: Float,
    val attackTimeMs: Float,
    val releaseTimeMs: Float,
    val ratio: Float,
    val thresholdDb: Float,
    val kneeWidthDb: Float,
    val noiseGateThresholdDb: Float = -90f,
    val expanderRatio: Float = 1.0f,
    val preGainDb: Float = 0f,
    val postGainDb: Float = 0f
)

/**
 * Parameters for the final Output Limiter stage inside Android's DynamicsProcessing.
 */
data class LimiterSpec(
    val enabled: Boolean = true,
    val linkGroup: Int = 0,
    val attackTimeMs: Float = 1.0f,
    val releaseTimeMs: Float = 60.0f,
    val ratio: Float = 10.0f,
    val thresholdDb: Float = -0.5f,
    val postGainDb: Float = 0.0f
)

/**
 * Complete resolved real-time DSP snapshot applied atomically to [AuraAudioEngine].
 */
data class AuraDspProfile(
    val soundMode: SoundMode,
    val preEqGainsDb: FloatArray,
    val preEqEnabled: Boolean,
    val mbcEnabled: Boolean,
    val mbcBands: List<MbcBandSpec>,
    val limiter: LimiterSpec,
    val virtualizerStrength: Int
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is AuraDspProfile) return false
        return soundMode == other.soundMode &&
            preEqGainsDb.contentEquals(other.preEqGainsDb) &&
            preEqEnabled == other.preEqEnabled &&
            mbcEnabled == other.mbcEnabled &&
            mbcBands == other.mbcBands &&
            limiter == other.limiter &&
            virtualizerStrength == other.virtualizerStrength
    }

    override fun hashCode(): Int {
        var result = soundMode.hashCode()
        result = 31 * result + preEqGainsDb.contentHashCode()
        result = 31 * result + preEqEnabled.hashCode()
        result = 31 * result + mbcEnabled.hashCode()
        result = 31 * result + mbcBands.hashCode()
        result = 31 * result + limiter.hashCode()
        result = 31 * result + virtualizerStrength
        return result
    }
}

/**
 * Pure, deterministic DSP curve synthesizer tuned for Monster Aura Fit D02 (13 mm dynamic driver,
 * 32 Ohm, 20 Hz - 20 kHz) with AirPods Pro 3 sound signatures ("Warm, Deep & Smooth" AI Adaptive
 * and Cinema 3D Spatial Audio) and strict Android 15 AIDL compatibility (10 Pre-EQ bands <= 16).
 */
object AuraDspTuning {

    // Strictly 10 Pre-EQ bands + 3 MBC bands = 13 total (<= 16; NEVER > 32 for Android 15 AIDL)
    const val EQ_BAND_COUNT = 10
    const val MBC_BAND_COUNT = 3
    const val MAX_VIRTUALIZER_STRENGTH = 1000
    const val MAX_FALLBACK_BASS_BOOST_STRENGTH = 850
    const val AI_ADAPTIVE_VIRTUALIZER_STRENGTH = 500
    const val SPATIAL_CINEMA_VIRTUALIZER_STRENGTH = 800
    const val DEFAULT_AI_ADAPTIVE_BLEND = 0.55f
    const val NATURAL_HIGH_BASS_LIMITER_TRIGGER_DB = 8.0f

    const val BAND_32_HZ = 0
    const val BAND_64_HZ = 1
    const val BAND_125_HZ = 2
    const val BAND_250_HZ = 3
    const val BAND_500_HZ = 4
    const val BAND_1000_HZ = 5
    const val BAND_2000_HZ = 6
    const val BAND_4000_HZ = 7
    const val BAND_8000_HZ = 8
    const val BAND_16000_HZ = 9

    const val MIN_EQ_GAIN_DB = -12.0f
    const val MAX_EQ_GAIN_DB = 12.0f

    val EQ_CENTER_FREQUENCIES_HZ = floatArrayOf(
        32f, 64f, 125f, 250f, 500f, 1000f, 2000f, 4000f, 8000f, 16000f
    )

    /**
     * Upper-edge cutoff frequencies (strictly ascending) centered geometrically on
     * 32, 64, 125, 250, 500, 1000, 2000, 4000, 8000, 16000 Hz for Android DynamicsProcessing.EqBand.
     */
    val EQ_CUTOFF_FREQUENCIES_HZ = floatArrayOf(
        45f, 90f, 180f, 355f, 710f, 1410f, 2820f, 5650f, 11300f, 20000f
    )

    /**
     * Bit-transparent 1:1 unity MBC bands used in Natural mode so the MBC stage stays structurally
     * active (zero stage-toggle click) while applying zero dynamic compression.
     */
    val UNITY_MBC_BANDS: List<MbcBandSpec> = listOf(
        MbcBandSpec(
            enabled = true,
            cutoffFrequencyHz = 180f,
            attackTimeMs = 15f,
            releaseTimeMs = 120f,
            ratio = 1.0f,
            thresholdDb = 0f,
            kneeWidthDb = 0f,
            postGainDb = 0f
        ),
        MbcBandSpec(
            enabled = true,
            cutoffFrequencyHz = 2500f,
            attackTimeMs = 10f,
            releaseTimeMs = 90f,
            ratio = 1.0f,
            thresholdDb = 0f,
            kneeWidthDb = 0f,
            postGainDb = 0f
        ),
        MbcBandSpec(
            enabled = true,
            cutoffFrequencyHz = 20000f,
            attackTimeMs = 8f,
            releaseTimeMs = 70f,
            ratio = 1.0f,
            thresholdDb = 0f,
            kneeWidthDb = 0f,
            postGainDb = 0f
        )
    )

    /**
     * Gentle peak-only mastering MBC shaping for 3D Spatial (Holographic AirPods Pro+ Stage)
     * keeping instruments, cinema effects, and gaming footsteps spacious with zero volume drop.
     */
    val SPATIAL_3D_MBC_BANDS: List<MbcBandSpec> = listOf(
        MbcBandSpec(
            enabled = true,
            cutoffFrequencyHz = 180f,
            attackTimeMs = 15f,
            releaseTimeMs = 120f,
            ratio = 1.35f,
            thresholdDb = -8.0f,
            kneeWidthDb = 6f,
            postGainDb = 0.0f
        ),
        MbcBandSpec(
            enabled = true,
            cutoffFrequencyHz = 2500f,
            attackTimeMs = 10f,
            releaseTimeMs = 90f,
            ratio = 1.25f,
            thresholdDb = -7.0f,
            kneeWidthDb = 6f,
            postGainDb = 0.4f
        ),
        MbcBandSpec(
            enabled = true,
            cutoffFrequencyHz = 20000f,
            attackTimeMs = 8f,
            releaseTimeMs = 70f,
            ratio = 1.30f,
            thresholdDb = -6.0f,
            kneeWidthDb = 6f,
            postGainDb = 0.5f
        )
    )

    /**
     * Clean, transparent multi-band leveling for AI Adaptive mode across speech, gaming, and music.
     */
    val AI_ADAPTIVE_MBC_BANDS: List<MbcBandSpec> = listOf(
        MbcBandSpec(
            enabled = true,
            cutoffFrequencyHz = 180f,
            attackTimeMs = 14f,
            releaseTimeMs = 115f,
            ratio = 1.4f,
            thresholdDb = -9.0f,
            kneeWidthDb = 6f,
            postGainDb = 0.3f
        ),
        MbcBandSpec(
            enabled = true,
            cutoffFrequencyHz = 2500f,
            attackTimeMs = 9f,
            releaseTimeMs = 85f,
            ratio = 1.35f,
            thresholdDb = -8.0f,
            kneeWidthDb = 6f,
            postGainDb = 0.4f
        ),
        MbcBandSpec(
            enabled = true,
            cutoffFrequencyHz = 20000f,
            attackTimeMs = 7f,
            releaseTimeMs = 70f,
            ratio = 1.30f,
            thresholdDb = -7.0f,
            kneeWidthDb = 6f,
            postGainDb = 0.3f
        )
    )

    /**
     * Velvety subwoofer Multi-Band Compressor for Sub-Bass 3D: controls deep 20-180 Hz energy with
     * soft-knee 2.0:1 compression and +1.2 dB weight makeup while keeping vocals crystal clear.
     */
    val SUB_BASS_3D_MBC_BANDS: List<MbcBandSpec> = listOf(
        MbcBandSpec(
            enabled = true,
            cutoffFrequencyHz = 180f,
            attackTimeMs = 12f,
            releaseTimeMs = 110f,
            ratio = 2.0f,
            thresholdDb = -10.0f,
            kneeWidthDb = 8f,
            postGainDb = 1.2f
        ),
        MbcBandSpec(
            enabled = true,
            cutoffFrequencyHz = 2500f,
            attackTimeMs = 8f,
            releaseTimeMs = 90f,
            ratio = 1.4f,
            thresholdDb = -8.0f,
            kneeWidthDb = 6f,
            postGainDb = 0.5f
        ),
        MbcBandSpec(
            enabled = true,
            cutoffFrequencyHz = 20000f,
            attackTimeMs = 6f,
            releaseTimeMs = 70f,
            ratio = 1.35f,
            thresholdDb = -7.0f,
            kneeWidthDb = 6f,
            postGainDb = 0.4f
        )
    )

    /**
     * Default active 3-band Multi-Band Compressor reference (kept for compatibility with diagnostics/tests).
     */
    val DEFAULT_MBC_BANDS: List<MbcBandSpec> = SUB_BASS_3D_MBC_BANDS

    /**
     * Disabled Limiter spec used by Natural mode for a pure uncolored reference signal path.
     */
    val LIMITER_OFF = LimiterSpec(
        enabled = false,
        linkGroup = 0,
        attackTimeMs = 5.0f,
        releaseTimeMs = 60.0f,
        ratio = 1.0f,
        thresholdDb = 0.0f,
        postGainDb = 0.0f
    )

    /**
     * Soft peak protection automatically engaged in Natural mode ONLY when the user pushes manual
     * sub-bass >= 8.0 dB so the 13 mm dynamic driver stays distortion-free.
     */
    val NATURAL_HIGH_BASS_LIMITER = LimiterSpec(
        enabled = true,
        linkGroup = 0,
        attackTimeMs = 5.0f,
        releaseTimeMs = 60.0f,
        ratio = 4.0f,
        thresholdDb = -1.5f,
        postGainDb = 0.0f
    )

    /**
     * Brick-wall output limiter (-0.5 dB threshold, 10:1 ratio) keeping bass rich and distortion-free.
     */
    val DEFAULT_LIMITER = LimiterSpec(
        enabled = true,
        linkGroup = 0,
        attackTimeMs = 1.0f,
        releaseTimeMs = 60.0f,
        ratio = 10.0f,
        thresholdDb = -0.5f,
        postGainDb = 0.0f
    )

    /**
     * Dedicated soft-knee DynamicsProcessing Limiter for Sub-Bass 3D (-2.5 dB threshold, 4:1 ratio,
     * 5 ms attack, 60 ms release, 0 dB postGain) so deep velvety sub-bass hits hard with zero clipping.
     */
    val SUB_BASS_3D_LIMITER = LimiterSpec(
        enabled = true,
        linkGroup = 0,
        attackTimeMs = 5.0f,
        releaseTimeMs = 60.0f,
        ratio = 4.0f,
        thresholdDb = -2.5f,
        postGainDb = 0.0f
    )

    /**
     * AI Adaptive Speech / Gaming Focus endpoint (musicBlend = 0.0f):
     * Tightens mud (125 Hz -1.5, 250 Hz -2.5) and elevates vocal/footstep clarity (1k +2.5, 2k +4.0, 4k +3.5).
     */
    val AI_SPEECH_GAMING_EQ_GAINS_DB = floatArrayOf(
        0.0f, 0.0f, -1.5f, -2.5f, 0.0f, 2.5f, 4.0f, 3.5f, 0.0f, 0.0f
    )

    /**
     * AI Adaptive Music / Media Richness endpoint (musicBlend = 1.0f):
     * Warm punchy low end (62 Hz +4.5, 125 Hz +2.0) with silky highs (4k +3.5, 8k +4.5, 16k +4.0).
     */
    val AI_MUSIC_RICH_EQ_GAINS_DB = floatArrayOf(
        0.0f, 4.5f, 2.0f, 0.0f, 0.0f, 0.0f, 0.0f, 3.5f, 4.5f, 4.0f
    )

    /**
     * Calibrated default AI Adaptive curve (used when Visualizer is restricted or silent).
     */
    val AI_ADAPTIVE_EQ_GAINS_DB: FloatArray = calculateAiAdaptiveEqGainsDb(DEFAULT_AI_ADAPTIVE_BLEND)

    /**
     * Velvety subwoofer punch + AI anti-mud scoop + crisp vocal separation for Sub-Bass 3D.
     * Indices: 31/32, 62/64, 125, 250, 500, 1k, 2k, 4k, 8k, 16k Hz.
     */
    val SUB_BASS_3D_EQ_GAINS_DB = floatArrayOf(
        10.0f, 9.0f, 3.0f, -4.5f, -1.5f, 0.0f, 4.0f, 5.0f, 6.0f, 5.0f
    )

    /**
     * Holographic AirPods Pro+ wide spatial stage & vocal presence for 3D Spatial mode.
     * Indices: 31/32, 62/64, 125, 250, 500, 1k, 2k, 4k, 8k, 16k Hz.
     */
    val SPATIAL_3D_BASE_EQ_GAINS_DB = floatArrayOf(
        2.0f, 2.5f, 0.0f, -2.5f, 0.0f, 0.0f, 3.5f, 5.0f, 6.5f, 6.0f
    )

    private data class CurveAnchor(val percent: Int, val gains: FloatArray)

    // Sub-Bass anchors affecting [32 Hz, 64 Hz, 125 Hz, 250 Hz]
    private val SUB_BASS_ANCHORS = listOf(
        CurveAnchor(SubBassPreset.OFF.targetPercent, floatArrayOf(0.0f, 0.0f, 0.0f, 0.0f)),
        CurveAnchor(SubBassPreset.BALANCED.targetPercent, floatArrayOf(3.5f, 4.0f, 1.0f, -1.5f)),
        CurveAnchor(SubBassPreset.PUNCHY.targetPercent, floatArrayOf(5.0f, 6.5f, 2.5f, -2.5f)),
        CurveAnchor(SubBassPreset.DEEP_BASS.targetPercent, floatArrayOf(8.5f, 9.5f, 2.5f, -3.5f)),
        CurveAnchor(SubBassPreset.MAX_THUMP.targetPercent, floatArrayOf(11.0f, 12.0f, 3.5f, -4.0f))
    )

    // Vocal Clarity anchors affecting [250 Hz, 500 Hz, 2 kHz, 4 kHz, 8 kHz, 16 kHz]
    private val VOCAL_ANCHORS = listOf(
        CurveAnchor(0, floatArrayOf(0.0f, 2.0f, 0.0f, -2.5f, -3.2f, -1.5f)),
        CurveAnchor(VocalPreset.WARM.targetPercent, floatArrayOf(0.0f, 1.5f, 0.0f, -2.0f, -2.5f, -1.0f)),
        CurveAnchor(VocalPreset.NATURAL.targetPercent, floatArrayOf(0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f)),
        CurveAnchor(VocalPreset.ENHANCED.targetPercent, floatArrayOf(-1.5f, 0.0f, 3.5f, 3.5f, 2.0f, 1.0f)),
        CurveAnchor(VocalPreset.STUDIO_CRISP.targetPercent, floatArrayOf(-2.5f, 0.0f, 4.0f, 5.0f, 4.5f, 4.0f)),
        CurveAnchor(100, floatArrayOf(-2.8f, 0.0f, 4.4f, 5.5f, 5.0f, 4.5f))
    )

    // 3D Surround Width anchors mapping 0..100% -> Virtualizer strength 0..1000
    private val SURROUND_ANCHORS = listOf(
        0 to 0,
        SurroundPreset.STUDIO.targetPercent to 200,
        SurroundPreset.NATURAL.targetPercent to 420,
        SurroundPreset.WIDE.targetPercent to 640,
        SurroundPreset.CINEMA_3D.targetPercent to SPATIAL_CINEMA_VIRTUALIZER_STRENGTH,
        100 to 900
    )

    /**
     * Smoothly interpolates the AI Adaptive 10-band EQ curve between Speech/Gaming Focus (`0.0f`)
     * and Music/Media Richness (`1.0f`).
     */
    fun calculateAiAdaptiveEqGainsDb(musicBlend: Float): FloatArray {
        val t = musicBlend.coerceIn(0f, 1f)
        return FloatArray(EQ_BAND_COUNT) { i ->
            val speech = AI_SPEECH_GAMING_EQ_GAINS_DB[i]
            val music = AI_MUSIC_RICH_EQ_GAINS_DB[i]
            (speech + (music - speech) * t).coerceIn(MIN_EQ_GAIN_DB, MAX_EQ_GAIN_DB)
        }
    }

    /**
     * Resolves the full real-time DSP profile for the active [soundMode], slider intensities,
     * and live damped [aiAdaptiveBlend] (`0.0f` Speech/Gaming <-> `1.0f` Music/Media).
     */
    fun resolveProfile(
        soundMode: SoundMode,
        subBassPercent: Int,
        surroundPercent: Int,
        vocalPercent: Int,
        aiAdaptiveBlend: Float = DEFAULT_AI_ADAPTIVE_BLEND
    ): AuraDspProfile {
        return when (soundMode) {
            SoundMode.AI_ADAPTIVE -> AuraDspProfile(
                soundMode = SoundMode.AI_ADAPTIVE,
                preEqGainsDb = calculateAiAdaptiveEqGainsDb(aiAdaptiveBlend),
                preEqEnabled = true,
                mbcEnabled = true,
                mbcBands = AI_ADAPTIVE_MBC_BANDS,
                limiter = DEFAULT_LIMITER,
                virtualizerStrength = AI_ADAPTIVE_VIRTUALIZER_STRENGTH
            )

            SoundMode.SUB_BASS_3D -> AuraDspProfile(
                soundMode = SoundMode.SUB_BASS_3D,
                preEqGainsDb = SUB_BASS_3D_EQ_GAINS_DB.copyOf(),
                preEqEnabled = true,
                mbcEnabled = true,
                mbcBands = SUB_BASS_3D_MBC_BANDS,
                limiter = SUB_BASS_3D_LIMITER,
                virtualizerStrength = SPATIAL_CINEMA_VIRTUALIZER_STRENGTH
            )

            SoundMode.SPATIAL_3D -> AuraDspProfile(
                soundMode = SoundMode.SPATIAL_3D,
                preEqGainsDb = SPATIAL_3D_BASE_EQ_GAINS_DB.copyOf(),
                preEqEnabled = true,
                mbcEnabled = true,
                mbcBands = SPATIAL_3D_MBC_BANDS,
                limiter = DEFAULT_LIMITER,
                virtualizerStrength = SPATIAL_CINEMA_VIRTUALIZER_STRENGTH
            )

            SoundMode.NATURAL -> {
                val eqGains = calculateManualEqGainsDb(
                    subBassPercent = subBassPercent,
                    surroundPercent = surroundPercent,
                    vocalPercent = vocalPercent
                )
                val virtualizerStrength = calculateVirtualizerStrength(surroundPercent)
                val peakSubBassDb = maxOf(eqGains[BAND_32_HZ], eqGains[BAND_64_HZ])
                val naturalLimiter = if (peakSubBassDb >= NATURAL_HIGH_BASS_LIMITER_TRIGGER_DB) {
                    NATURAL_HIGH_BASS_LIMITER
                } else {
                    LIMITER_OFF
                }
                AuraDspProfile(
                    soundMode = SoundMode.NATURAL,
                    preEqGainsDb = eqGains,
                    preEqEnabled = true,
                    mbcEnabled = false,
                    mbcBands = UNITY_MBC_BANDS,
                    limiter = naturalLimiter,
                    virtualizerStrength = virtualizerStrength
                )
            }
        }
    }

    /**
     * Computes AirPods Pro 3 Cinema 3D Spatial EQ, hitting the exact Cinema signature at default
     * sliders (Punchy 68% Sub-Bass, Enhanced 68% Vocal) while scaling smoothly if fine-tuned.
     */
    fun calculateSpatial3dEqGainsDb(
        subBassPercent: Int,
        vocalPercent: Int
    ): FloatArray {
        val gains = SPATIAL_3D_BASE_EQ_GAINS_DB.copyOf()
        val defaultBass = SubBassPreset.PUNCHY.targetPercent
        val defaultVocal = VocalPreset.ENHANCED.targetPercent

        val clampedBass = subBassPercent.coerceIn(0, 100)
        if (clampedBass != defaultBass) {
            val baseBassCurve = interpolateCurve(SUB_BASS_ANCHORS, defaultBass)
            val currentBassCurve = interpolateCurve(SUB_BASS_ANCHORS, clampedBass)
            gains[BAND_32_HZ] = (gains[BAND_32_HZ] + (currentBassCurve[0] - baseBassCurve[0]))
                .coerceIn(MIN_EQ_GAIN_DB, MAX_EQ_GAIN_DB)
            gains[BAND_64_HZ] = (gains[BAND_64_HZ] + (currentBassCurve[1] - baseBassCurve[1]))
                .coerceIn(MIN_EQ_GAIN_DB, MAX_EQ_GAIN_DB)
            gains[BAND_125_HZ] = (gains[BAND_125_HZ] + (currentBassCurve[2] - baseBassCurve[2]))
                .coerceIn(MIN_EQ_GAIN_DB, MAX_EQ_GAIN_DB)
            gains[BAND_250_HZ] = (gains[BAND_250_HZ] + (currentBassCurve[3] - baseBassCurve[3]))
                .coerceIn(-4.5f, 6.0f)
        }

        val clampedVocal = vocalPercent.coerceIn(0, 100)
        if (clampedVocal != defaultVocal) {
            val baseVocalCurve = interpolateCurve(VOCAL_ANCHORS, defaultVocal)
            val currentVocalCurve = interpolateCurve(VOCAL_ANCHORS, clampedVocal)
            gains[BAND_500_HZ] = (gains[BAND_500_HZ] + (currentVocalCurve[1] - baseVocalCurve[1]))
                .coerceIn(MIN_EQ_GAIN_DB, MAX_EQ_GAIN_DB)
            gains[BAND_2000_HZ] = (gains[BAND_2000_HZ] + (currentVocalCurve[2] - baseVocalCurve[2]))
                .coerceIn(MIN_EQ_GAIN_DB, MAX_EQ_GAIN_DB)
            gains[BAND_4000_HZ] = (gains[BAND_4000_HZ] + (currentVocalCurve[3] - baseVocalCurve[3]))
                .coerceIn(MIN_EQ_GAIN_DB, MAX_EQ_GAIN_DB)
            gains[BAND_8000_HZ] = (gains[BAND_8000_HZ] + (currentVocalCurve[4] - baseVocalCurve[4]))
                .coerceIn(MIN_EQ_GAIN_DB, MAX_EQ_GAIN_DB)
            gains[BAND_16000_HZ] = (gains[BAND_16000_HZ] + (currentVocalCurve[5] - baseVocalCurve[5]))
                .coerceIn(MIN_EQ_GAIN_DB, MAX_EQ_GAIN_DB)
        }

        return gains
    }

    /**
     * Computes the manual 10-band EQ curve (in dB) for Natural mode, preserving flat 0 dB at
     * default baseline (Sub-Bass Off + Vocal Natural + Surround 0%).
     */
    fun calculateManualEqGainsDb(
        subBassPercent: Int,
        surroundPercent: Int,
        vocalPercent: Int
    ): FloatArray {
        val subBass = interpolateCurve(SUB_BASS_ANCHORS, subBassPercent.coerceIn(0, 100))
        val vocal = interpolateCurve(VOCAL_ANCHORS, vocalPercent.coerceIn(0, 100))

        val gains = FloatArray(EQ_BAND_COUNT)
        gains[BAND_32_HZ] = subBass[0]
        gains[BAND_64_HZ] = subBass[1]
        gains[BAND_125_HZ] = subBass[2]
        gains[BAND_250_HZ] = minOf(subBass[3], vocal[0]).coerceIn(-4.5f, 6.0f)
        gains[BAND_500_HZ] = vocal[1]
        gains[BAND_1000_HZ] = 0.0f
        gains[BAND_2000_HZ] = vocal[2]
        gains[BAND_4000_HZ] = vocal[3]
        gains[BAND_8000_HZ] = vocal[4]
        gains[BAND_16000_HZ] = vocal[5]

        if (SurroundPreset.fromPercent(surroundPercent.coerceIn(0, 100)) == SurroundPreset.CINEMA_3D) {
            gains[BAND_2000_HZ] = maxOf(gains[BAND_2000_HZ], 3.5f)
            gains[BAND_4000_HZ] = maxOf(gains[BAND_4000_HZ], 3.5f)
        }

        for (i in gains.indices) {
            gains[i] = gains[i].coerceIn(MIN_EQ_GAIN_DB, MAX_EQ_GAIN_DB)
        }
        return gains
    }

    /**
     * Computes Virtualizer strength (0..1000) mapped smoothly across Studio / Natural / Wide / Cinema 3D.
     */
    fun calculateVirtualizerStrength(surroundPercent: Int): Int {
        val clamped = surroundPercent.coerceIn(0, 100)
        for (i in 0 until SURROUND_ANCHORS.lastIndex) {
            val (p0, s0) = SURROUND_ANCHORS[i]
            val (p1, s1) = SURROUND_ANCHORS[i + 1]
            if (clamped in p0..p1) {
                if (p1 == p0) return s0.coerceIn(0, MAX_VIRTUALIZER_STRENGTH)
                val t = (clamped - p0).toFloat() / (p1 - p0).toFloat()
                return (s0 + (s1 - s0) * t).roundToInt().coerceIn(0, MAX_VIRTUALIZER_STRENGTH)
            }
        }
        return MAX_VIRTUALIZER_STRENGTH
    }

    /**
     * Interpolates a 10-band EQ curve at an arbitrary hardware Equalizer band center frequency (Hz)
     * in log-frequency space so legacy Global Output Mix Equalizer fallback (e.g., 5-band OEM EQ)
     * preserves the AirPods Pro 3 signature cleanly.
     */
    fun interpolateGainDbAtFrequency(gainsDb10Band: FloatArray, frequencyHz: Float): Float {
        if (gainsDb10Band.isEmpty()) return 0f
        val centers = EQ_CENTER_FREQUENCIES_HZ
        val lastIdx = minOf(gainsDb10Band.lastIndex, centers.lastIndex)
        if (frequencyHz <= centers[0]) return gainsDb10Band[0].coerceIn(MIN_EQ_GAIN_DB, MAX_EQ_GAIN_DB)
        if (frequencyHz >= centers[lastIdx]) return gainsDb10Band[lastIdx].coerceIn(MIN_EQ_GAIN_DB, MAX_EQ_GAIN_DB)

        val targetLog = ln(frequencyHz.toDouble())
        for (i in 0 until lastIdx) {
            val f0 = centers[i]
            val f1 = centers[i + 1]
            if (frequencyHz in f0..f1) {
                val log0 = ln(f0.toDouble())
                val log1 = ln(f1.toDouble())
                val t = if (log1 > log0) ((targetLog - log0) / (log1 - log0)).toFloat() else 0f
                val interpolated = gainsDb10Band[i] + (gainsDb10Band[i + 1] - gainsDb10Band[i]) * t
                return interpolated.coerceIn(MIN_EQ_GAIN_DB, MAX_EQ_GAIN_DB)
            }
        }
        return 0f
    }

    /**
     * Converts dB gain to Android Equalizer millibels clamped to the device's [minLevelMb]..[maxLevelMb].
     */
    fun gainDbToMillibels(gainDb: Float, minLevelMb: Short, maxLevelMb: Short): Short {
        val low = minOf(minLevelMb.toInt(), maxLevelMb.toInt())
        val high = maxOf(minLevelMb.toInt(), maxLevelMb.toInt())
        return (gainDb * 100f).roundToInt().coerceIn(low, high).toShort()
    }

    /**
     * Computes Android BassBoost strength (0..850) for the Global Output Mix fallback stack from
     * the profile's 32 Hz / 64 Hz sub-bass boost, returning 0 when flat.
     */
    fun calculateFallbackBassBoostStrength(profile: AuraDspProfile): Short {
        val bass32 = profile.preEqGainsDb.getOrElse(BAND_32_HZ) { 0f }
        val bass64 = profile.preEqGainsDb.getOrElse(BAND_64_HZ) { 0f }
        val avgSubBassDb = (bass32 + bass64) * 0.5f
        if (avgSubBassDb <= 0.25f) return 0
        val ratio = (avgSubBassDb / MAX_EQ_GAIN_DB).coerceIn(0f, 1f)
        return (ratio * MAX_FALLBACK_BASS_BOOST_STRENGTH).roundToInt()
            .coerceIn(0, MAX_FALLBACK_BASS_BOOST_STRENGTH)
            .toShort()
    }

    private fun interpolateCurve(anchors: List<CurveAnchor>, percent: Int): FloatArray {
        val clamped = percent.coerceIn(0, 100)
        val first = anchors.first()
        if (clamped <= first.percent) return first.gains.copyOf()
        val last = anchors.last()
        if (clamped >= last.percent) return last.gains.copyOf()

        for (i in 0 until anchors.lastIndex) {
            val a = anchors[i]
            val b = anchors[i + 1]
            if (clamped in a.percent..b.percent) {
                if (b.percent == a.percent) return a.gains.copyOf()
                val t = (clamped - a.percent).toFloat() / (b.percent - a.percent).toFloat()
                return FloatArray(a.gains.size) { idx ->
                    a.gains[idx] + (b.gains[idx] - a.gains[idx]) * t
                }
            }
        }
        return last.gains.copyOf()
    }
}
