package caching.app

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.background
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlin.math.*

private val Dial = Color(0xFF251C40); private val Tail = Color(0xFF54457F); private val Mist = Color(0xFFB9AFD3); private val Gold = Color(0xFFFFC93C); private val Ink = Color(0xFF18122B)

/** The live race compass. [needle] is the finish and [north] is north, both in degrees clockwise from the top of the phone. */
@Composable fun Compass(needle: Float, north: Float, label: String, modifier: Modifier) = Box(modifier.aspectRatio(1f).semantics(mergeDescendants = true) { contentDescription = label }, Alignment.Center) {
    Canvas(Modifier.fillMaxSize()) { val u = size.width / 318
        fun tri(vararg p: Float) = Path().apply { moveTo(p[0] * u, p[1] * u); for (i in 2 until p.size step 2) lineTo(p[i] * u, p[i + 1] * u); close() }
        drawCircle(Dial); for (i in 0 until 90) rotate(i * 4f) { drawLine(Gold, Offset(159 * u, 5 * u), Offset(159 * u, 21 * u), 3 * u) }
        drawCircle(Tail, 126 * u, style = Stroke(2 * u))
        rotate(needle) { drawPath(tri(159f, 76f, 182f, 172f, 159f, 157f, 136f, 172f), Gold); drawPath(tri(159f, 242f, 172f, 179f, 159f, 172f, 146f, 179f), Tail) }
        drawCircle(Ink, 8 * u)
    }
    BoxWithConstraints(Modifier.fillMaxSize().clearAndSetSemantics {}) { val r = maxWidth * .335f
        listOf("N", "E", "S", "W").forEachIndexed { i, s -> val a = Math.toRadians(north + i * 90.0); Box(Modifier.fillMaxSize(), Alignment.Center) { Head(s, 24, Mist, Modifier.offset(r * sin(a).toFloat(), r * -cos(a).toFloat())) } }
    }
}
private fun clock(s: Long) = "%d:%02d:%02d".format(s / 3600, s / 60 % 60, s % 60)

/** Storyboards 1.2, 2.1, 2.4 and 2.5 with made-up numbers, so anyone can see what a race is before they're in one. */
@Composable fun SampleRace(leave: () -> Unit) {
    var step by rememberSaveable { mutableIntStateOf(0) }
    BackHandler { if (step == 0) leave() else step -= 1 }
    val back: () -> Unit = { if (step == 0) leave() else step -= 1 }
    key(step) { when (step) { 0 -> Invite(back, leave) { step = 1 }; 1 -> Live(back) { step = 2 }; 2 -> Finished(back) { step = 3 }; else -> Results(back, leave) } }
}

@Composable private fun Tag() = Soft("Sample quest. Nothing here is real.", size = 15)

@Composable private fun Invite(back: () -> Unit, leave: () -> Unit, accept: () -> Unit) = Page("Quest Invite", back, { Btn("Humbly Accept", accept); Btn("Vehemently Reject", leave, kind = Kind.LINE) }) {
    Column { Head("Red-Eye Run", 44, c.accent); Soft("Organized by Tess R., in your contacts"); Tag() }
    Card(gap = 12.dp) {
        Line(Glyph.CALENDAR, "Friday, 9:00 PM", "Your local time"); Line(Glyph.CLOCK, "Max 48 hours", "Ends Sunday, 9:00 PM")
        Line(Glyph.LOCK, "Secret finish, 980 mi away", "Public place, visited by Tess. Last 0.2 mi is on foot."); Line(Glyph.PIN, "Sawyer Point Park, 7:30 PM", "Optional meeting point")
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Stat("1st", "$100", Modifier.weight(1f), true); Stat("2nd", "$50", Modifier.weight(1f)); Stat("3rd", "$25", Modifier.weight(1f)) }
    Card(gap = 4.dp) { Head("Clue"); Body("Ten old friends stand nose-down in a field, repainted daily.") }
    Soft("Free entry. Teams of up to 4, all must finish.")
}

@Composable private fun Live(back: () -> Unit, finish: () -> Unit) {
    var t by rememberSaveable { mutableFloatStateOf(0f) }; var show by rememberSaveable { mutableStateOf("") }
    LaunchedEffect(Unit) { while (t < 1f) { delay(50); t = minOf(1f, t + 50f / 30_000) }; finish() }
    val left = 412 * (1 - t).pow(1.3f); val sec = 34_938L + (t * 26_653).toLong(); val turn = -28 + 46 * sin(t * 19) * (1 - t * .5f); val bearing = ((272 + 9 * sin(t * 7)).roundToInt() + 360) % 360
    Page("Red-Eye Run", back, { Btn("Skip to the Finish", finish, kind = Kind.LINE, small = true); Soft("Sample quest. In a real one, the needle follows your phone.", size = 15) }) {
        Row(verticalAlignment = Alignment.Bottom) {
            Head(if (left < 10) "%.1f".format(left) else left.roundToInt().toString(), 92, c.accent); Head(" mi", 36, modifier = Modifier.weight(1f).padding(bottom = 8.dp))
            Column(Modifier.padding(bottom = 4.dp), horizontalAlignment = Alignment.End) { Head("$bearing°", 44); Soft("West") }
        }
        Box(Modifier.fillMaxWidth(), Alignment.Center) { Compass(turn, turn - bearing, "Compass needle pointing to the finish, west", Modifier.fillMaxWidth(.9f)) }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) { Stat("Elapsed", clock(sec), Modifier.weight(1f)); Stat("Time left of 48 h", clock(172_800 - sec), Modifier.weight(1f)) }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { for (b in listOf("Clue", "Team", "Safety")) Btn(b, { show = if (show == b) "" else b }, Modifier.weight(1f), if (b == "Safety") Kind.LINE else Kind.DARK, small = true, edge = c.alert) }
        when (show) {
            "Clue" -> Card { Body("Ten old friends stand nose-down in a field, repainted daily.") }
            "Team" -> Card { Body("Midnight Oil: Dana, Chris, Sam and Jo"); Soft("All four must reach the finish.") }
            "Safety" -> Card(gap = 12.dp) { Line(Glyph.CHECK, "Safety contact", "Someone you trust can follow you and check on you"); Line(Glyph.LOCK, "Reveal Finish", "See the finish on a map at any time. It ends your team’s race."); Line(Glyph.WARN, "Call 911", "With your location on screen", c.alert) }
        }
    }
}

@Composable private fun Finished(back: () -> Unit, next: () -> Unit) = Page("Arrival", back, { Btn("View Standings", next); Soft("In a real race, your result sends once you’re a mile away, so nobody knows you’re there.", size = 15) }) {
    Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(4.dp), Alignment.CenterHorizontally) {
        Box(Modifier.size(124.dp).clip(CircleShape).background(Gold), Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) { val u = size.width / 200; for (i in 0 until 72) rotate(i * 5f) { drawLine(Ink, Offset(100 * u, 4 * u), Offset(100 * u, 12 * u), 2.5f * u) }; drawCircle(Ink, 78 * u, style = Stroke(4 * u)) }
            Icon(Glyph.CHECK, Ink, 66.dp)
        }
        Head("Finished", 60, c.accent); Head("17:06:31", 44); Soft("Saturday, 2:06 PM race time"); Tag()
    }
    Card { Head("Reward Unlocked")
        Canvas(Modifier.fillMaxWidth().aspectRatio(318f / 150).clip(RoundedCornerShape(12.dp)).semantics { contentDescription = "Cars standing nose-down in a field at dawn" }) { val u = size.width / 318
            drawRect(Color(0xFFFF8A6B)); drawCircle(Gold, 34 * u, Offset(240 * u, 92 * u)); drawRect(Ink, Offset(0f, 108 * u), Size(size.width, 42 * u))
            for (i in 0 until 10) { val x = (26 + i * 29) * u; rotate(-28f, Offset(x, 112 * u)) { drawRoundRect(listOf(Tail, Color(0xFFF7F3FF), Dial)[i % 3], Offset(x - 8 * u, 54 * u), Size(17 * u, 62 * u), androidx.compose.ui.geometry.CornerRadius(4 * u)); drawRect(Ink, Offset(x - 8 * u, 72 * u), Size(17 * u, 12 * u)) } }
        }
        Body("You found them. Bring paint next time.") }
    Card { Row { Soft("Team finish", Modifier.weight(1f)); Body("3 of 4 arrived") } }
}

@Composable private fun Results(back: () -> Unit, leave: () -> Unit) = Page("Standings", back, { Card { Body("Prizes are paid after Tess approves the results.") }; Btn("Back to Quests", leave) }) {
    Card(gap = 2.dp) { Head("Provisional"); Soft("Waiting on 3 racers. Final by Sunday, 11:00 PM."); Tag() }
    for ((n, a, b, t) in listOf(listOf("1", "Midnight Oil", "Team of 4, $100", "17:31"), listOf("2", "Marcus and Lee", "Team of 2, $50", "18:02"), listOf("3", "Priya S.", "Solo, $25", "18:47"), listOf("4", "Tom B.", "Solo", "19:15"), listOf("5", "Gas Station Sushi", "2 of 4 arrived", "Racing"))) Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { Head(n, 30, if (n == "1") c.accent else c.text, Modifier.width(30.dp)); Column(Modifier.weight(1f)) { Body(a); Soft(b, size = 15) }; Head(t, 24) }
        Box(Modifier.fillMaxWidth().height(1.dp).background(c.line)) }
    Soft("A team’s time is set by its last member to arrive. Entry is always free.")
}
