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
import androidx.compose.ui.unit.dp
import caching.core.Fix
import caching.core.Geo
import caching.race.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.io.File
import java.util.Locale
import kotlin.math.ln
import kotlin.math.roundToInt

object BuiltIns { private var cached: List<BuiltIn>? = null
    fun all(ctx: Context): List<BuiltIn> = cached ?: Json.decodeFromString(ListSerializer(BuiltIn.serializer()), ctx.assets.open("builtin.json").use { String(it.readBytes()) }).also { cached = it } }

/** Explore quests this person has started or finished. Nothing here leaves the phone. */
class OutingStore(private val file: File) {
    private val atomic = AtomicFile(file); private val json = Json { ignoreUnknownKeys = true }; private val format = ListSerializer(Outing.serializer())
    private val state = MutableStateFlow(if (!file.exists()) emptyList() else try { json.decodeFromString(format, String(atomic.readFully())) } catch (e: Exception) { file.copyTo(File(file.path + ".damaged"), true); emptyList() })
    val outings: StateFlow<List<Outing>> = state
    @Synchronized private fun write(l: List<Outing>) { val out = atomic.startWrite(); try { out.write(json.encodeToString(format, l).toByteArray()); atomic.finishWrite(out) } catch (e: Exception) { atomic.failWrite(out); throw e }; state.value = l }
    fun accept(b: BuiltIn, now: Long) { if (state.value.none { it.id == b.id }) write(state.value + Outing(b.id, Decoys.plan(b.stop), now)) }
    fun update(id: String, change: (Outing) -> Outing) = write(state.value.map { if (it.id == id) change(it) else it })
    fun drop(id: String) = write(state.value.filter { it.id != id || it.foundAt > 0 })
}

/** The phone's last known place, if it's already allowed to know. It only feeds rough distances and is never saved. */
@android.annotation.SuppressLint("MissingPermission")
fun lastPlace(ctx: Context): Fix? = if (ctx.checkSelfPermission(ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) null else try { val m = ctx.getSystemService(LocationManager::class.java)
    m.getProviders(true).mapNotNull { m.getLastKnownLocation(it) }.maxByOrNull { it.time }?.let { Fix(it.time, it.latitude, it.longitude, it.accuracy, it.isMock) } } catch (e: Exception) { null }
private fun miles(f: Fix, b: BuiltIn) = (Finish.distance(f, b.stop) / Geo.MILE).toFloat()

@Composable fun Toggle(options: List<String>, selected: String, pick: (String) -> Unit) = Row(Modifier.fillMaxWidth().clip(CircleShape).background(c.card).padding(4.dp).semantics { isTraversalGroup = true }) {
    for (o in options) { val on = o == selected; Box(Modifier.weight(1f).clip(CircleShape).background(if (on) c.gold else Color.Transparent).clickable { pick(o) }.semantics { this.selected = on; role = Role.RadioButton }.heightIn(min = 48.dp), Alignment.Center) { Text(o, color = if (on) c.ink else c.text, fontWeight = FontWeight.SemiBold) } } }

/** Built-in quests, nearest first once the phone knows roughly where it is. */
@Composable fun BuiltInList(outings: List<Outing>, open: (String) -> Unit) { val ctx = LocalContext.current; var here by remember { mutableStateOf(lastPlace(ctx)) }; var looking by remember { mutableStateOf(false) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { looking = it[ACCESS_FINE_LOCATION] == true }
    if (here == null && (looking || Gps.override != null)) LaunchedEffect(Unit) { here = Gps.fixes(ctx).first() }
    val place = here; val list = BuiltIns.all(ctx).let { l -> if (place == null) l else l.sortedBy { miles(place, it) } }
    if (place == null) { Soft(if (looking) "Finding you" else "See what’s closest. Your location stays on this phone."); if (!looking) Btn("Use My Location", { ask.launch(arrayOf(ACCESS_FINE_LOCATION, ACCESS_COARSE_LOCATION)) }, kind = Kind.LINE, small = true) }
    for (b in list) { val o = outings.firstOrNull { it.id == b.id }
        Card(gap = 6.dp) { Row(verticalAlignment = Alignment.CenterVertically) { Column(Modifier.weight(1f)) { Head(b.name, 26); Soft("${b.kind}, by spotQuest") }; Btn(if (o == null) "View" else if (o.foundAt > 0) "Found" else "Resume", { open(b.id) }, Modifier.semantics { contentDescription = "View ${b.name}" }, Kind.LINE, small = true) }
            if (place != null) Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) { Icon(Glyph.PIN, c.text, 18.dp); Body("About ${roughly(miles(place, b))} mi from you") }
            if (b.remote.isNotEmpty()) Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) { Icon(Glyph.WARN, c.alert, 18.dp); Text(b.remote, color = c.alert, fontWeight = FontWeight.SemiBold) } } }
    Soft("No clock, no standings. Go whenever you like.", size = 15)
}

/** One built-in quest, from invite to story. */
@Composable fun ExploreQuest(id: String, store: OutingStore, back: () -> Unit, more: () -> Unit) { val ctx = LocalContext.current; val b = BuiltIns.all(ctx).firstOrNull { it.id == id } ?: return Page("Quest", back) { Body("This quest isn’t in this version of spotQuest.") }
    val all by store.outings.collectAsState(); val o = all.firstOrNull { it.id == id }
    when { o == null -> ExploreInvite(b, back) { store.accept(b, System.currentTimeMillis()) }; o.foundAt > 0 -> Found(b, all.count { it.foundAt > 0 }, back, more); else -> ExploreLive(b, o, store, back) }
}

@Composable private fun ExploreInvite(b: BuiltIn, back: () -> Unit, accept: () -> Unit) { val ctx = LocalContext.current; val here = remember { lastPlace(ctx) }
    Page("Quest Invite", back, { Btn("Humbly Accept", accept); Btn("Vehemently Reject", back, kind = Kind.LINE) }) {
        Column { Head(b.name, 44, c.accent); Soft("Built-in quest, by spotQuest") }
        Card(gap = 14.dp) {
            if (b.remote.isNotEmpty()) Line(Glyph.WARN, "Remote Spot", b.remote, c.alert)
            Line(Glyph.CLOCK, "Whenever you like", "Best hours: ${b.hours}"); Line(Glyph.LOCK, "Secret Spot" + (here?.let { ", about ${roughly(miles(it, b))} mi away" } ?: ""), b.access); Line(Glyph.CHECK, "No race rules", "Stop, turn back or peek at the map any time") }
        Card(gap = 14.dp) { Line(Glyph.WARN, "The needle points straight there", "It doesn’t know about roads, rivers or fences. Pick your own safe way."); Line(Glyph.CHECK, "Chosen by spotQuest", "A public place, checked against public records. Nobody from spotQuest has visited it.") }
    }
}

/** Live dials from the phone's own GPS. They run while the screen is open, which is all a leisurely trip needs. */
@Composable private fun ExploreLive(b: BuiltIn, o: Outing, store: OutingStore, back: () -> Unit) {
    val ctx = LocalContext.current; fun allowed() = Gps.override != null || ctx.checkSelfPermission(ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
    var ok by remember { mutableStateOf(allowed()) }; var refused by rememberSaveable { mutableStateOf(false) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { ok = allowed(); refused = !ok }
    androidx.lifecycle.compose.LifecycleResumeEffect(Unit) { ok = allowed(); onPauseOrDispose {} }
    if (!ok) return Page(b.name, back, { Btn(if (refused) "Open Phone Settings" else "Allow Precise Location", { if (refused) ctx.startActivity(Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${ctx.packageName}"))) else ask.launch(arrayOf(ACCESS_FINE_LOCATION, ACCESS_COARSE_LOCATION)) }) }) { Head("Location Needed", 32, c.accent); Body("The dials need to know where you are. Your location stays on this phone.") }

    val view = LocalView.current; DisposableEffect(Unit) { view.keepScreenOn = true; onDispose { view.keepScreenOn = false } }
    val pointer = remember { Pointer(o.decoys, b.stop, o.stage) }; val course = remember { Course() }
    val arrive = remember { ArrivalDetector(RaceConfig(b.id, b.name, "", 0, Long.MAX_VALUE / 4, listOf(b.stop)), b.radius) }
    var fix by remember { mutableStateOf<Fix?>(null) }; var heard by remember { mutableLongStateOf(0L) }; var late by remember { mutableStateOf(false) }; var aim by remember { mutableStateOf<Needle?>(null) }; var show by rememberSaveable { mutableStateOf("") }
    var role by rememberSaveable { mutableStateOf("") }; var moving by remember { mutableStateOf(false) }; var facing by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) { Gps.fixes(ctx).collect { f -> heard = android.os.SystemClock.elapsedRealtime(); fix = f
        if (!f.mock) { course.add(f); moving = course.driving; val was = pointer.at; aim = pointer.aim(f); if (pointer.at != was) store.update(b.id) { it.copy(stage = pointer.at) }
            if (arrive.add(f) != null) store.update(b.id) { it.copy(foundAt = System.currentTimeMillis()) } } } }
    val heading by rememberHeading()
    val north = fix?.let { remember(it.lat.roundToInt(), it.lon.roundToInt()) { android.hardware.GeomagneticField(it.lat.toFloat(), it.lon.toFloat(), 0f, System.currentTimeMillis()).declination } } ?: 0f
    val card = remember { LiveNeedle(WornNeedle(0f, 1.5f, quick = 3f, damping = .6f)) }; val needle = remember { LiveNeedle(WornNeedle(0f)) }; val drum = remember { LiveNeedle(WornNeedle(along(6000f * 5280), .012f, round = false, damping = .6f)) }
    LaunchedEffect(Unit) { while (true) { delay(33); late = heard == 0L || android.os.SystemClock.elapsedRealtime() - heard > 15_000
        val a = aim; facing = (if (course.driving) course.degrees?.toFloat() else null) ?: heading?.let { it + north } ?: course.degrees?.toFloat() ?: facing
        card.step(-facing, .033f); if (a != null && fix?.mock != true) { needle.step(a.bearing.toFloat() - facing, .033f, if (pointer.close) 1f else 0f); drum.step(along((a.meters * 3.28084).toFloat()), .033f) } } }
    LaunchedEffect(moving) { if (!moving) { delay(45_000); role = "" } } // stopped for a while, so ask again next trip
    val near = aim?.let { pointer.close } == true; val say = when { fix?.mock == true -> "Turn off the fake-location app"; late -> "Waiting for GPS"; near -> "Close now. Steady and true."; else -> "Follow the needle, your own way." }
    val about = aim?.let { a -> val m = (a.meters / Geo.MILE).toFloat(); if (near) "Under a mile to the Spot" else "About ${roughly(m)} miles to the Spot" } ?: "Distance, waiting for GPS"

    Box { Page(if (role == "driver" && moving) "Driving Mode" else b.name, back, { if (role == "driver" && moving) DialButton("I’m a Passenger", { role = "passenger" }, Modifier.fillMaxWidth()) else DialNote(say, Modifier.fillMaxWidth()) }, dials = true) {
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) { val w = maxWidth; val skin = LocalSkin.current; val scale = androidx.compose.ui.platform.LocalDensity.current.fontScale; val driver = role == "driver" && moving
            val fixed = w * 130 / 350 + (if (driver) 90.dp * scale else 48.dp) + 24.dp; val window = w * 80 / 350 + 12.dp; val full = w * 302 / 350
            val roomy = skin != null && maxHeight - fixed - window >= full * .76f; val dial = minOf(full, maxHeight - fixed - if (roomy) window else 0.dp).coerceAtLeast(190.dp)
            Column(if (fixed + dial > maxHeight) Modifier.fillMaxSize().verticalScroll(rememberScrollState()) else Modifier.fillMaxSize(), Arrangement.spacedBy(12.dp), Alignment.CenterHorizontally) {
                RadioCompass({ needle.at }, { card.at }, "Radio compass. " + (aim?.let { "The Spot is roughly " + Spoken.compass(it.bearing) + "." } ?: "Waiting for GPS."), dial); DrumGauge({ drum.at }, about, w)
                if (driver) Plain(aim?.let { Spoken.turn(it.bearing - facing) + ", " + Spoken.compass(it.bearing) } ?: "Waiting for GPS")
                else Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { DialButton("Show on Map", { show = "Show on Map" }, Modifier.weight(1f), wear = "btn2"); DialButton("Safety", { show = "Safety" }, Modifier.weight(1f), true, "btn3") }
                if (roomy) Window(skin!!, w) } } }
        if (moving && role.isEmpty()) Sheet("Driver Check", {}) { Body("You’re moving at ${(course.metersPerSecond * 2.23694).roundToInt()} mph. Drivers get spoken directions, so nobody has to look at the phone."); Btn("I’m Driving", { role = "driver" }); Btn("I’m a Passenger", { role = "passenger" }, kind = Kind.LINE) }
        else if (show == "Show on Map") Sheet(show, { show = "" }) { Body("This gives away the Spot and opens it in your maps app. It still counts as a finish."); Btn("Show Me", { show = ""; store.update(b.id) { it.copy(revealed = true) }; ctx.launch(Intent(Intent.ACTION_VIEW, Uri.parse("geo:${b.lat},${b.lon}?q=${b.lat},${b.lon}(${Uri.encode(b.place)})")))  }); Btn("Keep It Secret", { show = "" }, kind = Kind.LINE) }
        else if (show == "Safety") Sheet(show, { show = "" }) { val f = fix
            if (f != null) Line(Glyph.PIN, "You are at %.5f, %.5f".format(Locale.US, f.lat, f.lon), "Read this to 911 if they ask")
            Btn("Call 911", { ctx.launch(Intent(Intent.ACTION_DIAL, Uri.parse("tel:911"))) })
            if (f != null) Btn("Text Someone My Location", { ctx.launch(Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:")).putExtra("sms_body", "I’m here: https://maps.google.com/?q=%.5f,%.5f".format(Locale.US, f.lat, f.lon))) }, kind = Kind.LINE)
            Btn("End This Quest", { store.drop(b.id); back() }, kind = Kind.LINE); Btn("Close", { show = "" }, kind = Kind.LINE) }
    }
    if (role == "driver" && moving) Voice { aim?.let { Triple(Spoken.turn(it.bearing - facing), Spoken.compass(it.bearing), (it.meters / Geo.MILE).toFloat()) } }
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

/** Storyboard 8.7. The place finally gets its name and its story. */
@Composable private fun Found(b: BuiltIn, points: Int, back: () -> Unit, more: () -> Unit) { val ctx = LocalContext.current
    Page("Spot Found", back, { Btn("Find Another", more); Btn("Report a Problem", { ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_SUBJECT, "spotQuest built-in quest: ${b.name}").putExtra(Intent.EXTRA_TEXT, "\n\nQuest ${b.id}, spotQuest ${BuildConfig.VERSION_NAME}"), "Report a Problem")) }, kind = Kind.DARK) }) {
        Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(4.dp), Alignment.CenterHorizontally) { Coin(); Head(b.name, 48, c.accent); Text("You’re at ${b.place}", color = c.text, textAlign = TextAlign.Center); Soft("1 point, $points ${if (points == 1) "quest" else "quests"} finished") }
        Card(gap = 10.dp) { Head("About This Place"); b.story.forEach { Body(it) }
            b.sources.forEachIndexed { i, s -> Box(Modifier.heightIn(min = 48.dp).clickable(role = Role.Button) { ctx.launch(Intent(Intent.ACTION_VIEW, Uri.parse(s))) }, Alignment.CenterStart) { Text("Source ${i + 1}: ${Uri.parse(s).host}", color = c.accent, textDecoration = TextDecoration.Underline) } } }
        Card { Line(Glyph.CHECK, "Chosen by spotQuest", "Checked against public records, not visited by us. If anything here is wrong or closed, please report it.") }
    }
}
