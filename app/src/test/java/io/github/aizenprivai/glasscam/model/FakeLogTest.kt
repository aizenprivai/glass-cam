package io.github.aizenprivai.glasscam.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FakeLogTest {
    @Test
    fun appleLogReferencePoints() {
        // Apple Log white paper: 18% grey encodes near 0.488, black at 0.
        assertEquals(0.4882f, FakeLog.linearToLog(0.18f), 2e-3f)
        assertEquals(0.1503f, FakeLog.linearToLog(0f), 2e-3f)
        assertEquals(0f, FakeLog.linearToLog(-1f), 0f)
    }

    @Test
    fun curveIsContinuousAndMonotonic() {
        var prev = -1f
        var v = 0f
        while (v <= 1f) {
            val e = FakeLog.encode(v)
            assertTrue("not monotonic at $v", e >= prev)
            prev = e
            v += 0.001f
        }
        val below = FakeLog.linearToLog(0.00999f)
        val above = FakeLog.linearToLog(0.01f)
        assertEquals(below, above, 2e-3f)
    }

    @Test
    fun flattensContrast() {
        // Display white maps well below 1 and black above 0: flat footage.
        assertTrue(FakeLog.encode(1f) < 0.8f)
        assertTrue(FakeLog.encode(0f) > 0.1f)
    }
}
