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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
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
class Skin(val retro: Boolean, val dark: Boolean, val panel: Int, val compass: Int, val glass: Int, val drum: Int, val drumGlass: Int, val window: Int, val windowLit: Int) {
    val print = if (retro) Color(0xFFFFE2A0) else Color(0xFFF7F3FF)
    val edge = when { retro && dark -> Color(0xFF9C7C3E); retro -> Color(0xFF8C7038); dark -> Color(0xFF54457F); else -> Color.White }
    val edgeWidth = if (retro) 1.5.dp else 1.dp
    val plate = if (dark) Color(0xFF251C40) else Color(0xFFFBF9FF)
    val ground = if (dark) Color(0xFF18122B) else Color(0xFFF1EEF9)
    fun corner(round: Dp) = RoundedCornerShape(if (retro) 9.dp else round)
    /** The dial's bezel and lip in the art's own units, out of a 151 radius. */
    val rim = if (retro) 12f else 10f
}
val Looks = listOf("Standard", "Retro", "Modern")
fun skinFor(look: String, dark: Boolean): Skin? = when (look) {
    "Retro" -> if (dark) Skin(true, true, R.drawable.retro_dark_panel, R.drawable.retro_dark_compass, R.drawable.retro_dark_glass, R.drawable.retro_dark_drum, R.drawable.retro_dark_drumglass, R.drawable.retro_dark_window, R.drawable.retro_dark_windowlit)
        else Skin(true, false, R.drawable.retro_light_panel, R.drawable.retro_light_compass, R.drawable.retro_light_glass, R.drawable.retro_light_drum, R.drawable.retro_light_drumglass, R.drawable.retro_light_window, R.drawable.retro_light_windowlit)
    "Modern" -> if (dark) Skin(false, true, R.drawable.modern_dark_panel, R.drawable.modern_dark_compass, R.drawable.modern_dark_glass, R.drawable.modern_dark_drum, R.drawable.modern_dark_drumglass, R.drawable.modern_dark_window, R.drawable.modern_dark_windowlit)
        else Skin(false, false, R.drawable.modern_light_panel, R.drawable.modern_light_compass, R.drawable.modern_light_glass, R.drawable.modern_light_drum, R.drawable.modern_light_drumglass, R.drawable.modern_light_window, R.drawable.modern_light_windowlit)
    else -> null
}
val LocalSkin = staticCompositionLocalOf<Skin?> { null }

/** One layer of art, [x] to [w] in units where the dials are 350 wide. It may spill past its box, which is how the glow reaches the panel. */
@Composable fun Layer(id: Int, unit: Dp, x: Float, y: Float, w: Float, h: Float, alpha: () -> Float = { 1f }) =
    Image(painterResource(id), null, Modifier.layout { m, _ -> val p = m.measure(Constraints.fixed((unit * w).roundToPx(), (unit * h).roundToPx())); layout(0, 0) { p.place((unit * x).roundToPx(), (unit * y).roundToPx()) } }.graphicsLayer { this.alpha = alpha() }, contentScale = ContentScale.FillBounds)

/** A plate the text sits on, with the edge wear that Retro gets. */
@Composable fun Plate(skin: Skin, modifier: Modifier, round: Dp = 18.dp, wear: Int? = null, color: Color = skin.plate, edge: Color = skin.edge, edgeWidth: Dp = skin.edgeWidth, content: @Composable BoxScope.() -> Unit) = Box(modifier.clip(skin.corner(round)).background(color).border(edgeWidth, edge, skin.corner(round))) {
    content(); if (skin.retro && wear != null) Image(painterResource(wear), null, Modifier.matchParentSize(), contentScale = ContentScale.FillBounds)
}
@Composable fun DialStat(label: String, value: String, modifier: Modifier, second: Boolean = false) { val skin = LocalSkin.current ?: return Stat(label, value, modifier)
    Plate(skin, modifier, wear = if (second) R.drawable.retro_wear_stat2 else R.drawable.retro_wear_stat1) { Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
        Soft(label, size = 15); val lit = skin.retro && skin.dark
        Text(value, color = if (lit) Color(0xFFFFD08A) else c.text, style = TextStyle(fontFamily = Condensed, fontWeight = FontWeight.Bold, fontSize = 28.sp, lineHeight = 31.sp, shadow = if (lit) Shadow(Color(0xBFFF9A3C), Offset.Zero, 24f) else null))
    } }
}
@Composable fun DialButton(t: String, onClick: () -> Unit, modifier: Modifier, alert: Boolean = false, wear: Int = R.drawable.retro_wear_btn1) { val skin = LocalSkin.current ?: return Btn(t, onClick, modifier, if (alert) Kind.LINE else Kind.DARK, small = true, edge = c.alert)
    Plate(skin, modifier, 24.dp, wear, edge = if (alert) c.alert else skin.edge, edgeWidth = if (alert) 2.dp else skin.edgeWidth) {
        Box(Modifier.fillMaxWidth().clickable(onClick = onClick).semantics { role = Role.Button }.heightIn(min = 48.dp).padding(horizontal = 8.dp), Alignment.Center) { Text(t, color = c.text, fontWeight = FontWeight.SemiBold, fontSize = 16.sp) } }
}
@Composable fun DialNote(t: String, modifier: Modifier) { val skin = LocalSkin.current ?: return Soft(t, modifier, 15)
    Plate(skin, modifier, 24.dp, R.drawable.retro_wear_foot, skin.ground) { Soft(t, Modifier.padding(horizontal = 14.dp, vertical = 12.dp), 15) }
}

/** True when the phone is saving battery or the owner has turned animations off. */
@Composable private fun calm(): Boolean { val ctx = LocalContext.current
    return remember { ctx.getSystemService(PowerManager::class.java).isPowerSaveMode || Settings.Global.getFloat(ctx.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f }
}
/** Retro's tubes, with one that can't make up its mind, or Modern's light bar. It is only there for looks. */
// Its glow falls behind the buttons, hence the zIndex.
@Composable fun Window(skin: Skin, width: Dp) { val u = width / 350; var lit by remember { mutableFloatStateOf(0f) }
    if (!calm()) LaunchedEffect(skin) {
        if (skin.retro) while (true) { lit = 0f; delay(Random.nextLong(1800, 6500)); repeat(Random.nextInt(2, 6)) { lit = Random.nextFloat() * .8f + .2f; delay(Random.nextLong(30, 140)); lit = Random.nextFloat() * .25f; delay(Random.nextLong(30, 110)) }; if (Random.nextInt(3) == 0) { lit = 1f; delay(Random.nextLong(400, 1600)) } }
        else { var t = 0f; while (true) { lit = (.5f - .5f * sin(t * 2 * PI.toFloat() / 4.5f + PI.toFloat() / 2)); delay(50); t += .05f } }
    }
    Box(Modifier.zIndex(-1f).size(width, u * 80)) { Layer(skin.window, u, -20f, -28f, 390f, 136f); Layer(skin.windowLit, u, 0f, 0f, 350f, 80f) { lit } }
}
