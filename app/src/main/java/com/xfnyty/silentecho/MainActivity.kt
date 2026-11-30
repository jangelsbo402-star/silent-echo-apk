package com.xfnyty.silentecho

import android.app.Activity
import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import android.os.Bundle
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.widget.Button
import android.widget.TextView
import org.json.JSONObject
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.roundToInt
import kotlin.math.sqrt

class MainActivity : Activity(), SensorEventListener {

    private lateinit var sensorManager: SensorManager
    private lateinit var axiomEmitter: AxiomCortexEmitter
    private var allSensors: List<Sensor> = emptyList()
    private val activeTypes = HashSet<Int>()

    private val gravity = FloatArray(3)
    private val geomagnetic = FloatArray(3)
    private var hasGravity = false
    private var hasMag = false

    private var lockedAzimuth: Float? = null
    private var currentAzimuth = 0f
    private var currentPitch = 0f
    private var baselineMagUt = -1f
    private var currentMagUt = 45f
    private var anomalyVectorDeg = 0f
    private var currentLux = 0f
    private var sensorFlux = 0.15f
    private var pulseDecay = 0f
    private var lastSurgeMs = 0L

    private lateinit var tvZone: TextView
    private lateinit var tvGuidance: TextView
    private lateinit var tvVector: TextView
    private lateinit var tvCymatic: TextView
    private lateinit var cymaticView: CymaticLatticeView
    private lateinit var btnPulse: Button
    private lateinit var btnLock: Button

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        tvZone = findViewById(R.id.tvZone)
        tvGuidance = findViewById(R.id.tvGuidance)
        tvVector = findViewById(R.id.tvVector)
        tvCymatic = findViewById(R.id.tvCymatic)
        cymaticView = findViewById(R.id.cymaticView)
        btnPulse = findViewById(R.id.btnPulse)
        btnLock = findViewById(R.id.btnLock)

        axiomEmitter = AxiomCortexEmitter(this)

        try {
            val json = JSONObject(assets.open("xfnyty_geometry_core.json").bufferedReader().use { it.readText() })
            cymaticView.configureCore(
                json.getJSONObject("carbon_triad").optInt("triad_total", 666),
                json.getJSONObject("cymatic_step_down").optInt("harmonic_total", 888)
            )
        } catch (_: Exception) {}

        sensorManager = getSystemService(Context.SENSOR_SERVICE) as SensorManager
        allSensors = sensorManager.getSensorList(Sensor.TYPE_ALL)
        tvGuidance.text = "Dark Light & Axiom Cortex active. Sweep Wandow to emit tensors."

        btnPulse.setOnClickListener {
            baselineMagUt = currentMagUt
            pulseDecay = 1.0f
            triggerHaptic(45L)
            tvGuidance.text = "Baseline locked at ${baselineMagUt.roundToInt()} µT. Axiom Cortex synced."
        }

        btnLock.setOnClickListener {
            lockedAzimuth = if (lockedAzimuth == null) {
                btnLock.text = "UNLOCK VECTOR"
                triggerHaptic(30L)
                currentAzimuth
            } else {
                btnLock.text = "LOCK VECTOR"
                triggerHaptic(20L)
                null
            }
            updateHud()
        }
    }

    override fun onResume() {
        super.onResume()
        allSensors.forEach { sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_UI) }
    }

    override fun onPause() {
        super.onPause()
        sensorManager.unregisterListener(this)
    }

    override fun onSensorChanged(event: SensorEvent) {
        activeTypes.add(event.sensor.type)
        when (event.sensor.type) {
            Sensor.TYPE_ACCELEROMETER -> {
                System.arraycopy(event.values, 0, gravity, 0, 3); hasGravity = true
            }
            Sensor.TYPE_MAGNETIC_FIELD -> {
                System.arraycopy(event.values, 0, geomagnetic, 0, 3); hasMag = true
                val x = event.values[0]; val y = event.values[1]; val z = event.values[2]
                currentMagUt = sqrt(x * x + y * y + z * z)
                if (baselineMagUt < 0f) baselineMagUt = currentMagUt
                anomalyVectorDeg = ((Math.toDegrees(atan2(y.toDouble(), x.toDouble())) + 360.0) % 360.0).toFloat()
            }
            Sensor.TYPE_LIGHT -> currentLux = event.values[0]
            else -> {
                val mag = sqrt(event.values.fold(0f) { acc, v -> acc + v * v })
                sensorFlux = (sensorFlux * 0.85f) + ((mag / 50f).coerceIn(0.05f, 1.0f) * 0.15f)
            }
        }

        if (hasGravity && hasMag) {
            val r = FloatArray(9); val i = FloatArray(9)
            if (SensorManager.getRotationMatrix(r, i, gravity, geomagnetic)) {
                val o = FloatArray(3); SensorManager.getOrientation(r, o)
                currentAzimuth = ((Math.toDegrees(o[0].toDouble()) + 360.0) % 360.0).toFloat()
                currentPitch = Math.toDegrees(o[1].toDouble()).toFloat()
            }
        }

        val deltaUt = if (baselineMagUt >= 0f) abs(currentMagUt - baselineMagUt) else 0f
        val now = System.currentTimeMillis()
        if (deltaUt > 22f && now - lastSurgeMs > 1200L) {
            lastSurgeMs = now
            triggerHaptic(35L)
        }

        axiomEmitter.ingestAndEmit(
            azimuthDeg = currentAzimuth,
            pitchDeg = currentPitch,
            magUt = currentMagUt,
            baselineUt = baselineMagUt,
            deltaUt = deltaUt,
            anomalyDeg = anomalyVectorDeg,
            lux = currentLux,
            sensorFlux = sensorFlux,
            activeSensors = activeTypes.size,
            totalSensors = allSensors.size,
            lockedAzimuth = lockedAzimuth
        )

        if (pulseDecay > 0f) pulseDecay = (pulseDecay - 0.04f).coerceAtLeast(0f)
        updateHud(deltaUt)
        cymaticView.updateRadar(
            currentAzimuth, sensorFlux, pulseDecay,
            currentMagUt, deltaUt, anomalyVectorDeg,
            activeTypes.size, allSensors.size,
            axiomEmitter.packetCount, axiomEmitter.lastStateTag
        )
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}

    private fun updateHud(deltaUt: Float = 0f) {
        tvZone.text = "DARK LIGHT // ${currentMagUt.roundToInt()} µT (Δ${deltaUt.roundToInt()})"
        val deg = currentAzimuth.roundToInt()
        val card = when (deg) {
            in 338..360, in 0..22 -> "North"; in 23..67 -> "NE"; in 68..112 -> "East"
            in 113..157 -> "SE"; in 158..202 -> "South"; in 203..247 -> "SW"
            in 248..292 -> "West"; else -> "NW"
        }
        val anchor = lockedAzimuth
        tvVector.text = if (anchor == null) {
            "◀ LEFT  |  ▲ AHEAD $deg° ($card)  |  RIGHT ▶"
        } else {
            val d = ((currentAzimuth - anchor + 540f) % 360f) - 180f
            val dir = when { d < -5f -> "◀ LEFT ${abs(d).roundToInt()}°"; d > 5f -> "RIGHT ${d.roundToInt()}° ▶"; else -> "▲ ALIGNED" }
            "$dir  |  $deg° ($card)  |  LOCK ${anchor.roundToInt()}°"
        }
        val p = currentPitch.roundToInt()
        val tilt = when { abs(p) <= 5 -> "LEVEL ($p°)"; p < -5 -> "UP (${abs(p)}°)"; else -> "DOWN ($p°)" }
        tvCymatic.text = "7.83 Hz | Light: ${currentLux.roundToInt()} lx | Tilt: $tilt"
    }

    private fun triggerHaptic(ms: Long) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                (getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager).defaultVibrator
                    .vibrate(VibrationEffect.createOneShot(ms, VibrationEffect.DEFAULT_AMPLITUDE))
            } else {
                @Suppress("DEPRECATION")
                val v = getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) v.vibrate(VibrationEffect.createOneShot(ms, VibrationEffect.DEFAULT_AMPLITUDE))
                else @Suppress("DEPRECATION") v.vibrate(ms)
            }
        } catch (_: Exception) {}
    }
}
