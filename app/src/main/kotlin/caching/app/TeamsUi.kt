package caching.app

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import caching.core.*
import caching.race.*
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import java.io.File

/** This person's teams. While the app is open it listens for all of them over one set of connections. */
class CrewStore(file: File, private val me: MeStore) : ListStore<Crew>(file, Crew.serializer(), { it.id }) {
    private var pool: RelayPool? = null; private var wanted = false; private val json = Json { ignoreUnknownKeys = true }
    init { val now = System.currentTimeMillis(); all.value.filter { Crews.over(it, now) }.forEach { drop(it.id) } }
    private fun hear(m: SignedMessage) { val c = all.value.firstOrNull { it.id == m.tag("t") } ?: return; if (m.pubkey in me.me.value.blocked) return; Crews.read(m, c, System.currentTimeMillis() / 1000)?.let { n -> if (n !in c.notes) update(c.id) { Crews.add(it, n) } } }
    @Synchronized fun open() { wanted = true; pool?.stop(); pool = null; val l = all.value; if (l.isEmpty()) return; val s = System.currentTimeMillis() / 1000; pool = RelayPool(Mail.urls, Mail.http, l.map { it.id }, s - 7 * 86_400) { hear(it) }.also { p -> p.start(); for (c in l) c.mine.forEach { j -> val m = SignedMessage.fromJson(json.parseToJsonElement(j).jsonObject); if (s - m.createdAt < 2 * 86_400) p.publish(m) } } }
    @Synchronized fun close() { wanted = false; pool?.stop(); pool = null }
    /** Counts on this phone at once. It goes out now if it can, or the next time the app is open with a signal. */
    fun post(id: String, n: CrewNote) { val k = me.identity() ?: return; val c = all.value.firstOrNull { it.id == id } ?: return
        val s = maxOf(System.currentTimeMillis() / 1000, (c.notes.filter { it.from == k.pubkey }.maxOfOrNull { it.sentAt } ?: 0) + 1); val m = Crews.seal(k, c, n, s); val own = Crews.read(m, c, s) ?: return // a second apart, so the order is never in doubt
        update(id) { Crews.add(it, own).copy(mine = (it.mine + m.toJson().toString()).takeLast(12), usedAt = System.currentTimeMillis()) }; pool?.publish(m) }
    private fun enter(c: Crew) { if (all.value.none { it.id == c.id }) put(c); if (wanted) open(); post(c.id, CrewNote(CrewType.JOIN, me.me.value.nickname)) }
    fun create(name: String, kept: Boolean): Crew = Crews.create(name, kept, System.currentTimeMillis()).also { enter(it) }
    fun join(l: CrewLink) = enter(l.crew)
    fun leave(id: String) { post(id, CrewNote(CrewType.LEFT)); drop(id) }
    /** Sends a quest to the team, unless somebody already has, and says this person is going. */
    fun go(id: String, quest: String, title: String, link: String) { val c = all.value.firstOrNull { it.id == id } ?: return; if (Crews.quests(c).none { it.id == quest }) post(id, CrewNote(CrewType.GO, quest = quest, title = title.take(60), link = link)) }
    fun say(id: String, quest: String, t: CrewType) = post(id, CrewNote(t, quest = quest))
}
val LocalCrews = staticCompositionLocalOf<CrewStore?> { null }
private fun people(l: List<Mate>, me: String) = l.map { if (it.key == me) "You" else it.name }.sortedByDescending { it == "You" }.joinToString(", ")

/** Storyboard 1.5, shared by every kind of quest: the last team in one tap, a recent one, or a new one. */
@Composable fun TeamPicker(store: MeStore, back: () -> Unit, verb: String = "Go with Them", solo: Boolean = true, pick: (Crew) -> Unit) { val crews = LocalCrews.current ?: return back(); val me = LocalMe.current; val all by crews.all.collectAsState(); val old = all.filter { it.kept }.sortedByDescending { it.usedAt }
    var name by rememberSaveable { mutableStateOf("") }; var keep by rememberSaveable { mutableStateOf(true) }; var naming by rememberSaveable { mutableStateOf(false) }; val make = { pick(crews.create(name, keep)) }
    Box { Page("Team", back, { if (solo) Btn("Go Solo", back, kind = Kind.DARK) }) {
        old.firstOrNull()?.let { t -> Head("Last Team"); Card(gap = 10.dp) { Column { Head(t.name, 28, c.accent); Soft(people(Crews.mates(t, me.blocked), me.pubkey)) }; Btn(verb, { pick(t) }) } }
        if (old.size > 1) { Head("Recent Teams"); for (t in old.drop(1).take(6)) Card { Row(verticalAlignment = Alignment.CenterVertically) { Column(Modifier.weight(1f)) { Head(t.name, 26); Soft(people(Crews.mates(t, me.blocked), me.pubkey), size = 15) }; Btn("Choose", { pick(t) }, Modifier.semantics { contentDescription = "Choose ${t.name}" }, Kind.LINE, small = true) } } }
        Card(gap = 12.dp) { Head("New Team", 26, c.accent); Field("Team name", name, { name = it }, "Midnight Oil", 30); Switch("Keep This Team", if (keep) "It stays here for next time" else "Just this once. It’s gone in three days.", keep) { keep = it }; Btn("Create Team", { if (me.hasProfile) make() else naming = true }, kind = if (old.isEmpty()) Kind.GOLD else Kind.LINE, enabled = name.isNotBlank()) }
        Passengers() }
        if (naming) NameSheet("Your team sees this.", store, { naming = false }) { naming = false; make() } } }
@Composable private fun Passengers() = Line(Glyph.PERSON, "Anyone can ride along", "Kids, iPhone friends, anyone with you. They don’t need the app, and they don’t get a point.")

fun teamText(c: Crew, title: String, link: String) = (if (title.isEmpty()) "Join ${c.name} on spotQuest." else "New Spot just dropped. Ready for a Quest?\n“$title” with ${c.name}. No clock, go when you like.") + "\nIn spotQuest, copy this whole message and tap Paste Invite.\n$link"

/** Who's in, and how they're doing with [quest]. Never where they are. */
@Composable fun TeamPage(crew: Crew, store: MeStore, back: () -> Unit, quest: String = "", title: String = "", sent: Boolean = true, left: (() -> Unit)? = null) { val crews = LocalCrews.current ?: return back(); val me = LocalMe.current; val ctx = LocalContext.current; val mates = Crews.mates(crew, me.blocked); val answers = Crews.quests(crew, me.blocked).firstOrNull { it.id == quest }?.answers.orEmpty()
    val key = remember { try { store.identity() } catch (e: Exception) { null } }; val inApp = BuiltIns.all(ctx).any { it.id == quest }; val link = remember(crew.id, quest) { key?.let { Crews.link(it, crew, me.nickname, System.currentTimeMillis(), if (inApp) quest else "", if (inApp) title else "") } }; var code by rememberSaveable { mutableStateOf(false) }; var sure by rememberSaveable { mutableStateOf("") }
    if (code && link != null) return CodePage("Team Code", link, crew.name, "Your friend opens spotQuest, taps Scan a Code, and points at this. It works for a week.") { code = false }
    val text = link?.let { teamText(crew, title, it) }.orEmpty()
    Page("Team", back, { if (link != null) { Btn(if (mates.size < 2) "Invite by Text" else "Text the Team", { ctx.launch(Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:")).putExtra("sms_body", text)) }); Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Btn("QR Code", { code = true }, Modifier.weight(1f), Kind.DARK); Btn("Link", { ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text), "Share Invite")) }, Modifier.weight(1f), Kind.DARK) } } }) {
        Column { Head(crew.name, 44, c.accent); Soft(if (quest.isEmpty()) (if (crew.kept) "Your team" else "Just this once") else if (sent) "On $title" else "Gets $title when you accept") }
        Card(gap = 12.dp) { Head("Who’s In"); for (m in mates) Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) { Body(m.name + if (m.key == me.pubkey) " (you)" else "", Modifier.weight(1f))
                if (quest.isNotEmpty() && sent) Soft(when (answers[m.key]) { CrewType.FOUND -> "Found it"; CrewType.GOING -> "Going"; CrewType.STOPPED -> "Stopped"; CrewType.PASS -> "Not this time"; else -> "No answer yet" }) else if (left != null && m.key != me.pubkey) Btn(if (sure == m.key) "Confirm" else "Block", { if (sure == m.key) store.update { it.copy(blocked = it.blocked + m.key) } else sure = m.key }, Modifier.semantics { contentDescription = "Block ${m.name}" }, Kind.LINE, small = true) }
            if (mates.size < 2) Soft("Nobody else yet. Anyone you send the link to can join for a week.") }
        if (quest.isNotEmpty()) Card(gap = 14.dp) { if (sent && mates.size > 1) Line(Glyph.CHECK, "It’s on their phones too", "Teammates see it the next time they open spotQuest. A text gets them there faster."); Line(Glyph.FLAG, "Everyone earns their own point", "You don’t have to finish together") }
        Card(gap = 14.dp) { Line(Glyph.LOCK, "What the team sees", "Your nickname, which quests you take together, and whether you found the Spot. Never where you are."); Passengers() }
        if (left != null) { Btn(if (sure == "leave") "Confirm Leave" else "Leave Team", { if (sure == "leave") { crews.leave(crew.id); left() } else sure = "leave" }, kind = Kind.LINE, small = true); if (sure == "leave") Soft("They see that you left. Points you’ve earned stay yours.", size = 15) } } }

/** The team button on any quest: the picker first, then who's in. */
@Composable fun TeamSlot(crew: Crew?, store: MeStore, quest: String, title: String, sent: Boolean, back: () -> Unit, pick: (Crew) -> Unit) = if (crew == null) TeamPicker(store, back, pick = pick) else TeamPage(crew, store, back, quest, title, sent)
@Composable fun TeamRow(crew: Crew?, open: () -> Unit) { val me = LocalMe.current; Open("Go as a Team", if (crew == null) "Pick your last team or make one" else "${crew.name}: ${people(Crews.mates(crew, me.blocked), me.pubkey)}", Glyph.PERSON, onClick = open) }

/** Storyboard 1.4, for a team link. A name in it is only what someone typed. */
@Composable fun JoinTeam(l: CrewLink, from: String, store: MeStore, back: () -> Unit, done: () -> Unit) { val crews = LocalCrews.current ?: return back(); val me = LocalMe.current; val ctx = LocalContext.current; var naming by rememberSaveable { mutableStateOf(false) }; val join = { crews.join(l); done() }; val b = BuiltIns.all(ctx).firstOrNull { it.id == l.quest }
    Box { Page("Team Invite", back, { Btn("Join Team", { if (me.hasProfile) join() else naming = true }); Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Btn("Not Now", back, Modifier.weight(1f), Kind.LINE); Btn("Block", { store.update { it.copy(blocked = it.blocked + from) }; back() }, Modifier.weight(1f), Kind.DARK) } }) {
        Column { Head(l.crew.name, 44, c.accent); Soft("From “${l.by}”. That name is only what they typed.") }; if (b != null) Card(gap = 4.dp) { Head(b.name); Soft("A built-in quest, ready to go once you’re in. You’ll see the details first.") }
        Card(gap = 14.dp) { Line(Glyph.WARN, "Check who sent it", "Look at the phone number or person you got it from. If you don’t know them, don’t join.", c.alert); Line(Glyph.LOCK, "What the team sees", "Your nickname, which quests you take together, and whether you found the Spot. Never where you are."); Line(Glyph.CHECK, "Leave any time", "Profile, then Teams") } }
        if (naming) NameSheet("Your team sees this.", store, { naming = false }) { naming = false; join() } } }

@Composable fun TeamsPage(store: MeStore, back: () -> Unit) { val crews = LocalCrews.current ?: return back(); val me = LocalMe.current; val all by crews.all.collectAsState(); var open by rememberSaveable { mutableStateOf("") }; val close = { open = "" }; if (open.isNotEmpty()) androidx.activity.compose.BackHandler(onBack = close)
    if (open == "new") return TeamPicker(store, close, "View", solo = false) { open = it.id }; all.firstOrNull { it.id == open }?.let { return TeamPage(it, store, close, left = close) }
    Page("Teams", back, { Btn("New Team", { open = "new" }) }) { if (all.isEmpty()) { Head("No Teams Yet", 34, c.accent); Body("Make one here, or tap Go as a Team on any quest.") }; for (t in all.sortedByDescending { it.usedAt }) Open(t.name, people(Crews.mates(t, me.blocked), me.pubkey) + if (t.kept) "" else ". Just this once.") { open = t.id } } }

/** A quest or race waiting for this person from one of their teams. */
class FromTeam(val crew: Crew, val id: String, val title: String, val by: String, val link: String, val race: Boolean)
fun fromTeams(ctx: Context, crews: List<Crew>, me: Me, outings: List<Outing>, got: List<Got>, now: Long): List<FromTeam> = crews.flatMap { c -> val who = Crews.mates(c, me.blocked).associate { it.key to it.name }; val s = now / 1000
    listOfNotNull(Crews.race(c, me.pubkey, s, me.blocked)?.let { FromTeam(c, "", "Race Now", who[it.from].orEmpty(), it.link, true) }) + Crews.quests(c, me.blocked).filter { q -> q.by != me.pubkey && me.pubkey !in q.answers && s - q.sentAt < 7 * 86_400 && outings.none { it.id == q.id } && got.none { it.id == q.id } }.mapNotNull { q ->
        val name = if (q.link.isEmpty()) BuiltIns.all(ctx).firstOrNull { it.id == q.id }?.name else q.title; name?.let { FromTeam(c, q.id, it, who[q.by].orEmpty(), q.link, false) } } }.distinctBy { it.id + it.race }
