package com.jinwoo.jarvispro.sensor

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import com.jinwoo.jarvispro.core.LevelMath
import com.jinwoo.jarvispro.core.TiltReading

/** 가속도 센서로 좌우·앞뒤 기울기를 읽는다. */
class LevelSensor(context: Context) {
    private val sensorManager = context.applicationContext.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
    private var listener: SensorEventListener? = null

    /** 센서가 없으면 false. */
    fun start(onReading: (TiltReading) -> Unit): Boolean {
        stop()
        val manager = sensorManager ?: return false
        val accelerometer = manager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) ?: return false
        val l = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                if (event.values.size >= 3) {
                    onReading(LevelMath.tiltFromAccelerometer(event.values[0], event.values[1], event.values[2]))
                }
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }
        listener = l
        return manager.registerListener(l, accelerometer, SensorManager.SENSOR_DELAY_UI)
    }

    fun stop() {
        listener?.let { sensorManager?.unregisterListener(it) }
        listener = null
    }
}
