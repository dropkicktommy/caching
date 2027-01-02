package caching.race

import caching.core.*
import org.junit.Assert.*
import org.junit.Test

class TimedTest {
    private val tess = Identity.create(); private val dana = Identity.create(); private val sam = Identity.create(); private val lee = Identity.create(); private val t0 = 1_800_000_000_000L; private val start = t0 + 3_600_000
    private val spot = Spot("s", "Quarry", Stop(39.1, -84.5), 4f, Visit(List(31) { Fix(t0 - 3_600_000 + it * 1000, 39.1, -84.5, 4f) }), Place.PUBLIC)
    private val meet = Meet("Sawyer Point", "705 E Pete Rose Way, Cincinnati, OH", start - 5_400_000, "Look for the orange flag.", 39.1, -84.4)
    private fun race(team: Int = 1, must: Int? = null, timer: Boolean = false, m: Meet? = meet, max: Long = 6 * 3_600_000L, prizes: List<Long> = listOf(10000, 5000)) = Quests.create(QuestType.RACE, "Red-Eye Run", "Tess", spot, "You made it.", t0, start, max, team, must, prizes, clue = "Ten old friends", waits = true, timer = timer, meet = m, words = listOf("Dinner"), rules = "Bring a coat.")
    private fun received(q: MyQuest) = Quests.invite((Links.read(Quests.link(tess, q, t0 / 1000)) as LinkResult.Ok).message)!!
    private fun entry(who: Identity, name: String, team: String = "", at: Long = t0 / 1000) = Entry(who.pubkey, name, true, team, at = at)
    private fun note(q: MyQuest, who: Identity, n: TimedNote, at: Long = n.at / 1000) = Timed.read(Timed.seal(who, q.id, q.invite.room, n, at), q.id, q.invite.room)!!

    @Test fun nothingOpensBeforeTheSignal() { val q = race(); val i = received(q); assertEquals("", i.clue); assertTrue(i.waits); assertEquals(meet, i.meet); assertNull(Timed.secret(i, tess.pubkey, emptyList())); assertNull(Timed.secret(i, tess.pubkey, listOf(note(q, sam, TimedNote(TimedType.KEY, q.key), t0 / 1000))))
        val s = Timed.secret(i, tess.pubkey, listOf(note(q, tess, TimedNote(TimedType.KEY, q.key), t0 / 1000)))!!; assertEquals("Ten old friends", s.clue); assertEquals(39.1, s.stop.lat, 1e-4) }
    @Test fun theTimerNeedsNoSignal() { assertNotNull(Timed.secret(received(race(timer = true)), tess.pubkey, emptyList())) }
    @Test fun aWholeInviteStaysShortEnoughToText() { val n = Quests.link(tess, race(), t0 / 1000).length; println("RACE LINK $n"); assertTrue("$n", n < 2600) }
    @Test fun onlyTheOtherPersonReadsADirectMessage() { repeat(12) { val x = Identity.create(); val y = Identity.create(); assertArrayEquals(x.shared(y.pubkey), y.shared(x.pubkey)) }; val m = Timed.direct(dana, "0123456789abcdef", tess.pubkey, Direct(link = "https://example.com/x"), 1000); assertEquals("https://example.com/x", Timed.direct(m, tess)!!.link); assertNull(Timed.direct(m, sam)); assertFalse(m.toJson().toString().contains("example")) }
    @Test fun nobodyReportsForSomeoneElse() { val f = Fix(start + 1000, 39.1, -84.5, 5f); val r = FinishReport("r", sam.pubkey, "", Arrival(f, f.copy(time = f.time + 1000)), emptyList(), 0, false); assertNull(Timed.direct(Timed.direct(dana, "0123456789abcdef", tess.pubkey, Direct(r), 1000), tess)) }
    @Test fun teamsFinishWhenEnoughHave() { val q = race(4); val e = listOf(entry(dana, "Dana", "Owls"), entry(sam, "Sam", "owls ", t0 / 1000 + 9), entry(lee, "Lee")); val f = { who: Identity, min: Int -> note(q, who, TimedNote(TimedType.FINISH, at = start + min * 60_000L)) }
        fun rows(vararg n: TimedNote, now: Long = start + 7_200_000) = Timed.standings(q.invite, tess.pubkey, e, n.toList(), now)
        var r = rows(f(dana, 10), f(lee, 30)); assertEquals(listOf("Lee", "Owls"), r.map { it.team.name }); assertEquals(1 to 2, r[1].done to r[1].need); r = rows(f(dana, 10), f(sam, 20), f(lee, 30)); assertEquals(listOf("Owls" to 1, "Lee" to 2), r.map { it.team.name to it.place })
        assertEquals(TeamState.OUT, rows(f(dana, 10), note(q, sam, TimedNote(TimedType.LEFT, at = start + 1))).first { it.team.name == "Owls" }.state); assertEquals(TeamState.OUT, rows(note(q, sam, TimedNote(TimedType.OUT, at = start + 60_000)), f(dana, 10), f(sam, 20)).first { it.team.name == "Owls" }.state); assertTrue(rows(now = start + 9 * 3_600_000L).all { it.state == TeamState.OUT }) }
    @Test fun lateEntriesDontCount() { val q = race(); assertEquals(1, Timed.teams(q.invite, tess.pubkey, listOf(entry(dana, "Dana"), entry(sam, "Sam", at = start / 1000 + 5))).size); assertTrue(Timed.teams(q.invite, tess.pubkey, listOf(entry(tess, "Tess"))).isEmpty()) }

    /** From the first GPS reading to the organizer's final table. */
    @Test fun aRunIsCheckedAndMadeFinal() { val q = race(); val rec = { RunRecorder(q.config(tess.pubkey), Run()) }
        fun run(who: Identity, mins: Int): Pair<Direct, TimedNote> { var r = rec(); var saved = Run(); var at = 0L; for (i in 0..mins * 60 step 5) { val far = .05 * (1 - i / (mins * 60.0)); val f = Fix(start + i * 1000L, 39.1 - far, -84.5, 5f); if (r.add(f)) at = r.arrival!!.at; if (i == mins * 30) { saved = r.save(saved); r = RunRecorder(q.config(tess.pubkey), saved) } }; r.add(Fix(start + mins * 60_000L + 5000, 39.1, -84.5, 5f)); at = r.arrival!!.at
            assertFalse(r.maySend(Fix(at + 60_000, 39.1, -84.5, 5f), at + 60_000, false)); assertTrue(r.maySend(Fix(at + 600_000, 39.13, -84.5, 5f), at + 600_000, false)); assertTrue(r.maySend(null, at, true)); val sent = at / 1000 + 600; return Timed.direct(Timed.direct(who, q.id, tess.pubkey, Direct(r.report("r-${who.pubkey}", who.pubkey, .5 to .5)), sent), tess)!! to note(q, who, TimedNote(TimedType.FINISH, at = at), sent) }
        val a = run(dana, 40); val b = run(sam, 50); val e = listOf(entry(dana, "Dana"), entry(sam, "Sam"), entry(lee, "Lee")); val notes = listOf(a.second, b.second, note(q, lee, TimedNote(TimedType.LEFT, at = start + 1000))); var s = Timed.book(q, tess.pubkey, e, listOf(a.first, b.first), notes, emptyMap(), start + 7_200_000); assertEquals(RaceState.NEEDS_REVIEW, s.state); assertEquals(2, s.reviews.size); assertTrue("${s.reviews}", s.reviews.all { it.reasons.isEmpty() })
        s = Timed.book(q, tess.pubkey, e, listOf(a.first, b.first), notes, s.reviews.associate { it.id to true }, start + 7_200_000); assertEquals(RaceState.FINAL, s.state); assertEquals(listOf("Dana", "Sam", "Lee"), s.rows.map { it.team.name }); assertEquals(listOf(10000L, 5000L), s.payments.map { it.cents }); assertEquals(Timed.standings(q.invite, tess.pubkey, e, notes, start + 7_200_000).map { it.team.name to it.place }, s.rows.map { it.team.name to it.place }) }

    @Test fun theCalendarGetsTheMeetingPoint() { val c = Timed.calendar(race().invite) { "T$it" }; assertEquals("Red-Eye Run", c.title); assertEquals(meet.at, c.begin); assertEquals(start + 6 * 3_600_000L, c.end); assertEquals(meet.address, c.where); assertTrue(c.notes.contains("Look for the orange flag.")); assertFalse(c.notes.contains("http")); assertFalse(c.notes.contains("39.1"))
        assertEquals("39.10000,-84.40000", Timed.calendar(race(m = meet.copy(address = "")).invite) { "" }.where); assertEquals("Sawyer Point", Timed.calendar(race(m = meet.copy(address = "", lat = null, lon = null)).invite) { "" }.where)
        val none = Timed.calendar(race(m = null, max = 20 * 86_400_000L).invite) { "" }; assertEquals("", none.where); assertEquals(start, none.begin); assertEquals(start + 86_400_000L, none.end) }
}
