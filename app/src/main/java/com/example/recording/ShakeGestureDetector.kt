package com.example.recording

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import kotlin.math.sqrt

/**
 * Lightweight accelerometer shake gesture detector with cooldown debounce
 * so accidental micro-movements during BGMI recoil control never trigger false starts.
 */
class ShakeGestureDetector(
    context: Context,
    private val onShake: () -> Unit,
) : SensorEventListener {

    private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
    private val accelerometer: Sensor? = sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)

    private var sensitivity: Float = 1.0f // 0.6 (hard) .. 1.6 (light)
    private var lastShakeTimeMs = 0L
    private var hitCount = 0
    private var lastHitMs = 0L
    private var isRegistered = false

    fun setSensitivity(value: Float) {
        sensitivity = value.coerceIn(0.6f, 1.6f)
    }

    fun start() {
        if (isRegistered || accelerometer == null) return
        sensorManager?.registerListener(this, accelerometer, SensorManager.SENSOR_DELAY_UI)
        isRegistered = true
    }

    fun stop() {
        if (!isRegistered) return
        sensorManager?.unregisterListener(this)
        isRegistered = false
        hitCount = 0
    }

    override fun onSensorChanged(event: SensorEvent?) {
        if (event == null) return
        val gX = event.values[0] / SensorManager.GRAVITY_EARTH
        val gY = event.values[1] / SensorManager.GRAVITY_EARTH
        val gZ = event.values[2] / SensorManager.GRAVITY_EARTH
        val gForce = sqrt(gX * gX + gY * gY + gZ * gZ)

        // Higher sensitivity => lower G threshold
        val threshold = (2.8f - (sensitivity - 0.6f) * 0.9f).coerceIn(1.7f, 2.9f)
        val now = System.currentTimeMillis()

        if (gForce > threshold) {
            if (now - lastShakeTimeMs < 2000L) return
            if (now - lastHitMs > 700L) hitCount = 0
            hitCount++
            lastHitMs = now
            if (hitCount >= 2) {
                hitCount = 0
                lastShakeTimeMs = now
                onShake()
            }
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
}
