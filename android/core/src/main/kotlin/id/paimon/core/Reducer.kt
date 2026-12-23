package id.paimon.core

import java.net.URLDecoder

/** Dari kejadian Nouride ke obrolan yang digambar. Aturannya sama dengan `reduce.ts` di web, dan tesnya sama. */
enum class Keadaan { Jalan, Beres, Gagal, Dihentikan }

data class Langkah(val id: Long, val teks: String, val keadaan: Keadaan, val rinci: String? = null)
data class HalamanArtifact(val agent: String, val path: String) {
    /** Satu artifact satu folder: `artifacts/<nama>/…`, selain itu filenya sendiri. */
    val id: String get() = path.split("/").let { "$agent:" + if (it[0] == "artifacts" && it.size > 2) it[1] else path }
    val nama: String get() = path.split("/").let { if (it[0] == "artifacts" && it.size > 2) it[1] else it.last() }
}
data class Bacaan(val langkah: List<Langkah>, val artifact: List<HalamanArtifact>, val tungguIzin: String?)

fun artifactDari(page: String?): HalamanArtifact? {
    val m = Regex("^/artifacts/([^/?#]+)/([^?#]+)$").find(page ?: return null) ?: return null
    fun buka(s: String) = URLDecoder.decode(s.replace("+", "%2B"), "UTF-8")
    return runCatching { HalamanArtifact(buka(m.groupValues[1]), m.groupValues[2].split("/").joinToString("/") { buka(it) }) }.getOrNull()
}

fun baca(daftar: List<LangkahKawat>, selesai: Boolean): Bacaan {
    val hasil = mutableListOf<Langkah>()
    val terbuka = mutableMapOf<String, Int>()
    val halaman = linkedMapOf<String, HalamanArtifact>()
    var tunggu: String? = null
    for (s in daftar) when (s.kind) {
        "tool" -> { hasil += Langkah(s.seq, s.text, Keadaan.Jalan); s.callId?.let { terbuka[it] = hasil.lastIndex } }
        "tool_done" -> {
            // `exit` itu perintah yang jalan dan menjawab tidak, bukan kegagalan alatnya.
            val gagal = s.outcome?.let { it != "ok" && it != "exit" } ?: s.error
            val akhir = if (gagal) Keadaan.Gagal else Keadaan.Beres
            val i = s.callId?.let(terbuka::remove)
            if (i != null) hasil[i] = hasil[i].copy(keadaan = akhir, rinci = s.text) else hasil += Langkah(s.seq, s.text, akhir)
            artifactDari(s.page)?.let { halaman.putIfAbsent(it.id, it) }
            tunggu = null
        }
        "waiting" -> { tunggu = s.approvalId; hasil += Langkah(s.seq, s.text, Keadaan.Beres) }
        "note", "retry", "compact", "reasoning" -> hasil += Langkah(s.seq, s.text.lineSequence().firstOrNull().orEmpty().take(160), Keadaan.Beres)
    }
    if (selesai) for (i in terbuka.values) hasil[i] = hasil[i].copy(keadaan = Keadaan.Gagal)
    return Bacaan(hasil, halaman.values.toList(), tunggu)
}

fun keadaanDari(status: String?): Keadaan = when (status) { "running" -> Keadaan.Jalan; "failed" -> Keadaan.Gagal; "cancelled", "interrupted" -> Keadaan.Dihentikan; else -> Keadaan.Beres }

private val JENIS_LANGKAH = setOf("reasoning", "tool", "tool_done", "note", "waiting", "steer", "steer_reply", "retry", "compact")

/** Turn yang sedang jalan. Baris yang sama boleh datang dua kali (putar ulang, sambung lagi). */
class TurnHidup(val id: String) {
    private val baris = sortedMapOf<Long, LangkahKawat>()
    private var seq = 0L
    var jawaban = ""; private set
    var pertanyaan = ""; private set
    var messageId: String? = null; private set
    var galat: String? = null; private set
    var keadaan = Keadaan.Jalan; private set
    /** Kerja delegasi di chat yang sama (`via` pada awalnya): bukan bagian obrolannya. */
    var sampingan = false; private set

    fun ambil(b: Baris): Boolean {
        if (b.seq <= seq) return false
        seq = b.seq
        val d = b.data
        when {
            b.kind == "turn" && d.kata("phase") == "start" -> { pertanyaan = d.kata("prompt").orEmpty(); messageId = d.kata("messageId"); sampingan = d.kata("via") != null }
            b.kind == "turn" -> {
                keadaan = if (d.kata("phase") == "note") Keadaan.Beres else keadaanDari(d.kata("status"))
                galat = d.kata("error")
                if (pertanyaan.isEmpty()) pertanyaan = d.kata("prompt").orEmpty()
                // Yang di baris akhir dipotong 4.000 huruf: pakai cuma kalau memang utuh.
                val utuh = d.kata("reply").orEmpty()
                val panjang = d.angka("replyChars")
                if (utuh.isNotEmpty() && (panjang == null || panjang == utuh.length.toLong())) jawaban = utuh
            }
            // Disambung di posisi `from`: Nouride boleh mengganti ekornya.
            b.kind == "reply" -> jawaban = jawaban.take((d.angka("from") ?: 0).toInt()) + d.kata("text").orEmpty()
            b.kind == "unstep" -> d["steps"].daftarAngka().forEach(baris::remove)
            b.kind in JENIS_LANGKAH -> d.angka("step")?.let { baris[it] = json.decodeFromJsonElement(LangkahKawat.serializer(), d).copy(seq = it, at = b.at, kind = b.kind) }
        }
        return true
    }
    fun bacaan() = baca(baris.values.toList(), keadaan != Keadaan.Jalan)
}
