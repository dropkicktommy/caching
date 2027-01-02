package caching.race

import kotlinx.serialization.Serializable
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import kotlin.math.*

@Serializable enum class Answer(val text: String) { YES("Yes"), NO("No"), UNSURE("Not sure") }
@Serializable enum class Ground(val text: String) { PAVED("Paved"), EVEN("Even"), ROUGH("Rough"), STEEP("Steep"), UNSURE("Not sure") }
@Serializable enum class Slope(val text: String) { FLAT("Flat"), GENTLE("Gentle"), STEEP("Steep"), UNSURE("Not sure") }

/** What a person needs to know before they agree to go. Anything nobody answered stays "not sure", and nothing here says where the Spot is. */
@Serializable data class Details(
    val stretch: String = "", val ground: Ground = Ground.UNSURE,
    val parking: Answer = Answer.UNSURE, val toilets: Answer = Answer.UNSURE, val bus: Answer = Answer.UNSURE, val rv: Answer = Answer.UNSURE, val kids: Answer = Answer.UNSURE, val free: Answer = Answer.UNSURE,
    val firm: Answer = Answer.UNSURE, val steps: Answer = Answer.UNSURE, val gate: Answer = Answer.UNSURE, val van: Answer = Answer.UNSURE, val fitted: Answer = Answer.UNSURE, val slope: Slope = Slope.UNSURE,
    val access: String = "", val hazard: String = "",
) {
    /** "Last stretch: 0.4 mi on gravel, rough ground" */
    val way get() = listOf(stretch, if (ground == Ground.UNSURE) "" else ground.text.lowercase() + if (ground == Ground.PAVED) "" else " ground").filter { it.isNotBlank() }.joinToString(", ").ifEmpty { "Way in: not sure" }
    private fun list(a: Answer) = listOf(parking to "parking", toilets to "toilets", bus to "bus or train", kids to "kids OK", free to "free", rv to "RV space").filter { it.first == a }.map { it.second }
    /** Yes, no and not sure are told apart, because a missing answer isn't a no. */
    val sums get() = listOfNotNull(list(Answer.YES).join().ifEmpty { null }, list(Answer.NO).map { "no $it".replace("no kids OK", "not for kids").replace("no free", "costs money") }.join().ifEmpty { null }, list(Answer.UNSURE).ifEmpty { null }?.let { "Not sure: " + it.joinToString(", ") }).joinToString(". ")
    /** Never a badge, only what was answered. */
    val wheels: String get() { if (listOf(firm, steps, gate, van, fitted).all { it == Answer.UNSURE } && slope == Slope.UNSURE && access.isBlank()) return "Wheels: access unknown"
        val said = listOf(Triple(firm, "firm", "not firm"), Triple(steps, "has steps", "no steps"), Triple(gate, "gate fits", "narrow gate"), Triple(van, "van parking", "no van parking"), Triple(fitted, "accessible toilet", "no accessible toilet")).filter { it.first != Answer.UNSURE }.map { if (it.first == Answer.YES) it.second else it.third } + if (slope == Slope.UNSURE) emptyList() else listOf("${slope.text.lowercase()} slope")
        val open = listOf(firm to "surface", steps to "steps", gate to "gate", van to "van parking", fitted to "accessible toilet").filter { it.first == Answer.UNSURE }.map { it.second } + if (slope == Slope.UNSURE) listOf("slope") else emptyList()
        return "Wheels: " + listOf(said.joinToString(", "), if (open.isEmpty()) "" else (if (said.isEmpty()) "not sure: " else "Not sure: ") + open.joinToString(", "), access.trim().trimEnd('.')).filter { it.isNotEmpty() }.joinToString(". ") }
    /** Unknowns are left out of the filter, since silence reads as fine. */
    val rolls get() = firm == Answer.YES && steps == Answer.NO
    private fun List<String>.join() = joinToString(", ").replaceFirstChar(Char::uppercase)
}

/** When a built-in place can be visited: "any", "day", or days and hours such as "6,7@11-17" with Monday as 1. */
object Open {
    fun at(rule: String, lat: Double, lon: Double, time: Long, zone: ZoneId): Boolean = when (rule) {
        "any" -> true
        "day" -> sunHeight(lat, lon, time) > -4
        else -> try { val (days, hours) = rule.split("@"); val (a, b) = hours.split("-").map { it.toInt() }; val t = Instant.ofEpochMilli(time).atZone(zone); t.dayOfWeek.value in days.split(",").map { it.toInt() } && t.hour in a until b } catch (e: Exception) { false }
    }
    /** True only if it's open now and still will be after the time it takes to get there. */
    fun throughout(rule: String, lat: Double, lon: Double, from: Long, ms: Long, zone: ZoneId) = (0..4).all { at(rule, lat, lon, from + ms * it / 4, zone) }
    /** The sun's height above the horizon in degrees, good to about half a degree. */
    fun sunHeight(lat: Double, lon: Double, time: Long): Double { val t = Instant.ofEpochMilli(time).atOffset(ZoneOffset.UTC); val h = t.hour + t.minute / 60.0 + t.second / 3600.0
        val g = 2 * PI / 365 * (t.dayOfYear - 1 + (h - 12) / 24); val eq = 229.18 * (.000075 + .001868 * cos(g) - .032077 * sin(g) - .014615 * cos(2 * g) - .040849 * sin(2 * g))
        val dec = .006918 - .399912 * cos(g) + .070257 * sin(g) - .006758 * cos(2 * g) + .000907 * sin(2 * g) - .002697 * cos(3 * g) + .00148 * sin(3 * g)
        val angle = Math.toRadians((h * 60 + eq + 4 * lon) / 4 - 180); val p = Math.toRadians(lat); return Math.toDegrees(asin(sin(p) * sin(dec) + cos(p) * cos(dec) * cos(angle))) }
}
