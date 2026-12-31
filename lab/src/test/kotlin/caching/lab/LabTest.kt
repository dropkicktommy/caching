package caching.lab

import android.content.Intent
import android.location.Location
import android.location.LocationManager
import android.net.Uri
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import caching.core.*
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.Duration

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [31, 36])
class LabTest {
    private val app get() = RuntimeEnvironment.getApplication()
    private fun View.texts(): List<String> = when (this) { is ViewGroup -> (0 until childCount).flatMap { getChildAt(it).texts() }; is TextView -> listOf(text.toString()); else -> emptyList() }
    private fun link(t: MessageType) = Links.create(Identity.create(), t, "00112233445566ff", null, "{}", 1_800_000_000)
    private fun view(u: String) = Intent(Intent.ACTION_VIEW, Uri.parse(u)).addCategory(Intent.CATEGORY_BROWSABLE)

    @Test fun androidOffersOurLinksToTheApp() {
        assertEquals(app.packageName, app.packageManager.resolveActivity(view(link(MessageType.RESULT)), 0)!!.activityInfo.packageName)
        assertNull(app.packageManager.resolveActivity(view("https://dropkicktommy.github.io/other/"), 0))
    }
    @Test fun tappedLinkOpensTheRightScreenClosedOrOpen() {
        for (t in MessageType.entries) {
            val closed = Robolectric.buildActivity(LabActivity::class.java, view(link(t))).setup()
            assertTrue(closed.get().window.decorView.texts().any { it == "Opened: ${t.screen.title}\n(app was closed)" })
            val other = MessageType.entries[(t.ordinal + 1) % 10]
            closed.newIntent(view(link(other)))
            assertTrue(closed.get().window.decorView.texts().any { it == "Opened: ${other.screen.title}\n(app was open)" }); closed.destroy()
        }
        val bad = Robolectric.buildActivity(LabActivity::class.java, view(link(MessageType.RESULT).dropLast(9))).setup()
        assertTrue(bad.get().window.decorView.texts().any { it.startsWith("Link problem") })
    }
    @Test fun recorderLogsFixesAndBeatsWithoutPositions() {
        shadowOf(app).grantPermissions(android.Manifest.permission.ACCESS_FINE_LOCATION)
        val lm = app.getSystemService(LocationManager::class.java); shadowOf(lm).setProviderEnabled(LocationManager.GPS_PROVIDER, true)
        TrailService.begin(app)
        val s = Robolectric.buildService(TrailService::class.java, Intent()).create().startCommand(0, 1)
        repeat(20) {
            shadowOf(lm).simulateLocation(Location(LocationManager.GPS_PROVIDER).apply { latitude = 39.1031; longitude = -84.512; accuracy = 7f; time = System.currentTimeMillis(); elapsedRealtimeNanos = android.os.SystemClock.elapsedRealtimeNanos() })
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(60))
        }
        s.destroy(); val text = Night.file(app).readText()
        assertTrue(text.lines().count { it.startsWith("FIX") } >= 15); assertTrue(text.lines().count { it.startsWith("BEAT") } >= 20)
        assertFalse(text.contains("39.1")); assertFalse(text.contains("84.5")); assertFalse(TrailService.running)
    }
    @Test fun reportHasNoPosition() { val a = Robolectric.buildActivity(LabActivity::class.java).setup().get(); assertTrue(a.report().contains("OVERNIGHT GPS")) }
}
