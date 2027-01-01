package com.jinwoo.jarvispro.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EdgeSwipeBackTest {

    @Test
    fun swipeFromLeftEdgeBeyondThresholdTriggersBack() {
        assertTrue(EdgeSwipeBack.shouldTrigger(startXpx = 10f, edgeWidthPx = 80f, totalDxPx = 200f, thresholdPx = 160f))
        assertTrue(EdgeSwipeBack.shouldTrigger(startXpx = 0f, edgeWidthPx = 80f, totalDxPx = 160f, thresholdPx = 160f))
    }

    @Test
    fun swipeNotFromEdgeDoesNotTrigger() {
        assertFalse(EdgeSwipeBack.shouldTrigger(startXpx = 200f, edgeWidthPx = 80f, totalDxPx = 500f, thresholdPx = 160f))
    }

    @Test
    fun shortSwipeDoesNotTrigger() {
        assertFalse(EdgeSwipeBack.shouldTrigger(startXpx = 10f, edgeWidthPx = 80f, totalDxPx = 100f, thresholdPx = 160f))
    }

    @Test
    fun invalidSizesAreSafe() {
        assertFalse(EdgeSwipeBack.shouldTrigger(10f, 0f, 500f, 160f))
        assertFalse(EdgeSwipeBack.shouldTrigger(10f, 80f, 500f, 0f))
        assertFalse(EdgeSwipeBack.shouldTrigger(-5f, 80f, 500f, 160f))
    }

    @Test
    fun progressIsClampedBetweenZeroAndOne() {
        assertEquals(0f, EdgeSwipeBack.progress(-10f, 160f), 0.0001f)
        assertEquals(0.5f, EdgeSwipeBack.progress(80f, 160f), 0.0001f)
        assertEquals(1f, EdgeSwipeBack.progress(400f, 160f), 0.0001f)
        assertEquals(0f, EdgeSwipeBack.progress(50f, 0f), 0.0001f)
    }

    @Test
    fun defaultsMatchDesignRule() {
        assertEquals(28f, EdgeSwipeBack.EDGE_WIDTH_DP, 0.001f)
        assertEquals(56f, EdgeSwipeBack.TRIGGER_DISTANCE_DP, 0.001f)
    }
}
