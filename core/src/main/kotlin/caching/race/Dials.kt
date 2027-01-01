package caching.race

import caching.core.Fix
import caching.core.Geo
import kotlinx.serialization.Serializable
import java.security.SecureRandom
import java.util.Random
import kotlin.math.*

/** A place the dials point to instead of the finish, while the racer is within [reach] miles of it. */
@Serializable data class Decoy(val lat: Double, val lon: Double, val reach: Double) { override fun toString() = "Decoy(hidden)" }

object Decoys {
    /** Each decoy sits up to this share of its reach from the next closer one. The steps add up to at most twice this, and typically 5% of the reach. */
    const val STEP = .065
    const val TRUE_MILES = 1.0
    private const val FARTHEST = 16_384.0 // past the far side of the world

    /**
     * Made once by the organizer and sealed with the finish, so every racer follows the same ones. Farthest first.
     * Built from the finish outward, each around the one before. Drawn separately around the finish, old decoys would keep narrowing it down; this way they say nothing the current one doesn't.
     * Never pass a seeded random in the app.
     */
    fun plan(finish: Stop, random: Random = SecureRandom()): List<Decoy> = buildList {
        var lat = finish.lat; var lon = finish.lon; var reach = TRUE_MILES * 2
        while (reach <= FARTHEST) { val p = Geo.away(lat, lon, random.nextDouble() * 360, STEP * reach * sqrt(random.nextDouble()) * Geo.MILE); lat = p.first; lon = p.second; add(Decoy(lat, lon, reach)); reach *= 2 }
    }.reversed()
}

/** Picks what the dials point to. Moving on depends only on the distance to the current decoy, so the switch says nothing about the finish. */
class Pointer(private val decoys: List<Decoy>, private val finish: Stop, start: Int = 0) {
    /** How far down the list the racer has come. Saved, so closing the app never goes back to a looser decoy. */
    var at = start; private set
    /** True once the dials point at the finish itself. */
    val close get() = at == decoys.size
    fun aim(f: Fix): Needle {
        while (at < decoys.size && Geo.meters(f.lat, f.lon, decoys[at].lat, decoys[at].lon) < decoys[at].reach / 2 * Geo.MILE) at++
        val (la, lo) = if (close) finish.lat to finish.lon else decoys[at].lat to decoys[at].lon
        return Needle(Geo.bearing(f.lat, f.lon, la, lo), Geo.meters(f.lat, f.lon, la, lo))
    }
}

/**
 * A pointer on old pivots that want grease. The movement follows published panel meter limits: it settles in about 1.5 to 3 seconds and may overshoot by up to 40%.
 * [stick] is how far off it can rest, in the scale's own units. New pivot-and-jewel meters repeat within 2% of scale; this one is worn.
 * Nothing here is keyed to the place it points at, so the same spot reads differently every time.
 */
class WornNeedle(start: Float, private val stick: Float = 3.2f, private val round: Boolean = true, private val quick: Float = 5.2f, private val damping: Float = .32f, private val random: Random = SecureRandom()) {
    var at = start; private set
    private var speed = 0f; private var loose = 0f; private var drag = 1f
    private fun gap(target: Float): Float { val d = target - at; return if (round) ((d + 180) % 360 + 360) % 360 - 180 else d }
    /** [grease] runs from 0, worn, to 1, moving freely. */
    fun step(target: Float, seconds: Float, grease: Float = 0f) {
        if (random.nextFloat() < seconds / 5) { loose = .12f; drag = .5f + random.nextFloat() } // a bump shakes it free, and it catches somewhere new
        val n = max(1, ceil(seconds / .008f).toInt()); val h = seconds / n
        repeat(n) { loose -= h
            val hold = stick * drag * (1 - grease) * (if (loose > 0) .25f else 1f); val g = gap(target)
            if (abs(speed) < stick * .25f && abs(g) < hold) speed = 0f
            else { val push = quick * quick * (g - (if (speed == 0f) 0f else sign(speed) * hold * .5f)) - 2 * damping * quick * speed; val was = speed; speed += push * h; if (was * speed < 0 && abs(gap(target)) < hold) speed = 0f; at += speed * h }
        }
    }
}
