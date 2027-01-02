package caching.core

import okhttp3.OkHttpClient
import org.junit.Assert.*
import org.junit.Test
import java.util.concurrent.ConcurrentLinkedQueue

class RelayTest {
    private val client = OkHttpClient()
    private val topic = "a".repeat(32)
    private fun waitFor(ms: Long, f: () -> Boolean): Boolean { val end = System.currentTimeMillis() + ms; while (System.currentTimeMillis() < end) { if (f()) return true; Thread.sleep(20) }; return f() }
    private fun msg(me: Identity, i: Int) = me.sign(4913, listOf(listOf("t", topic)), "m$i", System.currentTimeMillis() / 1000)

    private fun run(name: String, relays: List<FaultyRelay>, count: Int, during: (Int) -> Unit = {}): List<String> {
        val got = ConcurrentLinkedQueue<String>()
        val since = System.currentTimeMillis() / 1000 - 60
        val a = RelayPool(relays.map { it.url }, client, topic, since, 200, 2) {}
        val b = RelayPool(relays.map { it.url }, client, topic, since, 200, 2) { got += it.content }
        a.start(); b.start(); val me = Identity.create()
        repeat(count) { during(it); a.publish(msg(me, it)); Thread.sleep(4) }
        waitFor(20_000) { got.toSet().size == count }
        Thread.sleep(400); a.stop(); b.stop(); relays.forEach { it.close() }
        println("RELAY $name: sent=$count delivered=${got.toSet().size} repeats=${got.size - got.toSet().size}")
        return got.toList()
    }
    private fun List<String>.exactlyOnce(n: Int) { assertEquals(n, toSet().size); assertEquals(n, size) }

    @Test fun healthy() = run("healthy", List(3) { FaultyRelay(it) }, 500).exactlyOnce(500)

    @Test fun oneRelayOffline() {
        val r = List(3) { FaultyRelay(it, .05, .2, 200) }; r[0].goOffline()
        run("one relay dead, 5% loss", r, 500).exactlyOnce(500)
    }
    @Test fun allRelaysDropOut() {
        val r = List(3) { FaultyRelay(it, 0.0, .2, 200) }
        run("every relay offline for a while", r, 600) { if (it == 200) r.forEach { x -> x.goOffline() }; if (it == 400) r.forEach { x -> x.goOnline() } }.exactlyOnce(600)
    }
    /** One phone follows all its teams over the same connections, and nobody else's. */
    @Test fun oneConnectionCarriesSeveralTeams() { val relays = List(3) { FaultyRelay(it) }; val me = Identity.create(); val s = System.currentTimeMillis() / 1000; val got = ConcurrentLinkedQueue<String>()
        val b = RelayPool(relays.map { it.url }, client, listOf("t1", "t2"), s - 60, 200, 2) { got += it.content }; b.start(); val pools = listOf("t1", "t2", "t3").map { t -> RelayPool(relays.map { it.url }, client, t, s - 60, 200, 2) {}.also { it.start(); it.publish(me.sign(4912, listOf(listOf("t", t)), t, s)) } }
        assertTrue(waitFor(5000) { got.size == 2 }); Thread.sleep(400); assertEquals(setOf("t1", "t2"), got.toSet()); assertEquals(2, got.size); (pools + b).forEach { it.stop() }; relays.forEach { it.close() } }
    @Test fun receiverHearsMessagesSentWhileOffline() {
        val relays = List(3) { FaultyRelay(it) }; val me = Identity.create(); val since = System.currentTimeMillis() / 1000 - 60
        val a = RelayPool(relays.map { it.url }, client, topic, since, 200, 2) {}; a.start()
        repeat(50) { a.publish(msg(me, it)) }; Thread.sleep(800); a.stop()
        val got = ConcurrentLinkedQueue<String>()
        val b = RelayPool(relays.map { it.url }, client, topic, since, 200, 2) { got += it.content }; b.start()
        assertTrue(waitFor(5000) { got.size == 50 }); b.stop(); relays.forEach { it.close() }
    }
    @Test fun forgedMessagesAreIgnored() {
        val got = run("relay forging copies", List(3) { FaultyRelay(it, forge = true) }, 200)
        assertFalse("forged" in got); got.exactlyOnce(200)
    }
    /** Loss measured honestly: 20% each way is far worse than a real relay should be. */
    @Test fun heavyLoss() {
        val got = run("20% loss each way", List(3) { FaultyRelay(it, .2, .2, 300) }, 1000)
        got.exactlyOnce(1000)
    }
    /** A strict relay must be left alone when it objects, and still get every message in the end. */
    @Test fun respectsRateLimits() {
        val strict = FaultyRelay(1, perSecond = 10); val got = ConcurrentLinkedQueue<String>(); val since = System.currentTimeMillis() / 1000 - 60
        val a = RelayPool(listOf(strict.url), client, topic, since, 200, 2) {}; val b = RelayPool(listOf(strict.url), client, topic, since, 200, 2) { got += it.content }
        a.start(); b.start(); val me = Identity.create(); repeat(60) { a.publish(msg(me, it)) }
        waitFor(60_000) { got.size == 60 }; a.stop(); b.stop(); strict.close()
        println("RELAY strict relay: delivered=${got.size} refusals=${strict.limited}"); assertEquals(60, got.size); assertTrue(strict.limited < 60)
    }
    @Test fun testerRoundTrip() {
        val relays = List(3) { FaultyRelay(it, .02, .1, 200) }; val urls = relays.map { it.url }
        val a = RelayTester(urls, client, Identity.create(), "RACE", retryMs = 200); val b = RelayTester(urls, client, Identity.create(), "RACE", retryMs = 200)
        val stranger = RelayTester(urls, client, Identity.create(), "OTHER", retryMs = 200)
        listOf(a, b, stranger).forEach { it.start() }; Thread.sleep(500)
        repeat(100) { a.ping(it); Thread.sleep(10) }
        waitFor(10_000) { a.stats().answered == 100 }
        println("RELAY round trip: ${a.stats()}"); assertTrue(a.stats().answered >= 99); assertEquals(1, a.others.size); assertEquals(0, stranger.others.size)
        listOf(a, b, stranger).forEach { it.stop() }; relays.forEach { it.close() }
    }
}
