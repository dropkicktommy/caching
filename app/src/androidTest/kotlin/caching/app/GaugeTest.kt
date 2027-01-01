package caching.app

import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class) class GaugeTest {
    @Test fun everyQuestGetsARoundMaximumPastTheStart() {
        for ((miles, top) in listOf(0.5 to 5, 4.0 to 5, 15.0 to 20, 25.0 to 30, 400.0 to 500, 980.0 to 1500, 2800.0 to 4000)) assertEquals(top, gaugeTop(miles))
        for (m in 5..30_000) { val t = gaugeTop(m / 10.0); assertTrue("$m $t", t >= m * .119 && (t == 5 || t <= m * .25)) }
    }
    @Test fun needlesSettleOnTarget() { val n = Needle(-90f); var peak = -90f; repeat(600) { n.step(10f, .033f); peak = maxOf(peak, n.at) }; assertEquals(10f, n.at, .05f); assertTrue("no swing", peak > 15f) }
    @Test fun roughDistances() { assertEquals(400, roughly(388f)); assertEquals(15, roughly(14f)); assertEquals(1, roughly(.2f)) }
}
