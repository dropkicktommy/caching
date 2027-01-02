package caching.app

import android.content.Context
import android.content.Intent
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.util.AtomicFile
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import caching.core.Geo
import caching.race.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.json.Json
import java.io.File
import java.util.Locale
import kotlin.math.*

/** Records height, distance and time during a quest, whichever screen is showing. One small file per quest, with no places in it. */
class HikeStore(private val dir: File) {
    private val json = Json { ignoreUnknownKeys = true }; private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate); private var job: Job? = null; private var hiker: Hiker? = null; private var quiet: (() -> Unit)? = null; private var saved = 0L; private var app: Context? = null
    private val state = MutableStateFlow<Hike?>(null); /** The trip being recorded now. */ val live: StateFlow<Hike?> = state
    private fun file(id: String) = AtomicFile(File(dir, "$id.json"))
    fun load(id: String): Hike? = state.value?.takeIf { it.id == id } ?: try { json.decodeFromString(Hike.serializer(), String(file(id).readFully())) } catch (e: Exception) { null }
    private fun save(h: Hike) { dir.mkdirs(); val a = file(h.id); try { val o = a.startWrite(); try { o.write(json.encodeToString(Hike.serializer(), h).toByteArray()); a.finishWrite(o) } catch (e: Exception) { a.failWrite(o) } } catch (e: java.io.IOException) { }; saved = System.currentTimeMillis() }
    fun start(ctx: Context, id: String, title: String) { if (state.value?.id == id && job?.isActive == true) return; stop(); val c = ctx.applicationContext; app = c; val h = Hiker(load(id) ?: Hike(id)); hiker = h; state.value = h.hike
        var baro: Float? = null; val sm = c.getSystemService(SensorManager::class.java); val s = sm?.getDefaultSensor(Sensor.TYPE_PRESSURE)
        if (s != null && Gps.override == null) { val l = object : SensorEventListener { override fun onSensorChanged(e: SensorEvent) { baro = SensorManager.getAltitude(SensorManager.PRESSURE_STANDARD_ATMOSPHERE, e.values[0]) }; override fun onAccuracyChanged(s: Sensor?, a: Int) {} }; sm.registerListener(l, s, 1_000_000); quiet = { sm.unregisterListener(l) } }
        RaceService.start(c, title); var stillSince = 0L; var stillAt = -100
        job = scope.launch { Gps.paced(c).collect { f -> val k = h.add(f, baro); state.value = k; if (System.currentTimeMillis() - saved > 30_000) save(k)
            if (k.meters - stillAt > 60 || stillSince == 0L || fresh) { stillAt = k.meters; stillSince = f.time; fresh = false; Gps.pace.value = 1000L } else if (f.time - stillSince > 86_400_000) stop() else if (f.time - stillSince > 1_200_000) Gps.pace.value = 60_000L } } } // still for 20 minutes: save the battery. Still for a day: done
    private var fresh = false
    /** Somebody is looking at the dials, so readings speed up again. */
    fun wake() { fresh = true; Gps.pace.value = 1000L }
    fun stop() { Gps.pace.value = 1000L; job?.cancel(); job = null; quiet?.invoke(); quiet = null; state.value?.let { if (it.steps.isNotEmpty()) save(it) }; if (hiker != null) app?.let { it.stopService(Intent(it, RaceService::class.java)) }; hiker = null; state.value = null }
    fun drop(id: String) { if (state.value?.id == id) { state.value = null; stop() }; file(id).delete() }
}
val LocalHikes = staticCompositionLocalOf<HikeStore?> { null }

internal fun far(meters: Int): String { val mi = meters / Geo.MILE; return if (mi < .1) "${(meters * 3.28084 / 10).roundToInt() * 10} ft" else String.format(Locale.US, if (mi < 100) "%.1f mi" else "%.0f mi", mi) }
internal fun feet(m: Float) = String.format(Locale.US, "%,d ft", (m * 3.28084f).roundToInt())
internal fun lasted(s: Int) = if (s < 3600) "${s / 60} min" else "${s / 3600} h ${s / 60 % 60} min"
private fun timeMark(s: Int) = if (s < 3600) "${s / 60} min" else if (s % 3600 == 0) "${s / 3600} h" else "%d:%02d".format(s / 3600, s / 60 % 60)

private fun Way.sign() = when (this) { Way.FOOT -> Sign.WALK; Way.WHEELS -> Sign.CAR; Way.AIR -> Sign.PLANE }
private fun Way.words() = when (this) { Way.FOOT -> "On foot"; Way.WHEELS -> "On wheels"; Way.AIR -> "In the air" }
private fun whole(x: Float) = String.format(Locale.US, "%,d", x.roundToInt())

/** One line over time. Height is a line over a wash of its own color, and breaks where the trip paused. Faint dotted lines mark a change in the way of traveling.
 *  [tall] adds the scale, mile marks, a reading under your finger and pinch to zoom. [view] is the part showing, in seconds, and both charts share it. */
@Composable fun HikeChart(h: Hike, height: Boolean, modifier: Modifier, line: Color = c.accent, ink: Color = c.soft, grid: Color = c.line, tall: Boolean = true, ground: Color = c.card, view: MutableState<ClosedFloatingPointRange<Float>?> = remember { mutableStateOf(null) }) { val m = rememberTextMeasurer(); val type = TextStyle(fontSize = 14.sp, color = ink, fontWeight = FontWeight.Medium); var at by remember(h.id, h.steps.firstOrNull(), view.value) { mutableStateOf<Float?>(null) }
    val sea = h.sea ?: 0f; val every = remember(h, height) { h.steps.mapNotNull { s -> if (height) s.e?.let { Triple(s.s, (it + sea) * 3.28084f, s.gap) } else Triple(s.s, (s.m / Geo.MILE).toFloat(), false) } }; val all = h.seconds.coerceAtLeast(1).toFloat(); val seen = view.value ?: 0f..all; val now by rememberUpdatedState(h)
    val told = if (every.isEmpty()) "No chart yet" else if (height) "Chart of height over ${lasted(h.seconds)}. Lowest ${whole(every.minOf { it.second })} ft, highest ${whole(every.maxOf { it.second })} ft${if (h.sea == null) ", compared with the start" else " above sea level"}." else "Chart of distance over ${lasted(h.seconds)}, reaching ${far(h.meters)}."
    Canvas(modifier.semantics { contentDescription = told }.then(if (!tall) Modifier else Modifier.pointerInput(h.id) { detectTapGestures { at = it.x } }.pointerInput(h.id) { detectHorizontalDragGestures { ch, _ -> ch.consume(); at = ch.position.x } }.pointerInput(h.id) {
        awaitEachGesture { awaitFirstDown(false); do { val e = awaitPointerEvent(); if (e.changes.count { it.pressed } > 1) { val full = now.seconds.coerceAtLeast(1).toFloat(); val o = view.value ?: 0f..full; val span = o.endInclusive - o.start; val left = 44.dp.toPx(); val w = size.width - left; val wide = (span / e.calculateZoom().coerceIn(.5f, 2f)).coerceIn(minOf(120f, full), full); val hold = ((e.calculateCentroid(false).x - left) / w).coerceIn(0f, 1f)
            val from = (o.start + hold * (span - wide) - e.calculatePan().x / w * wide).coerceIn(0f, full - wide); view.value = if (wide >= full * .995f) null else from..(from + wide); e.changes.forEach { it.consume() } } } while (e.changes.any { it.pressed }) } })) {
        if (every.size < 2) return@Canvas; val i0 = (every.indexOfFirst { it.first >= seen.start } - 1).coerceAtLeast(0); val i1 = every.indexOfFirst { it.first > seen.endInclusive }.let { if (it < 0) every.lastIndex else it }; val pts = every.subList(i0, i1 + 1); if (pts.size < 2) return@Canvas; val span = seen.endInclusive - seen.start; val zoomed = view.value != null
        var lo = if (height || zoomed) pts.minOf { it.second } else 0f; var hi = pts.maxOf { it.second }; if (height) { if (hi - lo < 60) { val mid = (hi + lo) / 2; lo = mid - 30; hi = mid + 30 } } else hi = maxOf(hi, lo + .1f)
        val step = nice((hi - lo) / 3); if (tall) { lo = floor(lo / step) * step; hi = ceil(hi / step) * step }
        val ticks = if (tall) (0..((hi - lo) / step).roundToInt()).map { lo + it * step } else emptyList(); val words = ticks.map { m.measure(if (height || step >= 1) whole(it) else String.format(Locale.US, if (step < .1f) "%.2f" else "%.1f", it), type) }
        val left = if (tall) words.maxOf { it.size.width } + 8.dp.toPx() else 0f; val foot = if (tall) m.measure("0", type).size.height + 4.dp.toPx() else 0f; val top = if (tall) (if (height) foot + 4.dp.toPx() else 8.dp.toPx()) else 3.dp.toPx(); val w = size.width - left - 6.dp.toPx(); val tallness = size.height - top - foot - if (tall) 0f else 2.dp.toPx()
        val x = { s: Float -> left + w * (s - seen.start) / span }; val y = { v: Float -> top + tallness * (1 - (v - lo) / (hi - lo)) }; val dots = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 4.dp.toPx()))
        ticks.zip(words).forEach { (v, t) -> drawLine(grid.copy(alpha = .45f), Offset(left, y(v)), Offset(left + w, y(v)), 1.dp.toPx()); drawText(t, topLeft = Offset(left - 8.dp.toPx() - t.size.width, y(v) - t.size.height / 2)) }
        if (tall) { val gapS = listOf(60, 300, 600, 900, 1800, 3600, 7200, 14_400, 28_800, 86_400).firstOrNull { span / it <= 4.5f } ?: 172_800; var right = -1f; var s = ceil(seen.start / gapS).toInt().coerceAtLeast(1) * gapS; while (s <= seen.endInclusive) { val t = m.measure(timeMark(s), type); val p = (x(s.toFloat()) - t.size.width / 2).coerceIn(0f, size.width - t.size.width); if (p > right) { drawText(t, topLeft = Offset(p, size.height - t.size.height)); right = p + t.size.width + 6.dp.toPx() }; s += gapS } }
        val legs = if (tall) h.legs else emptyList()
        if (legs.size > 1) for ((i, g) in legs.withIndex()) { if (g.to <= seen.start || g.from >= seen.endInclusive) continue; val a = x(g.from.toFloat()).coerceAtLeast(left); val b = x(g.to.toFloat()).coerceAtMost(left + w); if (i > 0 && g.from > seen.start) drawLine(ink.copy(alpha = .55f), Offset(a, top), Offset(a, top + tallness), 1.dp.toPx(), pathEffect = dots)
            if (height && b - a > 20.dp.toPx()) { val z = 18.dp.toPx(); translate((a + b) / 2 - z / 2, 0f) { scale(z / 24, z / 24, Offset.Zero) { drawPath(g.way.sign().path, ink) } } } }
        else if (tall && height) { val miles = (h.metersAt(seen.endInclusive.toInt()) - h.metersAt(seen.start.toInt())) / Geo.MILE; val n = listOf(1, 2, 5, 10, 20, 50, 100, 200, 500, 1000, 2000, 5000).first { miles / it <= 5 || it == 5000 }; var right = -1f
            h.mileMarks(n).forEachIndexed { i, s -> if (s < seen.start || s > seen.endInclusive) return@forEachIndexed; val t = m.measure("${whole((i + 1f) * n)} mi", type); val p = x(s.toFloat()); drawLine(grid, Offset(p, top), Offset(p, top + tallness), 1.dp.toPx(), pathEffect = dots); val tx = (p - t.size.width / 2).coerceIn(left, size.width - t.size.width); if (tx > right) { drawText(t, topLeft = Offset(tx, 0f)); right = tx + t.size.width + 6.dp.toPx() } } }
        val runs = ArrayList<MutableList<Offset>>(); for ((s, v, gap) in pts) { if (gap || runs.isEmpty()) runs += mutableListOf<Offset>(); runs.last() += Offset(x(s.toFloat()), y(v)) }
        clipRect(left, 0f, size.width, size.height) { for (r in runs) { if (r.size < 2) continue; val p = Path().apply { moveTo(r[0].x, r[0].y); for (o in r.drop(1)) lineTo(o.x, o.y) }; val under = Path().apply { addPath(p); lineTo(r.last().x, top + tallness); lineTo(r[0].x, top + tallness); close() }; drawPath(under, line.copy(alpha = .16f)); drawPath(p, line, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)) } }
        val last = runs.last().last(); if (at == null || !tall) { if (!zoomed) { drawCircle(ground, 6.dp.toPx(), last); drawCircle(line, 4.dp.toPx(), last) } }
        else { val s = (seen.start + (at!! - left) / w * span).coerceIn(seen); val p = pts.minBy { abs(it.first - s) }; val o = Offset(x(p.first.toFloat()).coerceIn(left, left + w), y(p.second)); drawLine(ink, Offset(o.x, top), Offset(o.x, top + tallness), 1.dp.toPx()); drawCircle(ground, 7.dp.toPx(), o); drawCircle(line, 5.dp.toPx(), o)
            val t = m.measure("${lasted(p.first)}, " + if (height) "${whole(p.second)} ft, ${far(h.metersAt(p.first).roundToInt())}" else far((p.second * Geo.MILE).roundToInt()), type.copy(color = ground)); val pad = 8.dp.toPx(); val bx = (o.x - t.size.width / 2 - pad).coerceIn(0f, size.width - t.size.width - 2 * pad); val by = if (o.y - top > tallness / 2) top + 4.dp.toPx() else top + tallness - t.size.height - 12.dp.toPx()
            drawRoundRect(ink, Offset(bx, by), Size(t.size.width + 2 * pad, t.size.height + pad), CornerRadius(pad)); drawText(t, topLeft = Offset(bx + pad, by + pad / 2)) } }
}
private fun nice(x: Float): Float { val p = 10f.pow(floor(log10(x.coerceAtLeast(.001f)))); val n = x / p; return p * if (n <= 1) 1f else if (n <= 2) 2f else if (n <= 5) 5f else 10f }

/** The chart in the lamps' place, in the same frame. It shows the part of the trip you're on now, so a flight doesn't flatten the hike after it. Tapping it opens the whole trip. */
@Composable fun ChartWindow(skin: Skin?, trip: Hike?, width: Dp, height: Dp, open: () -> Unit) { val h = remember(trip) { trip?.let { t -> if (t.legs.size > 1) t.part(t.legs.last()) else t } }; val up0 = h?.steps?.lastOrNull(); val u = width / 350; val framed = skin != null && height > 60.dp; val lit = .55f + .45f * Lamp.level; val cream = (if (skin != null) Color(0xFFF3E9C8) else c.text).copy(alpha = if (skin != null) lit else 1f); val line = (if (skin != null) Color(0xFFFFC93C) else c.accent).copy(alpha = if (skin != null) lit else 1f)
    val (up, _) = h?.climb ?: (0f to 0f); val shape = RoundedCornerShape(if (framed) 10.dp else 18.dp); val dark = if (skin != null) Color(0xFF120D14) else c.card
    Box(Modifier.size(width, height).clickable(role = Role.Button, onClickLabel = "Open the big chart", onClick = open)) { if (framed) Layer(skin!!.art("window"), u, -20f, -28f, 390f, 136f)
        Row(Modifier.matchParentSize().padding(if (framed) u * 11 else 0.dp).clip(shape).background(dark).then(if (skin != null && !framed) Modifier.border(skin.edgeWidth, skin.edge, shape) else Modifier).padding(horizontal = 12.dp, vertical = 4.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            Column(Modifier.semantics(mergeDescendants = true) {}) { Text(far(h?.meters ?: 0), color = cream, style = TextStyle(fontFamily = Condensed, fontWeight = FontWeight.Bold, fontSize = 20.sp, lineHeight = 22.sp), maxLines = 1); Text(if (up0?.w == Way.AIR) feet((up0.e ?: 0f) + (h.sea ?: 0f)) else "Up " + feet(up), color = cream, fontSize = 14.sp, lineHeight = 17.sp, maxLines = 1) }
            if (h != null && h.steps.count { it.e != null } > 2) HikeChart(h, true, Modifier.weight(1f).fillMaxHeight(), line, cream, cream, false, dark) else Text("Your trip shows here as you go", Modifier.weight(1f), color = cream, fontSize = 15.sp, lineHeight = 18.sp) } } }

@Composable private fun Part(name: String, sign: Sign?, on: Boolean, pick: () -> Unit) { val s = RoundedCornerShape(24.dp); Row(Modifier.height(48.dp).clip(s).background(if (on) c.gold else c.ground).then(if (on) Modifier else Modifier.border(1.dp, c.line, s)).clickable(role = Role.Button, onClick = pick).semantics(mergeDescendants = true) { selected = on }.padding(horizontal = 14.dp), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) { val k = if (on) c.ink else c.text; if (sign != null) SignIcon(sign, k, 22.dp); Text(name, color = k, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1) } }

/** The whole trip, or one part of it at its own scale. */
@Composable fun HikeSummary(trip: Hike, title: String, drop: (() -> Unit)? = null) { var sure by remember { mutableStateOf(false) }; var pick by androidx.compose.runtime.saveable.rememberSaveable(trip.id) { mutableIntStateOf(-1) }; val legs = trip.legs; val leg = legs.getOrNull(pick).takeIf { legs.size > 1 }; val h = remember(trip, leg) { leg?.let { trip.part(it) } ?: trip }; val view = remember(trip.id, leg?.from) { mutableStateOf<ClosedFloatingPointRange<Float>?>(null) }
    val (up, down) = h.climb; val rise = h.steps.any { it.e != null }; val sky = leg?.way == Way.AIR; val sea = h.sea ?: 0f
    Card(gap = 12.dp) { Head(title)
        if (legs.size > 1) Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) { Part("Whole Trip", null, leg == null) { pick = -1 }; legs.forEachIndexed { i, g -> Part("${g.way.words()}, ${lasted(g.to - g.from)}", g.way.sign(), pick == i) { pick = i } } }
        for (r in listOf(listOf("Distance" to far(h.meters), "Time" to lasted(h.seconds)), if (!rise) emptyList() else if (sky) listOf("Highest" to feet(h.steps.maxOf { it.e ?: 0f } + sea), "Average speed" to "${whole((h.miles * 3600 / h.seconds.coerceAtLeast(1)).toFloat())} mph") else listOf("Climbed" to feet(up), "Descended" to feet(down)))) if (r.isNotEmpty()) Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) { for ((n, v) in r) Column(Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).background(c.ground).padding(12.dp, 8.dp).semantics(mergeDescendants = true) {}) { Soft(n, size = 15); Head(v, 26) } }
        if (leg == null && trip.flew) Soft("Climbed and descended leave out flights.", size = 15)
        if (rise) { Column { Body("Height"); Soft((if (h.sea != null) "Feet above sea level" else "Feet above or below your start") + if (h.legs.size > 1) ". Dotted lines show where the way you traveled changed." else ", with miles marked", size = 15) }; HikeChart(h, true, Modifier.fillMaxWidth().height(190.dp), view = view) }
        Column { Body("Distance"); Soft("Miles over time. Pinch either chart to zoom in, or touch to read a point.", size = 15) }; HikeChart(h, false, Modifier.fillMaxWidth().height(130.dp), view = view)
        if (view.value != null) Btn("Zoom Out", { view.value = null }, kind = Kind.LINE, small = true)
        val hrs = h.hours; if (h.seconds >= 300 && hrs.size <= 24) { Body("Miles Each Hour"); val pace = h.miles * 3600 / h.seconds; if (h.seconds < 3600) Soft(String.format(Locale.US, "%.1f mi in %s, a pace of %.1f mi an hour", h.miles, lasted(h.seconds), pace), size = 15) else { val most = hrs.max().coerceAtLeast(.1); val gold = c.accent; val part = h.seconds % 3600
            hrs.forEachIndexed { i, mi -> val some = i == hrs.lastIndex && part in 1..3599; if (some && part < 300) return@forEachIndexed; Row(Modifier.semantics(mergeDescendants = true) {}, Arrangement.spacedBy(10.dp), Alignment.CenterVertically) { Soft(if (some) "Last ${part / 60} min" else "Hour ${i + 1}", Modifier.width(88.dp), 15); Box(Modifier.weight(1f).height(14.dp)) { Box(Modifier.fillMaxWidth((mi / most).toFloat().coerceIn(.01f, 1f)).fillMaxHeight().clip(RoundedCornerShape(0.dp, 4.dp, 4.dp, 0.dp)).background(gold)) }; Text(if (mi < 100) String.format(Locale.US, "%.1f mi", mi) else "${mi.roundToInt()} mi", Modifier.width(56.dp), color = c.text, fontSize = 15.sp) } }
            Soft(String.format(Locale.US, "Average %.1f mi an hour", pace), size = 15) } }
        if (rise && !h.baro) Soft("Climb is approximate. This phone measures height by GPS.", size = 15)
        if (drop != null) { Soft("Only on this phone. It has no map and no places in it.", size = 15); Btn(if (sure) "Confirm Delete" else "Delete This Chart", { if (sure) drop() else sure = true }, kind = Kind.LINE, small = true) } } }

/** The chart at full size, before the finish. */
@Composable fun TripPage(h: Hike?, back: () -> Unit) = Page("Trip So Far", back) { if (h == null || !h.worth) { Head("Nothing to Chart Yet", 34, c.accent); Body("It starts once you’ve gone a little way, however you travel.") } else HikeSummary(h, "So Far") }
/** The finished trip for a quest, if one was recorded. */
@Composable fun TripCard(id: String) { val hikes = LocalHikes.current ?: return; var h by remember(id) { mutableStateOf(hikes.load(id)) }; h?.let { if (it.worth) HikeSummary(it, "Your Trip") { hikes.drop(id); h = null } } }
/** Keeps the chart going while this quest is on, and picks it up again after a long stop. */
@Composable fun KeepHike(id: String, title: String) { val hikes = LocalHikes.current; val ctx = LocalContext.current; if (LocalMe.current.trail && hikes != null) androidx.lifecycle.compose.LifecycleResumeEffect(id) { hikes.start(ctx, id, title); hikes.wake(); onPauseOrDispose {} } }
