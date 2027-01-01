package caching.app

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import caching.core.Fix
import caching.core.Geo
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.flow
import org.junit.*
import org.junit.Assert.*
import java.io.File
import kotlin.math.abs

class ExploreTest {
    @get:Rule val ui = createComposeRule()
    private val ctx = InstrumentationRegistry.getInstrumentation().targetContext; private val dir = File(ctx.cacheDir, "explore").apply { mkdirs() }
    @Before fun clean() { dir.listFiles()?.forEach { it.delete() } }
    @After fun reset() { Gps.override = null }
    private fun open(): OutingStore { val o = OutingStore(File(dir, "o.json")); ui.setContent { App(SpotStore(File(dir, "s.json")), MeStore(File(dir, "m.json")).also { m -> m.update { it.copy(welcomed = true) } }, o) }; return o }
    private fun tab(t: String) = ui.onNode(hasText(t) and SemanticsMatcher.expectValue(androidx.compose.ui.semantics.SemanticsProperties.Role, androidx.compose.ui.semantics.Role.Tab)).performClick()
    /** Walks in from a mile out, then stands there. */
    private fun walk(mock: Boolean = false) = BuiltIns.all(ctx).first().let { b -> flow { var t = 1_000_000L; for (i in 0..40) { val (la, lo) = Geo.away(b.lat, b.lon, 200.0, 1600.0 * maxOf(0, 35 - i) / 35); emit(Fix(t, la, lo, 5f, mock)); t += 20_000; delay(120) }; while (true) { emit(Fix(t, b.lat, b.lon, 5f, mock)); t += 1000; delay(200) } } }

    @Test fun aWholeQuestFromDiscoverToTheStory() { val b = BuiltIns.all(ctx).first(); Gps.override = walk(); val store = open()
        tab("Discover"); ui.onNodeWithText("Explore").performClick(); ui.onNodeWithContentDescription("View ${b.name}").performScrollTo().performClick()
        ui.onNodeWithText(b.place, substring = true).assertDoesNotExist(); ui.onNodeWithText("Humbly Accept").performClick()
        ui.waitUntil(60_000) { store.outings.value.single().foundAt > 0 }; ui.onNodeWithText("You’re at ${b.place}").assertExists(); ui.onNodeWithText(b.story[0]).assertExists()
        assertEquals(1, OutingStore(File(dir, "o.json")).outings.value.count { it.foundAt > 0 }); ui.onNodeWithText("Find Another").performClick(); ui.onNodeWithText("Found").assertExists(); tab("Profile"); ui.onNodeWithText(b.name).performScrollTo().assertExists() }
    @Test fun aFakeLocationNeverArrives() { val b = BuiltIns.all(ctx).first(); Gps.override = walk(mock = true); val store = open(); tab("Discover"); ui.onNodeWithContentDescription("View ${b.name}").performScrollTo().performClick(); ui.onNodeWithText("Humbly Accept").performClick()
        ui.waitUntil(10_000) { ui.onAllNodesWithText("Turn off the fake-location app").fetchSemanticsNodes().isNotEmpty() }; Thread.sleep(6000); ui.waitForIdle(); assertEquals(0L, store.outings.value.single().foundAt) }
    @Test fun everyColorKeepsItsContrast() { fun ratio(a: Color, b: Color): Float { val x = a.luminance(); val y = b.luminance(); return (maxOf(x, y) + .05f) / (minOf(x, y) + .05f) }
        for ((n, h) in Hues) for (base in listOf(Dark, Light)) { val t = base.turned(h); assertTrue("$n text", ratio(t.text, t.ground) > 7); assertTrue("$n soft ${ratio(t.soft, t.card)}", ratio(t.soft, t.card) > 4.5f); assertTrue("$n accent", ratio(t.accent, t.ground) > 4.5f); assertTrue("$n alert ${ratio(t.alert, t.card)}", ratio(t.alert, t.card) > 4.5f); assertEquals(base.accent, t.accent); assertTrue(abs(ratio(t.text, t.ground) / ratio(base.text, base.ground) - 1) < .15f) } }
    @Test fun everyPictureIsThere() { for (c in Hues.keys) for (r in listOf(true, false)) for (d in listOf(true, false)) for (l in listOf("panel", "compass", "glass", "drum", "drumglass", "window", "windowlit")) ctx.assets.open("skins/${Skin(r, d, c).art(l)}.webp").close() }
}
