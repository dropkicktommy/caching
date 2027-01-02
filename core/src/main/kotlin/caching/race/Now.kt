package caching.race

import caching.core.*
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.security.SecureRandom
import java.time.ZoneId
import java.util.Base64

/** The code on the host's screen. Holding it is what lets a phone read and write in the room. */
@Serializable data class Room(val id: String, val host: String, val name: String, val key: String) { override fun toString() = "Room($id)" }

@Serializable enum class NowType { JOIN, START, FINISH, OUT }
@Serializable data class NowNote(val type: NowType, val name: String = "", val found: List<String> = emptyList(), val pick: String = "", val decoys: List<Decoy> = emptyList(), val startAt: Long = 0, val at: Long = 0, val from: String = "", val sentAt: Long = 0) { override fun toString() = "NowNote($type)" }

data class NowStart(val pick: String, val decoys: List<Decoy>, val at: Long)
data class NowRow(val key: String, val name: String, val place: Int?, val timeMs: Long?, val out: Boolean)

/** A quick race to a built-in Spot. There is no organizer: every phone works out the same answer from the same messages. */
object Now {
    private const val KIND = 4911
    const val COUNTDOWN_MS = 5 * 60_000L
    const val LIMIT_MS = 6 * 3_600_000L
    private val json = Json { ignoreUnknownKeys = true }; private val random = SecureRandom(); private val e = Base64.getUrlEncoder().withoutPadding(); private val d = Base64.getUrlDecoder()
    @Serializable private data class Body(val k: String, val n: String)

    fun room(me: Identity, name: String) = Room(Quests.newId(), me.pubkey, name, ByteArray(32).also(random::nextBytes).hex())
    fun link(me: Identity, r: Room, nowSeconds: Long) = Links.create(me, MessageType.QUICK_RACE, r.id, null, json.encodeToString(Body.serializer(), Body(r.key, r.name)), nowSeconds)
    /** Rooms last a day, so an old picture of a code opens nothing. */
    fun room(m: LinkMessage, now: Long): Room? = try { val b = json.decodeFromString(Body.serializer(), m.signed.content); Room(m.raceId, m.signed.pubkey, b.n, b.k).takeIf { m.type == MessageType.QUICK_RACE && b.n.isNotBlank() && b.n.length <= 24 && b.k.unhex().size == 32 && now / 1000 - m.signed.createdAt in -600..86_400 } } catch (x: Exception) { null }

    fun seal(me: Identity, r: Room, n: NowNote, nowSeconds: Long) = me.sign(KIND, listOf(listOf("t", r.id), listOf("expiration", "${nowSeconds + 2 * 86_400}")), e.encodeToString(RaceCipher(r.key.unhex()).seal(json.encodeToString(NowNote.serializer(), n).toByteArray())), nowSeconds)
    fun open(s: SignedMessage, r: Room): NowNote? = if (s.kind != KIND || s.tag("t") != r.id || !s.isValid()) null else try { json.decodeFromString(NowNote.serializer(), String(RaceCipher(r.key.unhex()).open(d.decode(s.content)))).copy(from = s.pubkey, sentAt = s.createdAt) } catch (x: Exception) { null }

    fun racers(r: Room, notes: List<NowNote>): Map<String, NowNote> { val cut = start(r, notes)?.at ?: Long.MAX_VALUE; return notes.filter { it.type == NowType.JOIN && it.name.isNotBlank() && it.name.length <= 24 && it.sentAt * 1000 <= cut }.groupBy { it.from }.mapValues { (_, l) -> l.maxBy { it.sentAt } } }
    /** Only the host starts it, and only the first start counts. */
    fun start(r: Room, notes: List<NowNote>) = notes.filter { it.type == NowType.START && it.from == r.host && it.decoys.size in 1..40 && it.pick.isNotEmpty() }.minWithOrNull(compareBy({ it.sentAt }, { it.startAt }))?.let { NowStart(it.pick, it.decoys, it.startAt) }

    fun standings(r: Room, notes: List<NowNote>): List<NowRow> { val s = start(r, notes) ?: return racers(r, notes).map { NowRow(it.key, it.value.name, null, null, false) }; val who = racers(r, notes)
        val done = notes.filter { it.type == NowType.FINISH && it.from in who && it.at >= s.at && it.at - s.at <= LIMIT_MS && it.at / 1000 <= it.sentAt + 300 }.groupBy { it.from }.mapValues { (_, l) -> l.minOf { it.at } - s.at }
        val out = notes.filter { it.type == NowType.OUT }.map { it.from }.toSet() - done.keys; val rows = mutableListOf<NowRow>(); val queue = ArrayDeque(done.entries.sortedWith(compareBy({ it.value }, { it.key })))
        while (queue.isNotEmpty()) { val lead = queue.first().value; val tied = mutableListOf<Map.Entry<String, Long>>(); while (queue.isNotEmpty() && queue.first().value - lead <= Rules.TIE_MS) tied += queue.removeFirst(); val place = rows.size + 1; tied.forEach { rows += NowRow(it.key, who.getValue(it.key).name, place, it.value, false) } }
        return rows + who.filter { it.key !in done && it.key !in out }.map { NowRow(it.key, it.value.name, null, null, false) } + who.filter { it.key in out }.map { NowRow(it.key, it.value.name, null, null, true) } }

    /** Built-in Spots that fit right now: near enough, open until well after the race, not remote, and new to everyone. */
    fun fits(all: List<BuiltIn>, here: Fix, miles: Double, found: Set<String>, rolling: Boolean, now: Long, zone: ZoneId, bus: Boolean = false) = all.filter { b -> val m = Finish.distance(here, b.stop) / Geo.MILE
        b.id !in found && b.remote.isEmpty() && m <= miles && m * Geo.MILE > b.radius * 3 && (!rolling || b.details.rolls) && (!bus || b.details.bus == Answer.YES) && Open.throughout(b.open, b.lat, b.lon, now, 2 * 3_600_000L, zone) }
    fun pick(l: List<BuiltIn>) = l[random.nextInt(l.size)]
}
