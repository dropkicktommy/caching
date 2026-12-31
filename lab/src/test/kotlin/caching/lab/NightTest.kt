package caching.lab

import org.junit.Assert.*
import org.junit.Test

/** Needs no Android, so it runs anywhere. */
class NightTest {
    @Test fun nightLogIsReadCorrectly() {
        val h = 3_600_000L; val rows = mutableListOf("START,0,95"); for (t in 0..9 * h step 15_000) rows += "FIX,$t,6"; for (t in 0..9 * h step 60_000) rows += "BEAT,$t,${95 - (t / h) * 3}"
        assertTrue(Night.report(rows + "STOP,${9 * h},68", 0)!!.passed)
        assertEquals(3.0, Night.report(rows + "STOP,${9 * h},68", 0)!!.batteryPerHour!!, .01)
        val killed = Night.report(rows, 12 * h)!!; assertFalse(killed.passed); assertEquals(180.0, killed.longestBeatGapMin, .1)
        assertNull(Night.report(listOf("junk"), 0))
    }
}
