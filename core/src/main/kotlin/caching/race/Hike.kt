package caching.race

import caching.core.Fix
import caching.core.Geo
import kotlinx.serialization.Serializable

/** How someone seems to be getting around, judged by speed alone. A bike is on foot until it's faster than about 20 mph. */
@Serializable enum class Way { FOOT, WHEELS, AIR }
/** One point on the chart: seconds under way, meters covered, and height in meters above where it began. It holds no places. [gap] marks the first point after a pause, or after a long time without GPS. */
@Serializable data class Step(val s: Int, val m: Int, val e: Float? = null, val gap: Boolean = false, val w: Way = Way.FOOT)
/** A stretch of the trip by one way of traveling, in seconds under way. */
data class Leg(val way: Way, val from: Int, val to: Int)
/** The whole trip, however it was made, as the chart needs it. [sea] is the starting height above sea level, if the phone knew it. */
@Serializable data class Hike(val id: String, val steps: List<Step> = emptyList(), val baro: Boolean = false, val sea: Float? = null, val base: Float? = null, val every: Int = 10) {
    val seconds get() = steps.lastOrNull()?.s ?: 0
    val meters get() = steps.lastOrNull()?.m ?: 0
    val miles get() = meters / Geo.MILE
    val worth get() = steps.size > 3 && meters > 50
    val flew get() = steps.any { it.w == Way.AIR }
    /** Total climb and total descent in meters, leaving out flights. Small bumps are noise, so a change counts only once it's bigger than the sensor's own wobble. */
    val climb: Pair<Float, Float> by lazy { var up = 0f; var down = 0f; var at: Float? = null; val least = if (baro) 3f else 9f
        for (p in steps) { if (p.w == Way.AIR) { at = null; continue }; val e = p.e ?: continue; val a = at; if (a == null || p.gap) { at = e; continue }; if (e - a >= least) { up += e - a; at = e } else if (a - e >= least) { down += a - e; at = e } }; up to down }
    /** Where the way of traveling clearly changed. Anything under three minutes, or a short stop along a drive, joins what's around it. */
    val legs: List<Leg> by lazy { if (steps.size < 2) return@lazy steps.map { Leg(it.w, it.s, it.s) }; val l = ArrayList<Leg>(); for (i in 1 until steps.size) { val p = steps[i]; val o = l.lastOrNull(); if (o != null && o.way == p.w) l[l.lastIndex] = o.copy(to = p.s) else l += Leg(p.w, steps[i - 1].s, p.s) }
        fun small(i: Int): Boolean { val g = l[i]; return g.to - g.from < 180 || g.way == Way.FOOT && i in 1 until l.lastIndex && l[i - 1].way == Way.WHEELS && l[i + 1].way == Way.WHEELS && g.to - g.from < 1200 && metersAt(g.to) - metersAt(g.from) < 150 }
        while (l.size > 1) { val i = l.indices.filter(::small).minByOrNull { l[it].to - l[it].from } ?: break; val g = l.removeAt(i); if (i > 0) l[i - 1] = l[i - 1].copy(to = g.to) else l[0] = l[0].copy(from = g.from)
            if (i in 1..l.lastIndex && l[i - 1].way == l[i].way) { l[i - 1] = l[i - 1].copy(to = l[i].to); l.removeAt(i) } }
        l }
    /** One part of the trip as a trip of its own, counting from zero. */
    fun part(g: Leg): Hike { val l = steps.filter { it.s in g.from..g.to }; val a = l.firstOrNull() ?: return copy(steps = emptyList()); return copy(steps = l.mapIndexed { i, p -> p.copy(s = p.s - a.s, m = p.m - a.m, gap = p.gap && i > 0, w = g.way) }) }
    fun metersAt(s: Int): Double { val k = steps.binarySearchBy(s) { it.s }; if (k >= 0) return steps[k].m.toDouble(); val i = -k - 1; if (i >= steps.size) return meters.toDouble(); if (i == 0) return steps[0].m.toDouble(); val a = steps[i - 1]; val b = steps[i]; return a.m + (b.m - a.m) * (s - a.s).toDouble() / (b.s - a.s) }
    /** Seconds under way when each whole mile went by. */
    fun mileMarks(each: Int = 1): List<Int> = buildList { var n = each; for (i in 1 until steps.size) { val a = steps[i - 1]; val b = steps[i]; while (n * Geo.MILE <= b.m) { add(if (b.m == a.m) b.s else (a.s + (b.s - a.s) * (n * Geo.MILE - a.m) / (b.m - a.m)).toInt()); n += each } } }
    /** Miles covered in each hour. The last one may be a part hour. */
    val hours: List<Double> get() = (0..(seconds - 1).coerceAtLeast(0) / 3600).map { h -> (metersAt(minOf(seconds, (h + 1) * 3600)) - metersAt(h * 3600)) / Geo.MILE }
}

/** Turns GPS readings into a [Hike], from the first step to the last, whether walked, ridden, driven or flown. Standing still adds no distance. */
class Hiker(var hike: Hike) {
    private val course = Course(); private var last: Fix? = null; private var anchor: Fix? = null; private var secs = hike.seconds.toDouble(); private var moved = hike.meters.toDouble()
    private var way = Way.FOOT; private var sureAt = 0L; private var fastAt = 0L; private var sureS = 0.0; private var next = Way.FOOT
    private var gap = hike.steps.isNotEmpty(); private val recent = ArrayDeque<Float>(); private var height: Float? = null; private val spots = ArrayDeque<Fix>()
    /** What GPS height needs added to match height by pressure. A cabin is pressurized, so a flight is charted by GPS. */
    private var off: Float? = null
    /** The chart picks up where it was, and whatever happened in between isn't counted. */
    fun pause() { last = null; anchor = null; gap = hike.steps.isNotEmpty(); calm(); way = Way.FOOT; off = null }
    private fun calm() { recent.clear(); height = null }
    /** [baro] is height by air pressure, which is far steadier than height by GPS. */
    fun add(raw: Fix, baro: Float? = null): Hike { val l = last; if (raw.mock || raw.accuracy > (if (way == Way.FOOT) 40f else 150f) || l != null && raw.time <= l.time) return hike
        if (hike.steps.isEmpty() && hike.base == null) hike = hike.copy(baro = baro != null, sea = hike.sea ?: raw.sea) else if (hike.sea == null && raw.sea != null && hike.steps.size < 6) hike = hike.copy(sea = raw.sea - (hike.steps.lastOrNull()?.e ?: 0f))
        course.add(raw); val dt = if (l == null) 0.0 else (raw.time - l.time) / 1000.0; last = raw; if (dt > 20) calm(); if (dt > 600) gap = true // no GPS for a while: the distance is joined up, the height isn't
        val a = anchor; if (a == null || dt > 8) spots.clear(); val f = steady(raw); if (a == null) anchor = f else { secs += dt; val d = Geo.meters(a, f); if (d > maxOf(10f, minOf(f.accuracy, 25f))) { moved += d; anchor = f } }
        judge(raw, if (l != null && dt > 15) Geo.meters(l, raw) / dt else course.metersPerSecond, dt > 15, baro); rise(raw, baro)
        val now = Step(secs.toInt(), moved.toInt(), height?.let { h -> if (hike.base == null) hike = hike.copy(base = h); h - hike.base!! }, gap, way); val p = hike.steps.lastOrNull()
        if (p != null && !gap && now.s - p.s < hike.every) return hike; gap = false; val all = hike.steps + now
        hike = if (all.size > MAX) hike.copy(steps = thin(all), every = hike.every * 2) else hike.copy(steps = all); return hike }
    /** Going faster counts once it has lasted 12 seconds, since one GPS reading can jump. Going slower might be a red light, so that waits two minutes and is then marked from when it began. */
    private fun judge(f: Fix, mps: Double, long: Boolean, baro: Float?) { val seen = if (mps > FLY) Way.AIR else if (mps > DRIVE) Way.WHEELS else Way.FOOT
        if (seen <= way) fastAt = 0 else { if (fastAt == 0L) fastAt = f.time; if (!long && f.time - fastAt < 12_000) return }
        if (seen >= way) { if (seen != way && seen == Way.AIR) calm(); fastAt = 0; way = seen; sureAt = f.time; sureS = secs; next = Way.FOOT; return }
        next = maxOf(next, seen); if (f.time - sureAt <= 120_000) return
        val from = sureS.toInt(); val was = way; way = next; next = Way.FOOT; sureAt = f.time; sureS = secs; hike = hike.copy(steps = hike.steps.map { if (it.s > from && it.w == was) it.copy(w = way) else it })
        if (was == Way.AIR) { val o = off; val b = hike.base; if (hike.baro && baro != null && f.high != null && o != null && b != null) hike = hike.copy(base = baro - (f.high + o - b)); off = null; calm() } } // the weather here is different, so pressure starts over from GPS height
    private fun rise(f: Fix, baro: Float?) { val high = if (!hike.baro) f.high else if (way == Way.AIR) f.high?.let { h -> h + (off ?: ((height ?: hike.steps.lastOrNull()?.e?.let { it + (hike.base ?: 0f) } ?: h) - h).also { off = it }) } else { if (baro != null && f.high != null) { val d = baro - f.high; off = off?.let { it + (d - it) * .05f } ?: d }; baro }
        if (high == null) return; val steady = hike.baro && way != Way.AIR; recent += high; if (recent.size > if (steady) 3 else if (way == Way.AIR) 5 else 15) recent.removeFirst(); val mid = recent.sorted()[recent.size / 2]; val was = height; height = if (was == null) mid else was + (mid - was) * if (steady || way == Way.AIR) .5f else .15f }
    /** Single readings jump a few yards, which would add up to miles over a day, so distance follows an 8-second average. */
    private fun steady(f: Fix): Fix { spots += f; while (f.time - spots.first().time > 8000) spots.removeFirst(); return f.copy(lat = spots.sumOf { it.lat } / spots.size, lon = spots.sumOf { it.lon } / spots.size) }
    private fun thin(l: List<Step>): List<Step> { val out = ArrayList<Step>(); var g = false; l.forEachIndexed { i, s -> if (i % 2 == 0 || i == l.lastIndex) { out += if (g) s.copy(gap = true) else s; g = false } else if (s.gap) g = true }; return out }
    companion object { const val MAX = 4000; const val DRIVE = 9.0 /* 20 mph */; const val FLY = 75.0 /* 168 mph, faster than any train in the US */ }
}
