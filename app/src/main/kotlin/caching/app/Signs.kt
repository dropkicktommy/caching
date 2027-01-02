package caching.app

import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import caching.race.*

/** Standard map and road-sign symbols. Shapes are Google's Material icons, Apache 2.0. */
enum class Sign(d: String) {
    ROAD("M18 4h2v16h-2zM4 4h2v16H4zM11 4h2v4h-2zM11 10h2v4h-2zM11 16h2v4h-2z"),
    WALK("M13.5 5.5c1.1 0 2-.9 2-2s-.9-2-2-2-2 .9-2 2 .9 2 2 2zM9.8 8.9 7 23h2.1l1.8-8 2.1 2v6h2v-7.5l-2.1-2 .6-3C14.8 12 16.8 13 19 13v-2c-1.9 0-3.5-1-4.3-2.4l-1-1.6c-.4-.6-1-1-1.7-1-.3 0-.5.1-.8.1L6 8.3V13h2V9.6l1.8-.7"),
    GRASS("M12 20H2v-2h5.75A8.032 8.032 0 0 0 2 12.26c.64-.16 1.31-.26 2-.26 4.42 0 8 3.58 8 8zm10-7.74c-.64-.16-1.31-.26-2-.26-2.93 0-5.48 1.58-6.88 3.93a9.82 9.82 0 0 1 .87 4.07h8v-2h-5.75A8.061 8.061 0 0 1 22 12.26zm-6.36-1.24a10.03 10.03 0 0 1 4.09-5C15.44 6.16 12 9.67 12 14v.02c.95-1.27 2.2-2.3 3.64-3zm-4.22-2.17A8.527 8.527 0 0 0 6.7 4C8.14 5.86 9 8.18 9 10.71c0 .21-.03.41-.04.61.43.24.83.52 1.22.82a9.91 9.91 0 0 1 1.24-3.29z"),
    HILL("m14 6-3.75 5 2.85 3.8-1.6 1.2C9.81 13.75 7 10 7 10l-6 8h22L14 6z"),
    PARK("M13 3H6v18h4v-6h3c3.31 0 6-2.69 6-6s-2.69-6-6-6zm.2 8H10V7h3.2c1.1 0 2 .9 2 2s-.9 2-2 2z"),
    TOILET("M5.5 22v-7.5H4V9c0-1.1.9-2 2-2h3c1.1 0 2 .9 2 2v5.5H9.5V22h-4zM18 22v-6h3l-2.54-7.63A2.01 2.01 0 0 0 16.56 7h-.12a2 2 0 0 0-1.9 1.37L12 16h3v6h3zM7.5 6c1.11 0 2-.89 2-2s-.89-2-2-2-2 .89-2 2 .89 2 2 2zm9 0c1.11 0 2-.89 2-2s-.89-2-2-2-2 .89-2 2 .89 2 2 2z"),
    BUS("M4 16c0 .88.39 1.67 1 2.22V20c0 .55.45 1 1 1h1c.55 0 1-.45 1-1v-1h8v1c0 .55.45 1 1 1h1c.55 0 1-.45 1-1v-1.78c.61-.55 1-1.34 1-2.22V6c0-3.5-3.58-4-8-4s-8 .5-8 4v10zm3.5 1c-.83 0-1.5-.67-1.5-1.5S6.67 14 7.5 14s1.5.67 1.5 1.5S8.33 17 7.5 17zm9 0c-.83 0-1.5-.67-1.5-1.5s.67-1.5 1.5-1.5 1.5.67 1.5 1.5-.67 1.5-1.5 1.5zm1.5-6H6V6h12v5z"),
    KIDS("M6.5 2c1.1 0 2 .9 2 2s-.9 2-2 2-2-.9-2-2 .9-2 2-2zm9 7.5c0 .83.67 1.5 1.5 1.5s1.5-.67 1.5-1.5S17.83 8 17 8s-1.5.67-1.5 1.5zm3 2.5h-2.84c-.58.01-1.14.32-1.45.86l-.92 1.32L9.72 8a2.02 2.02 0 0 0-1.71-1H5c-1.1 0-2 .9-2 2v6h1.5v7h5V11.61L12.03 16h2.2l.77-1.1V22h4v-5h1v-3.5c0-.82-.67-1.5-1.5-1.5z"),
    STAIRS("M19 3H5c-1.1 0-2 .9-2 2v14c0 1.1.9 2 2 2h14c1.1 0 2-.9 2-2V5c0-1.1-.9-2-2-2zm-1 5h-2.42v3.33H13v3.33h-2.58V18H6v-2h2.42v-3.33H11V9.33h2.58V6H18v2z"),
    RV("M20 17v-6c0-1.1-.9-2-2-2H7V7l-3 3 3 3v-2h4v3H4v3c0 1.1.9 2 2 2h2c0 1.66 1.34 3 3 3s3-1.34 3-3h8v-2h-2zm-9 3c-.55 0-1-.45-1-1s.45-1 1-1 1 .45 1 1-.45 1-1 1zm7-6h-4v-3h4v3zM17 2v2H9v2h8v2l3-3z"),
    COST("M11.8 10.9c-2.27-.59-3-1.2-3-2.15 0-1.09 1.01-1.85 2.7-1.85 1.78 0 2.44.85 2.5 2.1h2.21c-.07-1.72-1.12-3.3-3.21-3.81V3h-3v2.16c-1.94.42-3.5 1.68-3.5 3.61 0 2.31 1.91 3.46 4.7 4.13 2.5.6 3 1.48 3 2.41 0 .69-.49 1.79-2.7 1.79-2.06 0-2.87-.92-2.98-2.1h-2.2c.12 2.19 1.76 3.42 3.68 3.83V21h3v-2.15c1.95-.37 3.5-1.5 3.5-3.55 0-2.84-2.43-3.81-4.7-4.4z"),
    FREE("M12.5 6.9c1.78 0 2.44.85 2.5 2.1h2.21c-.07-1.72-1.12-3.3-3.21-3.81V3h-3v2.16c-.53.12-1.03.3-1.48.54l1.47 1.47c.41-.17.91-.27 1.51-.27zM5.33 4.06 4.06 5.33 7.5 8.77c0 2.08 1.56 3.21 3.91 3.91l3.51 3.51c-.34.48-1.05.91-2.42.91-2.06 0-2.87-.92-2.98-2.1h-2.2c.12 2.19 1.76 3.42 3.68 3.83V21h3v-2.15c.96-.18 1.82-.55 2.45-1.12l2.22 2.22 1.27-1.27L5.33 4.06z"),
    SUN("m6.76 4.84-1.8-1.79-1.41 1.41 1.79 1.79 1.42-1.41zM4 10.5H1v2h3v-2zm9-9.95h-2V3.5h2V.55zm7.45 3.91-1.41-1.41-1.79 1.79 1.41 1.41 1.79-1.79zm-3.21 13.7 1.79 1.8 1.41-1.41-1.8-1.79-1.4 1.4zM20 10.5v2h3v-2h-3zm-8-5c-3.31 0-6 2.69-6 6s2.69 6 6 6 6-2.69 6-6-2.69-6-6-6zm-1 16.95h2V19.5h-2v2.95zm-7.45-3.91 1.41 1.41 1.79-1.8-1.41-1.41-1.79 1.8z"),
    HOURS("M11.99 2C6.47 2 2 6.48 2 12s4.47 10 9.99 10C17.52 22 22 17.52 22 12S17.52 2 11.99 2zM12 20c-4.42 0-8-3.58-8-8s3.58-8 8-8 8 3.58 8 8-3.58 8-8 8z M12.5 7H11v6l5.25 3.15.75-1.23-4.5-2.67z"),
    HAZARD("M1 21h22L12 2 1 21zm12-3h-2v-2h2v2zm0-4h-2v-4h2v4z"),
    CHART("m3.5 18.49 6-6.01 4 4L22 6.92l-1.41-1.41-7.09 7.97-4-4L2 16.99z"),
    CAR("M18.92 6.01C18.72 5.42 18.16 5 17.5 5h-11c-.66 0-1.21.42-1.42 1.01L3 12v8c0 .55.45 1 1 1h1c.55 0 1-.45 1-1v-1h12v1c0 .55.45 1 1 1h1c.55 0 1-.45 1-1v-8l-2.08-5.99zM6.5 16c-.83 0-1.5-.67-1.5-1.5S5.67 13 6.5 13s1.5.67 1.5 1.5S7.33 16 6.5 16zm11 0c-.83 0-1.5-.67-1.5-1.5s.67-1.5 1.5-1.5 1.5.67 1.5 1.5-.67 1.5-1.5 1.5zM5 11l1.5-4.5h11L19 11H5z"),
    PLANE("M21 16v-2l-8-5V3.5c0-.83-.67-1.5-1.5-1.5S10 2.67 10 3.5V9l-8 5v2l8-2.5V19l-2 1.5V22l3.5-1 3.5 1v-1.5L13 19v-5.5l8 2.5z"),
    DIM("M20 15.31 23.31 12 20 8.69V4h-4.69L12 .69 8.69 4H4v4.69L.69 12 4 15.31V20h4.69L12 23.31 15.31 20H20v-4.69zM12 18c-3.31 0-6-2.69-6-6s2.69-6 6-6 6 2.69 6 6-2.69 6-6 6z"),
    BRIGHT("M20 8.69V4h-4.69L12 .69 8.69 4H4v4.69L.69 12 4 15.31V20h4.69L12 23.31 15.31 20H20v-4.69L23.31 12 20 8.69zM12 18c-3.31 0-6-2.69-6-6s2.69-6 6-6 6 2.69 6 6-2.69 6-6 6zm0-10c-2.21 0-4 1.79-4 4s1.79 4 4 4 4-1.79 4-4-1.79-4-4-4z");
    val path: Path by lazy { PathParser().parsePathString(d).toPath() }
}
@Composable fun SignIcon(s: Sign, color: Color, size: Dp, struck: Boolean = false, behind: Color = c.card) = Canvas(Modifier.size(size)) { val k = this.size.width / 24; scale(k, k, Offset.Zero) { drawPath(s.path, color)
    if (struck) { drawLine(behind, Offset(3.2f, 2.2f), Offset(22.2f, 21.2f), 5f, StrokeCap.Butt); drawLine(color, Offset(2.5f, 2.5f), Offset(21.5f, 21.5f), 2.2f, StrokeCap.Round) } } }

/** One symbol and what it says. [state] is no when the symbol is struck through. */
class Fact(val sign: Sign, val state: Answer, val words: String, val note: String = "")
private val Length = Regex("""\d[\d.,]* ?(mi|miles?|ft|feet|yards?|km|m)\b""")
fun facts(d: Details, hours: String): List<Fact> = buildList {
    fun ask(s: Sign, a: Answer, yes: String, no: String, what: String) = add(Fact(s, a, when (a) { Answer.YES -> yes; Answer.NO -> no; else -> "$what: not sure" }))
    if (d.stretch.isNotBlank()) add(Fact(Sign.WALK, Answer.YES, d.stretch, Length.find(d.stretch)?.value.orEmpty())) else add(Fact(Sign.WALK, Answer.UNSURE, "Way in: not sure"))
    add(when (d.ground) { Ground.PAVED -> Fact(Sign.ROAD, Answer.YES, "Paved"); Ground.EVEN -> Fact(Sign.GRASS, Answer.YES, "Even ground"); Ground.ROUGH -> Fact(Sign.HILL, Answer.YES, "Rough ground", "Rough"); Ground.STEEP -> Fact(Sign.HILL, Answer.YES, "Steep ground", "Steep"); else -> Fact(Sign.GRASS, Answer.UNSURE, "Ground: not sure") })
    ask(Sign.PARK, d.parking, "Parking", "No parking", "Parking"); ask(Sign.TOILET, d.toilets, "Toilets", "No toilets", "Toilets"); ask(Sign.BUS, d.bus, "Bus or train", "No bus or train", "Bus or train"); ask(Sign.KIDS, d.kids, "Kids OK", "Not for kids", "Kids"); ask(Sign.STAIRS, d.steps, "Has steps", "No steps", "Steps"); ask(Sign.RV, d.rv, "Room for an RV", "No room for an RV", "RV space")
    add(when (d.free) { Answer.YES -> Fact(Sign.FREE, Answer.YES, "Free"); Answer.NO -> Fact(Sign.COST, Answer.YES, "Costs money"); else -> Fact(Sign.COST, Answer.UNSURE, "Cost: not sure") })
    if (hours.startsWith("Daylight")) add(Fact(Sign.SUN, Answer.YES, hours)) else if (hours == "Any hour") add(Fact(Sign.HOURS, Answer.YES, "Open any hour", "24 h")) else add(Fact(Sign.HOURS, Answer.YES, hours, "Hours"))
}

/** A quick row for lists. Anything nobody could confirm is left out here and shows with a question mark on the quest itself. */
@OptIn(ExperimentalLayoutApi::class)
@Composable fun SignRow(l: List<Fact>, behind: Color = c.card) { val known = l.filter { it.state != Answer.UNSURE }
    FlowRow(Modifier.clearAndSetSemantics { contentDescription = known.joinToString(", ") { it.words } }, Arrangement.spacedBy(12.dp), Arrangement.spacedBy(8.dp), itemVerticalAlignment = Alignment.CenterVertically) {
        for (f in known) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) { SignIcon(f.sign, if (f.state == Answer.NO) c.soft else c.text, 22.dp, f.state == Answer.NO, behind); if (f.note.isNotEmpty()) Text(f.note, color = c.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold) } } }

/** Every symbol on the quest. Tapping any of them spells them all out. */
@OptIn(ExperimentalLayoutApi::class)
@Composable fun SignGrid(l: List<Fact>, more: String = "") { var open by rememberSaveable { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable(onClickLabel = if (open) "Hide the words" else "Show the words", role = Role.Button) { open = !open }.then(if (open) Modifier else Modifier.semantics(mergeDescendants = true) { contentDescription = l.joinToString(", ") { it.words } }), Arrangement.spacedBy(10.dp)) {
        if (!open) FlowRow(Modifier.clearAndSetSemantics {}, Arrangement.spacedBy(8.dp), Arrangement.spacedBy(8.dp)) { for (f in l) Box(Modifier.height(52.dp).widthIn(min = 52.dp).clip(RoundedCornerShape(12.dp)).background(c.ground).padding(horizontal = 8.dp), Alignment.Center) { val sure = f.state != Answer.UNSURE
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) { SignIcon(f.sign, if (f.state == Answer.YES) c.accent else c.soft, 30.dp, f.state == Answer.NO, c.ground); if (!sure) Head("?", 20, c.soft) else if (f.note.isNotEmpty()) Text(f.note, color = c.text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold) } } }
        else for (f in l) Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) { SignIcon(f.sign, if (f.state == Answer.YES) c.accent else c.soft, 24.dp, f.state == Answer.NO); Text(f.words, color = if (f.state == Answer.UNSURE) c.soft else c.text) }
        if (open && more.isNotBlank()) Soft(more, size = 15); Soft(if (open) "Tap for symbols" else "Tap for words", size = 15) } }

/** Dragging or tapping along [from] to [to], in parts of the width, sets the lamps. */
@Composable fun Modifier.lampControl(from: Float = 0f, to: Float = 1f): Modifier { val keep = LocalKeepLamp.current; fun set(x: Float, w: Int) { Lamp.level = ((x / w - from) / (to - from)).coerceIn(0f, 1f) }
    return pointerInput(Unit) { detectTapGestures { set(it.x, size.width); keep(Lamp.level) } }.pointerInput(Unit) { detectHorizontalDragGestures(onDragEnd = { keep(Lamp.level) }, onDragCancel = { keep(Lamp.level) }) { ch, _ -> ch.consume(); set(ch.position.x, size.width) } }
        .semantics { contentDescription = "Dial light"; progressBarRangeInfo = ProgressBarRangeInfo(Lamp.level, 0f..1f); setProgress { Lamp.level = it.coerceIn(0f, 1f); keep(Lamp.level); true } } }

/** How bright the dial lamps are, from 0 to 1. Moving the control changes it at once and letting go saves it. */
object Lamp { var level by mutableFloatStateOf(.45f) }
val LocalKeepLamp = staticCompositionLocalOf<(Float) -> Unit> { {} }
/** The same control on its own, for phones too short for the window. */
@Composable fun Dimmer(skin: Skin, width: Dp) { val line = skin.edge; val gold = c.gold; val dark = skin.ground
    Plate(skin, Modifier.width(width), 24.dp, "foot", skin.ground) { Row(Modifier.padding(horizontal = 14.dp).height(44.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { SignIcon(Sign.DIM, c.soft, 20.dp)
        Canvas(Modifier.weight(1f).fillMaxHeight().lampControl()) {
            val y = size.height / 2; val h = 6.dp.toPx(); val r = 11.dp.toPx(); val x = r + (size.width - 2 * r) * Lamp.level
            drawRoundRect(line.copy(alpha = .45f), Offset(0f, y - h / 2), Size(size.width, h), CornerRadius(h)); drawRoundRect(gold, Offset(0f, y - h / 2), Size(x, h), CornerRadius(h)); drawCircle(dark, r + 2.dp.toPx(), Offset(x, y)); drawCircle(line, r, Offset(x, y)); drawCircle(dark, r * .35f, Offset(x, y)) }
        SignIcon(Sign.BRIGHT, c.soft, 22.dp) } } }
