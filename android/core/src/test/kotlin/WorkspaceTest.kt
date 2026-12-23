import id.paimon.core.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import kotlin.test.*

class WorkspaceTest {
    private fun nouride(t: FakeServer) = Nouride(alamatAman(t.alamat)!!) { t.token }
    private fun tes(kerja: suspend CoroutineScope.(FakeServer, Nouride, Workspace) -> Unit) = runBlocking { FakeServer(2, contoh = true).use { t -> val n = nouride(t); val r = Workspace(n); r.segarkan(); withTimeout(20_000) { kerja(t, n, r) } } }

    @Test fun `obrolan proyek tidak nyasar ke proyek lain`() = tes { _, _, r ->
        val i = r.isi.value; assertEquals(listOf("warung", "korea"), i.proyek.map { it.id })
        assertEquals(2, i.obrolanDi("warung").size); assertEquals(1, i.obrolanDi("korea").size); assertEquals(listOf("Beda RAM dan swap"), i.obrolanDi(null).map { it.title }); assertTrue(i.obrolanDi("korea").none { it.agentId != "korea" })
    }
    @Test fun `bikin proyek dengan instruksi dan file, izin otomatisnya mati`() = tes { _, n, r ->
        val id = r.buatProyek("Skripsi Bab 3", "Metode", "Jawab ringkas.", false); assertEquals("skripsi-bab-3", id); assertTrue(r.isi.value.proyek.any { it.nama == "Skripsi Bab 3" })
        assertEquals(listOf("catatan.md"), r.tambahBerkas(id, listOf(Berkas("catatan.md", "text/markdown", "halo".toByteArray()))).map { it.path })
        assertEquals("Jawab ringkas.", r.bukaProyek(id).instruksi); r.simpanInstruksi(id, "Jawab panjang.", "Jawab ringkas."); assertEquals("Jawab panjang.", r.bukaProyek(id).instruksi)
        assertFailsWith<DitolakNouride> { r.simpanInstruksi(id, "x", "yang lama") }; assertEquals(emptyList(), r.hapusBerkas(id, "catatan.md"))
        n.kirim("halo", null, id); r.segarkan(); assertEquals(1, r.isi.value.obrolanDi(id).size); assertEquals(2, r.isi.value.obrolanDi("warung").size)
    }
    @Test fun `galeri dari semua proyek, dan isi teksnya`() = tes { _, n, r ->
        r.muatArtifact(); val a = r.isi.value.artifact; assertEquals(setOf("Menu warung", "Harga", "Kosakata minggu 1"), a.map { it.judul }.toSet()); assertEquals(setOf("Halaman", "Tabel", "Tulisan"), a.map { it.jenis }.toSet())
        assertTrue(n.teks(a.first { it.jenis == "Tulisan" }.halaman).text.startsWith("# Kosakata"))
        r.muatArtifact("korea"); assertEquals(3, r.isi.value.artifact.size)
    }
    @Test fun `cari dan hapus obrolan`() = tes { _, _, r -> val h = r.cari("swap"); assertEquals("Beda RAM dan swap", h.single().title); r.hapus(h.single().id); r.segarkan(); assertTrue(r.isi.value.obrolanDi(null).isEmpty()) }

    private suspend fun buka(s: CoroutineScope, n: Nouride, agent: String, teks: String, berkas: List<Berkas> = emptyList()): Pair<Chat, Job> { val o = Chat(n, agent); val k = o.kirim(teks, berkas); return o to s.launch(Dispatchers.Default) { o.ikuti(k.sessionId, k.chatId, FakeServer.GATEWAY) } }
    @Test fun `izin ditunjukkan, dijawab, lalu kerjanya lanjut`() = tes { _, n, _ ->
        val (o, j) = buka(this, n, FakeServer.AGENT, "hapus log lama"); val i = o.layar.first { it.giliran.lastOrNull()?.izin != null }.giliran.last().izin!!
        assertEquals("rm -r logs/2026-11", i.isi); o.jawab(i.id, Putusan.Sekali); assertEquals("Log bulan November sudah dihapus.", o.layar.first { it.giliran.last().keadaan == Keadaan.Beres }.giliran.last().jawaban)
        assertFailsWith<DitolakNouride> { o.jawab(i.id, Putusan.Tolak) }; j.cancelAndJoin()
    }
    @Test fun `obrolan yang dibuka waktu izinnya sudah ditunggu tetap menunjukkannya`() = tes { _, n, _ ->
        val k = Chat(n, FakeServer.AGENT).kirim("hapus log lama"); delay(400)
        val o = Chat(n, FakeServer.AGENT, sesiAwal = k.sessionId); val j = launch(Dispatchers.Default) { o.ikuti(k.sessionId, k.chatId, FakeServer.GATEWAY) }
        assertEquals("rm -r logs/2026-11", o.layar.first { it.giliran.lastOrNull()?.izin != null }.giliran.last().izin!!.isi); j.cancelAndJoin()
    }
    @Test fun `pilihan jawaban muncul sesudah selesai, baris susulan tidak bikin turn hantu`() = tes { _, n, _ -> val (o, j) = buka(this, n, FakeServer.AGENT, "tolong pilih"); assertEquals(listOf("Yang ringkas", "Yang lengkap"), o.layar.first { it.giliran.lastOrNull()?.pilihan?.isNotEmpty() == true }.giliran.last().pilihan); delay(300); assertEquals(1, o.layar.value.giliran.size); j.cancelAndJoin() }
    @Test fun `lampiran sampai`() = tes { _, n, _ -> val (o, j) = buka(this, n, "korea", "lihat ini", listOf(Berkas("foto.jpg", "image/jpeg", byteArrayOf(1, 2, 3)))); val g = o.layar.first { it.giliran.lastOrNull()?.lampiran?.isNotEmpty() == true }.giliran.last(); assertEquals(listOf("foto.jpg"), g.lampiran); assertTrue(g.jawaban.startsWith("File foto.jpg")); j.cancelAndJoin() }
    @Test fun `dua obrolan jalan bersamaan tidak tercampur`() = tes { _, n, _ ->
        val (a, ja) = buka(this, n, FakeServer.AGENT, "a".repeat(300)); val (b, jb) = buka(this, n, "korea", "b".repeat(300))
        for ((o, h) in listOf(a to "a", b to "b")) { val g = o.layar.first { it.giliran.isNotEmpty() && it.giliran.all { x -> x.keadaan == Keadaan.Beres } }.giliran.single(); assertTrue(h.repeat(300) in g.jawaban) }
        ja.cancelAndJoin(); jb.cancelAndJoin()
    }
    @Test fun `berhenti di tengah`() = runBlocking { FakeServer(20).use { t -> val n = nouride(t); val (o, j) = buka(this, n, FakeServer.AGENT, "c".repeat(900)); withTimeout(20_000) { o.layar.first { (it.giliran.lastOrNull()?.jawaban?.length ?: 0) > 30 }; o.hentikan(); val g = o.layar.first { it.giliran.last().keadaan == Keadaan.Dihentikan }.giliran.single(); assertTrue(g.jawaban.length < 900) }; j.cancelAndJoin() } }
}
