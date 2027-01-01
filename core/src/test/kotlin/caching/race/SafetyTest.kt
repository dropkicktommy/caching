package caching.race

import caching.core.Fix
import caching.core.Geo
import org.junit.Assert.*
import org.junit.Test
import kotlin.random.Random

class SafetyTest {
    private val day = 86_400_000L
    private val race = RaceConfig("r", "Red-Eye Run", "org", T0, 48 * H, listOf(FIN), 4)
    private fun stand(at: Long, where: Stop = FIN, n: Int = 31, step: Long = 1000, acc: Float = 6f) = List(n) { fix(at + it * step, off(where, (it % 3 - 1) * 2.0, (it % 2) * 1.0), acc) }

    // Spots
    @Test fun standingStillRecordsTheSpot() {
        val r = SpotRecorder(); val f = stand(T0 - day); f.dropLast(1).forEach { assertNotEquals(RecordStep.DONE, r.add(it)) }
        assertNull(r.visit); assertTrue(r.progress in .9f..0.99f); assertEquals(RecordStep.DONE, r.add(f.last()))
        assertTrue(Finish.distance(fix(0, r.stop!!), FIN) < 3); assertNull(Visits.problem(race.copy(stops = listOf(r.stop!!)), r.visit))
    }
    @Test fun movingFakeOrWeakNeverRecords() {
        val walk = SpotRecorder(); repeat(600) { walk.add(fix(T0 + it * 1000L, off(FIN, it * 1.4, 0.0))) }; assertNull(walk.visit)
        val fake = SpotRecorder(); stand(T0).forEach { fake.add(it.copy(mock = true)) }; assertEquals(RecordStep.FAKE, fake.step)
        val weak = SpotRecorder(); stand(T0, acc = 45f).forEach(weak::add); assertEquals(RecordStep.WEAK, weak.step)
        val patchy = SpotRecorder(); repeat(20) { patchy.add(fix(T0 + it * 11_000L, FIN)) }; assertNull(patchy.visit)
        // Driving up, then stopping, works without starting over by hand.
        val arrive = SpotRecorder(); repeat(60) { arrive.add(fix(T0 + it * 1000L, off(FIN, 1200.0 - it * 20, 0.0))) }; assertEquals(RecordStep.MOVED, arrive.step)
        stand(T0 + 61_000, n = 40).forEach(arrive::add); assertEquals(RecordStep.DONE, arrive.step)
    }
    @Test fun dateLineSpot() { val s = Stop(-16.5, 179.99999); val r = SpotRecorder(); stand(T0, s).forEach(r::add); assertTrue(Finish.distance(fix(0, r.stop!!), s) < 3) }
    @Test fun racersRefuseAFinishNobodyVisited() {
        val ok = Visit(stand(T0 - day)); assertNull(Visits.problem(race, ok))
        for ((why, v) in listOf("none" to null, "empty" to Visit(emptyList()), "elsewhere" to Visit(stand(T0 - day, off(FIN, 40.0, 0.0))), "fake" to Visit(ok.fixes.map { it.copy(mock = true) }),
            "short" to Visit(ok.fixes.take(20)), "few" to Visit(ok.fixes.filterIndexed { i, _ -> i % 9 == 0 }), "moving" to Visit(List(31) { fix(T0 - day + it * 1000, off(FIN, (it - 15) * 5.0, 0.0)) }),
            "after start" to Visit(stand(T0 + 1)), "old" to Visit(stand(T0 - 190 * day))))
            assertNotNull(why, Visits.problem(race, v))
        assertFalse(ok.toString().contains("35.1"))
    }
    @Test fun visitLastsSixCalendarMonths() {
        val jul31 = java.time.Instant.parse("2026-08-31T12:00:00Z").toEpochMilli(); val end = java.time.Instant.parse("2027-02-28T12:00:00Z").toEpochMilli()
        assertEquals(end, Visits.expiresAt(jul31)); assertFalse(Visits.expired(jul31, end - 1)); assertTrue(Visits.expired(jul31, end))
    }

    // Countdown length
    @Test fun bothSidesMustAgreeBeforeTheStart() {
        val a = LengthOffer("a", Party.RACER, 30, T0 - 100); val b = LengthOffer("b", Party.CONTACT, 60, T0 - 50)
        fun go(o: List<LengthOffer>, vararg x: LengthAccept) = CountdownTerms.agreed(o, x.toList(), T0)
        assertNull(go(listOf(a))); assertEquals(30, go(listOf(a), LengthAccept("a", Party.CONTACT, T0 - 90)))
        assertNull("can't accept your own", go(listOf(a), LengthAccept("a", Party.RACER, T0 - 90)))
        assertNull("replaced offer", go(listOf(a, b), LengthAccept("a", Party.CONTACT, T0 - 40)))
        assertEquals(60, go(listOf(b, a), LengthAccept("b", Party.RACER, T0 - 40)))
        assertNull("too late", go(listOf(a), LengthAccept("a", Party.CONTACT, T0)))
        assertEquals("locked at the start", 30, go(listOf(a, b.copy(at = T0 + 1)), LengthAccept("a", Party.CONTACT, T0 - 90)))
        assertNull(go(listOf(a.copy(minutes = 0)), LengthAccept("a", Party.CONTACT, T0 - 90)))
    }

    // Countdown
    private fun ev(act: WatchAct, at: Long, by: String = "alex", id: String = "$act$at$by") = WatchEvent(id, by, act, at)
    private fun state(now: Long, vararg e: WatchEvent) = Countdown.state(e.toList(), "alex", 30, now)
    private val half = 30 * 60_000L
    @Test fun countdownRunsOut() {
        val s = ev(WatchAct.START, T0); assertEquals(Watch.Quiet, state(T0)); assertEquals(Watch.Running(T0 + half), state(T0 + half - 1, s)); assertEquals(Watch.Ended(T0 + half), state(T0 + half, s))
        assertEquals("starting twice doesn't add time", Watch.Ended(T0 + half), state(T0 + half, s, ev(WatchAct.START, T0 + 1000)))
    }
    @Test fun onlyTheContactStopsIt() {
        val s = ev(WatchAct.START, T0)
        assertEquals(Watch.Quiet, state(T0 + 2 * half, s, ev(WatchAct.STOP, T0 + 1000)))
        assertEquals("someone with the racer's phone", Watch.Ended(T0 + half), state(T0 + 2 * half, s, ev(WatchAct.STOP, T0 + 1000, "dana")))
        assertEquals("too late", Watch.Ended(T0 + half), state(T0 + 2 * half, s, ev(WatchAct.STOP, T0 + half)))
        assertEquals("a racer can't open it this way", Watch.Quiet, state(T0 + 9, ev(WatchAct.OPEN, T0 + 5, "dana")))
        assertEquals(Watch.Running(T0 + 5000 + half), state(T0 + 6000, s, ev(WatchAct.STOP, T0 + 1000), ev(WatchAct.START, T0 + 5000)))
    }
    @Test fun emergencyOpensAtOnce() = assertEquals(Watch.Ended(T0 + 1000), state(T0 + 1000, ev(WatchAct.START, T0), ev(WatchAct.OPEN, T0 + 1000), ev(WatchAct.STOP, T0 + 500, id = "z").copy(by = "dana")))
    @Test fun countdownIgnoresOrderAndRepeats() {
        val r = Random(7); repeat(5_000) {
            val e = List(r.nextInt(1, 9)) { i -> WatchEvent("e$i", if (r.nextInt(4) == 0) "dana" else "alex", WatchAct.entries.random(r), T0 + r.nextLong(0, 4 * half)) }; val now = T0 + r.nextLong(0, 5 * half)
            val a = Countdown.state(e, "alex", 30, now); assertEquals(a, Countdown.state((e + e).shuffled(r), "alex", 30, now))
            if (a is Watch.Ended) assertEquals("never comes back", a, Countdown.state(e, "alex", 30, now + half))
        }
    }

    // Team exit
    @Test fun oneRevealEndsTheTeam() {
        fun p(k: String) = Member(k, k, "$k-phone")
        val teams = listOf(Team("t0", "A", listOf(p("a"), p("b"))), Team("t1", "B", listOf(p("c"))))
        fun run(exitAt: Long): Standings { val b = RaceBook(race.copy(prizes = listOf(100)), teams)
            for ((k, at) in listOf("a" to 10 * H, "b" to 11 * H, "c" to 12 * H)) b.add(FinishReport("f$k", k, "$k-phone", Arrival(fix(T0 + at, FIN), fix(T0 + at + 1000, FIN)), emptyList(), 0, false), T0 + 13 * H)
            b.add(ExitNotice("x", "t0", exitAt)); b.standings(T0 + 13 * H).reviews.forEach { b.decide(it.id, true) }; return b.standings(T0 + 13 * H) }
        val out = run(T0 + 10 * H + 1); assertEquals("B", out.rows.first().team.name); assertEquals(1, out.rows.first().place); assertEquals(TeamState.OUT, out.rows.last().state); assertEquals(listOf("c"), out.payments.map { it.racer.key })
        assertEquals("already finished", "A", run(T0 + 11 * H).rows.first().team.name)
        assertEquals(setOf("id", "team", "at"), ExitNotice::class.java.declaredFields.map { it.name }.filter { it[0].isLowerCase() && '$' !in it }.toSet()) // no name, place or reason
    }

    // Who can enter
    @Test fun organizerTrustTable() {
        val friend = Organizer(true); val stranger = Organizer(false); val approved = Organizer(false, approved = true); val trusted = Organizer(false, true, true)
        fun ok(pub: Boolean, p: Place, o: Organizer) = SafetyRules.blocked(pub, p, o) == null
        assertEquals(listOf(true, true, false, false), listOf(ok(false, Place.PUBLIC, friend), ok(false, Place.REMOTE, friend), ok(true, Place.PUBLIC, friend), ok(true, Place.REMOTE, friend)))
        assertEquals(listOf(true, false, false, false), listOf(ok(false, Place.PUBLIC, stranger), ok(false, Place.REMOTE, stranger), ok(true, Place.PUBLIC, stranger), ok(true, Place.REMOTE, stranger)))
        assertEquals(listOf(true, false, true, false), listOf(ok(false, Place.PUBLIC, approved), ok(false, Place.REMOTE, approved), ok(true, Place.PUBLIC, approved), ok(true, Place.REMOTE, approved)))
        assertTrue(ok(false, Place.REMOTE, trusted) && ok(true, Place.REMOTE, trusted))
        assertFalse(SafetyRules.mayStart(stranger, null)); assertTrue(SafetyRules.mayStart(stranger, 30)); assertTrue(SafetyRules.mayStart(friend, null))
        assertFalse(SafetyRules.enoughRacers(true, 4)); assertTrue(SafetyRules.enoughRacers(true, 5)); assertTrue(SafetyRules.enoughRacers(false, 1))
    }

    // Private locations
    @Test fun resultWaitsUntilTheRacerLeaves() {
        val a = Arrival(fix(T0 + H, FIN), fix(T0 + H + 1000, FIN)); fun may(m: Double, mock: Boolean = false) = SafetyRules.maySendResult(race, a, fix(T0 + 2 * H, off(FIN, m, 0.0), mock = mock))
        assertFalse(may(0.0)); assertFalse(may(1600.0)); assertTrue(may(1700.0)); assertFalse(may(1700.0, true))
    }
    @Test fun trailNeverPointsHome() {
        val r = Random(3); var centered = 0
        repeat(2_000) {
            val home = Stop(r.nextDouble(-65.0, 65.0), r.nextDouble(-179.0, 179.0)); val t = List(400) { fix(T0 + it * 60_000L, off(home, it * 30.0, 0.0)) } // leaves slowly
            val shown = SafetyRules.hideStart(t, T0 + 400 * 60_000L, r.nextDouble() to r.nextDouble())
            val nearest = shown.minOf { Finish.distance(it, home) }; assertTrue("$nearest", nearest > 700); if (nearest in 1_580.0..1_640.0) centered++
            assertTrue(shown.size > 200)
        }
        assertTrue("the edge must not sit at a fixed distance from home: $centered", centered < 300)
    }
    @Test fun organizerCannotReadCheckIns() {
        val box = CheckInBox(ByteArray(32) { it.toByte() }); val c = CheckIn("c1", "dana", "p1", fix(T0, FIN)); val s = box.seal(c)
        assertFalse(s.toString().contains("35.1")); assertEquals(c, box.open(s)); assertNull(CheckInBox(ByteArray(32)).open(s))
        assertEquals("one key opens one check-in", c, CheckInBox.open(s, box.keyOf("c1"))); assertNull(CheckInBox.open(box.seal(c.copy(id = "c2")), box.keyOf("c1")))
        assertNull("relabeled", CheckInBox.open(s.copy(racer = "sam"), box.keyOf("c1")))
    }
    @Test fun gpsSlowsDownToSaveBattery() {
        assertEquals(listOf(60, 120, 5, 60, 1, 60, 1, 1), listOf(50_000.0, 50_000.0, 9_000.0, 9_000.0, 900.0, 900.0, 200.0, 200.0).mapIndexed { i, m -> Finish.secondsBetweenFixes(m, i % 2 == 1) })
        assertTrue("never long enough to look like a gap", listOf(0.0, 1e3, 1e4, 1e6).all { Finish.secondsBetweenFixes(it, true) * 1000L * 2 < Rules.GAP_FLAG_MS })
    }
}

class DialsTest {
    private val finish = Stop(39.1, -84.5)
    @org.junit.Test fun decoysStayWithinTheirShareAndDifferEachTime() { repeat(200) { val d = Decoys.plan(finish)
        for (x in d) org.junit.Assert.assertTrue(caching.core.Geo.meters(x.lat, x.lon, finish.lat, finish.lon) <= 2 * Decoys.STEP * x.reach * caching.core.Geo.MILE + 1); org.junit.Assert.assertNotEquals(d, Decoys.plan(finish)) } }
    /** The point of building outward: knowing the older decoys must not improve on the current one. */
    @org.junit.Test fun olderDecoysAddNothing() { val r = java.util.Random(9); var dot = 0.0; var all = 0.0
        fun off(d: Decoy, o: Pair<Double, Double>): Pair<Double, Double> { val b = Math.toRadians(caching.core.Geo.bearing(o.first, o.second, d.lat, d.lon)); val m = caching.core.Geo.meters(o.first, o.second, d.lat, d.lon); return m * kotlin.math.sin(b) to m * kotlin.math.cos(b) }
        repeat(20_000) { val d = Decoys.plan(finish, r); val near = d[d.size - 4]; val old = d[d.size - 5]; val a = off(near, finish.lat to finish.lon); val b = off(old, near.lat to near.lon); val n = kotlin.math.hypot(a.first, a.second) * kotlin.math.hypot(b.first, b.second); dot += (a.first * b.first + a.second * b.second) / n; all++ }
        org.junit.Assert.assertEquals("the step to the older decoy leans toward or away from the finish", 0.0, dot / all, .02) }
    @org.junit.Test fun followingTheNeedleAlwaysArrives() { val r = java.util.Random(4); repeat(300) {
        val d = Decoys.plan(finish, r); val p = Pointer(d, finish); val start = 2 + r.nextDouble() * 2500; var (la, lo) = caching.core.Geo.away(finish.lat, finish.lon, r.nextDouble() * 360, start * caching.core.Geo.MILE); var gone = 0.0
        while (true) { val n = p.aim(caching.core.Fix(0, la, lo, 5f)); if (p.close && n.meters < 30) break; val s = minOf(n.meters, maxOf(20.0, n.meters / 60)); val q = caching.core.Geo.away(la, lo, n.bearing + r.nextGaussian() * 2, s); la = q.first; lo = q.second; gone += s; check(gone < start * 1.4 * caching.core.Geo.MILE) { "lost" } }
        org.junit.Assert.assertTrue("detour", gone < start * 1.12 * caching.core.Geo.MILE) } }
    /** Against published panel meter limits: overshoot up to 40%, settled within 3 seconds. */
    @org.junit.Test fun theNeedleMovesLikeAnOldMeter() { var over = 0f; val rests = mutableListOf<Float>(); repeat(300) { val n = WornNeedle(0f); var peak = 0f; repeat(90) { n.step(60f, 1 / 30f); peak = maxOf(peak, n.at) }; over = maxOf(over, peak / 60 - 1); rests += n.at - 60 }
        println("overshoot up to ${(over * 100).toInt()}%, rests within ${rests.maxOf { kotlin.math.abs(it) }} degrees, spread ${rests.map { it * it }.average().let { kotlin.math.sqrt(it) }}")
        org.junit.Assert.assertTrue(over in .1f..(.4f)); org.junit.Assert.assertTrue(rests.all { kotlin.math.abs(it) < 5 }); org.junit.Assert.assertTrue(rests.map { (it * 10).toInt() }.distinct().size > 15) }
}
