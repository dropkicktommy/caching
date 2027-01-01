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

internal val Dial = Color(0xFF251C40); internal val Tail = Color(0xFF54457F); internal val Gold = Color(0xFFFFC93C); internal val Ink = Color(0xFF18122B)
private val Mist = Color(0xFFB9AFD3); private val Lume = Color(0xFFF3E9C8); private val Coral = Color(0xFFFF8A6B)

/** A needle on a light spring. It overshoots, settles and comes to rest a little off, never quite the same twice. */
class Needle(start: Float, private val stiffness: Float = 14f, private val damping: Float = 2.6f) {
    var at by mutableFloatStateOf(start); private set
    private var speed = 0f
    fun step(target: Float, seconds: Float) { val h = seconds / 4; repeat(4) { speed += ((target - at) * stiffness - speed * damping) * h; at += speed * h } }
}

/** "About 400", never closer than the dial itself reads. */
fun roughly(miles: Float): Int { val step = if (miles >= 100) 50 else if (miles >= 10) 5 else 1; return maxOf(1, (miles / step).roundToInt() * step) }

/** A round gauge maximum a comfortable distance past the start, chosen for each quest. */
fun gaugeTop(startMiles: Double): Int {
    val want = startMiles * 1.2; var unit = 1
    while (true) { for (k in listOf(5, 10, 15, 20, 30, 40)) if (k * unit >= want) return k * unit; unit *= 10 }
}

private fun DrawScope.word(m: TextMeasurer, s: String, x: Float, y: Float, size: Float, color: Color, turn: Float, spacing: Float = 0f) {
    val t = m.measure(s, TextStyle(color = color, fontFamily = Condensed, fontWeight = FontWeight.Bold, fontSize = size.toSp(), letterSpacing = spacing.toSp()))
    rotate(turn, Offset(x, y)) { drawText(t, topLeft = Offset(x - t.size.width / 2f, y - t.size.height / 2f)) }
}
private fun DrawScope.shape(u: Float, color: Color, vararg p: Float) = drawPath(Path().apply { moveTo(p[0] * u, p[1] * u); for (i in 2 until p.size step 2) lineTo(p[i] * u, p[i + 1] * u); close() }, color)

/** The radio compass. [needle] points at the finish and [north] turns the card, both in degrees clockwise from the top of the phone. */
@Composable fun RadioCompass(needle: () -> Float, north: () -> Float, label: String, modifier: Modifier) { val m = rememberTextMeasurer(32)
    Canvas(modifier.aspectRatio(1f).semantics { contentDescription = label }) { val u = size.width / 318; val o = 159 * u
        drawCircle(Tail); drawCircle(Ink, 151 * u); drawCircle(Dial, 147 * u)
        rotate(north()) {
            for (d in 0 until 360 step 5) rotate(d.toFloat()) { drawLine(Lume, Offset(o, 16 * u), Offset(o, (if (d % 30 == 0) 34 else if (d % 10 == 0) 29 else 24) * u), (if (d % 30 == 0) 3f else 1.8f) * u) }
            listOf("N", "3", "6", "E", "12", "15", "S", "21", "24", "W", "30", "33").forEachIndexed { i, s -> val n = s[0].isDigit(); rotate(i * 30f) { word(m, s, o, 51 * u, (if (n) 20 else 28) * u, if (n) Lume else Gold, 0f) } }
        }
        rotate(needle()) { shape(u, Gold, 159f, 66f, 170f, 92f, 163f, 92f, 163f, 224f, 170f, 232f, 170f, 252f, 159f, 244f, 148f, 252f, 148f, 232f, 155f, 224f, 155f, 92f, 148f, 92f) }
        drawCircle(Ink, 15 * u); drawCircle(Tail, 9 * u); shape(u, Coral, 159f, 2f, 167f, 18f, 151f, 18f)
    }
}

/** Where a distance sits on the gauge, from -47 to 47 degrees. Miles are even; feet are squeezed so the last steps stay readable. */
fun gaugeAngle(value: Float, top: Int, feet: Boolean) = if (feet) -47 + 94 * log10(value.coerceIn(10f, 10_000f) / 10) / 3 else -47 + 94 * value.coerceIn(0f, top.toFloat()) / top

@Composable fun DistanceGauge(angle: () -> Float, top: Int, feet: Boolean, label: String, modifier: Modifier) { val m = rememberTextMeasurer(32)
    Canvas(modifier.aspectRatio(350f / 150).semantics { contentDescription = label }) { val u = size.width / 350; val cx = 175 * u; val cy = 262 * u; val r = 222 * u
        fun at(a: Float, q: Float) = Offset(cx + q * sin(Math.toRadians(a.toDouble())).toFloat(), cy - q * cos(Math.toRadians(a.toDouble())).toFloat())
        fun mark(a: Float, big: Boolean, text: String?) { drawLine(Lume, at(a, r), at(a, r - (if (big) 17 else 9) * u), (if (big) 2.6f else 1.5f) * u); if (text != null) { val p = at(a, r - 33 * u); word(m, text, p.x, p.y, 16 * u, Lume, a) } }
        drawRoundRect(Tail, cornerRadius = CornerRadius(20 * u)); drawRoundRect(Dial, Offset(5 * u, 5 * u), Size(340 * u, 140 * u), CornerRadius(16 * u))
        drawArc(Lume, -137f, 94f, false, Offset(cx - r, cy - r), Size(2 * r, 2 * r), style = Stroke(2 * u))
        if (feet) { for (d in listOf(10, 100, 1000)) for (k in 1..9) { val big = k == 1 || k == 2 || k == 4; val v = d * k; mark(gaugeAngle(v.toFloat(), top, true), big, if (!big) null else if (v >= 1000) "${v / 1000}K" else "$v") }; mark(47f, true, "10K") }
        else { val big = when (top.toString().trimEnd('0')) { "15", "3" -> 3; "2", "4" -> 4; else -> 5 }
            for (i in 0..big * 5) { val major = i % 5 == 0; val v = top * i / (big * 5.0); mark(-47 + 94f * i / (big * 5), major, if (!major) null else if (v % 1 == 0.0) "%.0f".format(v) else "%.1f".format(v)) } }
        word(m, if (feet) "FEET" else "MILES", cx, 112 * u, 16 * u, Mist, 0f, 2 * u)
        clipRect(5 * u, 5 * u, 345 * u, 145 * u) { rotate(angle(), Offset(cx, cy)) { shape(u, Gold, 172f, 202f, 173.6f, 46f, 176.4f, 46f, 178f, 202f) } }
    }
}
