package com.jinwoo.jarvispro.core

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.sqrt

/** 수평계 각도(도). roll=좌우 기울기, pitch=앞뒤 기울기(세워 든 기준). */
data class TiltReading(
    val rollDeg: Float,
    val pitchDeg: Float,
)

/** 수평계 순수 계산 (JVM 단위 테스트 대상). */
object LevelMath {
    const val LEVEL_TOLERANCE_DEG = 2.0f

    /**
     * 가속도 센서(m/s², 중력 포함)에서 기울기를 구한다.
     * - roll: 화면을 세워 들었을 때(ay≈9.81) 좌우 기울기. 수평이면 0°.
     * - pitch: 세워 든 상태에서 앞뒤로 기울면 0°가 아니게 된다.
     */
    fun tiltFromAccelerometer(ax: Float, ay: Float, az: Float): TiltReading {
        val roll = Math.toDegrees(atan2(ax.toDouble(), sqrt((ay * ay + az * az).toDouble()))).toFloat()
        val pitch = Math.toDegrees(atan2(az.toDouble(), ay.toDouble())).toFloat()
        return TiltReading(roll, pitch)
    }

    fun applyZero(reading: TiltReading, zeroRoll: Float, zeroPitch: Float): TiltReading =
        TiltReading(reading.rollDeg - zeroRoll, reading.pitchDeg - zeroPitch)

    fun isLevel(reading: TiltReading, toleranceDeg: Float = LEVEL_TOLERANCE_DEG): Boolean =
        abs(reading.rollDeg) <= toleranceDeg && abs(reading.pitchDeg) <= toleranceDeg

    /** "+1.2°" / "-0.4°" / "0.0°" */
    fun formatAngle(deg: Float, decimals: Int = 1): String {
        val rounded = Math.round(deg * 10.0) / 10.0
        val value = if (abs(rounded) < 0.05) 0.0 else rounded
        val text = "%.${decimals}f".format(value)
        return if (value > 0) "+$text°" else "$text°"
    }
}
