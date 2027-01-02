package caching.core

import kotlinx.serialization.json.*
import okhttp3.*
import java.util.Base64
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.math.min

/**
 * Sends every message to all relays, keeps retrying each one until it confirms, reconnects on its own,
 * re-asks each relay for anything missed, and hands each valid message to the listener exactly once.
 */
class RelayPool(
    urls: List<String>, private val client: OkHttpClient, private val topics: List<String>, private val since: Long,
    private val retryMs: Long = 5_000, private val paceMs: Long = 250, private val onMessage: (SignedMessage) -> Unit,
) {
    constructor(urls: List<String>, client: OkHttpClient, topic: String, since: Long, retryMs: Long = 5_000, paceMs: Long = 250, onMessage: (SignedMessage) -> Unit) : this(urls, client, listOf(topic), since, retryMs, paceMs, onMessage)
    private val timer = Executors.newSingleThreadScheduledExecutor { r -> Thread(r, "relay-pool").apply { isDaemon = true } }
    private val seen = ConcurrentHashMap.newKeySet<String>()
    private val relays = urls.map(::Relay)
    @Volatile private var running = false

    fun start() {
        running = true
        relays.forEach { r -> timer.execute { r.connect() } }
        timer.scheduleWithFixedDelay({ relays.forEach { it.ask() } }, retryMs * 6, retryMs * 6, TimeUnit.MILLISECONDS)
        timer.scheduleWithFixedDelay({ relays.forEach { it.pump() } }, paceMs, paceMs, TimeUnit.MILLISECONDS)
    }
    fun stop() { running = false; timer.shutdownNow(); relays.forEach { it.socket?.cancel() } }
    fun publish(m: SignedMessage) { if (running) timer.execute { relays.forEach { it.queue(m) } } }
    /** Drops connections tied to the old network so they reopen on the new one straight away. */
    fun networkChanged() { if (running) timer.execute { relays.forEach { it.socket?.cancel() } } }
    fun status() = relays.map { RelayStatus(it.url, it.connected, it.accepted, it.refused, it.lastReason) }

    private companion object { const val RECENT_S = 600L }
    private class Pending(val m: SignedMessage) { var tries = 0; var nextAt = 0L }
    private fun clock() = System.nanoTime() / 1_000_000

    /** All state changes run on the timer thread. */
    private inner class Relay(val url: String) : WebSocketListener() {
        @Volatile var socket: WebSocket? = null
        @Volatile var connected = false
        @Volatile var accepted = 0
        @Volatile var refused = 0
        @Volatile var lastReason = ""
        private var failures = 0
        private val outbox = LinkedHashMap<String, Pending>()

        fun connect() { if (running) socket = client.newWebSocket(Request.Builder().url(url).build(), this) }
        private fun onTimer(ws: WebSocket, f: () -> Unit) { if (running) try { timer.execute { if (ws === socket) f() } } catch (_: Exception) {} }

        private var asks = 0
        /** Asking again under the same name replaces the old request, and the relay resends what it has stored.
         *  Everything is asked for on connecting and every 20th time after. In between, only the last few minutes, or a big race would resend itself to every phone twice a minute. */
        fun ask(all: Boolean = false) {
            if (all) asks = 0
            val from = if (asks++ % 20 == 0) since else maxOf(since, System.currentTimeMillis() / 1000 - RECENT_S)
            if (connected) socket?.send(buildJsonArray {
                add("REQ"); add("race"); add(buildJsonObject { putJsonArray("#t") { topics.forEach { add(it) } }; put("since", from) })
            }.toString())
        }
        private var pausedUntil = Long.MIN_VALUE
        private var warnings = 0
        fun queue(m: SignedMessage) { outbox[m.id] = Pending(m) }

        /** Sends at most one message per beat, and nothing while a relay has asked us to slow down. */
        fun pump() {
            val now = clock()
            if (!connected || now < pausedUntil) return
            val p = outbox.values.firstOrNull { it.nextAt <= now } ?: return
            p.nextAt = now + min(60_000L, retryMs shl min(p.tries++, 5))
            socket?.send(buildJsonArray { add("EVENT"); add(p.m.toJson()) }.toString())
        }
        private fun slowDown(banned: Boolean) {
            pausedUntil = clock() + if (banned) retryMs * 360 else min(retryMs * 120, retryMs * 4 shl min(warnings++, 5))
            outbox.values.forEach { it.tries = 0; it.nextAt = 0 }
        }

        override fun onOpen(webSocket: WebSocket, response: Response) = onTimer(webSocket) {
            connected = true; failures = 0
            ask(all = true)
            outbox.values.forEach { it.tries = 0; it.nextAt = 0 }
        }
        override fun onMessage(webSocket: WebSocket, text: String) = onTimer(webSocket) {
            try {
                val a = Json.parseToJsonElement(text).jsonArray
                when (a[0].jsonPrimitive.content) {
                    "EVENT" -> {
                        val m = SignedMessage.fromJson(a[2].jsonObject)
                        if (m.tag("t") in topics && m.id !in seen && m.isValid() && seen.add(m.id)) this@RelayPool.onMessage(m)
                    }
                    "OK" -> {
                        val id = a[1].jsonPrimitive.content
                        val reason = a.getOrNull(3)?.jsonPrimitive?.content.orEmpty()
                        val ok = a[2].jsonPrimitive.boolean
                        val banned = reason.startsWith("banned")
                        if (ok) { accepted++; warnings = 0 } else { refused++; lastReason = reason.take(80) }
                        // Slow down when asked and keep the message. Any other refusal is final for this relay.
                        if (!ok && (banned || reason.startsWith("rate-limited"))) slowDown(banned) else outbox.remove(id)
                    }
                }
            } catch (_: Exception) { /* a broken relay must not break the race */ }
        }
        override fun onClosing(webSocket: WebSocket, code: Int, reason: String) { webSocket.close(1000, null); lost(webSocket) }
        override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) = lost(webSocket)
        private fun lost(ws: WebSocket) = onTimer(ws) {
            connected = false; socket = null; lastReason = "disconnected"
            timer.schedule({ connect() }, min(60_000L, retryMs shl min(failures++, 4)), TimeUnit.MILLISECONDS)
        }
    }
}

data class RelayStatus(val url: String, val connected: Boolean, val accepted: Int, val refused: Int, val lastReason: String)

data class RelayStats(val sent: Int, val answered: Int, val late: Int, val medianMs: Long, val p99Ms: Long, val worstMs: Long) {
    val onTimePercent get() = if (sent == 0) 0.0 else 100.0 * (answered - late) / sent
}

/** Sends numbered pings and times the answer from another phone. Timing a round trip needs no clock agreement. */
class RelayTester(
    urls: List<String>, client: OkHttpClient, private val me: Identity, code: String,
    private val now: () -> Long = System::currentTimeMillis, retryMs: Long = 5_000, private val limitMs: Long = 60_000,
) {
    private val cipher = RaceCipher(sha256("caching-lab-key:$code".toByteArray()))
    private val topic = sha256("caching-lab-topic:$code".toByteArray()).hex().take(32)
    private val sentAt = ConcurrentHashMap<Int, Long>()
    private val trips = ConcurrentHashMap<Int, Long>()
    val others: MutableSet<String> = ConcurrentHashMap.newKeySet()
    private val pool = RelayPool(urls, client, topic, now() / 1000 - 60, retryMs, min(250L, retryMs / 20), ::receive)

    fun start() = pool.start()
    fun stop() = pool.stop()
    fun networkChanged() = pool.networkChanged()
    fun status() = pool.status()
    fun ping(n: Int) { sentAt[n] = System.nanoTime(); post("ping", n, "") }

    private fun post(type: String, n: Int, to: String) {
        val body = cipher.seal(buildJsonObject { put("type", type); put("n", n); put("to", to) }.toString().toByteArray())
        val s = now() / 1000
        pool.publish(me.sign(4913, listOf(listOf("t", topic), listOf("expiration", "${s + 86_400}")), Base64.getEncoder().encodeToString(body), s))
    }
    private fun receive(m: SignedMessage) {
        if (m.pubkey == me.pubkey) return
        val o = try { Json.parseToJsonElement(String(cipher.open(Base64.getDecoder().decode(m.content)))).jsonObject } catch (e: Exception) { return }
        others += m.pubkey
        val n = o.getValue("n").jsonPrimitive.int
        when (o.getValue("type").jsonPrimitive.content) {
            "ping" -> post("answer", n, m.pubkey)
            "answer" -> if (o.getValue("to").jsonPrimitive.content == me.pubkey)
                sentAt[n]?.let { trips.putIfAbsent(n, (System.nanoTime() - it) / 1_000_000) }
        }
    }
    /** Negative numbers are hellos and aren't scored. Pings still inside their time limit are left out, so a running test isn't marked down early. */
    fun stats(): RelayStats {
        val t = System.nanoTime()
        val due = sentAt.filter { (n, at) -> n >= 0 && (trips.containsKey(n) || (t - at) / 1_000_000 > limitMs) }.keys
        val r = due.mapNotNull { trips[it] }.sorted()
        fun q(p: Double) = if (r.isEmpty()) 0 else r[((r.size - 1) * p).toInt()]
        return RelayStats(due.size, r.size, r.count { it > limitMs }, q(.5), q(.99), r.lastOrNull() ?: 0)
    }
}
