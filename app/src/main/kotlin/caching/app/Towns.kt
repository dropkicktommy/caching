package caching.app

import android.content.Context
import android.telephony.TelephonyManager
import caching.core.Fix
import caching.core.Geo
import caching.race.Spoken
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.zip.GZIPInputStream
import kotlin.math.abs
import kotlin.math.cos

/** The nearest town, from a list inside the app, so it works with no signal. Names are from GeoNames. */
class Town(val name: String, val lat: Double, val lon: Double, val country: String, val meters: Double, private val bearing: Double) {
    /** "Near Batavia, OH" or "4 mi northeast of Batavia, OH" */
    val words get() = (meters / Geo.MILE).let { m -> if (m < 1.5) "Near $name" else "${Math.round(m)} mi ${Spoken.compass(bearing)} of $name" }
    companion object {
        suspend fun near(ctx: Context, f: Fix): Town? = withContext(Dispatchers.IO) { try { var best: Town? = null; val shrink = cos(Math.toRadians(f.lat)).coerceAtLeast(.05)
            GZIPInputStream(ctx.assets.open("towns.bin")).bufferedReader().useLines { lines -> for (l in lines) { val a = l.indexOf('\t'); val la = l.substring(0, a).toInt() / 1e4; val reach = (best?.meters ?: 300_000.0) / 110_000
                if (la < f.lat - reach) continue; if (la > f.lat + reach) break
                val p = l.split('\t'); val lo = p[1].toInt() / 1e4; if (abs((lo - f.lon + 540) % 360 - 180) * shrink > reach) continue
                val m = Geo.meters(f.lat, f.lon, la, lo); if (m < (best?.meters ?: 300_000.0)) best = Town(if (p[3].isEmpty()) "${p[4]}, ${p[2]}" else "${p[4]}, ${p[3]}", la, lo, p[2], m, Geo.bearing(la, lo, f.lat, f.lon)) } }; best } catch (e: java.io.IOException) { null } }
        /** The number to call, from the phone network it's on, or else where it is. 112 reaches help from a mobile phone in most of the world. */
        fun emergency(ctx: Context, town: Town?): String { val here = try { ctx.getSystemService(TelephonyManager::class.java)?.networkCountryIso?.uppercase().orEmpty() } catch (e: Exception) { "" }.ifEmpty { town?.country ?: java.util.Locale.getDefault().country }
            return when (here) { "US", "CA", "MX", "PR", "VI", "GU", "AS", "MP", "JM", "BS", "BM", "KY", "CR", "PA", "DO", "PH" -> "911"; "GB" -> "999"; "AU" -> "000"; "NZ" -> "111"; "JP" -> "119"; else -> "112" } }
    }
}
