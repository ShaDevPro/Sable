package com.dualphone.app.ui.assistant

import java.util.concurrent.locks.ReentrantReadWriteLock
import kotlin.concurrent.read
import kotlin.concurrent.write
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Real-time lightweight vocal spectrum & RMS analyzer.
 *
 * Uses 8 Goertzel bandpass resonators tuned across human speech formants
 * (fundamental chest warmth -> vowel formants -> crisp consonant articulation -> brilliance)
 * so PCM audio from microphone capture, Gemini Live/Cloud AudioTrack, and pre-decoded Edge HD
 * speech drives a genuine equalizer rather than a single scalar amplitude.
 */
object AudioSpectrumAnalyzer {

    const val BAND_COUNT = 8

    /** Center frequencies (Hz) tuned for rich human speech spectral balance. */
    val CENTER_FREQUENCIES_HZ = floatArrayOf(
        140f,   // Band 0: Fundamental warmth / chest resonance
        300f,   // Band 1: Lower vowel body
        560f,   // Band 2: Vowel formant F1
        950f,   // Band 3: Lower-mid presence
        1500f,  // Band 4: Core intelligibility / F2
        2300f,  // Band 5: Upper speech clarity
        3400f,  // Band 6: Crisp consonant articulation
        5000f,  // Band 7: Breath & sibilance brilliance
    )

    // Pre-emphasis compensation so crisp speech harmonics balance natural 1/f roll-off.
    private val BAND_GAIN = floatArrayOf(
        1.05f, 1.10f, 1.22f, 1.35f, 1.55f, 1.85f, 2.25f, 2.75f
    )

    // Reused per-thread scratch buffer to avoid 16 MB/10s GC churn during 20-40 Hz voice analysis.
    private val scratchSamplesThreadLocal = ThreadLocal<DoubleArray?>()

    private fun acquireScratchSamples(neededSize: Int): DoubleArray {
        val current = scratchSamplesThreadLocal.get()
        if (current != null && current.size >= neededSize) {
            return current
        }
        val grown = DoubleArray(neededSize.coerceAtLeast(1024))
        scratchSamplesThreadLocal.set(grown)
        return grown
    }

    /**
     * Analyzes 16-bit signed little-endian PCM bytes into normalized RMS and [BAND_COUNT] spectral
     * bands `[0f..1f]`. When [outBands] is provided (length >= 8), writes in-place with zero heap allocations.
     */
    fun analyzePcm16(
        bytes: ByteArray,
        length: Int,
        sampleRate: Int,
        channels: Int = 1,
        outBands: FloatArray? = null,
        offset: Int = 0,
    ): Float {
        val safeChannels = channels.coerceAtLeast(1)
        val safeOffset = offset.coerceIn(0, bytes.size)
        val availableBytes = min(length, bytes.size - safeOffset).coerceAtLeast(0)
        val totalSamples = availableBytes / 2
        val frameCount = totalSamples / safeChannels
        if (frameCount <= 0 || sampleRate <= 0) {
            if (outBands != null) {
                for (i in 0 until min(BAND_COUNT, outBands.size)) outBands[i] = 0f
            }
            return 0f
        }

        // Subsample stride on huge buffers while keeping Nyquist headroom above 12 kHz.
        val stride = when {
            frameCount > 4096 -> (frameCount / 1024).coerceAtLeast(1)
            else -> 1
        }
        val effectiveRate = sampleRate.toDouble() / stride
        val sampleCount = (frameCount + stride - 1) / stride
        val samples = acquireScratchSamples(sampleCount)

        var sumSq = 0.0
        var n = 0
        var frameIdx = 0
        while (frameIdx < frameCount && n < sampleCount) {
            var sampleAcc = 0.0
            val baseByteIdx = safeOffset + frameIdx * safeChannels * 2
            for (c in 0 until safeChannels) {
                val bi = baseByteIdx + c * 2
                if (bi + 1 < bytes.size) {
                    val s = ((bytes[bi + 1].toInt() shl 8) or (bytes[bi].toInt() and 0xFF)).toShort().toDouble()
                    sampleAcc += s
                }
            }
            val monoNorm = (sampleAcc / safeChannels) / 32768.0
            samples[n++] = monoNorm
            sumSq += monoNorm * monoNorm
            frameIdx += stride
        }

        if (n == 0) {
            if (outBands != null) {
                for (i in 0 until min(BAND_COUNT, outBands.size)) outBands[i] = 0f
            }
            return 0f
        }

        // Convert PCM RMS (typical conversational speech ~0.03..0.28 full-scale) perceptually.
        val rawRms = sqrt(sumSq / n)
        val rms = (ln(1.0 + rawRms * 18.0) / ln(1.0 + 5.2)).toFloat().coerceIn(0f, 1f)

        if (outBands != null && outBands.size >= BAND_COUNT) {
            // Apply Hann window during Goertzel pass to minimize spectral leakage across bands.
            val twoPiOverEffRate = 2.0 * PI / effectiveRate
            val invDenom = if (n > 1) 1.0 / (n - 1) else 0.0
            for (b in 0 until BAND_COUNT) {
                val targetHz = CENTER_FREQUENCIES_HZ[b].toDouble()
                if (targetHz >= effectiveRate * 0.48) {
                    outBands[b] = 0f
                    continue
                }
                val omega = twoPiOverEffRate * targetHz
                val coeff = 2.0 * cos(omega)
                var q1 = 0.0
                var q2 = 0.0
                for (i in 0 until n) {
                    val window = 0.5 - 0.5 * cos(2.0 * PI * i * invDenom)
                    val q0 = coeff * q1 - q2 + samples[i] * window
                    q2 = q1
                    q1 = q0
                }
                val power = max(0.0, q1 * q1 + q2 * q2 - q1 * q2 * coeff)
                // Normalize amplitude relative to window sum (~0.5 * N).
                val amplitude = sqrt(power) / (0.25 * n.coerceAtLeast(1))
                val scaled = amplitude * BAND_GAIN[b]
                val logNorm = (ln(1.0 + scaled * 20.0) / ln(1.0 + 4.5)).toFloat().coerceIn(0f, 1f)
                outBands[b] = logNorm
            }
        }

        return rms
    }

    /**
     * Synthesizes a balanced speech-like multi-band profile strictly scaled by scalar [level]
     * for single-value sources such as Android `SpeechRecognizer.onRmsChanged`.
     * Produces strict zeros whenever [level] <= 0.015f so silences never show fake bounces.
     */
    fun synthesizeLevelBands(level: Float, phaseSec: Float, outBands: FloatArray) {
        val count = min(BAND_COUNT, outBands.size)
        val clean = level.coerceIn(0f, 1f)
        if (clean <= 0.015f) {
            for (i in 0 until count) outBands[i] = 0f
            return
        }
        // Spectral weights resembling vocal energy contour across low/mid/high formants.
        val envelopeShape = floatArrayOf(0.84f, 0.96f, 1.00f, 0.92f, 0.86f, 0.74f, 0.58f, 0.44f)
        for (i in 0 until count) {
            val ripple = 0.78f + 0.22f * sin(phaseSec * (5.2f + i * 1.45f) + i * 0.85f)
            outBands[i] = (clean * envelopeShape[i] * ripple).coerceIn(0f, 1f)
        }
    }

    /**
     * Smoothly updates [current] spectrum toward [target] using asymmetric attack/decay
     * (snappy on syllables, silk-smooth on trailing vowels and pauses).
     */
    fun applySpectrumAttackDecay(
        target: FloatArray,
        current: FloatArray,
        attack: Float = 0.48f,
        decay: Float = 0.20f,
    ) {
        val count = min(target.size, current.size)
        for (i in 0 until count) {
            val t = target[i].coerceIn(0f, 1f)
            val c = current[i]
            val factor = if (t >= c) attack else decay
            val next = c + (t - c) * factor
            current[i] = if (next < 0.002f && t <= 0.002f) 0f else next
        }
    }
}

/**
 * Thread-safe time-indexed table of decoded `(rms, bands)` speech frames,
 * enabling millisecond-synced spectrum visuals during `MediaPlayer` playback.
 */
class SpeechSpectrumTimeline(val frameStepMs: Int = 35) {

    private val lock = ReentrantReadWriteLock()
    private val rmsFrames = ArrayList<Float>(128)
    private val bandFrames = ArrayList<FloatArray>(128)

    @Volatile
    var isDecodingComplete: Boolean = false

    val frameCount: Int
        get() = lock.read { rmsFrames.size }

    fun appendFrame(rms: Float, bands: FloatArray) {
        val copy = FloatArray(AudioSpectrumAnalyzer.BAND_COUNT)
        val n = min(copy.size, bands.size)
        for (i in 0 until n) copy[i] = bands[i].coerceIn(0f, 1f)
        lock.write {
            rmsFrames.add(rms.coerceIn(0f, 1f))
            bandFrames.add(copy)
        }
    }

    /**
     * Linearly interpolates `(rms, bands)` at [positionMs].
     * Returns `-1f` if frames for this timestamp have not been decoded yet.
     */
    fun sampleAt(positionMs: Long, outBands: FloatArray): Float {
        lock.read {
            if (rmsFrames.isEmpty()) return -1f
            val step = frameStepMs.coerceAtLeast(1).toFloat()
            val exactIndex = (positionMs.coerceAtLeast(0L) / step)
            val idx0 = exactIndex.toInt()
            if (idx0 >= rmsFrames.size) {
                return if (isDecodingComplete) {
                    for (b in 0 until min(AudioSpectrumAnalyzer.BAND_COUNT, outBands.size)) outBands[b] = 0f
                    0f
                } else {
                    -1f
                }
            }
            val idx1 = min(idx0 + 1, rmsFrames.size - 1)
            val frac = (exactIndex - idx0).coerceIn(0f, 1f)

            val r0 = rmsFrames[idx0]
            val r1 = rmsFrames[idx1]
            val b0 = bandFrames[idx0]
            val b1 = bandFrames[idx1]
            val bandCount = min(AudioSpectrumAnalyzer.BAND_COUNT, outBands.size)
            for (b in 0 until bandCount) {
                outBands[b] = b0[b] + (b1[b] - b0[b]) * frac
            }
            return r0 + (r1 - r0) * frac
        }
    }
}
