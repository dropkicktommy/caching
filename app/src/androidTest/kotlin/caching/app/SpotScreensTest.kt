package caching.app

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import caching.core.Fix
import caching.race.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.flow
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import java.io.File

class SpotScreensTest {
    @get:Rule val ui = createComposeRule()
    private val file = File(InstrumentationRegistry.getInstrumentation().targetContext.cacheDir, "test-spots.json")
    private val mine = File(file.path + ".me")
    private val t0 = System.currentTimeMillis() - 60_000
    private fun stand(mock: Boolean = false) = flow { repeat(40) { emit(Fix(t0 + it * 1000L, 35.1872, -101.9871, 5f, mock)); delay(5) } }
    private fun open(): SpotStore { val s = SpotStore(file); ui.setContent { App(s, MeStore(mine).also { m -> m.update { it.copy(welcomed = true) } }, OutingStore(File(file.path + ".out"))) }; return s }
    private fun toSpots() { ui.onNodeWithText("Create").performClick(); ui.onNodeWithText("Saved Spots").performScrollTo().performClick() }
    private fun toRecord() { toSpots(); ui.onNodeWithText("Record a Spot").performClick() }
    private fun toDetails() { ui.onNodeWithText("Next: Spot Details").assertIsEnabled().performClick() }
    @Before fun clean() { file.delete(); mine.delete(); Gps.override = stand() }
    @After fun reset() { Gps.override = null }

    @Test fun recordSaveAndKeepASpot() {
        val s = open(); toRecord()
        ui.waitUntil(10_000) { ui.onAllNodesWithText("Location Locked").fetchSemanticsNodes().isNotEmpty() }
        ui.onNodeWithText("Next: Spot Details").assertIsNotEnabled(); ui.onNodeWithText("Add a name to go on").assertExists()
        ui.onNodeWithContentDescription("Private name").performScrollTo().performTextInput("Fire tower lot")
        for (x in listOf("Remote", "Both", "Any hour")) { val chip = ui.onNode(hasText(x) and isSelectable()); ui.waitUntil(10_000) { chip.performScrollTo().performClick(); ui.waitForIdle(); chip.fetchSemanticsNode().config[androidx.compose.ui.semantics.SemanticsProperties.Selected] } }
        toDetails(); ui.onNodeWithContentDescription("Parking: Yes").performScrollTo().performClick(); ui.onNodeWithContentDescription("Bathrooms: No").performScrollTo().performClick(); ui.onNodeWithText("Even").performScrollTo().performClick()
        ui.onNodeWithText("Wheels and Access").performScrollTo().performClick(); ui.onNodeWithContentDescription("Step-free: Yes").performClick(); ui.onNodeWithText("Save").performClick(); ui.onNodeWithText("Save Spot").performClick()
        ui.onNodeWithText("Fire tower lot").assertExists(); ui.onNodeWithText("Ready").assertExists()
        // A restart reads the same spot back, and a racer's phone would accept the visit.
        val kept = SpotStore(file).spots.value.single(); assertEquals(s.spots.value.single(), kept); assertEquals(Place.REMOTE, kept.place); assertEquals(Details("", Ground.EVEN, Answer.YES, Answer.NO, steps = Answer.NO), kept.details)
        assertNull(Visits.problem(RaceConfig("r", "R", "o", System.currentTimeMillis() + 1000, 3_600_000, listOf(kept.stop)), kept.visit))
    }
    @Test fun fakeLocationCannotBeSaved() {
        Gps.override = stand(mock = true); val s = open(); toRecord()
        ui.waitUntil(10_000) { ui.onAllNodesWithText("Turn off the fake-location app").fetchSemanticsNodes().isNotEmpty() }
        ui.onNodeWithText("Next: Spot Details").assertIsNotEnabled(); assertTrue(s.spots.value.isEmpty())
    }
    @Test fun oldSpotAsksForAnotherVisitAndKeepsItsDetails() {
        val old = System.currentTimeMillis() - 200L * 86_400_000
        SpotStore(file).save(Spot("a", "Old mill", Stop(1.0, 2.0), 5f, Visit(List(31) { Fix(old + it * 1000L, 1.0, 2.0, 5f) }), Place.PUBLIC, "Walk", "Boardwalk", "Any hour"))
        val s = open(); toSpots(); ui.onNodeWithText("Expired").performClick(); ui.onNodeWithText("Record Again").performClick()
        ui.waitUntil(10_000) { ui.onAllNodesWithText("Location Locked").fetchSemanticsNodes().isNotEmpty() }
        toDetails(); ui.onNodeWithText("Skip").performClick(); ui.onNodeWithText("Ready").assertExists()
        assertEquals("Boardwalk", s.spots.value.single().lastStretch); assertEquals("a", s.spots.value.single().id); assertEquals(35.1872, s.spots.value.single().stop.lat, 1e-6)
    }
    @Test fun leavingALockedSpotAsksFirst() {
        open(); toRecord(); ui.waitUntil(10_000) { ui.onAllNodesWithText("Location Locked").fetchSemanticsNodes().isNotEmpty() }
        ui.onNodeWithContentDescription("Back").performClick(); ui.onNodeWithText("Keep Editing").performClick(); ui.onNodeWithText("Location Locked").assertExists()
        ui.onNodeWithContentDescription("Back").performClick(); ui.onNodeWithText("Discard Spot").performClick(); ui.onNodeWithText("Only you can see these").assertExists()
    }
    @Test fun deleteNeedsTwoTaps() {
        SpotStore(file).save(Spot("a", "Old mill", Stop(1.0, 2.0), 5f, Visit(List(31) { Fix(t0 + it * 1000L, 1.0, 2.0, 5f) }), Place.PUBLIC))
        val s = open(); toSpots(); ui.onNodeWithText("Old mill").performClick(); ui.onNodeWithText("Delete").performClick()
        assertEquals(1, s.spots.value.size); ui.onNodeWithText("Confirm Delete").performClick(); ui.waitForIdle(); assertTrue(s.spots.value.isEmpty())
    }
    @Test fun damagedFileIsKeptAndReported() {
        file.writeText("{broken"); open(); toSpots(); ui.onNodeWithText("Your saved spots couldn’t be read").assertExists()
        assertEquals("{broken", File(file.path + ".damaged").readText())
    }
}
