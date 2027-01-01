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
    @Test fun needlesSettleOnTarget() { val n = Needle(-90f); var peak = -90f; repeat(600) { n.step(10f, .033f); peak = maxOf(peak, n.at) }; assertEquals(10f, n.at, .05f); assertTrue("no swing", peak > 15f) }
    @Test fun roughDistances() { assertEquals(400, roughly(388f)); assertEquals(15, roughly(14f)); assertEquals(1, roughly(.2f)) }
}
