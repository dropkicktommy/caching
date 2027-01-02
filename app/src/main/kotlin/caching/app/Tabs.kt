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
import caching.race.*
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

@Composable fun Races(go: (String) -> Unit, outings: List<Outing>, invites: List<Got>, sent: List<MyQuest>, racing: Boolean, teams: List<FromTeam>, races: List<RaceLog>, take: (String) -> Unit, no: (String) -> Unit, near: () -> Unit, open: (String, String) -> Unit) = Page("Quests", big = "spotQuest", brand = true, tabs = go, action = { Btn("Create", { go("Create Quest") }, Modifier, small = true) }) {
    val ctx = LocalContext.current; val goals = remember(invites.map { it.id }) { invites.mapNotNull { it.goal() } }; val here = remember { lastPlace(ctx) }; val live = outings.filter { it.foundAt == 0L }.mapNotNull { o -> (BuiltIns.all(ctx) + goals).firstOrNull { it.id == o.id }?.let { o to it } }
    if (racing) Active("Race Now", "You’re in a race", "Tap for your dials") { go("Race Now") }
    for ((o, b) in live) if (!o.paused) Active(b.name, "Exploring, no clock", "Tap to pick it back up") { open("Explore", b.id) }
    val my = LocalMe.current; RaceCards(races, my, { a, b, d, f -> Active(a, b, d, f) }) { open("Race", it) }; val asks = invites.filter { it.invite.type == QuestType.RACE && it.reply == Reply.NEW && it.invite.startAt > System.currentTimeMillis() }
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) { Btn("Race Now", { go("Race Now") }, Modifier.weight(1f), Kind.LINE); Btn("Near Me Today", near, Modifier.weight(1f), Kind.LINE) }
    if (live.any { it.first.paused }) { Head("Paused"); for ((o, b) in live) if (o.paused) Card { Row(verticalAlignment = Alignment.CenterVertically) { Column(Modifier.weight(1f)) { Head(b.name, 26); Soft("Explore" + (here?.let { ", about ${roughly(miles(it, b))} mi to go" } ?: "")) }; Btn("Resume", { open("Explore", b.id) }, Modifier, Kind.LINE, small = true) } } }
    val waiting = invites.filter { g -> g.reply == Reply.NEW && goals.any { it.id == g.id } && g.invite.deadline > System.currentTimeMillis() }
    Head("Invites"); for (q in teams) Card { Row(verticalAlignment = Alignment.CenterVertically) { Column(Modifier.weight(1f)) { Head(q.title, 26); Soft("With ${q.crew.name}, from ${q.by}") }; Btn(if (q.race) "Join" else "View", { if (q.link.isNotEmpty()) take(q.link) else open("Explore", q.id) }, Modifier.semantics { contentDescription = (if (q.race) "Join " else "View ") + q.title }, Kind.LINE, small = true) } }
    for (g in asks) Card { Row(verticalAlignment = Alignment.CenterVertically) { Column(Modifier.weight(1f)) { Head(g.invite.name, 26); Soft("From ${g.invite.by}\n${Times.full(g.invite.startAt)}, max ${Times.span(g.invite.maxMs)}") }; Btn("View", { open("Race", g.id) }, Modifier.semantics { contentDescription = "View ${g.invite.name}" }, Kind.LINE, small = true) } }
    for (g in waiting) Card { Row(verticalAlignment = Alignment.CenterVertically) { Column(Modifier.weight(1f)) { Head(g.invite.name, 26); Soft("Explore, from ${g.invite.by}") }; Btn("View", { open("Explore", g.id) }, Modifier.semantics { contentDescription = "View ${g.invite.name}" }, Kind.LINE, small = true) } }
    if (waiting.isEmpty() && teams.isEmpty() && asks.isEmpty()) Card(gap = 4.dp) { Body("No invites yet"); Soft("When a friend texts you one, copy the whole message and paste it here.") }; InviteTools(take, no)
    Head("Organized by You"); for (q in sent) Card { Row(verticalAlignment = Alignment.CenterVertically) { Column(Modifier.weight(1f)) { Head(q.invite.name, 26); Soft(if (q.invite.type == QuestType.RACE) "${Times.full(q.invite.startAt)}, ${races.firstOrNull { it.id == q.id }?.entries?.count { it.yes } ?: 0} entered" else if (q.entries.isEmpty()) "Explore, no answers yet" else "Explore, ${q.entries.count { it.yes }} accepted, ${q.entries.count { it.found }} found") }; Btn("View", { open("Your Quest", q.id) }, Modifier.semantics { contentDescription = "View ${q.invite.name}" }, Kind.LINE, small = true) } }
    if (sent.isEmpty()) Card(gap = 4.dp) { Body("No quests yet"); Soft("Creating one starts with a Spot you’ve stood at.") }
    Head("Sample Quest"); SampleCard({ go("Sample Quest") }, false)
}
@Composable private fun Active(t: String, a: String, b: String, open: () -> Unit) = Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(c.gold).clickable(onClick = open).semantics { role = Role.Button }.padding(18.dp), verticalAlignment = Alignment.CenterVertically) { Column(Modifier.weight(1f)) { Head(t, 30, c.ink); Text(a, color = c.ink, fontWeight = FontWeight.SemiBold); Text(b, color = c.ink) }; Icon(Glyph.CHEVRON, c.ink, 28.dp) }

@Composable fun Discover(go: (String) -> Unit, kind: String, pick: (String) -> Unit, outings: List<Outing>, filters: Set<String>, flip: (String) -> Unit, explore: (String) -> Unit, sample: () -> Unit) = Page("Discover", big = "Discover", tabs = go) {
    Toggle(listOf("All", "Races", "Explore"), kind, pick)
    if (kind != "Races") { if (kind == "All") Head("Built-In Quests"); BuiltInList(outings, kind == "Explore", filters, flip, explore) }
    if (kind == "Explore") return@Page
    if (kind == "All") Head("Public Races")
    Card(gap = 4.dp) { Body("No open races yet"); Soft("Public races open after private ones have been tested with friends. You’ll be able to search here by name, distance and date.") }
    Head("Example Listing"); SampleCard(sample, true)
    Line(Glyph.CHECK, "Approved organizers only", "Every public organizer is checked before they can post")
    Line(Glyph.LOCK, "Your location stays private", "Distances are worked out on your phone")
}

@Composable fun Stat(label: String, value: String, modifier: Modifier, accent: Boolean = false) = Column(modifier.clip(RoundedCornerShape(16.dp)).background(c.card).padding(14.dp)) { Soft(label, size = 15); Head(value, 28, if (accent) c.accent else c.text) }
@Composable private fun Info(t: String, sub: String) = Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(c.card).padding(horizontal = 16.dp, vertical = 14.dp)) { Body(t); Soft(sub, size = 15) }

@Composable fun Profile(me: Me, store: MeStore, outings: List<Outing>, invites: List<Got>, go: (String) -> Unit) {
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
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Stat("Points", "${outings.count { it.foundAt > 0 } + invites.count { it.invite.type == QuestType.RACE && it.foundAt > 0 }}", Modifier.weight(1f)); Stat("Wins", "0", Modifier.weight(1f), true); Stat("Miles", "0", Modifier.weight(1f)) }
        Head("Quest History"); val done = outings.filter { it.foundAt > 0 }.sortedByDescending { it.foundAt }; val ctx = LocalContext.current
        val ran = invites.filter { it.invite.type == QuestType.RACE && it.foundAt > 0 }.sortedByDescending { it.foundAt }; for (g in ran) Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) { Column(Modifier.weight(1f)) { Body(g.invite.name); Soft("Race from ${g.invite.by}", size = 15) }; Soft(date(g.foundAt), size = 15) }
        if (done.isEmpty() && ran.isEmpty()) Soft("Quests you finish show up here. Each one is worth 1 point.")
        val goals = remember(invites.map { it.id }) { invites.mapNotNull { it.goal() } }; for (o in done) (BuiltIns.all(ctx) + goals).firstOrNull { it.id == o.id }?.let { b -> Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) { Column(Modifier.weight(1f)) { Body(b.name); Soft(b.place.ifEmpty { "From ${b.by}" }, size = 15) }; Soft(date(o.foundAt), size = 15) } }
        if (me.hasProfile && !editing) Open("Nickname", me.nickname) { editing = true }
        Open("Teams", "Who you quest with") { go("Teams") }
        Info("Phone, Backup and Payment", "This phone. Backup and payment come in a later build."); Open("Settings", "Accessibility and privacy") { go("Settings") }
        Choices("Dials", Looks, me.look) { t -> store.update { it.copy(look = t) } }
        Head("Color"); Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            for ((n, h) in Hues) { val on = me.color == n
                Box(Modifier.size(48.dp).clip(CircleShape).background(Color(0xFF4A3B78).turned(h)).border(if (on) 4.dp else 1.dp, if (on) c.accent else c.line, CircleShape).clickable { store.update { it.copy(color = n) } }.semantics { contentDescription = n; selected = on; role = Role.RadioButton }) } }
        Choices("Theme", listOf("Match phone", "Light", "Dark"), me.theme) { t -> store.update { it.copy(theme = t) } }
    }
}
