package caching.race

import caching.core.Fix
import caching.core.Geo
import kotlinx.serialization.Serializable

/** One point on the chart: seconds under way, meters covered, and height in meters above where it began. It holds no places. [gap] marks the first point after a pause or a drive. */
@Serializable data class Step(val s: Int, val m: Int, val e: Float? = null, val gap: Boolean = false)
/** A trip as the chart needs it. [sea] is the starting height above sea level, if the phone knew it. */
@Serializable data class Hike(val id: String, val steps: List<Step> = emptyList(), val drove: Int = 0, val baro: Boolean = false, val sea: Float? = null, val base: Float? = null, val every: Int = 10) {
    val seconds get() = steps.lastOrNull()?.s ?: 0
    val meters get() = steps.lastOrNull()?.m ?: 0
    val miles get() = meters / Geo.MILE
    val worth get() = steps.size > 3 && meters > 50
    /** Total climb and total descent in meters. Small bumps are noise, so a change counts only once it's bigger than the sensor's own wobble. */
    val climb: Pair<Float, Float> by lazy { var up = 0f; var down = 0f; var at: Float? = null; val least = if (baro) 3f else 9f
        for (p in steps) { val e = p.e ?: continue; val a = at; if (a == null || p.gap) { at = e; continue }; if (e - a >= least) { up += e - a; at = e } else if (a - e >= least) { down += a - e; at = e } }; up to down }
    fun metersAt(s: Int): Double { val i = steps.indexOfFirst { it.s >= s }; if (i < 0) return meters.toDouble(); if (i == 0) return steps[0].m.toDouble(); val a = steps[i - 1]; val b = steps[i]; return a.m + (b.m - a.m) * if (b.s == a.s) 1.0 else (s - a.s).toDouble() / (b.s - a.s) }
    /** Seconds under way when each whole mile went by. */
    fun mileMarks(each: Int = 1): List<Int> = buildList { var n = each; for (i in 1 until steps.size) { val a = steps[i - 1]; val b = steps[i]; while (n * Geo.MILE <= b.m) { add(if (b.m == a.m) b.s else (a.s + (b.s - a.s) * (n * Geo.MILE - a.m) / (b.m - a.m)).toInt()); n += each } } }
    /** Miles covered in each hour. The last one may be a part hour. */
    val hours: List<Double> get() = (0..(seconds - 1).coerceAtLeast(0) / 3600).map { h -> (metersAt(minOf(seconds, (h + 1) * 3600)) - metersAt(h * 3600)) / Geo.MILE }
}

/** Turns GPS readings into a [Hike]. Standing still adds no distance, and anything at driving speed is left out. */
class Hiker(var hike: Hike) {
    private val course = Course(); private var last: Fix? = null; private var anchor: Fix? = null; private var secs = hike.seconds.toDouble(); private var moved = hike.meters.toDouble(); private var drove = hike.drove.toDouble()
    private var driving = false; private var lastDrive = 0L; private var held = ArrayList<Pair<Fix, Float?>>(); private var gap = hike.steps.isNotEmpty(); private val recent = ArrayDeque<Float>(); private var height: Float? = null
    /** The chart picks up where it was, and whatever happened in between isn't counted. */
    fun pause() { last = null; anchor = null; gap = hike.steps.isNotEmpty(); held.clear(); recent.clear(); height = null; driving = false }
    /** [baro] is height by air pressure, which is far steadier than height by GPS. */
    fun add(f: Fix, baro: Float? = null): Hike { if (f.mock || f.accuracy > 40) return hike
        val l = last; if (l != null && f.time <= l.time) return hike; if (l != null && f.time - l.time > 600_000) pause()
        if (hike.steps.isEmpty() && hike.base == null) hike = hike.copy(baro = baro != null, sea = hike.sea ?: f.sea); else if (hike.sea == null && f.sea != null && hike.steps.size < 6) hike = hike.copy(sea = f.sea - (hike.steps.lastOrNull()?.e ?: 0f))
        val high = if (hike.baro) baro else f.high; course.add(f); last = f
        if (course.metersPerSecond > DRIVE) { val a = anchor; if (a != null) drove += Geo.meters(a, f); driving = true; lastDrive = f.time; anchor = f; held.clear(); hike = hike.copy(drove = drove.toInt()); return hike }
        if (driving) { held += f to high // it might only be a red light
            if (f.time - lastDrive > 120_000) { driving = false; gap = true; recent.clear(); height = null; val h = held; held = ArrayList(); anchor = null; before = 0; h.forEach { (g, e) -> walk(g, e) } }; return hike }
        walk(f, high); return hike }
    private var before = 0L
    private val spots = ArrayDeque<Fix>()
    /** Single readings jump a few yards, which would add up to miles over a day, so distance follows an 8-second average. */
    private fun steady(f: Fix): Fix { spots += f; while (f.time - spots.first().time > 8000) spots.removeFirst(); return f.copy(lat = spots.sumOf { it.lat } / spots.size, lon = spots.sumOf { it.lon } / spots.size) }
    private fun walk(raw: Fix, high: Float?) { if (anchor == null) spots.clear(); val f = steady(raw); val a = anchor
        if (a == null) { anchor = f; before = f.time } else { secs += (f.time - before) / 1000.0; before = f.time; val d = Geo.meters(a, f); if (d > maxOf(10f, minOf(f.accuracy, 25f))) { moved += d; anchor = f } }
        if (high != null) { recent += high; if (recent.size > if (hike.baro) 3 else 15) recent.removeFirst(); val mid = recent.sorted()[recent.size / 2]; val was = height; height = if (was == null) mid else was + (mid - was) * if (hike.baro) .5f else .15f }
        val now = Step(secs.toInt(), moved.toInt(), height?.let { h -> if (hike.base == null) hike = hike.copy(base = h); h - hike.base!! }, gap); val p = hike.steps.lastOrNull()
        if (p != null && !gap && now.s - p.s < hike.every) return; gap = false; val l = hike.steps + now
        hike = if (l.size > MAX) hike.copy(steps = thin(l), every = hike.every * 2) else hike.copy(steps = l) }
    private fun thin(l: List<Step>): List<Step> { val out = ArrayList<Step>(); var g = false; l.forEachIndexed { i, s -> if (i % 2 == 0 || i == l.lastIndex) { out += if (g) s.copy(gap = true) else s; g = false } else if (s.gap) g = true }; return out }
    companion object { const val MAX = 2000; const val DRIVE = 9.0 /* 20 mph */ }
}
