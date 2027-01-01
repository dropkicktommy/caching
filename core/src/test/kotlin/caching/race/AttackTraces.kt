package caching.race

import caching.core.Fix
import caching.core.Geo
import java.io.File
import java.security.SecureRandom
import java.util.Random
import kotlin.math.*

/** Writes what a racer could copy from their own screen and GPS, for an attacker to work on. The answers go to standard output, to be sealed. */
fun main(args: Array<String>) {
    val out = File(args[0]).apply { mkdirs() }; val solo = args[1].toInt(); val teams = args[2].toInt(); val rnd = SecureRandom()
    println("case,lat,lon,miles_left,decoy_error_miles")
    for (c in 0 until solo + teams) {
        val team = c >= solo; val name = (if (team) "team" else "solo") + "%02d".format(if (team) c - solo else c)
        val finish = Stop(30 + rnd.nextDouble() * 15, -118 + rnd.nextDouble() * 40); val decoys = Decoys.plan(finish)
        val left = exp(ln(1.6) + rnd.nextDouble() * (ln(300.0) - ln(1.6))); var end = 0.0; var miss = Double.MAX_VALUE
        File(out, "$name.csv").bufferedWriter().use { w -> w.write("racer,seconds,lat,lon,card_deg,needle_deg,drum_miles\n")
            for (r in 0 until if (team) 4 else 1) {
                val begin = left * (1.6 + rnd.nextDouble() * 3); var (lat, lon) = Geo.away(finish.lat, finish.lon, rnd.nextDouble() * 360, begin * Geo.MILE)
                val p = Pointer(decoys, finish); val mps = if (begin > 15) 28.0 else 8.0; val every = 10
                var n = p.aim(Fix(0, lat, lon, 5f)); var heading = n.bearing; var wander = 0.0
                val needle = WornNeedle(0f); val card = WornNeedle((-heading).toFloat(), 1.5f, quick = 3f, damping = .6f); val drum = WornNeedle(ln(n.meters / Geo.MILE).toFloat(), .012f, round = false, damping = .6f)
                var t = 0
                while (true) {
                    val real = Geo.meters(lat, lon, finish.lat, finish.lon) / Geo.MILE
                    if (real <= left * (if (r == 0) 1.0 else 1 + rnd.nextDouble()) || t > 400_000) { if (r == 0) end = real; break }
                    n = p.aim(Fix(0, lat, lon, 5f)); wander += -wander * .01 + rnd.nextGaussian() * 4; heading = n.bearing + wander
                    repeat(30) { card.step((-heading).toFloat(), 1 / 30f); needle.step((n.bearing - heading).toFloat(), 1 / 30f, if (p.close) 1f else 0f); drum.step(ln(n.meters / Geo.MILE).toFloat(), 1 / 30f) }
                    if (t % every == 0) w.write("$r,$t,%.6f,%.6f,%.2f,%.2f,%.4f\n".format(lat, lon, ((card.at % 360) + 360) % 360, ((needle.at % 360) + 360) % 360, exp(drum.at)))
                    val go = Geo.away(lat, lon, heading, mps); lat = go.first; lon = go.second; t++
                }
                // What the attacker would get by finding the decoy perfectly
                val reach = decoys.firstOrNull { Geo.meters(lat, lon, it.lat, it.lon) / Geo.MILE >= it.reach / 2 }
                miss = min(miss, if (reach == null) 0.0 else Geo.meters(reach.lat, reach.lon, finish.lat, finish.lon) / Geo.MILE)
            } }
        println("$name,${finish.lat},${finish.lon},$end,$miss")
    }
}
