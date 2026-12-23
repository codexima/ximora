import id.paimon.core.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import okhttp3.Request
import okio.Buffer
import kotlin.random.Random
import kotlin.test.*

class EventStreamTest {
    private fun nouride(t: FakeServer, token: String = t.token) = Nouride(safeBaseUrl(t.baseUrl)!!) { token }
    private suspend fun finished(o: Chat, n: Int = 1) = withTimeout(40_000) { o.state.first { l -> l.exchanges.size == n && l.exchanges.all { it.state != TurnState.Running } } }

    @Test fun `a block with only an id is still read`() {
        val l = mutableListOf<SseChunk>()
        readSse(Buffer().writeUtf8("retry: 3000\n\nevent: hello\ndata: {}\n\nid: 7\n\n: keep-alive\n\nid: 8\ndata: a\ndata: b\n\n")) { l += it }
        assertEquals(listOf(SseChunk(null, "hello", "{}"), SseChunk("7", null, null), SseChunk("8", null, "a\nb")), l)
    }
    @Test fun `sign in, send, and the answer streams in full`() = runBlocking {
        FakeServer(2).use { t ->
            val o = Chat(nouride(t), FakeServer.AGENT); val k = o.send("tolong bikin kalkulator"); val j = launch { o.follow(k.sessionId, k.chatId, FakeServer.GATEWAY) }
            val g = finished(o).exchanges.single(); j.cancelAndJoin()
            assertEquals("Kalkulator patungannya jadi. Buka kartunya, lalu ganti angkanya.", g.answer); assertEquals("patungan", g.artifact.single().name); assertEquals(TurnState.Done, g.steps.single().state)
        }
    }
    @Test fun `50 drops at random points, nothing lost or duplicated`() = runBlocking {
        val secureRandom = Random(7)
        FakeServer(12).use { t ->
            val n = nouride(t); val o = Chat(n, FakeServer.AGENT, EventStream(n, pause = { delay(secureRandom.nextLong(1, 25)) })); val message = "x".repeat(1500)
            val k = o.send(message); val j = launch(Dispatchers.Default) { o.follow(k.sessionId, k.chatId, FakeServer.GATEWAY) }
            var drops = 0; while (drops < 50) { delay(secureRandom.nextLong(5, 70)); o.state.first { it.connected }; t.disconnectAll(); o.state.first { !it.connected }; drops++ }
            val g = finished(o).exchanges.single(); j.cancelAndJoin()
            assertEquals(n.history(FakeServer.SESSION).single().reply, g.answer); assertTrue(message in g.answer); assertEquals(50, drops)
        }
    }
    @Test fun `a session that expires mid-answer is renewed by itself`() = runBlocking {
        FakeServer(10).use { t ->
            val n = nouride(t); val o = Chat(n, FakeServer.AGENT, EventStream(n, pause = { delay(5) })); val k = o.send("y".repeat(300)); val j = launch(Dispatchers.Default) { o.follow(k.sessionId, k.chatId, FakeServer.GATEWAY) }
            o.state.first { it.exchanges.isNotEmpty() && it.exchanges[0].answer.length > 20 }; t.expireSessions()
            assertTrue("y".repeat(300) in finished(o).exchanges.single().answer); j.cancelAndJoin(); assertEquals(2, t.tokenExchanges)
        }
    }
    @Test fun `a wrong token stops instead of retrying`() = runBlocking<Unit> { FakeServer().use { t -> assertFailsWith<TokenRejected> { nouride(t, "salah").whoAmI() }; assertEquals(0, t.tokenExchanges) } }
    @Test fun `opening a chat mid-answer`() = runBlocking {
        FakeServer(10).use { t ->
            nouride(t).send("z".repeat(300), null, FakeServer.AGENT); delay(250)
            val o = Chat(nouride(t), FakeServer.AGENT); val j = launch(Dispatchers.Default) { o.follow(FakeServer.SESSION, FakeServer.CHAT, FakeServer.GATEWAY) }
            assertTrue(finished(o).exchanges.single().answer.startsWith("Ini jawaban")); j.cancelAndJoin()
        }
    }
    @Test fun `leaving the app and coming back mid-answer`() = runBlocking {
        FakeServer(10).use { t ->
            val n = nouride(t); val o = Chat(n, FakeServer.AGENT); val k = o.send("w".repeat(400))
            repeat(3) { val j = launch(Dispatchers.Default) { o.follow(k.sessionId, k.chatId, FakeServer.GATEWAY) }; delay(150); j.cancelAndJoin(); delay(120) }
            val j = launch(Dispatchers.Default) { o.follow(k.sessionId, k.chatId, FakeServer.GATEWAY) }; val g = finished(o).exchanges.single(); j.cancelAndJoin()
            assertEquals(n.history(FakeServer.SESSION).single().reply, g.answer); assertTrue(g.question.startsWith("www"))
        }
    }
    @Test fun `a failed history request does not end the chat`() = runBlocking {
        FakeServer(5).use { t ->
            val n = nouride(t); val o = Chat(n, FakeServer.AGENT, EventStream(n, pause = { delay(5) })); val k = o.send("v".repeat(200)); t.historyFailures = 6
            val j = launch(Dispatchers.Default) { o.follow(k.sessionId, k.chatId, FakeServer.GATEWAY) }
            assertTrue("v".repeat(200) in finished(o).exchanges.single().answer); assertEquals(0, t.historyFailures); j.cancelAndJoin()
        }
    }
    @Test fun `a silent server counts as dead`() = runBlocking {
        FakeServer(1).use { t ->
            val n = nouride(t); var drops = 0
            withTimeout(8_000) { EventStream(n, pause = { delay(1) }, silenceLimitSeconds = 1).follow(FakeServer.CHAT, FakeServer.GATEWAY).first { it is StreamEvent.Disconnected && ++drops == 2 } }; Unit
        }
    }
    @Test fun `an artifact only answers an iframe, and its address is checked`() = runBlocking {
        FakeServer().use { t ->
            val n = nouride(t); val u = n.openArtifact(ArtifactPage(FakeServer.AGENT, "artifacts/patungan/index.html"), "a".repeat(16))
            fun statusFor(dest: String) = n.http.newCall(Request.Builder().url(u).header("Sec-Fetch-Dest", dest).build()).execute().use { it.code }
            assertEquals(404, statusFor("document")); assertEquals(200, statusFor("iframe"))
        }
    }
}
