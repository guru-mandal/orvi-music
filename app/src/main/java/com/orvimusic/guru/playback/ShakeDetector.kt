package com.orvimusic.guru.playback

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.SystemClock
import kotlin.math.sqrt

/**
 * Lightweight accelerometer shake detector (RetroMusic / Namida / Poweramp style).
 * Registers the sensor only while enabled to keep idle battery usage at zero.
 */
internal class ShakeDetector(
    context: Context,
    private val onShake: () -> Unit,
) : SensorEventListener {
    private val sensorManager = context.applicationContext.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
    private val accelerometer: Sensor? = sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
    private var registered = false
    private var lastTriggerMs = 0L

    fun setEnabled(enabled: Boolean) {
        if (enabled && !registered && sensorManager != null && accelerometer != null) {
            registered = sensorManager.registerListener(this, accelerometer, SensorManager.SENSOR_DELAY_UI)
        } else if (!enabled && registered) {
            sensorManager?.unregisterListener(this)
            registered = false
        }
    }

    override fun onSensorChanged(event: SensorEvent?) {
        if (event == null || event.sensor.type != Sensor.TYPE_ACCELEROMETER) return
        val x = event.values[0]
        val y = event.values[1]
        val z = event.values[2]
        val magnitude = sqrt(x * x + y * y + z * z)
        val netAccel = magnitude - SensorManager.GRAVITY_EARTH
        if (netAccel > SHAKE_THRESHOLD_MPS2) {
            val now = SystemClock.elapsedRealtime()
            if (now - lastTriggerMs >= COOLDOWN_MS) {
                lastTriggerMs = now
                onShake()
            }
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

    private companion object {
        const val SHAKE_THRESHOLD_MPS2 = 13.5f
        const val COOLDOWN_MS = 1_500L
    }
}
