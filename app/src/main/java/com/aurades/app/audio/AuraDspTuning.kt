package com.aurades.app.audio

import com.aurades.app.data.SoundMode
import com.aurades.app.data.SubBassPreset
import com.aurades.app.data.SurroundPreset
import com.aurades.app.data.VocalPreset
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
 *
 * In Android's `DynamicsProcessing.Limiter`, `postGainDb` is applied after peak limiting, so
 * [effectiveCeilingDb] (`thresholdDb + postGainDb`) is always verified `<= ceilingDb < 0 dB`.
 */
data class LimiterSpec(
    val enabled: Boolean = true,
    val linkGroup: Int = 0,
    val attackTimeMs: Float = 1.0f,
    val releaseTimeMs: Float = 60.0f,
    val ratio: Float = 10.0f,
    val thresholdDb: Float = -1.2f,
    val postGainDb: Float = 0.4f,
    val ceilingDb: Float = -0.8f
) {
    val effectiveCeilingDb: Float
        get() = thresholdDb + postGainDb
}

/**
 * Complete resolved real-time DSP snapshot applied atomically (or smoothly ramped) to [AuraAudioEngine].
 *
 * Legacy `BassBoost` is strictly disabled (`0`) and `Reverb` is strictly OFF (`false`) across all
 * modes so every tonal and dynamic adjustment passes cleanly through `DynamicsProcessing` + guarded `Virtualizer`.
 */
data class AuraDspProfile(
    val soundMode: SoundMode,
    val inputGainDb: Float,
    val preEqGainsDb: FloatArray,
    val preEqEnabled: Boolean,
    val mbcEnabled: Boolean,
    val mbcBands: List<MbcBandSpec>,
    val limiter: LimiterSpec,
    val virtualizerStrength: Int,
    val reverbEnabled: Boolean = false,
    val legacyBassBoostStrength: Short = 0,
    val aiScene: AiAudioScene? = null
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is AuraDspProfile) return false
        return soundMode == other.soundMode &&
            inputGainDb == other.inputGainDb &&
            preEqGainsDb.contentEquals(other.preEqGainsDb) &&
            preEqEnabled == other.preEqEnabled &&
            mbcEnabled == other.mbcEnabled &&
            mbcBands == other.mbcBands &&
            limiter == other.limiter &&
            virtualizerStrength == other.virtualizerStrength &&
            reverbEnabled == other.reverbEnabled &&
            legacyBassBoostStrength == other.legacyBassBoostStrength &&
            aiScene == other.aiScene
    }

    override fun hashCode(): Int {
        var result = soundMode.hashCode()
        result = 31 * result + inputGainDb.hashCode()
        result = 31 * result + preEqGainsDb.contentHashCode()
        result = 31 * result + preEqEnabled.hashCode()
        result = 31 * result + mbcEnabled.hashCode()
        result = 31 * result + mbcBands.hashCode()
        result = 31 * result + limiter.hashCode()
        result = 31 * result + virtualizerStrength
        result = 31 * result + reverbEnabled.hashCode()
        result = 31 * result + legacyBassBoostStrength.hashCode()
        result = 31 * result + (aiScene?.hashCode() ?: 0)
        return result
    }
}

/**
 * Pure, deterministic 12-band studio DSP engine tuned specifically for **Monster Aura Fit D02**
 * wireless earbuds (13 mm dynamic driver, balanced clear stock signature) with strict Android 15
 * AIDL safety (`12 Pre-EQ + 3 MBC = 15 bands <= 16; NEVER > 32`).
 *
 * Exact 4 preserved mode names:
 * - `Natural` (clean low-fatigue reference baseline + optional manual fine-tuning)
 * - `3D Spatial` (wide panoramic soundstage, crisp airy sparkle, zero hollow boom)
 * - `AI Adaptive` (4 offline Google YAMNet acoustic scenes with 500 ms smooth crossfades)
 * - `Sub-Bass 3D` ("Studio Subwoofer" — deep warm rumble, tight fast stop, forward clear vocals)
 */
object AuraDspTuning {

    // Strictly 12 Pre-EQ + 3 MBC = 15 total bands (<= 16; NEVER > 32 for Android 15 AIDL)
    const val EQ_BAND_COUNT = 12
    const val MBC_BAND_COUNT = 3
    const val MAX_VIRTUALIZER_STRENGTH = 1000
    const val LEGACY_BASS_BOOST_DISABLED: Short = 0

    // Smooth transition ramp durations
    const val MANUAL_MODE_RAMP_DURATION_MS = 220L
    const val PARAMETER_RAMP_DURATION_MS = 120L
    const val AI_SCENE_RAMP_DURATION_MS = 500L

    // Calibrated headroom input gains per mode/scene
    const val NATURAL_INPUT_GAIN_DB = -1.5f
    const val SPATIAL_3D_INPUT_GAIN_DB = -2.0f
    const val SUB_BASS_3D_INPUT_GAIN_DB = -7.0f
    const val AI_SPEECH_INPUT_GAIN_DB = -2.5f
    const val AI_BASS_INPUT_GAIN_DB = -4.5f
    const val AI_ACOUSTIC_INPUT_GAIN_DB = -2.0f
    const val AI_CINEMA_INPUT_GAIN_DB = -3.5f

    // Calibrated Virtualizer strengths (clamped to device max at runtime)
    const val NATURAL_VIRTUALIZER_STRENGTH = 0
    const val SPATIAL_3D_VIRTUALIZER_STRENGTH = 700
    const val SUB_BASS_3D_VIRTUALIZER_STRENGTH = 0
    const val AI_SPEECH_VIRTUALIZER_STRENGTH = 0
    const val AI_BASS_VIRTUALIZER_STRENGTH = 150
    const val AI_ACOUSTIC_VIRTUALIZER_STRENGTH = 300
    const val AI_CINEMA_VIRTUALIZER_STRENGTH = 650

    // 12 precision studio EQ band indices aligned 1:1 with Sub-Bass 3D Studio Subwoofer anchors
    const val BAND_22_HZ = 0
    const val BAND_38_HZ = 1
    const val BAND_58_HZ = 2
    const val BAND_90_HZ = 3
    const val BAND_135_HZ = 4
    const val BAND_240_HZ = 5
    const val BAND_450_HZ = 6
    const val BAND_1200_HZ = 7
    const val BAND_2600_HZ = 8
    const val BAND_4000_HZ = 9
    const val BAND_6500_HZ = 10
    const val BAND_12000_HZ = 11

    const val MIN_EQ_GAIN_DB = -12.0f
    const val MAX_EQ_GAIN_DB = 12.0f

    val DEFAULT_AI_SCENE: AiAudioScene = AiAudioScene.ACOUSTIC_VOCAL_BALLAD

    val EQ_CENTER_FREQUENCIES_HZ = floatArrayOf(
        22f, 38f, 58f, 90f, 135f, 240f, 450f, 1200f, 2600f, 4000f, 6500f, 12000f
    )

    /**
     * Strictly ascending geometric upper-edge cutoff frequencies for Android `DynamicsProcessing.EqBand`
     * matching [EQ_CENTER_FREQUENCIES_HZ].
     */
    val EQ_CUTOFF_FREQUENCIES_HZ = floatArrayOf(
        29f, 47f, 72f, 110f, 180f, 329f, 735f, 1766f, 3225f, 5100f, 8830f, 20000f
    )

    // --- Output Limiters (all strictly < 0 dB effective ceiling, zero clipping) ---

    /** Standard mastering limiter for Natural, 3D Spatial, and AI Adaptive (-1.2 dB threshold, -0.8 dB ceiling). */
    val STANDARD_LIMITER = LimiterSpec(
        enabled = true,
        linkGroup = 0,
        attackTimeMs = 1.0f,
        releaseTimeMs = 60.0f,
        ratio = 10.0f,
        thresholdDb = -1.2f,
        postGainDb = 0.4f,
        ceilingDb = -0.8f
    )

    /** Studio Subwoofer limiter for Sub-Bass 3D (-1.5 dB threshold, -1.0 dB ceiling, +0.5 dB postGain). */
    val SUB_BASS_3D_LIMITER = LimiterSpec(
        enabled = true,
        linkGroup = 0,
        attackTimeMs = 1.0f,
        releaseTimeMs = 60.0f,
        ratio = 12.0f,
        thresholdDb = -1.5f,
        postGainDb = 0.5f,
        ceilingDb = -1.0f
    )

    val DEFAULT_LIMITER: LimiterSpec = STANDARD_LIMITER

    // --- 3-Band Multi-Band Compressors (Low 20-130 Hz, Mid 130 Hz-4 kHz, High >4 kHz) ---

    /** Natural: very gentle transparent 1.3:1 soft-knee compression. */
    val NATURAL_MBC_BANDS: List<MbcBandSpec> = listOf(
        MbcBandSpec(
            enabled = true,
            cutoffFrequencyHz = 130f,
            attackTimeMs = 22f,
            releaseTimeMs = 120f,
            ratio = 1.3f,
            thresholdDb = -8.0f,
            kneeWidthDb = 6f,
            postGainDb = 0.0f
        ),
        MbcBandSpec(
            enabled = true,
            cutoffFrequencyHz = 4000f,
            attackTimeMs = 18f,
            releaseTimeMs = 110f,
            ratio = 1.3f,
            thresholdDb = -8.0f,
            kneeWidthDb = 6f,
            postGainDb = 0.0f
        ),
        MbcBandSpec(
            enabled = true,
            cutoffFrequencyHz = 20000f,
            attackTimeMs = 12f,
            releaseTimeMs = 90f,
            ratio = 1.3f,
            thresholdDb = -8.0f,
            kneeWidthDb = 6f,
            postGainDb = 0.0f
        )
    )

    /** 3D Spatial: light transparent 1.4:1 balance with gentle vocal loudness parity. */
    val SPATIAL_3D_MBC_BANDS: List<MbcBandSpec> = listOf(
        MbcBandSpec(
            enabled = true,
            cutoffFrequencyHz = 130f,
            attackTimeMs = 20f,
            releaseTimeMs = 115f,
            ratio = 1.4f,
            thresholdDb = -8.0f,
            kneeWidthDb = 6f,
            postGainDb = 0.2f
        ),
        MbcBandSpec(
            enabled = true,
            cutoffFrequencyHz = 4000f,
            attackTimeMs = 16f,
            releaseTimeMs = 105f,
            ratio = 1.4f,
            thresholdDb = -7.5f,
            kneeWidthDb = 6f,
            postGainDb = 0.6f
        ),
        MbcBandSpec(
            enabled = true,
            cutoffFrequencyHz = 20000f,
            attackTimeMs = 10f,
            releaseTimeMs = 85f,
            ratio = 1.4f,
            thresholdDb = -7.5f,
            kneeWidthDb = 6f,
            postGainDb = 0.4f
        )
    )

    /**
     * Sub-Bass 3D ("Studio Subwoofer") tight MBC:
     * - Low (20-130 Hz): threshold -5.0 dB, ratio 2.0:1, knee 6 dB, attack 20 ms, release 70 ms
     * - Mid (130 Hz-4 kHz): ratio 1.3:1, attack 20 ms, release 120 ms (gentle pre-limiter loudness parity)
     * - High (>4 kHz): ratio 1.5:1, attack 10 ms, release 80 ms
     */
    val SUB_BASS_3D_MBC_BANDS: List<MbcBandSpec> = listOf(
        MbcBandSpec(
            enabled = true,
            cutoffFrequencyHz = 130f,
            attackTimeMs = 20f,
            releaseTimeMs = 70f,
            ratio = 2.0f,
            thresholdDb = -5.0f,
            kneeWidthDb = 6f,
            postGainDb = 0.5f
        ),
        MbcBandSpec(
            enabled = true,
            cutoffFrequencyHz = 4000f,
            attackTimeMs = 20f,
            releaseTimeMs = 120f,
            ratio = 1.3f,
            thresholdDb = -6.0f,
            kneeWidthDb = 6f,
            postGainDb = 1.2f
        ),
        MbcBandSpec(
            enabled = true,
            cutoffFrequencyHz = 20000f,
            attackTimeMs = 10f,
            releaseTimeMs = 80f,
            ratio = 1.5f,
            thresholdDb = -6.0f,
            kneeWidthDb = 6f,
            postGainDb = 1.0f
        )
    )

    val AI_SPEECH_MBC_BANDS: List<MbcBandSpec> = listOf(
        MbcBandSpec(true, 130f, 20f, 110f, 1.3f, -8.0f, 6f, postGainDb = 0.0f),
        MbcBandSpec(true, 4000f, 14f, 100f, 1.5f, -9.0f, 6f, postGainDb = 0.8f),
        MbcBandSpec(true, 20000f, 10f, 80f, 1.4f, -8.0f, 6f, postGainDb = 0.0f)
    )

    val AI_BASS_MBC_BANDS: List<MbcBandSpec> = listOf(
        MbcBandSpec(true, 130f, 24f, 90f, 2.0f, -5.0f, 6f, postGainDb = 0.8f),
        MbcBandSpec(true, 4000f, 18f, 115f, 1.3f, -7.0f, 6f, postGainDb = 1.2f),
        MbcBandSpec(true, 20000f, 10f, 80f, 1.4f, -7.0f, 6f, postGainDb = 0.6f)
    )

    val AI_ACOUSTIC_MBC_BANDS: List<MbcBandSpec> = listOf(
        MbcBandSpec(true, 130f, 22f, 120f, 1.3f, -8.0f, 6f, postGainDb = 0.2f),
        MbcBandSpec(true, 4000f, 18f, 110f, 1.3f, -8.0f, 6f, postGainDb = 0.4f),
        MbcBandSpec(true, 20000f, 12f, 90f, 1.3f, -8.0f, 6f, postGainDb = 0.3f)
    )

    val AI_CINEMA_MBC_BANDS: List<MbcBandSpec> = listOf(
        MbcBandSpec(true, 130f, 22f, 100f, 1.8f, -6.0f, 6f, postGainDb = 0.7f),
        MbcBandSpec(true, 4000f, 16f, 110f, 1.4f, -7.5f, 6f, postGainDb = 1.0f),
        MbcBandSpec(true, 20000f, 10f, 80f, 1.4f, -7.0f, 6f, postGainDb = 0.6f)
    )

    val DEFAULT_MBC_BANDS: List<MbcBandSpec> = SUB_BASS_3D_MBC_BANDS

    // --- Exact 12-Band Curves for All 4 Modes & All 4 YAMNet Scenes ---

    /** Natural clean low-fatigue reference baseline interpolated smoothly onto the 12 studio bands. */
    val NATURAL_BASELINE_EQ_GAINS_DB: FloatArray = sampleAnchorsOn12Bands(
        listOf(
            32f to 0.0f,
            64f to 0.8f,
            125f to 0.0f,
            250f to -1.0f,
            500f to 0.0f,
            1000f to 0.0f,
            2500f to 0.6f,
            6000f to 0.0f,
            12000f to 1.0f
        )
    )

    /** 3D Spatial wide panoramic airy soundstage (crisp, never boomy). */
    val SPATIAL_3D_EQ_GAINS_DB: FloatArray = sampleAnchorsOn12Bands(
        listOf(
            32f to -1.0f,
            64f to -0.2f,
            125f to -1.5f,
            250f to -2.0f,
            350f to -1.5f,
            1000f to 0.3f,
            3000f to 1.4f,
            6000f to 0.8f,
            12000f to 2.0f
        )
    )

    /**
     * Sub-Bass 3D ("Studio Subwoofer") exact 12-band studio signature:
     * 22 Hz (-2.5), 38 Hz (+4.5), 58 Hz (+5.0), 90 Hz (+2.5), 135 Hz (0.0),
     * 240 Hz (-3.0), 450 Hz (-0.8), 1.2 kHz (+0.5), 2.6 kHz (+1.8),
     * 4.0 kHz (+1.2), 6.5 kHz (-0.5), 12.0 kHz (+1.5 dB).
     */
    val SUB_BASS_3D_EQ_GAINS_DB: FloatArray = floatArrayOf(
        -2.5f, 4.5f, 5.0f, 2.5f, 0.0f, -3.0f, -0.8f, 0.5f, 1.8f, 1.2f, -0.5f, 1.5f
    )

    /** YAMNet Scene 1: Speech / Podcast / Call. */
    val AI_SPEECH_EQ_GAINS_DB: FloatArray = sampleAnchorsOn12Bands(
        listOf(
            22f to -4.5f,
            32f to -4.5f,
            64f to -3.5f,
            125f to -2.0f,
            250f to -1.5f,
            450f to -0.4f,
            1200f to 2.0f,
            2600f to 3.5f,
            3800f to 2.8f,
            6500f to -1.2f,
            12000f to 0.0f
        )
    )

    /** YAMNet Scene 2: Bass / High-Energy Music (Hip-Hop, EDM, Electronic, Trap, Drums). */
    val AI_BASS_HIGH_ENERGY_EQ_GAINS_DB: FloatArray = sampleAnchorsOn12Bands(
        listOf(
            22f to -1.5f,
            38f to 3.2f,
            58f to 4.5f,
            85f to 4.0f,
            135f to 1.0f,
            240f to -2.2f,
            450f to -0.5f,
            1200f to 0.5f,
            2600f to 1.6f,
            4000f to 1.2f,
            6500f to -0.4f,
            12000f to 1.8f
        )
    )

    /** YAMNet Scene 3: Acoustic / Vocal / Ballad (Classical, Jazz, Piano, Guitar, Vocal). */
    val AI_ACOUSTIC_VOCAL_EQ_GAINS_DB: FloatArray = sampleAnchorsOn12Bands(
        listOf(
            22f to -0.4f,
            38f to 0.4f,
            64f to 1.2f,
            125f to 0.3f,
            250f to -1.2f,
            500f to 0.0f,
            1200f to 0.4f,
            2500f to 1.5f,
            3500f to 1.5f,
            6500f to 0.4f,
            12000f to 2.0f
        )
    )

    /** YAMNet Scene 4: Movie / Cinema / Gaming (Action, Explosions, Soundtrack, Spatial FX). */
    val AI_MOVIE_CINEMA_EQ_GAINS_DB: FloatArray = sampleAnchorsOn12Bands(
        listOf(
            22f to -1.0f,
            38f to 2.5f,
            58f to 3.5f,
            80f to 3.5f,
            135f to 0.2f,
            250f to -2.0f,
            450f to -0.6f,
            1200f to 0.6f,
            2200f to 2.2f,
            3500f to 2.2f,
            6500f to 0.8f,
            12000f to 2.5f
        )
    )

    // Manual fine-tuning delta anchors layered cleanly onto Natural mode when user customizes sliders
    private data class CurveAnchor(val percent: Int, val gains: FloatArray)

    // Manual Sub-Bass deltas on [22 Hz, 38 Hz, 58 Hz, 90 Hz, 135 Hz, 240 Hz]
    private val MANUAL_SUB_BASS_ANCHORS = listOf(
        CurveAnchor(SubBassPreset.OFF.targetPercent, floatArrayOf(0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f)),
        CurveAnchor(SubBassPreset.BALANCED.targetPercent, floatArrayOf(-0.8f, 1.8f, 2.2f, 1.2f, 0.2f, -0.6f)),
        CurveAnchor(SubBassPreset.PUNCHY.targetPercent, floatArrayOf(-1.2f, 3.2f, 4.0f, 2.2f, 0.4f, -1.2f)),
        CurveAnchor(SubBassPreset.DEEP_BASS.targetPercent, floatArrayOf(-1.8f, 4.6f, 5.4f, 3.0f, 0.5f, -1.8f)),
        CurveAnchor(SubBassPreset.MAX_THUMP.targetPercent, floatArrayOf(-2.2f, 5.6f, 6.4f, 3.6f, 0.6f, -2.2f))
    )

    // Manual Vocal Clarity deltas on [240 Hz, 450 Hz, 1.2 kHz, 2.6 kHz, 4.0 kHz, 6.5 kHz, 12 kHz]
    private val MANUAL_VOCAL_ANCHORS = listOf(
        CurveAnchor(0, floatArrayOf(0.0f, 1.0f, 0.0f, -1.2f, -1.8f, -2.2f, -1.5f)),
        CurveAnchor(VocalPreset.WARM.targetPercent, floatArrayOf(0.0f, 0.8f, 0.0f, -0.8f, -1.4f, -1.8f, -1.0f)),
        CurveAnchor(VocalPreset.NATURAL.targetPercent, floatArrayOf(0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f)),
        CurveAnchor(VocalPreset.ENHANCED.targetPercent, floatArrayOf(-0.6f, 0.0f, 0.8f, 1.8f, 1.6f, 0.6f, 0.8f)),
        CurveAnchor(VocalPreset.STUDIO_CRISP.targetPercent, floatArrayOf(-1.0f, 0.0f, 1.2f, 2.6f, 2.4f, 1.4f, 2.0f)),
        CurveAnchor(100, floatArrayOf(-1.2f, 0.0f, 1.4f, 3.0f, 2.8f, 1.6f, 2.4f))
    )

    // Manual 3D Surround Width anchors (used only when user drags Surround slider in Natural mode)
    private val SURROUND_ANCHORS = listOf(
        0 to 0,
        SurroundPreset.STUDIO.targetPercent to 200,
        SurroundPreset.NATURAL.targetPercent to 420,
        SurroundPreset.WIDE.targetPercent to 680,
        SurroundPreset.CINEMA_3D.targetPercent to 850,
        100 to 920
    )

    /**
     * Resolves the full real-time DSP profile for one of the 4 preserved [SoundMode] tabs
     * (`Natural`, `3D Spatial`, `AI Adaptive`, `Sub-Bass 3D`) and active [aiScene].
     */
    fun resolveProfile(
        soundMode: SoundMode,
        subBassPercent: Int,
        surroundPercent: Int,
        vocalPercent: Int,
        aiScene: AiAudioScene = DEFAULT_AI_SCENE
    ): AuraDspProfile {
        return when (soundMode) {
            SoundMode.NATURAL -> resolveNaturalProfile(subBassPercent, surroundPercent, vocalPercent)
            SoundMode.SPATIAL_3D -> AuraDspProfile(
                soundMode = SoundMode.SPATIAL_3D,
                inputGainDb = SPATIAL_3D_INPUT_GAIN_DB,
                preEqGainsDb = SPATIAL_3D_EQ_GAINS_DB.copyOf(),
                preEqEnabled = true,
                mbcEnabled = true,
                mbcBands = SPATIAL_3D_MBC_BANDS,
                limiter = STANDARD_LIMITER,
                virtualizerStrength = SPATIAL_3D_VIRTUALIZER_STRENGTH,
                reverbEnabled = false,
                legacyBassBoostStrength = LEGACY_BASS_BOOST_DISABLED
            )

            SoundMode.SUB_BASS_3D -> AuraDspProfile(
                soundMode = SoundMode.SUB_BASS_3D,
                inputGainDb = SUB_BASS_3D_INPUT_GAIN_DB,
                preEqGainsDb = SUB_BASS_3D_EQ_GAINS_DB.copyOf(),
                preEqEnabled = true,
                mbcEnabled = true,
                mbcBands = SUB_BASS_3D_MBC_BANDS,
                limiter = SUB_BASS_3D_LIMITER,
                virtualizerStrength = SUB_BASS_3D_VIRTUALIZER_STRENGTH,
                reverbEnabled = false,
                legacyBassBoostStrength = LEGACY_BASS_BOOST_DISABLED
            )

            SoundMode.AI_ADAPTIVE -> resolveAiSceneProfile(aiScene)
        }
    }

    /**
     * Resolves the calibrated [AuraDspProfile] for a specific offline YAMNet [AiAudioScene].
     */
    fun resolveAiSceneProfile(scene: AiAudioScene): AuraDspProfile = when (scene) {
        AiAudioScene.SPEECH_PODCAST_CALL -> AuraDspProfile(
            soundMode = SoundMode.AI_ADAPTIVE,
            inputGainDb = AI_SPEECH_INPUT_GAIN_DB,
            preEqGainsDb = AI_SPEECH_EQ_GAINS_DB.copyOf(),
            preEqEnabled = true,
            mbcEnabled = true,
            mbcBands = AI_SPEECH_MBC_BANDS,
            limiter = STANDARD_LIMITER,
            virtualizerStrength = AI_SPEECH_VIRTUALIZER_STRENGTH,
            reverbEnabled = false,
            legacyBassBoostStrength = LEGACY_BASS_BOOST_DISABLED,
            aiScene = scene
        )

        AiAudioScene.BASS_HIGH_ENERGY -> AuraDspProfile(
            soundMode = SoundMode.AI_ADAPTIVE,
            inputGainDb = AI_BASS_INPUT_GAIN_DB,
            preEqGainsDb = AI_BASS_HIGH_ENERGY_EQ_GAINS_DB.copyOf(),
            preEqEnabled = true,
            mbcEnabled = true,
            mbcBands = AI_BASS_MBC_BANDS,
            limiter = STANDARD_LIMITER,
            virtualizerStrength = AI_BASS_VIRTUALIZER_STRENGTH,
            reverbEnabled = false,
            legacyBassBoostStrength = LEGACY_BASS_BOOST_DISABLED,
            aiScene = scene
        )

        AiAudioScene.ACOUSTIC_VOCAL_BALLAD -> AuraDspProfile(
            soundMode = SoundMode.AI_ADAPTIVE,
            inputGainDb = AI_ACOUSTIC_INPUT_GAIN_DB,
            preEqGainsDb = AI_ACOUSTIC_VOCAL_EQ_GAINS_DB.copyOf(),
            preEqEnabled = true,
            mbcEnabled = true,
            mbcBands = AI_ACOUSTIC_MBC_BANDS,
            limiter = STANDARD_LIMITER,
            virtualizerStrength = AI_ACOUSTIC_VIRTUALIZER_STRENGTH,
            reverbEnabled = false,
            legacyBassBoostStrength = LEGACY_BASS_BOOST_DISABLED,
            aiScene = scene
        )

        AiAudioScene.MOVIE_CINEMA_GAMING -> AuraDspProfile(
            soundMode = SoundMode.AI_ADAPTIVE,
            inputGainDb = AI_CINEMA_INPUT_GAIN_DB,
            preEqGainsDb = AI_MOVIE_CINEMA_EQ_GAINS_DB.copyOf(),
            preEqEnabled = true,
            mbcEnabled = true,
            mbcBands = AI_CINEMA_MBC_BANDS,
            limiter = STANDARD_LIMITER,
            virtualizerStrength = AI_CINEMA_VIRTUALIZER_STRENGTH,
            reverbEnabled = false,
            legacyBassBoostStrength = LEGACY_BASS_BOOST_DISABLED,
            aiScene = scene
        )
    }

    /**
     * Resolves `Natural` mode starting from the clean Monster Aura Fit D02 low-fatigue baseline
     * (`-1.5 dB` headroom, `Virtualizer = 0`, gentle `1.3:1` MBC, `-1.2 dB / -0.8 dB` Limiter)
     * and smoothly layering any user-adjusted manual Sub-Bass, Surround, or Vocal offsets with
     * automatic headroom scaling so manual boosts never clip.
     */
    private fun resolveNaturalProfile(
        subBassPercent: Int,
        surroundPercent: Int,
        vocalPercent: Int
    ): AuraDspProfile {
        val gains = calculateManualEqGainsDb(
            subBassPercent = subBassPercent,
            surroundPercent = surroundPercent,
            vocalPercent = vocalPercent
        )
        val peakBoostDb = gains.maxOrNull()?.coerceAtLeast(0f) ?: 0f
        // Keep exact -1.5 dB at default baseline; lower headroom smoothly if user boosts bass/vocals manually
        val extraHeadroomDb = ((peakBoostDb - 1.0f).coerceAtLeast(0f) * 0.72f)
        val inputGainDb = (NATURAL_INPUT_GAIN_DB - extraHeadroomDb).coerceIn(-6.5f, NATURAL_INPUT_GAIN_DB)
        val virtualizer = calculateVirtualizerStrength(surroundPercent)

        return AuraDspProfile(
            soundMode = SoundMode.NATURAL,
            inputGainDb = inputGainDb,
            preEqGainsDb = gains,
            preEqEnabled = true,
            mbcEnabled = true,
            mbcBands = NATURAL_MBC_BANDS,
            limiter = STANDARD_LIMITER,
            virtualizerStrength = virtualizer,
            reverbEnabled = false,
            legacyBassBoostStrength = LEGACY_BASS_BOOST_DISABLED
        )
    }

    /**
     * Computes the 12-band EQ curve (in dB) for `Natural` mode. At default sliders
     * (Sub-Bass Off, Surround 0%, Vocal Natural) this yields the exact [NATURAL_BASELINE_EQ_GAINS_DB].
     */
    fun calculateManualEqGainsDb(
        subBassPercent: Int,
        surroundPercent: Int,
        vocalPercent: Int
    ): FloatArray {
        val gains = NATURAL_BASELINE_EQ_GAINS_DB.copyOf()
        val bassDelta = interpolateCurve(MANUAL_SUB_BASS_ANCHORS, subBassPercent.coerceIn(0, 100))
        val vocalDelta = interpolateCurve(MANUAL_VOCAL_ANCHORS, vocalPercent.coerceIn(0, 100))

        gains[BAND_22_HZ] += bassDelta[0]
        gains[BAND_38_HZ] += bassDelta[1]
        gains[BAND_58_HZ] += bassDelta[2]
        gains[BAND_90_HZ] += bassDelta[3]
        gains[BAND_135_HZ] += bassDelta[4]
        gains[BAND_240_HZ] += minOf(bassDelta[5], vocalDelta[0])
        gains[BAND_450_HZ] += vocalDelta[1]
        gains[BAND_1200_HZ] += vocalDelta[2]
        gains[BAND_2600_HZ] += vocalDelta[3]
        gains[BAND_4000_HZ] += vocalDelta[4]
        gains[BAND_6500_HZ] += vocalDelta[5]
        gains[BAND_12000_HZ] += vocalDelta[6]

        if (surroundPercent.coerceIn(0, 100) >= SurroundPreset.CINEMA_3D.targetPercent) {
            gains[BAND_12000_HZ] += 1.0f
        }

        for (i in gains.indices) {
            gains[i] = gains[i].coerceIn(MIN_EQ_GAIN_DB, MAX_EQ_GAIN_DB)
        }
        return gains
    }

    /**
     * Smoothstep-eased interpolation between two [AuraDspProfile] snapshots for click-free
     * live parameter ramping (`~220 ms` manual switches, `~500 ms` YAMNet AI scene crossfades).
     */
    fun interpolateProfile(
        from: AuraDspProfile,
        to: AuraDspProfile,
        rawFraction: Float
    ): AuraDspProfile {
        val t = rawFraction.coerceIn(0f, 1f)
        if (t <= 0f) return from
        if (t >= 1f) return to
        val e = smoothStepFraction(t)

        val gains = FloatArray(EQ_BAND_COUNT) { i ->
            val a = from.preEqGainsDb.getOrElse(i) { 0f }
            val b = to.preEqGainsDb.getOrElse(i) { 0f }
            (a + (b - a) * e).coerceIn(MIN_EQ_GAIN_DB, MAX_EQ_GAIN_DB)
        }

        val mbcBands = List(MBC_BAND_COUNT) { i ->
            val a = from.mbcBands.getOrElse(i) { NATURAL_MBC_BANDS[i] }
            val b = to.mbcBands.getOrElse(i) { NATURAL_MBC_BANDS[i] }
            MbcBandSpec(
                enabled = b.enabled,
                cutoffFrequencyHz = lerp(a.cutoffFrequencyHz, b.cutoffFrequencyHz, e),
                attackTimeMs = lerp(a.attackTimeMs, b.attackTimeMs, e),
                releaseTimeMs = lerp(a.releaseTimeMs, b.releaseTimeMs, e),
                ratio = lerp(a.ratio, b.ratio, e),
                thresholdDb = lerp(a.thresholdDb, b.thresholdDb, e),
                kneeWidthDb = lerp(a.kneeWidthDb, b.kneeWidthDb, e),
                noiseGateThresholdDb = lerp(a.noiseGateThresholdDb, b.noiseGateThresholdDb, e),
                expanderRatio = lerp(a.expanderRatio, b.expanderRatio, e),
                preGainDb = lerp(a.preGainDb, b.preGainDb, e),
                postGainDb = lerp(a.postGainDb, b.postGainDb, e)
            )
        }

        val lim = LimiterSpec(
            enabled = from.limiter.enabled || to.limiter.enabled,
            linkGroup = to.limiter.linkGroup,
            attackTimeMs = lerp(from.limiter.attackTimeMs, to.limiter.attackTimeMs, e),
            releaseTimeMs = lerp(from.limiter.releaseTimeMs, to.limiter.releaseTimeMs, e),
            ratio = lerp(from.limiter.ratio, to.limiter.ratio, e),
            thresholdDb = lerp(from.limiter.thresholdDb, to.limiter.thresholdDb, e),
            postGainDb = lerp(from.limiter.postGainDb, to.limiter.postGainDb, e),
            ceilingDb = lerp(from.limiter.ceilingDb, to.limiter.ceilingDb, e)
        )

        return AuraDspProfile(
            soundMode = to.soundMode,
            inputGainDb = lerp(from.inputGainDb, to.inputGainDb, e),
            preEqGainsDb = gains,
            preEqEnabled = true,
            mbcEnabled = true,
            mbcBands = mbcBands,
            limiter = lim,
            virtualizerStrength = lerp(
                from.virtualizerStrength.toFloat(),
                to.virtualizerStrength.toFloat(),
                e
            ).roundToInt().coerceIn(0, MAX_VIRTUALIZER_STRENGTH),
            reverbEnabled = false,
            legacyBassBoostStrength = LEGACY_BASS_BOOST_DISABLED,
            aiScene = to.aiScene
        )
    }

    /**
     * Combines mode headroom [profileInputGainDb] cleanly with Stage 2 Stereo Balance per-channel
     * attenuation (`channel 0 = Left`, `channel 1 = Right`) so neither headroom nor stereo balance
     * overwrites the other.
     */
    fun computePerChannelInputGainDb(
        profileInputGainDb: Float,
        normalizedBalance: Float
    ): Pair<Float, Float> {
        val (balLeftDb, balRightDb) = com.aurades.app.data.UtilityHelpers.calculateStereoBalanceGainsDb(
            normalizedBalance
        )
        return (profileInputGainDb + balLeftDb) to (profileInputGainDb + balRightDb)
    }

    /** Smoothstep easing shared by profile and stereo-balance ramps. */
    fun smoothStepFraction(rawFraction: Float): Float {
        val t = rawFraction.coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }

    /**
     * Computes Virtualizer strength (0..1000) for manual Surround fine-tuning in Natural mode.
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
     * Samples a sorted list of `(frequencyHz, gainDb)` anchor points onto the 12 studio EQ bands
     * in smooth log-frequency space.
     */
    fun sampleAnchorsOn12Bands(anchors: List<Pair<Float, Float>>): FloatArray {
        val sorted = anchors.sortedBy { it.first }
        return FloatArray(EQ_BAND_COUNT) { idx ->
            interpolateFromAnchors(sorted, EQ_CENTER_FREQUENCIES_HZ[idx])
        }
    }

    /**
     * Interpolates a 12-band EQ curve at any arbitrary frequency (Hz) in log-frequency space
     * (used for diagnostics verification and OEM Equalizer fallback mapping).
     */
    fun interpolateGainDbAtFrequency(gainsDb12Band: FloatArray, frequencyHz: Float): Float {
        if (gainsDb12Band.isEmpty()) return 0f
        val centers = EQ_CENTER_FREQUENCIES_HZ
        val lastIdx = minOf(gainsDb12Band.lastIndex, centers.lastIndex)
        if (frequencyHz <= centers[0]) return gainsDb12Band[0].coerceIn(MIN_EQ_GAIN_DB, MAX_EQ_GAIN_DB)
        if (frequencyHz >= centers[lastIdx]) return gainsDb12Band[lastIdx].coerceIn(MIN_EQ_GAIN_DB, MAX_EQ_GAIN_DB)

        val targetLog = ln(frequencyHz.toDouble())
        for (i in 0 until lastIdx) {
            val f0 = centers[i]
            val f1 = centers[i + 1]
            if (frequencyHz in f0..f1) {
                val log0 = ln(f0.toDouble())
                val log1 = ln(f1.toDouble())
                val t = if (log1 > log0) ((targetLog - log0) / (log1 - log0)).toFloat() else 0f
                val interpolated = gainsDb12Band[i] + (gainsDb12Band[i + 1] - gainsDb12Band[i]) * t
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
     * Legacy Android `BassBoost` is strictly disabled (`0`) across ALL modes to eliminate
     * double-boosting, muddiness, and clipping. All bass shaping is handled exclusively by
     * `DynamicsProcessing` (`inputGain`, 12-band `PreEQ`, 3-band `MBC`, and `Limiter`).
     */
    @Suppress("UNUSED_PARAMETER")
    fun calculateFallbackBassBoostStrength(profile: AuraDspProfile): Short = LEGACY_BASS_BOOST_DISABLED

    private fun interpolateFromAnchors(sorted: List<Pair<Float, Float>>, freqHz: Float): Float {
        if (sorted.isEmpty()) return 0f
        if (freqHz <= sorted.first().first) return sorted.first().second.coerceIn(MIN_EQ_GAIN_DB, MAX_EQ_GAIN_DB)
        if (freqHz >= sorted.last().first) return sorted.last().second.coerceIn(MIN_EQ_GAIN_DB, MAX_EQ_GAIN_DB)

        val targetLog = ln(freqHz.toDouble())
        for (i in 0 until sorted.lastIndex) {
            val (f0, g0) = sorted[i]
            val (f1, g1) = sorted[i + 1]
            if (freqHz in f0..f1) {
                val log0 = ln(f0.toDouble())
                val log1 = ln(f1.toDouble())
                val t = if (log1 > log0) ((targetLog - log0) / (log1 - log0)).toFloat() else 0f
                return (g0 + (g1 - g0) * t).coerceIn(MIN_EQ_GAIN_DB, MAX_EQ_GAIN_DB)
            }
        }
        return 0f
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

    private fun lerp(a: Float, b: Float, t: Float): Float = a + (b - a) * t
}
