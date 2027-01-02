package caching.race

import caching.core.*
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.util.Base64

@Serializable enum class TimedType { KEY, CANCEL, FINISH, OUT, LEFT, FINAL }
@Serializable data class FinalRow(val name: String, val place: Int? = null, val timeMs: Long? = null, val cents: Long = 0)
/** What everyone in a race can read. KEY, CANCEL and FINAL count only from the organizer. */
@Serializable data class TimedNote(val type: TimedType, val key: String = "", val at: Long = 0, val rows: List<FinalRow> = emptyList(), val why: String = "", val from: String = "", val sentAt: Long = 0) { override fun toString() = "TimedNote($type)" }
/** What only two people can read: a racer's full report for the organizer, or a prize link for a winner. */
@Serializable data class Direct(val report: FinishReport? = null, val link: String = "", val from: String = "", val sentAt: Long = 0) { override fun toString() = "Direct(hidden)" }

data class TimedRow(val team: Team, val state: TeamState, val place: Int?, val timeMs: Long?, val done: Int, val need: Int)
/** The calendar entry for a race. It never holds the invite link, which a shared calendar would give away. */
data class CalendarEntry(val title: String, val begin: Long, val end: Long, val where: String, val notes: String)

/** A race with a start time, between phones. The organizer's own checks still decide the result. */
object Timed {
    private const val NOTE = 4914; private const val DIRECT = 4915; private const val KEEP = 75 * 86_400L
    /** The start signal goes out this early, so a dead battery or a bad signal at the last minute doesn't hold everyone up. The app keeps it locked until the start. */
    const val EARLY_MS = 30 * 60_000L
    private val json = Json { ignoreUnknownKeys = true }; private val e = Base64.getUrlEncoder().withoutPadding(); private val d = Base64.getUrlDecoder()

    fun seal(me: Identity, id: String, room: String, n: TimedNote, nowSeconds: Long) = me.sign(NOTE, listOf(listOf("t", id), listOf("expiration", "${nowSeconds + KEEP}")), e.encodeToString(RaceCipher(room.unhex()).seal(json.encodeToString(TimedNote.serializer(), n).toByteArray())), nowSeconds)
    fun read(s: SignedMessage, id: String, room: String): TimedNote? = if (s.kind != NOTE || s.tag("t") != id || !s.isValid()) null else try { json.decodeFromString(TimedNote.serializer(), String(RaceCipher(room.unhex()).open(d.decode(s.content)))).copy(from = s.pubkey, sentAt = s.createdAt).takeIf { it.rows.size <= 500 && it.why.length <= 200 } } catch (x: Exception) { null }
    fun direct(me: Identity, id: String, to: String, m: Direct, nowSeconds: Long) = me.sign(DIRECT, listOf(listOf("t", id), listOf("p", to), listOf("expiration", "${nowSeconds + KEEP}")), e.encodeToString(RaceCipher(me.shared(to)).seal(json.encodeToString(Direct.serializer(), m).toByteArray())), nowSeconds)
    /** A report has to be about the person who signed it. */
    fun direct(s: SignedMessage, me: Identity): Direct? = if (s.kind != DIRECT || s.tag("p") != me.pubkey || !s.isValid()) null else try { json.decodeFromString(Direct.serializer(), String(RaceCipher(me.shared(s.pubkey)).open(d.decode(s.content)))).copy(from = s.pubkey, sentAt = s.createdAt).takeIf { it.report == null || it.report.racer == s.pubkey && it.report.trail.size <= 400 } } catch (x: Exception) { null }

    /** Opens the finish, or null while it's still locked. Nothing here is shown before the start. */
    fun secret(i: Invite, organizer: String, notes: List<TimedNote>): Secret? = (listOf(i.timer) + notes.filter { it.type == TimedType.KEY && it.from == organizer }.map { it.key }).filter { it.isNotEmpty() }.firstNotNullOfOrNull { Quests.open(i, it) }
    fun cancelled(organizer: String, notes: List<TimedNote>) = notes.firstOrNull { it.type == TimedType.CANCEL && it.from == organizer }
    fun final(organizer: String, notes: List<TimedNote>) = notes.filter { it.type == TimedType.FINAL && it.from == organizer }.maxByOrNull { it.sentAt }

    /** Everyone who entered before the start, in the teams they picked. */
    fun teams(i: Invite, organizer: String, entries: List<Entry>) = Quests.teams(i, organizer, entries.filter { it.at * 1000 <= i.startAt })
    /** Standings from what the racers' own phones say. They're marked "not final" until the organizer has checked. */
    fun standings(i: Invite, organizer: String, entries: List<Entry>, notes: List<TimedNote>, now: Long): List<TimedRow> { val teams = teams(i, organizer, entries); val end = i.deadline + Rules.REPORT_WINDOW_MS
        val times = notes.filter { it.type == TimedType.FINISH && it.at in i.startAt..i.deadline && it.at / 1000 <= it.sentAt + 300 }.groupBy { it.from }.mapValues { (_, l) -> l.minOf { it.at } }; val left = notes.filter { it.type == TimedType.LEFT }.map { it.from }.toSet(); val out = notes.filter { it.type == TimedType.OUT }.groupBy { it.from }.mapValues { (_, l) -> l.minOf { it.at } }
        val rows = teams.map { t -> val need = i.must ?: t.members.size; val done = t.members.mapNotNull { times[it.key] }.sorted(); val end0 = t.members.mapNotNull { out[it.key] }.minOrNull(); val last = done.getOrNull(need - 1); val still = t.members.count { it.key !in times && it.key !in left }
            when { last != null && (end0 == null || last <= end0) -> TimedRow(t, TeamState.FINISHED, null, last - i.startAt, done.size, need); end0 != null || done.size + still < need || now > end -> TimedRow(t, TeamState.OUT, null, null, done.size, need); else -> TimedRow(t, TeamState.RACING, null, null, done.size, need) } }
        val placed = ArrayList<TimedRow>(); val queue = ArrayDeque(rows.filter { it.state == TeamState.FINISHED }.sortedWith(compareBy({ it.timeMs }, { it.team.id })))
        while (queue.isNotEmpty()) { val lead = queue.first().timeMs!!; val place = placed.size + 1; while (queue.isNotEmpty() && queue.first().timeMs!! - lead <= Rules.TIE_MS) placed += queue.removeFirst().copy(place = place) }
        return placed + rows.filter { it.state == TeamState.RACING }.sortedByDescending { it.done } + rows.filter { it.state == TeamState.OUT } }

    /** The organizer's own book: reports checked in full, with the answers given so far. */
    fun book(q: MyQuest, organizer: String, entries: List<Entry>, reports: List<Direct>, notes: List<TimedNote>, answers: Map<String, Boolean>, now: Long): Standings { val teams = teams(q.invite, organizer, entries); val b = RaceBook(q.config(organizer), teams)
        reports.forEach { r -> r.report?.let { b.add(it, r.sentAt * 1000) } }; for (n in notes) { val t = teams.firstOrNull { t -> t.members.any { it.key == n.from } } ?: continue; if (n.type == TimedType.LEFT) b.add(QuitNotice("left-${n.from}", n.from, "")); if (n.type == TimedType.OUT) b.add(ExitNotice("out-${n.from}", t.id, n.at)) }
        answers.forEach { (id, yes) -> b.decide(id, yes) }; return b.standings(now) }

    /** Starts at the meeting time when there's a meeting point, because that's when a racer has to be somewhere. */
    fun calendar(i: Invite, time: (Long) -> String): CalendarEntry { val m = i.meet; val begin = if (m != null && m.at < i.startAt) m.at else i.startAt; val end = if (i.maxMs > 7 * 86_400_000L) i.startAt + 86_400_000L else i.deadline
        val where = if (m == null) "" else m.address.ifBlank { if (m.lat != null) "%.5f,%.5f".format(java.util.Locale.US, m.lat, m.lon) else m.name }
        return CalendarEntry(i.name, begin, end, where, buildList { if (m != null) { add("Meet at ${m.name}, ${time(m.at)}."); if (m.how.isNotBlank()) add(m.how) }; add("Race starts ${time(i.startAt)} and ends by ${time(i.deadline)}."); add("Open spotQuest before the start. The finish is a secret until then."); if (i.by.isNotBlank()) add("Organized by ${i.by}.") }.joinToString("\n")) }
}

/** A racer's trail and arrival, kept as the race goes so nothing is lost if the phone restarts. */
@Serializable data class Run(val trail: String = "", val gapMs: Long = 0, val mock: Boolean = false, val arrival: Arrival? = null, val sent: Boolean = false, val stage: Int = 0, val from: List<Double> = emptyList())
class RunRecorder(private val race: RaceConfig, saved: Run) { private val trail = ArrayList(if (saved.trail.isEmpty()) emptyList() else Trails.unpack(saved.trail)); private var gap = saved.gapMs; private var mock = saved.mock; private val detector = ArrivalDetector(race); private var heard = trail.lastOrNull()?.time ?: 0L
    var arrival = saved.arrival; private set
    /** True at the moment of arrival. */
    fun add(f: Fix): Boolean { if (f.time < race.startAt) return false; if (f.mock) { mock = true; return false }; if (arrival != null) return false
        if (heard > 0) gap = maxOf(gap, f.time - heard) else gap = maxOf(gap, f.time - race.startAt); heard = maxOf(heard, f.time); val p = trail.lastOrNull(); if (p == null || f.time - p.time >= 20_000) trail += f.copy(accuracy = 0f, high = null, sea = null)
        val a = detector.add(f) ?: return false; arrival = a; if (trail.last().time < a.first.time) trail += a.first; return true }
    fun save(r: Run) = r.copy(trail = Trails.pack(trail), gapMs = gap, mock = mock, arrival = arrival)
    /** Results wait until the racer is a mile away, so nobody else learns where the finish is from who's standing there. */
    fun maySend(latest: Fix?, now: Long, quick: Boolean) = arrival != null && (quick || now > race.deadline || latest != null && SafetyRules.maySendResult(race, arrival!!, latest))
    fun report(id: String, racer: String, nudge: Pair<Double, Double>): FinishReport { val a = arrival!!; val kept = SafetyRules.hideStart(trail, a.at, nudge); return FinishReport(id, racer, "", a, Trails.thin(kept, Rules.TRAIL_POINTS), gap, mock, kept.size < trail.size) }
}
