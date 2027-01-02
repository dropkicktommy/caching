package caching.race

import caching.core.*
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.security.SecureRandom
import java.util.Base64

@Serializable enum class CrewType { JOIN, LEFT, GO, GOING, FOUND, STOPPED, PASS, RACE }
/** What teammates tell each other. None of it says where anybody is. [link] carries a friend's quest or a race code. */
@Serializable data class CrewNote(val type: CrewType, val name: String = "", val quest: String = "", val title: String = "", val link: String = "", val from: String = "", val sentAt: Long = 0) { override fun toString() = "CrewNote($type)" }

/** A team that outlasts one quest. Holding [key] is what lets a phone read and write in it. Teams that aren't [kept] go away by themselves. */
@Serializable data class Crew(val id: String, val name: String, val key: String, val kept: Boolean = true, val since: Long = 0, val usedAt: Long = 0, val notes: List<CrewNote> = emptyList(), val mine: List<String> = emptyList()) { override fun toString() = "Crew($id)" }
data class Mate(val key: String, val name: String)
/** A quest somebody sent to the team, with the newest answer from each teammate. */
data class CrewQuest(val id: String, val title: String, val link: String, val by: String, val sentAt: Long, val answers: Map<String, CrewType>)
/** What a team link opens. [quest] is a built-in quest to go on right away. */
data class CrewLink(val crew: Crew, val by: String, val quest: String, val title: String)

object Crews {
    private const val KIND = 4912; private const val WEEK = 7 * 86_400L; const val MAX_MATES = 30; private const val MAX_NOTES = 300
    private val json = Json { ignoreUnknownKeys = true }; private val random = SecureRandom(); private val e = Base64.getUrlEncoder().withoutPadding(); private val d = Base64.getUrlDecoder()
    @Serializable private data class Body(val k: String, val n: String, val b: String, val q: String = "", val t: String = "")
    private val Id = Regex("[a-z0-9-]{1,40}")

    fun create(name: String, kept: Boolean, now: Long) = Crew(Quests.newId(), name.trim(), ByteArray(32).also(random::nextBytes).hex(), kept, now / 1000, now)
    fun link(me: Identity, c: Crew, by: String, now: Long, quest: String = "", title: String = "") = Links.create(me, MessageType.CREW, c.id, null, json.encodeToString(Body.serializer(), Body(c.key, c.name, by, quest, title)), now / 1000)
    /** Team links last a week, so an old text doesn't let someone in later. */
    fun open(m: LinkMessage, now: Long): CrewLink? = try { val b = json.decodeFromString(Body.serializer(), m.signed.content)
        CrewLink(Crew(m.raceId, b.n, b.k, true, m.signed.createdAt, now), b.b, b.q, b.t).takeIf { m.type == MessageType.CREW && b.n.isNotBlank() && b.n.length <= 30 && b.b.isNotBlank() && b.b.length <= 24 && b.t.length <= 60 && (b.q.isEmpty() || Id.matches(b.q)) && b.k.unhex().size == 32 && now / 1000 - m.signed.createdAt in -600..WEEK } } catch (x: Exception) { null }

    fun seal(me: Identity, c: Crew, n: CrewNote, nowSeconds: Long) = me.sign(KIND, listOf(listOf("t", c.id), listOf("expiration", "${nowSeconds + 4 * WEEK}")), e.encodeToString(RaceCipher(c.key.unhex()).seal(json.encodeToString(CrewNote.serializer(), n).toByteArray())), nowSeconds)
    fun read(s: SignedMessage, c: Crew, nowSeconds: Long): CrewNote? = if (s.kind != KIND || s.tag("t") != c.id || s.createdAt > nowSeconds + 600 || !s.isValid()) null else try {
        json.decodeFromString(CrewNote.serializer(), String(RaceCipher(c.key.unhex()).open(d.decode(s.content)))).copy(from = s.pubkey, sentAt = s.createdAt).takeIf { it.name.length <= 24 && it.title.length <= 60 && it.link.length <= 20_000 && (it.quest.isEmpty() || Id.matches(it.quest)) && (it.type != CrewType.JOIN || it.name.isNotBlank()) } } catch (x: Exception) { null }

    /** Keeps who's in, and the newest of everything else. */
    fun add(c: Crew, n: CrewNote): Crew { if (n in c.notes) return c; val (who, rest) = (c.notes + n).partition { it.type == CrewType.JOIN || it.type == CrewType.LEFT }
        return c.copy(notes = who.groupBy { it.from }.map { (_, l) -> l.maxBy { it.sentAt * 2 + if (it.type == CrewType.LEFT) 1 else 0 } } + rest.sortedBy { it.sentAt }.takeLast(MAX_NOTES)) }

    fun mates(c: Crew, blocked: Set<String> = emptySet()): List<Mate> = c.notes.filter { it.type == CrewType.JOIN && it.from !in blocked }.sortedBy { it.sentAt }.take(MAX_MATES).map { Mate(it.from, it.name) }
    /** Newest first. Only people in the team count, and finding a Spot is never undone. */
    fun quests(c: Crew, blocked: Set<String> = emptySet()): List<CrewQuest> { val who = mates(c, blocked).map { it.key }.toSet(); val l = c.notes.filter { it.from in who && it.quest.isNotEmpty() }
        return l.filter { it.type == CrewType.GO }.groupBy { it.quest }.map { (id, g) -> val last = g.maxBy { it.sentAt }; val said = l.filter { it.quest == id && it.type in setOf(CrewType.GOING, CrewType.FOUND, CrewType.STOPPED, CrewType.PASS) }.groupBy { it.from }.mapValues { (_, a) -> a.firstOrNull { it.type == CrewType.FOUND }?.type ?: a.maxBy { it.sentAt }.type }
            CrewQuest(id, last.title, last.link, last.from, last.sentAt, said) }.sortedByDescending { it.sentAt } }
    /** A race code is only good for a day, and only worth showing while the group may still be gathering. */
    fun race(c: Crew, me: String, nowSeconds: Long, blocked: Set<String> = emptySet()): CrewNote? { val who = mates(c, blocked).map { it.key }.toSet(); return c.notes.filter { it.type == CrewType.RACE && it.from in who && it.from != me && nowSeconds - it.sentAt < 3 * 3600 }.maxByOrNull { it.sentAt } }
    /** A one-time team is done three days after it was last used. */
    fun over(c: Crew, now: Long) = !c.kept && now - c.usedAt > 3 * 86_400_000L
}
