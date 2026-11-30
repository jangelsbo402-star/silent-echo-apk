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
import kotlin.math.roundToInt
import kotlin.math.sin

class CymaticLatticeView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private var azimuthDeg = 0f
    private var resonanceFlux = 0.15f
    private var pulseWave = 0f
    private var magUt = 45f
    private var magDelta = 0f
    private var anomalyDeg = 0f
    private var activeSensors = 0
    private var totalSensors = 42
    private var triadTotal = 666
    private var harmonicTotal = 888
    private var axiomPackets = 0L
    private var axiomState = "HARMONIC_LOCK"

    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#0B0F17") }
    private val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#1E293B"); strokeWidth = 1.5f; style = Paint.Style.STROKE
    }
    private val bisectPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#334155"); strokeWidth = 2.5f; style = Paint.Style.STROKE
    }
    private val arcPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#38BDF8"); strokeWidth = 3.5f; style = Paint.Style.STROKE
    }
    private val triadPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#34D399"); strokeWidth = 2.5f; style = Paint.Style.STROKE
    }
    private val hexPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#A7F3D0"); strokeWidth = 3.5f; style = Paint.Style.STROKE
    }
    private val anomalyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#F59E0B"); style = Paint.Style.FILL
    }
    private val anomalyRingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#EF4444"); strokeWidth = 3f; style = Paint.Style.STROKE
    }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#7DD3FC"); textSize = 25f; isFakeBoldText = true
    }
    private val axiomPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#C084FC"); textSize = 22f; isFakeBoldText = true
    }

    private val arcRect = RectF()
    private val hexPath = Path()

    fun configureCore(triad: Int, harmonic: Int) {
        triadTotal = triad; harmonicTotal = harmonic; invalidate()
    }

    fun updateRadar(
        azimuth: Float, flux: Float, pulse: Float,
        uT: Float, delta: Float, vectorDeg: Float,
        active: Int, total: Int,
        packets: Long, state: String
    ) {
        azimuthDeg = azimuth
        resonanceFlux = flux.coerceIn(0.05f, 1.0f)
        pulseWave = pulse.coerceIn(0f, 1f)
        magUt = uT
        magDelta = delta
        anomalyDeg = vectorDeg
        activeSensors = active
        totalSensors = if (total > 0) total else 42
        axiomPackets = packets
        axiomState = state
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat(); val h = height.toFloat()
        if (w <= 0f || h <= 0f) return
        canvas.drawRect(0f, 0f, w, h, bgPaint)

        val cx = w * 0.5f; val cy = h * 0.5f
        val size = min(w, h) * 0.84f; val half = size * 0.5f
        val left = cx - half; val top = cy - half; val right = cx + half; val bottom = cy + half
        canvas.drawRect(left, top, right, bottom, bisectPaint)

        val step = size / 10f
        for (i in 1 until 10) {
            val p = if (i == 5) bisectPaint else gridPaint
            canvas.drawLine(left + step * i, top, left + step * i, bottom, p)
            canvas.drawLine(left, top + step * i, right, top + step * i, p)
        }

        val outerR = half * 0.90f
        arcRect.set(cx - outerR, cy - outerR, cx + outerR, cy + outerR)
        for (i in 0 until 12) {
            arcPaint.alpha = (150 + (105 * resonanceFlux)).toInt().coerceIn(80, 255)
            canvas.drawArc(arcRect, (i * 30f) + azimuthDeg, 24f, false, arcPaint)
        }

        val deltaBoost = (magDelta / 60f).coerceIn(0f, 0.35f)
        val orbit = outerR * (0.28f + deltaBoost)
        val circleR = outerR * 0.45f
        for (k in 0 until 3) {
            val rad = Math.toRadians((k * 120.0) - 90.0 - (azimuthDeg * 0.5))
            canvas.drawCircle(cx + (orbit * cos(rad)).toFloat(), cy + (orbit * sin(rad)).toFloat(), circleR, triadPaint)
        }

        val hexR = outerR * (0.46f + 0.12f * pulseWave + deltaBoost * 0.5f)
        hexPath.reset()
        for (v in 0 until 6) {
            val rad = Math.toRadians((v * 60.0) + (azimuthDeg * 0.25))
            val hx = cx + (hexR * cos(rad)).toFloat(); val hy = cy + (hexR * sin(rad)).toFloat()
            if (v == 0) hexPath.moveTo(hx, hy) else hexPath.lineTo(hx, hy)
        }
        hexPath.close()
        canvas.drawPath(hexPath, hexPaint)

        val anomRad = Math.toRadians((anomalyDeg - 90f).toDouble())
        val anomDist = outerR * (0.25f + (magDelta / 80f).coerceIn(0.05f, 0.62f))
        val ax = cx + (anomDist * cos(anomRad)).toFloat()
        val ay = cy + (anomDist * sin(anomRad)).toFloat()
        val nodeR = 10f + (magDelta / 4f).coerceIn(0f, 18f)
        canvas.drawCircle(ax, ay, nodeR, anomalyPaint)
        if (magDelta > 15f) canvas.drawCircle(ax, ay, nodeR + 8f, anomalyRingPaint)

        canvas.drawText("DARK LIGHT // 5000 LATTICE (12→6)", 24f, 38f, textPaint)
        canvas.drawText("AXIOM CORTEX // 7.83 Hz | PKT #$axiomPackets [$axiomState]", 24f, 68f, axiomPaint)
        canvas.drawText(
            "MAG: ${magUt.roundToInt()} µT (Δ${magDelta.roundToInt()}) | SENSORS: $activeSensors/$totalSensors",
            24f, h - 22f, textPaint
        )
    }
}
