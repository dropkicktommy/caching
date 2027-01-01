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
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import caching.race.*
import java.io.File
import java.text.DateFormat
import java.util.Date
import java.util.UUID
import kotlin.math.roundToInt

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState); enableEdgeToEdge()
        val store = SpotStore(File(filesDir, "spots.json"))
        setContent { AppTheme { App(store) } }
    }
}

/** [screen] is a name, plus a spot id when recording that spot again. */
@Composable fun App(store: SpotStore) {
    var screen by rememberSaveable { mutableStateOf("Races") }; var again by rememberSaveable { mutableStateOf<String?>(null) }
    val spots by store.spots.collectAsState()
    fun go(s: String, id: String? = null) { again = id; screen = s }
    val back = when (screen) { "Record a Spot" -> "Saved Spots"; "Saved Spots" -> "Races"; else -> null }
    BackHandler(back != null) { go(back!!) }
    key(screen) {
        when (screen) {
            "Saved Spots" -> SavedSpots(spots, store.damaged, { go("Races") }, { go("Record a Spot", it) }, store::delete)
            "Record a Spot" -> RecordSpot(spots.firstOrNull { it.id == again }, { go("Saved Spots") }) { store.save(it); go("Saved Spots") }
            else -> Races { go("Saved Spots") }
        }
    }
}

@Composable fun Page(title: String, back: (() -> Unit)? = null, bottom: @Composable ColumnScope.() -> Unit = {}, content: @Composable ColumnScope.() -> Unit) {
    val ctx = LocalContext.current
    Column(Modifier.fillMaxSize().background(c.ground).windowInsetsPadding(WindowInsets.safeDrawing).padding(horizontal = 20.dp)) {
        Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
            if (back != null) Round(Glyph.BACK, "Back", onClick = back)
            Head(title, 28, modifier = Modifier.weight(1f))
            Round(Glyph.NOTE, "Feedback", outlined = true) { sendFeedback(ctx, title) }
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(bottom = 16.dp), Arrangement.spacedBy(14.dp), content = content)
        Column(Modifier.padding(top = 10.dp, bottom = 16.dp), Arrangement.spacedBy(10.dp), content = bottom)
    }
}

private fun sendFeedback(ctx: android.content.Context, screen: String) {
    // Names the screen and phone model only. Never a place.
    val text = "\n\ncaChing ${BuildConfig.VERSION_NAME}, $screen screen\n${Build.MANUFACTURER} ${Build.MODEL}, Android ${Build.VERSION.RELEASE}"
    ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_SUBJECT, "caChing feedback").putExtra(Intent.EXTRA_TEXT, text), "Send Feedback"))
}

@Composable private fun Races(create: () -> Unit) = Page("Races", bottom = { Btn("Create Race", create) }) {
    Column(Modifier.fillMaxWidth().padding(top = 72.dp), Arrangement.spacedBy(16.dp), Alignment.CenterHorizontally) {
        Box(Modifier.size(150.dp).clip(CircleShape).background(c.gold), Alignment.Center) { Image(painterResource(R.drawable.ic_launcher_foreground), null, Modifier.requiredSize(225.dp)) }
        Head("No Races Yet", 34)
        Soft("Races you join or organize show up here.")
    }
}

private fun date(t: Long) = DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(t))

@Composable private fun SavedSpots(spots: List<Spot>, damaged: Boolean, back: () -> Unit, record: (String?) -> Unit, delete: (String) -> Unit) {
    var open by rememberSaveable { mutableStateOf<String?>(null) }; var sure by remember(open) { mutableStateOf(false) }; val now = System.currentTimeMillis()
    Page("Saved Spots", back, { Btn("Record a Spot", { record(null) }) }) {
        Body("A race finish has to be a spot you’ve recorded in person, so racers are never sent somewhere a person can’t reach.")
        if (damaged) Line(Glyph.WARN, "Your saved spots couldn’t be read", "A copy was kept on this phone", c.alert)
        for (s in spots) { val ready = s.usableAt(now)
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(c.card).clickable { open = if (open == s.id) null else s.id }.padding(16.dp), Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) { Head(s.name); Soft("${s.place.text}, recorded ${date(s.visit.at)}") }
                    Body(if (ready) "Ready" else "Visit again", color = if (ready) c.accent else c.alert)
                }
                if (open == s.id) {
                    Soft(listOf(s.wayIn, s.lastStretch, s.safeHours).filter { it.isNotBlank() }.joinToString("\n"))
                    Soft("Good until ${date(Visits.expiresAt(s.visit.at))}")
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
    val missing = when { !done -> null; name.isBlank() -> "Add a name to save"; place.isEmpty() -> "Choose public or remote to save"; way.isEmpty() -> "Choose a way in to save"; hours.isEmpty() -> "Choose safe hours to save"; else -> "" }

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
                !ok -> { Head("Location Needed", 28, c.accent); Soft(if (refused) "Turn on Precise location for caChing, then come back." else "caChing has to know you’re standing at the finish.") }
                !Gps.on(ctx) && Gps.override == null -> { Head("Location Is Off", 28, c.alert); Soft("Turn on Location in your phone’s quick settings.") }
                else -> {
                    val bad = step == RecordStep.FAKE || step == RecordStep.WEAK || step == RecordStep.MOVED
                    Row(verticalAlignment = Alignment.CenterVertically) { Head(if (done) "Location Locked" else "Finding Your Spot", 28, if (bad) c.alert else c.accent, Modifier.weight(1f)); if (done) Icon(Glyph.CHECK, c.accent, 28.dp) }
                    if (done) Soft("Accurate to ${(recorder.accuracy * 3.28084).roundToInt()} ft.") else {
                        Body(step.text + if (step == RecordStep.RECORDING) " for 30 seconds" else "", Modifier.semantics { liveRegion = LiveRegionMode.Polite })
                        Box(Modifier.fillMaxWidth().height(10.dp).clip(CircleShape).background(c.line).semantics { progressBarRangeInfo = ProgressBarRangeInfo(progress, 0f..1f) }) { Box(Modifier.fillMaxWidth(progress).fillMaxHeight().background(c.gold)) }
                    }
                }
            }
        }
        Field("Private name", name, { name = it }, "Only you see this")
        Choices("Place", listOf("Public", "Remote"), place) { place = it }
        Soft("Remote spots are for friends’ races and trusted organizers.")
        Choices("Way In", listOf("Drive", "Walk", "Drive and walk", "Other"), way) { way = it }
        Field("Last stretch, shown to racers", last, { last = it }, "0.4 mi walk on a gravel path")
        Choices("Safe Hours", listOf("Any hour", "Daylight only"), hours) { hours = it }
        Line(Glyph.LOCK, "Post your race once you’re somewhere safe", "Saved only on this phone for 6 months. Works with no signal.")
    }
}
