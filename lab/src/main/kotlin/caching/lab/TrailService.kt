package caching.lab

import android.app.*
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.location.LocationListener
import android.location.LocationManager
import android.os.*
import caching.core.TrailReport
import caching.core.Trails
import java.io.File

/** The night log keeps times, GPS accuracy and battery only. It never stores a position. */
object Night {
    fun file(c: Context) = File(c.filesDir, "night.csv")
    fun report(lines: List<String>, now: Long): TrailReport? {
        val rows = lines.map { it.split(",") }.filter { it.size == 3 && it[1].toLongOrNull() != null }
        val start = rows.firstOrNull { it[0] == "START" } ?: return null
        val stop = rows.lastOrNull { it[0] == "STOP" }
        fun times(k: String) = rows.filter { it[0] == k }.map { it[1].toLong() }
        val levels = rows.filter { it[0] != "FIX" }.mapNotNull { it[2].toIntOrNull() }
        return Trails.report(start[1].toLong(), stop?.get(1)?.toLong() ?: now, times("FIX"), times("BEAT"), levels.firstOrNull(), levels.lastOrNull())
    }
}

class TrailService : Service() {
    private val handler = Handler(Looper.getMainLooper())
    private var lock: PowerManager.WakeLock? = null
    private val listener = LocationListener { log("FIX", it.accuracy.toInt()) }
    private val beat = object : Runnable { override fun run() { log("BEAT", battery()); handler.postDelayed(this, 60_000) } }
    private val locations get() = getSystemService(LocationManager::class.java)

    override fun onBind(intent: Intent?): IBinder? = null
    private fun battery() = getSystemService(BatteryManager::class.java).getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
    private fun log(kind: String, value: Int) = Night.file(this).appendText("$kind,${System.currentTimeMillis()},$value\n")

    @Suppress("MissingPermission", "WakelockTimeout")
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (running) return START_STICKY
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel("trail", "Trail recording", NotificationManager.IMPORTANCE_LOW))
        val open = PendingIntent.getActivity(this, 0, Intent(this, LabActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val note = Notification.Builder(this, "trail").setSmallIcon(R.drawable.icon).setContentTitle("Overnight GPS test running")
            .setContentText("Tap to open caChing Lab").setContentIntent(open).setOngoing(true).build()
        try {
            startForeground(1, note, ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION)
            locations.requestLocationUpdates(LocationManager.GPS_PROVIDER, 15_000L, 0f, listener, Looper.getMainLooper())
        } catch (e: Exception) { // Android can refuse a restart from the background; the gap will show in the report.
            log("REFUSED", 0); stopSelf(); return START_NOT_STICKY
        }
        if (intent == null) log("RESTART", battery())
        val f = Night.file(this); if (!f.exists() || f.length() == 0L) log("START", battery())
        lock = getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "caching:trail").apply { acquire() }
        running = true; handler.post(beat)
        return START_STICKY
    }
    override fun onDestroy() {
        handler.removeCallbacks(beat); locations.removeUpdates(listener); lock?.release(); lock = null; running = false
        super.onDestroy()
    }

    companion object {
        @Volatile var running = false; private set
        fun begin(c: Context) {
            Night.file(c).writeText("")
            val b = c.getSystemService(BatteryManager::class.java).getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
            Night.file(c).appendText("START,${System.currentTimeMillis()},$b\n")
            c.startForegroundService(Intent(c, TrailService::class.java))
        }
        fun end(c: Context) {
            val b = c.getSystemService(BatteryManager::class.java).getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
            Night.file(c).appendText("STOP,${System.currentTimeMillis()},$b\n"); c.stopService(Intent(c, TrailService::class.java))
        }
    }
}
