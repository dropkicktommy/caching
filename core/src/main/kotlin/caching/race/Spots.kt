package caching.race

import caching.core.Fix
import caching.core.Geo
import caching.core.Trails
import kotlinx.serialization.Serializable
import java.time.Instant
import java.time.ZoneOffset

@Serializable enum class Place(val text: String) { PUBLIC("Public place"), REMOTE("Remote spot") }

/** Proof that the organizer stood at the finish. It travels sealed with the finish, and racers' phones check it at the start. */
@Serializable data class Visit(val fixes: List<Fix>) {
    val at get() = fixes.maxOf { it.time }
    override fun toString() = "Visit(hidden)"
}

/** A finish the organizer recorded in person. It stays on the organizer's phone. */
@Serializable data class Spot(
    val id: String, val name: String, val stop: Stop, val accuracy: Float, val visit: Visit,
    val place: Place, val wayIn: String = "", val lastStretch: String = "", val safeHours: String = "Any hour", val details: Details = Details(),
) {
    override fun toString() = "Spot($id)"
    fun usableAt(time: Long) = !Visits.expired(visit.at, time)
}

object Visits {
    const val STILL_MS = 30_000L
    const val MIN_FIXES = 8
    const val MAX_PAUSE_MS = 10_000L
    const val STILL_METERS = 15.0
    const val MONTHS = 6L

    /** Places close, flood and get fenced off, so a visit counts for six months. */
    fun expired(visitedAt: Long, at: Long) = expiresAt(visitedAt) <= at
    fun expiresAt(visitedAt: Long) = Instant.ofEpochMilli(visitedAt).atOffset(ZoneOffset.UTC).plusMonths(MONTHS).toInstant().toEpochMilli()

    fun center(f: List<Fix>): Stop {
        // Averaged as offsets from the first fix, so a spot on the 180 degree line doesn't average to the other side of the world.
        val o = f.first(); fun turn(d: Double) = (d + 540) % 360 - 180
        return Stop(o.lat + f.map { it.lat - o.lat }.average(), turn(o.lon + f.map { turn(it.lon - o.lon) }.average()))
    }
    private fun good(f: Fix) = !f.mock && f.accuracy <= Rules.MAX_ACCURACY_METERS

    /** Each racer's phone runs this when the finish is unsealed. Anything but null means the race can't be trusted. */
    fun problem(race: RaceConfig, v: Visit?): String? {
        if (v == null || v.fixes.isEmpty()) return "The organizer never recorded this finish in person"
        val f = v.fixes.sortedBy { it.time }; val c = center(f)
        return when {
            f.any { !good(it) } -> "The finish was recorded with a fake or weak location"
            f.size < MIN_FIXES || f.last().time - f.first().time < STILL_MS || f.zipWithNext().any { (a, b) -> b.time - a.time !in 1..MAX_PAUSE_MS } -> "The visit to the finish was too short"
            f.any { Finish.distance(it, c) > maxOf(STILL_METERS, it.accuracy.toDouble()) } -> "The organizer was moving when the finish was recorded"
            Finish.distance(Fix(0, c.lat, c.lon, 0f), race.finish) > STILL_METERS -> "The finish isn't where the organizer stood"
            f.last().time > race.startAt -> "The finish was recorded after the start"
            expired(f.last().time, race.startAt) -> "The organizer's visit is over 6 months old"
            else -> null
        }
    }
}

enum class RecordStep(val text: String) {
    WAITING("Waiting for GPS"), WEAK("GPS is weak here. Try a clearer view of the sky."), MOVED("Stand still to start again"),
    FAKE("Turn off the fake-location app"), RECORDING("Hold still"), DONE("Location locked"),
}

/** Watches the GPS until the organizer has stood in one place long enough. */
class SpotRecorder {
    private val fixes = mutableListOf<Fix>()
    var step = RecordStep.WAITING; private set
    val progress: Float get() = when {
        step == RecordStep.DONE -> 1f
        fixes.size < 2 -> 0f
        else -> minOf((fixes.last().time - fixes.first().time).toFloat() / Visits.STILL_MS, fixes.size.toFloat() / Visits.MIN_FIXES, .99f)
    }
    val visit get() = if (step == RecordStep.DONE) Visit(fixes.toList()) else null
    val stop get() = visit?.let { Visits.center(it.fixes) }
    val accuracy get() = fixes.map { it.accuracy }.average().toFloat()

    fun add(f: Fix): RecordStep {
        if (step == RecordStep.DONE) return step
        if (f.mock) { fixes.clear(); step = RecordStep.FAKE; return step }
        if (f.accuracy > Rules.MAX_ACCURACY_METERS) { if (fixes.isEmpty()) step = RecordStep.WEAK; return step }
        if (fixes.isNotEmpty() && f.time <= fixes.last().time) return step
        if (fixes.isNotEmpty() && f.time - fixes.last().time > Visits.MAX_PAUSE_MS) fixes.clear()
        fixes += f
        val c = Visits.center(fixes)
        if (fixes.any { Finish.distance(it, c) > maxOf(Visits.STILL_METERS, it.accuracy.toDouble()) }) { fixes.clear(); fixes += f; step = RecordStep.MOVED; return step }
        val done = fixes.size >= Visits.MIN_FIXES && fixes.last().time - fixes.first().time >= Visits.STILL_MS
        // One fix after moving isn't enough to say the person has stopped.
        step = if (done) RecordStep.DONE else if (step == RecordStep.MOVED && fixes.size < 3) RecordStep.MOVED else RecordStep.RECORDING
        return step
    }
}
