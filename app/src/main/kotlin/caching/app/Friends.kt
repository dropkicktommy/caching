package caching.app

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.AtomicFile
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import caching.core.*
import caching.race.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.KSerializer
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import java.io.File
import java.util.concurrent.TimeUnit

/** A list kept in one private file. A file that can't be read is set aside, never overwritten. */
open class ListStore<T>(private val file: File, item: KSerializer<T>, private val id: (T) -> String) {
    private val atomic = AtomicFile(file); private val json = Json { ignoreUnknownKeys = true }; private val format = ListSerializer(item)
    private val state = MutableStateFlow(if (!file.exists()) emptyList() else try { json.decodeFromString(format, String(atomic.readFully())) } catch (e: Exception) { file.copyTo(File(file.path + ".damaged"), true); emptyList() })
    val all: StateFlow<List<T>> = state
    @Synchronized private fun write(l: List<T>) { val out = atomic.startWrite(); try { out.write(json.encodeToString(format, l).toByteArray()); atomic.finishWrite(out) } catch (e: Exception) { atomic.failWrite(out); throw e }; state.value = l }
    @Synchronized fun put(t: T) = write(listOf(t) + state.value.filter { id(it) != id(t) })
    @Synchronized fun update(key: String, change: (T) -> T) = write(state.value.map { if (id(it) == key) change(it) else it })
    @Synchronized fun drop(key: String) = write(state.value.filter { id(it) != key })
}
/** Quests other people sent here, and quests this person sent out. */
class GotStore(f: File) : ListStore<Got>(f, Got.serializer(), { it.id })
class MineStore(f: File) : ListStore<MyQuest>(f, MyQuest.serializer(), { it.id })

/** A friend's Explore quest in the same shape as a built-in one, or null if its seal is broken or its Spot wasn't really visited. */
fun Got.goal(): BuiltIn? { if (invite.type != QuestType.EXPLORE) return null; val s = Quests.open(invite, invite.room) ?: return null; if (Visits.problem(Quests.config(id, organizer, invite, s), s.visit) != null) return null
    val by = invite.by.ifBlank { "a friend" }; return BuiltIn(id, invite.name, "Explore", s.stop.lat, s.stop.lon, Rules.ARRIVAL_METERS, invite.hours, "", "", listOf(s.message), emptyList(), if (invite.place == Place.REMOTE) "$by says it’s remote. Tell someone where you’re going." else "", invite.details.copy(stretch = invite.last), "any", invite.look, by) }
fun Got.decoys() = Quests.open(invite, invite.room)?.decoys.orEmpty()

/** Public relays carry sealed messages between phones. Nobody in between can read them. */
object Mail {
    var urls = listOf("wss://relay.damus.io", "wss://nos.lol", "wss://relay.primal.net")
    val http by lazy { OkHttpClient.Builder().pingInterval(30, TimeUnit.SECONDS).build() }
    /** True once any relay has the message. */
    suspend fun send(topic: String, m: SignedMessage, tries: Int = 40): Boolean { val p = RelayPool(urls, http, topic, m.createdAt) {}; p.start(); p.publish(m); return try { repeat(tries) { delay(500); if (p.status().any { it.accepted > 0 }) { delay(1500); return true } }; false } finally { p.stop() } }
    @Composable fun Listen(topic: String, since: Long, heard: (SignedMessage) -> Unit) { val hear by rememberUpdatedState(heard); DisposableEffect(topic) { val p = RelayPool(urls, http, topic, since) { hear(it) }; p.start(); onDispose { p.stop() } } }
}

sealed interface Arrived { class Quest(val id: String) : Arrived; class Join(val room: Room) : Arrived; class Team(val link: CrewLink, val from: String) : Arrived; class Signal(val note: TimedNote) : Arrived; class Fetch(val code: LinkMessage) : Arrived; class No(val why: String) : Arrived }
/** Takes any text with a spotQuest link in it: pasted, shared, scanned or tapped. Treated as hostile until checked. */
fun receive(text: String, me: Me, got: GotStore, now: Long = System.currentTimeMillis()): Arrived { val link = Links.find(text) ?: return Arrived.No("There’s no spotQuest invite in that. Copy the whole message and try again.")
    val m = when (val r = Links.read(link)) { is LinkResult.Bad -> return Arrived.No(r.reason + ". Ask for it again."); is LinkResult.Ok -> r.message }; val from = m.signed.pubkey
    if (from in me.blocked) return Arrived.No("You blocked whoever sent this.")
    return when (m.type) {
        MessageType.QUICK_RACE -> Now.room(m, now)?.let { if (from == me.pubkey) Arrived.No("That’s your own code. Friends scan it.") else Arrived.Join(it) } ?: Arrived.No("That race code is too old. Ask for a new one.")
        MessageType.INVITE_CODE -> if (from == me.pubkey) Arrived.No("That’s your own quest. It’s under Organized by You.") else Arrived.Fetch(m)
        MessageType.CREW -> Crews.open(m, now)?.let { Arrived.Team(it, from) } ?: Arrived.No("That team link is too old. Ask for a new one.")
        MessageType.START_KEY -> if (m.signed.content.length == 64) Arrived.Signal(TimedNote(TimedType.KEY, m.signed.content, from = from, sentAt = m.signed.createdAt, why = m.raceId)) else Arrived.No("That start signal can’t be read.")
        MessageType.RACE_INVITE -> { val i = Quests.invite(m) ?: return Arrived.No("That invite can’t be read. It may need a newer version of spotQuest."); if (from == me.pubkey) return Arrived.No("That’s your own quest. It’s under Organized by You.")
            val g = Got(m.raceId, from, i, now, link = link); if (i.deadline <= now) return Arrived.No(if (i.type == QuestType.RACE) "That race ended ${date(i.deadline)}." else "That quest is over. Its Spot expired on ${date(i.deadline)}."); if (i.type == QuestType.EXPLORE && g.goal() == null) return Arrived.No("That invite didn’t pass its checks, so it wasn’t opened.")
            val old = got.all.value.firstOrNull { it.id == g.id }; if (old == null || old.organizer == from && old.reply == Reply.REJECTED) got.put(g) else if (old.organizer == from && old.link.isEmpty()) got.update(g.id) { it.copy(link = link) } else if (old.organizer != from) return Arrived.No("That invite didn’t pass its checks, so it wasn’t opened."); Arrived.Quest(g.id) }
        else -> Arrived.No("This version of spotQuest can’t open that.") }
}
fun clip(ctx: Context) = try { ctx.getSystemService(ClipboardManager::class.java).primaryClip?.getItemAt(0)?.coerceToText(ctx)?.toString().orEmpty() } catch (e: Exception) { "" }

/** Google's scanner reads the code and hands back the text, so the app never asks for the camera. */
object Scan { fun start(ctx: Context, no: (String) -> Unit, ok: (String) -> Unit) { val help = "The scanner isn’t ready on this phone. Ask for the link by text instead, then tap Paste Invite."
    try { val o = com.google.mlkit.vision.codescanner.GmsBarcodeScannerOptions.Builder().setBarcodeFormats(com.google.mlkit.vision.barcode.common.Barcode.FORMAT_QR_CODE).enableAutoZoom().build()
        com.google.mlkit.vision.codescanner.GmsBarcodeScanning.getClient(ctx, o).startScan().addOnSuccessListener { ok(it.rawValue.orEmpty()) }.addOnFailureListener { no(help) } } catch (e: Exception) { no(help) } } }

/** Asks for a nickname the first time one is needed, and not before. */
@Composable fun BoxScope.NameSheet(why: String, me: MeStore, close: () -> Unit, done: () -> Unit) { var name by rememberSaveable { mutableStateOf("") }; var failed by remember { mutableStateOf(false) }
    Sheet("Your Nickname", close) { Body(why); Field("Nickname", name, { name = it }, max = 24); if (failed) Line(Glyph.WARN, "That couldn’t be saved", "Try again, or send feedback", c.alert); Btn("Save and Continue", { try { me.save(name.trim()); done() } catch (e: Exception) { failed = true } }, enabled = name.trim().length >= 2); Soft("No email or password. It’s kept on this phone.") } }

/** Shown after scanning, while the invite itself comes in. */
@Composable fun BoxScope.Fetching(code: LinkMessage, close: () -> Unit, got: (String) -> Unit) { var slow by remember { mutableStateOf(false) }; LaunchedEffect(code) { delay(15_000); slow = true }
    Mail.Listen(code.raceId, code.signed.createdAt - 60) { m -> Quests.unpark(m, code)?.let(got) }
    Sheet("Getting the Invite", close) { Body(if (slow) "Still looking. Both phones need to be online, and your friend’s code has to be on their screen." else "This takes a few seconds."); Btn("Cancel", close, kind = Kind.LINE) } }

@Composable fun InviteTools(open: (String) -> Unit, no: (String) -> Unit) { val ctx = LocalContext.current; Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Btn("Paste Invite", { open(clip(ctx)) }, Modifier.weight(1f), Kind.LINE, small = true); Btn("Scan a Code", { Scan.start(ctx, no, open) }, Modifier.weight(1f), Kind.LINE, small = true) } }

/** Storyboards 8.2 and 7.3. A name in an invite is only what someone typed, so the first one from anybody asks who sent it. */
@Composable fun FriendInvite(g: Got?, me: Me, store: MeStore, got: GotStore, outings: OutingStore, back: () -> Unit, crew: Crew? = null, accepted: () -> Unit = {}, rejected: () -> Unit = {}, team: (@Composable (() -> Unit) -> Unit)? = null, reply: (Entry) -> Unit) { var pick by rememberSaveable { mutableStateOf(false) }; if (pick && team != null) { androidx.activity.compose.BackHandler { pick = false }; return team { pick = false } }; val b = remember(g?.id) { g?.goal() }; if (g == null || b == null) return Page("Quest Invite", back) { Body("This invite isn’t on this phone any more.") }
    val ctx = LocalContext.current; var naming by rememberSaveable { mutableStateOf(false) }; val decline = { got.update(g.id) { it.copy(reply = Reply.REJECTED) }; rejected(); back() }
    fun accept() { outings.accept(b, System.currentTimeMillis(), g.decoys()); got.update(g.id) { it.copy(reply = Reply.ACCEPTED) }; reply(Entry(name = "", yes = true)); accepted() }
    if (g.organizer !in me.known) return Page("Quest Invite", back, { Btn("I Know Who Sent This", { store.update { it.copy(known = it.known + g.organizer) } }, kind = Kind.LINE); Btn("Decline", decline); Btn("Block", { store.update { it.copy(blocked = it.blocked + g.organizer) }; decline() }, kind = Kind.DARK) }) {
        Column { Head("First Invite from “${g.invite.by}”", 38, c.alert); Soft("That name is only what they typed.") }
        Card(gap = 14.dp) { Line(Glyph.WARN, "Check who sent it", "Look at the phone number or person you got it from. If you don’t know them, decline.", c.alert); Line(Glyph.LOCK, "They’re choosing a place for you to go", "You won’t see where until you get there or look at the map."); Line(Glyph.PERSON, "We don’t check anyone’s age or identity") } }
    val now = System.currentTimeMillis(); val over = g.invite.deadline <= now
    Box { Page("Quest Invite", back, { if (over) Body("This quest is over. Its Spot expired on ${date(g.invite.deadline)}.") else Btn(yes(), { if (me.hasProfile) accept() else naming = true }); Btn(no(), decline, kind = Kind.LINE) }) {
        Column { Head(b.name, 44, c.accent); Soft("From ${b.by}, someone you know") }; ExploreFacts(b, remember { lastPlace(ctx) }); if (team != null && !over) TeamRow(crew) { pick = true }
        if (g.invite.clue.isNotBlank()) Card(gap = 4.dp) { Head("From ${b.by}"); Body(g.invite.clue) }
        Card(gap = 14.dp) { Line(Glyph.CLOCK, "Open until ${date(g.invite.deadline)}"); Line(Glyph.CHECK, "No race rules", "Stop, turn back or peek at the map any time"); Line(Glyph.WARN, "The needle points straight there", "It doesn’t know about roads, rivers or fences. Pick your own safe way.") } }
        if (naming) NameSheet("${b.by} sees this when you accept and when you find the Spot.", store, { naming = false }) { naming = false; accept() } }
}

/** Storyboard 3.1. */
@Composable fun QuestTypes(go: (String) -> Unit, back: () -> Unit) = Page("Create Quest", back, { Btn("Record a Spot", { go("Record a Spot") }, kind = Kind.LINE); Btn("Try the Sample Quest", { go("Sample Quest") }, kind = Kind.DARK) }) {
    Soft("Use a Spot you’ve recorded, or let the app pick.")
    Open("Race Now", "No setup. The app picks a secret Spot near you, and you’re off in minutes.", Glyph.CLOCK, true) { go("Race Now") }
    Open("Race with a Start Time", "Your Spot, your start time, solo or teams, with prizes if you like.", Glyph.FLAG, true) { go("Create Race") }
    Open("Explore", "Your Spot, no clock and no winner. Share a place you love.", Glyph.AIM, true) { go("Create Explore") }
    Open("Saved Spots", "The places you’ve stood, and what you said about them.", Glyph.PIN, true) { go("Saved Spots") }
    Card(gap = 4.dp) { Body("Tours"); Soft("Coming in a later build: trips with several Spots.") }
}

/** Storyboard 8.1. */
@Composable fun CreateExplore(spots: List<Spot>, me: Me, store: MeStore, mine: MineStore, back: () -> Unit, record: () -> Unit, sent: (String) -> Unit) { val now = System.currentTimeMillis(); val ready = spots.filter { it.usableAt(now) }
    var pick by rememberSaveable { mutableStateOf(ready.firstOrNull()?.id) }; var name by rememberSaveable { mutableStateOf("") }; var message by rememberSaveable { mutableStateOf("") }; var look by rememberSaveable { mutableStateOf("") }; var sure by rememberSaveable { mutableStateOf(false) }; var naming by rememberSaveable { mutableStateOf(false) }
    val spot = ready.firstOrNull { it.id == pick }; val missing = when { spot == null -> "Record a Spot first"; name.isBlank() -> "Name the quest"; !sure -> "Confirm you’re allowed to send people there"; else -> "" }
    fun make() { val q = Quests.create(QuestType.EXPLORE, name, store.me.value.nickname, spot!!, message, System.currentTimeMillis(), look = look); mine.put(q); sent(q.id) }
    Box { Page("Create Explore", back, { if (missing.isNotEmpty()) Soft(missing); Btn("Next: Send It", { if (me.hasProfile) make() else naming = true }, enabled = missing.isEmpty()) }) {
        Head("Spot"); if (ready.isEmpty()) { Body("An Explore quest leads to a Spot you’ve stood at, so friends are never sent somewhere a person can’t reach."); Btn("Record a Spot", record, kind = Kind.LINE) }
        for (s in ready) Pick(s, pick == s.id, now) { pick = s.id }
        Field("Quest name", name, { name = it }, "The Flat Rock"); Field("Message at the Spot", message, { message = it }, "Sit on the flat rock. Look left.", 200, 4); Field("Look For, on the way", look, { look = it }, "A red barn, a stone wall, a hawk", 120, 2)
        Card { Switch("I’m allowed to send people here", "You’ve checked the hours and any signs", sure) { sure = it }; if (spot != null) Line(Glyph.CLOCK, "Open until ${date(Visits.expiresAt(spot.visit.at))}", "When the Spot expires") } }
        if (naming) NameSheet("Friends see this on your invite.", store, { naming = false }) { naming = false; make() } }
}

fun message(q: MyQuest, link: String) = "New Spot just dropped. Ready for a Quest?\n“${q.invite.name}” from ${q.invite.by}. No clock, go when you like.\nIn spotQuest, copy this whole message and tap Paste Invite.\n$link"
/** What the organizer sees after sending: the ways to share it, and who has answered. Storyboard 8.1's two buttons, plus the code itself. */
@Composable fun MyQuestPage(q: MyQuest?, me: MeStore, mine: MineStore, back: () -> Unit) { val key = remember { try { me.identity() } catch (e: Exception) { null } }; if (q == null || key == null) return Page("Your Quest", back) { Body("This quest isn’t on this phone any more.") }
    val ctx = LocalContext.current; val link = remember(q.id) { Quests.link(key, q, q.createdAt / 1000) }; var code by rememberSaveable { mutableStateOf(false) }; var sure by rememberSaveable { mutableStateOf(false) }
    Mail.Listen(q.id, q.createdAt / 1000 - 60) { m -> if (m.pubkey != key.pubkey) Quests.readEntry(m, q.invite.room)?.let { e -> mine.update(q.id) { it.copy(entries = Quests.merge(it.entries, e)) } } }
    var bring by rememberSaveable { mutableStateOf(false) }; var asked by rememberSaveable { mutableStateOf("") }; val crews = LocalCrews.current
    if (bring) { androidx.activity.compose.BackHandler { bring = false }; return TeamPicker(me, { bring = false }, "Send to Them", solo = false) { t -> crews?.go(t.id, q.id, q.invite.name, link); asked = t.name; bring = false } }
    if (code) { var up by remember { mutableStateOf<Boolean?>(null) }; LaunchedEffect(Unit) { while (up != true) up = withContext(Dispatchers.IO) { Mail.send(q.id, Quests.parked(key, q, System.currentTimeMillis() / 1000)) } }
        return CodePage("QR Code", remember { Quests.code(key, q, q.createdAt / 1000) }, q.invite.name, "Your friend opens spotQuest, taps Scan a Code, and points at this." + if (up == false) " You’re offline, so it won’t work yet." else "") { code = false } }
    Page("Your Quest", back, { Btn("Send by Text", { ctx.launch(Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:")).putExtra("sms_body", message(q, link))) }); Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Btn("QR Code", { code = true }, Modifier.weight(1f), Kind.DARK); Btn("Link", { ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, message(q, link)), "Share Invite")) }, Modifier.weight(1f), Kind.DARK) } }) {
        Column { Head(q.invite.name, 44, c.accent); Soft("Explore, open until ${date(q.invite.deadline)}") }
        Btn("Send to a Team", { bring = true }, kind = Kind.LINE, small = true); if (asked.isNotEmpty()) Soft("Sent to $asked. They see it when they open spotQuest.", size = 15)
        Head("Answers"); if (q.entries.isEmpty()) Card(gap = 4.dp) { Body("None yet"); Soft("They show up here while this screen is open.") }
        for (e in q.entries.sortedByDescending { it.at }) Card(gap = 2.dp) { Head(e.name); Soft(if (e.found) "Found it, ${date(e.at * 1000)}" else if (e.yes) "Accepted" else if (e.why.isEmpty()) "Quit" else "Quit: ${e.why}") }
        Card { Line(Glyph.LOCK, "You never see where they are", "Only that they accepted, found it, or quit"); Line(Glyph.PIN, "Your Spot: ${q.spot}", "They see its name only if you tell them") }
        Btn(if (sure) "Confirm Remove" else "Remove from My List", { if (sure) { mine.drop(q.id); back() } else sure = true }, kind = Kind.LINE, small = true); if (sure) Soft("Friends who already have it can still finish.", size = 15)
    }
}

/** A code at full brightness on white, as wide as the phone allows. */
@Composable fun CodePage(title: String, link: String, name: String, how: String, back: () -> Unit) { val ctx = LocalContext.current; val qr = remember(link) { Qr.of(link) }; androidx.activity.compose.BackHandler(onBack = back)
    DisposableEffect(Unit) { val w = (ctx as? android.app.Activity)?.window; val was = w?.attributes?.screenBrightness ?: -1f; fun set(b: Float) { w?.let { it.attributes = it.attributes.apply { screenBrightness = b } } }; set(1f); w?.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON); onDispose { set(was) } }
    Page(title, back, { Btn("Copy Link Instead", { ctx.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("spotQuest invite", link)); android.widget.Toast.makeText(ctx, "Copied", android.widget.Toast.LENGTH_SHORT).show() }, kind = Kind.LINE) }) { Head(name, 34, c.accent); QrCode(qr); Body(how) } }
@Composable fun QrCode(q: Qr) = Canvas(Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(12.dp)).background(Color.White).padding(14.dp).semantics { contentDescription = "QR code" }) {
    // Whole pixels, so no square is wider than its neighbor.
    val u = kotlin.math.floor(size.width / q.size).coerceAtLeast(1f); val o = (size.width - u * q.size) / 2; for (y in 0 until q.size) { var x = 0; while (x < q.size) { if (!q[x, y]) { x++; continue }; val from = x; while (x < q.size && q[x, y]) x++; drawRect(Color.Black, Offset(o + from * u, o + y * u), Size((x - from) * u, u)) } } }

/** Sends anything still waiting, each time the app opens or something changes. */
@Composable fun Replies(got: GotStore, me: MeStore) { val all by got.all.collectAsState()
    for (g in all) if (g.entry != null && !g.delivered && g.invite.type == QuestType.EXPLORE) key(g.id, g.entry) { LaunchedEffect(Unit) { while (true) { val e = g.entry!!; val ok = withContext(Dispatchers.IO) { try { val k = me.identity(); k != null && Mail.send(g.id, Quests.entry(k, g.id, g.invite.room, e, e.at)) } catch (x: Exception) { false } }; if (ok) { got.update(g.id) { if (it.entry == e) it.copy(delivered = true) else it }; break }; delay(60_000) } } } }
