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
    @Test fun theDriveIsLeftOut() { val h = Hiker(Hike("a")); val end = h.go(0, 900, 20.0, noise = 2.0, baro = { 200f + it / 9f }); h.go(900, 1200, 1.3, end, baro = { 300f }); near(18_000.0, h.hike.drove.toDouble(), .05); near(1560.0, h.hike.meters.toDouble(), .2); assertTrue("${h.hike.climb}", h.hike.climb.first < 8); assertTrue("${h.hike.seconds}", h.hike.seconds in 1100..1260) }
    @Test fun aPauseIsNotCounted() { val h = Hiker(Hike("a")); val end = h.go(0, 600, 1.3, baro = { 200f }); val m = h.hike.meters; h.pause(); h.go(50_000, 600, 1.3, end + .2, baro = { 280f }); near(m * 2.0, h.hike.meters.toDouble(), .1); near(1198.0, h.hike.seconds.toDouble(), .02); assertEquals(0f, h.hike.climb.first, 0f); assertEquals(1, h.hike.steps.count { it.gap }) }
    @Test fun aRestartCarriesOn() { val h = Hiker(Hike("a")); val end = h.go(0, 600, 1.3, baro = { 200f }); val k = Hiker(h.hike); k.go(700, 600, 1.3, end, baro = { 200f }); assertTrue(k.hike.meters > h.hike.meters * 1.8) }
    @Test fun longTripsStaySmall() { val h = Hiker(Hike("a")); h.go(0, 40_000, 1.0, baro = { 200f }); assertTrue(h.hike.steps.size <= Hiker.MAX); near(40_000.0, h.hike.seconds.toDouble(), .01) }
}
