package caching.race

enum class TeamState { FINISHED, RACING, OUT }
enum class RaceState { NOT_STARTED, PROVISIONAL, NEEDS_REVIEW, FINAL }

data class Row(val team: Team, val state: TeamState, val place: Int?, val timeMs: Long?, val prize: Long)
data class Payment(val racer: Member, val team: String, val place: Int, val cents: Long)
data class Review(val id: String, val racer: String, val reasons: List<String>)
data class Standings(val state: RaceState, val rows: List<Row>, val payments: List<Payment>, val reviews: List<Review>, val rejected: Map<String, String>)

/**
 * The organizer's record of one race. It stores what arrives and works out the standings from scratch each time,
 * so late, repeated or out-of-order messages can't change the outcome.
 */
class RaceBook(val race: RaceConfig, private val teams: List<Team>) {
    private val finishes = LinkedHashMap<String, Pair<FinishReport, Long>>()
    private val checkIns = LinkedHashMap<String, CheckIn>()
    private val swaps = LinkedHashMap<String, Pair<SwapRequest, Long>>()
    private val quits = LinkedHashMap<String, QuitNotice>()
    private val exits = HashMap<String, Long>()
    private val decisions = HashMap<String, Boolean>()
    private val racers = teams.flatMap { it.members }.associateBy { it.key }

    fun add(r: FinishReport, receivedAt: Long) { val old = finishes[r.id]; if (old == null || receivedAt < old.second) finishes[r.id] = r to receivedAt }
    fun add(c: CheckIn) { checkIns.putIfAbsent(c.id, c) }
    fun add(s: SwapRequest, receivedAt: Long) { val old = swaps[s.id]; if (old == null || receivedAt < old.second) swaps[s.id] = s to receivedAt }
    fun add(q: QuitNotice) { quits.putIfAbsent(q.id, q) }
    fun add(e: ExitNotice) { exits.merge(e.team, e.at, ::minOf) }
    /** The organizer's answer for a finish report or a phone swap. */
    fun decide(id: String, allow: Boolean) { decisions[id] = allow }

    /** Which phone counted for this racer, and until when. */
    private class Phones(val history: List<Pair<String, Long>>, val waiting: List<Review>) {
        val current get() = history.last().first
        fun countedAt(phone: String, time: Long) = history.indices.any { i ->
            history[i].first == phone && time >= history[i].second && (i == history.lastIndex || time < history[i + 1].second)
        }
    }
    private fun checkInsOf(m: Member, p: Phones) = checkIns.values.filter { it.racer == m.key && !it.fix.mock && p.countedAt(it.phone, it.fix.time) }
    private fun phonesOf(m: Member): Phones {
        val history = mutableListOf(m.phone to Long.MIN_VALUE); val waiting = mutableListOf<Review>(); var used = 0
        for ((s, at) in swaps.values.filter { it.first.racer == m.key }.sortedWith(compareBy({ it.first.fix.time }, { it.first.id }))) {
            val mine = checkInsOf(m, Phones(history, waiting))
            val v = Swaps.judge(race, mine, s, at, used)
            when {
                v == SwapVerdict.AUTOMATIC || decisions[s.id] == true -> { history += s.newPhone to s.fix.time; if (s.fix.time >= race.startAt) used++ }
                decisions[s.id] == null -> waiting += Review(s.id, m.key, listOf(v.text))
            }
        }
        return Phones(history, waiting)
    }

    fun standings(now: Long): Standings {
        val reviews = mutableListOf<Review>(); val rejected = linkedMapOf<String, String>()
        val finishedAt = HashMap<String, Long>(); val done = HashSet<String>(); val undecided = HashSet<String>()

        for ((key, m) in racers) {
            val phones = phonesOf(m); reviews += phones.waiting
            val good = mutableListOf<Triple<FinishReport, Long, Set<Flag>>>()
            for ((r, at) in finishes.values.filter { it.first.racer == key }) {
                val no = when {
                    !ArrivalDetector.isValid(r.arrival, race) -> "The arrival doesn't check out"
                    at > race.reportsClose -> "Received after reporting closed"
                    decisions[r.id] == false -> { done += key; "Turned down by the organizer" }
                    !phones.countedAt(r.phone, r.arrival.at) ->
                        if (phones.waiting.isNotEmpty()) { undecided += key; "Waiting for the phone change decision" } else "Sent from a phone that isn't in this race"
                    else -> null
                }
                if (no != null) { rejected[r.id] = no; continue }
                good += Triple(r, at, Checks.flags(r, race, at, checkInsOf(m, phones)) + if (r.phone != phones.current) setOf(Flag.OLD_PHONE) else emptySet())
            }
            if (good.isNotEmpty()) {
                val best = good.minWith(compareBy({ it.first.arrival.at }, { it.first.id }))
                val flags = best.third + if (good.any { it.first.arrival.at != best.first.arrival.at }) setOf(Flag.TWO_ANSWERS) else emptySet()
                finishedAt[key] = best.first.arrival.at; done += key
                if (decisions[best.first.id] != true) reviews += Review(best.first.id, key, flags.map { it.text })
            } else if (quits.values.any { it.racer == key && it.phone == phones.current }) done += key
        }

        val closed = now >= race.reportsClose
        val unplaced = teams.map { t ->
            val need = race.needed(t.members.size); val times = t.members.mapNotNull { finishedAt[it.key] }.sorted()
            val still = t.members.count { it.key !in finishedAt && (it.key in undecided || !closed && it.key !in done) }
            val exit = exits[t.id]
            when {
                // A team that had already finished keeps its place.
                exit != null && (times.size < need || times[need - 1] > exit) -> Row(t, TeamState.OUT, null, null, 0)
                times.size >= need -> Row(t, TeamState.FINISHED, null, times[need - 1] - race.startAt, 0)
                times.size + still >= need -> Row(t, TeamState.RACING, null, null, 0)
                else -> Row(t, TeamState.OUT, null, null, 0)
            }
        }
        val placed = mutableListOf<Row>()
        val queue = ArrayDeque(unplaced.filter { it.state == TeamState.FINISHED }.sortedWith(compareBy({ it.timeMs }, { it.team.id })))
        while (queue.isNotEmpty()) {
            // A tie is measured from the first team in it, so a string of close finishes can't chain into one big tie.
            val lead = queue.first().timeMs!!; val tied = mutableListOf<Row>()
            while (queue.isNotEmpty() && queue.first().timeMs!! - lead <= Rules.TIE_MS) tied += queue.removeFirst()
            val place = placed.size + 1
            val pot = (place until place + tied.size).sumOf { race.prizes.getOrElse(it - 1) { 0L } }
            split(pot, tied.size).forEachIndexed { i, c -> placed += tied[i].copy(place = place, prize = c) }
        }
        val rows = placed + unplaced.filter { it.state == TeamState.RACING } + unplaced.filter { it.state == TeamState.OUT }
        val payments = placed.filter { it.prize > 0 }.flatMap { r ->
            split(r.prize, r.team.members.size).mapIndexed { i, c -> Payment(r.team.members[i], r.team.name, r.place!!, c) }.filter { it.cents > 0 }
        }
        val state = when {
            now < race.startAt -> RaceState.NOT_STARTED
            !closed && racers.keys.any { it !in done && it !in undecided } -> RaceState.PROVISIONAL
            reviews.isNotEmpty() -> RaceState.NEEDS_REVIEW
            else -> RaceState.FINAL
        }
        // Nobody is paid until the standings are final.
        return Standings(state, rows, if (state == RaceState.FINAL) payments else emptyList(), reviews, rejected)
    }

    companion object {
        /** Even shares that always add up; any leftover cents go to the first names on the list. */
        fun split(cents: Long, ways: Int): List<Long> = List(ways) { cents / ways + if (it < cents % ways) 1 else 0 }
    }
}
