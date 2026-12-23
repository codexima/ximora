package id.paimon.core

import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import java.text.Normalizer

/** Satu proyek itu satu agent, ditambah satu koleksi file yang cuma dibaca agent itu. */
data class Proyek(val id: String, val nama: String, val keterangan: String, val model: String)
data class IsiProyek(val instruksi: String, val catatan: String, val berkas: List<DokumenKawat>)
data class KartuArtifact(val halaman: HalamanArtifact, val judul: String, val jenis: String)
data class WorkspaceState(val siap: Boolean = false, val utama: String = "", val proyek: List<Proyek> = emptyList(), val obrolan: List<SesiKawat> = emptyList(), val artifact: List<KartuArtifact> = emptyList()) {
    fun obrolanDi(proyek: String?) = obrolan.filter { it.agentId == (proyek ?: utama) }
    fun namaProyek(agent: String) = proyek.find { it.id == agent }?.nama
}

/** Daftar-daftar di luar obrolan: obrolan lama, proyek, dan artifact. */
class Workspace(private val nouride: Nouride) {
    private val _isi = MutableStateFlow(WorkspaceState())
    val isi: StateFlow<WorkspaceState> = _isi
    @Volatile private var agents = emptyList<AgentKawat>()

    suspend fun segarkan() {
        val s = nouride.status(); agents = s.agents
        val utama = (agents.find { it.id == s.orchestrator } ?: agents.firstOrNull())?.id.orEmpty()
        val sesi = nouride.daftarSesi().filter { it.kind == null || it.kind == "private" }
        _isi.update { it.copy(siap = true, utama = utama, proyek = agents.filter { a -> a.enabled && a.id != utama }.map { a -> Proyek(a.id, a.displayName.ifEmpty { a.id }, a.headline.orEmpty(), a.model) }, obrolan = sesi.sortedByDescending { x -> x.updatedAt }) }
    }
    /** Nouride mencari di judul dan pertanyaan pertama. */
    suspend fun cari(teks: String) = nouride.daftarSesi(teks.trim()).filter { it.kind == null || it.kind == "private" }
    suspend fun hapus(sesi: String) { nouride.hapusSesi(sesi); _isi.update { it.copy(obrolan = it.obrolan.filter { x -> x.id != sesi }) } }

    /** Daftarnya diberikan lewat obrolan, jadi satu obrolan milik tiap agent cukup. */
    suspend fun muatArtifact(proyek: String? = null) = coroutineScope {
        val rumah = _isi.value
        val hasil = (if (proyek != null) listOf(proyek) else agents.filter { it.enabled }.map { it.id }).map { agent ->
            async { rumah.obrolan.find { it.agentId == agent }?.let { s -> agent to nouride.artifactSesi(s.id).map { HalamanArtifact(agent, it.path) }.distinctBy { it.id }.map { h -> async { kartu(h) } }.awaitAll() } }
        }.awaitAll().filterNotNull()
        _isi.update { it.copy(artifact = it.artifact.filter { a -> hasil.none { h -> h.first == a.halaman.agent } } + hasil.flatMap { h -> h.second }) }
    }
    private suspend fun kartu(h: HalamanArtifact): KartuArtifact {
        val t = try { nouride.tentang(h) } catch (_: DitolakNouride) { TentangArtifact() }
        val jenis = JENIS[t.kind] ?: t.kind
        return KartuArtifact(t.pages.firstOrNull()?.let { h.copy(path = it.path) } ?: h, t.title ?: rapikan(h.nama), if (t.pages.size > 1) "$jenis, ${t.pages.size} halaman" else jenis)
    }

    suspend fun bukaProyek(id: String): IsiProyek = coroutineScope {
        val instruksi = async { nouride.berkas(id, "SOUL.md") }; val catatan = async { nouride.berkas(id, "MEMORY.md") }
        val berkas = async { koleksi(id)?.let { nouride.dokumen(it) }.orEmpty() }
        IsiProyek(instruksi.await(), catatan.await(), berkas.await())
    }
    suspend fun simpanInstruksi(id: String, baru: String, tadinya: String) = nouride.simpanBerkas(id, "SOUL.md", baru, tadinya)
    suspend fun buatProyek(nama: String, keterangan: String, instruksi: String, bolehPerintah: Boolean): String {
        val utama = agents.find { it.id == _isi.value.utama }
        val id = nouride.buatAgent(idBaru(nama, agents.map { it.id }.toSet()), nama.trim(), keterangan.trim(), instruksi.trim(), utama?.model.orEmpty(), utama?.provider?.ifEmpty { null }, bolehPerintah)
        segarkan()
        return id
    }
    suspend fun tambahBerkas(id: String, berkas: List<Berkas>): List<DokumenKawat> {
        val p = _isi.value.proyek.find { it.id == id }
        // Namanya bisa bentrok dengan koleksi lain, jadi ditambah id agent-nya.
        val k = koleksi(id) ?: nouride.buatKoleksi("${p?.nama ?: id} ($id)", p?.keterangan.orEmpty(), id)?.id ?: throw DitolakNouride(0, "Tempat file proyeknya belum bisa dibuat.")
        nouride.tambahDokumen(k, berkas)
        return nouride.dokumen(k)
    }
    suspend fun hapusBerkas(id: String, path: String): List<DokumenKawat> { val k = koleksi(id) ?: return emptyList(); nouride.hapusDokumen(k, path); return nouride.dokumen(k) }
    private suspend fun koleksi(id: String) = nouride.koleksi().find { !it.archived && it.agents == listOf(id) }?.id

    companion object {
        private val JENIS = mapOf("html" to "Halaman", "markdown" to "Tulisan", "table" to "Tabel", "pdf" to "PDF", "picture" to "Gambar", "video" to "Video", "audio" to "Suara")
        fun rapikan(nama: String) = nama.replace(Regex("[-_]"), " ").replaceFirstChar { it.uppercase() }
        /** Huruf kecil, angka, dan tanda hubung, tidak bentrok dengan yang sudah ada. */
        fun idBaru(nama: String, terpakai: Set<String>): String {
            val polos = Normalizer.normalize(nama.lowercase(), Normalizer.Form.NFKD).replace(Regex("[^a-z0-9]+"), "-").replace(Regex("^[^a-z]+|-+$"), "").take(26).trimEnd('-')
            val dasar = when { polos.isEmpty() -> "proyek"; polos.length < 2 -> "$polos-proyek"; else -> polos }
            return generateSequence(1) { it + 1 }.map { if (it == 1) dasar else "$dasar-$it" }.first { it !in terpakai }
        }
    }
}

/** Satu baris tabel CSV, dengan kutipan dan koma di dalamnya. */
fun bacaCsv(teks: String): List<List<String>> {
    val hasil = mutableListOf<List<String>>(); var baris = mutableListOf<String>(); val sel = StringBuilder(); var kutip = false; var i = 0
    while (i < teks.length) {
        val c = teks[i]
        when {
            kutip && c == '"' && teks.getOrNull(i + 1) == '"' -> { sel.append('"'); i++ }
            c == '"' -> kutip = !kutip
            !kutip && c == ',' -> { baris += sel.toString(); sel.clear() }
            !kutip && c == '\n' -> { baris += sel.toString().trimEnd('\r'); sel.clear(); hasil += baris; baris = mutableListOf() }
            else -> sel.append(c)
        }
        i++
    }
    if (sel.isNotEmpty() || baris.isNotEmpty()) { baris += sel.toString(); hasil += baris }
    return hasil
}
