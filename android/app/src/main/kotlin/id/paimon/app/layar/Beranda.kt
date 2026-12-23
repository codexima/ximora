package id.paimon.app.layar

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.paimon.app.R
import id.paimon.app.Tempat
import id.paimon.app.rupa.Kepala
import id.paimon.app.rupa.LocalWarna
import id.paimon.app.rupa.Tegel
import id.paimon.app.rupa.Tombol
import id.paimon.app.rupa.TombolIkon
import id.paimon.core.Berkas
import id.paimon.core.Obrolan

/** Mulai obrolan baru, di dalam proyek atau tidak. */
suspend fun mulai(p: Pemandu, proyek: String?, teks: String, berkas: List<Berkas>) {
    val pusat = p.pusat
    if (!pusat.rumah.isi.value.siap) pusat.rumah.segarkan()
    val t = Tempat.dari(Obrolan(pusat.nouride, proyek ?: pusat.rumah.isi.value.utama).kirim(teks, berkas))
    p.ganti(Tujuan.obrolan(t)); pusat.rumah.segarkan()
}

private val CONTOH = listOf("Bikin kalkulator patungan makan", "Hapus log bulan lalu", "Bantu aku pilih satu")

@Composable
fun Beranda(p: Pemandu, proyekAwal: String?) {
    val isi by p.pusat.rumah.isi.collectAsStateWithLifecycle(); var proyek by rememberSaveable { mutableStateOf(proyekAwal) }; val w = LocalWarna.current
    Column(Modifier.fillMaxSize()) {
        Kepala("", { if (proyekAwal == null) TombolIkon(R.drawable.ik_menu, "Buka menu") { p.bukaMenu() } else TombolIkon(R.drawable.ik_kembali, "Kembali") { p.kembali() } })
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp), Arrangement.spacedBy(12.dp)) {
            Tegel(proyek ?: "paimon", Modifier.fillMaxWidth().height(112.dp).clip(RoundedCornerShape(24.dp)), 56.dp)
            Spacer(Modifier.height(4.dp))
            Text("Bismillah, mulai dari mana?", Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineMedium)
            KotakPesan(p, "Tulis apa aja", proyek = isi.proyek.find { it.id == proyek }, daftarProyek = isi.proyek, pilihProyek = { proyek = it }) { teks, berkas -> mulai(p, proyek, teks, berkas) }
            if (proyekAwal == null) {
                CONTOH.forEach { c -> Tombol(c) { p.coba { mulai(p, proyek, c, emptyList()) } } }
                Text("Yang menjawab masih server tiruan di dalam HP ini, belum Nouride.", Modifier.padding(vertical = 8.dp), color = w.redup, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}
