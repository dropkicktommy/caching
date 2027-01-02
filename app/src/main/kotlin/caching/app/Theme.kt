package caching.app

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.*
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.*
import kotlin.math.*

/** The storyboard colors. [accent] is for text and lines, [gold] for fills. */
class Colors(val ground: Color, val card: Color, val text: Color, val soft: Color, val line: Color, val accent: Color, val alert: Color, val gold: Color = Color(0xFFFFC93C), val ink: Color = Color(0xFF18122B))
val Dark = Colors(Color(0xFF18122B), Color(0xFF251C40), Color(0xFFF7F3FF), Color(0xFFB9AFD3), Color(0xFF54457F), Color(0xFFFFC93C), Color(0xFFFF8A6B))
val Light = Colors(Color(0xFFF1EEF9), Color(0xFFFFFFFF), Color(0xFF1B1430), Color(0xFF5C5178), Color(0xFF8F82B8), Color(0xFF7A4B00), Color(0xFFB03A17))
val LocalColors = staticCompositionLocalOf { Dark }
/** The dark set in the chosen color. Dial faces stay dark in both modes. */
val LocalDial = staticCompositionLocalOf { Dark }

/** Background colors. Each keeps the purple's lightness, so contrast never changes. Hue in degrees and strength, in OKLCH. */
val Hues: Map<String, Pair<Float, Float>?> = mapOf("Purple" to null, "Navy" to (256f to 1f), "Forest" to (158f to .72f), "Oxblood" to (14f to .95f), "Graphite" to (285f to .14f))
fun Color.turned(to: Pair<Float, Float>?): Color { if (to == null) return this
    fun lin(x: Float) = if (x <= .04045f) x / 12.92f else ((x + .055f) / 1.055f).pow(2.4f)
    fun enc(x: Float) = (if (x <= .0031308f) x * 12.92f else 1.055f * x.pow(1 / 2.4f) - .055f).coerceIn(0f, 1f)
    val r = lin(red); val g = lin(green); val b = lin(blue)
    val l = cbrt(.4122214708f * r + .5363325363f * g + .0514459929f * b); val m = cbrt(.2119034982f * r + .6806995451f * g + .1073969566f * b); val s = cbrt(.0883024619f * r + .2817188376f * g + .6299787005f * b)
    val light = .2104542553f * l + .793617785f * m - .0040720468f * s; val a0 = 1.9779984951f * l - 2.428592205f * m + .4505937099f * s; val b0 = .0259040371f * l + .7827717662f * m - .808675766f * s
    val hue = (Math.toDegrees(atan2(b0, a0).toDouble()) + 360) % 360; var strength = hypot(a0, b0); if (hue !in 270.0..325.0 || strength < .006f) return this
    strength *= to.second; val h = Math.toRadians(to.first.toDouble())
    while (true) { val x = strength * cos(h).toFloat(); val y = strength * sin(h).toFloat(); val p = (light + .3963377774f * x + .2158037573f * y).pow(3); val q = (light - .1055613458f * x - .0638541728f * y).pow(3); val t = (light - .0894841775f * x - 1.291485548f * y).pow(3)
        val o = floatArrayOf(4.0767416621f * p - 3.3077115913f * q + .2309699292f * t, -1.2684380046f * p + 2.6097574011f * q - .3413193965f * t, -.0041960863f * p - .7034186147f * q + 1.707614701f * t)
        if (o.all { it in -.002f..1.002f } || strength < .001f) return Color(enc(maxOf(0f, o[0])), enc(maxOf(0f, o[1])), enc(maxOf(0f, o[2])), alpha); strength *= .96f }
}
fun Colors.turned(to: Pair<Float, Float>?) = if (to == null) this else Colors(ground.turned(to), card.turned(to), text.turned(to), soft.turned(to), line.turned(to), accent, alert, gold, ink.turned(to))
val c: Colors @Composable get() = LocalColors.current

private val Barlow = FontFamily(Font(R.font.barlow_400, FontWeight.Normal), Font(R.font.barlow_500, FontWeight.Medium), Font(R.font.barlow_600, FontWeight.SemiBold))
internal val Condensed = FontFamily(Font(R.font.barlow_condensed_600, FontWeight.SemiBold), Font(R.font.barlow_condensed_700, FontWeight.Bold))

@Composable fun AppTheme(choice: String = "Match phone", look: String = "Standard", color: String = "Purple", content: @Composable () -> Unit) {
    val dark = choice == "Dark" || choice != "Light" && isSystemInDarkTheme(); val hue = Hues[color]; val dial = remember(color) { Dark.turned(hue) }; val colors = remember(dark, color) { if (dark) dial else Light.turned(hue) }
    CompositionLocalProvider(LocalColors provides colors, LocalDial provides dial, LocalSkin provides remember(look, dark, color) { skinFor(look, dark, color) }, LocalTextStyle provides TextStyle(fontFamily = Barlow, fontSize = 17.sp, lineHeight = 24.sp, color = colors.text), content = content)
}

@Composable fun Head(t: String, size: Int = 22, color: Color = c.text, modifier: Modifier = Modifier) =
    Text(t, modifier.semantics { heading() }, color = color, fontFamily = Condensed, fontWeight = FontWeight.Bold, fontSize = size.sp, lineHeight = (size * 1.1).sp)
@Composable fun Body(t: String, modifier: Modifier = Modifier, color: Color = c.text) = Text(t, modifier, color = color)
@Composable fun Soft(t: String, modifier: Modifier = Modifier, size: Int = 16) = Text(t, modifier, color = c.soft, fontSize = size.sp, lineHeight = (size * 1.4).sp)

enum class Kind { GOLD, DARK, LINE }
@Composable fun Btn(t: String, onClick: () -> Unit, modifier: Modifier = Modifier.fillMaxWidth(), kind: Kind = Kind.GOLD, enabled: Boolean = true, small: Boolean = false, edge: Color = c.line) {
    val shape = CircleShape
    Box(modifier.alpha(if (enabled) 1f else .45f).clip(shape)
        .background(when (kind) { Kind.GOLD -> c.gold; Kind.DARK -> c.card; Kind.LINE -> Color.Transparent })
        .then(if (kind == Kind.LINE) Modifier.border(2.dp, edge, shape) else Modifier)
        .clickable(enabled, role = Role.Button, onClick = onClick)
        .heightIn(min = if (small) 48.dp else 56.dp).padding(horizontal = 20.dp, vertical = 8.dp), Alignment.Center) {
        Text(t, color = if (kind == Kind.GOLD) c.ink else c.text, fontWeight = FontWeight.SemiBold, fontSize = if (small) 16.sp else 18.sp, textAlign = TextAlign.Center)
    }
}

@Composable fun Card(modifier: Modifier = Modifier, gap: Dp = 8.dp, content: @Composable ColumnScope.() -> Unit) =
    Column(modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(c.card).padding(16.dp), Arrangement.spacedBy(gap), content = content)

@Composable fun Field(label: String, value: String, onChange: (String) -> Unit, hint: String = "", max: Int = 60, lines: Int = 1) = Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
    Soft(label, Modifier.clearAndSetSemantics {}) // the field already says it
    BasicTextField(value, { onChange(it.take(max)) }, Modifier.fillMaxWidth().semantics { contentDescription = label }, singleLine = lines == 1, maxLines = lines,
        textStyle = LocalTextStyle.current, cursorBrush = SolidColor(c.accent), keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
        decorationBox = { inner -> Box(Modifier.fillMaxWidth().heightIn(min = 50.dp).border(2.dp, c.line, RoundedCornerShape(14.dp)).padding(horizontal = 14.dp, vertical = 12.dp), Alignment.CenterStart) { if (value.isEmpty() && hint.isNotEmpty()) Soft(hint); inner() } })
}

@OptIn(ExperimentalLayoutApi::class)
@Composable fun Choices(title: String, options: List<String>, selected: String, onPick: (String) -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    Head(title)
    FlowRow(Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { o -> val on = o == selected
            Box(Modifier.clip(CircleShape).background(if (on) c.gold else c.card).clickable { onPick(o) }.semantics { this.selected = on; role = Role.RadioButton }.heightIn(min = 48.dp).padding(horizontal = 18.dp), Alignment.Center) {
                Text(o, color = if (on) c.ink else c.text, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
            } }
    }
}
private fun Modifier.selectableGroup() = semantics { isTraversalGroup = true }

enum class Glyph { BACK, NOTE, CHECK, LOCK, WARN, CHEVRON, FLAG, SEARCH, PERSON, CALENDAR, CLOCK, PIN, WAY, AIM, TOUR }
@Composable fun Icon(g: Glyph, color: Color = c.text, size: Dp = 20.dp) = Canvas(Modifier.size(size)) {
    val u = this.size.width / 20; val s = Stroke(2.2f * u, cap = StrokeCap.Round, join = StrokeJoin.Round)
    fun line(vararg p: Float, close: Boolean = false) = drawPath(Path().apply { moveTo(p[0] * u, p[1] * u); for (i in 2 until p.size step 2) lineTo(p[i] * u, p[i + 1] * u); if (close) close() }, color, style = s)
    when (g) {
        Glyph.BACK -> line(12f, 4f, 6f, 10f, 12f, 16f)
        Glyph.CHEVRON -> line(8f, 4f, 14f, 10f, 8f, 16f)
        Glyph.FLAG -> line(5f, 17f, 5f, 3f, 15f, 3f, 12f, 7f, 15f, 11f, 5f, 11f)
        Glyph.SEARCH -> { drawCircle(color, 6 * u, androidx.compose.ui.geometry.Offset(9 * u, 9 * u), style = s); line(14f, 14f, 18f, 18f) }
        Glyph.PERSON -> { drawCircle(color, 4 * u, androidx.compose.ui.geometry.Offset(10 * u, 7 * u), style = s); drawPath(Path().apply { moveTo(3 * u, 18 * u); cubicTo(4 * u, 13 * u, 16 * u, 13 * u, 17 * u, 18 * u) }, color, style = s) }
        Glyph.CALENDAR -> { line(3f, 4f, 17f, 4f, 17f, 17f, 3f, 17f, close = true); line(3f, 8.5f, 17f, 8.5f); line(7f, 2f, 7f, 5f); line(13f, 2f, 13f, 5f) }
        Glyph.CLOCK -> { drawCircle(color, 7 * u, center, style = s); line(10f, 6f, 10f, 10f, 12f, 12f) }
        Glyph.PIN -> drawPath(Path().apply { moveTo(10 * u, 18 * u); cubicTo(4 * u, 11 * u, 4 * u, 3 * u, 10 * u, 3 * u); cubicTo(16 * u, 3 * u, 16 * u, 11 * u, 10 * u, 18 * u) }, color, style = s)
        Glyph.WAY -> line(3f, 16f, 17f, 16f, 17f, 12f, 11f, 10f, 9f, 4f, 3f, 4f, close = true)
        Glyph.AIM -> line(10f, 2.5f, 15f, 17f, 10f, 13.5f, 5f, 17f, close = true)
        Glyph.TOUR -> { line(3f, 10f, 17f, 10f); line(3f, 6f, 3f, 14f); line(17f, 6f, 17f, 14f) }
        Glyph.CHECK -> line(4f, 10.5f, 8.5f, 15f, 16f, 6f)
        Glyph.NOTE -> line(3f, 4f, 17f, 4f, 17f, 14f, 9f, 14f, 5f, 17.5f, 5f, 14f, 3f, 14f, close = true)
        Glyph.WARN -> { line(10f, 3f, 18f, 17f, 2f, 17f, close = true); line(10f, 8f, 10f, 12f) }
        Glyph.LOCK -> { line(4f, 9f, 16f, 9f, 16f, 17f, 4f, 17f, close = true); drawPath(Path().apply { moveTo(7 * u, 9 * u); lineTo(7 * u, 6 * u); cubicTo(7 * u, 2 * u, 13 * u, 2 * u, 13 * u, 6 * u); lineTo(13 * u, 9 * u) }, color, style = s) }
    }
}
@Composable fun Line(g: Glyph, t: String, sub: String = "", color: Color = c.accent) = Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
    Box(Modifier.padding(top = 2.dp)) { Icon(g, color) }
    Column { Body(t); if (sub.isNotEmpty()) Soft(sub) }
}
@Composable fun Round(g: Glyph, label: String, outlined: Boolean = false, skin: Skin? = null, onClick: () -> Unit) =
    Box(Modifier.size(48.dp).clip(CircleShape).then(if (skin != null) Modifier.background(skin.plate).border(skin.edgeWidth, skin.edge, CircleShape) else if (outlined) Modifier.border(2.dp, c.line, CircleShape) else Modifier.background(c.card)).clickable(role = Role.Button, onClick = onClick).semantics { contentDescription = label }, Alignment.Center) { Icon(g, if (outlined) c.accent else c.text) }

/** The corner button that sends feedback while the app is being tested. */
@Composable fun Beta(skin: Skin? = null, onClick: () -> Unit) = Box(Modifier.size(48.dp).clip(CircleShape).then(if (skin != null) Modifier.background(skin.plate).border(skin.edgeWidth, skin.edge, CircleShape) else Modifier.border(2.dp, c.line, CircleShape)).clickable(role = Role.Button, onClick = onClick).clearAndSetSemantics { contentDescription = "Beta feedback to the app’s maker"; role = Role.Button; onClick { onClick(); true } }, Alignment.Center) { Text("Beta", color = c.accent, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, maxLines = 1, softWrap = false) }

@Composable fun Switch(t: String, sub: String, on: Boolean, set: (Boolean) -> Unit) = Row(Modifier.fillMaxWidth().clickable { set(!on) }.semantics(mergeDescendants = true) { role = Role.Switch; toggleableState = androidx.compose.ui.state.ToggleableState(on) }.heightIn(min = 52.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
    Column(Modifier.weight(1f)) { Body(t); if (sub.isNotEmpty()) Soft(sub, size = 15) }
    Box(Modifier.size(52.dp, 32.dp).clip(CircleShape).background(if (on) c.gold else c.ground).border(2.dp, if (on) c.gold else c.line, CircleShape).padding(6.dp), if (on) Alignment.CenterEnd else Alignment.CenterStart) { Box(Modifier.size(20.dp).clip(CircleShape).background(if (on) c.ink else c.soft)) } }

/** A label with its answers beside it, or below it when the text is large. */
@OptIn(ExperimentalLayoutApi::class)
@Composable fun <T> Ask(label: String, options: List<T>, selected: T, name: (T) -> String, pick: (T) -> Unit) = FlowRow(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, itemVerticalAlignment = Alignment.CenterVertically) { Body(label, Modifier.padding(vertical = 4.dp)); Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
    for (o in options) { val on = o == selected; Box(Modifier.clip(CircleShape).background(if (on) c.gold else c.card).clickable { pick(o) }.semantics(mergeDescendants = true) { this.selected = on; role = Role.RadioButton; contentDescription = "$label: ${name(o)}" }.heightIn(min = 48.dp).padding(horizontal = 14.dp), Alignment.Center) { Text(name(o), Modifier.clearAndSetSemantics {}, color = if (on) c.ink else c.text, fontWeight = FontWeight.SemiBold, fontSize = 16.sp) } } } }

/** Filters that can each be on or off. */
@OptIn(ExperimentalLayoutApi::class)
@Composable fun Chips(options: List<String>, on: Set<String>, flip: (String) -> Unit) = FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
    for (o in options) { val it = o in on; Box(Modifier.clip(CircleShape).background(if (it) c.gold else c.card).clickable { flip(o) }.semantics { selected = it; role = Role.Checkbox }.heightIn(min = 48.dp).padding(horizontal = 16.dp), Alignment.Center) { Text(o, color = if (it) c.ink else c.text, fontWeight = FontWeight.SemiBold, fontSize = 16.sp) } } }

/** A row that opens another screen. */
@Composable fun Open(t: String, sub: String, g: Glyph? = null, big: Boolean = false, onClick: () -> Unit) = Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(c.card).clickable(role = Role.Button, onClick = onClick).padding(16.dp, 14.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) { if (g != null) Icon(g, c.accent, 26.dp); Column(Modifier.weight(1f)) { if (big) Head(t, 28) else Body(t); Soft(sub, size = if (big) 17 else 15) }; Icon(Glyph.CHEVRON) }
