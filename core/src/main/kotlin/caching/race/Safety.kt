package caching.race

import caching.core.Fix
import caching.core.Geo
import caching.core.RaceCipher
import caching.core.sha256
import caching.core.hex
import caching.core.unhex
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlin.math.cos

@Serializable enum class Party { RACER, CONTACT }
@Serializable data class LengthOffer(val id: String, val by: Party, val minutes: Int, val at: Long)
@Serializable data class LengthAccept(val offer: String, val by: Party, val at: Long)

/** The racer and the safety contact settle the countdown length between them, before the start. */
object CountdownTerms {
    val MINUTES = 5..240
    /** The agreed length, or null if there is no safety contact yet. */
    fun agreed(offers: Collection<LengthOffer>, accepts: Collection<LengthAccept>, startAt: Long): Int? {
        val last = offers.filter { it.at < startAt && it.minutes in MINUTES }.maxWithOrNull(compareBy({ it.at }, { it.id })) ?: return null
        // A newer offer cancels the older one, so a late acceptance can't bring back a length someone has moved on from.
        return last.minutes.takeIf { accepts.any { it.offer == last.id && it.by != last.by && it.at in last.at until startAt } }
    }
}

@Serializable enum class WatchAct { START, STOP, OPEN }
/** Something the safety contact did. [by] is the key that signed it. */
@Serializable data class WatchEvent(val id: String, val by: String, val act: WatchAct, val at: Long)

sealed interface Watch {
    data object Quiet : Watch
    data class Running(val endsAt: Long) : Watch
    /** The race is over for the team, and the contact sees the racer and the finish. */
    data class Ended(val at: Long) : Watch
}

object Countdown {
    /** Worked out from every event each time, so late or repeated messages can't change the answer. */
    fun state(events: Collection<WatchEvent>, contact: String, minutes: Int, now: Long): Watch {
        val length = minutes * 60_000L; var endsAt: Long? = null
        // Only the contact's key counts. Whoever holds the racer's phone can't stop it.
        for (e in events.filter { it.by == contact && it.at <= now }.distinctBy { it.id }.sortedWith(compareBy({ it.at }, { it.act }, { it.id }))) {
            endsAt?.let { if (e.at >= it) return Watch.Ended(it) }
            when (e.act) {
                WatchAct.START -> endsAt = endsAt ?: (e.at + length)
                WatchAct.STOP -> endsAt = null
                WatchAct.OPEN -> return Watch.Ended(e.at)
            }
        }
        val end = endsAt ?: return Watch.Quiet
        return if (now >= end) Watch.Ended(end) else Watch.Running(end)
    }
}

/** The finish was revealed to someone on this team. It names the team only: never who, where or why. */
@Serializable data class ExitNotice(val id: String, val team: String, val at: Long)

data class Organizer(val inContacts: Boolean, val approved: Boolean = false, val trusted: Boolean = false)

object SafetyRules {
    const val PUBLIC_MIN_RACERS = 5
    const val SEND_RESULT_METERS = Geo.MILE
    private const val HIDE_METERS = Geo.MILE
    private const val KEEP_BEFORE_ARRIVAL_MS = 10 * 60_000L

    /** Why this racer can't enter, or null if they can. */
    fun blocked(isPublic: Boolean, place: Place, o: Organizer): String? = when {
        isPublic && !o.approved -> "This organizer isn't approved for public races"
        place == Place.REMOTE && isPublic && !o.trusted -> "Only trusted organizers can use a remote spot in a public race"
        place == Place.REMOTE && !o.inContacts && !o.trusted -> "Remote spots are only for organizers you know"
        else -> null
    }
    fun contactRequired(o: Organizer) = !o.inContacts
    fun mayStart(o: Organizer, agreedMinutes: Int?) = !contactRequired(o) || agreedMinutes != null
    fun enoughRacers(isPublic: Boolean, racers: Int) = !isPublic || racers >= PUBLIC_MIN_RACERS

    /** A result waits until the racer has left, so nobody learns they're standing at the finish. */
    fun maySendResult(race: RaceConfig, arrival: Arrival, latest: Fix) =
        latest.time > arrival.at && !latest.mock && Finish.distance(latest, race.finish) - latest.accuracy >= SEND_RESULT_METERS

    /**
     * Leaves the area around the racer's starting point out of the trail. The hidden circle is pushed off center,
     * because a circle drawn around a home would point straight at it. [nudge] is a private random number from 0 to 1 and a second for direction.
     */
    fun hideStart(trail: List<Fix>, arrivedAt: Long, nudge: Pair<Double, Double>): List<Fix> {
        val s = trail.minByOrNull { it.time } ?: return trail
        val m = HIDE_METERS * (.15 + .35 * nudge.first); val turn = nudge.second * 2 * Math.PI
        val lat = s.lat + m * cos(turn) / 111_195.0; val lon = s.lon + m * Math.sin(turn) / (111_195.0 * cos(Math.toRadians(s.lat)))
        return trail.filter { it.time >= arrivedAt - KEEP_BEFORE_ARRIVAL_MS || Geo.meters(it.lat, it.lon, lat, lon) > HIDE_METERS }
    }
}

/** A location check-in as relays and the organizer see it: nothing readable. */
@Serializable data class SealedCheckIn(val id: String, val racer: String, val phone: String, val data: String)

/** Each check-in has its own key. The contact can open all of them; the organizer gets single keys, and only after the finish. */
class CheckInBox(private val secret: ByteArray) {
    init { require(secret.size == 32) }
    fun keyOf(id: String) = sha256(secret + id.toByteArray()).hex()
    fun seal(c: CheckIn) = SealedCheckIn(c.id, c.racer, c.phone, RaceCipher(keyOf(c.id).unhex()).seal(Json.encodeToString(CheckIn.serializer(), c).toByteArray()).hex())
    fun open(s: SealedCheckIn) = open(s, keyOf(s.id))
    companion object {
        fun open(s: SealedCheckIn, key: String): CheckIn? = try {
            Json.decodeFromString(CheckIn.serializer(), String(RaceCipher(key.unhex()).open(s.data.unhex())))
                .takeIf { it.id == s.id && it.racer == s.racer && it.phone == s.phone }
        } catch (e: Exception) { null }
    }
}
