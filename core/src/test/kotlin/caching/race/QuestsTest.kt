package caching.race

import caching.core.*
import org.junit.Assert.*
import org.junit.Test

class QuestsTest {
    private val now = 1_798_800_000_000L
    private val spot = Spot("a", "Fire tower lot", Stop(39.123456, -84.512345), 5f, Visit(List(31) { Fix(now - 86_400_000 + it * 1000L, 39.123456, -84.512345, 5f) }), Place.REMOTE, "Walk", "0.4 mi walk", "Any hour")
    private val tess = Identity.create(); private val dana = Identity.create()
    private fun race() = Quests.create(QuestType.RACE, "Red-Eye Run", "Tess", spot, "You made it.", now, now + 3_600_000, 48 * 3_600_000L, 4, null, listOf(10000, 5000), "https://example.com/x", "Ten old friends")
    private fun received(q: MyQuest): Invite { val r = Links.read(Quests.link(tess, q, now / 1000)) as LinkResult.Ok; assertEquals(tess.pubkey, r.message.signed.pubkey); return Quests.invite(r.message)!! }

    @Test fun aRaceInviteTellsNothingUntilTheStart() { val q = race(); val i = received(q); val text = i.sealed + i.near + i.name + i.clue
        assertNull("the invite's own key must not open it", Quests.open(i, i.room)); assertFalse(Quests.link(tess, q, 1).contains("example.com")); assertFalse(text.contains("39.1234")); assertTrue(i.link)
        val d = Finish.distance(Fix(0, i.near[0], i.near[1], 0f), spot.stop) / Geo.MILE; assertTrue("$d", d < 140)
        val s = Quests.open(i, q.key)!!; assertEquals(spot.stop.lat, s.stop.lat, 2e-5); assertEquals("You made it.", s.message); assertEquals(q.secret.decoys.map { it.reach }, s.decoys.map { it.reach })
        assertNull(Visits.problem(Quests.config(q.id, tess.pubkey, i, s), s.visit)) }
    @Test fun hintsAreLooseOnAverage() { val off = List(400) { val n = race().invite.near; Finish.distance(Fix(0, n[0], n[1], 0f), spot.stop) / Geo.MILE }.sorted(); println("hint misses by ${off[200].toInt()} mi, closest tenth ${off[40].toInt()} mi"); assertTrue(off[200] > 30) }
    @Test fun anExploreInviteOpensAtOnce() { val q = Quests.create(QuestType.EXPLORE, "The Flat Rock", "Marcus", spot, "Look left.", now); val i = received(q); assertEquals("Look left.", Quests.open(i, i.room)!!.message); assertTrue(i.near.isEmpty()); assertEquals(Visits.expiresAt(spot.visit.at), i.deadline) }
    @Test fun linksFitInAText() { val n = Quests.link(tess, race(), 1).length; println("invite link: $n characters"); assertTrue("$n", n < 1700) }
    @Test fun entriesAreSealedAndSigned() { val q = race(); val e = Entry(name = "Dana", yes = true, team = "Midnight Oil"); val m = Quests.entry(dana, q.id, q.invite.room, e, 5); assertFalse(m.content.contains("Dana"))
        val got = Quests.readEntry(m, q.invite.room)!!; assertEquals(dana.pubkey, got.racer); assertEquals("Dana", got.name); assertNull(Quests.readEntry(m, race().invite.room)); assertNull(Quests.readEntry(m.copy(pubkey = tess.pubkey), q.invite.room))
        val l = Links.read(Quests.entryLink(dana, q.id, tess.pubkey, q.invite.room, e, 5)) as LinkResult.Ok; assertEquals("Midnight Oil", Quests.readEntry(l.message.signed, q.invite.room)!!.team) }
    @Test fun theNewestAnswerCounts() { val a = Entry("k", "Dana", true, at = 5); val b = Entry("k", "Dana", false, at = 6); assertEquals(listOf(b), Quests.merge(Quests.merge(emptyList(), a), b)); assertEquals(listOf(b), Quests.merge(Quests.merge(emptyList(), b), a)) }
    @Test fun teamsFillInOrderAndTheOrganizerCannotRace() { val i = race().invite; val l = (1..6).map { Entry("r$it", "N$it", true, if (it % 2 == 0) "Night owls" else "Night Owls", at = it.toLong()) } + Entry("solo", "Tom", true, at = 9) + Entry("org", "Tess", true, at = 1) + Entry("no", "Nope", false, at = 2)
        val t = Quests.teams(i, "org", l.shuffled()); assertEquals(2, t.size); assertEquals(listOf("r1", "r2", "r3", "r4"), t.first { it.members.size > 1 }.members.map { it.key }); assertEquals("Tom", t.first { it.members.size == 1 }.name) }
    @Test fun problemsAreCaughtBeforeSending() { fun p(name: String = "R", s: Spot? = spot, start: Long = now + 1, team: Int = 4, must: Int? = null, prizes: List<Long> = emptyList(), link: String = "") = Quests.problems(QuestType.RACE, name, s, start, 3_600_000, team, must, prizes, link, now)
        assertTrue(p().isEmpty()); assertEquals("Name the quest", p(name = " ").first()); assertEquals("Choose a Spot", p(s = null).first()); assertEquals("Choose a start in the future", p(start = now).first()); assertTrue(p(start = now + 200L * 86_400_000).first().contains("expires"))
        assertTrue(p(prizes = listOf(100, 500)).isNotEmpty()); assertTrue(p(must = 5).isNotEmpty()); for (bad in listOf("http://a.com", "javascript:alert(1)", "https://", "example.com", "https://good.com@evil.com/x")) assertTrue(bad, p(link = bad).isNotEmpty()); assertTrue(p(link = "https://example.com/trophy").isEmpty()) }
    @Test fun hostileInvitesAreRefused() { val q = race(); fun tryIt(i: Invite) = Quests.invite((Links.read(Quests.link(tess, q.copy(invite = i), 1)) as LinkResult.Ok).message)
        assertNotNull(tryIt(q.invite)); assertNull(tryIt(q.invite.copy(name = "x".repeat(500)))); assertNull(tryIt(q.invite.copy(team = 9999))); assertNull(tryIt(q.invite.copy(room = "zz"))); assertNull(tryIt(q.invite.copy(format = 99))); assertNull(tryIt(q.invite.copy(prizes = listOf(-5)))) }
    @Test fun builtInQuestsAreComplete() { val l = kotlinx.serialization.json.Json.decodeFromString(kotlinx.serialization.builtins.ListSerializer(BuiltIn.serializer()), java.io.File("../app/src/main/assets/builtin.json").readText()); assertEquals(l.size, l.map { it.id }.toSet().size)
        for (b in l) { assertTrue(b.id, b.story.size >= 2 && b.sources.isNotEmpty() && b.sources.all(Quests::goodLink) && b.radius in 50.0..400.0); assertTrue("${b.id} is near Cincinnati", Geo.meters(b.lat, b.lon, 39.1, -84.5) < 45 * Geo.MILE); assertFalse("the name gives ${b.id} away", b.place.split(" ").filter { it.length > 4 }.any { it in b.name }) }
        for ((i, a) in l.withIndex()) for (b in l.drop(i + 1)) assertTrue("${a.id} and ${b.id} overlap", Geo.meters(a.lat, a.lon, b.lat, b.lon) > a.radius + b.radius) }
    @Test fun courseFollowsTheRoadAndIgnoresJitter() { val c = Course(); var (la, lo) = 39.0 to -84.0; val r = java.util.Random(2)
        repeat(60) { c.add(Fix(it * 1000L, la + r.nextGaussian() * 2e-5, lo + r.nextGaussian() * 2e-5, 5f)) }; assertFalse(c.driving); assertNull(c.degrees)
        repeat(30) { val p = Geo.away(la, lo, 90.0, 25.0); la = p.first; lo = p.second; c.add(Fix((60 + it) * 1000L, la, lo, 5f)) }; assertTrue(c.driving); assertEquals(90.0, c.degrees!!, 5.0) }
    @Test fun spokenDirections() { assertEquals("Straight ahead", Spoken.turn(355.0)); assertEquals("Ahead and left", Spoken.turn(-40.0)); assertEquals("To your right", Spoken.turn(90.0)); assertEquals("Behind you", Spoken.turn(180.0)); assertEquals("north", Spoken.compass(350.0)); assertEquals("west", Spoken.compass(268.0)) }
}
