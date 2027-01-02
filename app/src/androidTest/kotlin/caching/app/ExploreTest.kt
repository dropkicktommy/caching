package caching.app

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.flow
import org.junit.*
import org.junit.Assert.*
import java.io.File
import caching.race.*
import caching.core.*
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
        assertEquals(1, OutingStore(File(dir, "o.json")).outings.value.count { it.foundAt > 0 }); ui.onNodeWithText("Find Another").performClick(); ui.onNodeWithText("Found").performScrollTo().assertExists(); tab("Profile"); ui.onNodeWithText(b.name).performScrollTo().assertExists() }
    private fun toLive(): OutingStore { val b = BuiltIns.all(ctx).first(); Gps.override = flow { var t = 1_000_000L; while (true) { emit(Fix(t, b.lat - .1, b.lon, 5f)); t += 1000; delay(200) } }; val s = open(); tab("Discover"); ui.onNodeWithContentDescription("View ${b.name}").performScrollTo().performClick(); ui.onNodeWithText("Humbly Accept").performClick(); ui.waitUntil(10_000) { s.outings.value.single().from.size == 2 }; return s }
    @Test fun pauseKeepsItAndQuitDropsIt() { val s = toLive(); val n = BuiltIns.all(ctx).first().name; ui.onNodeWithText("Stop").performClick(); ui.onNode(hasText("Pause") and hasClickAction()).performClick(); assertTrue(s.outings.value.single().paused)
        ui.onNodeWithText("Resume").performScrollTo().performClick(); ui.waitUntil(5000) { !s.outings.value.single().paused }; ui.onNodeWithText("Stop").performClick(); ui.onNodeWithText("Quit for Good").performScrollTo().performClick(); ui.onNodeWithText(n).assertDoesNotExist(); assertTrue(s.outings.value.isEmpty()) }
    @Test fun safetyKnowsTheNearestTownWithNoSignal() { toLive(); ui.onNodeWithText("Safety").performClick(); ui.waitUntil(20_000) { ui.onAllNodesWithText(", OH", substring = true).fetchSemanticsNodes().isNotEmpty() || ui.onAllNodesWithText(", KY", substring = true).fetchSemanticsNodes().isNotEmpty() }; ui.onNodeWithText("Back to Start").assertExists(); ui.onNodeWithText("Nearest Town").assertExists(); ui.onNodeWithText("Call 911").assertExists() }
    @Test fun theDimmerWorksAndIsRemembered() { val m = MeStore(File(dir, "m.json")); m.update { it.copy(welcomed = true, look = "Retro") }; ui.setContent { App(SpotStore(File(dir, "s.json")), m, OutingStore(File(dir, "o.json"))) }; ui.onNodeWithText("View").performScrollTo().performClick(); ui.onNodeWithText("Humbly Accept").performClick()
        fun glow() = ui.onNodeWithContentDescription("Radio compass", substring = true).captureToImage().let { val p = it.toPixelMap(); var t = 0f; for (x in 0 until it.width step 9) { val q = p[x, it.height * 9 / 10]; t += q.red + q.green }; t }
        val d = ui.onNodeWithContentDescription("Dial light"); d.performTouchInput { swipe(center, centerRight, 200) }; ui.waitForIdle(); val bright = glow(); assertTrue(m.me.value.lamp > .8f); d.performTouchInput { swipe(center, centerLeft, 200) }; ui.waitForIdle(); val low = glow(); assertTrue("$low then $bright", bright > low * 1.05f); assertTrue(MeStore(File(dir, "m.json")).me.value.lamp < .2f) }
    @Test fun dialWordsOnlyShowWhenSomeoneTurnsThemOn() { toLive(); Thread.sleep(500); ui.onNodeWithText("North, about", substring = true).assertDoesNotExist(); ui.onNodeWithContentDescription("Back").performClick(); tab("Profile"); ui.onNodeWithText("Settings").performScrollTo().performClick()
        ui.onNodeWithText("Words Under the Dials").assertDoesNotExist(); ui.onNodeWithText("Accessibility").performClick(); ui.onNodeWithText("Words Under the Dials").assertExists(); ui.onNodeWithContentDescription("Back").performClick(); tab("Quests"); ui.onNodeWithText("Exploring, no clock").performClick()
        ui.waitUntil(10_000) { ui.onAllNodesWithText("North, about", substring = true).fetchSemanticsNodes().isNotEmpty() } }

    private val marcus = Identity.create()
    private fun sent(): Pair<String, Stop> { val now = System.currentTimeMillis(); val p = Stop(39.05, -84.3); val s = Spot("a", "Quarry", p, 5f, Visit(List(31) { Fix(now - 86_400_000 + it * 1000L, p.lat, p.lon, 5f) }), Place.PUBLIC, "Walk", "0.4 mi on gravel", "Any hour", Details(kids = Answer.YES)); return Quests.link(marcus, Quests.create(QuestType.EXPLORE, "The Flat Rock", "Marcus", s, "Look left.", now, look = "A hawk"), now / 1000) to p }
    @Test fun aFriendsInviteOpensAsksWhoSentItAndFinishes() { val (link, p) = sent(); Gps.override = flow { var t = System.currentTimeMillis(); while (true) { emit(Fix(t, p.lat, p.lon, 5f)); t += 1000; delay(200) } }
        val o = OutingStore(File(dir, "o.json")); val m = MeStore(File(dir, "m.json")); m.update { it.copy(welcomed = true) }; val g = GotStore(File(dir, "g.json")); Mail.urls = listOf("ws://localhost:1/"); ui.setContent { App(SpotStore(File(dir, "s.json")), m, o, g, arriving = "New Spot just dropped.\n$link\nbye") }
        ui.onNodeWithText("First Invite from “Marcus”").assertExists(); ui.onNodeWithText("Humbly Accept").assertDoesNotExist(); ui.onNodeWithText("I Know Who Sent This").performClick(); ui.onNodeWithText("Tap for words").performScrollTo().performClick(); ui.onNodeWithText("0.4 mi on gravel").assertExists(); ui.onNodeWithText("Kids OK").assertExists(); ui.onNodeWithText("Toilets: not sure").assertExists(); ui.onNodeWithText("Humbly Accept").performClick()
        ui.onNodeWithContentDescription("Nickname").performTextInput("Dana"); ui.onNodeWithText("Save and Continue").performClick(); ui.waitUntil(20_000) { ui.onAllNodesWithText("Look left.").fetchSemanticsNodes().isNotEmpty() }
        val e = g.all.value.single().entry!!; assertTrue(e.found && e.yes); assertEquals("Dana", e.name) }
    @Test fun badInvitesSayWhy() { val m = Me(pubkey = "x"); val g = GotStore(File(dir, "g.json")); val (link, _) = sent(); fun why(t: String, me: Me = m, now: Long = System.currentTimeMillis()) = (receive(t, me, g, now) as Arrived.No).why
        assertTrue(why("hello").contains("no spotQuest invite")); assertTrue(why(link.dropLast(40)).contains("damaged") || why(link.dropLast(40)).contains("Signature")); assertTrue(why(link, m.copy(blocked = setOf(marcus.pubkey))).contains("blocked")); assertTrue(why(link, m.copy(pubkey = marcus.pubkey)).contains("your own")); assertTrue(why(link, now = System.currentTimeMillis() + 300L * 86_400_000).contains("over")); assertTrue(receive(link, m, g) is Arrived.Quest) }
    @Test fun aQuickRaceFromLobbyToWinning() { Mail.urls = listOf("ws://localhost:1/"); val b = BuiltIns.all(ctx).first { it.open == "any" }; val jo = Identity.create(); val m = MeStore(File(dir, "m.json")); m.update { it.copy(welcomed = true) }; m.save("Dana"); val o = OutingStore(File(dir, "o.json")); val n = NowStore(File(dir, "n.json"), m); var t = System.currentTimeMillis(); var at = Geo.away(b.lat, b.lon, 90.0, 3000.0)
        Gps.override = flow { while (true) { emit(Fix(t, at.first, at.second, 5f)); t += 1000; delay(200) } }; ui.setContent { App(SpotStore(File(dir, "s.json")), m, o, now = n) }; ui.onNodeWithText("Race Now").performClick(); ui.onNodeWithText("Start a Group").performClick(); ui.onNodeWithText("Pick a Spot and Start").assertIsNotEnabled()
        ui.onNodeWithText("Show Code").performClick(); ui.onNodeWithContentDescription("QR code").assertExists(); ui.onNodeWithContentDescription("Back").performClick()
        val room = n.game.value!!.room; val s = System.currentTimeMillis() / 1000; n.change { it.copy(notes = it.notes + Now.open(Now.seal(jo, room, NowNote(NowType.JOIN, "Jo"), s), room)!!) }; ui.waitUntil(20_000) { ui.onAllNodes(hasText("Pick a Spot and Start") and isEnabled()).fetchSemanticsNodes().isNotEmpty() }
        n.post(NowNote(NowType.START, pick = b.id, decoys = Decoys.plan(b.stop), startAt = System.currentTimeMillis() + 1000)); ui.waitUntil(20_000) { ui.onAllNodesWithText("Elapsed").fetchSemanticsNodes().isNotEmpty() }; ui.onNodeWithText(b.name).assertDoesNotExist()
        at = b.lat to b.lon; t = System.currentTimeMillis() + 2000; ui.waitUntil(20_000) { ui.onAllNodesWithText("You Won").fetchSemanticsNodes().isNotEmpty() }; assertEquals(1, o.outings.value.count { it.foundAt > 0 }); ui.onNodeWithText("Jo").assertExists(); ui.onNodeWithText("Done").performClick(); assertNull(n.game.value) }
    @Test fun aFakeLocationNeverArrives() { val b = BuiltIns.all(ctx).first(); Gps.override = walk(mock = true); val store = open(); tab("Discover"); ui.onNodeWithContentDescription("View ${b.name}").performScrollTo().performClick(); ui.onNodeWithText("Humbly Accept").performClick()
        ui.waitUntil(10_000) { ui.onAllNodesWithText("Turn off the fake-location app").fetchSemanticsNodes().isNotEmpty() }; Thread.sleep(6000); ui.waitForIdle(); assertEquals(0L, store.outings.value.single().foundAt) }
    @Test fun everyColorKeepsItsContrast() { fun ratio(a: Color, b: Color): Float { val x = a.luminance(); val y = b.luminance(); return (maxOf(x, y) + .05f) / (minOf(x, y) + .05f) }
        for ((n, h) in Hues) for (base in listOf(Dark, Light)) { val t = base.turned(h); assertTrue("$n text", ratio(t.text, t.ground) > 7); assertTrue("$n soft ${ratio(t.soft, t.card)}", ratio(t.soft, t.card) > 4.5f); assertTrue("$n accent", ratio(t.accent, t.ground) > 4.5f); assertTrue("$n alert ${ratio(t.alert, t.card)}", ratio(t.alert, t.card) > 4.5f); assertEquals(base.accent, t.accent); assertTrue(abs(ratio(t.text, t.ground) / ratio(base.text, base.ground) - 1) < .15f) } }
    @Test fun everyPictureIsThere() { for (c in Hues.keys) for (r in listOf(true, false)) for (d in listOf(true, false)) for (l in listOf("panel", "compass", "glass", "drum", "drumglass", "window", "windowlit") + if (r) listOf("compassoff", "drumoff", "windowoff") else emptyList()) ctx.assets.open("skins/${Skin(r, d, c).art(l)}.webp").close() }
}
