package caching.race

import caching.core.*
import org.junit.Assert.*
import org.junit.Test

class CrewHikeTest {
    private val tess = Identity.create(); private val sam = Identity.create(); private val eve = Identity.create(); private val now = 1_800_000_000L
    private fun Crew.hear(who: Identity, n: CrewNote, at: Long) = Crews.read(Crews.seal(who, this, n, at), this, now + 1000)?.let { Crews.add(this, it) } ?: this
    private fun link(l: String) = (Links.read(l) as LinkResult.Ok).message
    private val crew = Crews.create("Midnight Oil", true, now * 1000)

    @Test fun aTeamLinkOpensForAWeek() { val l = link(Crews.link(tess, crew, "Tess", now * 1000, "one-lane", "One Lane Over")); val o = Crews.open(l, now * 1000)!!; assertEquals("Midnight Oil" to crew.key, o.crew.name to o.crew.key); assertEquals("one-lane", o.quest); assertNull(Crews.open(l, (now + 8 * 86_400) * 1000)) }
    @Test fun aTeamCodeIsSmallEnoughToScan() { assertTrue(Qr.of(Crews.link(tess, crew, "Tess", now * 1000, "east-armleder", "A Long Quest Name Here")).size <= 69) }
    @Test fun answersComeFromTeammatesOnly() { var c = crew.hear(tess, CrewNote(CrewType.JOIN, "Tess"), now).hear(sam, CrewNote(CrewType.JOIN, "Sam"), now + 1).hear(tess, CrewNote(CrewType.GO, quest = "q", title = "Q"), now + 2).hear(eve, CrewNote(CrewType.FOUND, quest = "q"), now + 3).hear(sam, CrewNote(CrewType.GOING, quest = "q"), now + 4)
        assertEquals(mapOf(sam.pubkey to CrewType.GOING), Crews.quests(c).single().answers)
        c = c.hear(sam, CrewNote(CrewType.FOUND, quest = "q"), now + 5).hear(sam, CrewNote(CrewType.STOPPED, quest = "q"), now + 6); assertEquals(CrewType.FOUND, Crews.quests(c).single().answers[sam.pubkey]); assertTrue(Crews.quests(c, setOf(tess.pubkey)).isEmpty())
        c = c.hear(sam, CrewNote(CrewType.LEFT), now + 7); assertEquals(listOf("Tess"), Crews.mates(c).map { it.name }) }
    @Test fun strangersCannotReadOrWrite() { val other = Crews.create("X", true, now * 1000).copy(id = crew.id); assertNull(Crews.read(Crews.seal(eve, other, CrewNote(CrewType.JOIN, "Eve"), now), crew, now)); assertNull(Crews.read(Crews.seal(sam, crew, CrewNote(CrewType.GO, quest = "../x"), now), crew, now)); assertNull(Crews.read(Crews.seal(sam, crew, CrewNote(CrewType.GO, quest = "q"), now + 9999), crew, now)) }
    @Test fun aFloodNeverPushesPeopleOut() { var c = crew.hear(tess, CrewNote(CrewType.JOIN, "Tess"), now); for (i in 1..400) c = Crews.add(c, CrewNote(CrewType.GOING, quest = "q$i", from = tess.pubkey, sentAt = now + i)); assertEquals(1, Crews.mates(c).size); assertTrue(c.notes.size <= 301) }
    @Test fun oneTimeTeamsEnd() { val o = Crews.create("Once", false, 0); assertFalse(Crews.over(o, 86_400_000)); assertTrue(Crews.over(o, 4 * 86_400_000L)); assertFalse(Crews.over(crew.copy(usedAt = 0), now * 1000)) }

    /** Walks north at [mps], with the wobble a phone really has. */
    private fun Hiker.go(from: Long, secs: Int, mps: Double, lat0: Double = 39.0, noise: Double = 3.0, baro: ((Int) -> Float)? = null, high: ((Int) -> Float)? = null): Double { val r = java.util.Random(7); var lat = lat0; for (i in 0 until secs) { lat = lat0 + i * mps / 111_195; add(Fix((from + i) * 1000, lat + r.nextGaussian() * noise / 111_195, -84.0 + r.nextGaussian() * noise / 86_000, 6f, high = high?.invoke(i)?.plus((r.nextGaussian() * 4).toFloat()), sea = if (i == 0) 200f else null), baro?.invoke(i)?.plus((r.nextGaussian() * .3).toFloat())) }; return lat }
    private fun near(want: Double, got: Double, part: Double) = assertTrue("wanted $want, got $got", kotlin.math.abs(got - want) <= want * part)

    @Test fun aHillCountsOnceEachWay() { val h = Hiker(Hike("a")); h.go(1000, 7200, 1.3, baro = { 200f + 50 * (1 - kotlin.math.cos(it * Math.PI / 3600)).toFloat() }); val k = h.hike; near(7200 * 1.3, k.meters.toDouble(), .12); near(100.0, k.climb.first.toDouble(), .08); near(100.0, k.climb.second.toDouble(), .08); near(7199.0, k.seconds.toDouble(), .01); assertEquals(200f, k.sea!!, 0f); assertEquals(2, k.hours.size); near(2.9, k.hours[0], .15); assertEquals(k.miles, k.hours.sum(), .01); assertEquals(k.miles.toInt(), k.mileMarks().size) }
    @Test fun gpsHeightStillGetsClose() { val h = Hiker(Hike("a")); h.go(1000, 7200, 1.3, high = { 200f + 50 * (1 - kotlin.math.cos(it * Math.PI / 3600)).toFloat() }); near(100.0, h.hike.climb.first.toDouble(), .2); near(100.0, h.hike.climb.second.toDouble(), .25) }
    @Test fun flatGroundHasNoClimb() { val h = Hiker(Hike("a")); h.go(1000, 3600, 1.3, high = { 200f }); assertTrue("${h.hike.climb}", h.hike.climb.first < 10) }
    @Test fun sittingStillAddsAlmostNothing() { val h = Hiker(Hike("a")); h.go(1000, 3600, 0.0, noise = 1.5); assertTrue("${h.hike.meters}", h.hike.meters < 60); assertFalse(h.hike.seconds < 3500) }
    @Test fun theDriveAndTheWalkAreBothThere() { val h = Hiker(Hike("a")); val end = h.go(0, 900, 20.0, noise = 2.0, baro = { 200f + it / 9f }); h.go(900, 1200, 1.3, end, baro = { 300f }); val k = h.hike; near(19_560.0, k.meters.toDouble(), .05); near(2099.0, k.seconds.toDouble(), .01); near(100.0, k.climb.first.toDouble(), .1)
        assertEquals(listOf(Way.WHEELS, Way.FOOT), k.legs.map { it.way }); near(900.0, k.legs[0].to.toDouble(), .05); val walk = k.part(k.legs[1]); near(1560.0, walk.meters.toDouble(), .1); assertTrue("${walk.climb}", walk.climb.first < 8); assertEquals(0, walk.steps[0].s); assertEquals(0, walk.steps[0].m) }
    @Test fun redLightsAndGasStopsStayInTheDrive() { val h = Hiker(Hike("a")); var at = h.go(0, 600, 15.0); at = h.go(600, 90, 0.0, at); at = h.go(690, 600, 15.0, at); at = h.go(1290, 500, 0.0, at); h.go(1790, 600, 15.0, at); assertEquals(listOf(Way.WHEELS), h.hike.legs.map { it.way }) }
    @Test fun hikingUpToASteadyBikeIsOnePart() { val h = Hiker(Hike("a")); val at = h.go(0, 1200, 1.3); h.go(1200, 1200, 6.0, at); assertEquals(1, h.hike.legs.size) }
    /** Cabin air says 8,000 ft at most, and the weather at the far end reads 80 m off. */
    private fun trip(): Hike { val h = Hiker(Hike("a")); var at = h.go(0, 1800, 20.0, baro = { 250f }, high = { 220f }); at = h.go(1800, 3600, .2, at, baro = { 250f }, high = { 220f })
        val sky = { i: Int -> 250f + 10_750f * minOf(1f, i / 1200f, (7200 - i) / 1200f) }; at = h.go(5400, 7200, 230.0, at, baro = { minOf(2400f, 250f + it * 2f, 330f + (7200 - it) * 2f) }, high = { sky(it) - 30 }); at = h.go(12_600, 600, 5.0, at, baro = { 330f }, high = { 220f })
        h.go(13_200, 3600, 1.3, at, baro = { 330f + it / 36f }, high = { 220f + it / 36f }); return h.hike }
    @Test fun aFlightIsChartedByGpsAndTheHikeAfterStillFits() { val k = trip(); val l = k.legs; assertEquals("$l", listOf(Way.WHEELS, Way.FOOT, Way.AIR, Way.FOOT), l.map { it.way }); near(10_750.0, k.part(l[2]).steps.maxOf { it.e!! }.toDouble(), .03); near(36_000 + 720 + 1_656_000 + 3000 + 4680.0, k.meters.toDouble(), .02)
        val walk = k.part(l[3]); near(100.0, walk.climb.first.toDouble(), .15); val first = walk.steps.first { it.s > 400 }.e!!; assertTrue("$first", first in -25f..25f); assertTrue("${k.climb}", k.climb.first < 300); near(16_799.0, k.seconds.toDouble(), .01) }
    @Test fun aFlightWithNoGpsIsJoinedUp() { val h = Hiker(Hike("a")); h.go(0, 1200, .3, baro = { 200f }); h.go(8400, 1200, 1.3, 50.0, baro = { 250f }); val k = h.hike; assertEquals("${k.legs}", listOf(Way.FOOT, Way.AIR, Way.FOOT), k.legs.map { it.way }); near(11 * 111_195.0, k.meters.toDouble(), .01); near(9599.0, k.seconds.toDouble(), .01); assertEquals(0f, k.climb.first, 4f); assertEquals(1, k.steps.count { it.gap }) }
    @Test fun anOldChartStillOpens() { val k = kotlinx.serialization.json.Json { ignoreUnknownKeys = true }.decodeFromString(Hike.serializer(), """{"id":"a","steps":[{"s":0,"m":0,"e":1.0},{"s":30,"m":40}],"drove":18400,"every":30}"""); assertEquals(1, k.legs.size); assertEquals(40, k.meters) }
    @Test fun aPauseIsNotCounted() { val h = Hiker(Hike("a")); val end = h.go(0, 600, 1.3, baro = { 200f }); val m = h.hike.meters; h.pause(); h.go(50_000, 600, 1.3, end + .2, baro = { 280f }); near(m * 2.0, h.hike.meters.toDouble(), .1); near(1198.0, h.hike.seconds.toDouble(), .02); assertEquals(0f, h.hike.climb.first, 0f); assertEquals(1, h.hike.steps.count { it.gap }) }
    @Test fun aRestartCarriesOn() { val h = Hiker(Hike("a")); val end = h.go(0, 600, 1.3, baro = { 200f }); val k = Hiker(h.hike); k.go(700, 600, 1.3, end, baro = { 200f }); assertTrue(k.hike.meters > h.hike.meters * 1.8) }
    @Test fun longTripsStaySmall() { val h = Hiker(Hike("a")); h.go(0, 40_000, 1.0, baro = { 200f }); assertTrue(h.hike.steps.size <= Hiker.MAX); near(40_000.0, h.hike.seconds.toDouble(), .01) }
}
