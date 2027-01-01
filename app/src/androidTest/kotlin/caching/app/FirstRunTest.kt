package caching.app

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
    private fun open(): MeStore { val m = MeStore(mine); ui.setContent { App(SpotStore(File(dir, "s.json")), m) }; return m }
    private fun tab(t: String) = ui.onNode(hasText(t) and SemanticsMatcher.expectValue(androidx.compose.ui.semantics.SemanticsProperties.Role, androidx.compose.ui.semantics.Role.Tab)).performClick()
    @Before fun clean() { dir.listFiles()?.forEach { it.delete() } }

    @Test fun newPersonCanLookAroundWithoutAProfile() {
        val m = open(); ui.onNodeWithText("Find the Secret Spot").assertExists(); ui.onNodeWithText("Look Around").performClick()
        ui.onNodeWithText("No invites yet").assertExists(); tab("Discover"); ui.onNodeWithText("No open quests yet").assertExists()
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
    @Test fun sampleRaceRunsToTheEnd() {
        open(); ui.onNodeWithText("Try a Sample Quest").performClick(); ui.onNodeWithText("Humbly Accept").performClick()
        ui.onNodeWithText("Safety").performScrollTo().performClick(); ui.onNodeWithText("Reveal Finish").assertExists()
        if (ui.onAllNodesWithText("Skip to the Finish").fetchSemanticsNodes().isNotEmpty()) ui.onNodeWithText("Skip to the Finish").performClick()
        ui.onNodeWithText("View Standings").performClick(); ui.onNodeWithText("Back to Quests").performClick(); ui.onNodeWithText("No invites yet").assertExists()
    }
}
