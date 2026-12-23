package id.paimon.core

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.DeserializationStrategy
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.add
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import java.io.IOException
import java.util.concurrent.TimeUnit

class Berkas(val nama: String, val jenis: String, val isi: ByteArray)
enum class Putusan(val kawat: String) { Sekali("allow-once"), Seterusnya("allow-always"), Tolak("deny") }

class TokenDitolak : IOException("Token ditolak. Bikin yang baru di VPS, lalu sambungkan lagi.")
class DitolakNouride(val kode: Int, pesan: String) : IOException(pesan)

/** HTTPS wajib, kecuali mesin ini sendiri: di situ server tiruan hidup. */
fun alamatAman(teks: String): HttpUrl? {
    val u = teks.trim().trimEnd('/').toHttpUrlOrNull() ?: return null
    return u.takeIf { it.isHttps || it.host == "127.0.0.1" }
}

/** Cookie sesi hidup di memori saja, dan cuma dikirim balik ke Nouride yang memberinya. */
private class Toples : CookieJar {
    private var isi = emptyList<Cookie>()
    @Synchronized override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) { isi = isi.filter { lama -> cookies.none { it.name == lama.name } } + cookies }
    @Synchronized override fun loadForRequest(url: HttpUrl) = isi.filter { it.matches(url) && it.expiresAt > System.currentTimeMillis() }
}

class Nouride(val alamat: HttpUrl, private val token: () -> String?) {
    val http: OkHttpClient = OkHttpClient.Builder().cookieJar(Toples()).followRedirects(false).callTimeout(60, TimeUnit.SECONDS).build()
    private val masukSatuSatu = Any()
    @Volatile private var angkatan = 0

    fun rute(jalur: String, vararg tanya: Pair<String, String>): HttpUrl = alamat.newBuilder().addPathSegments("api/control").apply {
        jalur.split("/").forEach { addPathSegment(it) }
        tanya.forEach { (k, v) -> addQueryParameter(k, v) }
    }.build()

    /** Tukar token jadi sesi. Dua permintaan yang ditolak bersamaan cukup menukar sekali. */
    private fun masuk(dilihat: Int) = synchronized(masukSatuSatu) {
        if (dilihat != angkatan) return@synchronized
        val isi = buildJsonObject { put("token", token() ?: throw TokenDitolak()) }.toString().toRequestBody(JSON)
        http.newCall(Request.Builder().url(rute("auth/device")).post(isi).build()).execute().use {
            if (it.code == 401) throw TokenDitolak()
            if (!it.isSuccessful) throw DitolakNouride(it.code, "Nouride menjawab ${it.code} waktu masuk.")
        }
        angkatan++
    }

    /** Jalankan permintaan, dan kalau sesinya habis tukar token sekali lalu ulangi. */
    fun panggil(client: OkHttpClient = http, buat: () -> Request): Response {
        val lihat = angkatan
        val r = client.newCall(buat()).execute()
        if (r.code != 401) return r
        r.close(); masuk(lihat)
        return client.newCall(buat()).execute().also { if (it.code == 401) { it.close(); throw TokenDitolak() } }
    }

    private suspend fun <T> json(cara: DeserializationStrategy<T>, buat: Request.Builder.() -> Unit): T = withContext(Dispatchers.IO) {
        panggil { Request.Builder().apply(buat).build() }.use { r ->
            val teks = r.body?.string().orEmpty()
            if (!r.isSuccessful) throw DitolakNouride(r.code, runCatching { json.decodeFromString(JsonObject.serializer(), teks).let { it.kata("plain") ?: it.kata("error") } }.getOrNull() ?: "Nouride menjawab ${r.code}.")
            json.decodeFromString(cara, teks)
        }
    }

    suspend fun siapa(): JsonObject = json(JsonObject.serializer()) { url(rute("auth/me")) }
    suspend fun riwayat(sesi: String) = json(Riwayat.serializer()) { url(rute("sessions/$sesi/turns")) }.turns
    suspend fun yangJalan(sesi: String) = json(YangJalan.serializer()) { url(rute("sessions/$sesi/live")) }.turn
    suspend fun baris(vararg tanya: Pair<String, String>) = json(HalamanBaris.serializer()) { url(rute("events", *tanya)) }
    suspend fun kirim(teks: String, sesi: String?, agent: String, lampiran: List<BerkasTerunggah> = emptyList()) = json(Terkirim.serializer()) {
        url(rute("chat/send")).post(badan {
            if (teks.isNotEmpty()) put("text", teks)
            if (sesi != null) put("sessionId", sesi) else put("agent", agent)
            if (lampiran.isNotEmpty()) putJsonArray("attachments") { lampiran.forEach { addJsonObject { put("path", it.path); put("mimeType", it.mimeType); put("filename", it.name) } } }
        })
    }
    suspend fun unggah(berkas: List<Berkas>) = json(DaftarUnggahan.serializer()) { url(rute("chat/upload")).post(formulir(berkas)) }.files
    suspend fun hentikan(chatId: String, gateway: String, agent: String) { json(JsonObject.serializer()) { url(rute("stop")).post(badan { put("chatId", chatId); put("gateway", gateway); put("agent", agent) }) } }
    suspend fun izin(id: String) = json(SatuIzin.serializer()) { url(rute("approvals/$id")) }.approval
    /** Yang sudah dijawab di tempat lain, misalnya di Telegram, ditolak Nouride dengan 409. */
    suspend fun jawabIzin(id: String, putusan: Putusan) { json(JsonObject.serializer()) { url(rute("approvals/$id/${putusan.kawat}")).post(KOSONG) } }

    suspend fun status() = json(StatusKawat.serializer()) { url(rute("status")) }
    suspend fun daftarSesi(cari: String? = null) = json(DaftarSesi.serializer()) { url(if (cari == null) rute("sessions", "limit" to "200") else rute("sessions", "limit" to "50", "q" to cari)) }.sessions
    suspend fun hapusSesi(id: String) { json(JsonObject.serializer()) { url(rute("sessions/$id")).delete() } }
    suspend fun artifactSesi(sesi: String) = json(ArtifactSesi.serializer()) { url(rute("sessions/$sesi/artifact")) }.choices
    suspend fun tentang(h: HalamanArtifact) = json(TentangArtifact.serializer()) { url(rute("artifacts/about", "agent" to h.agent, "path" to h.path)) }
    suspend fun teks(h: HalamanArtifact) = json(TeksArtifact.serializer()) { url(rute("artifacts/text", "agent" to h.agent, "path" to h.path)) }

    suspend fun berkas(agent: String, nama: String) = json(IsiBerkas.serializer()) { url(rute("agents/$agent/files/$nama")) }.content
    /** Ditolak kalau isinya sudah berubah sejak `tadinya` dibaca, karena agent juga menulis ke sana. */
    suspend fun simpanBerkas(agent: String, nama: String, isi: String, tadinya: String) { json(JsonObject.serializer()) { url(rute("agents/$agent/files/$nama")).post(badan { put("content", isi); put("expected", tadinya) }) } }
    /** Izin otomatis selalu mati: perintah apa pun dari proyek baru tetap bertanya dulu. */
    suspend fun buatAgent(id: String, nama: String, keterangan: String, instruksi: String, model: String, penyedia: String?, bolehPerintah: Boolean) = json(AgentBaru.serializer()) {
        url(rute("setup/agent")).post(badan { put("id", id); put("display_name", nama); put("headline", keterangan.take(150)); put("system_prompt", instruksi); put("model", model); penyedia?.let { put("provider", it) }; put("allow_exec", bolehPerintah); put("auto_on", false) })
    }.id
    suspend fun koleksi() = json(DaftarKoleksi.serializer()) { url(rute("knowledge")) }.collections
    suspend fun buatKoleksi(nama: String, keterangan: String, agent: String) = json(SatuKoleksi.serializer()) { url(rute("knowledge")).post(badan { put("name", nama.take(80)); put("description", keterangan.take(300)); putJsonArray("agents") { add(agent) } }) }.collection
    suspend fun dokumen(koleksi: String) = json(DaftarDokumen.serializer()) { url(rute("knowledge/$koleksi/documents")) }.documents
    suspend fun tambahDokumen(koleksi: String, berkas: List<Berkas>) { json(JsonObject.serializer()) { url(rute("knowledge/$koleksi/documents")).post(formulir(berkas)) } }
    suspend fun hapusDokumen(koleksi: String, path: String) { json(JsonObject.serializer()) { url(rute("knowledge/$koleksi/documents", "path" to path)).delete() } }

    private fun badan(isi: JsonObjectBuilder.() -> Unit) = buildJsonObject(isi).toString().toRequestBody(JSON)
    private fun formulir(berkas: List<Berkas>): RequestBody {
        if (berkas.sumOf { it.isi.size.toLong() } > BATAS_KIRIM) throw IOException("File-nya kebesaran. Sekali kirim paling banyak 100 MB.")
        return MultipartBody.Builder().setType(MultipartBody.FORM).apply { berkas.forEach { addFormDataPart("files", it.nama, it.isi.toRequestBody(it.jenis.toMediaTypeOrNull())) } }.build()
    }
    /** Alamat bertiket untuk satu halaman artifact. Ditolak kalau bukan di `/artifact/` pada alamat yang sama. */
    suspend fun bukaArtifact(h: HalamanArtifact, kanal: String): HttpUrl {
        val src = json(AlamatArtifact.serializer()) { url(rute("artifacts/view")).post(badan { put("agent", h.agent); put("path", h.path); put("channel", kanal) }) }.src
        val u = alamat.resolve(src)
        if (u == null || u.scheme != alamat.scheme || u.host != alamat.host || u.port != alamat.port || u.pathSegments.first() != "artifact") throw IOException("Alamat artifact-nya aneh, jadi tidak dibuka.")
        return u
    }
    companion object {
        private val JSON = "application/json".toMediaType()
        private val KOSONG = ByteArray(0).toRequestBody()
        /** Batas satu kiriman lewat Cloudflare di paket Free dan Pro. */
        private const val BATAS_KIRIM = 100L * 1024 * 1024
    }
}
