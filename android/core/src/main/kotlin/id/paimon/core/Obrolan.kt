package id.paimon.core

import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import java.io.IOException

data class Giliran(val id: String, val pertanyaan: String, val jawaban: String, val keadaan: Keadaan, val langkah: List<Langkah> = emptyList(), val artifact: List<HalamanArtifact> = emptyList(), val sibuk: String? = null, val galat: String? = null, val izin: IzinAlat? = null, val pilihan: List<String> = emptyList(), val lampiran: List<String> = emptyList())
/** Yang mau dijalankan agent, ditunjukkan utuh sebelum tombolnya bisa dipencet. */
data class IzinAlat(val id: String, val judul: String, val isi: String, val bisaSeterusnya: Boolean, val putusan: Putusan? = null)

fun izinDari(a: IzinKawat): IzinAlat {
    val p = a.preview
    val isi = if (p?.kind == "command") p.command else p?.hunk?.joinToString("\n") { "${it.sign} ${it.text}" } ?: p?.path ?: p?.json
    val judul = when (p?.kind) { "command" -> "Mau menjalankan perintah"; "new_file" -> "Mau bikin file baru"; "overwrite" -> "Mau menimpa file"; "edit" -> "Mau mengubah ${p.path ?: "file"}"; else -> "Mau memakai ${a.tool}" }
    return IzinAlat(a.id, judul, listOfNotNull(isi, a.reason).filter { it.isNotEmpty() }.joinToString("\n\n"), a.grantable)
}

data class LayarObrolan(val giliran: List<Giliran> = emptyList(), val nyambung: Boolean = false, val pesan: String? = null)

/** Satu obrolan yang terbuka: riwayat ditambah aliran langsung, tanpa dobel. */
class Obrolan(private val nouride: Nouride, private val agent: String, private val aliran: Aliran = Aliran(nouride), sesiAwal: String? = null) {
    private val hidup = linkedMapOf<String, TurnHidup>()
    private val sibuk = mutableMapOf<String, String>()
    private val izin = mutableMapOf<String, IzinAlat>()
    @Volatile private var riwayat = emptyList<TurnKawat>()
    private var tempat: Pair<String, String>? = null
    var sesi: String? = sesiAwal; private set
    private val _layar = MutableStateFlow(LayarObrolan())
    val layar: StateFlow<LayarObrolan> = _layar

    suspend fun kirim(teks: String, berkas: List<Berkas> = emptyList()): Terkirim =
        nouride.kirim(teks, sesi, agent, if (berkas.isEmpty()) emptyList() else nouride.unggah(berkas)).also { sesi = it.sessionId }
    suspend fun hentikan() { tempat?.let { (chat, gateway) -> nouride.hentikan(chat, gateway, agent) } }
    suspend fun jawab(id: String, putusan: Putusan) {
        nouride.jawabIzin(id, putusan)
        synchronized(izin) { izin[id]?.let { izin[id] = it.copy(putusan = putusan) } }
        _layar.update { l -> l.copy(giliran = l.giliran.map { g -> if (g.izin?.id == id) g.copy(izin = g.izin.copy(putusan = putusan)) else g }) }
    }

    /** Riwayat diambil sesudah aliran terbuka, jadi tidak ada baris yang jatuh di antaranya. */
    suspend fun ikuti(sesi: String, chatId: String, gateway: String) {
        this.sesi = sesi; tempat = chatId to gateway
        var gagal = 0
        while (true) try {
            // Selama tidak diikuti, barisnya terlewat: mulai bersih, `muat` mengisinya lagi.
            hidup.clear(); sibuk.clear()
            aliran.ikuti(chatId, gateway).collect { k ->
                when (k) {
                    Kabar.Nyambung -> { muat(sesi); gagal = 0; _layar.update { it.copy(nyambung = true, pesan = null) } }
                    Kabar.MuatUlang -> { hidup.clear(); sibuk.clear(); muat(sesi) }
                    is Kabar.Datang -> datang(sesi, k.baris)
                    is Kabar.Sibuk -> sibuk[k.turnId] = k.teks
                    is Kabar.Putus -> _layar.update { it.copy(nyambung = false, pesan = k.sebab) }
                }
                ambilIzin()
                gambar()
            }
        } catch (e: TokenDitolak) { throw e } catch (e: IOException) {
            // Alirannya terbuka tapi riwayatnya gagal diambil: yang sudah tergambar tetap, lalu ulang dari awal.
            _layar.update { it.copy(nyambung = false, pesan = e.message ?: "Sambungannya putus.") }
            aliran.tunggu(gagal++)
        }
    }

    private suspend fun datang(sesi: String, b: Baris) {
        val id = b.turnId ?: return
        sibuk.remove(id)
        // Baris susulan dari turn yang sudah selesai (`usage`, `compact`) tidak membuka turn baru.
        if (id !in hidup && riwayat.any { it.id == id }) return
        val t = hidup.getOrPut(id) { TurnHidup(id) }
        if (!t.ambil(b)) return
        // Pilihan jawaban dan lampiran cuma ada di riwayat, jadi turn yang selesai dibaca ulang dari sana.
        if (b.kind == "turn" && t.keadaan != Keadaan.Jalan) { gambar(); for (n in 0..1) { delay(150L * n); coba { riwayat = nouride.riwayat(sesi) }; if (riwayat.any { it.id == id }) { hidup.remove(id); break } } }
    }
    /** Juga buat obrolan yang dibuka waktu izinnya sudah ditunggu: permintaannya tidak datang lagi lewat aliran. */
    private suspend fun ambilIzin() { for (t in hidup.values.filter { it.keadaan == Keadaan.Jalan }) t.bacaan().tungguIzin?.let { id -> if (synchronized(izin) { id !in izin }) coba { izinDari(nouride.izin(id)).let { synchronized(izin) { izin[id] = it } } } } }
    /** Gagalnya boleh dilewatkan: yang sudah tergambar tetap benar, cuma kurang lengkap. */
    private suspend fun coba(kerja: suspend () -> Unit) { try { kerja() } catch (e: TokenDitolak) { throw e } catch (_: IOException) {} }

    private suspend fun muat(sesi: String) {
        riwayat = nouride.riwayat(sesi)
        val t = nouride.yangJalan(sesi) ?: return
        // Yang sedang jalan, atau selesai persis di antara dua permintaan tadi, tidak ada di riwayat: dibaca dari awal turn.
        if (t.id in hidup || riwayat.any { it.id == t.id }) return
        val baru = TurnHidup(t.id); var sejak = 0L
        do { val h = nouride.baris("turn" to t.id, "since" to "$sejak", "limit" to "1000"); h.events.forEach(baru::ambil); val maju = h.next > sejak; sejak = h.next } while (h.events.size == 1000 && maju)
        hidup[t.id] = baru
    }

    private fun gambar() {
        val lama = riwayat.filter { it.id !in hidup }.sortedBy { it.startedAt }.map { t -> baca(t.steps, true).let { Giliran(t.id, if (t.system) "" else t.prompt, t.reply, keadaanDari(t.status), it.langkah, it.artifact, galat = t.error, pilihan = t.question?.choices.orEmpty(), lampiran = t.attachments.filter { f -> f.direction == "in" }.map { f -> f.name }) } }
        val baru = hidup.values.filter { !it.sampingan }.map { t -> t.bacaan().let { Giliran(t.id, t.pertanyaan, t.jawaban, t.keadaan, it.langkah, it.artifact, sibuk[t.id].takeIf { _ -> t.keadaan == Keadaan.Jalan }, t.galat, it.tungguIzin?.let { id -> synchronized(izin) { izin[id] } }) } }
        _layar.update { it.copy(giliran = lama + baru) }
    }
}
