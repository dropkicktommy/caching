package caching.app

import android.os.PowerManager
import android.provider.Settings
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

/** The housing around the dials. Art comes from design/themes/export_app.py, cut into layers so the card, needle and drum can move between them. Standard has none. */
class Skin(val retro: Boolean, val dark: Boolean, private val color: String) { private val hue = Hues[color]
    fun art(layer: String) = "${color.lowercase()}/${if (retro) "retro" else "modern"}_${if (dark) "dark" else "light"}_$layer"
    val print = if (retro) Color(0xFFFFE2A0) else Color(0xFFF7F3FF).turned(hue)
    val edge = when { retro && dark -> Color(0xFF9C7C3E); retro -> Color(0xFF8C7038); dark -> Color(0xFF54457F).turned(hue); else -> Color.White }
    val edgeWidth = if (retro) 1.5.dp else 1.dp
    val plate = (if (dark) Color(0xFF251C40) else Color(0xFFFBF9FF)).turned(hue)
    val ground = (if (dark) Color(0xFF18122B) else Color(0xFFF1EEF9)).turned(hue)
    fun corner(round: Dp) = RoundedCornerShape(if (retro) 9.dp else round)
    /** The dial's bezel and lip in the art's own units, out of a 151 radius. */
    val rim = if (retro) 12f else 10f
    /** The lamps behind the faces. Retro's are amber. Modern's match the chosen color. Their light stays inside the rings. */
    val glow = if (retro) Color(0xFFF0781E) else Color(0xFF8A6BFF).turned(hue)
    val glowStrength = if (retro) 1f else .8f
}
val Looks = listOf("Standard", "Retro", "Modern")
fun skinFor(look: String, dark: Boolean, color: String = "Purple"): Skin? = if (look == "Retro" || look == "Modern") Skin(look == "Retro", dark, if (color in Hues) color else "Purple") else null

/** Art from assets/skins. A few big pictures, so the newest handful stay in memory and the rest are let go. */
private val pictures = android.util.LruCache<String, ImageBitmap>(21)
@Composable fun art(name: String): ImageBitmap { val ctx = LocalContext.current; return remember(name) { pictures[name] ?: ctx.assets.open("skins/$name.webp").use { android.graphics.BitmapFactory.decodeStream(it) }.asImageBitmap().also { pictures.put(name, it) } } }
val LocalSkin = staticCompositionLocalOf<Skin?> { null }

/** One layer of art, [x] to [w] in units where the dials are 350 wide. It may spill past its box, which is how the glow reaches the panel. */
@Composable fun Layer(id: String, unit: Dp, x: Float, y: Float, w: Float, h: Float, alpha: () -> Float = { 1f }) =
    Image(art(id), null, Modifier.layout { m, _ -> val p = m.measure(Constraints.fixed((unit * w).roundToPx(), (unit * h).roundToPx())); layout(0, 0) { p.place((unit * x).roundToPx(), (unit * y).roundToPx()) } }.graphicsLayer { this.alpha = alpha() }, contentScale = ContentScale.FillBounds)

/** A plate the text sits on, with the edge wear that Retro gets. */
@Composable fun Plate(skin: Skin, modifier: Modifier, round: Dp = 18.dp, wear: String? = null, color: Color = skin.plate, edge: Color = skin.edge, edgeWidth: Dp = skin.edgeWidth, content: @Composable BoxScope.() -> Unit) = Box(modifier.clip(skin.corner(round)).background(color).border(edgeWidth, edge, skin.corner(round))) {
    content(); if (skin.retro && wear != null) Image(art("wear/$wear"), null, Modifier.matchParentSize(), contentScale = ContentScale.FillBounds)
}
@Composable fun DialStat(label: String, value: String, modifier: Modifier, second: Boolean = false) { val skin = LocalSkin.current ?: return Stat(label, value, modifier)
    Plate(skin, modifier, wear = if (second) "stat2" else "stat1") { Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
        Soft(label, size = 15); val lit = skin.retro && skin.dark
        Text(value, color = if (lit) Color(0xFFFFD08A) else c.text, style = TextStyle(fontFamily = Condensed, fontWeight = FontWeight.Bold, fontSize = 28.sp, lineHeight = 31.sp, shadow = if (lit) Shadow(Color(0xFFFF9A3C).copy(alpha = .75f * Lamp.level), Offset.Zero, 24f) else null))
    } }
}
@Composable fun DialButton(t: String, onClick: () -> Unit, modifier: Modifier, alert: Boolean = false, wear: String = "btn1") { val skin = LocalSkin.current ?: return Btn(t, onClick, modifier, if (alert) Kind.LINE else Kind.DARK, small = true, edge = c.alert)
    Plate(skin, modifier, 24.dp, wear, edge = if (alert) c.alert else skin.edge, edgeWidth = if (alert) 2.dp else skin.edgeWidth) {
        Box(Modifier.fillMaxWidth().clickable(onClick = onClick).semantics { role = Role.Button }.heightIn(min = 48.dp).padding(horizontal = 8.dp), Alignment.Center) { Text(t, color = c.text, fontWeight = FontWeight.SemiBold, fontSize = 16.sp) } }
}
@Composable fun DialNote(t: String, modifier: Modifier) { val skin = LocalSkin.current ?: return Soft(t, modifier, 15)
    Plate(skin, modifier, 24.dp, "foot", skin.ground) { Soft(t, Modifier.padding(horizontal = 14.dp, vertical = 12.dp), 15) }
}

/** True when the phone is saving battery or the owner has turned animations off. */
@Composable private fun calm(): Boolean { val ctx = LocalContext.current
    return remember { ctx.getSystemService(PowerManager::class.java).isPowerSaveMode || Settings.Global.getFloat(ctx.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f }
}
/** Retro's tubes, with one that can't make up its mind, or Modern's light bar. The knob on its middle bar dims the lamps. */
// Its glow falls behind the buttons, hence the zIndex.
@Composable fun Window(skin: Skin, width: Dp) { val u = width / 350; var lit by remember { mutableFloatStateOf(0f) }
    if (!calm()) LaunchedEffect(skin) {
        if (skin.retro) while (true) { lit = 0f; delay(Random.nextLong(1800, 6500)); repeat(Random.nextInt(2, 6)) { lit = Random.nextFloat() * .8f + .2f; delay(Random.nextLong(30, 140)); lit = Random.nextFloat() * .25f; delay(Random.nextLong(30, 110)) }; if (Random.nextInt(3) == 0) { lit = 1f; delay(Random.nextLong(400, 1600)) } }
        else { var t = 0f; while (true) { lit = (.5f - .5f * sin(t * 2 * PI.toFloat() / 4.5f + PI.toFloat() / 2)); delay(50); t += .05f } }
    }
    Box(Modifier.zIndex(-1f).size(width, u * 80)) { Layer(skin.art("window"), u, -20f, -28f, 390f, 136f)
        Box(Modifier.matchParentSize().drawWithContent { val k = size.width / 350; clipRect(12 * k, 12 * k, 338 * k, 68 * k) { this@drawWithContent.drawContent() } }) { if (skin.retro) Layer(skin.art("windowglow"), u, 0f, 0f, 350f, 80f) { Lamp.level }; Layer(skin.art("windowlit"), u, 0f, 0f, 350f, 80f) { if (skin.retro) lit * Lamp.level else lit } }
        if (!skin.retro) Canvas(Modifier.fillMaxSize()) { val k = size.width / 350; drawRoundRect(Color.Black.copy(alpha = .85f * (1 - Lamp.level)), Offset(10 * k, 10 * k), androidx.compose.ui.geometry.Size(330 * k, 60 * k), androidx.compose.ui.geometry.CornerRadius(12 * k)) }
        val gold = c.gold; val dark = Color(0xFF120D14); Canvas(Modifier.fillMaxSize().lampControl(.13f, .87f)) { val k = size.width / 350; val y = 40 * k; val x = (45.5f + 259 * Lamp.level) * k; val r = 13 * k
            if (!skin.retro) drawLine(dark.copy(alpha = .7f), Offset(45.5f * k, y), Offset(304.5f * k, y), 5 * k, StrokeCap.Round); drawLine(gold, Offset(45.5f * k, y), Offset(x, y), 4 * k, StrokeCap.Round)
            drawCircle(dark.copy(alpha = .45f), r + 3 * k, Offset(x + k, y + 2 * k)); drawCircle(skin.edge, r, Offset(x, y)); drawCircle(Color.White.copy(alpha = .25f), r - 1.5f * k, Offset(x, y), style = androidx.compose.ui.graphics.drawscope.Stroke(1.4f * k)); drawLine(dark, Offset(x, y - r * .6f), Offset(x, y + r * .6f), 3 * k, StrokeCap.Round) }
        for ((s, x) in listOf(Sign.DIM to 14f, Sign.BRIGHT to 316f)) Box(Modifier.offset(u * x, u * 30).size(u * 20).clip(androidx.compose.foundation.shape.CircleShape).background(Color(0xB3120D14)), Alignment.Center) { SignIcon(s, Color(0xFFF3E9C8), u * 15) } }
}
