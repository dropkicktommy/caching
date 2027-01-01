package caching.race

import caching.core.Fix
import caching.core.Geo
import kotlinx.serialization.Serializable
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.roundToLong

/** Starting values from the plan, to tune in beta. Times are GPS milliseconds. */
object Rules {
    const val FORMAT = 1
    const val ARRIVAL_METERS = 50.0
    const val MAX_ACCURACY_METERS = 30f
    const val PAIR_WINDOW_MS = 120_000L
    const val TIE_MS = 10_000L
    const val REPORT_WINDOW_MS = 2 * 3_600_000L
    const val TRAIL_POINTS = 100
    const val GAP_FLAG_MS = 5 * 60_000L
    const val CLOCK_SLACK_MS = 5 * 60_000L
    /** 1,300 km/h: faster than any airliner, even with a strong tailwind. */
    const val MAX_SPEED_MPS = 361.0
}

@Serializable data class Stop(val lat: Double, val lon: Double) {
    /** Keeps the secret out of logs and error messages. */
    override fun toString() = "Stop(hidden)"
}

@Serializable data class RaceConfig(
    val id: String, val name: String, val organizer: String, val startAt: Long, val maxDurationMs: Long,
    val stops: List<Stop>, val maxTeamSize: Int = 1,
    /** How many members must finish. Null means everyone. */
    val mustFinish: Int? = null,
    /** Prize for each place, in cents. */
    val prizes: List<Long> = emptyList(), val format: Int = Rules.FORMAT,
    /** Where the dials point on the way. Sealed with the finish. */
    val decoys: List<Decoy> = emptyList(),
) {
    val deadline get() = startAt + maxDurationMs
    val reportsClose get() = deadline + Rules.REPORT_WINDOW_MS
    val finish get() = stops.last()
    fun needed(teamSize: Int) = mustFinish ?: teamSize

    fun problems(): List<String> = buildList {
        if (format > Rules.FORMAT) add("This race needs a newer version of spotQuest")
        if (format <= Rules.FORMAT && stops.size != 1) add("Set one finish")
        if (stops.any { it.lat !in -90.0..90.0 || it.lon !in -180.0..180.0 }) add("The finish isn't a real location")
        if (name.isBlank()) add("Name the race")
        if (maxDurationMs !in 60_000L..60L * 86_400_000) add("Max duration must be between 1 minute and 60 days")
        if (maxTeamSize !in 1..50) add("Team size must be between 1 and 50")
        if (mustFinish != null && mustFinish !in 1..maxTeamSize) add("Members who must finish can't be more than the team size")
        if (prizes.any { it <= 0 }) add("Every prize needs an amount")
        if (prizes.zipWithNext().any { (a, b) -> b > a }) add("A lower place can't pay more than a higher one")
    }
}

data class Needle(val bearing: Double, val meters: Double)

object Finish {
    /** Racers get this and nothing else: a direction and a distance. */
    fun needle(from: Fix, to: Stop) = Needle(Geo.bearing(from.lat, from.lon, to.lat, to.lon), distance(from, to))
    fun distance(f: Fix, s: Stop) = Geo.meters(f.lat, f.lon, s.lat, s.lon)

    /** Two significant digits, so a listing can't be used to draw an exact circle around the meeting point. */
    fun publicMiles(meters: Double): Long {
        val mi = meters / Geo.MILE
        if (mi < 10) return mi.roundToLong().coerceAtLeast(1)
        val step = 10.0.pow(floor(log10(mi)) - 1)
        return ((mi / step).roundToLong() * step).roundToLong()
    }

    /** Checks GPS often near the finish and rarely far away or while the racer isn't moving, to save battery. Motion ends [still] at once. */
    fun secondsBetweenFixes(meters: Double, still: Boolean = false) = when {
        meters < 300 -> 1
        still -> if (meters < 20_000) 60 else 120
        meters < 3_000 -> 1
        meters < 20_000 -> 5
        else -> 60
    }
}

@Serializable data class Arrival(val first: Fix, val second: Fix) { val at get() = first.time }

/** Watches the GPS and reports the moment a racer arrives. */
class ArrivalDetector(private val race: RaceConfig, private val radius: Double = Rules.ARRIVAL_METERS) {
    private var candidate: Fix? = null
    private var lastTime = Long.MIN_VALUE
    var arrival: Arrival? = null; private set

    fun add(f: Fix): Arrival? {
        if (arrival != null || f.time <= lastTime) return arrival
        lastTime = f.time
        if (f.time < race.startAt || f.accuracy > Rules.MAX_ACCURACY_METERS || f.mock) return null // says nothing useful either way
        if (Finish.distance(f, race.finish) > radius) { candidate = null; return null }
        val c = candidate
        if (c != null && f.time - c.time <= Rules.PAIR_WINDOW_MS) arrival = Arrival(c, f).takeIf { c.time <= race.deadline }
        else candidate = f
        return arrival
    }
    companion object {
        /** The organizer's phone repeats the arrival check instead of trusting the racer's phone. */
        fun isValid(a: Arrival, race: RaceConfig): Boolean {
            fun good(f: Fix) = !f.mock && f.accuracy <= Rules.MAX_ACCURACY_METERS && Finish.distance(f, race.finish) <= Rules.ARRIVAL_METERS
            return good(a.first) && good(a.second) && a.second.time - a.first.time in 1..Rules.PAIR_WINDOW_MS && a.at in race.startAt..race.deadline
        }
    }
}
