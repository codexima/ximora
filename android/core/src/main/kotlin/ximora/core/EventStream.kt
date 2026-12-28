package ximora.core

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch
import kotlinx.coroutines.runInterruptible
import kotlinx.serialization.json.JsonObject
import okhttp3.Request
import okio.BufferedSource
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.random.Random

sealed interface StreamEvent {
    data object Connected : StreamEvent
    data class Arrived(val rows: EventRow) : StreamEvent
    /** From `thinking`: what is being worked on, such as the size of the page being written. */
    data class Busy(val turnId: String, val text: String) : StreamEvent
    /** Nouride went back to an older state: drop the local copy and reload history. */
    data object Reload : StreamEvent
    data class Disconnected(val cause: String) : StreamEvent
}

/** One SSE event. A null `data` means only an `id:`, which still advances the cursor. */
data class SseChunk(val id: String?, val name: String?, val data: String?)

/**
 * Its own SSE reader rather than okhttp-sse: Nouride sends blocks holding only an `id:` to advance the cursor, and that
 * library doesn't report blocks without data.
 */
fun readSse(s: BufferedSource, onChunk: (SseChunk) -> Unit) {
    var id: String? = null; var name: String? = null; var data: StringBuilder? = null
    while (true) {
        val b = s.readUtf8Line() ?: return
        if (b.isEmpty()) { if (id != null || data != null) onChunk(SseChunk(id, name, data?.toString())); id = null; name = null; data = null; continue }
        if (b.startsWith(":")) continue
        val k = b.substringBefore(":"); val v = b.substringAfter(":", "").removePrefix(" ")
        when (k) { "id" -> id = v; "event" -> name = v; "data" -> data = (data?.append('\n') ?: StringBuilder()).append(v) }
    }
}

/** Silence longer than this means the connection is dead: Nouride sends a keep-alive every 15 seconds. */
const val SILENCE_LIMIT_SECONDS = 45L

class EventStream(private val nouride: Nouride, private val pause: suspend (attemptNumber: Int) -> Unit = { n -> delay(Random.nextLong(500, minOf(30_000L, 1_000L shl minOf(n, 5)) + 500)) }, silenceLimitSeconds: Long = SILENCE_LIMIT_SECONDS) {
    private val client = nouride.http.newBuilder().callTimeout(0, TimeUnit.SECONDS).readTimeout(silenceLimitSeconds, TimeUnit.SECONDS).build()

    suspend fun waitBeforeRetry(attemptNumber: Int) = pause(attemptNumber)

    /** Never ends by itself: a drop means reconnecting from the last cursor. Stops when its collector stops. */
    fun follow(chatId: String, gateway: String, begin: Long? = null): Flow<StreamEvent> = channelFlow {
        var cursor = begin
        var epoch: String? = null
        var attemptNumber = 0
        while (true) {
            val cause = try {
                connectOnce(chatId, gateway, cursor) { p ->
                    val d = p.data
                    when {
                        d == null -> p.id?.toLongOrNull()?.let { cursor = it }
                        p.name == null -> { val b = json.decodeFromString(EventRow.serializer(), d); trySendBlocking(StreamEvent.Arrived(b)); cursor = b.seq; attemptNumber = 0 }
                        p.name == "hello" -> {
                            val fresh = contents(d).str("epoch")
                            if (epoch != null && fresh != epoch) trySendBlocking(StreamEvent.Reload)
                            epoch = fresh; trySendBlocking(StreamEvent.Connected)
                        }
                        p.name == "reset" -> trySendBlocking(StreamEvent.Reload)
                        p.name == "gap" -> fillGap(contents(d), chatId, gateway) { trySendBlocking(it) }
                        p.name == "thinking" -> contents(d).let { trySendBlocking(StreamEvent.Busy(it.str("turnId").orEmpty(), it.str("text").orEmpty())) }
                    }
                }
                "finished"
            } catch (e: CancellationException) { throw e } catch (e: TokenRejected) { throw e } catch (e: IOException) { e.message ?: e.javaClass.simpleName } catch (e: IllegalArgumentException) { "Nouride's answer can't be read." }
            send(StreamEvent.Disconnected(cause))
            pause(attemptNumber++)
        }
    }.flowOn(Dispatchers.IO)

    private fun kotlinx.coroutines.channels.SendChannel<StreamEvent>.trySendBlocking(k: StreamEvent) { kotlinx.coroutines.runBlocking { send(k) } }
    private fun contents(d: String) = json.decodeFromString(JsonObject.serializer(), d)

    /** Missed rows are fetched page by page. What Nouride has already swept is nowhere to be found: reload. */
    private fun fillGap(g: JsonObject, chatId: String, gateway: String, send: (StreamEvent) -> Unit) {
        if (g.str("reason") == "swept") return send(StreamEvent.Reload)
        var since = g.num("since") ?: return; val upTo = g.num("until") ?: return
        while (since < upTo) {
            val h = kotlinx.coroutines.runBlocking { nouride.rows("since" to "$since", "limit" to "1000", "chat" to chatId, "gateway" to gateway) }
            h.events.filter { it.seq <= upTo }.forEach { send(StreamEvent.Arrived(it)) }
            if (h.events.isEmpty() || h.next <= since) return
            since = h.next
        }
    }

    private suspend fun connectOnce(chatId: String, gateway: String, cursor: Long?, onChunk: (SseChunk) -> Unit) = coroutineScope {
        val r = nouride.callApi(client) {
            Request.Builder().url(nouride.endpoint("events/stream", "frames" to "1", "tail" to "1", "chat" to chatId, "gateway" to gateway))
                .header("Accept", "text/event-stream").apply { cursor?.let { header("Last-Event-ID", "$it") } }.build()
        }
        // The read waits on the socket: when the collector stops, the socket is closed from here.
        val watchdog = launch(start = CoroutineStart.UNDISPATCHED) { try { awaitCancellation() } finally { r.close() } }
        try { if (!r.isSuccessful) throw NourideRejected(r.code, said("Nouride answered {code}.", "code" to r.code)); runInterruptible { readSse(r.body!!.source(), onChunk) } }
        // Okio says this when `watchdog` closes the socket between two reads.
        catch (e: IllegalStateException) { ensureActive(); throw IOException("The stream closed.", e) }
        finally { watchdog.cancel() }
    }
}
