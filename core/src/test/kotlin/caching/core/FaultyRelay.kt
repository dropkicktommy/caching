package caching.core

import kotlinx.serialization.json.*
import okhttp3.*
import okhttp3.mockwebserver.*
import java.util.concurrent.*
import kotlin.random.Random

/** A local relay that misbehaves on purpose. */
class FaultyRelay(seed: Int, val drop: Double = 0.0, val duplicate: Double = 0.0, val maxDelayMs: Long = 0, val forge: Boolean = false, val perSecond: Int = 0) {
    private val rnd = Random(seed)
    private val timer = Executors.newScheduledThreadPool(2) { r -> Thread(r).apply { isDaemon = true } }
    private val stored = CopyOnWriteArrayList<JsonObject>()
    private val subs = ConcurrentHashMap<WebSocket, JsonObject>()
    @Volatile var online = true
    @Volatile var received = 0; var dropped = 0; @Volatile var limited = 0
    private val recent = ArrayDeque<Long>()
    private val server = MockWebServer().apply {
        dispatcher = object : okhttp3.mockwebserver.Dispatcher() {
            override fun dispatch(request: RecordedRequest) =
                if (online) MockResponse().withWebSocketUpgrade(listener) else MockResponse().setResponseCode(503)
        }
        start()
    }
    val url = "ws://localhost:${server.port}/"
    fun goOffline() { online = false; subs.keys.forEach { it.close(1001, null) }; subs.clear() }
    fun goOnline() { online = true }
    fun close() { goOffline(); timer.shutdownNow(); try { server.shutdown() } catch (_: Exception) {} }

    private fun chance(p: Double) = synchronized(rnd) { rnd.nextDouble() < p }
    private fun later(f: () -> Unit) { val d = if (maxDelayMs == 0L) 0 else synchronized(rnd) { rnd.nextLong(maxDelayMs) }
        try { timer.schedule({ if (online) f() }, d, TimeUnit.MILLISECONDS) } catch (_: Exception) {} }
    private fun matches(f: JsonObject, e: JsonObject): Boolean {
        val want = f["#t"]!!.jsonArray.map { it.jsonPrimitive.content }
        return e["tags"]!!.jsonArray.any { it.jsonArray[0].jsonPrimitive.content == "t" && it.jsonArray[1].jsonPrimitive.content in want }
    }
    private fun push(ws: WebSocket, e: JsonObject) {
        if (chance(drop)) { dropped++; return }
        repeat(if (chance(duplicate)) 2 else 1) { later { ws.send(buildJsonArray { add("EVENT"); add("race"); add(e) }.toString()) } }
        if (forge) later { ws.send(buildJsonArray { add("EVENT"); add("race"); add(JsonObject(e + ("content" to JsonPrimitive("forged")))) }.toString()) }
    }
    private val listener = object : WebSocketListener() {
        override fun onMessage(webSocket: WebSocket, text: String) {
            val a = Json.parseToJsonElement(text).jsonArray
            when (a[0].jsonPrimitive.content) {
                "REQ" -> { val f = a[2].jsonObject; subs[webSocket] = f; stored.filter { matches(f, it) }.forEach { push(webSocket, it) } }
                "EVENT" -> {
                    received++
                    if (chance(drop)) { dropped++; return }
                    val e = a[1].jsonObject
                    if (perSecond > 0) synchronized(recent) {
                        val t = System.currentTimeMillis(); while (recent.isNotEmpty() && t - recent.first() > 1000) recent.removeFirst()
                        if (recent.size >= perSecond) { limited++; webSocket.send(buildJsonArray { add("OK"); add(e["id"]!!); add(false); add("rate-limited: slow down") }.toString()); return }
                        recent.addLast(t)
                    }
                    if (stored.none { it["id"] == e["id"] }) { stored += e; subs.forEach { (w, f) -> if (matches(f, e)) push(w, e) } }
                    later { webSocket.send(buildJsonArray { add("OK"); add(e["id"]!!); add(true); add("") }.toString()) }
                }
            }
        }
        override fun onClosing(webSocket: WebSocket, code: Int, reason: String) { subs.remove(webSocket); webSocket.close(1000, null) }
        override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) { subs.remove(webSocket) }
    }
}
