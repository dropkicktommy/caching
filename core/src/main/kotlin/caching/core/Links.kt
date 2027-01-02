package caching.core

import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.util.Base64
import java.util.zip.Deflater
import java.util.zip.Inflater

enum class MessageType(val code: Int, val screen: Screen) {
    RACE_INVITE(1, Screen.RACE_DETAILS), TEAM_INVITE(2, Screen.JOIN_TEAM), JOIN_REPLY(3, Screen.TEAM_ROSTER),
    ENTRY(4, Screen.ENTRIES), START_KEY(5, Screen.LIVE_RACE), RESULT(6, Screen.ORGANIZER_STANDINGS),
    FINAL_STANDINGS(7, Screen.STANDINGS), SEASON_TABLE(8, Screen.SEASON), FOLLOW_REQUEST(9, Screen.FOLLOWERS),
    ANNOUNCEMENT(10, Screen.RACE_DETAILS), QUICK_RACE(11, Screen.LIVE_RACE), INVITE_CODE(12, Screen.RACE_DETAILS), CREW(13, Screen.JOIN_TEAM);
    companion object { fun of(code: Int) = entries.firstOrNull { it.code == code } }
}

enum class Screen(val title: String) {
    RACE_DETAILS("Race Details"), JOIN_TEAM("Join Team"), TEAM_ROSTER("Team Roster"), ENTRIES("Entries"),
    LIVE_RACE("Live Race"), ORGANIZER_STANDINGS("Organizer Standings"), STANDINGS("Standings"),
    SEASON("Season Standings"), FOLLOWERS("Followers"), HOME("Quests"),
}

data class LinkMessage(val type: MessageType, val raceId: String, val to: String?, val signed: SignedMessage)

sealed interface LinkResult {
    data class Ok(val message: LinkMessage) : LinkResult
    data class Bad(val reason: String) : LinkResult
}

/** Packs a signed message into the part of a web address that browsers never send to the website. */
object Links {
    const val HOST = "dropkicktommy.github.io"
    const val PATH = "/spotquest/"
    private const val BASE = "https://$HOST${PATH}o#"
    private const val VERSION = 1
    private const val KIND = 4900
    private const val MAX_BODY = 200_000
    private val b64e = Base64.getUrlEncoder().withoutPadding()
    private val b64d = Base64.getUrlDecoder()

    private fun tags(raceId: String, to: String?) = buildList { add(listOf("t", raceId)); if (to != null) add(listOf("p", to)) }

    fun create(me: Identity, type: MessageType, raceId: String, to: String?, body: String, now: Long): String {
        require(raceId.length == 16) { "race id is 8 bytes of hex" }
        val s = me.sign(KIND + type.code, tags(raceId, to), body, now)
        val out = ByteArrayOutputStream()
        out.write(VERSION); out.write(type.code); out.write(if (to == null) 0 else 1)
        out.write(raceId.unhex()); if (to != null) out.write(to.unhex())
        out.write(s.pubkey.unhex()); out.write(ByteBuffer.allocate(8).putLong(now).array()); out.write(s.sig.unhex())
        out.write(deflate(body.toByteArray()))
        return BASE + b64e.encodeToString(out.toByteArray())
    }

    /** Finds the link inside a whole pasted or shared text message. */
    fun find(text: String): String? = Regex(Regex.escape(BASE) + "[A-Za-z0-9_-]+").find(text)?.value

    fun read(url: String): LinkResult {
        if (!url.startsWith(BASE)) return LinkResult.Bad("Not a spotQuest link")
        return try {
            val b = ByteBuffer.wrap(b64d.decode(url.substring(BASE.length)))
            if (b.get().toInt() != VERSION) return LinkResult.Bad("Made by a newer version of spotQuest")
            val type = MessageType.of(b.get().toInt()) ?: return LinkResult.Bad("Unknown message type")
            val hasTo = b.get().toInt() == 1
            fun take(n: Int) = ByteArray(n).also(b::get)
            val race = take(8).hex(); val to = if (hasTo) take(32).hex() else null
            val pub = take(32).hex(); val at = b.long; val sig = take(64).hex()
            val body = String(inflate(take(b.remaining())))
            val tags = tags(race, to); val kind = KIND + type.code
            val s = SignedMessage(SignedMessage.idOf(pub, at, kind, tags, body).hex(), pub, at, kind, tags, body, sig)
            if (!s.isValid()) LinkResult.Bad("Signature doesn't match") else LinkResult.Ok(LinkMessage(type, race, to, s))
        } catch (e: Exception) { LinkResult.Bad("Link is damaged or cut off") }
    }

    private fun deflate(b: ByteArray): ByteArray {
        val d = Deflater(9, true); d.setInput(b); d.finish()
        val out = ByteArrayOutputStream(); val buf = ByteArray(1024)
        while (!d.finished()) out.write(buf, 0, d.deflate(buf)); d.end(); return out.toByteArray()
    }
    private fun inflate(b: ByteArray): ByteArray {
        val i = Inflater(true); i.setInput(b + 0)
        val out = ByteArrayOutputStream(); val buf = ByteArray(1024)
        while (!i.finished()) {
            val n = i.inflate(buf)
            check(n > 0 || i.finished()) { "cut off" }
            out.write(buf, 0, n); check(out.size() <= MAX_BODY) { "too big" }
        }
        i.end(); return out.toByteArray()
    }
}

data class Destination(val screen: Screen, val readOnly: Boolean, val note: String)

/** Decides which screen a tapped message opens, and whether it may change anything. */
class LinkRouter(private val me: String, private val seen: MutableSet<String> = mutableSetOf()) {
    fun open(r: LinkResult): Destination = when (r) {
        is LinkResult.Bad -> Destination(Screen.HOME, true, r.reason)
        is LinkResult.Ok -> {
            val m = r.message
            when {
                m.to != null && m.to != me -> Destination(m.type.screen, true, "Sent to someone else, view only")
                !seen.add(m.signed.id) -> Destination(m.type.screen, true, "Already loaded, not counted again")
                else -> Destination(m.type.screen, false, "Loaded")
            }
        }
    }
}
