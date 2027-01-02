package caching.core

import okhttp3.OkHttpClient
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.util.concurrent.TimeUnit

/** Two machines, real public relays. Runs only when RELAY_ROOM is set. */
class LiveRelayTest {
    @Test fun twoMachinesTalkThroughPublicRelays() {
        val room = System.getenv("RELAY_ROOM"); assumeTrue(!room.isNullOrEmpty())
        val http = OkHttpClient.Builder().pingInterval(20, TimeUnit.SECONDS).build()
        val t = RelayTester(listOf("wss://relay.damus.io", "wss://nos.lol", "wss://relay.primal.net"), http, Identity.create(), room!!)
        t.start()
        val end = System.currentTimeMillis() + 15 * 60_000
        while (t.others.isEmpty() && System.currentTimeMillis() < end) { t.ping(-1); Thread.sleep(15_000) }
        t.status().forEach { println("LIVE $it") }
        assertTrue("never heard the other machine", t.others.isNotEmpty())
        repeat(40) { t.ping(it); Thread.sleep(15_000) }
        Thread.sleep(60_000); val s = t.stats()
        t.status().forEach { println("LIVE $it") }
        println("LIVE $s on time ${s.onTimePercent}%")
        Thread.sleep(180_000); t.stop() // keep answering so the other side's score is fair
        assertTrue("on time ${s.onTimePercent}%", s.onTimePercent >= 99)
    }

    /** The two things people do face to face: scan an invite, and race from a shared code. */
    @Test fun codesWorkOverRealRelays() { org.junit.Assume.assumeTrue(System.getenv("RELAY_ROOM") != null); val urls = listOf("wss://relay.damus.io", "wss://nos.lol", "wss://relay.primal.net"); val http = okhttp3.OkHttpClient(); val now = System.currentTimeMillis()
        fun wait(what: String, ok: () -> Boolean): Long { val t = System.nanoTime(); while (!ok()) { assertTrue(what, System.nanoTime() - t < 60_000_000_000); Thread.sleep(50) }; return (System.nanoTime() - t) / 1_000_000 }
        val a = Identity.create(); val b = Identity.create(); val p = caching.race.Stop(39.1, -84.5); val spot = caching.race.Spot("a", "x", p, 5f, caching.race.Visit(List(31) { Fix(now - 86_400_000 + it * 1000L, p.lat, p.lon, 5f) }), caching.race.Place.PUBLIC)
        val q = caching.race.Quests.create(caching.race.QuestType.EXPLORE, "Live", "Tess", spot, "Hi", now); val send = RelayPool(urls, http, q.id, now / 1000 - 60) {}; send.start(); send.publish(caching.race.Quests.parked(a, q, now / 1000)); wait("relays take the invite") { send.status().any { it.accepted > 0 } }; Thread.sleep(2000); println("INVITE taken by ${send.status().count { it.accepted > 0 }} of 3 ${send.status().map { it.lastReason }}"); send.stop()
        val code = (Links.read(caching.race.Quests.code(a, q, now / 1000)) as LinkResult.Ok).message; var got: String? = null; val get = RelayPool(urls, http, q.id, now / 1000 - 60) { m -> caching.race.Quests.unpark(m, code)?.let { got = it } }; get.start(); println("INVITE arrives after the sender is gone in ${wait("invite arrives") { got != null }} ms"); get.stop()
        val room = caching.race.Now.room(a, "Tess"); val seen = List(2) { java.util.concurrent.CopyOnWriteArrayList<caching.race.NowNote>() }; val pools = seen.map { l -> RelayPool(urls, http, room.id, now / 1000 - 60) { m -> caching.race.Now.open(m, room)?.let { l += it } }.also { it.start() } }
        pools[0].publish(caching.race.Now.seal(a, room, caching.race.NowNote(caching.race.NowType.JOIN, "Tess"), now / 1000)); pools[1].publish(caching.race.Now.seal(b, room, caching.race.NowNote(caching.race.NowType.JOIN, "Sam"), now / 1000)); println("RACE NOW both in after ${wait("both in") { seen.all { caching.race.Now.racers(room, it).size == 2 } }} ms")
        pools[0].publish(caching.race.Now.seal(a, room, caching.race.NowNote(caching.race.NowType.START, pick = "x", decoys = caching.race.Decoys.plan(p), startAt = now), now / 1000 + 5)); println("RACE NOW start heard after ${wait("start") { seen.all { caching.race.Now.start(room, it) != null } }} ms"); pools.forEach { it.stop() }
        val crew = caching.race.Crews.create("Midnight Oil", true, now); val own = RelayPool(urls, http, crew.id, now / 1000 - 60) {}; own.start(); val t = caching.race.CrewType.JOIN; own.publish(caching.race.Crews.seal(a, crew, caching.race.CrewNote(t, "Tess"), now / 1000)); own.publish(caching.race.Crews.seal(a, crew, caching.race.CrewNote(caching.race.CrewType.GO, quest = "cin-bridge", title = "One Lane Over"), now / 1000 + 1)); wait("relays take the team") { own.status().any { it.accepted > 1 } }; Thread.sleep(2000); own.stop()
        var c = crew; val late = RelayPool(urls, http, listOf(crew.id, room.id), now / 1000 - 60) { m -> caching.race.Crews.read(m, crew, now / 1000 + 60)?.let { n -> synchronized(crew) { c = caching.race.Crews.add(c, n) } } }; late.start(); println("TEAM quest reaches a phone that was off in ${wait("team quest") { caching.race.Crews.quests(c).isNotEmpty() }} ms"); late.stop()
        val day = now + 3_600_000; val place = caching.race.Spot("s", "Q", caching.race.Stop(39.1, -84.5), 4f, caching.race.Visit(List(31) { Fix(now - 3_600_000 + it * 1000, 39.1, -84.5, 4f) }), caching.race.Place.PUBLIC); val rq = caching.race.Quests.create(caching.race.QuestType.RACE, "R", "Tess", place, "", now, day, 3_600_000L); val org = RelayPool(urls, http, rq.id, now / 1000 - 60) {}; org.start(); val racer = Identity.create()
        org.publish(caching.race.Timed.seal(a, rq.id, rq.invite.room, caching.race.TimedNote(caching.race.TimedType.KEY, rq.key), now / 1000)); org.publish(caching.race.Quests.entry(racer, rq.id, rq.invite.room, caching.race.Entry(name = "Dana", yes = true), now / 1000 + 1)); org.publish(caching.race.Timed.direct(racer, rq.id, a.pubkey, caching.race.Direct(caching.race.FinishReport("r", racer.pubkey, "", caching.race.Arrival(Fix(day, 39.1, -84.5, 4f), Fix(day + 1000, 39.1, -84.5, 4f)), List(100) { Fix(day + it * 20_000L, 39.1, -84.5, 0f) }, 0, false)), now / 1000 + 2)); wait("relays take the race") { org.status().any { it.accepted > 2 } }; Thread.sleep(2000); org.stop()
        var open = false; var entered = false; var report = false; val phone = RelayPool(urls, http, rq.id, now / 1000 - 60) { m -> caching.race.Timed.read(m, rq.id, rq.invite.room)?.let { open = caching.race.Timed.secret(rq.invite, a.pubkey, listOf(it)) != null }; if (caching.race.Quests.readEntry(m, rq.invite.room) != null) entered = true; if (caching.race.Timed.direct(m, a)?.report != null) report = true }; phone.start(); println("TIMED start signal, entry and report arrive in ${wait("timed race") { open && entered && report }} ms"); phone.stop() }
}
