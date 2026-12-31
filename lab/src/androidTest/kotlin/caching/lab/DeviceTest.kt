package caching.lab

import android.content.Intent
import android.net.Uri
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import caching.core.*
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

/** Runs on a real emulator: proves the signing library loads and tapped links reach the right screen. */
@RunWith(AndroidJUnit4::class)
class DeviceTest {
    private val ins = InstrumentationRegistry.getInstrumentation()
    private fun View.texts(): List<String> = when (this) { is ViewGroup -> (0 until childCount).flatMap { getChildAt(it).texts() }; is TextView -> listOf(text.toString()); else -> emptyList() }

    @Test fun signingWorksOnAndroid() { val m = Identity.create().sign(4913, emptyList(), "x", 1); assertTrue(m.isValid()); assertFalse(m.copy(content = "y").isValid()) }
    @Test fun everyLinkOpensItsScreen() = MessageType.entries.forEach { t ->
        val u = Links.create(Identity.create(), t, "00112233445566ff", null, "{}", 1_800_000_000)
        val a = ins.startActivitySync(Intent(Intent.ACTION_VIEW, Uri.parse(u)).setPackage(ins.targetContext.packageName).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        ins.runOnMainSync { assertTrue(a.window.decorView.texts().any { it.startsWith("Opened: ${t.screen.title}") }); a.finish() }
        ins.waitForIdleSync()
    }
}
