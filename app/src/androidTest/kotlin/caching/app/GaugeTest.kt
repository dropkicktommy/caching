package caching.app

import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class) class GaugeTest {
    @Test fun theTapeGetsFinerTowardTheSpot() {
        fun pixelsPerFoot(f: Float) = (along(f + 1) - along(f)) * 170
        assertTrue(pixelsPerFoot(100f) > 10 * pixelsPerFoot(2000f)); assertTrue(pixelsPerFoot(2000f) > 100 * pixelsPerFoot(400f * 5280)); assertEquals(along(0f), kotlin.math.ln(30f), 1e-5f)
    }
    @Test fun headingWorksFlatAndUpright() {
        assertEquals(0f, facing(floatArrayOf(1f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 1f))!!, .1f) // flat, top edge north
        assertEquals(90f, facing(floatArrayOf(0f, 1f, 0f, -1f, 0f, 0f, 0f, 0f, 1f))!!, .1f) // flat, top edge east
        assertEquals(0f, facing(floatArrayOf(1f, 0f, 0f, 0f, 0f, -1f, 0f, 1f, 0f))!!, .1f) // upright, camera north
    }
    @Test fun roughDistances() { assertEquals(400, roughly(388f)); assertEquals(15, roughly(14f)); assertEquals(1, roughly(.2f)) }
}
