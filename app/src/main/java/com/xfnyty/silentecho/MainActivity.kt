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
import kotlin.math.roundToInt
import kotlin.math.sqrt

class MainActivity : Activity(), SensorEventListener {

    private lateinit var sensorManager: SensorManager
    private var allSensors: List<Sensor> = emptyList()
    private val activeSensorTypes = HashSet<Int>()

    private val gravity = FloatArray(3)
    private val geomagnetic = FloatArray(3)
    private var hasGravity = false
    private var hasMag = false

    private var lockedAzimuth: Float? = null
    private var currentAzimuth = 0f
    private var currentPitch = 0f
    private var sensorFlux = 0.15f
    private var pulseDecay = 0f
    private var pulseCount = 0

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

        loadGeometryCore()

        sensorManager = getSystemService(Context.SENSOR_SERVICE) as SensorManager
        allSensors = sensorManager.getSensorList(Sensor.TYPE_ALL)
        tvZone.text = "ZONE: 5000 LATTICE (${allSensors.size} SENSORS)"

        btnPulse.setOnClickListener {
            pulseCount += 1
            pulseDecay = 1.0f
            triggerHaptic(45L)
            tvCymatic.text = "Cymatic Node: Pulse #$pulseCount @ 7.83 Hz - Tilt: ${tiltLabel(currentPitch)}"
            cymaticView.updateTelemetry(currentAzimuth, sensorFlux, pulseDecay, activeSensorTypes.size, allSensors.size)
        }

        btnLock.setOnClickListener {
            if (lockedAzimuth == null) {
                lockedAzimuth = currentAzimuth
                btnLock.text = "UNLOCK VECTOR"
                tvGuidance.text = "Vector locked at ${currentAzimuth.roundToInt()}°. Left/Right delta active."
                triggerHaptic(30L)
            } else {
                lockedAzimuth = null
                btnLock.text = "LOCK VECTOR"
                tvGuidance.text = "Rotate Wandow to resonate 12→6 cymatic field."
                triggerHaptic(20L)
            }
            updateVectorDisplay()
        }
    }

    private fun loadGeometryCore() {
        try {
            val raw = assets.open("xfnyty_geometry_core.json").bufferedReader().use { it.readText() }
            val json = JSONObject(raw)
            val triad = json.getJSONObject("carbon_triad").optInt("triad_total", 666)
            val harmonic = json.getJSONObject("cymatic_step_down").optInt("harmonic_total", 888)
            cymaticView.configureCore(triad, harmonic)
        } catch (_: Exception) {
            cymaticView.configureCore(666, 888)
        }
    }

    override fun onResume() {
        super.onResume()
        for (sensor in allSensors) {
            sensorManager.registerListener(this, sensor, SensorManager.SENSOR_DELAY_UI)
        }
    }

    override fun onPause() {
        super.onPause()
        sensorManager.unregisterListener(this)
    }

    override fun onSensorChanged(event: SensorEvent) {
        activeSensorTypes.add(event.sensor.type)

        when (event.sensor.type) {
            Sensor.TYPE_ACCELEROMETER -> {
                System.arraycopy(event.values, 0, gravity, 0, 3)
                hasGravity = true
            }
            Sensor.TYPE_MAGNETIC_FIELD -> {
                System.arraycopy(event.values, 0, geomagnetic, 0, 3)
                hasMag = true
            }
            else -> {
                val mag = sqrt(
                    event.values.fold(0f) { acc, v -> acc + v * v }
                )
                val normalized = (mag / 50f).coerceIn(0.05f, 1.0f)
                sensorFlux = (sensorFlux * 0.85f) + (normalized * 0.15f)
            }
        }

        if (hasGravity && hasMag) {
            val r = FloatArray(9)
            val i = FloatArray(9)
            if (SensorManager.getRotationMatrix(r, i, gravity, geomagnetic)) {
                val orientation = FloatArray(3)
                SensorManager.getOrientation(r, orientation)
                val azDeg = ((Math.toDegrees(orientation[0].toDouble()) + 360.0) % 360.0).toFloat()
                val pitchDeg = Math.toDegrees(orientation[1].toDouble()).toFloat()
                currentAzimuth = azDeg
                currentPitch = pitchDeg
                updateVectorDisplay()
                tvCymatic.text = "Cymatic Node: Pulse #$pulseCount @ 7.83 Hz - Tilt: ${tiltLabel(currentPitch)}"
            }
        }

        if (pulseDecay > 0f) {
            pulseDecay = (pulseDecay - 0.04f).coerceAtLeast(0f)
        }

        cymaticView.updateTelemetry(
            currentAzimuth,
            sensorFlux,
            pulseDecay,
            activeSensorTypes.size,
            allSensors.size
        )
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}

    private fun updateVectorDisplay() {
        val deg = currentAzimuth.roundToInt()
        val cardinal = when (deg) {
            in 338..360, in 0..22 -> "North"
            in 23..67 -> "NE"
            in 68..112 -> "East"
            in 113..157 -> "SE"
            in 158..202 -> "South"
            in 203..247 -> "SW"
            in 248..292 -> "West"
            else -> "NW"
        }
        val anchor = lockedAzimuth
        if (anchor == null) {
            tvVector.text = "◀ LEFT  |  ▲ AHEAD $deg° ($cardinal)  |  RIGHT ▶"
        } else {
            var delta = ((currentAzimuth - anchor + 540f) % 360f) - 180f
            val dir = when {
                delta < -5f -> "◀ LEFT ${abs(delta).roundToInt()}°"
                delta > 5f -> "RIGHT ${delta.roundToInt()}° ▶"
                else -> "▲ ALIGNED"
            }
            tvVector.text = "$dir  |  $deg° ($cardinal)  |  LOCK ${anchor.roundToInt()}°"
        }
    }

    private fun tiltLabel(pitch: Float): String {
        val p = pitch.roundToInt()
        return when {
            abs(p) <= 5 -> "LEVEL ($p°)"
            p < -5 -> "UP (${abs(p)}°)"
            else -> "DOWN ($p°)"
        }
    }

    private fun triggerHaptic(ms: Long) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vm = getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager
                vm.defaultVibrator.vibrate(VibrationEffect.createOneShot(ms, VibrationEffect.DEFAULT_AMPLITUDE))
            } else {
                @Suppress("DEPRECATION")
                val v = getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    v.vibrate(VibrationEffect.createOneShot(ms, VibrationEffect.DEFAULT_AMPLITUDE))
                } else {
                    @Suppress("DEPRECATION")
                    v.vibrate(ms)
                }
            }
        } catch (_: Exception) {}
    }
}
