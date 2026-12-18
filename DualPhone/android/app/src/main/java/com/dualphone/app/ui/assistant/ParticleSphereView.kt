package com.dualphone.app.ui.assistant

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.util.AttributeSet
import android.view.View
import android.view.animation.LinearInterpolator
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt


/**
 * États vocaux unifiés des apps Sable/DualPhone (équivalent de l'enum Halio,
 * déclaré ici pour rester autonome sans copier GeminiLiveClient).
 */
enum class VoiceState { Idle, Connecting, Listening, Searching, AiSpeaking, Error }

/**
 * Pure Kotlin 3D Fibonacci spherical lattice generator shared with JVM geometry tests.
 */
object FibonacciSphereGeometry {

    data class LatticePoint(
        val nx: Float,
        val ny: Float,
        val nz: Float,
        val bandIndex: Int,
        val shellLayer: Int, // 0 = outer shell, 1 = inner luminous core shell
        val azimuth: Float,
        val latitude: Float,
        val sizeBias: Float,
        val colorSlot: Int,
    )

    private val GOLDEN_ANGLE = (PI * (3.0 - sqrt(5.0))).toFloat()

    data class SphereQualityProfile(
        val activeParticles: Int,
        val eqBars: Int,
        val frameIntervalMs: Long,
        val enableGlowAndShaders: Boolean,
    )

    val PROFILE_STANDARD = SphereQualityProfile(
        activeParticles = 336,
        eqBars = 48,
        frameIntervalMs = 16L,
        enableGlowAndShaders = true,
    )

    val PROFILE_LITE = SphereQualityProfile(
        activeParticles = 68,
        eqBars = 24,
        frameIntervalMs = 38L,
        enableGlowAndShaders = false,
    )

    fun qualityProfile(liteMode: Boolean): SphereQualityProfile =
        if (liteMode) PROFILE_LITE else PROFILE_STANDARD

    /**
     * Generates a golden-angle Fibonacci lattice across outer (`0.96R`) and inner (`0.58R`) shells,
     * mapping coherent spectral ribbons across all 8 frequency bands.
     */
    fun generateLattice(outerCount: Int = 272, innerCount: Int = 64): Array<LatticePoint> {
        val safeOuter = outerCount.coerceAtLeast(1)
        val safeInner = innerCount.coerceAtLeast(0)
        val total = safeOuter + safeInner
        val out = ArrayList<LatticePoint>(total)

        fun buildShell(count: Int, shellLayer: Int) {
            for (i in 0 until count) {
                val y = 1f - (2f * (i + 0.5f) / count.toFloat())
                val radiusAtY = sqrt(max(0f, 1f - y * y))
                val theta = GOLDEN_ANGLE * i + (shellLayer * 0.85f)
                val x = radiusAtY * cos(theta)
                val z = radiusAtY * sin(theta)

                // Coherent band mapping: warm lows near equatorial belt & core, highs toward poles/filaments.
                val latAbs = abs(y)
                val azimuthWrap = ((theta % (2f * PI.toFloat())) + 2f * PI.toFloat()) % (2f * PI.toFloat())
                val sector = ((azimuthWrap / (2f * PI.toFloat())) * 4f).toInt().coerceIn(0, 3)
                val band = if (shellLayer == 1) {
                    sector % 4 // inner core resonates warmly on bass & low-mids
                } else {
                    ((latAbs * 5.2f).toInt() + sector).coerceIn(0, AudioSpectrumAnalyzer.BAND_COUNT - 1)
                }

                // Deterministic crisp size variation along Fibonacci index (high contrast anchors on white)
                val sizeBias = if (shellLayer == 0) {
                    if (i % 7 == 0) 1.38f else if (i % 3 == 0) 1.12f else 0.88f
                } else {
                    0.72f + (i % 3) * 0.14f
                }

                out.add(
                    LatticePoint(
                        nx = x,
                        ny = y,
                        nz = z,
                        bandIndex = band,
                        shellLayer = shellLayer,
                        azimuth = theta,
                        latitude = y,
                        sizeBias = sizeBias,
                        colorSlot = (i + shellLayer * 2) % 6,
                    ),
                )
            }
        }

        buildShell(safeOuter, 0)
        buildShell(safeInner, 1)
        return out.toTypedArray()
    }
}

/**
 * True 3D Fibonacci Particle Sphere + Volumetric Audio Equalizer for Halio voice chats.
 *
 * Features:
 * - Real 3D perspective projection, dual-shell Fibonacci lattice, and depth-sorted rendering (0 frame allocs).
 * - Translucent volumetric luminous core centered between back and front hemispheres for crisp 3D read on `#FFFFFF`.
 * - 48-capsule precision radial spectrum equalizer + 3D tilted equatorial guide ring driven by 8 live audio bands.
 * - Authentic syllable-accurate response for Gemini Live PCM, Gemini Cloud PCM, Edge Neural HD decoded MP3, and mic RMS.
 */
class ParticleSphereView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0,
) : View(context, attrs, defStyleAttr) {

    companion object {
        private const val OUTER_PARTICLES = 272
        private const val INNER_PARTICLES = 64
        private const val TOTAL_PARTICLES = OUTER_PARTICLES + INNER_PARTICLES
        private const val LITE_OUTER_STEP = 4
        private const val EQ_BAR_COUNT = 48
        private const val LITE_FRAME_INTERVAL_MS = 38L
        private const val TELEMETRY_GRACE_MS = 450L

        /** Dégradé Gemini des apps Sable/DualPhone : bleu → violet → corail. */
        val PALETTE_SABLE = intArrayOf(
            0xFF4285F4.toInt(),
            0xFF9B72CB.toInt(),
            0xFF7EA8F8.toInt(),
            0xFF232B38.toInt(),
            0xFFD96570.toInt(),
            0xFFB9A8E8.toInt(),
        )

        /** Luxury light-mode bronze/amber/charcoal palette for default Halio Voice Chat. */
        val PALETTE_CLASSIC = intArrayOf(
            0xFF9A5B25.toInt(),
            0xFFD97706.toInt(),
            0xFFC0843D.toInt(),
            0xFF1F2937.toInt(),
            0xFFF59E0B.toInt(),
            0xFFD4A574.toInt(),
        )

        /** Crisp clinical teal/ocean/cyan palette for Dr. Halio & medication reminders. */
        val PALETTE_MEDICAL = intArrayOf(
            0xFF0369A1.toInt(),
            0xFF0EA5E9.toInt(),
            0xFF0D9488.toInt(),
            0xFF0F172A.toInt(),
            0xFF06B6D4.toInt(),
            0xFF38BDF8.toInt(),
        )

        /** Luminous emerald/gold palette for Al-Mourchid & Fajr spiritual briefings. */
        val PALETTE_SPIRITUAL = intArrayOf(
            0xFF047857.toInt(),
            0xFF10B981.toInt(),
            0xFFB45309.toInt(),
            0xFF064E3B.toInt(),
            0xFFD97706.toInt(),
            0xFF34D399.toInt(),
        )
    }

    private var palette = PALETTE_CLASSIC.copyOf()

    private val errorPalette = intArrayOf(
        0xFFDC2626.toInt(),
        0xFFEF4444.toInt(),
        0xFF991B1B.toInt(),
        0xFF7F1D1D.toInt(),
        0xFFF87171.toInt(),
        0xFFFCA5A5.toInt(),
    )

    private val lattice = FibonacciSphereGeometry.generateLattice(OUTER_PARTICLES, INNER_PARTICLES)
    private val liteLatticeIndices: IntArray = (0 until OUTER_PARTICLES step LITE_OUTER_STEP).toList().toIntArray()
    private val fullLatticeIndices: IntArray = IntArray(TOTAL_PARTICLES) { it }
    private var liteMode: Boolean = false

    // Pre-allocated 0-GC per-frame projection buffers
    private val sortedSlots = IntArray(TOTAL_PARTICLES) { it }
    private val projX = FloatArray(TOTAL_PARTICLES)
    private val projY = FloatArray(TOTAL_PARTICLES)
    private val projZ = FloatArray(TOTAL_PARTICLES)
    private val projDepth = FloatArray(TOTAL_PARTICLES)
    private val projBandEnergy = FloatArray(TOTAL_PARTICLES)
    private val projLatticeIdx = IntArray(TOTAL_PARTICLES)

    // Audio & state smoothing
    private var voiceState: VoiceState = VoiceState.Idle
    private var targetLevel = 0f
    private var smoothLevel = 0f
    private val targetBands = FloatArray(AudioSpectrumAnalyzer.BAND_COUNT)
    private val smoothBands = FloatArray(AudioSpectrumAnalyzer.BAND_COUNT)
    private val tempFallbackBands = FloatArray(AudioSpectrumAnalyzer.BAND_COUNT)

    private var lastSpectrumPacketAtMs = 0L
    private var lastLevelPacketAtMs = 0L
    private var yawRad = 0f
    private var animTimeMs = 0L
    private var lastTickMs = 0L
    private var lastFrameEmitMs = 0L

    // Reusable Paints & Shaders (zero allocations inside onDraw)
    private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val bloomPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val auraPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val corePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val eqPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val orbitPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
    }
    private val arcPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }

    private val auraMatrix = Matrix()
    private val coreMatrix = Matrix()
    private val equatorRect = RectF()
    private val arcRect = RectF()
    private var cachedAuraShader: RadialGradient? = null
    private var cachedCoreShader: RadialGradient? = null
    private var shaderPaletteKey = 0

    private val animator = ValueAnimator.ofFloat(0f, 1f).apply {
        duration = 1000L
        repeatCount = ValueAnimator.INFINITE
        interpolator = LinearInterpolator()
        addUpdateListener {
            val now = System.currentTimeMillis()
            if (liteMode && (now - lastFrameEmitMs) < LITE_FRAME_INTERVAL_MS) {
                return@addUpdateListener
            }
            lastFrameEmitMs = now
            stepSimulation()
            invalidate()
        }
    }

    init {
        ensureShadersValid(activePalette())
        lastTickMs = System.currentTimeMillis()
        animator.start()
    }

    fun isLiteMode(): Boolean = liteMode

    /**
     * Switches between full 336-particle shader 3D rendering and lightweight 68-particle Lite 3D mode
     * (~26 FPS, flat translucent core, zero bloom or shader matrix uploads) for low-RAM/GPU devices.
     */
    fun setLiteMode(enabled: Boolean) {
        if (liteMode == enabled) return
        liteMode = enabled
        lastFrameEmitMs = 0L
        invalidate()
    }

    fun setPalette(newPalette: IntArray) {
        if (newPalette.isEmpty()) return
        palette = newPalette.copyOf()
        shaderPaletteKey = 0
        ensureShadersValid(activePalette())
        invalidate()
    }

    fun setState(state: VoiceState) {
        val changed = voiceState != state
        voiceState = state
        if (state == VoiceState.Idle || state == VoiceState.Error) {
            targetLevel = 0f
            targetBands.fill(0f)
        }
        if (changed) {
            shaderPaletteKey = 0
            ensureShadersValid(activePalette())
            invalidate()
        }
    }

    /**
     * Scalar audio level update (`0f..1f`), used by single-value callers such as
     * Android `SpeechRecognizer.onRmsChanged`. Derives balanced speech formants strictly
     * scaled by [level] so silence yields zero equalizer movement.
     */
    fun setAudioLevel(level: Float) {
        val clean = level.coerceIn(0f, 1f)
        lastLevelPacketAtMs = System.currentTimeMillis()
        targetLevel = if (clean <= 0.015f) 0f else maxOf(targetLevel * 0.65f, clean)
        AudioSpectrumAnalyzer.synthesizeLevelBands(clean, animTimeMs * 0.001f, targetBands)
    }

    /**
     * Full multi-band real-time audio spectrum (`rms` and 8 vocal bands `0f..1f`),
     * emitted by Gemini Live PCM, Gemini Cloud PCM, and Edge Neural HD decoded MP3.
     */
    fun setAudioSpectrum(rms: Float, bands: FloatArray) {
        val cleanRms = rms.coerceIn(0f, 1f)
        val now = System.currentTimeMillis()
        lastLevelPacketAtMs = now
        lastSpectrumPacketAtMs = now
        targetLevel = if (cleanRms <= 0.012f) 0f else cleanRms
        val n = min(targetBands.size, bands.size)
        for (i in 0 until n) {
            val b = bands[i].coerceIn(0f, 1f)
            targetBands[i] = if (b <= 0.01f) 0f else b
        }
    }

    private fun activePalette(): IntArray = if (voiceState == VoiceState.Error) errorPalette else palette

    private fun ensureShadersValid(colors: IntArray) {
        val key = colors.contentHashCode()
        if (key == shaderPaletteKey && cachedAuraShader != null && cachedCoreShader != null) return
        shaderPaletteKey = key

        val primary = colors[0]
        val mid = colors[min(1, colors.lastIndex)]
        val warm = colors[min(4, colors.lastIndex)]

        cachedAuraShader = RadialGradient(
            0f,
            0f,
            1f,
            intArrayOf(
                withAlpha(warm, 58),
                withAlpha(mid, 24),
                0x00000000,
            ),
            floatArrayOf(0f, 0.56f, 1f),
            Shader.TileMode.CLAMP,
        )

        // Subtle off-center top-left luminous highlight inside the translucent glass core sphere
        cachedCoreShader = RadialGradient(
            -0.28f,
            -0.30f,
            1.18f,
            intArrayOf(
                0xE6FFFFFF.toInt(),
                withAlpha(warm, 64),
                withAlpha(primary, 92),
            ),
            floatArrayOf(0f, 0.52f, 1f),
            Shader.TileMode.CLAMP,
        )
    }

    private fun stepSimulation() {
        val now = System.currentTimeMillis()
        val dtMs = (now - lastTickMs).coerceIn(4L, 64L)
        lastTickMs = now
        animTimeMs += dtMs
        val tSec = animTimeMs * 0.001f
        val dtSec = dtMs * 0.001f

        val hasRecentAudio = (now - lastLevelPacketAtMs) <= TELEMETRY_GRACE_MS
        val hasRecentSpectrum = (now - lastSpectrumPacketAtMs) <= TELEMETRY_GRACE_MS

        // Only synthesize fallback cadence if AiSpeaking has NO active audio telemetry stream yet
        if (voiceState == VoiceState.AiSpeaking && !hasRecentAudio) {
            val synthetic = (
                0.24f +
                    0.18f * abs(sin(tSec * 7.2f)) +
                    0.14f * abs(sin(tSec * 12.9f + 0.7f))
                ).coerceIn(0f, 0.78f)
            AudioSpectrumAnalyzer.synthesizeLevelBands(synthetic, tSec, tempFallbackBands)
            smoothLevel += (synthetic - smoothLevel) * 0.25f
            AudioSpectrumAnalyzer.applySpectrumAttackDecay(tempFallbackBands, smoothBands, 0.35f, 0.18f)
        } else {
            val effectiveTargetLevel = when {
                voiceState == VoiceState.Searching || voiceState == VoiceState.Connecting ->
                    max(targetLevel, 0.16f + 0.08f * sin(tSec * 4.5f))
                else -> targetLevel
            }
            val attack = if (effectiveTargetLevel >= smoothLevel) 0.45f else 0.18f
            smoothLevel += (effectiveTargetLevel - smoothLevel) * attack
            if (!hasRecentSpectrum && !hasRecentAudio) {
                targetLevel *= 0.86f
                for (b in targetBands.indices) targetBands[b] *= 0.84f
            } else {
                // Gentle frame decay between sparse packets (e.g. SpeechRecognizer ~80ms)
                targetLevel *= 0.93f
                for (b in targetBands.indices) targetBands[b] *= 0.91f
            }
            AudioSpectrumAnalyzer.applySpectrumAttackDecay(targetBands, smoothBands)
        }

        // Smooth angular 3D sphere rotation proportional to voice state & energy
        val omegaRadPerSec = when (voiceState) {
            VoiceState.Connecting, VoiceState.Searching -> 1.15f
            VoiceState.AiSpeaking -> 0.42f + smoothLevel * 0.95f
            VoiceState.Listening -> 0.28f + smoothLevel * 0.65f
            VoiceState.Error -> 0.12f
            VoiceState.Idle -> 0.22f
        }
        yawRad = (yawRad + omegaRadPerSec * dtSec) % (2f * PI.toFloat())
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (width <= 0 || height <= 0) return

        val colors = activePalette()
        val isLite = liteMode
        if (!isLite) {
            ensureShadersValid(colors)
        }

        val cx = width * 0.5f
        val cy = height * 0.5f
        val minHalf = min(cx, cy)
        val density = resources?.displayMetrics?.density ?: 2f
        val tSec = animTimeMs * 0.001f

        val breath = when (voiceState) {
            VoiceState.Idle -> 0.016f * sin(tSec * 1.9f)
            VoiceState.Error -> 0.012f * sin(tSec * 2.5f)
            else -> 0.012f * sin(tSec * 2.3f)
        }
        val bassEnergy = (smoothBands[0] + smoothBands[1]) * 0.5f
        val midEnergy = (smoothBands[2] + smoothBands[3] + smoothBands[4]) / 3f

        val sphereR = minHalf * 0.66f * (1f + breath + smoothLevel * 0.09f + bassEnergy * 0.05f)
        val eqBaseR = sphereR * 1.07f
        val maxEqBarExtent = minHalf * 0.26f

        // 1. Soft atmospheric ambient aura behind sphere
        val auraR = sphereR * (1.26f + smoothLevel * 0.22f)
        if (isLite) {
            auraPaint.shader = null
            auraPaint.color = colors[min(4, colors.lastIndex)]
            auraPaint.alpha = (22 + (smoothLevel * 22).toInt()).coerceIn(18, 46)
            canvas.drawCircle(cx, cy, auraR * 0.92f, auraPaint)
        } else {
            cachedAuraShader?.let { shader ->
                auraMatrix.setScale(auraR, auraR)
                auraMatrix.postTranslate(cx, cy)
                shader.setLocalMatrix(auraMatrix)
                auraPaint.shader = shader
                auraPaint.alpha = (165 + (smoothLevel * 90).toInt()).coerceIn(130, 255)
                canvas.drawCircle(cx, cy, auraR, auraPaint)
            }
        }

        // 2. Transform and depth-project Fibonacci 3D lattice points (336 Standard vs 68 Lite)
        val activeIndices = if (isLite) liteLatticeIndices else fullLatticeIndices
        val activeCount = activeIndices.size
        val tiltX = 0.34f + 0.07f * sin(tSec * 0.7f)
        val rollZ = -0.16f + 0.04f * cos(tSec * 0.55f)
        val cosY = cos(yawRad)
        val sinY = sin(yawRad)
        val cosX = cos(tiltX)
        val sinX = sin(tiltX)
        val cosZ = cos(rollZ)
        val sinZ = sin(rollZ)
        val cameraDist = 3.2f

        val isScanning = voiceState == VoiceState.Connecting || voiceState == VoiceState.Searching
        val scanPoleY = sin(tSec * 3.0f)

        for (slot in 0 until activeCount) {
            val lIdx = activeIndices[slot]
            val pt = lattice[lIdx]
            val bandEnergy = smoothBands[pt.bandIndex]
            val scanHighlight = if (isScanning) {
                val dist = abs(pt.latitude - scanPoleY)
                max(0f, 1f - dist * 2.4f) * 0.35f
            } else {
                0f
            }

            // Inner core counter-rotates subtly against outer shell for rich parallax depth
            val xLocal: Float
            val yLocal: Float
            val zLocal: Float
            if (pt.shellLayer == 1) {
                val invCos = cos(-yawRad * 0.65f)
                val invSin = sin(-yawRad * 0.65f)
                xLocal = pt.nx * invCos - pt.nz * invSin
                yLocal = pt.ny
                zLocal = pt.nx * invSin + pt.nz * invCos
            } else {
                xLocal = pt.nx
                yLocal = pt.ny
                zLocal = pt.nz
            }

            // Y-axis spin
            val rx = xLocal * cosY - zLocal * sinY
            val rz1 = xLocal * sinY + zLocal * cosY
            val ry1 = yLocal

            // X-axis orbital tilt
            val ry2 = ry1 * cosX - rz1 * sinX
            val rz2 = ry1 * sinX + rz1 * cosX

            // Gentle Z precession
            val fx = rx * cosZ - ry2 * sinZ
            val fy = rx * sinZ + ry2 * cosZ
            val fz = rz2

            val shellScale = if (pt.shellLayer == 1) 0.56f else 0.96f
            val speechRipple = if (!isLite && (bandEnergy > 0.015f || smoothLevel > 0.02f)) {
                sin(tSec * 6.0f + pt.azimuth * 2f + pt.latitude * 4f) *
                    (0.025f + bandEnergy * 0.06f)
            } else {
                0f
            }
            val audioPush = (bandEnergy * 0.19f + scanHighlight * 0.12f) *
                (if (pt.shellLayer == 1) 0.55f else 1f)
            val radialMult = shellScale * (1f + audioPush + speechRipple)

            val wx = fx * radialMult
            val wy = fy * radialMult
            val wz = fz * radialMult

            val persp = cameraDist / (cameraDist - wz)
            projX[slot] = cx + wx * sphereR * persp
            projY[slot] = cy + wy * sphereR * persp
            projZ[slot] = wz
            projDepth[slot] = ((wz + 1.15f) / 2.30f).coerceIn(0f, 1f)
            projBandEnergy[slot] = max(bandEnergy, scanHighlight)
            projLatticeIdx[slot] = lIdx
            sortedSlots[slot] = slot
        }

        // Back-to-front painter insertion sort
        for (k in 1 until activeCount) {
            val sIdx = sortedSlots[k]
            val zKey = projZ[sIdx]
            var j = k - 1
            while (j >= 0 && projZ[sortedSlots[j]] > zKey) {
                sortedSlots[j + 1] = sortedSlots[j]
                j--
            }
            sortedSlots[j + 1] = sIdx
        }

        // Split point: draw back-hemisphere points behind core, translucent 3D core in middle, front over core
        var splitPos = 0
        while (splitPos < activeCount && projZ[sortedSlots[splitPos]] < 0f) {
            splitPos++
        }

        // 3A. Back-hemisphere 3D particles + back orbital ring segment
        if (!isLite) {
            drawTiltedEquatorialOrbit(canvas, cx, cy, sphereR, density, colors, midEnergy, isBackHalf = true)
        }
        drawParticleSlice(canvas, 0, splitPos, colors, density, sphereR, enableBloom = !isLite)

        // 3B. Sculptural 3D luminous inner glass core between back & front hemispheres
        val coreR = sphereR * (0.48f + smoothLevel * 0.08f + bassEnergy * 0.05f)
        if (isLite) {
            corePaint.shader = null
            corePaint.color = colors[min(4, colors.lastIndex)]
            corePaint.alpha = (38 + (smoothLevel * 28).toInt()).coerceIn(34, 72)
            canvas.drawCircle(cx, cy, coreR, corePaint)
        } else {
            cachedCoreShader?.let { shader ->
                coreMatrix.setScale(coreR, coreR)
                coreMatrix.postTranslate(cx, cy)
                shader.setLocalMatrix(coreMatrix)
                corePaint.shader = shader
                corePaint.alpha = 205
                canvas.drawCircle(cx, cy, coreR, corePaint)
            }
        }

        // Fine Fresnel meridian rim around core for light-mode crispness
        orbitPaint.color = withAlpha(colors[0], (34 + (smoothLevel * 45).toInt()).coerceIn(28, 92))
        orbitPaint.strokeWidth = 1.1f * density
        canvas.drawCircle(cx, cy, coreR, orbitPaint)

        // 3C. Front-hemisphere 3D particles & foreground tilted orbital highlight
        drawParticleSlice(canvas, splitPos, activeCount, colors, density, sphereR, enableBloom = !isLite)
        drawTiltedEquatorialOrbit(canvas, cx, cy, sphereR, density, colors, midEnergy, isBackHalf = false)

        // 4. Outer radial spectral equalizer halo + state scanner arcs (48 bars Standard, 24 bars Lite)
        drawRadialEqualizerCrown(
            canvas = canvas,
            cx = cx,
            cy = cy,
            baseR = eqBaseR,
            maxExtent = maxEqBarExtent,
            density = density,
            colors = colors,
            tSec = tSec,
            isScanning = isScanning,
            barStep = if (isLite) 2 else 1,
        )
    }

    private fun drawParticleSlice(
        canvas: Canvas,
        start: Int,
        end: Int,
        colors: IntArray,
        density: Float,
        sphereR: Float,
        enableBloom: Boolean,
    ) {
        val viewSizeFactor = (sphereR / (96f * density)).coerceIn(0.55f, 1.35f)
        val paletteSize = colors.size

        for (s in start until end) {
            val slot = sortedSlots[s]
            val pt = lattice[projLatticeIdx[slot]]
            val depth = projDepth[slot]
            val bandE = projBandEnergy[slot]
            val px = projX[slot]
            val py = projY[slot]

            val liteBoost = if (enableBloom) 1f else 1.25f
            val baseDotPx = (1.55f + depth * 2.15f) * density * pt.sizeBias * viewSizeFactor * liteBoost
            val radiusPx = baseDotPx * (1f + bandE * 0.62f)
            val color = colors[pt.colorSlot % paletteSize]

            val alpha = ((46f + depth * 204f) * (0.85f + bandE * 0.25f)).toInt().coerceIn(36, 255)

            if (enableBloom && depth > 0.56f && bandE > 0.22f) {
                bloomPaint.color = color
                bloomPaint.alpha = ((bandE - 0.18f) * 85f * depth).toInt().coerceIn(8, 72)
                canvas.drawCircle(px, py, radiusPx * 2.15f, bloomPaint)
            }

            dotPaint.color = color
            dotPaint.alpha = alpha
            canvas.drawCircle(px, py, radiusPx, dotPaint)
        }
    }

    private fun drawTiltedEquatorialOrbit(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        sphereR: Float,
        density: Float,
        colors: IntArray,
        midEnergy: Float,
        isBackHalf: Boolean,
    ) {
        val rx = sphereR * (1.03f + midEnergy * 0.08f)
        val ry = rx * 0.34f // Perspective foreshortening for 3D tilted plane
        equatorRect.set(cx - rx, cy - ry, cx + rx, cy + ry)

        canvas.save()
        canvas.rotate(-11f, cx, cy)
        orbitPaint.strokeWidth = 1.25f * density
        orbitPaint.color = if (isBackHalf) {
            withAlpha(colors[0], 26)
        } else {
            withAlpha(colors[min(1, colors.lastIndex)], (58 + (midEnergy * 95).toInt()).coerceIn(48, 165))
        }
        canvas.drawArc(equatorRect, if (isBackHalf) 180f else 0f, 180f, false, orbitPaint)
        canvas.restore()
    }

    private fun drawRadialEqualizerCrown(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        baseR: Float,
        maxExtent: Float,
        density: Float,
        colors: IntArray,
        tSec: Float,
        isScanning: Boolean,
        barStep: Int = 1,
    ) {
        val baseTickLen = 2.0f * density
        eqPaint.strokeWidth = (max(1.8f, baseR * 0.022f)).coerceAtMost(3.4f * density)

        val slowSpinRad = yawRad * 0.25f
        val bandCount = AudioSpectrumAnalyzer.BAND_COUNT
        val primary = colors[0]
        val accent = colors[min(1, colors.lastIndex)]
        val highlight = colors[min(4, colors.lastIndex)]

        for (i in 0 until EQ_BAR_COUNT step barStep.coerceAtLeast(1)) {
            // Bilateral symmetry across left/right semicircle for musical balance
            val halfIdx = if (i < EQ_BAR_COUNT / 2) i else EQ_BAR_COUNT - 1 - i
            val normalizedPos = halfIdx.toFloat() / ((EQ_BAR_COUNT / 2) - 1).coerceAtLeast(1)
            val exactBand = normalizedPos * (bandCount - 1)
            val b0 = exactBand.toInt().coerceIn(0, bandCount - 1)
            val b1 = min(b0 + 1, bandCount - 1)
            val frac = exactBand - b0
            val bandVal = smoothBands[b0] + (smoothBands[b1] - smoothBands[b0]) * frac

            val angleRad = slowSpinRad + (i.toFloat() / EQ_BAR_COUNT.toFloat()) * (2f * PI.toFloat()) - (PI.toFloat() * 0.5f)
            val cosA = cos(angleRad)
            val sinA = sin(angleRad)

            val ext = baseTickLen + (bandVal * bandVal * 0.35f + bandVal * 0.65f) * maxExtent
            val rIn = baseR
            val rOut = baseR + ext

            val barColor = when {
                bandVal > 0.55f -> highlight
                i % 2 == 0 -> primary
                else -> accent
            }
            eqPaint.color = barColor
            eqPaint.alpha = (55 + (bandVal * 190f).toInt()).coerceIn(50, 245)

            canvas.drawLine(
                cx + cosA * rIn,
                cy + sinA * rIn,
                cx + cosA * rOut,
                cy + sinA * rOut,
                eqPaint,
            )
        }

        if (isScanning) {
            val scanR = baseR * 1.03f
            arcRect.set(cx - scanR, cy - scanR, cx + scanR, cy + scanR)
            arcPaint.strokeWidth = 2.2f * density
            val startDeg = (tSec * 220f) % 360f
            arcPaint.color = withAlpha(accent, 185)
            canvas.drawArc(arcRect, startDeg, 62f, false, arcPaint)
            arcPaint.color = withAlpha(primary, 130)
            canvas.drawArc(arcRect, startDeg + 180f, 48f, false, arcPaint)
        }
    }

    private fun withAlpha(color: Int, alpha: Int): Int {
        return Color.argb(alpha.coerceIn(0, 255), Color.red(color), Color.green(color), Color.blue(color))
    }

    override fun onVisibilityChanged(changedView: View, visibility: Int) {
        super.onVisibilityChanged(changedView, visibility)
        if (visibility == VISIBLE && isAttachedToWindow) {
            if (!animator.isStarted) {
                lastTickMs = System.currentTimeMillis()
                animator.start()
            } else if (animator.isPaused) {
                lastTickMs = System.currentTimeMillis()
                animator.resume()
            }
        } else if (animator.isRunning) {
            animator.pause()
        }
    }

    override fun onDetachedFromWindow() {
        animator.cancel()
        super.onDetachedFromWindow()
    }
}
