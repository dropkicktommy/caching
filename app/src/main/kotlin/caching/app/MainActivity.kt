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

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState); enableEdgeToEdge()
        val store = SpotStore(File(filesDir, "spots.json")); val me = MeStore(File(filesDir, "me.json")); val outings = OutingStore(File(filesDir, "outings.json"))
        setContent { App(store, me, outings) }
    }
}

/** [screen] is a name, plus a spot id when recording that spot again. */
@Composable fun App(store: SpotStore, me: MeStore, outings: OutingStore) {
    val my by me.me.collectAsState()
    var screen by rememberSaveable { mutableStateOf(if (my.welcomed) "Quests" else "Welcome") }; var again by rememberSaveable { mutableStateOf<String?>(null) }
    val spots by store.spots.collectAsState()
    val out by outings.outings.collectAsState(); var from by rememberSaveable { mutableStateOf("Quests") }; var kind by rememberSaveable { mutableStateOf("All") }
    fun go(s: String, id: String? = null) { if (s == "Explore") from = screen; again = id; screen = s }
    val back = when (screen) { "Record a Spot" -> "Create Quest"; "Welcome", "Quests" -> null; "Explore" -> from; else -> "Quests" }
    AppTheme(my.theme, my.look, my.color) {
        BackHandler(back != null) { go(back!!) }
        key(screen) {
            when (screen) {
                "Welcome" -> Welcome({ me.update { it.copy(welcomed = true) }; go("Quests") }, { me.update { it.copy(welcomed = true) }; go("Sample Quest") })
                "Discover" -> Discover(::go, kind, { kind = it }, out, { go("Explore", it) }) { go("Sample Quest") }
                "Explore" -> key(again) { ExploreQuest(again ?: "", outings, { go(from) }) { kind = "Explore"; go("Discover") } }
                "Profile" -> Profile(my, me, out, ::go)
                "Sample Quest" -> SampleRace { go("Quests") }
                "Create Quest" -> SavedSpots(spots, store.damaged, { go("Quests") }, { go("Record a Spot", it) }, store::delete)
                "Record a Spot" -> RecordSpot(spots.firstOrNull { it.id == again }, { go("Create Quest") }) { store.save(it); go("Create Quest") }
                else -> Races(::go, out) { go("Explore", it) }
            }
        }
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
            Round(Glyph.NOTE, "Feedback", outlined = true, skin = skin) { sendFeedback(ctx, title) }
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

/** Storyboard 3.2. The map, the meeting point and steps 2 and 3 come with race creation. */
@Composable private fun SavedSpots(spots: List<Spot>, damaged: Boolean, back: () -> Unit, record: (String?) -> Unit, delete: (String) -> Unit) {
    val now = System.currentTimeMillis(); var race by rememberSaveable { mutableStateOf("") }
    var open by rememberSaveable { mutableStateOf(spots.firstOrNull { it.usableAt(now) }?.id) }; var sure by remember(open) { mutableStateOf(false) }
    Page("Create Quest", back, { Soft("This build stops here. Quest rules, prizes and invites come next."); Btn("Use This Spot", {}, enabled = false) }) {
        Soft("Step 1 of 3: Race finish")
        Field("Quest name", race, { race = it })
        Row(verticalAlignment = Alignment.CenterVertically) { Head("Saved Spots", modifier = Modifier.weight(1f)); Btn("Record a Spot", { record(null) }, Modifier, Kind.LINE, small = true) }
        if (damaged) Line(Glyph.WARN, "Your saved spots couldn’t be read", "A copy was kept on this phone", c.alert)
        if (spots.isEmpty()) Body("A finish has to be a spot you’ve stood at, so racers are never sent somewhere a person can’t reach.")
        for (s in spots) { val ready = s.usableAt(now); val on = open == s.id; val shape = RoundedCornerShape(16.dp)
            Column(Modifier.fillMaxWidth().clip(shape).background(c.card).border(2.dp, if (on) c.accent else c.line, shape).clickable { open = s.id }.semantics { selected = on; role = Role.RadioButton }.padding(14.dp), Arrangement.spacedBy(10.dp)) {
                Row(Modifier.heightIn(min = 40.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                    Box(Modifier.size(22.dp).border(if (on) 7.dp else 2.dp, if (on) c.accent else c.line, CircleShape))
                    Column(Modifier.weight(1f)) { Body(s.name); Soft("Recorded ${date(s.visit.at)}", size = 15) }
                    androidx.compose.material3.Text(if (ready) "Ready" else "Visit again", color = if (ready) c.accent else c.alert, fontSize = 15.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold)
                }
                if (on) {
                    Soft((listOf(s.place.text, s.wayIn, s.lastStretch, s.safeHours).filter { it.isNotBlank() } + "Good until ${date(Visits.expiresAt(s.visit.at))}").joinToString("\n"), size = 15)
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Btn("Record Again", { record(s.id) }, Modifier.weight(1f), Kind.LINE, small = true); Btn(if (sure) "Confirm Delete" else "Delete", { if (sure) delete(s.id) else sure = true }, Modifier.weight(1f), Kind.LINE, small = true)
                    }
                }
            }
        }
        Line(Glyph.LOCK, "Only you can see these", "Racers get bearing and distance, never a map")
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
    // Coming back from the phone's settings
    androidx.lifecycle.compose.LifecycleResumeEffect(Unit) { if (Gps.override == null) ok = allowed(); onPauseOrDispose {} }
    if (ok) LaunchedEffect(Unit) { Gps.fixes(ctx).collect { step = recorder.add(it); progress = recorder.progress } }
    val done = step == RecordStep.DONE
    val missing = when { !done -> null; name.isBlank() -> "Add a name to save"; place.isEmpty() -> "Choose public or remote to save"; way.isEmpty() -> "Choose a way in to save"; hours.removePrefix("Open ").isBlank() -> "Choose safe hours to save"; else -> "" }

    // Leaving would lose a location the organizer may have hiked to, so it takes a second step.
    var leaving by rememberSaveable { mutableStateOf(false) }
    val leave = { if (done) leaving = true else back() }
    BackHandler(done) { leaving = !leaving }
    Page("Record a Spot", leave, {
        if (leaving) { Head("Unsaved Spot", color = c.alert); Soft("You’d have to come back here to record it again.")
            Btn("Keep Editing", { leaving = false }); Btn("Discard Spot", back, kind = Kind.LINE)
        } else if (!ok) Btn(if (refused) "Open Phone Settings" else "Allow Precise Location", {
            if (refused) ctx.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.parse("package:${ctx.packageName}"))) else ask.launch(arrayOf(ACCESS_FINE_LOCATION, ACCESS_COARSE_LOCATION))
        }) else { if (!missing.isNullOrEmpty()) Soft(missing)
            Btn("Save Spot", { save(Spot(old?.id ?: UUID.randomUUID().toString(), name.trim(), recorder.stop!!, recorder.accuracy, recorder.visit!!, if (place == "Remote") Place.REMOTE else Place.PUBLIC, way, last.trim(), hours)) }, enabled = missing == "") }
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
        Line(Glyph.LOCK, "Post your quest once you’re somewhere safe", "Saved on this phone for 6 months")
    }
}
