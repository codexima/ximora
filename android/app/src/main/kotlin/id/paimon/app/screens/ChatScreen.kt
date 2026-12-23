package id.paimon.app.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import id.paimon.app.R
import id.paimon.app.Tempat
import id.paimon.app.ui.BarisPilih
import id.paimon.app.ui.Ikon
import id.paimon.app.ui.Kepala
import id.paimon.app.ui.LocalPaimonColors
import id.paimon.app.ui.Tombol
import id.paimon.app.ui.TombolIkon
import id.paimon.app.ui.RichText
import id.paimon.core.Giliran
import id.paimon.core.IzinAlat
import id.paimon.core.Keadaan
import id.paimon.core.Chat
import id.paimon.core.Putusan
import id.paimon.core.Workspace
import kotlinx.coroutines.CancellationException

/** Aliran cuma hidup selama layarnya terlihat. */
@Composable
fun IkutiSelamaTerlihat(o: Chat, t: Tempat, p: Pemandu) {
    val hidup = LocalLifecycleOwner.current
    LaunchedEffect(o) { hidup.repeatOnLifecycle(Lifecycle.State.STARTED) { try { o.ikuti(t.sesi, t.chat, t.gateway) } catch (e: CancellationException) { throw e } catch (e: Exception) { p.kabari(e.message ?: "Obrolannya berhenti. Buka ulang app-nya.") } } }
}

@Composable
fun ChatScreen(p: Pemandu, t: Tempat) {
    val o = remember(t) { p.pusat.obrolan(t) }; val layar by o.layar.collectAsStateWithLifecycle(); val rumah by p.pusat.rumah.isi.collectAsStateWithLifecycle(); val w = LocalPaimonColors.current
    IkutiSelamaTerlihat(o, t, p)
    val gulung = rememberLazyListState(); var ikut by rememberSaveable { mutableStateOf(true) }; val akhir = layar.giliran.lastOrNull(); val jalan = akhir?.keadaan == Keadaan.Jalan
    // Layar ikut turun selama kamu di ujung bawah. Begitu digeser ke atas, dibiarkan di tempatmu.
    LaunchedEffect(gulung) { snapshotFlow { gulung.isScrollInProgress to gulung.canScrollForward }.collect { (geser, bisaTurun) -> if (geser) ikut = !bisaTurun else if (!bisaTurun && gulung.layoutInfo.totalItemsCount > 1) ikut = true } }
    LaunchedEffect(akhir, layar.giliran.size) { if (ikut && layar.giliran.isNotEmpty()) gulung.scrollToItem(layar.giliran.size) }
    LaunchedEffect(jalan) { if (!jalan && akhir != null) p.coba { p.pusat.rumah.segarkan() } }

    Column(Modifier.fillMaxSize()) {
        val sesi = rumah.obrolan.find { it.id == t.sesi }; var menu by remember { mutableStateOf(false) }; var yakin by remember { mutableStateOf(false) }
        Kepala(sesi?.title ?: "Obrolan baru", { TombolIkon(R.drawable.ic_back, "Kembali") { p.kembali() } }, rumah.namaProyek(t.agent)) {
            rumah.proyek.find { it.id == t.agent }?.let { TombolIkon(R.drawable.ic_project, "Buka proyek ${it.nama}") { p.ke(Tujuan.proyek(it.id)) } }
            Box { TombolIkon(R.drawable.ic_more, "Pilihan lain") { menu = true }; DropdownMenu(menu, { menu = false }, containerColor = w.angkat) { DropdownMenuItem({ Text("Hapus obrolan") }, { menu = false; yakin = true }) } }
        }
        if (yakin) AlertDialog({ yakin = false }, { Tombol("Hapus", utama = true) { yakin = false; p.coba { p.pusat.rumah.hapus(t.sesi); p.kembali() } } }, dismissButton = { Tombol("Batal") { yakin = false } }, title = { Text("Hapus obrolan ini?") }, text = { Text("Isinya hilang dari Nouride juga, dan nggak bisa dibalikin.") })
        if (!layar.nyambung && layar.pesan != null) Text("Lagi nyambung lagi. Yang sudah ada tetap bisa dibaca.", Modifier.fillMaxWidth().background(w.petak).padding(horizontal = 16.dp, vertical = 10.dp).semantics { liveRegion = LiveRegionMode.Polite }, style = MaterialTheme.typography.bodySmall)
        LazyColumn(Modifier.weight(1f).fillMaxWidth().testTag("isi-obrolan"), gulung, contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(24.dp)) {
            if (layar.giliran.isEmpty()) item { Text("Lagi dibuka…", color = w.redup) }
            items(layar.giliran, key = { it.id }) { g -> SatuGiliran(p, t, o, g, g === akhir) }
            item(key = "ujung") { Box(Modifier) }
        }
        MessageInput(p, if (jalan) "Sela kerjanya" else "Balas", Modifier.padding(horizontal = 12.dp, vertical = 8.dp), jalan, henti = { p.coba { o.hentikan() } }) { teks, berkas -> ikut = true; o.kirim(teks, berkas) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SatuGiliran(p: Pemandu, t: Tempat, o: Chat, g: Giliran, akhir: Boolean) = Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp)) {
    val w = LocalPaimonColors.current; val gaya = MaterialTheme.typography
    if (g.pertanyaan.isNotEmpty() || g.lampiran.isNotEmpty()) Column(Modifier.align(Alignment.End).padding(start = 40.dp).clip(RoundedCornerShape(20.dp)).background(w.petak).padding(horizontal = 16.dp, vertical = 11.dp), Arrangement.spacedBy(6.dp)) {
        g.lampiran.forEach { Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) { Ikon(R.drawable.ic_file, warna = w.redup, ukuran = 17.dp); Text(it, style = gaya.bodySmall) } }
        if (g.pertanyaan.isNotEmpty()) SelectionContainer { Text(g.pertanyaan, style = gaya.bodyLarge) }
    }
    if (g.langkah.isNotEmpty()) Langkah(g)
    if (g.jawaban.isNotEmpty()) RichText(g.jawaban) else if (g.keadaan == Keadaan.Jalan && g.langkah.isEmpty()) Text("Lagi mikir…", color = w.redup, style = gaya.bodyMedium)
    g.izin?.let { KartuIzin(it, g.keadaan == Keadaan.Jalan) { putusan -> p.coba { o.jawab(it.id, putusan) } } }
    g.artifact.forEach { a -> BarisPilih(Workspace.rapikan(a.nama), if (a.path.endsWith(".md")) "Tulisan" else if (a.path.endsWith(".csv")) "Tabel" else "Halaman, ketuk buat buka", Modifier.border(1.dp, w.garis, RoundedCornerShape(16.dp)), benih = a.id) { p.ke(Tujuan.artifact(a, Workspace.rapikan(a.nama), t)) } }
    if (akhir && g.pilihan.isNotEmpty()) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { g.pilihan.forEach { x -> Tombol(x) { p.coba { o.kirim(x) } } } }
    when (g.keadaan) { Keadaan.Gagal -> "Berhenti karena gagal. ${g.galat.orEmpty()}"; Keadaan.Dihentikan -> "Dihentikan"; else -> null }?.let { Text(it, color = w.aksen, style = gaya.bodyMedium) }
}

/** Satu baris ringkas, dan rinciannya kalau diketuk. */
@Composable
private fun Langkah(g: Giliran) {
    val w = LocalPaimonColors.current; val gaya = MaterialTheme.typography; var buka by rememberSaveable(g.id) { mutableStateOf(false) }; val s = g.langkah.last(); val ukuran = g.sibuk?.substringAfter("· ")
    val ringkas = when { g.keadaan == Keadaan.Jalan && ukuran != null -> "${s.teks}, $ukuran"; g.keadaan == Keadaan.Jalan -> s.teks; else -> "${g.langkah.size} langkah" + if (g.langkah.any { it.keadaan == Keadaan.Gagal }) ", ada yang gagal" else "" }
    Column {
        Row(Modifier.clip(RoundedCornerShape(12.dp)).clickable(role = Role.Button, onClickLabel = if (buka) "Tutup rincian" else "Lihat rincian") { buka = !buka }.heightIn(min = 48.dp).padding(end = 8.dp), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) { Text(ringkas, Modifier.weight(1f, false), color = w.redup, style = gaya.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis); Ikon(if (buka) R.drawable.ic_expand else R.drawable.ic_forward, warna = w.redup, ukuran = 16.dp) }
        if (buka) Column(Modifier.clip(RoundedCornerShape(14.dp)).background(w.petak).fillMaxWidth().padding(14.dp), Arrangement.spacedBy(10.dp)) { g.langkah.forEach { l -> Column { Text(l.teks + when (l.keadaan) { Keadaan.Gagal -> ", gagal"; Keadaan.Jalan -> ", lagi jalan"; else -> "" }, color = if (l.keadaan == Keadaan.Gagal) w.aksen else w.tinta, style = gaya.bodyMedium); l.rinci?.let { Text(it, color = w.redup, style = gaya.bodySmall) } } } }
    }
}

/** Perintah lengkapnya selalu terbaca di atas tombolnya. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun KartuIzin(i: IzinAlat, hidup: Boolean, jawab: (Putusan) -> Unit) {
    val w = LocalPaimonColors.current; val gaya = MaterialTheme.typography
    Column(Modifier.fillMaxWidth().border(1.5.dp, w.aksen, RoundedCornerShape(18.dp)).padding(16.dp).testTag("kartu-izin"), Arrangement.spacedBy(12.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) { Ikon(R.drawable.ic_permission, warna = w.aksen); Text(i.judul, style = gaya.titleSmall) }
        if (i.isi.isNotEmpty()) SelectionContainer { Text(i.isi, Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(w.petak).horizontalScroll(rememberScrollState()).padding(12.dp).widthIn(min = 200.dp), style = gaya.bodySmall.copy(fontFamily = FontFamily.Monospace)) }
        when {
            i.putusan != null -> Text(when (i.putusan!!) { Putusan.Sekali -> "Kamu izinkan sekali"; Putusan.Seterusnya -> "Kamu izinkan seterusnya"; Putusan.Tolak -> "Kamu tolak" }, color = w.redup, style = gaya.bodyMedium)
            hidup -> FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { Tombol("Sekali ini", utama = true) { jawab(Putusan.Sekali) }; if (i.bisaSeterusnya) Tombol("Selalu") { jawab(Putusan.Seterusnya) }; Tombol("Tolak") { jawab(Putusan.Tolak) } }
            else -> Text("Sudah lewat", color = w.redup, style = gaya.bodyMedium)
        }
    }
}
