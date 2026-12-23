package id.paimon.app.layar

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDrawerState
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.paimon.app.Pusat
import id.paimon.app.R
import id.paimon.app.Tempat
import id.paimon.app.rupa.Ikon
import id.paimon.app.rupa.Lambang
import id.paimon.app.rupa.LocalWarna
import id.paimon.app.rupa.TombolIkon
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
class Pemandu(val tumpukan: SnapshotStateList<Tujuan>, val pusat: Pusat, private val kabar: SnackbarHostState, private val kerja: kotlinx.coroutines.CoroutineScope, val bukaMenu: () -> Unit) {
    fun ke(t: Tujuan) { if (tumpukan.last() != t) tumpukan += t }
    /** Dari menu: tumpukannya mulai lagi, supaya tombol kembali tidak menelusuri semua yang pernah dibuka. */
    fun utama(t: Tujuan) { tumpukan.clear(); if (t.jenis != "beranda") tumpukan += Tujuan.beranda(); tumpukan += t }
    fun ganti(t: Tujuan) { tumpukan[tumpukan.lastIndex] = t }
    fun kembali() { if (tumpukan.size > 1) tumpukan.removeAt(tumpukan.lastIndex) }
    fun coba(gagal: () -> Unit = {}, aksi: suspend () -> Unit) = kerja.launch { try { aksi() } catch (e: CancellationException) { throw e } catch (e: Exception) { gagal(); kabari(e.message ?: "Ada yang gagal. Coba lagi.") } }
    fun kabari(teks: String) { kerja.launch { kabar.currentSnackbarData?.dismiss(); kabar.showSnackbar(teks) } }
}

private val PenyimpanTumpukan = Saver<SnapshotStateList<Tujuan>, ArrayList<String>>(
    save = { l -> ArrayList(l.map { t -> (listOf(t.jenis) + t.isi).joinToString("\u0000") }) },
    restore = { l -> mutableStateListOf<Tujuan>().apply { addAll(l.map { s -> s.split("\u0000").let { Tujuan(it[0], it.drop(1)) } }) } },
)

@Composable
fun Kerangka(pusat: Pusat) {
    val w = LocalWarna.current; val kerja = rememberCoroutineScope(); val laci = rememberDrawerState(DrawerValue.Closed); val kabar = remember { SnackbarHostState() }
    val tumpukan = rememberSaveable(saver = PenyimpanTumpukan) { mutableStateListOf(Tujuan.beranda()) }
    val pemandu = remember { Pemandu(tumpukan, pusat, kabar, kerja) { kerja.launch { laci.open() } } }
    val simpanan = rememberSaveableStateHolder(); val kini = tumpukan.last()
    LifecycleResumeEffect(Unit) { pemandu.coba { pusat.rumah.segarkan() }; onPauseOrDispose {} }
    LaunchedEffect(laci.isOpen) { if (laci.isOpen) pemandu.coba { pusat.rumah.segarkan() } }

    ModalNavigationDrawer(
        drawerState = laci, gesturesEnabled = kini.jenis != "artifact", scrimColor = w.tinta.copy(alpha = .45f),
        drawerContent = { ModalDrawerSheet(Modifier.widthIn(max = 320.dp), drawerContainerColor = w.laci, drawerContentColor = w.laciTinta) { Laci(pemandu, kini) { t -> kerja.launch { laci.close() }; t?.let(pemandu::utama) } } },
    ) {
        Box(Modifier.fillMaxSize().background(w.latar).windowInsetsPadding(WindowInsets.safeDrawing)) {
            BackHandler(tumpukan.size > 1) { pemandu.kembali() }
            BackHandler(laci.isOpen) { kerja.launch { laci.close() } }
            val kunci = "${tumpukan.size}|$kini"
            simpanan.SaveableStateProvider(kunci) { Box(Modifier.align(Alignment.TopCenter).widthIn(max = 760.dp).fillMaxSize()) { when (kini.jenis) {
                "obrolan" -> LayarObrolan(pemandu, kini.tempat)
                "proyek" -> LayarProyek(pemandu, kini.isi[0])
                "daftar-proyek" -> DaftarProyek(pemandu)
                "proyek-baru" -> ProyekBaru(pemandu)
                "galeri" -> Galeri(pemandu)
                "artifact" -> LayarArtifact(pemandu, HalamanArtifact(kini.isi[0], kini.isi[1]), kini.isi[2], if (kini.isi.size > 3) Tujuan("obrolan", kini.isi.drop(3)).tempat else null)
                "sambungan" -> Sambungan(pemandu)
                "tes" -> LayarUji(pemandu)
                else -> Beranda(pemandu, kini.isi.firstOrNull())
            } } }
            SnackbarHost(kabar, Modifier.align(Alignment.BottomCenter).padding(bottom = 84.dp))
        }
    }
}

/** Menu samping: tempat-tempat utama di atas, obrolan terbaru di bawahnya. */
@Composable
private fun Laci(p: Pemandu, kini: Tujuan, pilih: (Tujuan?) -> Unit) {
    val w = LocalWarna.current; val isi by p.pusat.rumah.isi.collectAsStateWithLifecycle(); val gaya = MaterialTheme.typography
    var cari by remember { mutableStateOf("") }; var ketemu by remember { mutableStateOf<List<SesiKawat>?>(null) }
    LaunchedEffect(cari) { ketemu = null; if (cari.isBlank()) return@LaunchedEffect; delay(300); try { ketemu = p.pusat.rumah.cari(cari) } catch (e: CancellationException) { throw e } catch (e: Exception) { p.kabari(e.message ?: "Pencariannya gagal.") } }
    @Composable fun Baris(teks: String, ikon: Int, pilihan: Boolean = false, klik: () -> Unit) = Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(if (pilihan) w.laciPilih else w.laci).clickable(role = Role.Button, onClick = klik).heightIn(min = 48.dp).padding(horizontal = 14.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) { Ikon(ikon, warna = w.laciTinta); Text(teks, style = gaya.titleSmall) }
    Column(Modifier.fillMaxHeight().padding(horizontal = 12.dp, vertical = 8.dp), Arrangement.spacedBy(2.dp)) {
        Row(Modifier.fillMaxWidth().padding(start = 8.dp, bottom = 6.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { Lambang(badan = w.laciTinta); Text("PAIMON", Modifier.weight(1f), style = gaya.titleLarge); TombolIkon(R.drawable.ik_tutup, "Tutup menu", warna = w.laciTinta) { pilih(null) } }
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(androidx.compose.ui.graphics.Color(0xFFFF8FAB)).clickable(role = Role.Button) { pilih(Tujuan.beranda()) }.heightIn(min = 48.dp).padding(horizontal = 14.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) { val t = androidx.compose.ui.graphics.Color(0xFF33061A); Ikon(R.drawable.ik_tulis, warna = t); Text("Obrolan baru", color = t, style = gaya.titleSmall) }
        Baris("Proyek", R.drawable.ik_proyek, kini.jenis == "daftar-proyek" || kini.jenis == "proyek") { pilih(Tujuan("daftar-proyek")) }
        Baris("Artifacts", R.drawable.ik_artifact, kini.jenis == "galeri") { pilih(Tujuan("galeri")) }
        Row(Modifier.fillMaxWidth().padding(vertical = 6.dp).clip(RoundedCornerShape(12.dp)).background(w.laciPilih).heightIn(min = 48.dp).padding(horizontal = 14.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            Ikon(R.drawable.ik_cari, warna = w.laciRedup, ukuran = 18.dp)
            BasicTextField(cari, { cari = it }, Modifier.weight(1f).semantics { contentDescription = "Cari obrolan" }, singleLine = true, textStyle = gaya.bodyMedium.copy(color = w.laciTinta), cursorBrush = SolidColor(w.laciTinta), decorationBox = { d -> Box { if (cari.isEmpty()) Text("Cari obrolan", color = w.laciRedup, style = gaya.bodyMedium); d() } })
        }
        val daftar = ketemu ?: if (cari.isBlank()) isi.obrolan else isi.obrolan.filter { it.title.orEmpty().contains(cari.trim(), true) }
        LazyColumn(Modifier.weight(1f).testTag("daftar-obrolan")) {
            if (daftar.isEmpty()) item { Text(if (cari.isBlank()) (if (isi.siap) "Belum ada obrolan." else "Lagi diambil…") else "Nggak ada yang cocok.", Modifier.padding(14.dp), color = w.laciRedup, style = gaya.bodySmall) }
            items(daftar, key = { it.id }) { s ->
                val dipilih = kini.jenis == "obrolan" && kini.isi[0] == s.id
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(if (dipilih) w.laciPilih else w.laci).clickable(role = Role.Button) { pilih(Tujuan.obrolan(Tempat.dari(s))) }.heightIn(min = 52.dp).padding(horizontal = 14.dp, vertical = 7.dp), Arrangement.Center) {
                    Text(s.title ?: "Obrolan baru", maxLines = 1, overflow = TextOverflow.Ellipsis, style = gaya.bodyMedium)
                    Text(if (s.running) "Lagi kerja" else listOfNotNull(isi.namaProyek(s.agentId), lalu(s.updatedAt)).joinToString(", "), maxLines = 1, overflow = TextOverflow.Ellipsis, color = w.laciRedup, style = gaya.bodySmall)
                }
            }
        }
        Baris("Sambungan", R.drawable.ik_sambungan, kini.jenis == "sambungan") { pilih(Tujuan("sambungan")) }
    }
}

fun lalu(pada: Long, kini: Long = System.currentTimeMillis()): String {
    val m = (kini - pada) / 60_000
    return when { m < 1 -> "baru saja"; m < 60 -> "$m menit lalu"; m < 24 * 60 -> "${m / 60} jam lalu"; m < 7 * 24 * 60 -> "${m / 1440} hari lalu"; else -> java.text.SimpleDateFormat("d MMM", java.util.Locale.forLanguageTag("id-ID")).format(java.util.Date(pada)) }
}
