package caching.core

import org.junit.Assert.*
import org.junit.Test
import kotlin.math.abs
import kotlin.random.Random

class LinkAndTrailTest {
    private val organizer = Identity.create(); private val racer = Identity.create()
    private val race = "00112233445566ff"; private val now = 1_800_000_000L
    private fun ok(u: String) = Links.read(u) as LinkResult.Ok

    @Test fun everyTypeOpensItsScreen() {
        val r = LinkRouter(racer.pubkey)
        for (t in MessageType.entries) {
            val u = Links.create(organizer, t, race, racer.pubkey, """{"name":"Red-Eye Run"}""", now)
            val d = r.open(Links.read(u)); println("LINK ${t.name}: ${u.length} chars -> ${d.screen.title}")
            assertEquals(t.screen, d.screen); assertFalse(d.readOnly)
            assertEquals(organizer.pubkey, ok(u).message.signed.pubkey)
        }
    }
    @Test fun oldAndWrongPersonLinksChangeNothing() {
        val u = Links.create(racer, MessageType.RESULT, race, organizer.pubkey, "{}", now)
        val r = LinkRouter(organizer.pubkey)
        assertFalse(r.open(Links.read(u)).readOnly); assertTrue(r.open(Links.read(u)).readOnly)
        assertTrue(LinkRouter(racer.pubkey).open(Links.read(u)).readOnly)
    }
    @Test fun damagedOrChangedLinksNeverPass() {
        val u = Links.create(racer, MessageType.RESULT, race, organizer.pubkey, """{"time":61591}""", now)
        val start = u.indexOf('#') + 1; val abc = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-_"
        var accepted = 0
        for (i in start until u.length) for (k in listOf(1, 17, 32)) {
            val c = abc[(abc.indexOf(u[i]) + k) % 64]
            val r = Links.read(u.substring(0, i) + c + u.substring(i + 1))
            if (r is LinkResult.Ok && r.message.signed != ok(u).message.signed) accepted++
        }
        for (i in start until u.length) if (Links.read(u.substring(0, i)) is LinkResult.Ok && Links.read(u.substring(0, i)) != Links.read(u)) accepted++
        val rnd = Random(1); repeat(20_000) { val s = String(CharArray(rnd.nextInt(400)) { abc[rnd.nextInt(64)] }); if (Links.read(u.substring(0, start) + s) is LinkResult.Ok) accepted++ }
        assertEquals(0, accepted); assertTrue(Links.read("https://example.com/#abc") is LinkResult.Bad)
    }
    private fun route(hours: Int, everySec: Int): List<Fix> { val r = Random(7); var la = 39.1; var lo = -84.5
        return List(hours * 3600 / everySec) { la += r.nextDouble(-.002, .0012); lo += r.nextDouble(-.006, .001); Fix(1_800_000_000_000 + it * everySec * 1000L, la, lo, 8f) } }

    @Test fun resultWithTrailFitsInAText() {
        for (n in listOf(30, 60, 100)) {
            val t = Trails.thin(route(17, 15), n); val packed = Trails.pack(t); val back = Trails.unpack(packed)
            assertEquals(n, back.size); assertTrue(t.zip(back).all { (a, b) -> Geo.meters(a, b) < 1.5 && a.time == b.time })
            val u = Links.create(racer, MessageType.RESULT, race, organizer.pubkey, """{"race":"Red-Eye Run","name":"Dana Whitlock","time":61591,"trail":"$packed"}""", now)
            println("LINK result with $n trail points: ${u.length} chars"); assertTrue(Links.read(u) is LinkResult.Ok)
        }
    }
    @Test fun distances() {
        assertEquals(5570.0, Geo.meters(40.7128, -74.0060, 51.5074, -0.1278) / 1000, 5.0)
        assertEquals(90.0, Geo.bearing(0.0, 0.0, 0.0, 10.0), .01); assertEquals(0.0, Geo.bearing(0.0, 0.0, 10.0, 0.0), .01)
        assertTrue(Geo.meters(0.0, 179.9, 0.0, -179.9) < 23_000)
        assertEquals(25.0, Geo.swapLimitMeters(980 * Geo.MILE) / Geo.MILE, 1e-9); assertEquals(5.0, Geo.swapLimitMeters(100 * Geo.MILE) / Geo.MILE, 1e-9)
        assertTrue(abs(Geo.swapLimitMeters(500 * Geo.MILE) - 25 * Geo.MILE) < 1e-6)
    }
    @Test fun nightReportTellsFailuresApart() {
        val s = 0L; val e = 8 * 3_600_000L; val every = (s..e step 15_000).toList(); val beats = (s..e step 60_000).toList()
        assertTrue(Trails.report(s, e, every, beats, 95, 60).passed)
        val noGps = Trails.report(s, e, every.filter { it !in 3_600_000L..4_200_000L }, beats, 95, 60)
        assertFalse(noGps.passed); assertTrue(noGps.longestFixGapMin > 5 && noGps.longestBeatGapMin <= 1)
        val killed = Trails.report(s, e, every.filter { it < 10_000_000 }, beats.filter { it < 10_000_000 }, 95, 60)
        assertFalse(killed.passed); assertTrue(killed.longestBeatGapMin > 5)
        assertFalse(Trails.report(s, e / 2, every.filter { it <= e / 2 }, beats.filter { it <= e / 2 }, 95, 60).passed)
    }
    @Test fun sealedMessagesNeedTheRightKey() {
        val k = RaceCipher(ByteArray(32) { 1 }); val c = k.seal("finish".toByteArray())
        assertEquals("finish", String(k.open(c))); assertFalse(String(c, Charsets.ISO_8859_1).contains("finish"))
        assertThrows(Exception::class.java) { RaceCipher(ByteArray(32) { 2 }).open(c) }
    }
}
