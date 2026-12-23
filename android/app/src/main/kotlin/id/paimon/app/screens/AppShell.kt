package id.paimon.app.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.paimon.app.PaimonApplication
import id.paimon.app.R
import id.paimon.app.Tempat
import id.paimon.app.ui.BarisPilih
import id.paimon.app.ui.Ikon
import id.paimon.app.ui.Lambang
import id.paimon.app.ui.LocalPaimonColors
import id.paimon.app.ui.Tombol
import id.paimon.app.ui.TombolIkon
import id.paimon.core.HalamanArtifact
import id.paimon.core.SesiKawat
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Satu layar di tumpukan. Disimpan sebagai teks, jadi selamat waktu Android mematikan app di latar. */
data class Tujuan(val jenis: String, val isi: List<String> = emptyList()) {
    val tempat get() = Tempat(isi[0], isi[1], isi[2], isi[3])
    companion object {
        fun beranda(proyek: String? = null) = Tujuan("beranda", listOfNotNull(proyek))
        fun obrolan(t: Tempat) = Tujuan("obrolan", listOf(t.sesi, t.agent, t.chat, t.gateway))
        fun proyek(id: String) = Tujuan("proyek", listOf(id))
        fun artifact(h: HalamanArtifact, judul: String, dari: Tempat? = null) = Tujuan("artifact", listOf(h.agent, h.path, judul) + (dari?.let { listOf(it.sesi, it.agent, it.chat, it.gateway) }.orEmpty()))
    }
}

/** Pindah layar, dan mengabarkan kegagalan tanpa menutup layarnya. */
class Pemandu(val tumpukan: SnapshotStateList<Tujuan>, val pusat: PaimonApplication, private val kabar: SnackbarHostState, private val kerja: kotlinx.coroutines.CoroutineScope) {
    fun ke(t: Tujuan) { if (tumpukan.last() != t) tumpukan += t }
    /** Pindah tab: tumpukannya mulai lagi, dan tombol kembali pulang ke tab Obrolan sebelum keluar. */
    fun utama(t: Tujuan) { val baru = listOf(Tujuan("obrolan-semua"), t).distinct(); if (tumpukan.toList() != baru) { tumpukan.clear(); tumpukan += baru } }
    fun ganti(t: Tujuan) { tumpukan[tumpukan.lastIndex] = t }
    fun kembali() { if (tumpukan.size > 1) tumpukan.removeAt(tumpukan.lastIndex) }
    fun coba(gagal: () -> Unit = {}, aksi: suspend () -> Unit) = kerja.launch { try { aksi() } catch (e: CancellationException) { throw e } catch (e: Exception) { gagal(); kabari(e.message ?: "Ada yang gagal. Coba lagi.") } }
    fun kabari(teks: String) { kerja.launch { kabar.currentSnackbarData?.dismiss(); kabar.showSnackbar(teks) } }
}

private val PenyimpanTumpukan = Saver<SnapshotStateList<Tujuan>, ArrayList<String>>(
    save = { l -> ArrayList(l.map { t -> (listOf(t.jenis) + t.isi).joinToString("\u0000") }) },
    restore = { l -> mutableStateListOf<Tujuan>().apply { addAll(l.map { s -> s.split("\u0000").let { Tujuan(it[0], it.drop(1)) } }) } },
)

private val TAB = listOf(Triple("obrolan-semua", "Obrolan", R.drawable.ic_chat), Triple("daftar-proyek", "Proyek", R.drawable.ic_project), Triple("galeri", "Artifacts", R.drawable.ic_artifact))

/** Tiga tab di bawah. Bar-nya hilang begitu masuk ke obrolan atau artifact, supaya kotak pesan dapat tempat paling bawah. */
@Composable
fun AppShell(pusat: PaimonApplication) {
    val w = LocalPaimonColors.current; val kerja = rememberCoroutineScope(); val kabar = remember { SnackbarHostState() }
    val tumpukan = rememberSaveable(saver = PenyimpanTumpukan) { mutableStateListOf(Tujuan("obrolan-semua")) }
    val pemandu = remember { Pemandu(tumpukan, pusat, kabar, kerja) }
    val simpanan = rememberSaveableStateHolder(); val kini = tumpukan.last(); val diTab = TAB.any { it.first == kini.jenis }
    LifecycleResumeEffect(Unit) { pemandu.coba { pusat.rumah.segarkan() }; onPauseOrDispose {} }
    LaunchedEffect(kini.jenis) { if (diTab) pemandu.coba { pusat.rumah.segarkan() } }
    BackHandler(tumpukan.size > 1) { pemandu.kembali() }

    Column(Modifier.fillMaxSize().background(w.latar).windowInsetsPadding(WindowInsets.safeDrawing), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.weight(1f).widthIn(max = 760.dp).fillMaxWidth()) {
            simpanan.SaveableStateProvider("${tumpukan.size}|$kini") { Box(Modifier.fillMaxSize()) { when (kini.jenis) {
                "obrolan" -> ChatScreen(pemandu, kini.tempat)
                "proyek" -> LayarProyek(pemandu, kini.isi[0])
                "daftar-proyek" -> DaftarProyek(pemandu)
                "proyek-baru" -> ProyekBaru(pemandu)
                "galeri" -> Galeri(pemandu)
                "artifact" -> ArtifactScreen(pemandu, HalamanArtifact(kini.isi[0], kini.isi[1]), kini.isi[2], if (kini.isi.size > 3) Tujuan("obrolan", kini.isi.drop(3)).tempat else null)
                "sambungan" -> ConnectionScreen(pemandu)
                "tes" -> SandboxTestScreen(pemandu)
                "beranda" -> HomeScreen(pemandu, kini.isi.firstOrNull())
                else -> DaftarObrolan(pemandu)
            } } }
            SnackbarHost(kabar, Modifier.align(Alignment.BottomCenter).padding(bottom = if (diTab) 8.dp else 84.dp))
        }
        if (diTab) NavigationBar(containerColor = w.latar, tonalElevation = 0.dp, windowInsets = WindowInsets(0, 0, 0, 0)) { TAB.forEach { (jenis, nama, ikon) ->
            NavigationBarItem(kini.jenis == jenis, { pemandu.utama(Tujuan(jenis)) }, { Icon(painterResource(ikon), null, Modifier.size(23.dp)) }, label = { Text(nama) }, colors = NavigationBarItemDefaults.colors(selectedIconColor = w.diAksen, selectedTextColor = w.tinta, indicatorColor = w.aksen, unselectedIconColor = w.redup, unselectedTextColor = w.redup))
        } }
    }
}

/** Tab pertama: mulai yang baru, atau lanjutkan yang lama. */
@Composable
private fun DaftarObrolan(p: Pemandu) {
    val w = LocalPaimonColors.current; val isi by p.pusat.rumah.isi.collectAsStateWithLifecycle(); val gaya = MaterialTheme.typography
    var cari by rememberSaveable { mutableStateOf("") }; var ketemu by remember { mutableStateOf<List<SesiKawat>?>(null) }
    // Nouride mencari di judul dan pertanyaan pertama; selama menunggu, yang sudah ada disaring di sini.
    LaunchedEffect(cari) { ketemu = null; if (cari.isBlank()) return@LaunchedEffect; delay(300); try { ketemu = p.pusat.rumah.cari(cari) } catch (e: CancellationException) { throw e } catch (e: Exception) { p.kabari(e.message ?: "Pencariannya gagal.") } }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 6.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { Lambang(); Text("PAIMON", Modifier.weight(1f).semantics { heading() }, style = gaya.titleLarge); TombolIkon(R.drawable.ic_connection, "Sambungan") { p.ke(Tujuan("sambungan")) } }
        Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), Arrangement.spacedBy(10.dp)) {
            Tombol("Obrolan baru", Modifier.fillMaxWidth(), utama = true, ikon = R.drawable.ic_compose) { p.ke(Tujuan.beranda()) }
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(w.petak).heightIn(min = 48.dp).padding(start = 16.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                Ikon(R.drawable.ic_search, warna = w.redup, ukuran = 18.dp)
                BasicTextField(cari, { cari = it }, Modifier.weight(1f).heightIn(min = 48.dp).testTag("cari").semantics { contentDescription = "Cari obrolan" }, singleLine = true, textStyle = gaya.bodyLarge.copy(color = w.tinta), cursorBrush = SolidColor(w.aksen), decorationBox = { d -> Box(contentAlignment = Alignment.CenterStart) { if (cari.isEmpty()) Text("Cari obrolan", color = w.redup, style = gaya.bodyLarge); d() } })
                if (cari.isNotEmpty()) TombolIkon(R.drawable.ic_close, "Kosongkan pencarian") { cari = "" }
            }
        }
        val daftar = ketemu ?: if (cari.isBlank()) isi.obrolan else isi.obrolan.filter { it.title.orEmpty().contains(cari.trim(), true) }
        LazyColumn(Modifier.weight(1f).padding(horizontal = 8.dp).testTag("daftar-obrolan")) {
            if (daftar.isEmpty()) item { Text(if (cari.isBlank()) (if (isi.siap) "Belum ada obrolan. Mulai yang pertama dari tombol di atas." else "Lagi diambil…") else "Nggak ada yang cocok.", Modifier.padding(12.dp), color = w.redup, style = gaya.bodyMedium) }
            items(daftar, key = { it.id }) { s -> BarisPilih(s.title ?: "Obrolan baru", if (s.running) "Lagi kerja" else listOfNotNull(isi.namaProyek(s.agentId), lalu(s.updatedAt)).joinToString(", "), benih = s.agentId.takeIf { isi.namaProyek(it) != null } ?: "paimon") { p.ke(Tujuan.obrolan(Tempat.dari(s))) } }
        }
    }
}

fun lalu(pada: Long, kini: Long = System.currentTimeMillis()): String {
    val m = (kini - pada) / 60_000
    return when { m < 1 -> "baru saja"; m < 60 -> "$m menit lalu"; m < 24 * 60 -> "${m / 60} jam lalu"; m < 7 * 24 * 60 -> "${m / 1440} hari lalu"; else -> java.text.SimpleDateFormat("d MMM", java.util.Locale.forLanguageTag("id-ID")).format(java.util.Date(pada)) }
}
