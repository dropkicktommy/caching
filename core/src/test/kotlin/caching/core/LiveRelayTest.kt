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
}
