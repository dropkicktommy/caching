package caching.race

import caching.core.Fix
import caching.core.Geo
import caching.core.Trails
import org.junit.Assert.*
import org.junit.Test
import kotlin.math.abs
import kotlin.random.Random
import kotlin.random.asJavaRandom

/** Runs random races whose true story is known, and compares the engine with that story. */
class SimulatorTest {
    private enum class Story(val counts: Boolean) {
        HONEST(true), SWAP_NEARBY(true), SWAP_AFTER_FLIGHT(true), GAP_NO_SIGNAL(true), OLD_PHONE_FINISHED_THEN_DIED(true),
        QUIT(false), SILENT(false), TEXT_TOO_LATE(false), ARRIVED_TOO_LATE(false),
        FAKE_LOCATION(false), WRONG_PLACE(false), TELEPORT(false), FRIENDS_PHONE(false), FRIEND_SWAP(false), BACKDATED_SWAP(false),
    }
    private sealed interface Msg { val at: Long }
    private data class F(val r: FinishReport, override val at: Long) : Msg
    private data class C(val c: CheckIn, override val at: Long) : Msg
    private data class S(val s: SwapRequest, override val at: Long) : Msg
    private data class Q(val q: QuitNotice, override val at: Long) : Msg
    private data class X(val e: ExitNotice, override val at: Long) : Msg
    private class Actor(val m: Member, val story: Story, val finish: Long)

    private fun RaceBook.take(m: Msg) = when (m) { is F -> add(m.r, m.at); is C -> add(m.c); is S -> add(m.s, m.at); is Q -> add(m.q); is X -> add(m.e) }

    private fun messages(race: RaceConfig, a: Actor, rnd: Random): List<Msg> {
        val key = a.m.key; val dur = a.finish - race.startAt; val out = mutableListOf<Msg>()
        val speed = if (rnd.nextInt(4) == 0) rnd.nextDouble(60.0, 250.0) else rnd.nextDouble(2.0, 38.0)
        val meters = (speed * dur / 1000).coerceIn(2_000.0, 3_000_000.0); val angle = rnd.nextDouble(6.28)
        fun place(t: Long): Stop { val left = meters * (1 - ((t - race.startAt).toDouble() / dur).coerceIn(0.0, 1.0)); return off(race.finish, left * Math.sin(angle) * .3, left * Math.cos(angle)) }
        fun gps(t: Long, s: Stop = place(t)) = fix(t, off(s, rnd.asJavaRandom().nextGaussian() * 4, rnd.asJavaRandom().nextGaussian() * 4), 8f)
        val step = maxOf(15_000L, dur / 400); var trail = generateSequence(race.startAt) { it + step }.takeWhile { it < a.finish - 15_000 }.map { gps(it) }.toList() + gps(a.finish - 15_000)
        var gap = 15_000L; // a real phone records every 15 seconds; only some points are simulated
         var target = race.finish; var phone = a.m.phone; var mock = false
        fun near(t: Long) = minOf(t + rnd.nextLong(1_000, 3 * H), race.reportsClose)
        val half = race.startAt + dur / 2; val from = generateSequence(race.startAt) { it + maxOf(900_000L, dur / 20) }.takeWhile { it < a.finish }.toList()
        fun checkIns(until: Long, p: String = a.m.phone) = from.filter { it <= until }.forEach { out += C(CheckIn("c-$key-$it", key, p, gps(it)), it) }
        var received = near(a.finish)
        when (a.story) {
            Story.HONEST -> checkIns(a.finish)
            Story.GAP_NO_SIGNAL -> { checkIns(half); trail = trail.filter { it.time < half || it.time > half + 360_000 }; gap = 360_001 }
            Story.QUIT -> { checkIns(half); out += Q(QuitNotice("q-$key", key, phone), half); return out }
            Story.SILENT -> { checkIns(half); return out }
            Story.TEXT_TOO_LATE -> received = race.reportsClose + rnd.nextLong(1, H)
            Story.ARRIVED_TOO_LATE -> received = race.reportsClose
            Story.FAKE_LOCATION -> mock = true
            Story.WRONG_PLACE -> target = off(race.finish, 0.0, 90.0)
            Story.TELEPORT -> { checkIns(half); trail = trail.map { if (it.time < half) it else gps(it.time, race.finish) }.let { t -> t.map { if (it.time < half) it.copy(lat = it.lat.coerceIn(-80.0, 80.0), lon = ((it.lon + 180 + 540) % 360) - 180) else it } } }
            Story.FRIENDS_PHONE -> { checkIns(half); phone = "friend" }
            Story.SWAP_NEARBY, Story.OLD_PHONE_FINISHED_THEN_DIED -> {
                val end = a.story == Story.OLD_PHONE_FINISHED_THEN_DIED; checkIns(if (end) a.finish else half)
                val t = if (end) a.finish + 600_000 else from.last { it <= half } + 1_000
                out += S(SwapRequest("s-$key", key, "$key-new", gps(t)), t + 1); if (!end) phone = "$key-new"
            }
            Story.SWAP_AFTER_FLIGHT, Story.FRIEND_SWAP -> {
                checkIns(race.startAt); val t = race.startAt + 1000
                out += S(SwapRequest("s-$key", key, "$key-new", gps(t, off(place(race.startAt), 60 * Geo.MILE, 0.0))), t); phone = "$key-new"
                trail = trail.filter { it.time > t + 1_200_000 }; gap = 1_300_000
            }
            Story.BACKDATED_SWAP -> { checkIns(half); out += S(SwapRequest("s-$key", key, "$key-new", gps(race.startAt - 1, race.finish)), half); phone = "$key-new" }
        }
        val arrival = Arrival(fix(a.finish, target, mock = false), fix(a.finish + 1000, target))
        val hide = a.story == Story.HONEST && rnd.nextBoolean(); if (hide) trail = SafetyRules.hideStart(trail, a.finish, rnd.nextDouble() to rnd.nextDouble())
        val thin = Trails.thin(trail, Rules.TRAIL_POINTS)
        out += F(FinishReport("f-$key", key, phone, arrival, thin, gap, mock, hide), received)
        return out
    }

    private data class Answer(val place: Int, val pot: Long, val ties: Int, val time: Long)
    /** The answer key. Counts places by comparing every pair of teams, unlike the engine's queue. */
    private fun answerKey(race: RaceConfig, teams: List<Team>, valid: Map<String, Long>, exits: Map<String, Long>): Map<String, Answer> {
        val time = teams.associate { t -> t.id to t.members.mapNotNull { valid[it.key] }.sorted().getOrNull((race.mustFinish ?: t.members.size) - 1) }.filter { (t, x) -> x != null && x <= (exits[t] ?: Long.MAX_VALUE) }.mapValues { it.value!! }
        val leaders = mutableListOf<Long>(); for (x in time.values.toSortedSet()) if (leaders.isEmpty() || x > leaders.last() + 10_000) leaders += x
        return time.mapValues { (_, x) ->
            val lead = leaders.last { it <= x }; val before = time.values.count { it < lead }; val same = time.values.count { it in lead..lead + 10_000 }
            Answer(before + 1, race.prizes.drop(before).take(same).sum(), same, x - race.startAt)
        }
    }

    @Test fun tenThousandRaces() {
        val rnd = Random(System.getenv("SIM_SEED")?.toInt() ?: 20261231); val seen = HashMap<Story, Int>(); var racers = 0; var ties = 0; var falseAlarms = 0; var early = 0; var out = 0; var checked = 0
        repeat(10_000) { n ->
            val size = listOf(1, 1, 2, 3, 4, 6)[rnd.nextInt(6)]; val hours = listOf(1L, 6, 24, 48, 168)[rnd.nextInt(5)]
            val fin = Stop(rnd.nextDouble(-65.0, 65.0), if (rnd.nextInt(5) == 0) listOf(179.99, -179.99).random(rnd) else rnd.nextDouble(-180.0, 180.0))
            val race = RaceConfig("r$n", "Race", "org", T0 + rnd.nextLong(0, 400) * 86_400_000, hours * H, listOf(fin), size,
                if (size > 1 && rnd.nextBoolean()) rnd.nextInt(1, size + 1) else null, List(rnd.nextInt(0, 5)) { rnd.nextLong(1, 50_000) }.sortedDescending())
            assertEquals(emptyList<String>(), race.problems())
            val book0 = Rosters(race); var id = 0
            repeat(rnd.nextInt(1, 9)) { t -> repeat(rnd.nextInt(1, size + 1)) { i -> val m = Member("p${id++}", "P", "phone$id"); if (i == 0) book0.create("t$t", "T$t", m) else book0.join("t$t", m) } }
            val teams = book0.lock(); val times = mutableListOf<Long>()
            val actors = teams.flatMap { it.members }.map { m ->
                val s = if (rnd.nextInt(10) < 6) Story.HONEST else Story.entries.random(rnd)
                val last = race.deadline; var f = if (times.isNotEmpty() && rnd.nextInt(3) == 0) times.random(rnd) + listOf(0L, 1, 9_999, 10_000, 10_001, -9_999, -10_000, -10_001).random(rnd) else rnd.nextLong(race.startAt + 40 * 60_000, last + 1)
                f = f.coerceIn(race.startAt + 40 * 60_000, last); if (s == Story.ARRIVED_TOO_LATE) f = last + rnd.nextLong(1, H)
                if (s.counts) times += f; seen.merge(s, 1, Int::plus); racers++; Actor(m, s, f)
            }
            val who = actors.associateBy { it.m.key }
            val exits = teams.filter { rnd.nextInt(12) == 0 }.associate { it.id to rnd.nextLong(race.startAt, race.deadline) }; out += exits.size
            val msgs = (actors.flatMap { messages(race, it, rnd) } + exits.map { (t, at) -> X(ExitNotice("x$t", t, at), at) }).sortedBy { it.at }
            fun organizer(b: RaceBook, now: Long): Standings {
                for (round in 1..3) b.standings(now).reviews.forEach { r ->
                    val a = who.getValue(r.racer)
                    if (r.id.startsWith("f-")) when (a.story) {
                        Story.FAKE_LOCATION, Story.TELEPORT -> assertTrue("$n ${a.story} not flagged", r.reasons.isNotEmpty())
                        Story.HONEST, Story.SWAP_NEARBY -> if (r.reasons.isNotEmpty()) { falseAlarms++; if (falseAlarms < 5) println("ALARM $n ${a.story} ${r.reasons}") }
                        Story.TEXT_TOO_LATE, Story.ARRIVED_TOO_LATE, Story.WRONG_PLACE, Story.FRIENDS_PHONE, Story.FRIEND_SWAP, Story.BACKDATED_SWAP ->
                            fail("$n ${a.story} should never reach the organizer") // the engine must refuse these alone
                        else -> {}
                    }
                    b.decide(r.id, a.story.counts)
                }
                return b.standings(now)
            }
            val valid = actors.filter { it.story.counts }.associate { it.m.key to it.finish }; val key = answerKey(race, teams, valid, exits); val end = race.reportsClose + 1
            fun verify(s: Standings, label: String) {
                assertEquals("$n $label", RaceState.FINAL, s.state); assertEquals(teams.size, s.rows.size)
                for (r in s.rows) { val k = key[r.team.id]
                    assertEquals("$n $label ${r.team.id} place", k?.place, r.place); assertEquals(k?.time, r.timeMs); assertEquals(if (k == null) TeamState.OUT else TeamState.FINISHED, r.state)
                    if (k != null) assertTrue(abs(r.prize - k.pot.toDouble() / k.ties) < 1); if (k != null && k.ties > 1) ties++
                    val paid = s.payments.filter { p -> r.team.members.any { it.key == p.racer.key } }.map { it.cents }; assertEquals(r.prize, paid.sum())
                    if (paid.isNotEmpty() && paid.size == r.team.members.size) assertTrue(paid.max() - paid.min() <= 1)
                }
                assertEquals(race.prizes.take(key.size).sum(), s.payments.sumOf { it.cents })
            }
            // In order, checking along the way that a race declared final early really was final.
            val live = RaceBook(race, teams); var finalEarly: Standings? = null
            msgs.forEachIndexed { i, m -> live.take(m); if (finalEarly == null && (m is F || m is Q) && rnd.nextInt(4) == 0 && i > msgs.size / 2) { checked++; organizer(live, m.at).let { if (it.state == RaceState.FINAL && m.at < race.reportsClose) { finalEarly = it; early++ } } } }
            organizer(live, end).let { verify(it, "in order"); finalEarly?.let { e -> assertEquals("$n changed after final", e.rows, it.rows) } }
            // The same messages shuffled and repeated must give the same answer.
            val mixed = RaceBook(race, teams); (msgs + msgs.shuffled(rnd).take(msgs.size / 3)).shuffled(rnd).forEach { mixed.take(it) }
            organizer(mixed, end).let { verify(it, "shuffled"); assertEquals(live.standings(end).rows, it.rows); assertEquals(live.standings(end).payments, it.payments) }
        }
        println("SIM races=10000 racers=$racers revealed teams=$out tied teams=$ties final before closing=$early falseAlarms=$falseAlarms"); println("SIM stories=${seen.toSortedMap()}")
        assertEquals(0, falseAlarms); assertTrue(Story.entries.all { seen.getValue(it) > 500 })
    }

    /** Noisy GPS on a drive in, a walk in, and a drive past. */
    @Test fun arrivalWithNoisyGps() {
        val rnd = Random(5); val g = rnd.asJavaRandom(); var missed = 0; val err = mutableListOf<Double>(); var wrong = 0
        repeat(6_000) { n ->
            val mode = n % 3; val speed = if (mode == 1) rnd.nextDouble(1.0, 2.0) else rnd.nextDouble(8.0, 30.0); val fin = Stop(rnd.nextDouble(-65.0, 65.0), rnd.nextDouble(-180.0, 180.0))
            val race = RaceConfig("r", "R", "o", T0, 48 * H, listOf(fin)); val side = if (mode == 2) rnd.nextDouble(120.0, 400.0) else rnd.nextDouble(0.0, 15.0); val d = ArrivalDetector(race); val sigma = rnd.nextDouble(2.0, 9.0)
            var x = if (n % 2 == 0) 26_000.0 else 4_000.0; var t = T0 + H; var bx = 0.0; var by = 0.0
            val entry = t + ((x - Math.sqrt(maxOf(0.0, 2500 - side * side))) / speed * 1000).toLong()
            while (t < T0 + H + (30_000 / speed * 1000).toLong() + 60_000 && d.arrival == null) {
                bx = .9 * bx + .44 * sigma * g.nextGaussian(); by = .9 * by + .44 * sigma * g.nextGaussian() // GPS error drifts, it doesn't jump
                val lost = mode == 0 && x in 300.0..900.0 // tunnel
                if (!lost) d.add(fix(t, off(fin, side + by, x + bx), (sigma * 1.5).toFloat()))
                val s = Finish.secondsBetweenFixes(Math.hypot(x, side)); t += s * 1000L; x -= speed * s; if (mode != 2) x = maxOf(x, 0.0)
            }
            val a = d.arrival; if (mode == 2) { if (a != null) wrong++ } else if (a == null) missed++ else err += abs(a.at - entry) / 1000.0
        }
        err.sort(); println("GPS arrivals=${err.size} missed=$missed false=$wrong error typical=${err[err.size / 2]}s 99%=${err[(err.size * .99).toInt()]}s worst=${err.last()}s")
        assertEquals(0, missed); assertEquals(0, wrong)
    }
}
