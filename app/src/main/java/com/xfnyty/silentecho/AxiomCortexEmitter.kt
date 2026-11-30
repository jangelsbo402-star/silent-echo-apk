package com.xfnyty.silentecho

import android.content.Context
import android.content.Intent
import android.util.Log
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

class AxiomCortexEmitter(private val context: Context) {

    companion object {
        const val ACTION_TELEMETRY = "com.xfnyty.AXIOM_CORTEX_TELEMETRY"
        private const val TAG = "AXIOM_CORTEX"
        private const val BASELINE_HZ_INTERVAL_MS = 128L
    }

    var packetCount: Long = 0L
        private set
    var lastEmitMs: Long = 0L
        private set
    var lastStateTag: String = "HARMONIC_LOCK"
        private set

    private var lastEmittedAzimuth: Float = -999f
    private var lastEmittedDeltaUt: Float = 0f

    fun ingestAndEmit(
        azimuthDeg: Float,
        pitchDeg: Float,
        magUt: Float,
        baselineUt: Float,
        deltaUt: Float,
        anomalyDeg: Float,
        lux: Float,
        sensorFlux: Float,
        activeSensors: Int,
        totalSensors: Int,
        lockedAzimuth: Float?
    ): Boolean {
        val now = System.currentTimeMillis()
        val elapsed = now - lastEmitMs
        val headingShift = if (lastEmittedAzimuth < 0f) 999f else abs(azimuthDeg - lastEmittedAzimuth)
        val magShift = abs(deltaUt - lastEmittedDeltaUt)
        val isSurge = deltaUt > 15f

        if (elapsed < BASELINE_HZ_INTERVAL_MS && !isSurge && headingShift < 5f && magShift < 4f) {
            return false
        }

        lastEmitMs = now
        lastEmittedAzimuth = azimuthDeg
        lastEmittedDeltaUt = deltaUt
        packetCount++

        lastStateTag = when {
            deltaUt > 22f -> "ANOMALY_SURGE"
            deltaUt > 12f -> "FIELD_GRADIENT"
            else -> "HARMONIC_LOCK"
        }

        val headingRad = Math.toRadians(azimuthDeg.toDouble())
        val anomRad = Math.toRadians(anomalyDeg.toDouble())
        val normMag = (magUt / 100f).coerceIn(0f, 2f)
        val normDelta = (deltaUt / 50f).coerceIn(0f, 2f)
        val normLux = (lux / 500f).coerceIn(0f, 1f)

        val tensor = JSONArray().apply {
            put(((cos(headingRad) * 1000).roundToInt()) / 1000.0)
            put(((sin(headingRad) * 1000).roundToInt()) / 1000.0)
            put(((pitchDeg / 90f * 1000).roundToInt()) / 1000.0)
            put(((normMag * 1000).roundToInt()) / 1000.0)
            put(((normDelta * 1000).roundToInt()) / 1000.0)
            put(((cos(anomRad) * 1000).roundToInt()) / 1000.0)
            put(((sin(anomRad) * 1000).roundToInt()) / 1000.0)
            put(((normLux * 1000).roundToInt()) / 1000.0)
        }

        val packet = JSONObject().apply {
            put("protocol", "axiom_cortex_frame_v1")
            put("architecture", "Xfinity O-S // Trinity-Axiom")
            put("packet_id", packetCount)
            put("timestamp_ms", now)
            put("anchor_hz", 7.83)
            put("lattice_units", 5000)
            put("state", lastStateTag)
            put("tensor", tensor)
            put("affordance", JSONObject().apply {
                put("azimuth_deg", azimuthDeg.roundToInt())
                put("locked_deg", lockedAzimuth?.roundToInt() ?: JSONObject.NULL)
                put("mag_ut", ((magUt * 10).roundToInt()) / 10.0)
                put("baseline_ut", ((baselineUt * 10).roundToInt()) / 10.0)
                put("delta_ut", ((deltaUt * 10).roundToInt()) / 10.0)
                put("anomaly_bearing_deg", anomalyDeg.roundToInt())
                put("luminance_lx", lux.roundToInt())
                put("sensor_flux", ((sensorFlux * 100).roundToInt()) / 100.0)
                put("active_sensors", activeSensors)
                put("total_sensors", totalSensors)
            })
        }

        val payload = packet.toString()

        try {
            val intent = Intent(ACTION_TELEMETRY).apply {
                setPackage(context.packageName)
                putExtra("telemetry_json", payload)
                putExtra("packet_id", packetCount)
                putExtra("state", lastStateTag)
            }
            context.sendBroadcast(intent)
        } catch (_: Exception) {}

        if (packetCount % 8L == 1L) {
            try {
                val dir = context.getExternalFilesDir(null)
                if (dir != null) {
                    File(dir, "axiom_cortex_live.json").writeText(payload)
                }
            } catch (_: Exception) {}
        }

        if (isSurge || packetCount % 16L == 1L) {
            Log.i(TAG, payload)
        }

        return true
    }
}
