package caching.core

import java.io.ByteArrayOutputStream
import java.util.Base64
import kotlin.math.*

@kotlinx.serialization.Serializable
data class Fix(val time: Long, val lat: Double, val lon: Double, val accuracy: Float, val mock: Boolean = false,
    /** Height by GPS, and above sea level if the phone can tell. Only the hike chart uses them, and they are never saved. */
    @kotlinx.serialization.Transient val high: Float? = null, @kotlinx.serialization.Transient val sea: Float? = null)

object Geo {
    private const val R = 6_371_008.8
    const val MILE = 1609.344
    fun meters(a: Fix, b: Fix) = meters(a.lat, a.lon, b.lat, b.lon)
    fun meters(la1: Double, lo1: Double, la2: Double, lo2: Double): Double {
        val p1 = Math.toRadians(la1); val p2 = Math.toRadians(la2)
        val h = sin((p2 - p1) / 2).pow(2) + cos(p1) * cos(p2) * sin(Math.toRadians(lo2 - lo1) / 2).pow(2)
        return 2 * R * asin(min(1.0, sqrt(h)))
    }
    fun bearing(la1: Double, lo1: Double, la2: Double, lo2: Double): Double {
        val p1 = Math.toRadians(la1); val p2 = Math.toRadians(la2); val d = Math.toRadians(lo2 - lo1)
        return (Math.toDegrees(atan2(sin(d) * cos(p2), cos(p1) * sin(p2) - sin(p1) * cos(p2) * cos(d))) + 360) % 360
    }
    /** The place [meters] away in direction [bearing]. */
    fun away(lat: Double, lon: Double, bearing: Double, meters: Double): Pair<Double, Double> {
        val d = meters / R; val b = Math.toRadians(bearing); val p = Math.toRadians(lat)
        val q = asin(sin(p) * cos(d) + cos(p) * sin(d) * cos(b)); val l = Math.toRadians(lon) + atan2(sin(b) * sin(d) * cos(p), cos(d) - sin(p) * sin(q))
        return Math.toDegrees(q) to (Math.toDegrees(l) + 540) % 360 - 180
    }
    /** Automatic phone-swap limit: 5% of the racer's starting distance, up to 25 miles. */
    fun swapLimitMeters(startDistance: Double) = min(25 * MILE, 0.05 * startDistance)
}

data class TrailReport(val hours: Double, val fixes: Int, val longestFixGapMin: Double, val longestBeatGapMin: Double, val batteryPerHour: Double?) {
    /** Phase 0 pass test: 8 hours or more, with no gap over 5 minutes. */
    val passed get() = hours >= 8 && longestFixGapMin <= 5 && longestBeatGapMin <= 5
}

object Trails {
    private fun longestGap(start: Long, end: Long, times: List<Long>) =
        (listOf(start) + times.sorted() + end).zipWithNext { a, b -> b - a }.max() / 60_000.0

    /** Beats show the app was alive; fixes show GPS was working. Comparing them tells the two failures apart. */
    fun report(start: Long, end: Long, fixTimes: List<Long>, beatTimes: List<Long>, batteryStart: Int?, batteryEnd: Int?): TrailReport {
        val h = (end - start) / 3_600_000.0
        return TrailReport(h, fixTimes.size, longestGap(start, end, fixTimes), longestGap(start, end, beatTimes),
            if (batteryStart != null && batteryEnd != null && h > 0) (batteryStart - batteryEnd) / h else null)
    }

    fun thin(t: List<Fix>, max: Int) = if (t.size <= max) t else List(max) { t[(it.toLong() * (t.size - 1) / (max - 1)).toInt()] }

    /** About 1 m resolution, stored as differences so a trail fits inside a text link. */
    fun pack(t: List<Fix>): String {
        val o = ByteArrayOutputStream(); var pt = 0L; var pa = 0L; var po = 0L
        fun v(x: Long) { var z = (x shl 1) xor (x shr 63); while (z and 0x7f.inv() != 0L) { o.write(((z and 0x7f) or 0x80).toInt()); z = z ushr 7 }; o.write(z.toInt()) }
        for (f in t) {
            val s = f.time / 1000; val a = (f.lat * 1e5).roundToLong(); val n = (f.lon * 1e5).roundToLong()
            v(s - pt); v(a - pa); v(n - po); pt = s; pa = a; po = n
        }
        return Base64.getUrlEncoder().withoutPadding().encodeToString(o.toByteArray())
    }
    fun unpack(s: String): List<Fix> {
        val b = Base64.getUrlDecoder().decode(s); var i = 0; var t = 0L; var a = 0L; var n = 0L; val out = mutableListOf<Fix>()
        fun v(): Long { var z = 0L; var sh = 0; while (true) { val c = b[i++].toLong() and 0xff; z = z or ((c and 0x7f) shl sh); if (c and 0x80 == 0L) break; sh += 7 }; return (z ushr 1) xor -(z and 1) }
        while (i < b.size) { t += v(); a += v(); n += v(); out += Fix(t * 1000, a / 1e5, n / 1e5, 0f) }
        return out
    }
}
