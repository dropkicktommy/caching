package caching.app

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import kotlin.math.*

internal val Gold = Color(0xFFFFC93C)
private val Lume = Color(0xFFF3E9C8); private val Coral = Color(0xFFFF8A6B)

/** Lets the screen redraw as one of the shared worn needles moves. */
class LiveNeedle(private val worn: caching.race.WornNeedle) {
    var at by mutableFloatStateOf(worn.at); private set
    fun step(target: Float, seconds: Float, grease: Float = 0f) { worn.step(target, seconds, grease); at = worn.at }
}

/** "About 400", never closer than the dial itself reads. */
fun roughly(miles: Float): Int { val step = if (miles >= 100) 50 else if (miles >= 10) 5 else 1; return maxOf(1, (miles / step).roundToInt() * step) }

/** Where a distance sits along the drum's tape. Equal steps are equal ratios, so marks get finer as the Spot gets closer, with a true zero at the end. */
fun along(feet: Float) = ln(feet + 30)
private class Mark(val at: Float, val size: Int, val text: String?)
private const val MILE = 5280f
private val Tape: List<Mark> = buildList {
    add(Mark(along(0f), 2, "0")); for (f in 10..90 step 10) add(Mark(along(f.toFloat()), if (f == 50) 2 else 0, if (f == 50) "50" else null))
    fun decade(from: Float, unit: Float, end: Float) { var v = 100
        while (v < 1000) { val x = v * from / 100; val named = v in setOf(100, 150, 200, 300, 400, 500, 700)
            val text = if (named && !(from == 1000f && unit == MILE && v == 400)) (if (x % 1 == 0f) "%.0f" else "%.1f").format(java.util.Locale.ROOT, x) else null
            if (x <= end) add(Mark(along(x * unit), if (named) 2 else if (v % (if (v < 700) 50 else 100) == 0) 1 else 0, text))
            v += if (v < 200) 5 else if (v < 400) 10 else if (v < 700) 20 else 50 } }
    decade(100f, 1f, 999f); decade(1000f, 1f, 4999f); for (d in listOf(1f, 10f, 100f, 1000f, 10_000f)) decade(d, MILE, 25_000f)
}
private val Units = listOf(0f to "SPOT", 80f to "FEET", 250f to "FEET", 800f to "FEET", 2500f to "FEET") + listOf(1.5f, 5f, 16f, 50f, 160f, 500f, 1600f, 5000f, 16_000f).map { it * MILE to "MILES" }

private fun DrawScope.word(m: TextMeasurer, s: String, x: Float, y: Float, size: Float, color: Color, turn: Float, spacing: Float = 0f) {
    val t = m.measure(s, TextStyle(color = color, fontFamily = Condensed, fontWeight = FontWeight.Bold, fontSize = size.toSp(), letterSpacing = spacing.toSp()))
    rotate(turn, Offset(x, y)) { drawText(t, topLeft = Offset(x - t.size.width / 2f, y - t.size.height / 2f)) }
}
private fun DrawScope.shape(u: Float, color: Color, vararg p: Float) = drawPath(Path().apply { moveTo(p[0] * u, p[1] * u); for (i in 2 until p.size step 2) lineTo(p[i] * u, p[i + 1] * u); close() }, color)

/** The radio compass. [needle] points at the finish and [north] turns the card, both in degrees clockwise from the top of the phone. */
@Composable fun RadioCompass(needle: () -> Float, north: () -> Float, label: String, size: Dp) { val m = rememberTextMeasurer(32); val d0 = LocalDial.current; val Tail = d0.line; val Ink = d0.ground; val Dial = d0.card; val skin = LocalSkin.current; val v = size / 302
    Box(Modifier.size(size).semantics { contentDescription = label }) {
        if (skin != null) Layer(skin.art("compass"), v, -44f, -44f, 390f, 390f)
        Canvas(Modifier.fillMaxSize()) { val u = this.size.width / 302; val o = 151 * u; val face = if (skin == null) 139.6f else 151 - skin.rim; val print = skin?.print ?: Lume
            if (skin == null) { drawCircle(Tail); drawCircle(Ink, 143.4f * u); drawCircle(Dial, face * u) }
            else { val k = Lamp.level * skin.glowStrength; drawCircle(Brush.radialGradient(0f to skin.glow.copy(alpha = .20f * k), .55f to skin.glow.copy(alpha = .30f * k), 1f to skin.glow.copy(alpha = .58f * k), center = center, radius = face * u), face * u) }
            rotate(north()) {
                val out = 151 - face + 4
                for (d in 0 until 360 step 5) rotate(d.toFloat()) { drawLine(print.copy(alpha = if (skin?.retro == true) .72f + .28f * ((d * 37 % 101) / 101f) else 1f), Offset(o, out * u), Offset(o, (out + if (d % 30 == 0) 17 else if (d % 10 == 0) 12 else 7) * u), (if (d % 30 == 0) 3f else 1.8f) * u) }
                listOf("N", "3", "6", "E", "12", "15", "S", "21", "24", "W", "30", "33").forEachIndexed { i, s -> val n = s[0].isDigit(); rotate(i * 30f) { word(m, s, o, (out + if (n) 32 else 33) * u, (if (n) 20 else 27) * u, if (n) print else Gold, 0f) } }
            }
            val arrow = floatArrayOf(151f, 59f, 161f, 85f, 154.6f, 85f, 154.6f, 213f, 161f, 221f, 161f, 239f, 151f, 231f, 141f, 239f, 141f, 221f, 147.4f, 213f, 147.4f, 85f, 141f, 85f)
            val blade = floatArrayOf(151f, 55f, 158f, 143f, 144f, 143f); val tail = floatArrayOf(146f, 159f, 156f, 159f, 154f, 213f, 148f, 213f); val slim = skin != null && !skin.retro
            translate(1.5f * u, 2.5f * u) { rotate(needle()) { shape(u, Ink.copy(alpha = .4f), *(if (slim) blade else arrow)) } }
            rotate(needle()) { if (slim) { shape(u, Gold, *blade); shape(u, print.copy(alpha = .5f), *tail) } else shape(u, Gold, *arrow) }
            if (skin == null) { drawCircle(Ink, 14 * u); drawCircle(Tail, 8.5f * u); shape(u, Coral, 151f, 17f, 143.4f, 2f, 158.6f, 2f) }
        }
        if (skin != null) Layer(skin.art("glass"), v, -3f, -3f, 308f, 308f)
    }
}

/** A tape on a drum that slides behind a fixed line. [at] is a place on the tape from [along]. Nobody sees how far it runs. */
@Composable fun DrumGauge(at: () -> Float, label: String, width: Dp) { val m = rememberTextMeasurer(64); val d0 = LocalDial.current; val Tail = d0.line; val Ink = d0.ground; val Dial = d0.card; val Mist = d0.soft; val skin = LocalSkin.current; val v = width / 350
    Box(Modifier.size(width, v * 130).semantics { contentDescription = label }) {
        if (skin != null) Layer(skin.art("drum"), v, -20f, -30f, 390f, 190f)
        Canvas(Modifier.fillMaxSize()) { val u = size.width / 350; val rim = (skin?.rim ?: 10.4f) * u; val w = size.width - 2 * rim; val h = size.height - 2 * rim; val print = skin?.print ?: Lume; val units = if (skin == null) Mist else print
            if (skin == null) { drawRoundRect(Tail, cornerRadius = CornerRadius(22 * u)); drawRoundRect(Ink, Offset(6.6f * u, 6.6f * u), Size(336.8f * u, 116.8f * u), CornerRadius(16 * u)); drawRoundRect(Dial, Offset(rim, rim), Size(w, h), CornerRadius(10 * u)) }
            clipRect(rim, rim, size.width - rim, size.height - rim) {
                if (skin != null) { val k = Lamp.level * skin.glowStrength; val lamp = { a: Float -> skin.glow.copy(alpha = a * k) }; drawRect(Brush.verticalGradient(0f to lamp(.34f), .45f to lamp(.22f), 1f to lamp(.58f), startY = rim, endY = size.height - rim)) }
                val r = w * .56f; val here = at()
                fun turn(p: Float, draw: (Float, Float) -> Unit) { val a = (p - here) * 170 * u / r; if (abs(a) < 1.07f) draw(size.width / 2 + r * sin(a), cos(a)) }
                fun squeezed(s: String, x: Float, y: Float, px: Float, color: Color, k: Float, space: Float = 0f) = scale(maxOf(k, .3f), 1f, Offset(x, y)) { word(m, s, x, y, px, color, 0f, space) }
                for (k in Tape) turn(k.at) { x, z -> val ink = print.copy(alpha = minOf(1f, .35f + z)); val top = rim + h * .1f
                    drawLine(ink, Offset(x, top), Offset(x, top + h * (if (k.size == 2) .34f else if (k.size == 1) .27f else .19f)), (if (k.size == 2) 3f else if (k.size == 1) 1.9f else 1.3f) * maxOf(z, .45f) * u)
                    if (k.text != null) squeezed(k.text, x, rim + h * .575f, 21 * u, ink, z) }
                for ((f, s) in Units) turn(along(f)) { x, z -> squeezed(s, x, rim + h * .83f, 13 * u, units.copy(alpha = minOf(1f, .2f + z)), z, 2 * u) }
            }
            if (skin == null) { drawRoundRect(Brush.horizontalGradient(0f to Ink.copy(alpha = .85f), .25f to Color.Transparent, .75f to Color.Transparent, 1f to Ink.copy(alpha = .85f), startX = rim, endX = size.width - rim), Offset(rim, rim), Size(w, h), CornerRadius(10 * u))
                val b = 130 - 10.4f; shape(u, Gold, 173.5f, 10.4f, 176.5f, 10.4f, 176.5f, b, 173.5f, b); shape(u, Gold, 166f, 10.4f, 184f, 10.4f, 175f, 22.4f); shape(u, Gold, 166f, b, 184f, b, 175f, b - 12) }
        }
        if (skin != null) Layer(skin.art("drumglass"), v, 0f, 0f, 350f, 130f)
    }
}
