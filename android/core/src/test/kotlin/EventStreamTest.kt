import id.paimon.core.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import okhttp3.Request
import okio.Buffer
import kotlin.random.Random
import kotlin.test.*

class EventStreamTest {
    private fun nouride(t: FakeServer, token: String = t.token) = Nouride(alamatAman(t.alamat)!!) { token }
    private suspend fun selesai(o: Chat, n: Int = 1) = withTimeout(40_000) { o.layar.first { l -> l.giliran.size == n && l.giliran.all { it.keadaan != Keadaan.Jalan } } }

    @Test fun `blok yang cuma berisi id tetap terbaca`() {
        val l = mutableListOf<Potongan>()
        bacaSse(Buffer().writeUtf8("retry: 3000\n\nevent: hello\ndata: {}\n\nid: 7\n\n: keep-alive\n\nid: 8\ndata: a\ndata: b\n\n")) { l += it }
        assertEquals(listOf(Potongan(null, "hello", "{}"), Potongan("7", null, null), Potongan("8", null, "a\nb")), l)
    }
    @Test fun `masuk, kirim, dan jawaban mengalir sampai utuh`() = runBlocking {
        FakeServer(2).use { t ->
            val o = Chat(nouride(t), FakeServer.AGENT); val k = o.kirim("tolong bikin kalkulator"); val j = launch { o.ikuti(k.sessionId, k.chatId, FakeServer.GATEWAY) }
            val g = selesai(o).giliran.single(); j.cancelAndJoin()
            assertEquals("Kalkulator patungannya jadi. Buka kartunya, lalu ganti angkanya.", g.jawaban); assertEquals("patungan", g.artifact.single().nama); assertEquals(Keadaan.Beres, g.langkah.single().keadaan)
        }
    }
    @Test fun `50 kali putus di titik acak, tidak ada yang hilang atau dobel`() = runBlocking {
        val acak = Random(7)
        FakeServer(12).use { t ->
            val n = nouride(t); val o = Chat(n, FakeServer.AGENT, EventStream(n, jeda = { delay(acak.nextLong(1, 25)) })); val pesan = "x".repeat(1500)
            val k = o.kirim(pesan); val j = launch(Dispatchers.Default) { o.ikuti(k.sessionId, k.chatId, FakeServer.GATEWAY) }
            var putus = 0; while (putus < 50) { delay(acak.nextLong(5, 70)); o.layar.first { it.nyambung }; t.putuskan(); o.layar.first { !it.nyambung }; putus++ }
            val g = selesai(o).giliran.single(); j.cancelAndJoin()
            assertEquals(n.riwayat(FakeServer.SESI).single().reply, g.jawaban); assertTrue(pesan in g.jawaban); assertEquals(50, putus)
        }
    }
    @Test fun `sesi habis di tengah jawaban ditukar sendiri`() = runBlocking {
        FakeServer(10).use { t ->
            val n = nouride(t); val o = Chat(n, FakeServer.AGENT, EventStream(n, jeda = { delay(5) })); val k = o.kirim("y".repeat(300)); val j = launch(Dispatchers.Default) { o.ikuti(k.sessionId, k.chatId, FakeServer.GATEWAY) }
            o.layar.first { it.giliran.isNotEmpty() && it.giliran[0].jawaban.length > 20 }; t.habiskanSesi()
            assertTrue("y".repeat(300) in selesai(o).giliran.single().jawaban); j.cancelAndJoin(); assertEquals(2, t.tukarToken)
        }
    }
    @Test fun `token salah berhenti, tidak dicoba terus`() = runBlocking<Unit> { FakeServer().use { t -> assertFailsWith<TokenDitolak> { nouride(t, "salah").siapa() }; assertEquals(0, t.tukarToken) } }
    @Test fun `buka obrolan di tengah jawaban`() = runBlocking {
        FakeServer(10).use { t ->
            nouride(t).kirim("z".repeat(300), null, FakeServer.AGENT); delay(250)
            val o = Chat(nouride(t), FakeServer.AGENT); val j = launch(Dispatchers.Default) { o.ikuti(FakeServer.SESI, FakeServer.CHAT, FakeServer.GATEWAY) }
            assertTrue(selesai(o).giliran.single().jawaban.startsWith("Ini jawaban")); j.cancelAndJoin()
        }
    }
    @Test fun `app ditinggal lalu dibuka lagi di tengah jawaban`() = runBlocking {
        FakeServer(10).use { t ->
            val n = nouride(t); val o = Chat(n, FakeServer.AGENT); val k = o.kirim("w".repeat(400))
            repeat(3) { val j = launch(Dispatchers.Default) { o.ikuti(k.sessionId, k.chatId, FakeServer.GATEWAY) }; delay(150); j.cancelAndJoin(); delay(120) }
            val j = launch(Dispatchers.Default) { o.ikuti(k.sessionId, k.chatId, FakeServer.GATEWAY) }; val g = selesai(o).giliran.single(); j.cancelAndJoin()
            assertEquals(n.riwayat(FakeServer.SESI).single().reply, g.jawaban); assertTrue(g.pertanyaan.startsWith("www"))
        }
    }
    @Test fun `riwayat gagal diambil tidak mematikan obrolan`() = runBlocking {
        FakeServer(5).use { t ->
            val n = nouride(t); val o = Chat(n, FakeServer.AGENT, EventStream(n, jeda = { delay(5) })); val k = o.kirim("v".repeat(200)); t.jatuhkanRiwayat = 6
            val j = launch(Dispatchers.Default) { o.ikuti(k.sessionId, k.chatId, FakeServer.GATEWAY) }
            assertTrue("v".repeat(200) in selesai(o).giliran.single().jawaban); assertEquals(0, t.jatuhkanRiwayat); j.cancelAndJoin()
        }
    }
    @Test fun `server diam dianggap mati`() = runBlocking {
        FakeServer(1).use { t ->
            val n = nouride(t); var putus = 0
            withTimeout(8_000) { EventStream(n, jeda = { delay(1) }, batasDiamDetik = 1).ikuti(FakeServer.CHAT, FakeServer.GATEWAY).first { it is Kabar.Putus && ++putus == 2 } }; Unit
        }
    }
    @Test fun `artifact cuma menjawab iframe, dan alamatnya diperiksa`() = runBlocking {
        FakeServer().use { t ->
            val n = nouride(t); val u = n.bukaArtifact(HalamanArtifact(FakeServer.AGENT, "artifacts/patungan/index.html"), "a".repeat(16))
            fun buka(dest: String) = n.http.newCall(Request.Builder().url(u).header("Sec-Fetch-Dest", dest).build()).execute().use { it.code }
            assertEquals(404, buka("document")); assertEquals(200, buka("iframe"))
        }
    }
}
