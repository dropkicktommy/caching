package caching.lab

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.*
import android.provider.Settings
import android.view.WindowInsets
import android.view.WindowManager
import android.widget.*
import caching.core.*
import okhttp3.OkHttpClient
import java.util.Locale
import java.util.concurrent.TimeUnit

class LabActivity : Activity() {
    private val ui = Handler(Looper.getMainLooper())
    private val me by lazy { Identity.create() }
    private lateinit var linkCard: TextView
    private lateinit var linkText: TextView
    private lateinit var relayText: TextView
    private lateinit var nightText: TextView
    private lateinit var relayButton: Button
    private lateinit var nightButton: Button
    private lateinit var code: EditText
    private var testers = listOf<RelayTester>()
    private var solo = false
    private var sent = 0
    private var testing = false
    private var firstOpen = true
    private var nextLink = 0
    private val prefs by lazy { getSharedPreferences("lab", MODE_PRIVATE) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val pad = (20 * resources.displayMetrics.density).toInt()
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(pad, pad, pad, pad) }
        fun head(t: String) = col.addView(TextView(this).apply { text = t; textSize = 22f; setPadding(0, pad, 0, pad / 3); isAccessibilityHeading = true })
        fun text(t: String) = TextView(this).apply { text = t; textSize = 16f; setTextIsSelectable(true); col.addView(this) }
        fun button(t: String, f: () -> Unit) = Button(this).apply { text = t; isAllCaps = false; setOnClickListener { f() }; col.addView(this) }

        linkCard = text("").apply { textSize = 20f }
        head("Relay Test")
        text("Takes 10 minutes with this screen open. For two phones, type the same code on both and start both.")
        code = EditText(this).apply { hint = "Shared code, or blank for this phone alone"; col.addView(this) }
        relayButton = button("Start Relay Test") { if (testing) stopRelay() else startRelay() }
        relayText = text(prefs.getString("relay", "Not run yet")!!)
        head("Link Test")
        text("First tap Allow Links, choose Add link, and tick dropkicktommy.github.io. Then text yourself or a friend each link and tap it.")
        button("Allow Links") { startActivity(Intent(Settings.ACTION_APP_OPEN_BY_DEFAULT_SETTINGS, Uri.parse("package:$packageName"))) }
        button("Send Next Link") { sendLink() }
        linkText = text("")
        head("Overnight GPS Test")
        text("Start it, lock the phone, and leave it for at least 8 hours, unplugged and near a window. Positions are not saved.")
        nightButton = button("Start Overnight Test") { toggleNight() }
        nightText = text("")
        head("Report")
        button("Share Report") { startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, report()), null)) }

        val scroll = ScrollView(this).apply { addView(col) }
        scroll.setOnApplyWindowInsetsListener { v, i ->
            val b = i.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.ime()); v.setPadding(b.left, b.top, b.right, b.bottom); i
        }
        setContentView(scroll)
        if (savedInstanceState == null) openLink(intent)
        refresh()
    }
    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); setIntent(intent); openLink(intent) }
    override fun onResume() { super.onResume(); refresh() }
    override fun onDestroy() { if (testing) stopRelay(); super.onDestroy() }

    private fun openLink(i: Intent?) {
        val u = i?.data?.toString() ?: return
        val how = if (firstOpen) "app was closed" else "app was open"; firstOpen = false
        val r = Links.read(u); val d = LinkRouter(me.pubkey).open(r)
        linkCard.text = if (r is LinkResult.Ok) "Opened: ${d.screen.title}\n($how)" else "Link problem: ${d.note}"
        if (r is LinkResult.Ok) prefs.edit().putStringSet("opened", opened() + "${r.message.type.name} ($how)").apply()
        else prefs.edit().putInt("badLinks", prefs.getInt("badLinks", 0) + 1).apply()
        refresh()
    }
    private fun opened(): Set<String> = prefs.getStringSet("opened", emptySet())!!.toSet()

    private fun sendLink() {
        val types = MessageType.entries; val t = types[nextLink % types.size]; nextLink++
        val body = if (t == MessageType.RESULT) {
            val fake = List(100) { Fix(1_800_000_000_000 + it * 600_000L, 10.0 + it * .013, 20.0 - it * .021, 8f) }
            """{"race":"Test Race","time":61591,"trail":"${Trails.pack(fake)}"}"""
        } else """{"race":"Test Race"}"""
        val link = Links.create(me, t, "00112233445566ff", null, body, System.currentTimeMillis() / 1000)
        startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, "caChing test, should open ${t.screen.title}: $link"), null))
    }

    private fun startRelay() {
        val typed = code.text.toString().trim(); solo = typed.isEmpty()
        val room = if (solo) me.pubkey else typed.uppercase(Locale.US)
        val http = OkHttpClient.Builder().pingInterval(20, TimeUnit.SECONDS).build()
        testers = List(if (solo) 2 else 1) { RelayTester(RELAYS, http, if (it == 0) me else Identity.create(), room) }
        testers.forEach { it.start() }
        sent = 0; testing = true; window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON); relayButton.text = "Stop Relay Test"
        ui.postDelayed(tick, 5000)
    }
    private val tick = object : Runnable {
        override fun run() {
            // With two phones, wait until the other one is heard so its late start doesn't count as loss.
            val ready = solo || testers[0].others.isNotEmpty()
            if (sent < PINGS && ready) testers[0].ping(sent++) else if (!ready) testers[0].ping(-1)
            showRelay()
            val s = testers[0].stats()
            // Two phones: keep answering after finishing, so the other phone's score is fair.
            if (solo && sent == PINGS && s.sent >= PINGS) stopRelay() else ui.postDelayed(this, 5000)
        }
    }
    private fun showRelay() {
        val s = testers[0].stats()
        val t = buildString {
            append(if (solo) "One phone" else "Two phones, heard ${testers[0].others.size} other").append('\n')
            append("Sent $sent of $PINGS, answered in time: ${"%.1f".format(Locale.US, s.onTimePercent)}%\n")
            append("Round trip: typical ${s.medianMs} ms, slowest 1% ${s.p99Ms} ms, worst ${s.worstMs} ms\n")
            testers[0].status().forEach { append("${it.url.removePrefix("wss://")}: ${if (it.connected) "connected" else "not connected"}, accepted ${it.accepted}, refused ${it.refused} ${it.lastReason}\n") }
            if (sent == PINGS && s.sent >= PINGS) append(if (s.onTimePercent >= 99) "PASS" else "FAIL").append(if (solo) "" else "\nKeep this open until the other phone finishes too.")
        }
        relayText.text = t; prefs.edit().putString("relay", t).apply()
    }
    private fun stopRelay() {
        showRelay(); testing = false; ui.removeCallbacks(tick); testers.forEach { it.stop() }
        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON); relayButton.text = "Start Relay Test"
    }

    private fun toggleNight() {
        if (TrailService.running) { TrailService.end(this); nightButton.postDelayed(::refresh, 500); return }
        if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            val p = mutableListOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
            if (Build.VERSION.SDK_INT >= 33) p += Manifest.permission.POST_NOTIFICATIONS
            requestPermissions(p.toTypedArray(), 1); return
        }
        TrailService.begin(this); nightButton.postDelayed(::refresh, 500)
    }
    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED) toggleNight()
        else nightText.text = "Precise location is needed for this test."
    }

    private fun night(): String {
        val f = Night.file(this); if (!f.exists()) return "Not run yet"
        val r = Night.report(f.readLines(), System.currentTimeMillis()) ?: return "Not run yet"
        fun n(d: Double) = "%.1f".format(Locale.US, d)
        return "${n(r.hours)} hours, ${r.fixes} GPS fixes\nLongest time without GPS: ${n(r.longestFixGapMin)} min\nLongest time app was stopped: ${n(r.longestBeatGapMin)} min\n" +
            "Battery used per hour: ${r.batteryPerHour?.let(::n) ?: "unknown"}%\n" + if (r.passed) "PASS" else if (TrailService.running) "Running" else "Not passed: needs 8 hours with no gap over 5 min"
    }
    private fun refresh() {
        nightText.text = night(); nightButton.text = if (TrailService.running) "Stop Overnight Test" else "Start Overnight Test"
        val types = opened().map { it.substringBefore(" ") }.toSet().size
        linkText.text = "Next: ${MessageType.entries[nextLink % MessageType.entries.size].screen.title}\n$types of ${MessageType.entries.size} link types opened, ${prefs.getInt("badLinks", 0)} problems"
    }
    fun report() = "caChing Lab $VERSION\n${Build.MANUFACTURER} ${Build.MODEL}, Android ${Build.VERSION.RELEASE}\n\nRELAY\n${relayText.text}\n\nLINKS\n${linkText.text}\n${opened().sorted().joinToString("\n")}\n\nOVERNIGHT GPS\n${night()}"

    companion object {
        const val VERSION = "phase0-1"
        const val PINGS = 120
        val RELAYS = listOf("wss://relay.damus.io", "wss://nos.lol", "wss://relay.primal.net")
    }
}
