/*
 * Tilt steering: reads gravity from the phone's sensors, and works out how far it leans to one side.
 */
package io.github.lionblaze55.tetherburn

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.view.Surface
import android.view.WindowManager
import io.github.lionblaze55.tetherburn.core.input.Hands
import kotlin.math.atan2
import kotlin.math.hypot

/** Tells [hands] how the phone leans, between [start] and [stop]. */
class Tilt(private val ctx: Context, private val hands: Hands) : SensorEventListener {
    private val sensors = ctx.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val sensor: Sensor? = sensors.getDefaultSensor(Sensor.TYPE_GRAVITY) ?: sensors.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)

    fun start() { if (sensor != null) sensors.registerListener(this, sensor, SensorManager.SENSOR_DELAY_GAME) }
    fun stop() = sensors.unregisterListener(this)

    override fun onSensorChanged(e: SensorEvent) {
        @Suppress("DEPRECATION") val turned = (ctx.getSystemService(Context.WINDOW_SERVICE) as WindowManager).defaultDisplay.rotation
        val x = e.values[0].toDouble(); val y = e.values[1].toDouble(); val z = e.values[2].toDouble()
        // gravity along the screen's own bottom edge, whichever way round the phone is held
        val along = when (turned) { Surface.ROTATION_90 -> y; Surface.ROTATION_270 -> -y; Surface.ROTATION_180 -> x; else -> -x }
        hands.lean = Hands.lean(Math.toDegrees(atan2(along, hypot(if (turned % 2 == 1) x else y, z)))); hands.leanAt = System.nanoTime()
    }
    override fun onAccuracyChanged(s: Sensor?, a: Int) {}
}
