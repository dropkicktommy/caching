package caching.race

import caching.core.Fix
import caching.core.Geo
import kotlinx.serialization.Serializable

/** What a racer's phone sends at the finish. */
@Serializable data class FinishReport(
    val id: String, val racer: String, val phone: String, val arrival: Arrival,
    /** Thinned for sending; the full trail stays on the racer's phone in case of a dispute. */
    val trail: List<Fix>, val longestGapMs: Long, val mockSeen: Boolean,
    /** The area around the racer's starting point was left out. */
    val startHidden: Boolean = false,
)

enum class Flag(val text: String) {
    FAKE_LOCATION("A fake-location app was on during the race"),
    IMPOSSIBLE_SPEED("Moved faster than an airliner"),
    TRAIL_GAP("The GPS trail has a gap over 5 minutes"),
    TRAIL_MISMATCH("The trail doesn't lead to the finish"),
    NO_TRAIL("No GPS trail was sent"),
    CLOCK("The finish time is later than the time it was received"),
    TWO_ANSWERS("This racer sent two different finish times"),
    OLD_PHONE("Sent from the phone used before a swap"),
}

object Checks {
    /** Reasons for the organizer to take a closer look. None of them rejects a result alone. */
    fun flags(r: FinishReport, race: RaceConfig, receivedAt: Long, checkIns: List<CheckIn> = emptyList()): Set<Flag> = buildSet {
        val t = r.trail
        if (r.mockSeen || t.any { it.mock }) add(Flag.FAKE_LOCATION)
        if (r.arrival.at > receivedAt + Rules.CLOCK_SLACK_MS) add(Flag.CLOCK)
        // Check-ins were sent during the race, so a trail made up afterwards has to agree with them.
        val path = (t + checkIns.map { it.fix }.filter { it.time <= r.arrival.at } + r.arrival.first).sortedBy { it.time }
        if (path.zipWithNext().any { (a, b) -> tooFast(a, b) }) add(Flag.IMPOSSIBLE_SPEED)
        if (t.isEmpty()) { add(Flag.NO_TRAIL); return@buildSet }
        val whole = t.size < Rules.TRAIL_POINTS && !r.startHidden // not thinned, so its gaps can be measured directly
        val gap = if (whole) t.zipWithNext { a, b -> b.time - a.time }.maxOrNull() ?: 0 else 0
        if (maxOf(r.longestGapMs, gap) > Rules.GAP_FLAG_MS) add(Flag.TRAIL_GAP)
        else if (!r.startHidden && t.first().time > race.startAt + Rules.GAP_FLAG_MS || r.arrival.at - t.last().time > Rules.GAP_FLAG_MS) add(Flag.TRAIL_MISMATCH)
        if (t.zipWithNext().any { (a, b) -> b.time <= a.time } || t.last().time > r.arrival.second.time) add(Flag.TRAIL_MISMATCH)
    }
    private fun tooFast(a: Fix, b: Fix): Boolean {
        val m = Geo.meters(a, b) - a.accuracy - b.accuracy - 50 // ordinary GPS scatter
        val s = (b.time - a.time) / 1000.0
        return m > 0 && (s <= 0 || m / s > Rules.MAX_SPEED_MPS)
    }
}

@Serializable data class CheckIn(val id: String, val racer: String, val phone: String, val fix: Fix)
@Serializable data class SwapRequest(val id: String, val racer: String, val newPhone: String, val fix: Fix)
@Serializable data class QuitNotice(val id: String, val racer: String, val phone: String)

enum class SwapVerdict(val text: String) {
    AUTOMATIC("Allowed automatically"), TOO_FAR("Too far from the last check-in"), NO_CHECK_IN("No check-in to compare with"),
    SECOND_SWAP("Already changed phones once"), FAKE_LOCATION("The new phone is using a fake location"),
}

object Swaps {
    fun judge(race: RaceConfig, checkIns: List<CheckIn>, s: SwapRequest, receivedAt: Long, earlierSwaps: Int): SwapVerdict {
        if (s.fix.mock) return SwapVerdict.FAKE_LOCATION
        // Before the start nothing is at stake. It must also arrive by then, or a mid-race swap could be backdated.
        if (s.fix.time < race.startAt) return if (receivedAt < race.startAt) SwapVerdict.AUTOMATIC else SwapVerdict.NO_CHECK_IN
        if (earlierSwaps > 0) return SwapVerdict.SECOND_SWAP
        val seen = checkIns.filter { it.fix.time in race.startAt..s.fix.time }
        val first = seen.minByOrNull { it.fix.time } ?: return SwapVerdict.NO_CHECK_IN
        val last = seen.maxBy { it.fix.time }
        // Measured the way the dials measure it, so being allowed or refused says nothing about the real finish.
        val limit = Geo.swapLimitMeters(Pointer(race.decoys, race.finish).aim(first.fix).meters)
        return if (Geo.meters(last.fix, s.fix) <= limit) SwapVerdict.AUTOMATIC else SwapVerdict.TOO_FAR
    }
}
