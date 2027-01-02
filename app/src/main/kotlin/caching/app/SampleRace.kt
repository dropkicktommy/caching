package caching.app

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.*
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
import caching.race.WornNeedle
import kotlinx.coroutines.delay
import kotlin.math.*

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
        Line(Glyph.LOCK, "Secret finish, about 400 mi away", "Public place, visited by Tess. Last 0.2 mi is on foot."); Line(Glyph.PIN, "Sawyer Point Park, 7:30 PM", "Optional meeting point")
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Stat("1st", "$100", Modifier.weight(1f), true); Stat("2nd", "$50", Modifier.weight(1f)); Stat("3rd", "$25", Modifier.weight(1f)) }
    Card(gap = 4.dp) { Head("Clue"); Body("Ten old friends stand nose-down in a field, repainted daily.") }
    Soft("Free entry. Teams of up to 4, all must finish.")
}

/** One stop in the sample: everything runs at real speed here until the viewer fast-forwards. [finish] is the true direction to the finish. */
private class Leg(val miles: Float, val finish: Float, val clock: Long, val mph: Float, val say: String, val aligned: String)
private val Legs = listOf(
    Leg(400f, 270f, 34_938, 60f, "Turn until the needle points up.", "That’s the way to the finish."),
    Leg(100f, 222f, 51_605, 60f, "The road bent. Turn again.", "Back on course."),
    Leg(.38f, 250f, 61_120, 3f, "Final mile. Turn once more.", "Steady and true from here."))

@Composable private fun Live(back: () -> Unit, finish: () -> Unit) {
    var leg by rememberSaveable { mutableIntStateOf(0) }; var jump by remember { mutableFloatStateOf(-1f) }; var here by remember { mutableFloatStateOf(0f) }; var show by rememberSaveable { mutableStateOf("") }; val skin = LocalSkin.current
    val heading by rememberHeading(); var up by remember { mutableStateOf(false) }; var sec by remember { mutableLongStateOf(Legs[leg].clock) }; var miles by remember { mutableFloatStateOf(Legs[leg].miles) }
    val near = miles < 1
    val card = remember { LiveNeedle(WornNeedle(-(heading ?: 300f), 1.5f, quick = 3f, damping = .6f)) }; val needle = remember { LiveNeedle(WornNeedle(-60f)) }; val drum = remember { LiveNeedle(WornNeedle(along(520f * 5280), .012f, round = false, damping = .6f)) }
    LaunchedEffect(Unit) { while (true) { delay(33)
        val from = Legs[leg]; val to = Legs.getOrNull(leg + 1); var way = from.finish
        if (jump >= 0 && to != null) { jump += .033f / 4; val p = minOf(1f, jump); val q = p * p * (3 - 2 * p)
            miles = exp(ln(from.miles) + (ln(to.miles) - ln(from.miles)) * q); sec = from.clock + ((to.clock - from.clock) * q).toLong(); way = from.finish + (to.finish - from.finish) * q
            if (p >= 1f) { leg++; jump = -1f; here = 0f }
        } else { here += .033f; miles = maxOf(.05f, from.miles - from.mph * here / 3600); sec = from.clock + here.toLong() }
        // Turning the phone is what moves the dials. Without a compass sensor, the sample makes one slow turn for you.
        val facing = heading ?: (way + 40 * maxOf(0f, 1 - maxOf(0f, here - 3) / 3) * (if (jump >= 0) 0f else 1f))
        card.step(-facing, .033f); needle.step(way - facing, .033f, if (near) 1f else 0f); drum.step(along(miles * 5280), .033f)
        up = abs(((needle.at + 180) % 360 + 360) % 360 - 180) < 9 } }
    val last = leg == Legs.lastIndex; val moving = jump >= 0
    Box { Page("Red-Eye Run", back, { Row(Modifier.height(64.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        DialNote(if (moving) "Hours go by" else if (up) Legs[leg].aligned else Legs[leg].say, Modifier.weight(1f)); DialButton(if (last) "Finish" else "Fast Forward", { if (last) finish() else if (!moving) jump = 0f }, Modifier.width(if (skin == null) 148.dp else 122.dp)) } }, dials = true) {
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) { val w = maxWidth; val text = androidx.compose.ui.platform.LocalDensity.current.fontScale
            // The dials shrink to fit first, then the window goes, and only then does the page scroll.
            val fixed = w * 130 / 350 + 78.dp * text + 48.dp + 36.dp; val window = w * 80 / 350 + 12.dp; val full = w * 302 / 350
            val roomy = skin != null && maxHeight - fixed - window >= full * .76f; val foot = if (roomy) window else if (skin != null) 56.dp else 0.dp; val dial = minOf(full, maxHeight - fixed - foot).coerceAtLeast(190.dp); val scroll = fixed + foot + dial > maxHeight
            Column(if (scroll) Modifier.fillMaxSize().verticalScroll(rememberScrollState()) else Modifier.fillMaxSize(), Arrangement.spacedBy(12.dp), Alignment.CenterHorizontally) {
                RadioCompass({ needle.at }, { card.at }, "Radio compass. The finish is roughly west.", dial)
                DrumGauge({ drum.at }, if (near) "Under a mile to the finish" else "About ${roughly(miles)} miles to the finish", w)
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) { DialStat("Elapsed", clock(sec), Modifier.weight(1f)); DialStat("Time left of 48 h", clock(172_800 - sec), Modifier.weight(1f), true) }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { listOf("Clue" to "btn1", "Team" to "btn2", "Safety" to "btn3").forEach { (b, wear) -> DialButton(b, { show = b }, Modifier.weight(1f), b == "Safety", wear) } }
                if (roomy) Window(skin!!, w) else if (skin != null) Dimmer(skin, w)
            }
        }
    }
        if (moving) Column(Modifier.align(Alignment.Center).clip(RoundedCornerShape(24.dp)).background(c.gold).padding(horizontal = 28.dp, vertical = 14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            val beat = (jump * 12).toInt() % 3; Head("›".repeat(beat + 1).padEnd(3, ' ') + " Fast Forward", 34, c.ink) }
        if (show.isNotEmpty()) { BackHandler { show = "" }
            Box(Modifier.matchParentSize().background(Color(0x99000000)).clickable(androidx.compose.runtime.remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, null) { show = "" })
            Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)).background(c.ground).clickable(androidx.compose.runtime.remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, null) {}.windowInsetsPadding(WindowInsets.navigationBars).verticalScroll(rememberScrollState()).padding(20.dp), Arrangement.spacedBy(14.dp)) { Head(show, 28)
                when (show) {
                    "Clue" -> Body("Ten old friends stand nose-down in a field, repainted daily.")
                    "Team" -> { Body("Midnight Oil: Dana, Chris, Sam and Jo"); Soft("All four must reach the finish.") }
                    else -> { Line(Glyph.CHECK, "Safety contact", "Someone you trust can follow you and check on you"); Line(Glyph.LOCK, "Reveal Finish", "See the finish on a map at any time. It ends your team’s race."); Line(Glyph.WARN, "Call 911", "With your location on screen", c.alert) }
                }
                Btn("Close", { show = "" }, kind = Kind.LINE) } }
    }
}

@Composable private fun Finished(back: () -> Unit, next: () -> Unit) = Page("Arrival", back, { Btn("View Standings", next); Soft("In a real race, your result sends once you’re a mile away, so nobody knows you’re there.", size = 15) }) {
    Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(4.dp), Alignment.CenterHorizontally) {
        Coin()
        Head("Finished", 60, c.accent); Head("17:06:31", 44); Soft("Saturday, 2:06 PM race time"); Tag()
    }
    Card { Head("Reward Unlocked"); val Ink = LocalDial.current.ground; val Tail = LocalDial.current.line; val Dial = LocalDial.current.card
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

/** The gold coin for a finish. */
@Composable fun Coin() { val Ink = LocalDial.current.ground
    Box(Modifier.size(124.dp).clip(CircleShape).background(Gold), Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) { val u = size.width / 200; for (i in 0 until 72) rotate(i * 5f) { drawLine(Ink, Offset(100 * u, 4 * u), Offset(100 * u, 12 * u), 2.5f * u) }; drawCircle(Ink, 78 * u, style = Stroke(4 * u)) }
            Icon(Glyph.CHECK, Ink, 66.dp)
        }
}
