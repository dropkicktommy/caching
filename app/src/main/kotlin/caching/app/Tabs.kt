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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import java.text.SimpleDateFormat
import java.util.*

@Composable fun Logo(size: Dp) = Box(Modifier.size(size).clip(CircleShape).background(c.gold), Alignment.Center) { Image(painterResource(R.drawable.ic_launcher_foreground), null, Modifier.requiredSize(size * 1.5f)) }

@Composable fun Welcome(look: () -> Unit, sample: () -> Unit) = Page("caChing", bottom = { Btn("Try a Sample Race", sample); Btn("Look Around", look, kind = Kind.LINE) }, brand = true) {
    Column(Modifier.fillMaxWidth().padding(vertical = 12.dp), Arrangement.spacedBy(14.dp), Alignment.CenterHorizontally) { Logo(132.dp); Head("Race to a Secret Finish", 34) }
    Card(gap = 14.dp) {
        Line(Glyph.LOCK, "The finish is a secret", "You get a direction and a distance, never a map")
        Line(Glyph.FLAG, "First one there wins", "Any route, any vehicle, solo or as a team")
        Line(Glyph.PERSON, "Friends set up the races", "They text you an invite, and you accept or reject it")
        Line(Glyph.CHECK, "Free, with no ads or account", "Your races and profile stay on your phone")
    }
}

@Composable private fun When(date: String, max: String) = Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
    for ((g, t) in listOf(Glyph.CALENDAR to date, Glyph.CLOCK to max)) Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) { Icon(g, c.text, 18.dp); Text(t, fontWeight = FontWeight.SemiBold, color = c.text) }
}
@Composable private fun SampleCard(open: () -> Unit, more: Boolean) = Card(gap = 6.dp) {
    Row(verticalAlignment = Alignment.CenterVertically) { Column(Modifier.weight(1f)) { Head("Red-Eye Run", 26); Soft("Sample race, about a minute") }; Btn("View", open, Modifier, Kind.LINE, small = true) }
    When("Fri, 9:00 PM", "Max 48 h")
    if (more) Soft("Meeting point 14 mi, NE\n980 mi from there to the finish")
}

@Composable fun Races(go: (String) -> Unit) = Page("Races", big = "caChing", brand = true, tabs = go, action = { Btn("Create Race", { go("Create Race") }, Modifier, small = true) }) {
    Head("Invites"); Card(gap = 4.dp) { Body("No invites yet"); Soft("To join a race, tap the link an organizer texts you. It opens here.") }
    Head("Organized by You"); Card(gap = 4.dp) { Body("No races yet"); Soft("Create Race starts with a finish you’ve recorded in person.") }
    Head("Sample Race"); SampleCard({ go("Sample Race") }, false)
}

@Composable fun Discover(go: (String) -> Unit, sample: () -> Unit) = Page("Discover", big = "Discover", tabs = go) {
    Card(gap = 4.dp) { Body("No open races yet"); Soft("Public races open after private races have been tested with friends. You’ll be able to search here by name, distance and date.") }
    Head("Example Listing"); SampleCard(sample, true)
    Line(Glyph.CHECK, "Approved organizers only", "Every public organizer is checked before they can post")
    Line(Glyph.LOCK, "Your location stays private", "Distances are worked out on your phone")
}

@Composable fun Stat(label: String, value: String, modifier: Modifier, accent: Boolean = false) = Column(modifier.clip(RoundedCornerShape(16.dp)).background(c.card).padding(14.dp)) { Soft(label, size = 15); Head(value, 28, if (accent) c.accent else c.text) }
@Composable private fun Info(t: String, sub: String) = Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(c.card).padding(horizontal = 16.dp, vertical = 14.dp)) { Body(t); Soft(sub, size = 15) }
@Composable private fun Open(t: String, sub: String, onClick: () -> Unit) = Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(c.card).clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) { Column(Modifier.weight(1f)) { Body(t); Soft(sub, size = 15) }; Icon(Glyph.CHEVRON) }

@Composable fun Profile(me: Me, store: MeStore, go: (String) -> Unit) {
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
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Stat("Finishes", "0", Modifier.weight(1f)); Stat("Wins", "0", Modifier.weight(1f), true); Stat("Points", "0", Modifier.weight(1f)) }
        Head("Race History"); Soft("Races you finish show up here.")
        if (me.hasProfile && !editing) Open("Nickname", me.nickname) { editing = true }
        Info("Race Phone", "This phone"); Info("Identity Backup", "Coming in a later build"); Info("Payment Handle", "Coming in a later build"); Info("Following", "Nobody yet")
        Open("About caChing", "How a race works") { go("Welcome") }
        Choices("Theme", listOf("Match phone", "Light", "Dark"), me.theme) { t -> store.update { it.copy(theme = t) } }
    }
}
