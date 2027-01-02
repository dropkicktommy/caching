package caching.app

import android.Manifest.permission.ACCESS_COARSE_LOCATION
import android.Manifest.permission.ACCESS_FINE_LOCATION
import android.Manifest.permission.POST_NOTIFICATIONS
import android.app.*
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.Uri
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.util.AtomicFile
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import caching.core.*
import caching.race.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import java.io.File
import java.time.ZoneId

/** One quick race as this phone knows it. [mine] are this phone's own signed messages, sent again after a restart. */
@Serializable data class Game(val room: Room, val since: Long, val notes: List<NowNote> = emptyList(), val mine: List<String> = emptyList(), val stage: Int = 0, val from: List<Double> = emptyList(), val arrivedAt: Long = 0, val miles: Int = 3, val way: String = "Drive", val firm: Boolean = false) { override fun toString() = "Game($room)" }

/** Runs the quick race for the whole app, so changing screens or restarting the phone loses nothing. */
class NowStore(private val file: File, private val me: MeStore) {
    private val atomic = AtomicFile(file); private val json = Json { ignoreUnknownKeys = true }; private var pool: RelayPool? = null
    private val state = MutableStateFlow(try { json.decodeFromString(Game.serializer(), String(atomic.readFully())).takeIf { System.currentTimeMillis() - it.since * 1000 < 86_400_000 } } catch (e: Exception) { null })
    val game: StateFlow<Game?> = state; init { if (state.value != null) connect() }
    @Synchronized private fun write(g: Game?) { if (g == null) atomic.delete() else { val out = atomic.startWrite(); try { out.write(json.encodeToString(Game.serializer(), g).toByteArray()); atomic.finishWrite(out) } catch (e: Exception) { atomic.failWrite(out); throw e } }; state.value = g }
    @Synchronized fun change(f: (Game) -> Game) { state.value?.let { write(f(it)) } }
    private fun connect() { pool?.stop(); val g = state.value ?: return; val r = g.room
        pool = RelayPool(Mail.urls, Mail.http, r.id, g.since - 60) { m -> Now.open(m, r)?.let { n -> change { if (it.room != r || n in it.notes || it.notes.size > 500) it else it.copy(notes = it.notes + n) } } }.also { p -> p.start(); g.mine.forEach { p.publish(SignedMessage.fromJson(json.parseToJsonElement(it).jsonObject)) } } }
    fun enter(r: Room) { if (state.value?.room == r) return; write(Game(r, System.currentTimeMillis() / 1000)); connect() }
    fun host() = enter(Now.room(me.identity()!!, me.me.value.nickname))
    /** Counts here straight away and goes out to the others as soon as there's signal. */
    fun post(n: NowNote) { val k = me.identity() ?: return; val g = state.value ?: return; val m = Now.seal(k, g.room, n, System.currentTimeMillis() / 1000); val own = Now.open(m, g.room)!!; change { it.copy(notes = it.notes + own, mine = it.mine + m.toJson().toString()) }; pool?.publish(m) }
    /** Gives a last message a moment to go out. */
    fun leave() { val p = pool; pool = null; write(null); if (p != null) Thread { Thread.sleep(8000); p.stop() }.apply { isDaemon = true }.start() }
    fun key() = me.identity()
    fun signal() = pool?.status()?.any { it.connected } == true
}

/** Keeps GPS running while a race is on and another app, such as a map, is in front. */
class RaceService : Service() {
    private var lock: PowerManager.WakeLock? = null
    override fun onBind(intent: Intent?): IBinder? = null
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int { val nm = getSystemService(NotificationManager::class.java); nm.createNotificationChannel(NotificationChannel("race", "Quest in progress", NotificationManager.IMPORTANCE_LOW))
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        try { startForeground(1, Notification.Builder(this, "race").setSmallIcon(R.drawable.ic_launcher_monochrome).setContentTitle(intent?.getStringExtra("title") ?: "Your quest is on").setContentText("Tap for your dials").setContentIntent(open).setOngoing(true).build(), ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION) } catch (e: Exception) { stopSelf(); return START_NOT_STICKY }
        if (lock == null) lock = getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "spotquest:race").apply { acquire(48 * 3_600_000L) }; return START_NOT_STICKY }
    override fun onDestroy() { lock?.let { if (it.isHeld) it.release() }; lock = null; super.onDestroy() }
    override fun onTaskRemoved(rootIntent: Intent?) = stopSelf()
    companion object { private val holders = mutableSetOf<String>()
        /** Runs while anything still needs it, such as a race and its trip chart. */
        fun hold(ctx: Context, who: String, title: String) { holders += who; start(ctx, title) }
        fun release(ctx: Context, who: String) { holders -= who; if (holders.isEmpty()) ctx.stopService(Intent(ctx, RaceService::class.java)) }
        /** Android refuses only when the app isn't in front. */ private fun start(ctx: Context, title: String) { if (Gps.override == null) try { ctx.startForegroundService(Intent(ctx, RaceService::class.java).putExtra("title", title)) } catch (e: Exception) { } } }
}

private fun clock(ms: Long): String { val s = maxOf(0, ms) / 1000; return if (s >= 3600) "%d:%02d:%02d".format(s / 3600, s / 60 % 60, s % 60) else "%d:%02d".format(s / 60, s % 60) }
private fun names(l: List<String>) = if (l.size < 2) l.joinToString() else l.dropLast(1).joinToString(", ") + " and " + l.last()
private val Ways = listOf("Walk or Roll", "Bus", "Bike", "Drive"); private val Far = listOf("1 mi" to 1, "3 mi" to 3, "10 mi" to 10, "Farther" to 30)

/** The whole quick race: agree, gather, count down, race and standings. [join] is a room from a scanned code. */
@Composable fun RaceNow(me: Me, store: MeStore, now: NowStore, outings: OutingStore, join: Room?, back: () -> Unit, explore: () -> Unit, no: (String) -> Unit, open: (String) -> Unit) { val ctx = LocalContext.current; val g by now.game.collectAsState(); val found = outings.outings.collectAsState().value.filter { o -> o.foundAt > 0 && BuiltIns.all(ctx).any { it.id == o.id } }.map { it.id }
    var naming by rememberSaveable { mutableStateOf(false) }; val game = g
    if (game == null) { fun enter() { if (join != null) now.enter(join) else now.host(); now.post(NowNote(NowType.JOIN, store.me.value.nickname, found)) }
        return Box { Page("Race Now", back, { if (!me.agreed) Soft("Accepting covers every Race Now."); Btn(if (join != null) "Join ${join.name}’s Race" else "Start a Group", { store.update { it.copy(agreed = true) }; if (me.hasProfile) enter() else naming = true }); if (join == null) Btn("Scan a Friend’s Code", { Scan.start(ctx, no, open) }, kind = Kind.LINE) }) {
            Body("The app picks a secret built-in Spot that nobody in your group has found. First one there wins.")
            Card(gap = 14.dp) { Head("You Agree To"); for (t in listOf("I’m 18 or older, and I race at my own risk.", "I’ll obey traffic and trespassing laws.", "I won’t drive tired, impaired or on my phone.", "The needle points straight, not along a safe route. I choose my own way.", "No win is worth an injury. I can always quit.")) Line(Glyph.CHECK, t) }
            Card(gap = 14.dp) { Line(Glyph.LOCK, "What the group sees", "Your nickname, which built-in quests you’ve found, and when you finish. Never where you are."); Line(Glyph.FLAG, "Points only, no prizes") } }
            if (naming) NameSheet("The group sees this.", store, { naming = false }) { naming = false; enter() } } }

    val mine = me.pubkey; val start = Now.start(game.room, game.notes); val out = game.notes.any { it.from == mine && it.type == NowType.OUT }; var t by remember { mutableLongStateOf(System.currentTimeMillis()) }; LaunchedEffect(Unit) { while (true) { t = System.currentTimeMillis(); delay(250) } }
    val b = start?.let { s -> BuiltIns.all(ctx).firstOrNull { it.id == s.pick } }; val seated = start == null || mine in Now.racers(game.room, game.notes)
    when { start == null -> Lobby(me, store, now, game, found, back)
        b == null || !seated -> Page("Race Now", back, { Btn("Leave", { now.leave(); back() }) }) { Body(if (b == null) "The Spot isn’t in this version of spotQuest. Everyone needs the same version to race." else "This race started before you got in.") }
        out || game.arrivedAt > 0 || t > start.at + Now.LIMIT_MS -> { val hikes = LocalHikes.current; DisposableEffect(Unit) { hikes?.stop(); RaceService.release(ctx, "now"); onDispose {} }; Results(me, now, game, b, out, t > start.at + Now.LIMIT_MS, back, explore) }
        else -> NeedLocation("Race Now", store, back) { Racing(now, game, start, b, t, outings) } }
}

/** Storyboard 3.4. */
@Composable private fun Lobby(me: Me, store: MeStore, now: NowStore, g: Game, found: List<String>, back: () -> Unit) { val ctx = LocalContext.current; val host = g.room.host == me.pubkey; val who = Now.racers(g.room, g.notes); var code by rememberSaveable { mutableStateOf(false) }; var bring by rememberSaveable { mutableStateOf(false) }; var asked by rememberSaveable { mutableStateOf("") }; var here by remember { mutableStateOf<Fix?>(null) }; var ok by remember { mutableStateOf(Gps.override != null || lastPlaceAllowed(ctx)) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { ok = it[ACCESS_FINE_LOCATION] == true }; val want = arrayOf(ACCESS_FINE_LOCATION, ACCESS_COARSE_LOCATION) + if (Build.VERSION.SDK_INT >= 33) arrayOf(POST_NOTIFICATIONS) else emptyArray()
    if (ok) LaunchedEffect(Unit) { Gps.fixes(ctx).collect { if (!it.mock && (here == null || Geo.meters(here!!, it) > 200)) here = it } }
    val gone = g.notes.filter { it.type == NowType.OUT }.map { it.from }; val others = who.filterKeys { it != me.pubkey && it !in gone }.values.map { it.name }; val list = names(listOf("You") + others); val leave = { now.post(NowNote(NowType.OUT)); now.leave(); back() }
    if (code) { val key = remember { now.key() }; val link = remember(g.room) { Now.link(key!!, g.room, g.since) }; return CodePage("Race Code", link, "${g.room.name}’s Race", "Friends open spotQuest, tap Race Now, then Scan a Friend’s Code. The code works for one day.") { code = false } }
    if (bring) { val crews = LocalCrews.current; return TeamPicker(store, { bring = false }, "Invite Them", solo = false) { t -> val k = now.key(); if (k != null) crews?.post(t.id, CrewNote(CrewType.RACE, link = Now.link(k, g.room, System.currentTimeMillis() / 1000))); asked = t.name; bring = false } }
    if (!host && g.room.host in gone) return Page("Race Now", back, { Btn("Leave", leave) }) { Head("Called Off", 44, c.accent); Body("${g.room.name} ended the group before the start.") }
    if (!host) return Page("Race Now", back, { if (!ok) Btn("Allow Location", { ask.launch(want) }); Btn("Leave", leave, kind = Kind.LINE) }) { Head("You’re In", 44, c.accent); Body("${g.room.name} picks when to start. Keep this screen open.")
        Card(gap = 4.dp) { Head("Racers"); Body(list); if (g.room.host !in who) Soft("Looking for ${g.room.name}’s phone. This can take a few seconds.") }; if (!ok) Line(Glyph.WARN, "Location is off", "You can’t race without it", c.alert); Signal(now) }
    val all = BuiltIns.all(ctx); val done = who.values.flatMap { it.found }.toSet() + found; val fits = here?.let { Now.fits(all, it, g.miles.toDouble(), done, g.firm, System.currentTimeMillis(), ZoneId.of("America/New_York"), g.way == "Bus") }
    Page("Race Now", back, { if (others.isEmpty()) Soft("Waiting for at least one more racer.") else if (fits?.isEmpty() == true) Soft("No Spots fit. Try a longer distance, or race in daylight.")
        Btn("Pick a Spot and Start", { val p = Now.pick(fits!!); now.post(NowNote(NowType.START, pick = p.id, decoys = Decoys.plan(p.stop), startAt = System.currentTimeMillis() + Now.COUNTDOWN_MS)) }, enabled = others.isNotEmpty() && !fits.isNullOrEmpty()); Btn("Cancel Race", leave, kind = Kind.LINE) }) {
        Card { Row(verticalAlignment = Alignment.CenterVertically) { Head("Racers", modifier = Modifier.weight(1f)); Btn("Show Code", { code = true }, Modifier, Kind.LINE, small = true) }; Body(list); Btn("Invite a Team", { bring = true }, kind = Kind.LINE, small = true); Soft(if (asked.isEmpty()) "New racers agree to the rules first." else "Sent to $asked. They see it when they open spotQuest, so give them a shout.", size = 15) }
        Choices("Getting There", Ways, g.way) { w -> now.change { it.copy(way = w) } }; Choices("Distance", Far.map { it.first }, Far.first { it.second == g.miles }.first) { d -> now.change { it.copy(miles = Far.first { f -> f.first == d }.second) } }
        Switch("Firm, No Steps", "Only Spots where public records confirm both", g.firm) { on -> now.change { it.copy(firm = on) } }
        if (!ok) { Line(Glyph.WARN, "Location is off", "The app needs it to find Spots near you", c.alert); Btn("Allow Location", { ask.launch(want) }, kind = Kind.LINE) }
        Card(gap = 14.dp) { if (fits == null) Line(Glyph.CLOCK, if (ok) "Finding you" else "Waiting for location") else if (fits.isEmpty()) Line(Glyph.WARN, "No Spots fit", "${all.size} built-in Spots so far, all around Cincinnati. Some close at dark.", c.alert) else Line(Glyph.CHECK, if (fits.size == 1) "1 Spot fits, open now" else "${fits.size} Spots fit, all open now", "Going by public records. We haven’t visited.")
            Line(Glyph.WARN, if (g.miles > 10) "Up to 30 mi each way" else "Up to ${g.miles} mi each way", if (g.way == "Bus") "Buses may stop before you’re done" else "In a straight line. Roads are longer.", c.alert); Line(Glyph.CLOCK, "Starts 5 minutes after you tap", "Points only, no prizes") }
        Signal(now) }
}
@Composable private fun Signal(now: NowStore) { var on by remember { mutableStateOf<Boolean?>(null) }; LaunchedEffect(Unit) { delay(6000); while (true) { on = now.signal(); delay(3000) } }; if (on == false) Line(Glyph.WARN, "No connection", "Phones can’t find each other until this one is online", c.alert) }

@Composable private fun Racing(now: NowStore, g: Game, s: NowStart, b: BuiltIn, t: Long, outings: OutingStore) { val ctx = LocalContext.current; var show by rememberSaveable { mutableStateOf("") }; val close = { show = "" }; if (show.isNotEmpty()) BackHandler(onBack = close)
    DisposableEffect(Unit) { RaceService.hold(ctx, "now", "Race Now is on"); onDispose {} }; if (t >= s.at) KeepHike("now-" + g.room.id, "Race Now is on")
    val track = rememberTrack(b.id, b.stop, s.decoys, g.stage, b.radius, s.at, { k, f -> if (!f.mock && (g.from.isEmpty() || k.pointer.at != g.stage)) now.change { it.copy(stage = k.pointer.at, from = it.from.ifEmpty { listOf(f.lat, f.lon) }) } }) { at -> if (now.game.value?.arrivedAt == 0L) { now.change { it.copy(arrivedAt = at) }; now.post(NowNote(NowType.FINISH, at = at)); outings.found(b, System.currentTimeMillis()) } }
    val quit = { now.post(NowNote(NowType.OUT)) }; val rows = Now.standings(g.room, g.notes)
    if (show == "Trip") return TripPage(LocalHikes.current?.live?.collectAsState()?.value, close)
    if (show == "Safety") return SafetyPage(track, g.from, close, { Card { Head("Reveal Finish"); Soft("Quit and see where it was."); Btn("Quit and Reveal Finish", { ctx.launch(Intent(Intent.ACTION_VIEW, Uri.parse("geo:${b.lat},${b.lon}?q=${b.lat},${b.lon}(${Uri.encode(b.place)})"))); quit() }, kind = Kind.LINE, small = true) } }) { Btn("Back to the Race", close, kind = Kind.DARK) }
    if (t < s.at) return Page("Race Now", close, { Btn("Quit This Race", quit, kind = Kind.LINE) }) { Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) { Soft("Starts in"); Head(clock(s.at - t + 999), 84, c.accent); Body(names(rows.map { it.name })) }
        ExploreFacts(b, null); Card(gap = 14.dp) { Line(Glyph.WARN, "The needle points straight there", "It doesn’t know about roads, rivers or fences. Pick your own safe way."); Line(Glyph.CHECK, "You can use a map app on the way", "Your finish still counts while spotQuest is in the background") } }
    LiveDials("Race Now", track, { show = "Leave" }, "", "First one there wins. Get there safely.", listOf("Racers" to { show = "Racers" }, "Look For" to { show = "Look For" }, "Safety" to { show = "Safety" }), { Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) { DialStat("Elapsed", clock(t - s.at), Modifier.weight(1f)); DialStat("Arrived", "${rows.count { it.place != null }} of ${rows.size}", Modifier.weight(1f), true) } }, trip = { show = "Trip" }) {
        when (show) { "Racers" -> Sheet(show, close) { Rows(rows, null); Btn("Close", close, kind = Kind.LINE) }; "Look For" -> Sheet(show, close) { Body(b.look); Btn("Close", close, kind = Kind.LINE) }
            "Leave" -> Sheet("Leave the Race", close) { Body("Quitting is always fine. The group sees that you’re out."); Btn("Keep Racing", close); Btn("Quit", quit, kind = Kind.LINE) } } }
}
@Composable private fun Rows(l: List<NowRow>, me: String?) { for (r in l) Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { Head(r.place?.toString() ?: "–", 30, if (r.place == 1) c.accent else c.text, Modifier.width(30.dp)); Body(r.name + if (r.key == me) " (you)" else "", Modifier.weight(1f)); if (r.timeMs != null) Head(clock(r.timeMs!!), 24) else Soft(if (r.out) "Out" else "Racing") } }

@Composable private fun Results(me: Me, now: NowStore, g: Game, b: BuiltIn, out: Boolean, over: Boolean, back: () -> Unit, explore: () -> Unit) { val rows = Now.standings(g.room, g.notes); val mine = rows.firstOrNull { it.key == me.pubkey }; val waiting = rows.count { it.place == null && !it.out }; val hikes = LocalHikes.current
    Page("Standings", back, { Btn("Done", { hikes?.drop("now-" + g.room.id); now.leave(); back() }) }) {
        Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(4.dp), Alignment.CenterHorizontally) { if (mine?.place != null) Coin(); Head(if (mine?.place == 1) "You Won" else if (mine?.place != null) "Finished" else if (out) "You’re Out" else "Time’s Up", 56, c.accent); if (mine?.timeMs != null) Head(clock(mine.timeMs!!), 40) ; if (mine?.place != null) Soft("1 point for reaching ${b.place}") }
        Card { Head("Standings"); Rows(rows, me.pubkey); if (waiting > 0 && !over) Soft("Waiting on $waiting. Times within 10 seconds are a tie.", size = 15) }
        TripCard("now-" + g.room.id); if (mine?.place != null) Story(b) else Soft("The Spot stays secret, so you can still go find it.") }
}
private fun lastPlaceAllowed(ctx: Context) = ctx.checkSelfPermission(ACCESS_FINE_LOCATION) == android.content.pm.PackageManager.PERMISSION_GRANTED
