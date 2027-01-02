package caching.app

import android.content.Context
import android.content.Intent
import android.location.LocationManager
import android.net.Uri
import android.speech.tts.TextToSpeech
import android.util.AtomicFile
import android.Manifest.permission.ACCESS_COARSE_LOCATION
import android.Manifest.permission.ACCESS_FINE_LOCATION
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.zIndex
import androidx.compose.ui.unit.dp
import caching.core.Fix
import caching.core.Geo
import caching.race.*
import kotlinx.coroutines.delay
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import java.time.ZoneId
import kotlinx.coroutines.flow.*
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.io.File
import java.util.Locale
import kotlin.math.ln
import kotlin.math.roundToInt

object BuiltIns { private var cached: List<BuiltIn>? = null
    fun all(ctx: Context): List<BuiltIn> = cached ?: Json.decodeFromString(ListSerializer(BuiltIn.serializer()), ctx.assets.open("builtin.json").use { String(it.readBytes()) }).also { cached = it } }

/** Explore quests this person has started or finished. */
class OutingStore(private val file: File) {
    private val atomic = AtomicFile(file); private val json = Json { ignoreUnknownKeys = true }; private val format = ListSerializer(Outing.serializer())
    private val state = MutableStateFlow(if (!file.exists()) emptyList() else try { json.decodeFromString(format, String(atomic.readFully())) } catch (e: Exception) { file.copyTo(File(file.path + ".damaged"), true); emptyList() })
    val outings: StateFlow<List<Outing>> = state
    @Synchronized private fun write(l: List<Outing>) { val out = atomic.startWrite(); try { out.write(json.encodeToString(format, l).toByteArray()); atomic.finishWrite(out) } catch (e: Exception) { atomic.failWrite(out); throw e }; state.value = l }
    fun accept(b: BuiltIn, now: Long, decoys: List<Decoy> = Decoys.plan(b.stop)) { if (state.value.none { it.id == b.id }) write(state.value + Outing(b.id, decoys, now)) }
    /** A Spot found in a race counts the same as one found at leisure. */
    fun found(b: BuiltIn, at: Long) { if (state.value.none { it.id == b.id && it.foundAt > 0 }) write(state.value.filter { it.id != b.id } + Outing(b.id, emptyList(), at, foundAt = at)) }
    fun update(id: String, change: (Outing) -> Outing) = write(state.value.map { if (it.id == id) change(it) else it })
    fun drop(id: String) = write(state.value.filter { it.id != id || it.foundAt > 0 })
}

/** The phone's last known place, if it's already allowed to know. It only feeds rough distances and is never saved. */
@android.annotation.SuppressLint("MissingPermission")
fun lastPlace(ctx: Context): Fix? = if (ctx.checkSelfPermission(ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) null else try { val m = ctx.getSystemService(LocationManager::class.java)
    m.getProviders(true).mapNotNull { m.getLastKnownLocation(it) }.maxByOrNull { it.time }?.let { Fix(it.time, it.latitude, it.longitude, it.accuracy, it.isMock) } } catch (e: Exception) { null }
internal fun miles(f: Fix, b: BuiltIn) = (Finish.distance(f, b.stop) / Geo.MILE).toFloat()
@Composable fun yes() = if (LocalMe.current.plainOn) "Accept" else "Humbly Accept"
@Composable fun no() = if (LocalMe.current.plainOn) "Reject" else "Vehemently Reject"

@Composable fun Toggle(options: List<String>, selected: String, pick: (String) -> Unit) = Row(Modifier.fillMaxWidth().clip(CircleShape).background(c.card).padding(4.dp).semantics { isTraversalGroup = true }) {
    for (o in options) { val on = o == selected; Box(Modifier.weight(1f).clip(CircleShape).background(if (on) c.gold else Color.Transparent).clickable { pick(o) }.semantics { this.selected = on; role = Role.RadioButton }.heightIn(min = 48.dp), Alignment.Center) { Text(o, color = if (on) c.ink else c.text, fontWeight = FontWeight.SemiBold) } } }

private val Filters: List<Pair<String, (BuiltIn) -> Boolean>> = listOf("Open Now" to { b -> Open.at(b.open, b.lat, b.lon, System.currentTimeMillis(), ZoneId.of("America/New_York")) }, "No Car" to { it.details.bus == Answer.YES }, "Kids" to { it.details.kids == Answer.YES }, "Firm, No Steps" to { it.details.rolls }, "History" to { it.kind == "History" }, "Odd Places" to { it.kind == "Oddity" }, "Landmarks" to { it.kind == "Landmark" })

/** Storyboard 8.8. Built-in quests, nearest first once the phone knows roughly where it is. */
@Composable fun BuiltInList(outings: List<Outing>, filters: Boolean, on: Set<String>, flip: (String) -> Unit, open: (String) -> Unit) { val ctx = LocalContext.current; var here by remember { mutableStateOf(lastPlace(ctx)) }; var looking by remember { mutableStateOf(false) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { looking = it[ACCESS_FINE_LOCATION] == true }
    if (here == null && (looking || Gps.override != null)) LaunchedEffect(Unit) { here = Gps.fixes(ctx).first() }
    if (filters) Chips(Filters.map { it.first }, on, flip)
    val place = here; val list = BuiltIns.all(ctx).filter { b -> !filters || Filters.all { (n, test) -> n !in on || test(b) } }.let { l -> if (place == null) l else l.sortedBy { miles(place, it) } }
    if (place == null) { Soft(if (looking) "Finding you" else "See what’s closest. Your location stays on this phone."); if (!looking) Btn("Use My Location", { ask.launch(arrayOf(ACCESS_FINE_LOCATION, ACCESS_COARSE_LOCATION)) }, kind = Kind.LINE, small = true) }
    if (list.isEmpty()) Card(gap = 4.dp) { Body("No built-in quests match"); Soft(if ("Firm, No Steps" in on) "We only list a Spot there when public records confirm both. None of these do yet." else "Turn a filter off to see more.") }
    for (b in list) { val o = outings.firstOrNull { it.id == b.id }
        Card(gap = 6.dp) { Row(verticalAlignment = Alignment.CenterVertically) { Column(Modifier.weight(1f)) { Head(b.name, 26); Soft("${b.kind}, by spotQuest") }; Btn(if (o == null) "View" else if (o.foundAt > 0) "Found" else "Resume", { open(b.id) }, Modifier.semantics { contentDescription = "View ${b.name}" }, Kind.LINE, small = true) }
            if (place != null) Small(Glyph.AIM, "About ${roughly(miles(place, b))} mi")
            SignRow(facts(b.details, b.hours))
            if (b.remote.isNotEmpty()) Small(Glyph.WARN, b.remote, c.alert) } }
    Soft("No clock, no standings. Go whenever you like.", size = 15)
}
@Composable fun Small(g: Glyph, t: String, color: Color = c.text) = Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { Box(Modifier.padding(top = 3.dp)) { Icon(g, color, 18.dp) }; Text(t, color = color, fontWeight = if (color == c.alert) FontWeight.SemiBold else null) }

/** One Explore quest, from invite to story. [b] is a built-in quest or one a friend sent. */
@Composable fun ExploreQuest(b: BuiltIn?, store: OutingStore, me: MeStore, back: () -> Unit, more: () -> Unit, record: () -> Unit, home: () -> Unit, said: (Entry) -> Unit = {}, crew: Crew? = null, accepted: () -> Unit = {}, reject: () -> Unit = back, team: (@Composable (() -> Unit) -> Unit)? = null) { if (b == null) return Page("Quest", back) { Body("This quest isn’t on this phone any more.") }
    val all by store.outings.collectAsState(); val o = all.firstOrNull { it.id == b.id }
    when { o == null -> ExploreInvite(b, back, reject, crew, team) { store.accept(b, System.currentTimeMillis()); accepted() }
        o.foundAt > 0 -> Found(b, all.count { it.foundAt > 0 }, back, more, record)
        else -> { if (o.paused) LaunchedEffect(Unit) { store.update(b.id) { it.copy(paused = false) } }; NeedLocation(b.name, me, back) { ExploreLive(b, o, store, back, home, said, team) } } }
}

/** What a person should know before saying yes. Every answer nobody gave says so. */
@Composable fun ExploreFacts(b: BuiltIn, here: Fix?) { val d = b.details
    Card(gap = 14.dp) { if (b.remote.isNotEmpty()) Line(Glyph.WARN, "Remote Spot", b.remote, c.alert)
        Line(Glyph.LOCK, "Secret Spot" + (here?.let { ", about ${roughly(miles(it, b))} mi away" } ?: ""))
        SignGrid(facts(d, b.hours), listOf(b.access, d.wheels).filter { it.isNotBlank() }.joinToString("\n")); if (d.hazard.isNotBlank()) Line(Glyph.WARN, d.hazard, color = c.alert)
        if ('@' in b.open || b.hours.startsWith("Open ")) Line(Glyph.CLOCK, b.hours) }
    if (b.look.isNotBlank()) Card(gap = 4.dp) { Head("Look For"); Body(b.look) }
}
/** Storyboard 8.9. */
@Composable private fun ExploreInvite(b: BuiltIn, back: () -> Unit, reject: () -> Unit, crew: Crew?, team: (@Composable (() -> Unit) -> Unit)?, accept: () -> Unit) { var pick by rememberSaveable { mutableStateOf(false) }; if (pick && team != null) { BackHandler { pick = false }; return team { pick = false } }; val ctx = LocalContext.current; val here = remember { lastPlace(ctx) }
    Page("Quest Invite", back, { Btn(yes(), accept); Btn(no(), reject, kind = Kind.LINE) }) {
        Column { Head(b.name, 44, c.accent); Soft("Built-in quest, by spotQuest") }; ExploreFacts(b, here); if (team != null) TeamRow(crew) { pick = true }
        Card(gap = 14.dp) { Line(Glyph.WARN, "The needle points straight there", "It doesn’t know about roads, rivers or fences. Pick your own safe way."); Line(Glyph.CHECK, "Checked against public records", "Not visited by us") }
    }
}

@Composable fun NeedLocation(title: String, me: MeStore, back: () -> Unit, content: @Composable () -> Unit) { val ctx = LocalContext.current; fun allowed() = Gps.override != null || ctx.checkSelfPermission(ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
    var ok by remember { mutableStateOf(allowed()) }; var refused by rememberSaveable { mutableStateOf(false) }; val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { ok = allowed(); refused = !ok }
    androidx.lifecycle.compose.LifecycleResumeEffect(Unit) { ok = allowed(); onPauseOrDispose {} }; if (ok) return content()
    ExplorePrivacy(back) { if (refused) Soft("Turn on Precise location for spotQuest, then come back.")
        Btn(if (refused) "Open Phone Settings" else "Allow Location", { me.update { it.copy(privacySeen = true) }; if (refused) ctx.launch(Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${ctx.packageName}"))) else ask.launch(arrayOf(ACCESS_FINE_LOCATION, ACCESS_COARSE_LOCATION)) }); Btn("Not Now", back, kind = Kind.LINE) }
}

/** Follows the phone toward one Spot. It lives above the screens, so opening Safety or Stop doesn't interrupt it. */
class Track(val stop: Stop, decoys: List<Decoy>, stage: Int, radius: Double, startAt: Long) {
    val pointer = Pointer(decoys, stop, stage); val course = Course(); private val arrive = ArrivalDetector(RaceConfig("q", "q", "", startAt, Long.MAX_VALUE / 4, listOf(stop)), radius)
    var fix by mutableStateOf<Fix?>(null); var heard by mutableLongStateOf(0L); var aim by mutableStateOf<Needle?>(null); var moving by mutableStateOf(false); var role by mutableStateOf("")
    /** When the phone arrived, by GPS time, or null. */
    fun add(f: Fix): Long? { heard = android.os.SystemClock.elapsedRealtime(); fix = f; if (f.mock) return null; course.add(f); moving = course.driving; aim = pointer.aim(f); return arrive.add(f)?.at }
    val miles get() = aim?.let { (it.meters / Geo.MILE).toFloat() }
}
@Composable fun rememberTrack(key: Any, stop: Stop, decoys: List<Decoy>, stage: Int, radius: Double, startAt: Long = 0, seen: (Track, Fix) -> Unit = { _, _ -> }, arrived: (Long) -> Unit): Track { val ctx = LocalContext.current; val t = remember(key) { Track(stop, decoys, stage, radius, startAt) }
    val view = LocalView.current; DisposableEffect(Unit) { view.keepScreenOn = true; onDispose { view.keepScreenOn = false } }; val see by rememberUpdatedState(seen); val done by rememberUpdatedState(arrived)
    // Indoors a first reading can take minutes, so the dials start from where the phone last was, if that was recent.
    LaunchedEffect(t) { if (Gps.override == null) lastPlace(ctx)?.let { if (!it.mock && System.currentTimeMillis() - it.time in 0..1_800_000 && t.aim == null) t.aim = t.pointer.aim(it) }; Gps.paced(ctx).collect { f -> val at = t.add(f); see(t, f); if (at != null) done(at) } }
    LaunchedEffect(t, t.moving) { if (!t.moving) { delay(45_000); t.role = "" } } // stopped for a while, so ask again next trip
    return t
}

@Composable private fun ExploreLive(b: BuiltIn, o: Outing, store: OutingStore, back: () -> Unit, home: () -> Unit, said: (Entry) -> Unit, team: (@Composable (() -> Unit) -> Unit)?) { val hikes = LocalHikes.current; KeepHike(b.id, b.name); val ctx = LocalContext.current; var show by rememberSaveable { mutableStateOf("") }
    val t = rememberTrack(b.id, b.stop, o.decoys, o.stage, b.radius, seen = { t, f -> if (!f.mock && (o.from.isEmpty() || t.pointer.at != o.stage)) store.update(b.id) { it.copy(stage = t.pointer.at, from = it.from.ifEmpty { listOf(f.lat, f.lon) }) } }) { hikes?.stop(); store.update(b.id) { it.copy(foundAt = System.currentTimeMillis(), from = emptyList()) }; said(Entry(name = "", yes = true, found = true)) }
    val close = { show = "" }; if (show.isNotEmpty()) BackHandler(onBack = close); val map = { store.update(b.id) { it.copy(revealed = true) }; ctx.launch(Intent(Intent.ACTION_VIEW, Uri.parse("geo:${b.lat},${b.lon}?q=${b.lat},${b.lon}(${Uri.encode(b.place.ifEmpty { b.name })})"))) }
    fun quit(why: String) { hikes?.drop(b.id); store.drop(b.id); said(Entry(name = "", yes = false, why = why)); home() }
    when (show) {
        "Team" -> team?.invoke(close); "Trip" -> TripPage(hikes?.live?.collectAsState()?.value, close)
        "Safety" -> SafetyPage(t, o.from, close, { Card { Head("See the Spot"); Soft("Shows it on a map. No penalty, and you can carry on."); Btn("Show on Map", map, kind = Kind.LINE, small = true) } }) { Btn("Stop Quest", { show = "Stop" }, kind = Kind.DARK) }
        "Stop" -> Page("Stop", close, { Btn("See the Spot on a Map", map, kind = Kind.LINE); Btn("Keep Going", close, kind = Kind.DARK) }) { Head(b.name, 38, c.accent)
            Card { Head("Pause"); Body("It waits for you on Quests" + if (b.by.isEmpty()) "." else ", as long as the Spot is open."); Btn("Pause", { hikes?.stop(); store.update(b.id) { it.copy(paused = true) }; home() }) }
            Card { Head("Quit"); Body((if (b.by.isEmpty()) "You’re done with this one. Nobody is told." else "You’re done with this one. Nobody is told why, unless you choose to.") + " Points you’ve earned stay yours."); Btn("Quit for Good", { if (b.by.isEmpty()) quit("") else show = "Quit" }, kind = Kind.LINE) } }
        "Quit" -> Page("Quit", { show = "Stop" }, { Btn("Skip", { quit("") }); Soft("${b.by} gets the reason and your nickname. Nobody else does.", size = 15) }) { Head("Reason for ${b.by}", 38, c.accent); Body("Only if you want to. It helps the next person."); for (w in listOf("Closed or Locked", "Not Allowed There", "Felt Unsafe", "Couldn’t Get In", "Couldn’t Find It")) Btn(w, { quit(w) }, kind = Kind.DARK) }
        else -> LiveDials(b.name, t, back, b.look, "Peek at the map any time. The point comes when you get there.", listOf("Map" to { show = "Map" }) + (if (team != null) listOf("Team" to { show = "Team" }) else emptyList()) + listOf("Safety" to { show = "Safety" }, "Stop" to { show = "Stop" }), trip = { show = "Trip" }) {
            if (show == "Map") Sheet("Show on Map", close) { Body("This gives away the Spot and opens it in your maps app. You still get the point when you reach it."); Btn("Show Me", { close(); map() }); Btn("Keep It Secret", close, kind = Kind.LINE) } }
    }
}

/** Storyboard 7.12. Everything here but the call and the share works with no signal. */
@Composable fun SafetyPage(t: Track, from: List<Double>, back: () -> Unit, spot: @Composable () -> Unit, bottom: @Composable ColumnScope.() -> Unit) { val ctx = LocalContext.current; val f = t.fix; var town by remember { mutableStateOf<Town?>(null) }; var looked by remember { mutableStateOf(false) }
    LaunchedEffect(f == null) { if (f != null) { town = Town.near(ctx, f); looked = true } }; val number = Town.emergency(ctx, town); val at = f?.let { "%.5f, %.5f".format(Locale.US, it.lat, it.lon) }
    fun map(la: Double, lo: Double, name: String) = ctx.launch(Intent(Intent.ACTION_VIEW, Uri.parse("geo:$la,$lo?q=$la,$lo(${Uri.encode(name)})")))
    Page("Safety", back, bottom) { Btn("Call $number", { ctx.launch(Intent(Intent.ACTION_DIAL, Uri.parse("tel:$number"))) }, kind = Kind.LINE, edge = c.alert)
        Card(gap = 6.dp) { Head("Your Location"); Body(if (f == null) "Waiting for GPS" else town?.words ?: if (looked) "No town within 180 mi" else "Finding the nearest town"); if (at != null) { Soft("$at. Works without signal."); Btn("Share", { ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, "I’m here: https://maps.google.com/?q=${at.replace(" ", "")}" + (town?.let { "\n${it.words}" } ?: "")), "Share My Location")) }, kind = Kind.LINE, small = true) } }
        if (from.size == 2 || town != null) Card { Head("Ways Out"); Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { if (from.size == 2) Btn("Back to Start", { map(from[0], from[1], "Where you started") }, Modifier.weight(1f), Kind.LINE, small = true); town?.let { n -> Btn("Nearest Town", { map(n.lat, n.lon, n.name) }, Modifier.weight(1f), Kind.LINE, small = true) } }; Soft("Opens your maps app.", size = 15) }
        spot() }
}

@Composable private fun LookFor(t: String) { val skin = LocalSkin.current; if (skin == null) Card(gap = 2.dp) { Head("Look For", 20); Body(t) } else Plate(skin, Modifier.fillMaxWidth(), wear = "stat1") { Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) { Head("Look For", 20); Body(t) } } }

/** Live dials from the phone's own GPS. */
@Composable fun LiveDials(title: String, t: Track, back: () -> Unit, look: String, hint: String, buttons: List<Pair<String, () -> Unit>>, stats: (@Composable () -> Unit)? = null, trip: (() -> Unit)? = null, over: @Composable BoxScope.() -> Unit) { val me = LocalMe.current; val hike = (LocalHikes.current?.live ?: remember { kotlinx.coroutines.flow.MutableStateFlow<Hike?>(null) }).collectAsState().value; val chart = trip != null && hike != null; var flip by rememberSaveable { mutableStateOf(false) }; val touch = LocalHapticFeedback.current
    val heading by rememberHeading(); val fix = t.fix; val aim = t.aim; var late by remember { mutableStateOf(false) }; var facing by remember { mutableFloatStateOf(0f) }
    val north = fix?.let { remember(it.lat.roundToInt(), it.lon.roundToInt()) { android.hardware.GeomagneticField(it.lat.toFloat(), it.lon.toFloat(), 0f, System.currentTimeMillis()).declination } } ?: 0f
    val card = remember { LiveNeedle(WornNeedle(0f, 1.5f, quick = 3f, damping = .6f)) }; val needle = remember { LiveNeedle(WornNeedle(0f)) }; val drum = remember { LiveNeedle(WornNeedle(along(60_000f * 5280), .012f, round = false, damping = .6f)) }
    LaunchedEffect(Unit) { var up = true; while (true) { delay(33); late = t.heard == 0L || android.os.SystemClock.elapsedRealtime() - t.heard > 15_000; val a = t.aim
        facing = (if (t.course.driving) t.course.degrees?.toFloat() else null) ?: heading?.let { it + north } ?: t.course.degrees?.toFloat() ?: facing
        card.step(-facing, .033f); if (a != null && t.fix?.mock != true) { needle.step(a.bearing.toFloat() - facing, .033f, if (t.pointer.close) 1f else 0f); drum.step(along((a.meters * 3.28084).toFloat()), .033f)
            val off = kotlin.math.abs((a.bearing.toFloat() - facing + 540) % 360 - 180); if (me.speakOn && !up && off < 12) { up = true; touch.performHapticFeedback(HapticFeedbackType.LongPress) } else if (off > 30) up = false } } }
    // Words change only when the direction does, not thirty times a second.
    val clock by remember(t) { derivedStateOf { t.aim?.let { Spoken.clock(it.bearing - facing) } ?: "" } }; val turn by remember(t) { derivedStateOf { t.aim?.let { Spoken.turn(it.bearing - facing) } ?: "" } }
    val near = aim != null && t.pointer.close; val say = when { fix?.mock == true -> "Turn off the fake-location app"; late -> "Waiting for GPS"; near -> "Close now. Steady and true."; else -> hint }; val driver = t.role == "driver" && t.moving
    val about = t.miles?.let { if (near) "Under a mile to the Spot" else "About ${roughly(it)} miles to the Spot" } ?: "Distance, waiting for GPS"; val words = me.wordsOn && !driver

    Box { Page(if (driver) "Driving Mode" else title, back, { if (driver) DialButton("I’m a Passenger", { t.role = "passenger" }, Modifier.fillMaxWidth()) else DialNote(say, Modifier.fillMaxWidth()) }, dials = true) {
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) { val w = maxWidth; val skin = LocalSkin.current; val scale = LocalDensity.current.fontScale
            val fixed = w * 130 / 350 + (if (driver) 90.dp * scale else 48.dp) + 24.dp + (if (stats != null && !driver) 78.dp * scale + 12.dp else 0.dp) + if (words) 76.dp * scale else 0.dp; val window = w * 80 / 350 + 12.dp; val full = w * 302 / 350
            val lookHigh = 82.dp * scale + 12.dp; val looking = look.isNotBlank() && !driver && maxHeight - fixed - lookHigh >= full * .8f; val rest = maxHeight - fixed - if (looking) lookHigh else 0.dp
            val roomy = skin != null && rest - window >= full * .76f; val foot = if (roomy) window else if ((skin != null || chart) && !driver) 64.dp else 0.dp; val dial = minOf(full, rest - foot).coerceAtLeast(190.dp)
            Column(if (fixed + foot + dial > maxHeight) Modifier.fillMaxSize().verticalScroll(rememberScrollState()) else Modifier.fillMaxSize(), Arrangement.spacedBy(12.dp), Alignment.CenterHorizontally) {
                RadioCompass({ needle.at }, { card.at }, "Radio compass. " + (aim?.let { "The Spot is roughly " + Spoken.compass(it.bearing) + ", at $clock from the way you’re facing." } ?: "Waiting for GPS."), dial); DrumGauge({ drum.at }, about, w)
                if (driver) Plain(aim?.let { turn + ", " + Spoken.compass(it.bearing) } ?: "Waiting for GPS")
                else { if (words) Plain(aim?.let { a -> Spoken.compass(a.bearing).replaceFirstChar(Char::uppercase) + ", " + if (near) "under a mile" else "about ${roughly(t.miles!!)} mi" } ?: "Waiting for GPS")
                    if (stats != null) stats(); if (looking) LookFor(look)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { buttons.forEachIndexed { i, (n, go) -> DialButton(n, go, Modifier.weight(if (n.length > 8) 1.35f else 1f), n == "Safety", "btn${i % 3 + 1}") } } }
                if (roomy || (skin != null || chart) && !driver) Row(Modifier.zIndex(-1f).fillMaxWidth(), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) { val side = if (chart && skin != null) w - 56.dp else w; if (chart && (flip || skin == null)) ChartWindow(skin, hike, side, if (roomy) side * 80 / 350 else 52.dp, trip!!) else if (roomy) Window(skin!!, side) else if (skin != null) Dimmer(skin, side)
                    if (chart && skin != null) Box(Modifier.size(48.dp).clip(CircleShape).background(skin.plate).border(skin.edgeWidth, skin.edge, CircleShape).clickable(role = Role.Button) { flip = !flip }.semantics { contentDescription = if (flip) "Show the dial light" else "Show the climb chart" }, Alignment.Center) { SignIcon(if (flip) Sign.BRIGHT else Sign.CHART, c.text, 24.dp) } } } } }
        if (t.moving && t.role.isEmpty()) Sheet("Driver Check", {}) { Body("You’re moving at ${(t.course.metersPerSecond * 2.23694).roundToInt()} mph. Drivers get spoken directions, so nobody has to look at the phone."); Btn("I’m Driving", { t.role = "driver" }); Btn("I’m a Passenger", { t.role = "passenger" }, kind = Kind.LINE) }
        else over()
    }
    if (driver || me.speakOn) Voice { t.aim?.let { Triple(Spoken.turn(it.bearing - facing), Spoken.compass(it.bearing), (it.meters / Geo.MILE).toFloat()) } }
}

/** Speaks when the direction changes and stays changed, when the distance halves, and otherwise every five minutes. */
@Composable private fun Voice(now: () -> Triple<String, String, Float>?) { val ctx = LocalContext.current; var ready by remember { mutableStateOf(false) }; val current by rememberUpdatedState(now)
    val tts = remember { TextToSpeech(ctx) { ready = it == TextToSpeech.SUCCESS } }; DisposableEffect(Unit) { onDispose { tts.shutdown() } }
    if (ready) LaunchedEffect(Unit) { var said = ""; var at = 0f; var held = 0; var quiet = 0
        while (true) { val n = current(); if (n != null) { held = if (n.first != said) held + 1 else 0; quiet++
            if (said.isEmpty() || held >= 8 || n.third < at / 2 || quiet > 300) { val m = roughly(n.third); tts.speak("${n.first}, ${n.second}. ${if (n.third < 1) "Less than a mile" else "About $m ${if (m == 1) "mile" else "miles"}"}.", TextToSpeech.QUEUE_FLUSH, null, "turn"); said = n.first; at = n.third; held = 0; quiet = 0 } }
            delay(1000) } }
}
@Composable private fun Plain(t: String) { val skin = LocalSkin.current; if (skin == null) Head(t, 34) else Plate(skin, Modifier, 24.dp, color = skin.ground) { Head(t, 32, c.text, Modifier.padding(horizontal = 18.dp, vertical = 10.dp)) } }
fun Context.launch(i: Intent) { try { startActivity(i) } catch (e: android.content.ActivityNotFoundException) { android.widget.Toast.makeText(this, "No app on this phone can open that", android.widget.Toast.LENGTH_LONG).show() } }

@Composable fun BoxScope.Sheet(title: String, close: () -> Unit, content: @Composable ColumnScope.() -> Unit) { BackHandler { close() }; val none = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    Box(Modifier.matchParentSize().background(Color(0x99000000)).clickable(none, null) { close() })
    Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)).background(c.ground).clickable(none, null) {}.windowInsetsPadding(WindowInsets.navigationBars).verticalScroll(rememberScrollState()).padding(20.dp), Arrangement.spacedBy(14.dp)) { Head(title, 30); content() } }

/** Storyboards 8.6 and 8.11. The place finally gets its name and its story, or the friend's message. */
@Composable private fun Found(b: BuiltIn, points: Int, back: () -> Unit, more: () -> Unit, record: () -> Unit) { val ctx = LocalContext.current; val count = "1 point, $points ${if (points == 1) "quest" else "quests"} finished"
    if (b.by.isNotEmpty()) return Page("Spot Found", back, { Btn("Text ${b.by}", { ctx.launch(Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:")).putExtra("sms_body", "I found ${b.name}.")) }); Btn("Find Another", more, kind = Kind.DARK) }) {
        Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(4.dp), Alignment.CenterHorizontally) { Coin(); Head("Spot Found", 56, c.accent); Head(b.name, 28); Soft(count) }
        TripCard(b.id); if (b.story.any { it.isNotBlank() }) Card(gap = 4.dp) { Head("From ${b.by}"); b.story.forEach { Body(it) } }
        Card { Head("Your Turn"); Soft("Seen something worth finding? Record it while you’re out here."); Btn("Record a Spot", record, kind = Kind.LINE, small = true) } }
    Page("Spot Found", back, { Btn("Find Another", more); Btn("Report a Problem", { ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_SUBJECT, "spotQuest built-in quest: ${b.name}").putExtra(Intent.EXTRA_TEXT, "\n\nQuest ${b.id}, spotQuest ${BuildConfig.VERSION_NAME}"), "Report a Problem")) }, kind = Kind.DARK) }) {
        Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(4.dp), Alignment.CenterHorizontally) { Coin(); Head(b.name, 48, c.accent); Text("You’re at ${b.place}", color = c.text, textAlign = TextAlign.Center); Soft(count) }
        TripCard(b.id); Story(b)
        Card { Line(Glyph.CHECK, "Chosen by spotQuest", "Checked against public records, not visited by us. If anything here is wrong or closed, please report it.") }
    }
}
@Composable fun Story(b: BuiltIn) { val ctx = LocalContext.current; Card(gap = 10.dp) { Head("About This Place"); b.story.forEach { Body(it) }
    b.sources.forEachIndexed { i, s -> Box(Modifier.heightIn(min = 48.dp).clickable(role = Role.Button) { ctx.launch(Intent(Intent.ACTION_VIEW, Uri.parse(s))) }, Alignment.CenterStart) { Text("Source ${i + 1}: ${Uri.parse(s).host}", color = c.accent, textDecoration = TextDecoration.Underline) } } } }
