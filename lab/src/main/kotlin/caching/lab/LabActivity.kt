package caching.lab

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.verify.domain.DomainVerificationManager
import android.content.pm.verify.domain.DomainVerificationUserState
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.media.RingtoneManager
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.*
import android.provider.Settings
import android.view.View
import android.view.WindowInsets
import android.view.WindowManager
import android.widget.*
import caching.core.*
import okhttp3.OkHttpClient
import java.util.Locale
import java.util.concurrent.TimeUnit

/** Walks a tester through three checks, one button at a time. */
class LabActivity : Activity() {
    private val ui = Handler(Looper.getMainLooper())
    private val prefs by lazy { getSharedPreferences("lab2", MODE_PRIVATE) }
    private lateinit var step: TextView
    private lateinit var title: TextView
    private lateinit var body: TextView
    private lateinit var bar: ProgressBar
    private lateinit var status: TextView
    private lateinit var card: TextView
    private lateinit var main: Button
    private lateinit var other: Button
    private var action = {}
    private var otherAction = {}
    private var firstOpen = true

    private var testers = listOf<RelayTester>()
    private var sent = 0
    private var testing = false
    private var network = ""
    private val networks = mutableListOf<String>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        fun dp(n: Int) = (n * resources.displayMetrics.density).toInt()
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(24), dp(24), dp(24), dp(24)) }
        fun text(size: Float, bold: Boolean = false, below: Int = 12) = TextView(this).apply { textSize = size; if (bold) typeface = Typeface.DEFAULT_BOLD
            col.addView(this, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(below) }) }
        fun button(gold: Boolean) = Button(this).apply { isAllCaps = false; textSize = 18f; minHeight = dp(60)
            if (gold) { backgroundTintList = ColorStateList.valueOf(Color.rgb(255, 201, 60)); setTextColor(Color.rgb(24, 18, 43)) }
            col.addView(this, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(8) }) }
        step = text(16f, below = 4); title = text(32f, true).apply { isAccessibilityHeading = true }; body = text(18f, below = 20)
        bar = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply { max = PINGS; col.addView(this, LinearLayout.LayoutParams(-1, dp(12)).apply { bottomMargin = dp(16) }) }
        status = text(18f, below = 24); main = button(true); other = button(false); card = text(16f)
        main.setOnClickListener { action() }; other.setOnClickListener { otherAction() }
        val scroll = ScrollView(this).apply { addView(col) }
        scroll.setOnApplyWindowInsetsListener { v, i -> val b = i.getInsets(WindowInsets.Type.systemBars()); v.setPadding(b.left, b.top, b.right, b.bottom); i }
        setContentView(scroll)
        getSystemService(ConnectivityManager::class.java).registerDefaultNetworkCallback(watcher)
        if (savedInstanceState == null) openLink(intent)
        show()
    }
    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); setIntent(intent); openLink(intent); show() }
    override fun onResume() { super.onResume(); show() }
    override fun onDestroy() { if (testing) stopRelay(false); getSystemService(ConnectivityManager::class.java).unregisterNetworkCallback(watcher); ui.removeCallbacksAndMessages(null); super.onDestroy() }

    // Steps
    private var at: Int get() = prefs.getInt("step", 0); set(v) = prefs.edit().putInt("step", v).apply()
    private fun next() { at += 1; show() }
    private fun screen(n: Int, name: String, text: String, state: String, button: String, act: () -> Unit, second: String? = "Skip This Step", secondAct: () -> Unit = { next() }) {
        step.text = if (n < 4) "Step $n of 3" else "All Steps"; title.text = name; body.text = text; status.text = state; main.text = button; action = act
        other.visibility = if (second == null) View.GONE else View.VISIBLE; other.text = second; otherAction = secondAct
        bar.visibility = if (n == 1 && testing) View.VISIBLE else View.GONE
    }
    private fun show(): Unit = when (at) {
        0 -> showRelay()
        1 -> showLinks()
        2 -> showNight()
        else -> screen(4, "Finished", "Tap Share Report, then send it to yourself and paste it into the Claude chat.", report(), "Share Report", { share(report()) }, "Start Over",
            { AlertDialog.Builder(this).setMessage("Clear these results and start over?").setPositiveButton("Clear") { _, _ -> prefs.edit().clear().apply(); Night.file(this).delete(); show() }.setNegativeButton("Cancel", null).show() })
    }
    private fun share(t: String) = startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, t), null))

    // Step 1: relays, while the phone changes networks
    private val watcher = object : ConnectivityManager.NetworkCallback() {
        override fun onCapabilitiesChanged(n: Network, c: NetworkCapabilities) {
            val name = when { c.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"; c.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "cellular"; else -> "other" }
            ui.post { if (name != network) { network = name; if (testing) { networks += "$name at message $sent"; testers.forEach { it.networkChanged() }; showRelay() } } }
        }
        override fun onLost(n: Network) { ui.post { network = "" } }
    }
    private fun showRelay() {
        val done = prefs.getString("relay", null)
        if (!testing) {
            if (done != null) screen(1, "Connection Test", "Done. On to the next step.", done, "Next Step", ::next, "Run Again", ::startRelay)
            else screen(1, "Connection Test", "Takes 10 minutes. Start on Wi-Fi and keep this screen open.\n\nHalfway through, the phone will chime and ask you to turn Wi-Fi off.", "", "Start", ::startRelay)
            return
        }
        val s = testers[0].stats(); bar.progress = sent
        val swap = sent >= SWITCH_AT && networks.size < 2
        screen(1, "Connection Test",
            if (swap) (if (network == "cellular") "Turn Wi-Fi ON now." else "Turn Wi-Fi OFF now.") else if (networks.size >= 2) "Network change seen. Keep this screen open until the end." else "Running. Keep this screen open.",
            "$sent of $PINGS messages sent\n${s.answered} answered so far", if (swap) "Open Wi-Fi Settings" else "Stop",
            { if (swap) startActivity(Intent(Settings.Panel.ACTION_INTERNET_CONNECTIVITY)) else { stopRelay(false); show() } }, null)
    }
    private fun startRelay(): Unit {
        val http = OkHttpClient.Builder().pingInterval(20, TimeUnit.SECONDS).build(); val room = Identity.create().pubkey
        testers = List(2) { RelayTester(RELAYS, http, Identity.create(), room) }; testers.forEach { it.start() }
        sent = 0; networks.clear(); networks += "${network.ifEmpty { "unknown" }} at start"; testing = true
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON); showRelay(); ui.postDelayed(tick, 6000)
    }
    private val tick = object : Runnable {
        override fun run() {
            if (sent < PINGS) testers[0].ping(sent++)
            if (sent == SWITCH_AT) try { RingtoneManager.getRingtone(this@LabActivity, RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION))?.play() } catch (_: Exception) {}
            if (sent == PINGS && testers[0].stats().sent >= PINGS) { stopRelay(true); show() } else { if (at == 0) showRelay(); ui.postDelayed(this, 6000) }
        }
    }
    private fun stopRelay(finished: Boolean) {
        testing = false; ui.removeCallbacks(tick); val s = testers[0].stats()
        if (finished) {
            val ok = s.onTimePercent >= 99 && networks.size >= 2
            prefs.edit().putString("relay", buildString {
                append(if (ok) "PASS\n" else if (networks.size < 2) "Not complete: the network never changed\n" else "FAIL\n")
                append("${"%.0f".format(Locale.US, s.onTimePercent)}% answered in time\nTypical ${s.medianMs} ms, worst ${s.worstMs} ms\nNetworks: ${networks.joinToString(", ")}")
                testers[0].status().forEach { append("\n${it.url.removePrefix("wss://")}: accepted ${it.accepted}, refused ${it.refused} ${it.lastReason}") }
            }).apply()
        }
        testers.forEach { it.stop() }; window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }

    // Step 2: links in a real text message
    private fun linksAllowed(): Boolean = try {
        getSystemService(DomainVerificationManager::class.java).getDomainVerificationUserState(packageName)?.hostToStateMap?.get(Links.HOST).let {
            it == DomainVerificationUserState.DOMAIN_STATE_SELECTED || it == DomainVerificationUserState.DOMAIN_STATE_VERIFIED }
    } catch (e: Exception) { false }
    private fun opened(): Set<String> = prefs.getStringSet("opened", emptySet())!!.toSet()
    private fun linkLines() = LINKS.joinToString("\n") { t -> "${if (opened().any { it.startsWith(t.name) }) "✓" else "○"} ${t.screen.title}" }
    private fun showLinks() {
        val left = LINKS.count { t -> opened().none { it.startsWith(t.name) } }
        when {
            left == 0 -> screen(2, "Link Test", "Done. On to the next step.", "PASS\n" + linkLines(), "Next Step", ::next, null)
            !linksAllowed() -> screen(2, "Link Test", "First, let this app open its own links.\n\n1. Tap the button\n2. Tap Add link\n3. Tick ${Links.HOST} and tap Add\n4. Come back here", "", "Allow Links",
                { startActivity(Intent(Settings.ACTION_APP_OPEN_BY_DEFAULT_SETTINGS, Uri.parse("package:$packageName"))) })
            else -> screen(2, "Link Test", "Tap the button, choose your texting app, and send the message to yourself.\n\nThen tap each of the 3 links in the text. Each one should bring you back here.", linkLines(), "Send Myself the Text", ::sendLinks)
        }
    }
    private fun sendLinks() {
        val me = Identity.create()
        val trail = Trails.pack(List(100) { Fix(1_800_000_000_000 + it * 600_000L, 10.0 + it * .013, 20.0 - it * .021, 8f) })
        share(LINKS.mapIndexed { i, t ->
            val b = if (t == MessageType.RESULT) """{"race":"Test Race","time":61591,"trail":"$trail"}""" else """{"race":"Test Race"}"""
            "Link ${i + 1}: " + Links.create(me, t, "00112233445566ff", null, b, System.currentTimeMillis() / 1000)
        }.joinToString("\n\n"))
    }
    private fun openLink(i: Intent?) {
        val u = i?.data?.toString() ?: return
        val how = if (firstOpen) "app was closed" else "app was open"; firstOpen = false
        val r = Links.read(u); val d = LinkRouter("").open(r)
        card.text = if (r is LinkResult.Ok) "Opened: ${d.screen.title}\n($how)" else "Link problem: ${d.note}"
        if (r is LinkResult.Ok) prefs.edit().putStringSet("opened", opened() + "${r.message.type.name} ($how)").apply()
        else prefs.edit().putInt("badLinks", prefs.getInt("badLinks", 0) + 1).apply()
    }

    // Step 3: overnight
    private fun showNight() {
        val r = Night.file(this).takeIf { it.exists() }?.let { Night.report(it.readLines(), System.currentTimeMillis()) }
        when {
            TrailService.running -> screen(3, "Overnight Test", "Recording. Lock the phone and leave it unplugged near a window.\n\nIn the morning, after 8 hours or more, open this app and tap Stop.", night(), "Stop",
                { if ((r?.hours ?: 0.0) >= 8) endNight() else AlertDialog.Builder(this).setMessage("It hasn't been 8 hours yet. Stop anyway?").setPositiveButton("Stop") { _, _ -> endNight() }.setNegativeButton("Keep Going", null).show() }, null)
            r != null -> screen(3, "Overnight Test", if (r.passed) "Done." else "This run didn't pass. You can still share the report.", night(), "Next Step", ::next, "Run Again", ::startNight)
            else -> screen(3, "Overnight Test", "Do this at bedtime.\n\n1. Charge the phone above 60%, then unplug it\n2. Tap Start and allow precise location\n3. Lock the phone and leave it near a window\n\nIt records times only, never where you are.", "", "Start", ::startNight)
        }
    }
    private fun endNight() { TrailService.end(this); ui.postDelayed(::show, 700) }
    private fun startNight() {
        if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            val p = mutableListOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
            if (Build.VERSION.SDK_INT >= 33) p += Manifest.permission.POST_NOTIFICATIONS
            requestPermissions(p.toTypedArray(), 1); return
        }
        TrailService.begin(this); ui.postDelayed(::show, 700)
    }
    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED) startNight()
        else status.text = "Precise location is needed. If Android no longer asks, allow it in Settings > Apps > caChing Lab."
    }
    private fun night(): String {
        val r = Night.file(this).takeIf { it.exists() }?.let { Night.report(it.readLines(), System.currentTimeMillis()) } ?: return "Not run"
        fun n(d: Double) = "%.1f".format(Locale.US, d)
        return (if (TrailService.running) "" else if (r.passed) "PASS\n" else "Not passed\n") + "${n(r.hours)} hours, ${r.fixes} GPS fixes\nLongest time without GPS: ${n(r.longestFixGapMin)} min\n" +
            "Longest time app was stopped: ${n(r.longestBeatGapMin)} min\nBattery used per hour: ${r.batteryPerHour?.let(::n) ?: "unknown"}%"
    }

    fun report() = "caChing Lab $VERSION\n${Build.MANUFACTURER} ${Build.MODEL}, Android ${Build.VERSION.RELEASE}\n\nCONNECTION\n${prefs.getString("relay", "Not run")}\n\nLINKS\n${linkLines()}\n" +
        "${opened().sorted().joinToString("\n")}\nProblems: ${prefs.getInt("badLinks", 0)}\n\nOVERNIGHT GPS\n${night()}"

    companion object {
        const val VERSION = "phase0-2"
        const val PINGS = 100
        const val SWITCH_AT = 50
        val LINKS = listOf(MessageType.RACE_INVITE, MessageType.START_KEY, MessageType.RESULT)
        val RELAYS = listOf("wss://relay.damus.io", "wss://nos.lol", "wss://relay.primal.net")
    }
}
