package caching.race

import caching.core.*
import okhttp3.OkHttpClient
import org.junit.Assert.*
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.concurrent.CopyOnWriteArrayList

class NowTest {
    private val zone = ZoneId.of("America/New_York"); private fun t(d: Int, h: Int, m: Int = 0) = ZonedDateTime.of(2027, 1, d, h, m, 0, 0, zone).toInstant().toEpochMilli()
    private val all = kotlinx.serialization.json.Json.decodeFromString(kotlinx.serialization.builtins.ListSerializer(BuiltIn.serializer()), java.io.File("../app/src/main/assets/builtin.json").readText())
    private val downtown = Fix(0, 39.125, -84.515, 5f)

    @Test fun daylightMatchesTheAlmanac() { // Cincinnati, Jan 2 2027: sunrise 7:57 AM, sunset 5:27 PM
        assertEquals(-.8, Open.sunHeight(39.1, -84.5, t(2, 7, 57)), .7); assertEquals(-.8, Open.sunHeight(39.1, -84.5, t(2, 17, 27)), .7); assertTrue(Open.at("day", 39.1, -84.5, t(2, 12), zone)); assertFalse(Open.at("day", 39.1, -84.5, t(2, 22), zone))
        assertTrue(Open.at("6,7@11-17", 39.1, -84.5, t(2, 12), zone)); assertFalse(Open.at("6,7@11-17", 39.1, -84.5, t(4, 12), zone)); assertFalse(Open.at("nonsense", 39.1, -84.5, t(2, 12), zone)) }
    @Test fun nightPicksOnlyPlacesOpenAtNight() { val noon = Now.fits(all, downtown, 5.0, emptySet(), false, t(2, 12), zone); val night = Now.fits(all, downtown, 5.0, emptySet(), false, t(2, 22), zone); println("fits within 5 mi of downtown: noon ${noon.size}, 10 PM ${night.size}")
        assertTrue(noon.size > night.size); assertTrue(night.isNotEmpty() && night.all { it.open == "any" }); assertTrue(Now.fits(all, downtown, 5.0, noon.map { it.id }.toSet(), false, t(2, 12), zone).isEmpty()); assertTrue(Now.fits(all, downtown, 50.0, emptySet(), true, t(2, 12), zone).all { it.details.rolls }) }

    private val host = Identity.create(); private val sam = Identity.create(); private val jo = Identity.create(); private val now = t(2, 22)
    private val room = Now.room(host, "Theo"); private val decoys = Decoys.plan(Stop(39.1, -84.5))
    private fun note(me: Identity, n: NowNote, at: Long = now / 1000) = Now.open(Now.seal(me, room, n, at), room)!!
    private fun game() = listOf(note(host, NowNote(NowType.JOIN, "Theo")), note(sam, NowNote(NowType.JOIN, "Sam")), note(jo, NowNote(NowType.JOIN, "Jo")), note(host, NowNote(NowType.START, pick = "x", decoys = decoys, startAt = now + 300_000)))

    @Test fun theCodeOpensOneRoomForOneDay() { val l = Links.read(Now.link(host, room, now / 1000)) as LinkResult.Ok; assertEquals(room, Now.room(l.message, now)); assertNull(Now.room(l.message, now + 2 * 86_400_000)); println("room code: ${Now.link(host, room, now / 1000).length} characters")
        val s = Now.seal(sam, room, NowNote(NowType.JOIN, "Sam"), 1); assertNull(Now.open(s, Now.room(host, "Theo"))); assertNull(Now.open(s.copy(pubkey = jo.pubkey), room)) }
    @Test fun everyPhoneAgreesWhateverTheOrder() { val start = now + 300_000; val l = game() + note(sam, NowNote(NowType.FINISH, at = start + 900_000), (start + 900_000) / 1000) + note(jo, NowNote(NowType.FINISH, at = start + 907_000), (start + 950_000) / 1000) + note(host, NowNote(NowType.OUT), (start + 1_000_000) / 1000)
        val want = Now.standings(room, l); repeat(50) { assertEquals(want.toSet(), Now.standings(room, (l + l).shuffled()).toSet()) }; assertEquals(listOf(1, 1, null), want.map { it.place }); assertTrue(want.last().out) }
    @Test fun nobodyCanStartOrWinByCheating() { val start = now + 300_000; val l = game(); val late = Identity.create()
        val bad = listOf(note(sam, NowNote(NowType.START, pick = "near-me", decoys = decoys, startAt = now), now / 1000 - 50), note(jo, NowNote(NowType.FINISH, at = start - 1)), note(sam, NowNote(NowType.FINISH, at = start + 3_600_000)), note(late, NowNote(NowType.JOIN, "Late"), start / 1000 + 5), note(late, NowNote(NowType.FINISH, at = start + 10), start / 1000 + 10))
        assertEquals("x", Now.start(room, l + bad)!!.pick); assertTrue(Now.standings(room, l + bad).all { it.place == null }); assertEquals(3, Now.standings(room, l + bad).size) }
    @Test fun threePhonesRaceOverBadRelays() { val relays = listOf(FaultyRelay(1, .2, .2, 300), FaultyRelay(2, .3, .1, 500)); val http = OkHttpClient()
        try { val people = listOf(host to "Theo", sam to "Sam", jo to "Jo"); val seen = people.map { CopyOnWriteArrayList<NowNote>() }; val pools = people.mapIndexed { i, _ -> RelayPool(relays.map { it.url }, http, room.id, now / 1000 - 60, 300, 20) { m -> Now.open(m, room)?.let { seen[i] += it } }.also { it.start() } }
            fun wait(what: String, ok: () -> Boolean) { val end = System.nanoTime() + 30_000_000_000; while (!ok()) { assertTrue(what, System.nanoTime() < end); Thread.sleep(50) } }
            people.forEachIndexed { i, (k, n) -> pools[i].publish(Now.seal(k, room, NowNote(NowType.JOIN, n), now / 1000)) }; wait("everyone in") { seen.all { Now.racers(room, it).size == 3 } }
            pools[0].publish(Now.seal(host, room, NowNote(NowType.START, pick = "x", decoys = decoys, startAt = now + 1000), now / 1000 + 1)); wait("started") { seen.all { Now.start(room, it) != null } }; relays[0].goOffline()
            pools[1].publish(Now.seal(sam, room, NowNote(NowType.FINISH, at = now + 61_000), now / 1000 + 61)); pools[2].publish(Now.seal(jo, room, NowNote(NowType.FINISH, at = now + 91_000), now / 1000 + 91)); pools[0].publish(Now.seal(host, room, NowNote(NowType.FINISH, at = now + 121_000), now / 1000 + 121))
            wait("same standings") { seen.all { l -> Now.standings(room, l).map { it.name to it.place } == listOf("Sam" to 1, "Jo" to 2, "Theo" to 3) } }; pools.forEach { it.stop() } } finally { relays.forEach { it.close() } } }
}
class DetailsTest {
    @Test fun notSureIsNeverANo() { val d = Details("0.4 mi on gravel", Ground.EVEN, Answer.YES, Answer.NO, free = Answer.NO, kids = Answer.YES); assertEquals("0.4 mi on gravel, even ground", d.way); assertEquals("Parking, kids OK. No toilets, costs money. Not sure: bus or train, RV space", d.sums); assertEquals("Wheels: access unknown", d.wheels); assertFalse(d.rolls)
        assertEquals("Wheels: firm, no steps, gate not sure, van parking, accessible toilet not sure, slope not sure", Details(firm = Answer.YES, steps = Answer.NO, van = Answer.YES).wheels); assertEquals("Way in: not sure", Details().way) }
    @Test fun clockPositions() { assertEquals("12 o’clock", Spoken.clock(-14.0)); assertEquals("11 o’clock", Spoken.clock(330.0)); assertEquals("3 o’clock", Spoken.clock(91.0)); assertEquals("6 o’clock", Spoken.clock(180.0)) }
    @Test fun aLinkIsFoundInsideAMessage() { val k = Identity.create(); val l = Now.link(k, Now.room(k, "Theo"), 5); assertEquals(l, Links.find("New Spot just dropped. Ready for a Quest?\n$l\nSent from my phone")); assertNull(Links.find("https://example.com/#abc")) }
    @Test fun inviteCodesAreSmallEnoughToScan() { val k = Identity.create(); val s = Spot("a", "x", Stop(39.1234, -84.5678), 5f, Visit(List(31) { Fix(1_798_800_000_000 + it * 1000L, 39.1234 + it * 1e-6, -84.5678, 5f) }), Place.REMOTE, "Walk", "0.4 mi on gravel", "Daylight only", Details("", Ground.EVEN, Answer.YES, Answer.NO, kids = Answer.YES, hazard = "Stay back from the edge on the left."))
        val q = Quests.create(QuestType.EXPLORE, "The Flat Rock", "Marcus", s, "Sit on the flat rock. Look left.", 1_798_800_100_000, look = "A red barn, a stone wall, a hawk"); val l = Quests.link(k, q, 1_798_800_100); val r = Now.link(k, Now.room(k, "Theo"), 5); val dir = java.io.File("build/qr").apply { mkdirs() }
        val p = (Links.read(Quests.code(k, q, 9)) as LinkResult.Ok).message; assertEquals(q.invite, Quests.invite((Links.read(Quests.unpark(Quests.parked(k, q, 9), p)!!) as LinkResult.Ok).message)); assertNull(Quests.unpark(Quests.parked(Identity.create(), q, 9), p))
        for ((n, t) in listOf("explore" to l, "room" to r, "short" to Quests.code(k, q, 1_798_800_100))) { val c = Qr.of(t); println("$n code: ${t.length} characters, ${c.size} squares wide"); java.io.File(dir, "$n.txt").writeText(t + "\n" + (0 until c.size).joinToString("\n") { y -> (0 until c.size).joinToString("") { x -> if (c[x, y]) "1" else "0" } }) } }
    @Test fun qrCodesForReading() { val dir = java.io.File("build/qr").apply { mkdirs() }; for (n in listOf(5, 60, 200, 300, 500, 800, 1000, 1300, 2000, 2900)) { val s = "https://x.y/#" + List(n) { "abcXYZ019_-"[(it * 7 + it / 3) % 11] }.joinToString(""); val q = Qr.of(s); java.io.File(dir, "$n.txt").writeText(s + "\n" + (0 until q.size).joinToString("\n") { y -> (0 until q.size).joinToString("") { x -> if (q[x, y]) "1" else "0" } }) } }
}
