package caching.race

import caching.core.Fix
import caching.core.Geo
import kotlinx.serialization.Serializable
import kotlin.math.abs

/** A quest that comes with the app. Nobody from spotQuest has stood there, so [radius] is generous and the story carries its sources. */
@Serializable data class BuiltIn(val id: String, val name: String, val kind: String, val lat: Double, val lon: Double, val radius: Double, val hours: String, val access: String, val place: String, val story: List<String>, val sources: List<String>, val remote: String = "", val details: Details = Details(), val open: String = "day", val look: String = "", val by: String = "") {
    val stop get() = Stop(lat, lon)
    override fun toString() = "BuiltIn($id)"
}
/** One person's Explore quest, kept on their phone. */
@Serializable data class Outing(val id: String, val decoys: List<Decoy>, val startedAt: Long, val stage: Int = 0, val foundAt: Long = 0, val revealed: Boolean = false, val paused: Boolean = false, val from: List<Double> = emptyList(), val crew: String = "")

/** The direction of travel, from GPS alone. Magnets, metal and car mounts fool a phone's compass, so this takes over at driving speed. */
class Course {
    private var from: Fix? = null
    var metersPerSecond = 0.0; private set
    var degrees: Double? = null; private set
    fun add(f: Fix) { val a = from
        if (a == null || f.time - a.time > 15_000 || f.time <= a.time) { from = f; if (a != null) { metersPerSecond = 0.0; degrees = null }; return }
        val m = Geo.meters(a, f); val s = (f.time - a.time) / 1000.0
        if (m > maxOf(20.0, a.accuracy + f.accuracy.toDouble())) { metersPerSecond = m / s; degrees = Geo.bearing(a.lat, a.lon, f.lat, f.lon); from = f } else if (s > 8) { metersPerSecond = m / s; degrees = null; from = f }
    }
    val driving get() = metersPerSecond > 6.7 // 15 mph, faster than anyone explores on foot
}

/** Words for a driver, who should be listening and not looking. */
object Spoken {
    fun turn(relative: Double): String { val r = (relative + 540) % 360 - 180; val side = if (r < 0) "left" else "right"
        return when { abs(r) < 20 -> "Straight ahead"; abs(r) < 60 -> "Ahead and $side"; abs(r) < 130 -> "To your $side"; else -> "Behind you" } }
    /** Where to turn, as a clock face: 12 is straight ahead. */
    fun clock(relative: Double): String { val h = (((relative % 360 + 360) % 360 + 15) / 30).toInt() % 12; return "${if (h == 0) 12 else h} o’clock" }
    fun compass(bearing: Double) = listOf("north", "northeast", "east", "southeast", "south", "southwest", "west", "northwest")[(((bearing + 22.5) % 360) / 45).toInt()]
}
