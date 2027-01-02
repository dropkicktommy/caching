package caching.race

import caching.core.*
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.security.SecureRandom
import java.util.Base64

@Serializable enum class QuestType { RACE, EXPLORE }

/** Everything a person may know before the start. It travels in the link, signed by the organizer. */
@Serializable data class Invite(
    val name: String, val by: String, val type: QuestType, val startAt: Long, val maxMs: Long,
    val team: Int = 1, val must: Int? = null, val prizes: List<Long> = emptyList(), val link: Boolean = false,
    val clue: String = "", val place: Place = Place.PUBLIC, val last: String = "", val hours: String = "Any hour",
    /** A decoy far too loose to hunt by. It only feeds "about 1,000 mi away". */
    val near: List<Double> = emptyList(),
    val details: Details = Details(), val look: String = "",
    /** Opens entries. For Explore it opens the Spot too, since there is no start to wait for. */
    val room: String, val sealed: String, val format: Int = FORMAT,
    /** Where to gather first, if the organizer picked a place. It's never the finish. */
    val meet: Meet? = null,
    /** Prizes that aren't money, first place first. */
    val words: List<String> = emptyList(), val rules: String = "", val travel: String = "", val waits: Boolean = false,
    /** Results show at once instead of after a racer has left the finish. */
    val quick: Boolean = false,
    /** Opens the sealed part, when the organizer chose the app's own timer over a start signal. */
    val timer: String = "",
) {
    val deadline get() = startAt + maxMs
    override fun toString() = "Invite($name)"
    companion object { const val FORMAT = 1 }
}

@Serializable data class Meet(val name: String, val address: String = "", val at: Long, val how: String = "", val lat: Double? = null, val lon: Double? = null)

/** The part that stays sealed: in a race until the start, and never shown to the racer. */
@Serializable data class Secret(val stop: Stop, val decoys: List<Decoy>, val visit: Visit, val message: String, val clue: String = "") { override fun toString() = "Secret(hidden)" }

/** What the organizer's phone keeps. [key] opens the sealed part. [prizeLink] never leaves this phone until someone wins. */
@Serializable data class MyQuest(val id: String, val invite: Invite, val secret: Secret, val key: String, val spot: String, val prizeLink: String = "", val createdAt: Long, val entries: List<Entry> = emptyList(), val invitedText: String = "") {
    override fun toString() = "MyQuest($id)"
    fun config(organizer: String) = Quests.config(id, organizer, invite, secret)
}

/** A racer's answer. The organizer keeps the newest from each person. */
@Serializable data class Entry(val racer: String = "", val name: String, val yes: Boolean, val team: String = "", val signed: String = "", val at: Long = 0, val found: Boolean = false, val why: String = "")

enum class Reply { NEW, ACCEPTED, REJECTED }
/** An invite on the racer's phone. */
@Serializable data class Got(val id: String, val organizer: String, val invite: Invite, val at: Long, val reply: Reply = Reply.NEW, val entry: Entry? = null, val answer: String = "", val delivered: Boolean = false, val roster: List<Entry> = emptyList(), val foundAt: Long = 0,
    /** The organizer's own signed link, so it can be passed to a team unchanged. */
    val link: String = "")

object Quests {
    private val json = Json { ignoreUnknownKeys = true }; private val random = SecureRandom()
    private val b64e = Base64.getUrlEncoder().withoutPadding(); private val b64d = Base64.getUrlDecoder()
    private fun key() = ByteArray(32).also(random::nextBytes)
    /** How loose the distance hint is: a decoy for 1,024 miles out, usually about 50 miles from the finish. */
    private const val HINT_REACH = 1024.0

    fun newId() = ByteArray(8).also(random::nextBytes).hex()

    fun config(id: String, organizer: String, i: Invite, s: Secret) = RaceConfig(id, i.name, organizer, i.startAt, i.maxMs, listOf(s.stop), i.team, i.must, i.prizes, decoys = s.decoys)

    /** Plain words for anything that would stop this quest from being sent, worst first. */
    fun problems(type: QuestType, name: String, spot: Spot?, startAt: Long, maxMs: Long, team: Int, must: Int?, prizes: List<Long>, prizeLink: String, now: Long): List<String> = buildList {
        if (name.isBlank()) add("Name the quest")
        if (spot == null) { add("Choose a Spot"); return@buildList }
        if (!spot.usableAt(now)) add("Visit this Spot again first")
        if (type == QuestType.EXPLORE) return@buildList
        if (startAt <= now) add("Choose a start in the future") else if (!spot.usableAt(startAt)) add("Your visit to this Spot expires before the start")
        addAll(RaceConfig("0", name.ifBlank { "x" }, "o", startAt, maxMs, listOf(spot.stop), team, must, prizes).problems())
        if (prizeLink.isNotBlank() && !goodLink(prizeLink)) add("The prize link has to start with https://")
    }
    fun goodLink(u: String): Boolean = try { val x = java.net.URI(u.trim()); x.scheme == "https" && !x.host.isNullOrBlank() && '.' in x.host && x.userInfo == null } catch (e: Exception) { false }

    fun create(type: QuestType, name: String, by: String, spot: Spot, message: String, now: Long, startAt: Long = now, maxMs: Long = Visits.expiresAt(spot.visit.at) - now, team: Int = 1, must: Int? = null, prizes: List<Long> = emptyList(), prizeLink: String = "", clue: String = "", look: String = "",
        waits: Boolean = false, timer: Boolean = false, meet: Meet? = null, words: List<String> = emptyList(), rules: String = "", travel: String = "", quick: Boolean = false): MyQuest {
        val decoys = Decoys.plan(spot.stop); val secret = Secret(spot.stop, decoys, spot.visit, message.trim(), if (waits) clue.trim() else ""); val room = key(); val lock = if (type == QuestType.EXPLORE) room else key(); val hint = decoys.first { it.reach == HINT_REACH }
        return MyQuest(newId(), Invite(name.trim(), by.trim(), type, startAt, maxMs, team, must, prizes, prizeLink.isNotBlank(), if (waits) "" else clue.trim(), spot.place, spot.lastStretch, spot.safeHours,
            if (type == QuestType.RACE) listOf(round2(hint.lat), round2(hint.lon)) else emptyList(), spot.details, look.trim(), room.hex(), b64e.encodeToString(RaceCipher(lock).seal(pack(secret).toByteArray())), meet = meet, words = words.map { it.trim() }, rules = rules.trim(), travel = travel, waits = waits && clue.isNotBlank(), quick = quick, timer = if (timer && type == QuestType.RACE) lock.hex() else ""), secret, lock.hex(), spot.name, prizeLink.trim(), now)
    }
    private fun round2(d: Double) = Math.round(d * 100) / 100.0

    /** Short enough for a text: the visit and decoys shrink to about a meter of precision. */
    @Serializable private data class Packed(val s: String, val v: String, val a: Float, val d: String, val m: String = "", val c: String = "")
    private fun pack(s: Secret) = json.encodeToString(Packed.serializer(), Packed(Trails.pack(listOf(Fix(0, s.stop.lat, s.stop.lon, 0f))), Trails.pack(s.visit.fixes), s.visit.fixes.maxOf { it.accuracy }, Trails.pack(s.decoys.map { Fix(0, it.lat, it.lon, 0f) }), s.message, s.clue))
    /** Null if the key is wrong or the seal was broken. */
    fun open(i: Invite, key: String): Secret? = try {
        val p = json.decodeFromString(Packed.serializer(), String(RaceCipher(key.unhex()).open(b64d.decode(i.sealed)))); val stop = Trails.unpack(p.s).single(); val d = Trails.unpack(p.d)
        Secret(Stop(stop.lat, stop.lon), d.mapIndexed { n, f -> Decoy(f.lat, f.lon, Decoys.TRUE_MILES * Math.scalb(1.0, d.size - n)) }, Visit(Trails.unpack(p.v).map { it.copy(accuracy = p.a) }), p.m, p.c)
    } catch (e: Exception) { null }

    fun link(me: Identity, q: MyQuest, nowSeconds: Long) = Links.create(me, MessageType.RACE_INVITE, q.id, null, json.encodeToString(Invite.serializer(), q.invite), nowSeconds)
    private const val CODE_KIND = 4905
    /** A whole invite makes a code too dense for most cameras, so the code holds only a key and the invite waits on the relays, sealed. */
    fun code(me: Identity, q: MyQuest, nowSeconds: Long) = Links.create(me, MessageType.INVITE_CODE, q.id, null, q.invite.room, nowSeconds)
    fun parked(me: Identity, q: MyQuest, nowSeconds: Long) = me.sign(CODE_KIND, listOf(listOf("t", q.id)), b64e.encodeToString(RaceCipher(q.invite.room.unhex()).seal(link(me, q, q.createdAt / 1000).toByteArray())), nowSeconds)
    /** The full invite link, if this is the message the code points at and the same person signed both. */
    fun unpark(s: SignedMessage, code: LinkMessage): String? = if (s.kind != CODE_KIND || s.tag("t") != code.raceId || s.pubkey != code.signed.pubkey || !s.isValid()) null else try { String(RaceCipher(code.signed.content.unhex()).open(b64d.decode(s.content))) } catch (e: Exception) { null }
    /** Checks an invite as strictly as if it came from someone hostile. */
    fun invite(m: LinkMessage): Invite? = try { json.decodeFromString(Invite.serializer(), m.signed.content).takeIf {
        m.type == MessageType.RACE_INVITE && it.format <= Invite.FORMAT && it.name.isNotBlank() && it.name.length <= 60 && it.by.length <= 24 && it.clue.length <= 300 && it.last.length <= 60 && it.look.length <= 120 && it.details.access.length <= 120 && it.details.hazard.length <= 120 && it.details.stretch.length <= 60 && it.hours.length <= 60 && it.team in 1..50 && it.maxMs > 0 && it.prizes.size <= 3 && it.prizes.all { p -> p > 0 } && it.room.unhex().size == 32 && it.words.size <= 3 && it.words.all { w -> w.length <= 60 } && it.rules.length <= 400 && it.travel.length <= 20 && (it.timer.isEmpty() || it.timer.unhex().size == 32) &&
        (it.meet == null || it.meet.name.length in 1..60 && it.meet.address.length <= 120 && it.meet.how.length <= 200 && (it.meet.lat == null) == (it.meet.lon == null) && (it.meet.lat ?: 0.0) in -90.0..90.0 && (it.meet.lon ?: 0.0) in -180.0..180.0) } } catch (e: Exception) { null }

    /** Entries cross public relays, so only people holding the invite can read them. */
    private fun sealEntry(room: String, e: Entry) = b64e.encodeToString(RaceCipher(room.unhex()).seal(json.encodeToString(Entry.serializer(), e).toByteArray()))
    private const val ENTRY_KIND = 4904
    fun entry(me: Identity, id: String, room: String, e: Entry, nowSeconds: Long) = me.sign(ENTRY_KIND, listOf(listOf("t", id)), sealEntry(room, e), nowSeconds)
    fun entryLink(me: Identity, id: String, organizer: String, room: String, e: Entry, nowSeconds: Long) = Links.create(me, MessageType.ENTRY, id, organizer, sealEntry(room, e), nowSeconds)
    /** The signature says who sent it, whatever the entry itself claims. */
    fun readEntry(s: SignedMessage, room: String): Entry? = if (s.kind != ENTRY_KIND || !s.isValid()) null else try {
        json.decodeFromString(Entry.serializer(), String(RaceCipher(room.unhex()).open(b64d.decode(s.content)))).copy(racer = s.pubkey, at = s.createdAt).takeIf { it.name.isNotBlank() && it.name.length <= 24 && it.team.length <= 30 && it.why.length <= 60 } } catch (e: Exception) { null }
    fun merge(old: List<Entry>, e: Entry) = if (old.any { it.racer == e.racer && it.at >= e.at }) old else old.filter { it.racer != e.racer } + e

    /** The same rules on every phone: earlier entries get the last open places. Racers without a team name race solo. */
    fun teams(i: Invite, organizer: String, entries: List<Entry>): List<Team> {
        val r = Rosters(RaceConfig("0", i.name, organizer, i.startAt, i.maxMs, listOf(Stop(0.0, 0.0)), i.team, i.must))
        for (e in entries.filter { it.yes }.sortedWith(compareBy({ it.at }, { it.racer }))) { val m = Member(e.racer, e.name, ""); val t = e.team.trim()
            if (t.isEmpty() || i.team == 1) r.create("solo:" + e.racer, e.name, m) else { val k = t.lowercase(); if (r.create(k, t, m) == JoinResult.ALREADY_ENTERED) r.join(k, m) } }
        return r.all()
    }
}
