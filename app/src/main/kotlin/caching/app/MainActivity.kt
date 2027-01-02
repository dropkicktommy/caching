package caching.app

import android.Manifest.permission.ACCESS_COARSE_LOCATION
import android.Manifest.permission.ACCESS_FINE_LOCATION
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.zIndex
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import caching.race.*
import java.io.File
import java.text.DateFormat
import java.util.Date
import java.util.UUID
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val arriving = mutableStateOf<String?>(null)
    /** A tapped link, or a message shared from a texting app. */
    private fun take(i: Intent?) { val t = when (i?.action) { Intent.ACTION_VIEW -> i.dataString; Intent.ACTION_SEND -> i.getStringExtra(Intent.EXTRA_TEXT); else -> null }; if (t != null && i!!.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY == 0) arriving.value = t }
    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); take(intent) }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState); enableEdgeToEdge(); if (savedInstanceState == null) take(intent); val kept = Kept.of(this)
        setContent { App(kept.spots, kept.me, kept.outings, kept.got, kept.mine, kept.now, kept.crews, kept.hikes, kept.timed, arriving.value) { arriving.value = null } }
    }
}
/** The app's files, opened once however many times its window is rebuilt. */
class Kept private constructor(dir: File) { val spots = SpotStore(File(dir, "spots.json")); val me = MeStore(File(dir, "me.json")); val outings = OutingStore(File(dir, "outings.json")); val got = GotStore(File(dir, "got.json")); val mine = MineStore(File(dir, "mine.json")); val now = NowStore(File(dir, "now.json"), me); val crews = CrewStore(File(dir, "crews.json"), me); val hikes = HikeStore(File(dir, "hikes")); val timed = TimedStore(File(dir, "timed.json"), me, got, mine)
    companion object { @Volatile private var it: Kept? = null; fun of(ctx: android.content.Context) = it ?: synchronized(this) { it ?: Kept(ctx.applicationContext.filesDir).also { k -> it = k } } } }

private fun side(f: File?) = f ?: File.createTempFile("spare", ".json").also { it.delete() }

/** [screen] is a name, plus the id of a spot or quest it's about. */
@Composable fun App(store: SpotStore, me: MeStore, outings: OutingStore, got: GotStore = remember { GotStore(side(null)) }, mine: MineStore = remember { MineStore(side(null)) }, now: NowStore = remember { NowStore(side(null), me) }, crews: CrewStore = remember { CrewStore(side(null), me) }, hikes: HikeStore = remember { HikeStore(File(side(null).path + ".hikes")) }, timed: TimedStore = remember { TimedStore(side(null), me, got, mine) }, arriving: String? = null, taken: () -> Unit = {}) {
    val my by me.me.collectAsState(); val ctx = LocalContext.current
    var screen by rememberSaveable { mutableStateOf(if (my.welcomed) "Quests" else "Welcome") }; var again by rememberSaveable { mutableStateOf<String?>(null) }
    val spots by store.spots.collectAsState(); val out by outings.outings.collectAsState(); val invites by got.all.collectAsState(); val sent by mine.all.collectAsState(); val race by now.game.collectAsState()
    var from by rememberSaveable { mutableStateOf("Quests") }; var kind by rememberSaveable { mutableStateOf("All") }; var filters by rememberSaveable { mutableStateOf(listOf<String>()) }; var wrong by rememberSaveable { mutableStateOf("") }; var join by remember { mutableStateOf<Room?>(null) }; var fetch by remember { mutableStateOf<caching.core.LinkMessage?>(null) }; val main = rememberCoroutineScope(); val teams by crews.all.collectAsState(); var invited by remember { mutableStateOf<Arrived.Team?>(null) }; var with by rememberSaveable { mutableStateOf("" to "") }
    androidx.lifecycle.compose.LifecycleStartEffect(Unit) { crews.open(); timed.open(); timed.late(); WakeReceiver.set(ctx, timed.due(ctx, false)); onStopOrDispose { crews.close(); timed.close() } }; val races by timed.all.collectAsState()
    val parent = mapOf("Record a Spot" to "Saved Spots", "Saved Spots" to "Create Quest", "Create Explore" to "Create Quest", "Create Race" to "Create Quest", "Privacy" to "Settings", "Explore Privacy" to "Privacy", "Settings" to "Profile", "Teams" to "Profile")
    fun go(s: String, id: String? = null) { if (s == "Explore" && screen != "Explore") from = screen; if (s == "Record a Spot") from = screen; if (s != "Race Now") join = null; again = id; screen = s }
    val back: String? = when (screen) { "Welcome" -> if (my.welcomed) "Settings" else null; "Quests" -> null; "Explore" -> from; "Record a Spot" -> if (from == "Explore") "Quests" else if (from in setOf("Create Explore", "Create Race", "Create Quest")) from else "Saved Spots"; else -> parent[screen] ?: "Quests" }
    /** Once someone is in the team, the quest in its link opens too. */
    fun ready(a: Arrived.Team) { val b = BuiltIns.all(ctx).firstOrNull { it.id == a.link.quest }; screen = "Quests"; if (b == null) go("Teams") else { with = b.id to a.link.crew.id; go("Explore", b.id) } }
    fun take(text: String) { when (val a = receive(text, my, got)) { is Arrived.No -> wrong = a.why; is Arrived.Quest -> { screen = "Quests"; val g = got.all.value.firstOrNull { it.id == a.id }; if (g?.invite?.type == QuestType.RACE) { timed.track(g); go("Race", a.id) } else go("Explore", a.id) }; is Arrived.Signal -> if (timed.log(a.note.why) == null) wrong = "That start signal is for a race you haven’t joined." else { val id = a.note.why; if (timed.log(id)!!.organizer == a.note.from) timed.update(id) { it.copy(notes = it.notes + a.note.copy(why = "")) }; go("Race", id) }; is Arrived.Fetch -> fetch = a.code; is Arrived.Team -> if (crews.all.value.any { it.id == a.link.crew.id }) ready(a) else { invited = a; go("Join Team") }; is Arrived.Join -> if (race != null && race!!.room != a.room) wrong = "You’re already in a race. Leave it first." else { go("Race Now"); join = a.room } } }
    LaunchedEffect(arriving) { if (arriving != null) { if (!my.welcomed) { me.update { it.copy(welcomed = true) }; screen = "Quests" }; take(arriving); taken() } }
    fun answer(id: String, e: Entry) = got.update(id) { it.copy(entry = e.copy(name = me.me.value.nickname.ifBlank { "Someone" }, at = maxOf(System.currentTimeMillis() / 1000, (it.entry?.at ?: 0) + 1)), delivered = false, foundAt = if (e.found) System.currentTimeMillis() else it.foundAt, reply = if (e.yes) Reply.ACCEPTED else Reply.REJECTED) }
    Replies(got, me)
    remember { my.lamp.also { Lamp.level = it } }
    AppTheme(my.theme, my.look, my.color) { CompositionLocalProvider(LocalMe provides my, LocalKeepLamp provides { l -> me.update { it.copy(lamp = l) } }, LocalCrews provides crews, LocalHikes provides hikes) {
        BackHandler(back != null) { go(back!!) }
        Box { key(screen) {
            when (screen) {
                "Welcome" -> Welcome({ me.update { it.copy(welcomed = true) }; go("Quests") }, { me.update { it.copy(welcomed = true) }; go("Sample Quest") })
                "Discover" -> Discover(::go, kind, { kind = it }, out, filters.toSet(), { f -> filters = if (f in filters) filters - f else filters + f }, { go("Explore", it) }) { go("Sample Quest") }
                "Explore" -> key(again) { val b = BuiltIns.all(ctx).firstOrNull { it.id == again }; val g = invites.firstOrNull { it.id == again }; val more = { kind = "Explore"; filters = emptyList(); go("Discover") }
                    val id = again.orEmpty(); val mineNow = out.firstOrNull { it.id == id }; val title = b?.name ?: g?.invite?.name.orEmpty(); val link = if (b == null) g?.link.orEmpty() else ""
                    val crew = teams.firstOrNull { t -> t.id == mineNow?.crew } ?: teams.firstOrNull { with == id to it.id } ?: if (mineNow == null) teams.firstOrNull { t -> Crews.quests(t, my.blocked).any { it.id == id && it.by != my.pubkey } } else null
                    fun along(t: Crew) { outings.update(id) { it.copy(crew = t.id) }; crews.go(t.id, id, title, link); crews.say(t.id, id, CrewType.GOING) }
                    val accepted = { if (crew != null) along(crew) }; val reject = { if (crew != null && Crews.quests(crew).any { it.id == id }) crews.say(crew.id, id, CrewType.PASS) }
                    val slot: (@Composable (() -> Unit) -> Unit)? = if (b == null && link.isEmpty()) null else { close -> TeamSlot(crew, me, id, title, mineNow != null, close) { t -> with = id to t.id; if (mineNow != null) along(t) } }
                    if (b == null && mineNow == null) FriendInvite(g, my, me, got, outings, { go("Quests") }, crew, accepted, reject, slot) { e -> answer(id, e) }
                    else ExploreQuest(b ?: remember(again) { g?.goal() }, outings, me, { go(from) }, more, { go("Record a Spot") }, { go("Quests") }, { e -> if (g != null) answer(g.id, e); if (crew != null) crews.say(crew.id, id, if (e.found) CrewType.FOUND else CrewType.STOPPED) }, crew, accepted, { reject(); go(from) }, slot) }
                "Join Team" -> invited?.let { a -> JoinTeam(a.link, a.from, me, { go("Quests") }) { ready(a) } } ?: LaunchedEffect(Unit) { go("Quests") }
                "Teams" -> TeamsPage(me) { go("Profile") }
                "Profile" -> Profile(my, me, out, invites, ::go)
                "Settings" -> SettingsPage(my, me, { go("Profile") }, ::go)
                "Privacy" -> PrivacyPage({ go("Settings") }, ::go)
                "Explore Privacy" -> ExplorePrivacy({ go("Privacy") })
                "Sample Quest" -> SampleRace { go("Quests") }
                "Create Quest" -> QuestTypes(::go) { go("Quests") }
                "Create Explore" -> CreateExplore(spots, my, me, mine, { go("Create Quest") }, { go("Record a Spot") }) { go("Your Quest", it) }
                "Create Race" -> CreateRace(spots, my, me, mine, timed, { go("Create Quest") }, { go("Record a Spot") }) { go("Your Quest", it) }
                "Race" -> key(again) { val g = invites.firstOrNull { it.id == again }; val l = races.firstOrNull { it.id == again }; if (g == null || l == null) LaunchedEffect(Unit) { if (g != null) timed.track(g) else go("Quests") } else if (l.entry(my.pubkey) == null) RaceInvite(g, l, my, me, got, timed) { go("Quests") } else TimedRace(l, my, me, timed, { go("Quests") }, { wrong = it }, ::take) }
                "Your Quest" -> if (sent.any { it.id == again && it.invite.type == QuestType.RACE }) { val q = sent.first { it.id == again }; val l = races.firstOrNull { it.id == again }; if (l == null) LaunchedEffect(Unit) { timed.track(q) } else MyRace(q, l, me, mine, timed) { go("Quests") } } else MyQuestPage(sent.firstOrNull { it.id == again }, me, mine) { go("Quests") }
                "Race Now" -> RaceNow(my, me, now, outings, join, { go("Quests") }, { kind = "Explore"; go("Discover") }, { wrong = it }, ::take)
                "Saved Spots" -> SavedSpots(spots, store.damaged, { go("Create Quest") }, { go("Record a Spot", it) }, store::delete)
                "Record a Spot" -> RecordSpot(spots.firstOrNull { it.id == again }, { go(back!!) }) { store.save(it); go(if (from == "Create Explore" || from == "Create Race") from else "Saved Spots") }
                else -> Races(::go, out, invites, sent, race != null, fromTeams(ctx, teams, my, out, invites, System.currentTimeMillis()), races, ::take, { wrong = it }, { kind = "Explore"; filters = listOf("Open Now"); go("Discover") }) { s, id -> go(s, id) }
            }
        }
        fetch?.let { f -> Fetching(f, { fetch = null }) { l -> main.launch { if (fetch === f) { fetch = null; take(l) } } } }
        if (wrong.isNotEmpty()) Sheet("Invite Not Opened", { wrong = "" }) { Body(wrong); Btn("OK", { wrong = "" }) } } }
    }
}

/** [big] is the large heading on the three main tabs; [tabs] is set only there. */
@Composable fun Page(title: String, back: (() -> Unit)? = null, bottom: @Composable ColumnScope.() -> Unit = {}, big: String? = null, brand: Boolean = false, action: @Composable () -> Unit = {}, tabs: ((String) -> Unit)? = null, dials: Boolean = false, content: @Composable ColumnScope.() -> Unit) {
    val ctx = LocalContext.current; val skin = if (dials) LocalSkin.current else null
    Box(Modifier.fillMaxSize().background(c.ground)) { if (skin != null) Image(art(skin.art("panel")), null, Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds)
    Column(Modifier.fillMaxSize()) { Column(Modifier.weight(1f).windowInsetsPadding(if (tabs == null) WindowInsets.safeDrawing else WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)).padding(horizontal = 20.dp)) {
        Row(Modifier.zIndex(1f).fillMaxWidth().padding(vertical = 12.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
            if (back != null) Round(Glyph.BACK, "Back", skin = skin, onClick = back)
            if (brand) Brand(38, Modifier.weight(1f)) else if (skin != null) Box(Modifier.weight(1f)) { Plate(skin, Modifier, 24.dp, "title", skin.ground) { Head(title, 25, c.text, Modifier.padding(horizontal = 14.dp, vertical = 8.dp)) } } else Head(big ?: title, if (big == null) 28 else if (title == "Profile" && big != title) 44 else 38, c.text, Modifier.weight(1f))
            action()
            Beta(skin) { sendFeedback(ctx, title) }
        }
        Column(Modifier.weight(1f).then(if (dials) Modifier else Modifier.verticalScroll(rememberScrollState())).padding(bottom = if (dials) 0.dp else 16.dp), Arrangement.spacedBy(14.dp), content = content)
        Column(Modifier.padding(top = 10.dp, bottom = 16.dp), Arrangement.spacedBy(10.dp), content = bottom)
    }
        if (tabs != null) Row(Modifier.fillMaxWidth().background(c.card).windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal)).padding(horizontal = 20.dp, vertical = 8.dp)) {
            for ((name, g) in listOf("Quests" to Glyph.FLAG, "Discover" to Glyph.SEARCH, "Profile" to Glyph.PERSON)) { val on = name == title; val tint = if (on) c.accent else c.soft
                Column(Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).clickable { tabs(name) }.semantics(mergeDescendants = true) { selected = on; role = Role.Tab }.heightIn(min = 52.dp), Arrangement.spacedBy(3.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) {
                    Icon(g, tint, 22.dp); androidx.compose.material3.Text(name, color = tint, fontSize = 15.sp, lineHeight = 18.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold)
                } }
        }
    }
    }
}

private fun sendFeedback(ctx: android.content.Context, screen: String) {
    // Names the screen and phone model only. Never a place.
    val text = "\n\nspotQuest ${BuildConfig.VERSION_NAME}, $screen screen\n${Build.MANUFACTURER} ${Build.MODEL}, Android ${Build.VERSION.RELEASE}"
    ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_SUBJECT, "spotQuest feedback").putExtra(Intent.EXTRA_TEXT, text), "Send Feedback"))
}

internal fun date(t: Long) = DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(t))

/** A Spot to choose from, with what's known about it once it's chosen. */
@Composable fun Pick(s: Spot, on: Boolean, now: Long, more: @Composable ColumnScope.() -> Unit = {}, pick: () -> Unit) { val ready = s.usableAt(now); val shape = RoundedCornerShape(16.dp); val ends = Visits.expiresAt(s.visit.at)
    Column(Modifier.fillMaxWidth().clip(shape).background(c.card).border(2.dp, if (on) c.accent else c.line, shape).clickable { pick() }.semantics { selected = on; role = Role.RadioButton }.padding(14.dp), Arrangement.spacedBy(10.dp)) {
        Row(Modifier.heightIn(min = 40.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { Box(Modifier.size(22.dp).border(if (on) 7.dp else 2.dp, if (on) c.accent else c.line, CircleShape))
            Column(Modifier.weight(1f)) { Body(s.name); Soft(if (ready) "Good until ${date(ends)}" else "Recorded ${date(s.visit.at)}", size = 15) }
            androidx.compose.material3.Text(if (ready) "Ready" else "Expired", color = if (ready) c.accent else c.alert, fontSize = 15.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold) }
        if (on) more() } }

/** Storyboard 3.5's list of Spots. */
@Composable private fun SavedSpots(spots: List<Spot>, damaged: Boolean, back: () -> Unit, record: (String?) -> Unit, delete: (String) -> Unit) { val now = System.currentTimeMillis(); var open by rememberSaveable { mutableStateOf(spots.firstOrNull { it.usableAt(now) }?.id) }; var sure by remember(open) { mutableStateOf(false) }
    Page("Saved Spots", back, { Btn("Record a Spot", { record(null) }) }) {
        if (damaged) Line(Glyph.WARN, "Your saved spots couldn’t be read", "A copy was kept on this phone", c.alert)
        if (spots.isEmpty()) Body("A finish has to be a spot you’ve stood at, so racers are never sent somewhere a person can’t reach.")
        for (s in spots) Pick(s, open == s.id, now, {
            SignGrid(facts(s.details.copy(stretch = s.lastStretch), s.safeHours), s.details.wheels); if (s.details.hazard.isNotBlank()) Small(Glyph.WARN, s.details.hazard, c.alert)
            Soft(s.place.text + ". " + if (s.usableAt(now)) "Recorded ${date(s.visit.at)}." else "Go stand there again to use it.", size = 15)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { Btn("Record Again", { record(s.id) }, Modifier.weight(1f), Kind.LINE, small = true); Btn(if (sure) "Confirm Delete" else "Delete", { if (sure) delete(s.id) else sure = true }, Modifier.weight(1f), Kind.LINE, small = true) } }) { open = s.id }
        Line(Glyph.LOCK, "Only you can see these", "Friends get direction and distance. They see a map only if they ask for one.")
    }
}

@Composable private fun RecordSpot(old: Spot?, back: () -> Unit, save: (Spot) -> Unit) {
    val ctx = LocalContext.current
    fun allowed() = ctx.checkSelfPermission(ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
    var ok by remember { mutableStateOf(Gps.override != null || allowed()) }; var refused by rememberSaveable { mutableStateOf(false) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { ok = allowed(); refused = !ok }
    val recorder = remember { SpotRecorder() }
    var step by remember { mutableStateOf(recorder.step) }; var progress by remember { mutableFloatStateOf(0f) }
    var name by rememberSaveable { mutableStateOf(old?.name ?: "") }; var place by rememberSaveable { mutableStateOf(if (old?.place == Place.REMOTE) "Remote" else if (old != null) "Public" else "") }
    var way by rememberSaveable { mutableStateOf(old?.wayIn ?: "") }; var last by rememberSaveable { mutableStateOf(old?.lastStretch ?: "") }; var hours by rememberSaveable { mutableStateOf(old?.safeHours ?: "") }
    var d by remember { mutableStateOf(old?.details ?: Details()) }; var step2 by rememberSaveable { mutableStateOf("") }
    // Coming back from the phone's settings
    androidx.lifecycle.compose.LifecycleResumeEffect(Unit) { if (Gps.override == null) ok = allowed(); onPauseOrDispose {} }
    if (ok) LaunchedEffect(Unit) { Gps.fixes(ctx).collect { step = recorder.add(it); progress = recorder.progress } }
    val done = step == RecordStep.DONE
    val missing = when { !done -> null; name.isBlank() -> "Add a name to go on"; place.isEmpty() -> "Choose public or remote to go on"; way.isEmpty() -> "Choose a way in to go on"; hours.removePrefix("Open ").isBlank() -> "Choose safe hours to go on"; else -> "" }

    // Leaving would lose a location the organizer may have hiked to, so it takes a second step.
    var leaving by rememberSaveable { mutableStateOf(false) }
    val leave = { if (done) leaving = true else back() }
    BackHandler(done) { if (step2 == "Access") step2 = "Details" else if (step2 == "Details") step2 = "" else leaving = !leaving }
    val keep = { more: Details -> save(Spot(old?.id ?: UUID.randomUUID().toString(), name.trim(), recorder.stop!!, recorder.accuracy, recorder.visit!!, if (place == "Remote") Place.REMOTE else Place.PUBLIC, way, last.trim(), hours, more.copy(hazard = more.hazard.trim(), access = more.access.trim()))) }
    if (step2 == "Details") return Page("Spot Details", { step2 = "" }, { Btn("Save Spot", { keep(d) }); Btn("Skip", { keep(old?.details ?: Details()) }, kind = Kind.LINE) }) {
        Soft("Helps people decide. “Not sure” is a fine answer, and nothing here says where it is."); val a = Answer.entries
        Ask("Parking", a, d.parking, Answer::text) { d = d.copy(parking = it) }; Ask("Bathrooms", a, d.toilets, Answer::text) { d = d.copy(toilets = it) }; Ask("Bus or train", a, d.bus, Answer::text) { d = d.copy(bus = it) }; Ask("Room for an RV", a, d.rv, Answer::text) { d = d.copy(rv = it) }; Ask("Kids OK", a, d.kids, Answer::text) { d = d.copy(kids = it) }; Ask("Free to visit", a, d.free, Answer::text) { d = d.copy(free = it) }
        Choices("Ground", Ground.entries.map { it.text }, d.ground.text) { g -> d = d.copy(ground = Ground.entries.first { it.text == g }) }
        Field("Hazards, shown before anyone accepts", d.hazard, { d = d.copy(hazard = it) }, "Stay back from the edge", 120, 2)
        Open("Wheels and Access", "Steps, surface, slope, gates, van parking") { step2 = "Access" } }
    if (step2 == "Access") return Page("Wheels and Access", { step2 = "Details" }, { Btn("Save", { step2 = "Details" }) }) { val a = Answer.entries
        Soft("For wheelchairs, strollers and carts. If you skip it, people see “access unknown.”")
        Ask("Firm surface", a, d.firm, Answer::text) { d = d.copy(firm = it) }; Ask("Step-free", a, when (d.steps) { Answer.YES -> Answer.NO; Answer.NO -> Answer.YES; else -> Answer.UNSURE }, Answer::text) { d = d.copy(steps = when (it) { Answer.YES -> Answer.NO; Answer.NO -> Answer.YES; else -> Answer.UNSURE }) }; Ask("32 in gate or none", a, d.gate, Answer::text) { d = d.copy(gate = it) }; Ask("Van parking", a, d.van, Answer::text) { d = d.copy(van = it) }; Ask("Accessible toilet", a, d.fitted, Answer::text) { d = d.copy(fitted = it) }
        Choices("Steepest Part", Slope.entries.map { it.text }, d.slope.text) { s -> d = d.copy(slope = Slope.entries.first { it.text == s }) }
        Field("Anything else", d.access, { d = d.copy(access = it) }, "Gravel for the last 50 ft", 120, 2); Card { Line(Glyph.WARN, "Nobody sees an “accessible” badge", "They see your answers, and decide", c.alert) } }
    Page("Record a Spot", leave, {
        if (leaving) { Head("Unsaved Spot", color = c.alert); Soft("You’d have to come back here to record it again.")
            Btn("Keep Editing", { leaving = false }); Btn("Discard Spot", back, kind = Kind.LINE)
        } else if (!ok) Btn(if (refused) "Open Phone Settings" else "Allow Precise Location", {
            if (refused) ctx.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.parse("package:${ctx.packageName}"))) else ask.launch(arrayOf(ACCESS_FINE_LOCATION, ACCESS_COARSE_LOCATION))
        }) else { if (!missing.isNullOrEmpty()) Soft(missing)
            Btn("Next: Spot Details", { step2 = "Details" }, enabled = missing == "") }
    }) {
        Card {
            when {
                !ok -> { Head("Location Needed", 28, c.accent); Soft(if (refused) "Turn on Precise location for spotQuest, then come back." else "spotQuest has to know you’re standing at the finish.") }
                !Gps.on(ctx) && Gps.override == null -> { Head("Location Is Off", 28, c.alert); Soft("Turn on Location in your phone’s quick settings.") }
                else -> {
                    val bad = step == RecordStep.FAKE || step == RecordStep.WEAK || step == RecordStep.MOVED
                    Row(verticalAlignment = Alignment.CenterVertically) { Head(if (done) "Location Locked" else "Finding Your Spot", 28, if (bad) c.alert else c.accent, Modifier.weight(1f)); if (done) Icon(Glyph.CHECK, c.accent, 28.dp) }
                    if (done) Soft("Held still for 30 seconds. Accurate to ${(recorder.accuracy * 3.28084).roundToInt()} ft.") else {
                        Body(step.text + if (step == RecordStep.RECORDING) " for 30 seconds" else "", Modifier.semantics { liveRegion = LiveRegionMode.Polite })
                        Box(Modifier.fillMaxWidth().height(10.dp).clip(CircleShape).background(c.line).semantics { progressBarRangeInfo = ProgressBarRangeInfo(progress, 0f..1f) }) { Box(Modifier.fillMaxWidth(progress).fillMaxHeight().background(c.gold)) }
                    }
                }
            }
        }
        Field("Private name", name, { name = it }, "Only you see this")
        Choices("Place", listOf("Public", "Remote"), place) { place = it }
        Soft("Remote spots are for friends’ quests and trusted organizers.")
        Choices("Way In", listOf("Drive", "Walk", "Both", "Other"), way) { way = it }
        Field("Last stretch, shown to racers", last, { last = it }, "0.4 mi walk on a gravel path")
        Choices("Safe Hours", listOf("Any hour", "Daylight only", "Set hours"), if (hours.startsWith("Open ")) "Set hours" else hours) { hours = if (it == "Set hours") "Open " else it }
        if (hours.startsWith("Open ")) Field("Open hours", hours.removePrefix("Open "), { hours = "Open $it" }, "6 AM to 10 PM")
        Line(Glyph.LOCK, "Send your quest once you’re somewhere safe", "Saved on this phone for 6 months")
    }
}
