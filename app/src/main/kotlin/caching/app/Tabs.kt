package caching.app

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import caching.race.Outing
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import java.text.SimpleDateFormat
import java.util.*

@Composable fun Logo(size: Dp, modifier: Modifier = Modifier) = Box(modifier.size(size).clip(CircleShape).background(c.gold), Alignment.Center) { Image(painterResource(R.drawable.ic_launcher_foreground), null, Modifier.requiredSize(size * 1.5f)) }

/** The full name, with the icon standing in for the Q. */
@Composable fun Brand(size: Int, modifier: Modifier = Modifier) = Row(modifier.clearAndSetSemantics { contentDescription = "spotQuest"; heading() }, verticalAlignment = Alignment.CenterVertically) {
    Head("spot", size); Logo((size * .86f).dp, Modifier.padding(horizontal = (size * .05f).dp).offset(y = (size * .045f).dp)); Head("uest", size)
}

@Composable fun Welcome(look: () -> Unit, sample: () -> Unit) = Page("spotQuest", bottom = { Btn("Try a Sample Quest", sample); Btn("Look Around", look, kind = Kind.LINE) }, brand = true) {
    Column(Modifier.fillMaxWidth().padding(vertical = 12.dp), Arrangement.spacedBy(14.dp), Alignment.CenterHorizontally) { Logo(132.dp); Head("Find the Secret Spot", 34) }
    Card(gap = 14.dp) {
        Line(Glyph.LOCK, "The finish is a secret", "You get a direction and a distance, never a map")
        Line(Glyph.FLAG, "Race or explore", "Be first there, or go whenever you like")
        Line(Glyph.PERSON, "A friend drops a Spot", "You get a text: accept the Quest, or reject it")
        Line(Glyph.CHECK, "Free, with no ads or account", "Your quests and profile stay on your phone")
    }
}

@Composable private fun When(date: String, max: String) = Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
    for ((g, t) in listOf(Glyph.CALENDAR to date, Glyph.CLOCK to max)) Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) { Icon(g, c.text, 18.dp); Text(t, fontWeight = FontWeight.SemiBold, color = c.text) }
}
@Composable private fun SampleCard(open: () -> Unit, more: Boolean) = Card(gap = 6.dp) {
    Row(verticalAlignment = Alignment.CenterVertically) { Column(Modifier.weight(1f)) { Head("Red-Eye Run", 26); Soft("Sample, about a minute") }; Btn("View", open, Modifier, Kind.LINE, small = true) }
    When("Fri, 9:00 PM", "Max 48 h")
    if (more) Soft("Meeting point 14 mi, NE\nAbout 400 mi from there to the finish")
}

@Composable fun Races(go: (String) -> Unit, outings: List<Outing>, explore: (String) -> Unit) = Page("Quests", big = "spotQuest", brand = true, tabs = go, action = { Btn("Create", { go("Create Quest") }, Modifier, small = true) }) {
    val ctx = LocalContext.current; for (o in outings.filter { it.foundAt == 0L }) BuiltIns.all(ctx).firstOrNull { it.id == o.id }?.let { b ->
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(c.gold).clickable { explore(b.id) }.semantics { role = Role.Button }.padding(18.dp), verticalAlignment = Alignment.CenterVertically) { Column(Modifier.weight(1f)) { Head(b.name, 30, c.ink); Text("Exploring, no clock", color = c.ink, fontWeight = FontWeight.SemiBold); Text("Tap to pick it back up", color = c.ink) }; Icon(Glyph.CHEVRON, c.ink, 28.dp) } }
    Head("Invites"); Card(gap = 4.dp) { Body("No invites yet"); Soft("To join one, tap the link a friend texts you. It opens here.") }
    Head("Organized by You"); Card(gap = 4.dp) { Body("No quests yet"); Soft("Creating one starts with a Spot you’ve stood at.") }
    Head("Sample Quest"); SampleCard({ go("Sample Quest") }, false)
}

@Composable fun Discover(go: (String) -> Unit, kind: String, pick: (String) -> Unit, outings: List<Outing>, explore: (String) -> Unit, sample: () -> Unit) = Page("Discover", big = "Discover", tabs = go) {
    Toggle(listOf("All", "Races", "Explore"), kind, pick)
    if (kind != "Races") { if (kind == "All") Head("Built-In Quests"); BuiltInList(outings, explore) }
    if (kind == "Explore") return@Page
    if (kind == "All") Head("Public Races")
    Card(gap = 4.dp) { Body("No open races yet"); Soft("Public races open after private ones have been tested with friends. You’ll be able to search here by name, distance and date.") }
    Head("Example Listing"); SampleCard(sample, true)
    Line(Glyph.CHECK, "Approved organizers only", "Every public organizer is checked before they can post")
    Line(Glyph.LOCK, "Your location stays private", "Distances are worked out on your phone")
}

@Composable fun Stat(label: String, value: String, modifier: Modifier, accent: Boolean = false) = Column(modifier.clip(RoundedCornerShape(16.dp)).background(c.card).padding(14.dp)) { Soft(label, size = 15); Head(value, 28, if (accent) c.accent else c.text) }
@Composable private fun Info(t: String, sub: String) = Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(c.card).padding(horizontal = 16.dp, vertical = 14.dp)) { Body(t); Soft(sub, size = 15) }
@Composable private fun Open(t: String, sub: String, onClick: () -> Unit) = Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(c.card).clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) { Column(Modifier.weight(1f)) { Body(t); Soft(sub, size = 15) }; Icon(Glyph.CHEVRON) }

@Composable fun Profile(me: Me, store: MeStore, outings: List<Outing>, go: (String) -> Unit) {
    var editing by rememberSaveable { mutableStateOf(!me.hasProfile) }; var name by rememberSaveable { mutableStateOf(me.nickname) }; var failed by remember { mutableStateOf(false) }
    Page("Profile", big = me.nickname.ifEmpty { "Profile" }, tabs = go) {
        if (me.hasProfile) Soft("Racing since ${SimpleDateFormat("MMMM yyyy", Locale.getDefault()).format(Date(me.since))}")
        if (editing) Card(gap = 12.dp) {
            Head(if (me.hasProfile) "Edit Nickname" else "Create Profile", 26, c.accent)
            Field("Nickname", name, { name = it.take(24) }, "What racers see")
            Soft("No email or password. Your profile is a key stored on this phone.")
            if (failed) Line(Glyph.WARN, "The profile couldn’t be saved", "Try again, or send feedback", c.alert)
            Btn("Save Profile", { try { store.save(name.trim()); editing = false; failed = false } catch (e: Exception) { failed = true } }, enabled = name.trim().length >= 2)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Stat("Points", "${outings.count { it.foundAt > 0 }}", Modifier.weight(1f)); Stat("Wins", "0", Modifier.weight(1f), true); Stat("Miles", "0", Modifier.weight(1f)) }
        Head("Quest History"); val done = outings.filter { it.foundAt > 0 }.sortedByDescending { it.foundAt }; val ctx = LocalContext.current
        if (done.isEmpty()) Soft("Quests you finish show up here. Each one is worth 1 point.")
        for (o in done) BuiltIns.all(ctx).firstOrNull { it.id == o.id }?.let { b -> Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) { Column(Modifier.weight(1f)) { Body(b.name); Soft(b.place, size = 15) }; Soft(date(o.foundAt), size = 15) } }
        if (me.hasProfile && !editing) Open("Nickname", me.nickname) { editing = true }
        Info("Quest Phone", "This phone"); Info("Identity Backup", "Coming in a later build"); Info("Payment Handle", "Coming in a later build"); Info("Following", "Nobody yet")
        Open("About spotQuest", "How a quest works") { go("Welcome") }
        Choices("Dials", Looks, me.look) { t -> store.update { it.copy(look = t) } }
        Head("Color"); Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            for ((n, h) in Hues) { val on = me.color == n
                Box(Modifier.size(48.dp).clip(CircleShape).background(Color(0xFF4A3B78).turned(h)).border(if (on) 4.dp else 1.dp, if (on) c.accent else c.line, CircleShape).clickable { store.update { it.copy(color = n) } }.semantics { contentDescription = n; selected = on; role = Role.RadioButton }) } }
        Choices("Theme", listOf("Match phone", "Light", "Dark"), me.theme) { t -> store.update { it.copy(theme = t) } }
    }
}
