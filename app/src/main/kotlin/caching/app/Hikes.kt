package caching.app

import android.content.Context
import android.content.Intent
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.util.AtomicFile
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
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
        job = scope.launch { Gps.fixes(c).collect { f -> val k = h.add(f, baro); state.value = k; if (System.currentTimeMillis() - saved > 30_000) save(k)
            if (k.meters + k.drove - stillAt > 60 || stillSince == 0L) { stillAt = k.meters + k.drove; stillSince = f.time } else if (f.time - stillSince > 5_400_000) stop() } } } // nobody has moved for 90 minutes, so save the battery
    fun stop() { job?.cancel(); job = null; quiet?.invoke(); quiet = null; state.value?.let { if (it.steps.isNotEmpty()) save(it) }; if (hiker != null) app?.let { it.stopService(Intent(it, RaceService::class.java)) }; hiker = null; state.value = null }
    fun drop(id: String) { if (state.value?.id == id) { state.value = null; stop() }; file(id).delete() }
}
val LocalHikes = staticCompositionLocalOf<HikeStore?> { null }

internal fun far(meters: Int): String { val mi = meters / Geo.MILE; return if (mi < .1) "${(meters * 3.28084 / 10).roundToInt() * 10} ft" else String.format(Locale.US, if (mi < 100) "%.1f mi" else "%.0f mi", mi) }
internal fun feet(m: Float) = String.format(Locale.US, "%,d ft", (m * 3.28084f).roundToInt())
internal fun lasted(s: Int) = if (s < 3600) "${s / 60} min" else "${s / 3600} h ${s / 60 % 60} min"
private fun timeMark(s: Int) = if (s < 3600) "${s / 60} min" else if (s % 3600 == 0) "${s / 3600} h" else "%d:%02d".format(s / 3600, s / 60 % 60)

/** One line over time. Height is a line over a wash of its own color, and breaks where the trip paused. [tall] adds the scale, mile marks and a reading under your finger. */
@Composable fun HikeChart(h: Hike, height: Boolean, modifier: Modifier, line: Color = c.accent, ink: Color = c.soft, grid: Color = c.line, tall: Boolean = true, ground: Color = c.card) { val m = rememberTextMeasurer(); val type = TextStyle(fontSize = 14.sp, color = ink, fontWeight = FontWeight.Medium); var at by remember(h.id) { mutableStateOf<Float?>(null) }
    val sea = h.sea ?: 0f; val pts = remember(h, height) { h.steps.mapNotNull { s -> if (height) s.e?.let { Triple(s.s, (it + sea) * 3.28084f, s.gap) } else Triple(s.s, (s.m / Geo.MILE).toFloat(), false) } }
    val told = if (pts.isEmpty()) "No chart yet" else if (height) "Chart of height over ${lasted(h.seconds)}. Lowest ${pts.minOf { it.second }.roundToInt()} ft, highest ${pts.maxOf { it.second }.roundToInt()} ft${if (h.sea == null) ", compared with the start" else " above sea level"}." else "Chart of distance over ${lasted(h.seconds)}, reaching ${far(h.meters)}."
    Canvas(modifier.semantics { contentDescription = told }.then(if (!tall) Modifier else Modifier.pointerInput(h.id) { detectTapGestures { at = it.x } }.pointerInput(h.id) { detectHorizontalDragGestures { ch, _ -> ch.consume(); at = ch.position.x } })) {
        if (pts.size < 2) return@Canvas; val end = pts.last().first.coerceAtLeast(1)
        var lo = if (height) pts.minOf { it.second } else 0f; var hi = pts.maxOf { it.second }; if (height) { if (hi - lo < 60) { val mid = (hi + lo) / 2; lo = mid - 30; hi = mid + 30 } } else hi = maxOf(hi, .1f)
        val step = if (height) nice((hi - lo) / 3) else nice(hi / 3); if (tall) { lo = floor(lo / step) * step; hi = ceil(hi / step) * step }
        val ticks = if (tall) (0..((hi - lo) / step).roundToInt()).map { lo + it * step } else emptyList(); val words = ticks.map { m.measure(if (height) String.format(Locale.US, "%,d", it.roundToInt()) else if (step < 1) String.format(Locale.US, "%.1f", it) else "${it.roundToInt()}", type) }
        val left = if (tall) words.maxOf { it.size.width } + 8.dp.toPx() else 0f; val foot = if (tall) m.measure("0", type).size.height + 4.dp.toPx() else 0f; val top = if (tall) (if (height) foot + 2.dp.toPx() else 8.dp.toPx()) else 3.dp.toPx(); val w = size.width - left - 4.dp.toPx(); val tallness = size.height - top - foot - if (tall) 0f else 2.dp.toPx()
        val x = { s: Int -> left + w * s / end }; val y = { v: Float -> top + tallness * (1 - (v - lo) / (hi - lo)) }
        ticks.zip(words).forEach { (v, t) -> drawLine(grid.copy(alpha = .45f), Offset(left, y(v)), Offset(left + w, y(v)), 1.dp.toPx()); drawText(t, topLeft = Offset(left - 8.dp.toPx() - t.size.width, y(v) - t.size.height / 2)) }
        if (tall) { val every = listOf(60, 300, 600, 900, 1800, 3600, 7200, 14_400, 28_800, 86_400).firstOrNull { end / it <= 4 } ?: 172_800; for (s in every..end step every) { val t = m.measure(timeMark(s), type); val p = (x(s) - t.size.width / 2).coerceAtMost(size.width - t.size.width); drawText(t, topLeft = Offset(p, size.height - t.size.height)) }
            if (height) { val n = listOf(1, 2, 5, 10, 20, 50, 100).first { h.miles / it <= 5 || it == 100 }; h.mileMarks(n).forEachIndexed { i, s -> val t = m.measure("${(i + 1) * n} mi", type); drawLine(grid, Offset(x(s), top), Offset(x(s), top + tallness), 1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 4.dp.toPx()))); drawText(t, topLeft = Offset((x(s) - t.size.width / 2).coerceIn(left, size.width - t.size.width), 0f)) } } }
        val runs = ArrayList<MutableList<Offset>>(); for ((s, v, gap) in pts) { if (gap || runs.isEmpty()) runs += mutableListOf<Offset>(); runs.last() += Offset(x(s), y(v)) }
        for (r in runs) { if (r.size < 2) continue; val p = Path().apply { moveTo(r[0].x, r[0].y); for (o in r.drop(1)) lineTo(o.x, o.y) }; val under = Path().apply { addPath(p); lineTo(r.last().x, top + tallness); lineTo(r[0].x, top + tallness); close() }; drawPath(under, line.copy(alpha = .16f)); drawPath(p, line, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)) }
        val last = runs.last().last(); if (at == null || !tall) { drawCircle(ground, 6.dp.toPx(), last); drawCircle(line, 4.dp.toPx(), last) }
        else { val s = ((at!! - left) / w * end).coerceIn(0f, end.toFloat()).toInt(); val p = pts.minBy { abs(it.first - s) }; val o = Offset(x(p.first), y(p.second)); drawLine(ink, Offset(o.x, top), Offset(o.x, top + tallness), 1.dp.toPx()); drawCircle(ground, 7.dp.toPx(), o); drawCircle(line, 5.dp.toPx(), o)
            val t = m.measure("${lasted(p.first)}, " + if (height) "${String.format(Locale.US, "%,d", p.second.roundToInt())} ft, ${far(h.metersAt(p.first).roundToInt())}" else far((p.second * Geo.MILE).roundToInt()), type.copy(color = ground)); val pad = 8.dp.toPx(); val bx = (o.x - t.size.width / 2 - pad).coerceIn(left, size.width - t.size.width - 2 * pad); val by = if (o.y - top > tallness / 2) top + 4.dp.toPx() else top + tallness - t.size.height - 12.dp.toPx()
            drawRoundRect(ink, Offset(bx, by), Size(t.size.width + 2 * pad, t.size.height + pad), CornerRadius(pad)); drawText(t, topLeft = Offset(bx + pad, by + pad / 2)) } }
}
private fun nice(x: Float): Float { val p = 10f.pow(floor(log10(x.coerceAtLeast(.001f)))); val n = x / p; return p * if (n <= 1) 1f else if (n <= 2) 2f else if (n <= 5) 5f else 10f }

/** The chart in the lamps' place, in the same frame. Tapping it opens the big one. */
@Composable fun ChartWindow(skin: Skin?, h: Hike?, width: Dp, height: Dp, open: () -> Unit) { val u = width / 350; val framed = skin != null && height > 60.dp; val lit = .55f + .45f * Lamp.level; val cream = (if (skin != null) Color(0xFFF3E9C8) else c.text).copy(alpha = if (skin != null) lit else 1f); val line = (if (skin != null) Color(0xFFFFC93C) else c.accent).copy(alpha = if (skin != null) lit else 1f)
    val (up, _) = h?.climb ?: (0f to 0f); val shape = RoundedCornerShape(if (framed) 10.dp else 18.dp); val dark = if (skin != null) Color(0xFF120D14) else c.card
    Box(Modifier.size(width, height).clickable(role = Role.Button, onClickLabel = "Open the big chart", onClick = open)) { if (framed) Layer(skin!!.art("window"), u, -20f, -28f, 390f, 136f)
        Row(Modifier.matchParentSize().padding(if (framed) u * 11 else 0.dp).clip(shape).background(dark).then(if (skin != null && !framed) Modifier.border(skin.edgeWidth, skin.edge, shape) else Modifier).padding(horizontal = 12.dp, vertical = 4.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            Column(Modifier.semantics(mergeDescendants = true) {}) { Text(far(h?.meters ?: 0), color = cream, style = TextStyle(fontFamily = Condensed, fontWeight = FontWeight.Bold, fontSize = 20.sp, lineHeight = 22.sp), maxLines = 1); Text("Up " + feet(up), color = cream, fontSize = 14.sp, lineHeight = 17.sp, maxLines = 1) }
            if (h != null && h.steps.count { it.e != null } > 2) HikeChart(h, true, Modifier.weight(1f).fillMaxHeight(), line, cream, cream, false, dark) else Text(if (h != null && h.drove > 200 && h.meters < 50) "Starts when you’re out of the car" else "Your climb shows here as you go", Modifier.weight(1f), color = cream, fontSize = 15.sp, lineHeight = 18.sp) } } }

@Composable fun HikeSummary(h: Hike, title: String, drop: (() -> Unit)? = null) { var sure by remember { mutableStateOf(false) }; val (up, down) = h.climb; val rise = h.steps.any { it.e != null }
    Card(gap = 12.dp) { Head(title); val skinless = Modifier
        for (r in listOf(listOf("Distance" to far(h.meters), "Time" to lasted(h.seconds)), if (rise) listOf("Climbed" to feet(up), "Descended" to feet(down)) else emptyList())) if (r.isNotEmpty()) Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) { for ((n, v) in r) Column(Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).background(c.ground).padding(12.dp, 8.dp).semantics(mergeDescendants = true) {}) { Soft(n, skinless, 15); Head(v, 26) } }
        if (rise) { Column { Body("Height"); Soft(if (h.sea != null) "Feet above sea level, with each mile marked" else "Feet above or below your start, with each mile marked", size = 15) }; HikeChart(h, true, Modifier.fillMaxWidth().height(190.dp)) }
        Column { Body("Distance"); Soft("Miles over time. Touch a chart to read any point.", size = 15) }; HikeChart(h, false, Modifier.fillMaxWidth().height(130.dp))
        val hrs = h.hours; if (h.seconds >= 300) { Body("Miles Each Hour"); if (h.seconds < 3600) Soft(String.format(Locale.US, "%.1f mi in %s, a pace of %.1f mi an hour", h.miles, lasted(h.seconds), h.miles * 3600 / h.seconds), size = 15) else { val most = hrs.max().coerceAtLeast(.1); val gold = c.accent; val part = h.seconds % 3600
            hrs.take(24).forEachIndexed { i, mi -> val some = i == hrs.lastIndex && part in 1..3599; if (some && part < 300) return@forEachIndexed; Row(Modifier.semantics(mergeDescendants = true) {}, Arrangement.spacedBy(10.dp), Alignment.CenterVertically) { Soft(if (some) "Last ${maxOf(1, part / 60)} min" else "Hour ${i + 1}", Modifier.width(88.dp), 15); Box(Modifier.weight(1f).height(14.dp)) { Box(Modifier.fillMaxWidth((mi / most).toFloat().coerceIn(.01f, 1f)).fillMaxHeight().clip(RoundedCornerShape(0.dp, 4.dp, 4.dp, 0.dp)).background(gold)) }; Text(String.format(Locale.US, "%.1f mi", mi), Modifier.width(56.dp), color = c.text, fontSize = 15.sp) } }
            Soft(String.format(Locale.US, "Average %.1f mi an hour", h.miles * 3600 / h.seconds), size = 15) } }
        if (h.drove > 400) Soft("Driving left out: ${far(h.drove)}", size = 15); if (rise && !h.baro) Soft("Climb is approximate. This phone measures height by GPS.", size = 15)
        if (drop != null) { Soft("Only on this phone. It has no map and no places in it.", size = 15); Btn(if (sure) "Confirm Delete" else "Delete This Chart", { if (sure) drop() else sure = true }, kind = Kind.LINE, small = true) } } }

/** The chart at full size, before the finish. */
@Composable fun TripPage(h: Hike?, back: () -> Unit) = Page("Trip So Far", back) { if (h == null || !h.worth) { Head("Nothing to Chart Yet", 34, c.accent); Body("It starts once you’ve gone a little way on foot or by bike. Driving isn’t counted.") } else HikeSummary(h, "So Far") }
/** The finished trip for a quest, if one was recorded. */
@Composable fun TripCard(id: String) { val hikes = LocalHikes.current ?: return; var h by remember(id) { mutableStateOf(hikes.load(id)) }; h?.let { if (it.worth) HikeSummary(it, "Your Trip") { hikes.drop(id); h = null } } }
/** Keeps the chart going while this quest is on, and picks it up again after a long stop. */
@Composable fun KeepHike(id: String, title: String) { val hikes = LocalHikes.current; val ctx = LocalContext.current; if (LocalMe.current.trail && hikes != null) androidx.lifecycle.compose.LifecycleResumeEffect(id) { hikes.start(ctx, id, title); onPauseOrDispose {} } }
