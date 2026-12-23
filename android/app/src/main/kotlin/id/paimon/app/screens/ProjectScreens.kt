package id.paimon.app.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.paimon.app.R
import id.paimon.app.Tempat
import id.paimon.app.ui.BarisPilih
import id.paimon.app.ui.Ikon
import id.paimon.app.ui.Kepala
import id.paimon.app.ui.LocalPaimonColors
import id.paimon.app.ui.Tegel
import id.paimon.app.ui.Tombol
import id.paimon.app.ui.TombolIkon
import id.paimon.app.ui.RichText
import id.paimon.core.IsiProyek
import id.paimon.core.KartuArtifact

@Composable
fun DaftarProyek(p: Pemandu) {
    val isi by p.pusat.rumah.isi.collectAsStateWithLifecycle(); val w = LocalPaimonColors.current
    Column(Modifier.fillMaxSize()) {
        Kepala("Proyek", { Spacer(Modifier.width(8.dp)) }) { TombolIkon(R.drawable.ic_add, "Bikin proyek") { p.ke(Tujuan("proyek-baru")) } }
        LazyColumn(Modifier.fillMaxSize().padding(horizontal = 8.dp).testTag("daftar-proyek")) {
            items(isi.proyek, key = { it.id }) { x -> BarisPilih(x.nama, listOf(x.keterangan, "${isi.obrolanDi(x.id).size} obrolan").filter { it.isNotEmpty() }.joinToString("\n"), benih = x.id) { p.ke(Tujuan.proyek(x.id)) } }
            item { Column(Modifier.padding(8.dp), Arrangement.spacedBy(12.dp)) { if (isi.siap && isi.proyek.isEmpty()) Text("Satu proyek menampung obrolan, file, dan instruksinya sendiri.", color = w.redup); Tombol("Bikin proyek", ikon = R.drawable.ic_add) { p.ke(Tujuan("proyek-baru")) } } }
        }
    }
}

@Composable
private fun Bagian(judul: String, tombol: @Composable () -> Unit = {}, isi: @Composable ColumnScope.() -> Unit) = Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
    Row(Modifier.heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) { Text(judul, Modifier.weight(1f).semantics { heading() }, style = MaterialTheme.typography.titleMedium); tombol() }
    isi()
}

@Composable
fun LayarProyek(p: Pemandu, id: String) {
    val rumah by p.pusat.rumah.isi.collectAsStateWithLifecycle(); val proyek = rumah.proyek.find { it.id == id }; val w = LocalPaimonColors.current; val gaya = MaterialTheme.typography; val c = LocalContext.current
    var isi by remember(id) { mutableStateOf<IsiProyek?>(null) }; var ubah by rememberSaveable { mutableStateOf<String?>(null) }; var sibuk by remember { mutableStateOf(false) }
    LaunchedEffect(id) { p.coba { isi = p.pusat.rumah.bukaProyek(id) }; p.coba { if (!p.pusat.rumah.isi.value.siap) p.pusat.rumah.segarkan(); p.pusat.rumah.muatArtifact(id) } }
    val ambil = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { l: List<Uri> -> if (l.isNotEmpty()) { sibuk = true; p.coba({ sibuk = false }) { val d = p.pusat.rumah.tambahBerkas(id, bacaBerkas(c, l)); isi = isi?.copy(berkas = d); sibuk = false } } }
    Column(Modifier.fillMaxSize()) {
        Kepala(proyek?.nama ?: "Proyek", { TombolIkon(R.drawable.ic_back, "Kembali") { p.kembali() } }, proyek?.keterangan)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 24.dp).testTag("isi-proyek"), Arrangement.spacedBy(18.dp)) {
            Tegel(id, Modifier.fillMaxWidth().height(88.dp).clip(RoundedCornerShape(22.dp)), 44.dp)
            Tombol("Obrolan baru di proyek ini", Modifier.fillMaxWidth(), utama = true, ikon = R.drawable.ic_compose) { p.ke(Tujuan.beranda(id)) }
            Bagian("Obrolan") { val l = rumah.obrolanDi(id); if (l.isEmpty()) Text("Belum ada obrolan di sini.", color = w.redup, style = gaya.bodyMedium); l.forEach { s -> BarisPilih(s.title ?: "Obrolan baru", if (s.running) "Lagi kerja" else lalu(s.updatedAt), ikon = R.drawable.ic_compose) { p.ke(Tujuan.obrolan(Tempat.dari(s))) } } }
            val karya = rumah.artifact.filter { it.halaman.agent == id }
            if (karya.isNotEmpty()) Bagian("Artifacts") { karya.forEach { KartuGaleri(p, it, null) } }
            Bagian("Instruksi", { if (ubah == null && isi != null) Tombol("Ubah") { ubah = isi!!.instruksi } }) {
                val u = ubah
                if (u != null) { OutlinedTextField(u, { ubah = it }, Modifier.fillMaxWidth().testTag("ubah-instruksi"), minLines = 5, shape = RoundedCornerShape(16.dp)); Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Tombol("Simpan", utama = true) { p.coba { p.pusat.rumah.simpanInstruksi(id, u, isi!!.instruksi); isi = isi!!.copy(instruksi = u); ubah = null } }; Tombol("Batal") { ubah = null } } }
                else isi?.let { if (it.instruksi.isBlank()) Text("Belum ada instruksi.", color = w.redup, style = gaya.bodyMedium) else RichText(it.instruksi) } ?: Text("Lagi diambil…", color = w.redup)
            }
            Bagian("File", { Tombol(if (sibuk) "Lagi diunggah" else "Tambah", aktif = !sibuk, ikon = R.drawable.ic_attach) { ambil.launch(arrayOf("*/*")) } }) {
                isi?.berkas?.let { l -> if (l.isEmpty()) Text("File yang kamu taruh di sini cuma dibaca proyek ini.", color = w.redup, style = gaya.bodyMedium); l.forEach { d -> Row(verticalAlignment = Alignment.CenterVertically) { Ikon(R.drawable.ic_file, Modifier.padding(end = 0.dp), w.redup); Text(d.path + if (d.status == "unreadable") ", nggak bisa dibaca" else "", Modifier.weight(1f).padding(horizontal = 12.dp), style = gaya.bodyMedium); TombolIkon(R.drawable.ic_close, "Hapus ${d.path}") { p.coba { isi = isi?.copy(berkas = p.pusat.rumah.hapusBerkas(id, d.path)) } } } } }
            }
            Bagian("Catatan agent") { Text(isi?.catatan?.ifBlank { null } ?: "Agent bakal nulis sendiri di sini.", color = w.redup, style = gaya.bodyMedium); Text("Ingatan dari obrolan masih nyampur antar proyek.", color = w.redup, style = gaya.bodySmall) }
        }
    }
}

@Composable
fun ProyekBaru(p: Pemandu) {
    var nama by rememberSaveable { mutableStateOf("") }; var ket by rememberSaveable { mutableStateOf("") }; var instruksi by rememberSaveable { mutableStateOf("") }; var perintah by rememberSaveable { mutableStateOf(false) }; var sibuk by remember { mutableStateOf(false) }; val w = LocalPaimonColors.current
    Column(Modifier.fillMaxSize()) {
        Kepala("Proyek baru", { TombolIkon(R.drawable.ic_back, "Kembali") { p.kembali() } })
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp), Arrangement.spacedBy(16.dp)) {
            val bentuk = RoundedCornerShape(16.dp)
            OutlinedTextField(nama, { nama = it.take(60) }, Modifier.fillMaxWidth().testTag("nama-proyek"), label = { Text("Nama") }, singleLine = true, shape = bentuk)
            OutlinedTextField(ket, { ket = it.take(150) }, Modifier.fillMaxWidth(), label = { Text("Buat apa") }, singleLine = true, shape = bentuk)
            OutlinedTextField(instruksi, { instruksi = it }, Modifier.fillMaxWidth().testTag("instruksi-proyek"), label = { Text("Instruksi") }, supportingText = { Text("Dibaca di tiap obrolan proyek ini.") }, minLines = 5, shape = bentuk)
            Row(Modifier.fillMaxWidth().border(1.dp, w.garis, bentuk).toggleable(perintah, role = Role.Switch) { perintah = it }.padding(16.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { Column(Modifier.weight(1f)) { Text("Boleh menjalankan perintah", style = MaterialTheme.typography.titleSmall); Text("Tiap perintah tetap nanya dulu ke kamu.", color = w.redup, style = MaterialTheme.typography.bodySmall) }; Switch(perintah, null) }
            Tombol(if (sibuk) "Lagi dibikin" else "Bikin proyek", Modifier.fillMaxWidth(), utama = true, aktif = nama.isNotBlank() && !sibuk) { sibuk = true; p.coba({ sibuk = false }) { val id = p.pusat.rumah.buatProyek(nama, ket, instruksi, perintah); p.ganti(Tujuan.proyek(id)) } }
        }
    }
}

@Composable
fun KartuGaleri(p: Pemandu, a: KartuArtifact, proyek: String?) = BarisPilih(a.judul, listOfNotNull(a.jenis, proyek).joinToString(", "), benih = a.halaman.id) { p.ke(Tujuan.artifact(a.halaman, a.judul)) }

@Composable
fun Galeri(p: Pemandu) {
    val rumah by p.pusat.rumah.isi.collectAsStateWithLifecycle(); var siap by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { p.coba({ siap = true }) { if (!p.pusat.rumah.isi.value.siap) p.pusat.rumah.segarkan(); p.pusat.rumah.muatArtifact(); siap = true } }
    Column(Modifier.fillMaxSize()) {
        Kepala("Artifacts", { Spacer(Modifier.width(8.dp)) })
        LazyColumn(Modifier.fillMaxSize().padding(horizontal = 8.dp).testTag("galeri")) {
            items(rumah.artifact, key = { it.halaman.id }) { KartuGaleri(p, it, rumah.namaProyek(it.halaman.agent)) }
            if (rumah.artifact.isEmpty()) item { Text(if (siap) "Belum ada artifact. Minta agent bikin sesuatu di obrolan, nanti kumpul di sini." else "Lagi diambil…", Modifier.padding(8.dp), color = LocalPaimonColors.current.redup) }
        }
    }
}
