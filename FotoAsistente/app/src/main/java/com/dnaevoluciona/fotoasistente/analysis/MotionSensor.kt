package com.dnaevoluciona.fotoasistente.analysis

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import com.dnaevoluciona.fotoasistente.model.DeviceMotion
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.sqrt

/**
 * Inclinación (nivel) y estabilidad a partir del acelerómetro y el giroscopio.
 * Más fiable y barato que detectar el horizonte en la imagen.
 * La app está bloqueada en vertical, así que el eje Y del dispositivo apunta "arriba".
 */
class MotionSensor(context: Context) : SensorEventListener {

    private val manager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val accelerometer = manager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
    private val gyroscope = manager.getDefaultSensor(Sensor.TYPE_GYROSCOPE)

    private val _state = MutableStateFlow(DeviceMotion())
    val state: StateFlow<DeviceMotion> = _state

    private var ax = 0f
    private var ay = 0f
    private var az = 0f
    private var gyroRate = 0f
    private var haveAccel = false

    fun start() {
        accelerometer?.let { manager.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME) }
        gyroscope?.let { manager.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME) }
    }

    fun stop() {
        manager.unregisterListener(this)
    }

    override fun onSensorChanged(event: SensorEvent) {
        when (event.sensor.type) {
            Sensor.TYPE_ACCELEROMETER -> {
                val a = if (haveAccel) 0.15f else 1f   // filtro pasa-bajas
                ax += a * (event.values[0] - ax)
                ay += a * (event.values[1] - ay)
                az += a * (event.values[2] - az)
                haveAccel = true
                publish()
            }
            Sensor.TYPE_GYROSCOPE -> {
                val x = event.values[0]
                val y = event.values[1]
                val z = event.values[2]
                val m = sqrt(x * x + y * y + z * z)
                gyroRate = gyroRate * 0.8f + m * 0.2f
            }
        }
    }

    private fun publish() {
        // Teléfono casi plano (apuntando al suelo/cielo): el roll no es fiable.
        val upright = abs(az) < FLAT_LIMIT && ay > 0f
        val roll = Math.toDegrees(atan2(ax.toDouble(), ay.toDouble())).toFloat()
        val pitch = Math.toDegrees(atan2(az.toDouble(), sqrt((ax * ax + ay * ay).toDouble()))).toFloat()
        _state.value = DeviceMotion(
            rollDeg = roll,
            pitchDeg = pitch,
            gyroRate = gyroRate,
            valid = haveAccel && upright
        )
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

    private companion object {
        const val FLAT_LIMIT = 8.0f // m/s²
    }
}
