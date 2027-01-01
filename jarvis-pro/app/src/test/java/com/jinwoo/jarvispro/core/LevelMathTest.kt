package com.jinwoo.jarvispro.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LevelMathTest {

    @Test
    fun uprightDeviceIsLevel() {
        val reading = LevelMath.tiltFromAccelerometer(0f, 9.81f, 0f)
        assertEquals(0f, reading.rollDeg, 0.01f)
        assertEquals(0f, reading.pitchDeg, 0.01f)
        assertTrue(LevelMath.isLevel(reading))
    }

    @Test
    fun sidewaysTiltProducesPositiveRoll() {
        val reading = LevelMath.tiltFromAccelerometer(3f, 9.34f, 0f)
        val expected = Math.toDegrees(kotlin.math.atan2(3.0, 9.34)).toFloat()
        assertEquals(expected, reading.rollDeg, 0.02f)
        assertTrue(reading.rollDeg > 17f)
        assertFalse(LevelMath.isLevel(reading))
    }

    @Test
    fun negativeTiltProducesNegativeRoll() {
        val reading = LevelMath.tiltFromAccelerometer(-3f, 9.34f, 0f)
        assertTrue(reading.rollDeg < -17f)
    }

    @Test
    fun forwardTiltShowsPitch() {
        val reading = LevelMath.tiltFromAccelerometer(0f, 9.5f, 1f)
        val expected = Math.toDegrees(kotlin.math.atan2(1.0, 9.5)).toFloat()
        assertEquals(expected, reading.pitchDeg, 0.02f)
        assertEquals(0f, reading.rollDeg, 0.01f)
        assertFalse(LevelMath.isLevel(reading))
    }

    @Test
    fun applyZeroSubtractsCalibration() {
        val zeroed = LevelMath.applyZero(TiltReading(5f, 3f), zeroRoll = 2f, zeroPitch = 1f)
        assertEquals(3f, zeroed.rollDeg, 0.0001f)
        assertEquals(2f, zeroed.pitchDeg, 0.0001f)
    }

    @Test
    fun toleranceBoundaries() {
        assertTrue(LevelMath.isLevel(TiltReading(1.5f, -1.0f)))
        assertFalse(LevelMath.isLevel(TiltReading(2.5f, 0f)))
        assertTrue(LevelMath.isLevel(TiltReading(4.5f, 0f), toleranceDeg = 5f))
        assertFalse(LevelMath.isLevel(TiltReading(0f, 2.1f)))
    }

    @Test
    fun angleFormatting() {
        assertEquals("0.0°", LevelMath.formatAngle(0f))
        assertEquals("0.0°", LevelMath.formatAngle(0.04f))
        assertEquals("0.0°", LevelMath.formatAngle(-0.04f))
        assertEquals("+1.2°", LevelMath.formatAngle(1.24f))
        assertEquals("-3.3°", LevelMath.formatAngle(-3.26f))
        assertEquals("+45.0°", LevelMath.formatAngle(45f))
    }
}
