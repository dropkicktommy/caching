package caching.race

import caching.core.Fix
import caching.core.Geo
import org.junit.Assert.*
import org.junit.Test

internal const val T0 = 1_800_000_000_000L
internal const val H = 3_600_000L
internal val FIN = Stop(35.1872, -101.9871)
/** A point a given number of meters north and east of another. */
internal fun off(s: Stop, north: Double, east: Double) = Stop(s.lat + north / 111_195.0, ((s.lon + east / (111_195.0 * Math.cos(Math.toRadians(s.lat))) + 540) % 360) - 180)
internal fun fix(t: Long, s: Stop, acc: Float = 8f, mock: Boolean = false) = Fix(t, s.lat, s.lon, acc, mock)

class RulesTest {
    private val race = RaceConfig("r", "Red-Eye Run", "org", T0, 48 * H, listOf(FIN), 4, null, listOf(10_000, 5_000, 2_500))
    private fun p(k: String) = Member(k, k, "$k-phone")
    private fun trailTo(at: Long, from: Stop = off(FIN, 0.0, 900_000.0)): List<Fix> {
        val n = (at - T0) / 240_000; return List(n.toInt()) { i -> val k = 1 - i.toDouble() / n; fix(T0 + i * 240_000L, Stop(FIN.lat + (from.lat - FIN.lat) * k, FIN.lon + (from.lon - FIN.lon) * k)) }.let { caching.core.Trails.thin(it, 100) }
    }
    private fun report(k: String, at: Long, phone: String = "$k-phone", id: String = "f-$k-$at-$phone") = FinishReport(id, k, phone, Arrival(fix(at, FIN), fix(at + 1000, FIN)), trailTo(at), 60_000, false)
    private fun book(vararg teams: List<String>, r: RaceConfig = race) = RaceBook(r, teams.mapIndexed { i, m -> Team("t$i", "Team $i", m.map(::p)) })
    private fun RaceBook.approveAll(now: Long) { standings(now).reviews.forEach { decide(it.id, true) } }

    @Test fun configProblems() {
        assertEquals(emptyList<String>(), race.problems())
        for (bad in listOf(race.copy(mustFinish = 5), race.copy(stops = emptyList()), race.copy(prizes = listOf(50, 100)), race.copy(name = " "), race.copy(maxDurationMs = 0), race.copy(maxTeamSize = 0), race.copy(prizes = listOf(0))))
            assertEquals(1, bad.problems().size)
        assertEquals(listOf("This race needs a newer version of spotQuest"), race.copy(format = 2, stops = listOf(FIN, FIN)).problems())
    }
    @Test fun finishStaysSecret() { assertFalse(race.toString().contains("35.18")); assertFalse(race.toString().contains("101.98")) }
    @Test fun publicDistanceIsRounded() = listOf(984.0 to 980L, 1912.0 to 1900L, 42.4 to 42L, 99.7 to 100L, 7.2 to 7L, .3 to 1L, 12_345.0 to 12_000L)
        .forEach { (mi, want) -> assertEquals(want, Finish.publicMiles(mi * Geo.MILE)) }

    @Test fun arrivalNeedsTwoGoodFixesInARow() {
        fun run(vararg f: Fix) = ArrivalDetector(race).run { f.forEach(::add); arrival?.at }
        val near = off(FIN, 40.0, 0.0); val far = off(FIN, 60.0, 0.0); val t = T0 + H
        assertEquals(t, run(fix(t, near), fix(t + 1000, near)))
        assertNull(run(fix(t, near))); assertNull(run(fix(t, near), fix(t + 1000, far), fix(t + 2000, near)))
        assertNull(run(fix(t, near, 31f), fix(t + 1000, near, 31f)))
        assertEquals(t, run(fix(t, near), fix(t + 1000, far, 80f), fix(t + 2000, near))) // a vague fix says nothing
        assertNull(run(fix(t, near), fix(t + 121_000, near)))
        assertNull(run(fix(t, near, mock = true), fix(t + 1000, near, mock = true)))
        assertNull(run(fix(t, near), fix(t, near))) // the same fix repeated isn't two fixes
        assertEquals(T0, run(fix(T0 - 1000, near), fix(T0, near), fix(T0 + 1000, near)))
        assertEquals(race.deadline, run(fix(race.deadline, near), fix(race.deadline + 1000, near)))
        assertNull(run(fix(race.deadline + 1, near), fix(race.deadline + 1000, near)))
    }
    @Test fun rosters() {
        val r = Rosters(race.copy(maxTeamSize = 3, mustFinish = 2))
        assertEquals(JoinResult.JOINED, r.create("a", "A", p("1"))); assertEquals(JoinResult.JOINED, r.join("a", p("2"))); assertEquals(JoinResult.JOINED, r.join("a", p("3")))
        assertEquals(JoinResult.TEAM_FULL, r.join("a", p("4"))); assertEquals(JoinResult.ALREADY_ENTERED, r.create("b", "B", p("1")))
        assertEquals(JoinResult.ORGANIZER_CANNOT_RACE, r.create("o", "O", Member("org", "Tess", "x"))); assertEquals(JoinResult.NO_SUCH_TEAM, r.join("zz", p("9")))
        r.create("solo", "S", p("5")); assertEquals(listOf("solo"), r.tooSmall().map { it.id })
        assertTrue(r.leave("3")); assertEquals(JoinResult.JOINED, r.join("a", p("4")))
        assertEquals(listOf("a"), r.lock().map { it.id }); assertEquals(JoinResult.ROSTERS_LOCKED, r.join("solo", p("6"))); assertFalse(r.leave("1"))
    }
    @Test fun tiesShareCombinedPrizesAndDoNotChain() {
        val b = book(listOf("a"), listOf("b"), listOf("c")); val t = T0 + 10 * H
        b.add(report("a", t), t); b.add(report("b", t + 10_000), t); b.add(report("c", t + 19_000), t); b.approveAll(t + H)
        val s = b.standings(t + H); assertEquals(RaceState.FINAL, s.state)
        assertEquals(listOf(1, 1, 3), s.rows.map { it.place }); assertEquals(listOf(7500L, 7500L, 2500L), s.rows.map { it.prize })
    }
    @Test fun teamRulesAndSplit() {
        val t = T0 + 10 * H
        fun run(k: Int?) = book(listOf("a", "b", "c"), r = race.copy(mustFinish = k)).run { add(report("a", t), t); add(report("b", t + H), t + H); approveAll(t + 2 * H); standings(t + 2 * H) }
        assertEquals(10 * H, run(1).rows[0].timeMs); assertEquals(11 * H, run(2).rows[0].timeMs); assertEquals(TeamState.RACING, run(null).rows[0].state)
        val b = book(listOf("a", "b", "c")); listOf("a", "b", "c").forEach { b.add(report(it, t), t) }; b.approveAll(t); assertEquals(listOf(3334L, 3333L, 3333L), b.standings(t).payments.map { it.cents })
    }
    @Test fun lateTextsAndClosing() {
        val b = book(listOf("a"), listOf("b"), listOf("c")); val t = race.deadline - H
        b.add(report("a", t), t); assertEquals(RaceState.PROVISIONAL, b.standings(race.deadline + H).state)
        b.add(report("b", t - H), race.reportsClose) // no signal until the last moment, but arrived first
        b.add(report("c", t - 2 * H), race.reportsClose + 1)
        assertEquals(RaceState.NEEDS_REVIEW, b.standings(race.reportsClose).state); b.approveAll(race.reportsClose)
        val s = b.standings(race.reportsClose); assertEquals(RaceState.FINAL, s.state); assertEquals(listOf("t1", "t0", "t2"), s.rows.map { it.team.id }); assertEquals(TeamState.OUT, s.rows[2].state)
    }
    @Test fun nobodyIsPaidBeforeFinal() { val b = book(listOf("a"), listOf("b")); val t = T0 + H * 9; b.add(report("a", t), t); assertTrue(b.standings(t).payments.isEmpty()); b.approveAll(t); assertTrue(b.standings(t).payments.isEmpty())
        b.add(QuitNotice("q", "b", "b-phone")); assertEquals(1, b.standings(t).payments.size) }

    // Phone swaps
    private val road = off(FIN, 0.0, 400 * Geo.MILE)
    private fun swapBook(start: Stop, last: Stop, new: Stop, at: Long = T0 + 5 * H, received: Long = at) = book(listOf("a")).apply {
        add(CheckIn("c1", "a", "a-phone", fix(T0 + 60_000, start))); add(CheckIn("c2", "a", "a-phone", fix(T0 + 4 * H, last))); add(SwapRequest("s", "a", "new", fix(at, new)), received) }
    private fun RaceBook.waiting() = standings(T0 + 6 * H).reviews.flatMap { it.reasons }
    @Test fun swapDistanceLimits() {
        val far = off(FIN, 0.0, 600 * Geo.MILE); val near = off(FIN, 0.0, 100 * Geo.MILE)
        assertEquals(emptyList<String>(), swapBook(far, road, off(road, 24.5 * Geo.MILE, 0.0)).waiting()); assertEquals(listOf(SwapVerdict.TOO_FAR.text), swapBook(far, road, off(road, 25.5 * Geo.MILE, 0.0)).waiting())
        val mid = off(FIN, 0.0, 50 * Geo.MILE) // 5% of 100 miles is 5 miles
        assertEquals(emptyList<String>(), swapBook(near, mid, off(mid, 4.8 * Geo.MILE, 0.0)).waiting()); assertEquals(listOf(SwapVerdict.TOO_FAR.text), swapBook(near, mid, off(mid, 5.2 * Geo.MILE, 0.0)).waiting())
    }
    @Test fun friendNearTheFinishCannotTakeOver() {
        val b = swapBook(off(FIN, 0.0, 900_000.0), road, off(FIN, 100.0, 0.0)); val t = T0 + 5 * H + 60_000
        b.add(report("a", t, "new"), t); val s = b.standings(t); assertEquals(RaceState.NEEDS_REVIEW, s.state); assertNull(s.rows[0].place)
        b.decide("s", false); assertEquals(TeamState.RACING, b.standings(t).rows[0].state)
    }
    @Test fun backdatedSwapGoesToTheOrganizer() {
        assertEquals(listOf(SwapVerdict.NO_CHECK_IN.text), swapBook(road, road, off(FIN, 100.0, 0.0), T0 - 1000, T0 + 5 * H).waiting())
        assertEquals(emptyList<String>(), swapBook(road, road, off(FIN, 100.0, 0.0), T0 - 1000, T0 - 500).waiting())
    }
    @Test fun allowedSwapLocksOutTheOldPhone() {
        val b = swapBook(off(FIN, 0.0, 900_000.0), road, off(road, 5000.0, 0.0)); val t = T0 + 14 * H
        b.add(report("a", t), t); assertEquals("Sent from a phone that isn't in this race", b.standings(t).rejected.values.single())
        b.add(report("a", t + H, "new"), t + H); assertEquals(15 * H, b.standings(t + H).rows[0].timeMs)
        b.add(SwapRequest("s2", "a", "third", fix(T0 + 6 * H, off(road, 5000.0, 0.0))), T0 + 6 * H); assertTrue(b.waiting().contains(SwapVerdict.SECOND_SWAP.text))
    }
    @Test fun checksFlagCheatsButNotHonestRacers() {
        val t = T0 + 10 * H; val r = report("a", t); fun flags(x: FinishReport, c: List<CheckIn> = emptyList()) = Checks.flags(x, race, t, c)
        assertEquals(emptySet<Flag>(), flags(r)); assertEquals(setOf(Flag.FAKE_LOCATION), flags(r.copy(mockSeen = true))); assertEquals(setOf(Flag.TRAIL_GAP), flags(r.copy(longestGapMs = 301_000)))
        assertTrue(Flag.NO_TRAIL in flags(r.copy(trail = emptyList()))); assertTrue(Flag.TRAIL_MISMATCH in flags(r.copy(trail = r.trail.take(1) + r.trail.take(99))))
        assertTrue(Flag.IMPOSSIBLE_SPEED in flags(r.copy(trail = r.trail.toMutableList().also { it[50] = it[50].copy(lat = 0.0) })))
        assertTrue(Flag.IMPOSSIBLE_SPEED in flags(r, listOf(CheckIn("c", "a", "a-phone", fix(t - 600_000, Stop(51.5, 0.0))))))
        assertTrue(Flag.CLOCK in Checks.flags(r, race, t - H))
        assertTrue(Flag.TRAIL_GAP in flags(r.copy(trail = listOf(r.trail.first(), r.trail.last()), longestGapMs = 0))) // lying about gaps
    }
}
