package caching.app

import android.app.*
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.CalendarContract
import android.text.format.DateFormat
import caching.core.*
import caching.race.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import java.io.File
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** One race with a start time, as this phone knows it. [mine] are its own signed messages, sent again whenever the app opens. */
@Serializable data class RaceLog(val id: String, val organizer: String, val invite: Invite, val since: Long, val entries: List<Entry> = emptyList(), val notes: List<TimedNote> = emptyList(), val directs: List<Direct> = emptyList(), val answers: Map<String, Boolean> = emptyMap(),
    val mine: List<String> = emptyList(), val run: Run = Run(), val told: Int = 0) { override fun toString() = "RaceLog($id)"
    val cancelled get() = Timed.cancelled(organizer, notes); val final get() = Timed.final(organizer, notes)
    fun entry(key: String) = entries.firstOrNull { it.racer == key && it.yes }
    fun said(key: String, t: TimedType) = notes.any { it.from == key && it.type == t }
    fun secret() = Timed.secret(invite, organizer, notes)
    /** Nothing left to wait for. */
    fun over(now: Long) = cancelled != null || final != null || now > invite.deadline + Rules.REPORT_WINDOW_MS }

/** Every race with a start time, run for the whole app so changing screens loses nothing. */
class TimedStore(file: File, private val me: MeStore, private val got: GotStore, private val made: MineStore) : ListStore<RaceLog>(file, RaceLog.serializer(), { it.id }) {
    private val json = Json { ignoreUnknownKeys = true }; private var pool: RelayPool? = null; private var wanted = false
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate); private var job: Job? = null; private var app: Context? = null; private val at = MutableStateFlow<String?>(null); /** The race being tracked now. */ val running: StateFlow<String?> = at
    fun log(id: String) = all.value.firstOrNull { it.id == id }
    private fun fresh(l: RaceLog) = System.currentTimeMillis() < l.invite.deadline + 14 * 86_400_000L
    private fun hear(m: SignedMessage) { val l = log(m.tag("t") ?: return) ?: return; if (m.pubkey in me.me.value.blocked) return; apply(l, m) }
    private fun apply(l: RaceLog, m: SignedMessage) { val now = System.currentTimeMillis() / 1000; if (m.createdAt > now + 600) return; val room = l.invite.room
        Quests.readEntry(m, room)?.let { e -> update(l.id) { it.copy(entries = Quests.merge(it.entries, e)) } } ?: Timed.read(m, l.id, room)?.let { n -> if (n !in l.notes) update(l.id) { if (n in it.notes || it.notes.size > 2000) it else it.copy(notes = it.notes + n) } } ?: if (m.tag("p") != null) me.identity()?.let { k -> Timed.direct(m, k)?.let { d -> if (d !in l.directs) update(l.id) { if (d in it.directs) it else it.copy(directs = it.directs + d) } } } else Unit }
    @Synchronized fun open() { wanted = true; pool?.stop(); pool = null; val l = all.value.filter(::fresh); if (l.isEmpty()) return; pool = RelayPool(Mail.urls, Mail.http, l.map { it.id }, l.minOf { it.since } - 60) { hear(it) }.also { p -> p.start(); for (x in l) x.mine.forEach { p.publish(SignedMessage.fromJson(json.parseToJsonElement(it).jsonObject)) } } }
    @Synchronized fun close() { wanted = false; if (at.value == null) { pool?.stop(); pool = null } }
    fun signal() = pool?.status()?.any { it.connected } == true
    private fun post(id: String, m: SignedMessage) { val l = log(id) ?: return; apply(l, m); update(id) { it.copy(mine = (it.mine + m.toJson().toString()).takeLast(20)) }; pool?.publish(m) }

    fun track(g: Got) { if (log(g.id) == null) { put(RaceLog(g.id, g.organizer, g.invite, g.at / 1000 - 30 * 86_400L)); if (wanted) open() } }
    fun track(q: MyQuest) { val k = me.identity() ?: return; if (log(q.id) == null) { put(RaceLog(q.id, k.pubkey, q.invite, q.createdAt / 1000)); if (wanted) open() } }
    private fun next(l: RaceLog, key: String) = maxOf(System.currentTimeMillis() / 1000, (l.entries.filter { it.racer == key }.maxOfOrNull { it.at } ?: 0) + 1)
    fun enter(id: String, team: String, yes: Boolean = true) { val k = me.identity() ?: return; val l = log(id) ?: return; post(id, Quests.entry(k, id, l.invite.room, Entry(name = me.me.value.nickname, yes = yes, team = team.trim()), next(l, k.pubkey))) }
    fun note(id: String, n: TimedNote) { val k = me.identity() ?: return; val l = log(id) ?: return; post(id, Timed.seal(k, id, l.invite.room, n, System.currentTimeMillis() / 1000)) }
    fun send(id: String, to: String, d: Direct) { val k = me.identity() ?: return; val m = Timed.direct(k, id, to, d, System.currentTimeMillis() / 1000); update(id) { it.copy(mine = (it.mine + m.toJson().toString()).takeLast(20)) }; pool?.publish(m) }
    fun answer(id: String, report: String, yes: Boolean) = update(id) { it.copy(answers = it.answers + (report to yes)) }
    /** The organizer's phone unlocks the finish. Everyone's app still waits for the start. */
    fun signalStart(id: String) { val q = made.all.value.firstOrNull { it.id == id } ?: return; val l = log(id) ?: return; if (q.invite.timer.isEmpty() && !l.said(l.organizer, TimedType.KEY) && l.cancelled == null) note(id, TimedNote(TimedType.KEY, q.key)) }

    /** Follows the phone from before the start until the result has gone out, whatever screen or app is in front. */
    fun start(ctx: Context, id: String) { if (at.value == id && job?.isActive == true) return; stop(); val c = ctx.applicationContext; app = c; val first = log(id) ?: return; at.value = id; RaceService.hold(c, "race", first.invite.name); var rec: RunRecorder? = null; var saved = 0L; if (pool == null) { open(); wanted = false }
        job = scope.launch { Gps.paced(c).collect { f -> val l = log(id) ?: return@collect stop(); val now = System.currentTimeMillis(); val k = me.me.value.pubkey; if (l.cancelled != null || l.said(k, TimedType.LEFT) || l.said(k, TimedType.OUT) || l.run.sent || now > l.invite.deadline && l.run.arrival == null) return@collect stop()
            val r = rec ?: l.secret()?.let { s -> RunRecorder(Quests.config(id, l.organizer, l.invite, s), l.run) }?.also { rec = it } ?: return@collect
            if (r.add(f)) { update(id) { it.copy(run = r.save(it.run)) }; got.update(id) { it.copy(foundAt = now) }; LocalHikeStop?.invoke(); Notices.show(c, "You Made It", "Open spotQuest to see your time.") } else if (now - saved > 30_000) { saved = now; update(id) { it.copy(run = r.save(it.run)) } }
            if (r.maySend(f, now, l.invite.quick)) { report(id, r); stop() } } } }
    private fun report(id: String, r: RunRecorder) { val l = log(id) ?: return; val k = me.identity() ?: return; if (l.run.sent) return; val rnd = java.security.SecureRandom(); update(id) { it.copy(run = it.run.copy(sent = true)) }; note(id, TimedNote(TimedType.FINISH, at = r.arrival!!.at)); send(id, l.organizer, Direct(r.report("r-" + k.pubkey.take(16), k.pubkey, rnd.nextDouble() to rnd.nextDouble()))) }
    fun stop() { job?.cancel(); job = null; if (at.value != null) { at.value = null; app?.let { RaceService.release(it, "race") }; if (!wanted) { val p = pool; pool = null; if (p != null) scope.launch(Dispatchers.IO) { delay(8000); p.stop() } } } }
    /** Results that were waiting when the race closed go out the next time the app opens. */
    fun late() { val now = System.currentTimeMillis(); for (l in all.value) if (l.run.arrival != null && !l.run.sent && now > l.invite.deadline && l.cancelled == null) l.secret()?.let { s -> report(l.id, RunRecorder(Quests.config(l.id, l.organizer, l.invite, s), l.run)) } }
    fun leave(id: String, reveal: Boolean) { note(id, TimedNote(if (reveal) TimedType.OUT else TimedType.LEFT, at = System.currentTimeMillis())); stop() }

    /** Anything that has come due: reminders for everyone, and the start signal from an organizer's phone. Returns when to look again. */
    fun due(ctx: Context, asleep: Boolean): Long? { val now = System.currentTimeMillis(); val k = me.me.value.pubkey; var next = Long.MAX_VALUE
        for (l in all.value) { val i = l.invite; if (l.cancelled != null || l.final != null) continue; val mine = l.organizer == k; val inIt = l.entry(k) != null; val q = if (mine) made.all.value.firstOrNull { it.id == l.id } else null
            if (q != null && i.timer.isEmpty() && !l.said(k, TimedType.KEY) && now < i.deadline) { val t = i.startAt - Timed.EARLY_MS; if (now >= t) { signalStart(l.id); if (asleep && pool == null) log(l.id)?.mine?.lastOrNull()?.let { j -> runBlocking { withTimeoutOrNull(25_000) { Mail.send(l.id, SignedMessage.fromJson(json.parseToJsonElement(j).jsonObject)) } } } } else next = minOf(next, t) }
            if (mine || inIt) for ((bit, lead, words) in listOf(Triple(1, 60L, "Starts at ${Times.hour(i.startAt)}."), Triple(2, 10L, if (mine) "Starts in about 10 minutes." else "Starts in about 10 minutes. Open spotQuest so it can track you."))) { val t = i.startAt - lead * 60_000; if (l.told and bit == 0 && now < i.startAt) { if (now >= t) { update(l.id) { it.copy(told = it.told or bit) }; if (asleep) Notices.show(ctx, i.name, words) } else next = minOf(next, t) } } }
        return next.takeIf { it < Long.MAX_VALUE } }
    companion object { /** Set by the app so the trip chart ends at the finish too. */ var LocalHikeStop: (() -> Unit)? = null }
}

/** Wakes the phone for a race even when the app is closed. Android may run it some minutes late, so nothing depends on the exact minute. */
class WakeReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) { val wait = goAsync(); Thread { try { set(ctx, Kept.of(ctx).timed.due(ctx, true)) } finally { wait.finish() } }.start() }
    companion object { fun set(ctx: Context, at: Long?) { val p = PendingIntent.getBroadcast(ctx, 1, Intent(ctx, WakeReceiver::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT); val m = ctx.getSystemService(AlarmManager::class.java); if (at == null) m.cancel(p) else m.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, p) } }
}
object Notices { fun show(ctx: Context, title: String, text: String) { val m = ctx.getSystemService(NotificationManager::class.java); m.createNotificationChannel(NotificationChannel("reminders", "Race reminders", NotificationManager.IMPORTANCE_HIGH)); val open = PendingIntent.getActivity(ctx, 0, Intent(ctx, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
    try { m.notify(title.hashCode(), Notification.Builder(ctx, "reminders").setSmallIcon(R.drawable.ic_launcher_monochrome).setContentTitle(title).setContentText(text).setStyle(Notification.BigTextStyle().bigText(text)).setContentIntent(open).setAutoCancel(true).build()) } catch (e: Exception) { } } }

object Times { private fun f(k: String, t: Long) = DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(Locale.getDefault(), k), Locale.getDefault()).format(Instant.ofEpochMilli(t).atZone(ZoneId.systemDefault()))
    private fun hm() = if (java.text.DateFormat.getTimeInstance(java.text.DateFormat.SHORT).format(java.util.Date(0)).any { it.isLetter() }) "hmma" else "Hmm"
    /** Fri, Jan 8, 9:00 PM, in this phone's own time zone. */ fun full(t: Long) = f("EEEMMMd", t) + ", " + hour(t); fun hour(t: Long) = f(hm(), t); fun day(t: Long) = f("EEEMMMd", t)
    fun span(ms: Long) = (ms / 3_600_000).let { h -> if (h < 1) "${ms / 60_000} min" else if (h % 24 == 0L && h > 48) "${h / 24} days" else "$h h" }
    fun left(ms: Long): String { val s = maxOf(0, ms) / 1000; val hms = "%d:%02d:%02d".format(s / 3600 % 24, s / 60 % 60, s % 60); return if (s >= 86_400) "${s / 86_400} ${if (s < 172_800) "day" else "days"} $hms" else hms } }

/** Opens the phone's own calendar with everything filled in. Nothing is saved until the person taps Save there, so the app needs no calendar access. */
fun calendarIntent(i: Invite): Intent { val e = Timed.calendar(i) { Times.full(it) }; return Intent(Intent.ACTION_INSERT).setData(CalendarContract.Events.CONTENT_URI).putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, e.begin).putExtra(CalendarContract.EXTRA_EVENT_END_TIME, e.end)
    .putExtra(CalendarContract.Events.TITLE, e.title).putExtra(CalendarContract.Events.DESCRIPTION, e.notes).putExtra(CalendarContract.Events.AVAILABILITY, CalendarContract.Events.AVAILABILITY_BUSY).apply { if (e.where.isNotEmpty()) putExtra(CalendarContract.Events.EVENT_LOCATION, e.where) } }
fun mapIntent(m: Meet) = Intent(Intent.ACTION_VIEW, Uri.parse(if (m.lat != null) "geo:${m.lat},${m.lon}?q=${m.lat},${m.lon}(${Uri.encode(m.name)})" else "geo:0,0?q=${Uri.encode(m.address.ifBlank { m.name })}"))
