package com.seif.cam.camera

import android.content.Context
import android.graphics.Bitmap
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import kotlin.math.abs
import kotlin.math.atan2

object HistogramAnalyzer {

    fun compute(bitmap: Bitmap, bins: Int = 32): Pair<FloatArray, Float> {
        val w = bitmap.width
        val h = bitmap.height
        val total = w * h
        if (total <= 0) return FloatArray(bins) to 0f

        val pixels = IntArray(total)
        bitmap.getPixels(pixels, 0, w, 0, 0, w, h)

        val counts = IntArray(bins)
        var overexposed = 0
        for (p in pixels) {
            val r = (p shr 16) and 0xFF
            val g = (p shr 8) and 0xFF
            val b = p and 0xFF
            val luma = (0.299f * r + 0.587f * g + 0.114f * b).toInt().coerceIn(0, 255)
            val idx = ((luma * bins) / 256).coerceIn(0, bins - 1)
            counts[idx]++
            if (luma >= 248) overexposed++
        }

        val maxCount = (counts.maxOrNull() ?: 1).coerceAtLeast(1)
        val normalized = FloatArray(bins) { i -> counts[i].toFloat() / maxCount.toFloat() }
        val overPct = overexposed.toFloat() / total.toFloat()
        return normalized to overPct
    }
}

class HorizonLevelMonitor(
    context: Context,
    private val onRollChanged: (degrees: Float, isLevel: Boolean) -> Unit
) : SensorEventListener {

    private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val gravitySensor: Sensor? =
        sensorManager.getDefaultSensor(Sensor.TYPE_GRAVITY)
            ?: sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)

    private var smoothedRoll = 0f
    private var active = false

    fun start() {
        if (active || gravitySensor == null) return
        sensorManager.registerListener(this, gravitySensor, SensorManager.SENSOR_DELAY_UI)
        active = true
    }

    fun stop() {
        if (!active) return
        sensorManager.unregisterListener(this)
        active = false
    }

    override fun onSensorChanged(event: SensorEvent) {
        val x = event.values[0]
        val y = event.values[1]
        // Portrait orientation: vertical gravity is mostly on +Y
        val rawDeg = Math.toDegrees(atan2(-x.toDouble(), y.toDouble())).toFloat()
        // Ignore near-flat (phone resting on table)
        if (abs(x) < 0.8f && abs(y) < 0.8f) return
        smoothedRoll = smoothedRoll * 0.82f + rawDeg * 0.18f
        val isLevel = abs(smoothedRoll) <= 1.2f
        onRollChanged(smoothedRoll, isLevel)
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
}
