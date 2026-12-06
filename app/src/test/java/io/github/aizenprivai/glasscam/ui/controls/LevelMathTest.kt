package io.github.aizenprivai.glasscam.ui.controls

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LevelMathTest {
    private val g = 9.81f

    @Test
    fun uprightPortraitIsLevel() {
        assertEquals(0f, LevelMath.deviation(LevelMath.roll(0f, g)), 0.01f)
    }

    @Test
    fun aSmallTiltShowsItsAngle() {
        val tilt = Math.toRadians(5.0)
        val roll = LevelMath.roll((g * Math.sin(tilt)).toFloat(), (g * Math.cos(tilt)).toFloat())
        assertEquals(5f, LevelMath.deviation(roll), 0.01f)
    }

    @Test
    fun landscapeIsMeasuredFromNinetyDegrees() {
        val tilt = Math.toRadians(87.0)
        val roll = LevelMath.roll((g * Math.sin(tilt)).toFloat(), (g * Math.cos(tilt)).toFloat())
        assertEquals(-3f, LevelMath.deviation(roll), 0.01f)
    }

    @Test
    fun flatPhoneHidesTheLevel() {
        assertTrue(LevelMath.isFlat(9.7f))
        assertFalse(LevelMath.isFlat(2f))
    }
}
