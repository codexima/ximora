package id.paimon.core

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

sealed interface Kabar {
    data object Nyambung : Kabar
    data class Datang(val baris: Baris) : Kabar
    /** Dari `thinking`: apa yang sedang dikerjakan, misalnya ukuran halaman yang ditulis. */
    data class Sibuk(val turnId: String, val teks: String) : Kabar
    /** Nouride kembali ke keadaan lama: buang yang lokal, muat ulang riwayat. */
    data object MuatUlang : Kabar
    data class Putus(val sebab: String) : Kabar
}

/** Satu kejadian SSE. `data` null berarti cuma `id:`, yang tetap memajukan kursor. */
data class Potongan(val id: String?, val nama: String?, val data: String?)

/**
 * Pembaca SSE sendiri, bukan okhttp-sse: Nouride mengirim blok yang isinya cuma `id:` untuk memajukan kursor, dan
 * pustaka itu tidak memberi tahu blok tanpa data.
 */
fun bacaSse(s: BufferedSource, terima: (Potongan) -> Unit) {
    var id: String? = null; var nama: String? = null; var data: StringBuilder? = null
    while (true) {
        val b = s.readUtf8Line() ?: return
        if (b.isEmpty()) { if (id != null || data != null) terima(Potongan(id, nama, data?.toString())); id = null; nama = null; data = null; continue }
        if (b.startsWith(":")) continue
        val k = b.substringBefore(":"); val v = b.substringAfter(":", "").removePrefix(" ")
        when (k) { "id" -> id = v; "event" -> nama = v; "data" -> data = (data?.append('\n') ?: StringBuilder()).append(v) }
    }
}

/** Diam lebih lama dari ini berarti sambungannya mati: Nouride memberi tanda hidup tiap 15 detik. */
const val BATAS_DIAM_DETIK = 45L

class EventStream(private val nouride: Nouride, private val jeda: suspend (percobaan: Int) -> Unit = { n -> delay(Random.nextLong(500, minOf(30_000L, 1_000L shl minOf(n, 5)) + 500)) }, batasDiamDetik: Long = BATAS_DIAM_DETIK) {
    private val client = nouride.http.newBuilder().callTimeout(0, TimeUnit.SECONDS).readTimeout(batasDiamDetik, TimeUnit.SECONDS).build()

    suspend fun tunggu(percobaan: Int) = jeda(percobaan)

    /** Tidak pernah selesai sendiri: putus berarti sambung lagi dari kursor terakhir. Berhenti waktu pengumpulnya berhenti. */
    fun ikuti(chatId: String, gateway: String, mulai: Long? = null): Flow<Kabar> = channelFlow {
        var kursor = mulai
        var zaman: String? = null
        var percobaan = 0
        while (true) {
            val sebab = try {
                satuKali(chatId, gateway, kursor) { p ->
                    val d = p.data
                    when {
                        d == null -> p.id?.toLongOrNull()?.let { kursor = it }
                        p.nama == null -> { val b = json.decodeFromString(Baris.serializer(), d); trySendBlocking(Kabar.Datang(b)); kursor = b.seq; percobaan = 0 }
                        p.nama == "hello" -> {
                            val baru = isi(d).kata("epoch")
                            if (zaman != null && baru != zaman) trySendBlocking(Kabar.MuatUlang)
                            zaman = baru; trySendBlocking(Kabar.Nyambung)
                        }
                        p.nama == "reset" -> trySendBlocking(Kabar.MuatUlang)
                        p.nama == "gap" -> tambal(isi(d), chatId, gateway) { trySendBlocking(it) }
                        p.nama == "thinking" -> isi(d).let { trySendBlocking(Kabar.Sibuk(it.kata("turnId").orEmpty(), it.kata("text").orEmpty())) }
                    }
                }
                "selesai"
            } catch (e: CancellationException) { throw e } catch (e: TokenDitolak) { throw e } catch (e: IOException) { e.message ?: e.javaClass.simpleName } catch (e: IllegalArgumentException) { "Jawaban Nouride tidak terbaca." }
            send(Kabar.Putus(sebab))
            jeda(percobaan++)
        }
    }.flowOn(Dispatchers.IO)

    private fun kotlinx.coroutines.channels.SendChannel<Kabar>.trySendBlocking(k: Kabar) { kotlinx.coroutines.runBlocking { send(k) } }
    private fun isi(d: String) = json.decodeFromString(JsonObject.serializer(), d)

    /** Baris yang terlewat diambil halaman demi halaman. Yang sudah disapu Nouride tidak ada di mana pun: muat ulang. */
    private fun tambal(g: JsonObject, chatId: String, gateway: String, kirim: (Kabar) -> Unit) {
        if (g.kata("reason") == "swept") return kirim(Kabar.MuatUlang)
        var sejak = g.angka("since") ?: return; val sampai = g.angka("until") ?: return
        while (sejak < sampai) {
            val h = kotlinx.coroutines.runBlocking { nouride.baris("since" to "$sejak", "limit" to "1000", "chat" to chatId, "gateway" to gateway) }
            h.events.filter { it.seq <= sampai }.forEach { kirim(Kabar.Datang(it)) }
            if (h.events.isEmpty() || h.next <= sejak) return
            sejak = h.next
        }
    }

    private suspend fun satuKali(chatId: String, gateway: String, kursor: Long?, terima: (Potongan) -> Unit) = coroutineScope {
        val r = nouride.panggil(client) {
            Request.Builder().url(nouride.rute("events/stream", "frames" to "1", "tail" to "1", "chat" to chatId, "gateway" to gateway))
                .header("Accept", "text/event-stream").apply { kursor?.let { header("Last-Event-ID", "$it") } }.build()
        }
        // Bacaannya menunggu di soket: waktu pengumpulnya berhenti, soketnya ditutup dari sini.
        val penjaga = launch(start = CoroutineStart.UNDISPATCHED) { try { awaitCancellation() } finally { r.close() } }
        try { if (!r.isSuccessful) throw DitolakNouride(r.code, "Nouride menjawab ${r.code}."); runInterruptible { bacaSse(r.body!!.source(), terima) } }
        // Okio bilang begini waktu soketnya ditutup `penjaga` di sela dua bacaan.
        catch (e: IllegalStateException) { ensureActive(); throw IOException("Alirannya tertutup.", e) }
        finally { penjaga.cancel() }
    }
}
