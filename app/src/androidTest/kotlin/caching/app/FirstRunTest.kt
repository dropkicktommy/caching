package caching.app

import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import java.io.File

class FirstRunTest {
    @get:Rule val ui = createComposeRule()
    private val dir = File(InstrumentationRegistry.getInstrumentation().targetContext.cacheDir, "first").apply { mkdirs() }
    private val mine = File(dir, "me.json")
    private fun open(): MeStore { val m = MeStore(mine); ui.setContent { App(SpotStore(File(dir, "s.json")), m, OutingStore(File(dir, "o.json"))) }; return m }
    private fun tab(t: String) = ui.onNode(hasText(t) and SemanticsMatcher.expectValue(androidx.compose.ui.semantics.SemanticsProperties.Role, androidx.compose.ui.semantics.Role.Tab)).performClick()
    @Before fun clean() { dir.listFiles()?.forEach { it.delete() } }

    @Test fun newPersonCanLookAroundWithoutAProfile() {
        val m = open(); ui.onNodeWithText("Find the Secret Spot").assertExists(); ui.onNodeWithText("Look Around").performClick()
        ui.onNodeWithText("No invites yet").assertExists(); tab("Discover"); ui.onNodeWithText("No open races yet").assertExists()
        tab("Profile"); ui.onNodeWithText("Create Profile").assertExists(); tab("Quests"); ui.onNodeWithText("No invites yet").assertExists()
        assertTrue(MeStore(mine).me.value.welcomed); assertFalse(m.me.value.hasProfile)
    }
    @Test fun profileSurvivesARestartAndKeepsItsKey() {
        val m = open(); ui.onNodeWithText("Look Around").performClick(); tab("Profile"); ui.onNodeWithText("Save Profile").assertIsNotEnabled()
        ui.onNodeWithContentDescription("Nickname").performTextInput("Night Owl"); ui.onNodeWithText("Save Profile").performClick(); ui.onNodeWithText("Create Profile").assertDoesNotExist()
        val again = MeStore(mine); val key = again.identity()!!; assertEquals(m.me.value.pubkey, key.pubkey); assertTrue(key.sign(1, emptyList(), "hi", 1).isValid())
        again.save("Owl"); assertEquals("a new name isn't a new person", key.pubkey, again.me.value.pubkey)
        assertFalse("the key is sealed on disk", mine.readText().contains(key.secretForStorage().joinToString("") { "%02x".format(it) }))
    }
    @Test fun everyLookIsRememberedAndRuns() {
        val m = open(); ui.onNodeWithText("Look Around").performClick()
        for (look in Looks.reversed()) { tab("Profile"); ui.onNodeWithText(look).performScrollTo().performClick(); assertEquals(look, MeStore(mine).me.value.look)
            tab("Quests"); ui.onNodeWithText("View").performScrollTo().performClick(); ui.onNodeWithText("Humbly Accept").performClick(); ui.onNodeWithText("Elapsed").assertExists(); ui.onNodeWithContentDescription("Radio compass. The finish is roughly west.").assertExists()
            ui.onNodeWithContentDescription("Back").performClick(); ui.onNodeWithContentDescription("Back").performClick() }
        assertEquals("Standard", m.me.value.look)
    }
    @Test fun everyColorCanBeTappedAndShows() {
        val m = open(); ui.onNodeWithText("Look Around").performClick(); tab("Profile"); val seen = mutableSetOf<Int>()
        for (n in Hues.keys.reversed()) { ui.onNodeWithContentDescription(n).performScrollTo().performClick(); ui.waitForIdle(); assertEquals(n, MeStore(mine).me.value.color)
            val p = ui.onRoot().captureToImage().let { it.toPixelMap()[4, it.height / 2] }; assertTrue("$n looks like another color", seen.add(p.hashCode())) }
        assertEquals("Purple", m.me.value.color)
    }
    @Test fun sampleRaceRunsToTheEnd() {
        open(); ui.onNodeWithText("Try a Sample Quest").performClick(); ui.onNodeWithText("Humbly Accept").performClick()
        ui.onNodeWithText("Safety").performClick(); ui.onNodeWithText("Reveal Finish").assertExists(); ui.onNodeWithText("Close").performClick(); ui.onNodeWithText("Reveal Finish").assertDoesNotExist()
        repeat(2) { ui.onNodeWithText("Fast Forward").performClick(); ui.waitUntil(20_000) { ui.onAllNodesWithText("Hours go by").fetchSemanticsNodes().isNotEmpty() }; ui.waitUntil(30_000) { ui.onAllNodesWithText("Hours go by").fetchSemanticsNodes().isEmpty() } }
        ui.onNodeWithText("Finish").performClick()
        ui.onNodeWithText("View Standings").performClick(); ui.onNodeWithText("Back to Quests").performClick(); ui.onNodeWithText("No invites yet").assertExists()
    }
}
