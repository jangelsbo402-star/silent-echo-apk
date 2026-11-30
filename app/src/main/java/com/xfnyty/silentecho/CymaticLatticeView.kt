package com.xfnyty.silentecho

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.util.AttributeSet
import android.view.View
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

class CymaticLatticeView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private var azimuthDeg: Float = 0f
    private var resonanceFlux: Float = 0.15f
    private var pulseWave: Float = 0f
    private var activeSensors: Int = 0
    private var totalSensors: Int = 52
    private var triadTotal: Int = 666
    private var harmonicTotal: Int = 888

    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#0B0F17")
        style = Paint.Style.FILL
    }

    private val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#1E293B")
        strokeWidth = 1.5f
        style = Paint.Style.STROKE
    }

    private val bisectPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#334155")
        strokeWidth = 2.5f
        style = Paint.Style.STROKE
    }

    private val arcPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#38BDF8")
        strokeWidth = 3.5f
        style = Paint.Style.STROKE
    }

    private val triadPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#34D399")
        strokeWidth = 2.5f
        style = Paint.Style.STROKE
    }

    private val vesicaGlowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#22D3EE")
        strokeWidth = 3f
        style = Paint.Style.STROKE
    }

    private val hexPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#A7F3D0")
        strokeWidth = 3.5f
        style = Paint.Style.STROKE
    }

    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#7DD3FC")
        textSize = 26f
        isFakeBoldText = true
    }

    private val arcRect = RectF()
    private val hexPath = Path()

    fun configureCore(triad: Int, harmonic: Int) {
        triadTotal = triad
        harmonicTotal = harmonic
        invalidate()
    }

    fun updateTelemetry(azimuth: Float, flux: Float, pulse: Float, active: Int, total: Int) {
        azimuthDeg = azimuth
        resonanceFlux = flux.coerceIn(0.05f, 1.0f)
        pulseWave = pulse.coerceIn(0f, 1f)
        activeSensors = active
        totalSensors = if (total > 0) total else 52
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        canvas.drawRect(0f, 0f, w, h, bgPaint)

        val cx = w * 0.5f
        val cy = h * 0.5f
        val latticeSize = min(w, h) * 0.84f
        val half = latticeSize * 0.5f

        // 1. 5,000-Unit Square Lattice (70.7 x 70.7) with 100 & 50 bisections
        val left = cx - half
        val top = cy - half
        val right = cx + half
        val bottom = cy + half
        canvas.drawRect(left, top, right, bottom, bisectPaint)

        val step = latticeSize / 10f
        for (i in 1 until 10) {
            val posOffset = step * i
            val p = if (i == 5) bisectPaint else gridPaint
            canvas.drawLine(left + posOffset, top, left + posOffset, bottom, p)
            canvas.drawLine(left, top + posOffset, right, top + posOffset, p)
        }

        // 2. 12-Arc Celestial Ring (12 x 74 = 888)
        val outerRadius = half * 0.90f
        arcRect.set(cx - outerRadius, cy - outerRadius, cx + outerRadius, cy + outerRadius)
        val sweep = 24f
        for (i in 0 until 12) {
            val startAngle = (i * 30f) + azimuthDeg
            arcPaint.alpha = (150 + (105 * resonanceFlux)).toInt().coerceIn(80, 255)
            canvas.drawArc(arcRect, startAngle, sweep, false, arcPaint)
        }

        // 3. Carbon Triad (3 x 222 = 666) & Dual Vesica Piscis (122.4)
        val triadOrbit = outerRadius * (0.30f + 0.06f * resonanceFlux)
        val circleRadius = outerRadius * 0.46f
        triadPaint.alpha = (140 + (115 * resonanceFlux)).toInt().coerceIn(90, 255)
        for (k in 0 until 3) {
            val angleRad = Math.toRadians((k * 120.0) - 90.0 - (azimuthDeg * 0.5))
            val tx = cx + (triadOrbit * cos(angleRad)).toFloat()
            val ty = cy + (triadOrbit * sin(angleRad)).toFloat()
            canvas.drawCircle(tx, ty, circleRadius, triadPaint)
        }

        // Vesica Core Resonance Ring (122.4 Harmonic)
        val vesicaRadius = outerRadius * (0.24f + 0.14f * pulseWave + 0.08f * resonanceFlux)
        vesicaGlowPaint.alpha = (160 + (95 * pulseWave)).toInt().coerceIn(100, 255)
        canvas.drawCircle(cx, cy, vesicaRadius, vesicaGlowPaint)

        // 4. 6-Fold Hexagonal Cymatic Step-Down
        val hexRadius = outerRadius * (0.48f + 0.10f * resonanceFlux + 0.08f * pulseWave)
        hexPath.reset()
        for (v in 0 until 6) {
            val rad = Math.toRadians((v * 60.0) + (azimuthDeg * 0.25))
            val hx = cx + (hexRadius * cos(rad)).toFloat()
            val hy = cy + (hexRadius * sin(rad)).toFloat()
            if (v == 0) hexPath.moveTo(hx, hy) else hexPath.lineTo(hx, hy)
        }
        hexPath.close()
        canvas.drawPath(hexPath, hexPaint)

        // 5. On-Canvas Geometric & Sensor Readout
        canvas.drawText(
            "LATTICE: 5000 (70.7²) | 12→6 STEP-DOWN",
            24f,
            38f,
            textPaint
        )
        canvas.drawText(
            "TRIAD: $triadTotal | ARC: $harmonicTotal | SENSORS: $activeSensors/$totalSensors",
            24f,
            h - 22f,
            textPaint
        )
    }
}
