package caching.core

import kotlinx.serialization.json.*
import okhttp3.*
import java.util.Base64
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.TimeUnit
import kotlin.math.min

/**
 * Sends every message to all relays, keeps retrying each one until it confirms, reconnects on its own,
 * re-asks each relay for anything missed, and hands each valid message to the listener exactly once.
 */
class RelayPool(
    urls: List<String>, private val client: OkHttpClient, private val topic: String, private val since: Long,
    private val retryMs: Long = 5_000, private val onMessage: (SignedMessage) -> Unit,
) {
    private val timer = Executors.newSingleThreadScheduledExecutor { r -> Thread(r, "relay-pool").apply { isDaemon = true } }
    private val seen = ConcurrentHashMap.newKeySet<String>()
    private val relays = urls.map(::Relay)
    @Volatile private var running = false

    fun start() {
        running = true
        relays.forEach { r -> timer.execute { r.connect() } }
        timer.scheduleWithFixedDelay({ relays.forEach { it.ask() } }, retryMs * 4, retryMs * 4, TimeUnit.MILLISECONDS)
    }
    fun stop() { running = false; timer.shutdownNow(); relays.forEach { it.socket?.cancel() } }
    fun publish(m: SignedMessage) { if (running) timer.execute { relays.forEach { it.queue(m) } } }
    fun status() = relays.map { RelayStatus(it.url, it.connected, it.accepted, it.refused, it.lastReason) }

    private inner class Pending(val m: SignedMessage) { var tries = 0; var retry: ScheduledFuture<*>? = null }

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

        /** Asking again under the same name replaces the old request, and the relay resends what it has stored. */
        fun ask() {
            if (connected) socket?.send(buildJsonArray {
                add("REQ"); add("race"); add(buildJsonObject { putJsonArray("#t") { add(topic) }; put("since", since) })
            }.toString())
        }
        fun queue(m: SignedMessage) { val p = Pending(m); outbox[m.id] = p; if (connected) send(p) }
        private fun send(p: Pending) {
            socket?.send(buildJsonArray { add("EVENT"); add(p.m.toJson()) }.toString())
            p.retry?.cancel(false)
            val wait = min(60_000L, retryMs shl min(p.tries++, 5))
            p.retry = timer.schedule({ if (connected && outbox.containsKey(p.m.id)) send(p) }, wait, TimeUnit.MILLISECONDS)
        }

        override fun onOpen(webSocket: WebSocket, response: Response) = onTimer(webSocket) {
            connected = true; failures = 0
            ask()
            outbox.values.toList().forEach { it.tries = 0; send(it) }
        }
        override fun onMessage(webSocket: WebSocket, text: String) = onTimer(webSocket) {
            try {
                val a = Json.parseToJsonElement(text).jsonArray
                when (a[0].jsonPrimitive.content) {
                    "EVENT" -> {
                        val m = SignedMessage.fromJson(a[2].jsonObject)
                        if (m.tag("t") == topic && m.id !in seen && m.isValid() && seen.add(m.id)) this@RelayPool.onMessage(m)
                    }
                    "OK" -> {
                        val id = a[1].jsonPrimitive.content
                        val reason = a.getOrNull(3)?.jsonPrimitive?.content.orEmpty()
                        // A slow-down request is worth another try; any other answer is final for this relay.
                        if (a[2].jsonPrimitive.boolean) accepted++ else { refused++; lastReason = reason.take(80) }
                        if (a[2].jsonPrimitive.boolean || !reason.startsWith("rate-limited")) outbox.remove(id)?.retry?.cancel(false)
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
    private val pool = RelayPool(urls, client, topic, now() / 1000 - 60, retryMs, ::receive)

    fun start() = pool.start()
    fun stop() = pool.stop()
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
