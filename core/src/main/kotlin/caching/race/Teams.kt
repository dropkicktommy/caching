package caching.race

import kotlinx.serialization.Serializable

@Serializable data class Member(val key: String, val name: String, val phone: String)
@Serializable data class Team(val id: String, val name: String, val members: List<Member>)

enum class JoinResult { JOINED, TEAM_FULL, ALREADY_ENTERED, ORGANIZER_CANNOT_RACE, NO_SUCH_TEAM, ROSTERS_LOCKED }

/** Who is racing. The first reply loaded gets the last open spot. A solo racer is a team of one. */
class Rosters(private val race: RaceConfig) {
    private val teams = LinkedHashMap<String, Team>()
    var locked = false; private set

    private fun blocked(m: Member) = when {
        locked -> JoinResult.ROSTERS_LOCKED
        m.key == race.organizer -> JoinResult.ORGANIZER_CANNOT_RACE
        teams.values.any { t -> t.members.any { it.key == m.key } } -> JoinResult.ALREADY_ENTERED
        else -> null
    }
    fun create(id: String, name: String, captain: Member): JoinResult {
        blocked(captain)?.let { return it }
        if (id in teams) return JoinResult.ALREADY_ENTERED
        teams[id] = Team(id, name, listOf(captain)); return JoinResult.JOINED
    }
    fun join(id: String, m: Member): JoinResult {
        blocked(m)?.let { return it }
        val t = teams[id] ?: return JoinResult.NO_SUCH_TEAM
        if (t.members.size >= race.maxTeamSize) return JoinResult.TEAM_FULL
        teams[id] = t.copy(members = t.members + m); return JoinResult.JOINED
    }
    fun leave(key: String): Boolean {
        val t = teams.values.firstOrNull { t -> t.members.any { it.key == key } } ?: return false
        if (locked) return false
        val rest = t.members.filter { it.key != key }
        if (rest.isEmpty()) teams.remove(t.id) else teams[t.id] = t.copy(members = rest)
        return true
    }
    fun all() = teams.values.toList()
    /** Shown to the organizer before the start, so these teams can merge or recruit. */
    fun tooSmall() = all().filter { it.members.size < race.needed(it.members.size) }
    fun lock(): List<Team> { locked = true; return all() - tooSmall().toSet() }
}
