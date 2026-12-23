package id.paimon.app.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.paimon.app.ArtifactFrame
import id.paimon.app.R
import id.paimon.app.Tempat
import id.paimon.app.ui.Kepala
import id.paimon.app.ui.LocalPaimonColors
import id.paimon.app.ui.Tabel
import id.paimon.app.ui.Tombol
import id.paimon.app.ui.TombolIkon
import id.paimon.app.ui.RichText
import id.paimon.core.HalamanArtifact
import id.paimon.core.Keadaan
import id.paimon.core.bacaCsv
import kotlinx.coroutines.CancellationException

/** Artifact layar penuh. Pesan yang dikirim dari sini masuk ke obrolan asalnya, dan hasil barunya langsung tampil di sini. */
@Composable
fun ArtifactScreen(p: Pemandu, h: HalamanArtifact, judul: String, dari: Tempat?) {
    val w = LocalPaimonColors.current; val c = LocalContext.current; val nouride = p.pusat.nouride
    var ulang by remember { mutableIntStateOf(0) }; var kabar by remember { mutableStateOf<String?>("Sebentar, halamannya dibuka.") }; var tautan by remember { mutableStateOf<String?>(null) }
    var web by remember { mutableStateOf<ArtifactFrame?>(null) }; var teks by remember { mutableStateOf<String?>(null) }; val tulisan = h.path.substringAfterLast('.').lowercase() in setOf("md", "csv")

    LaunchedEffect(h, ulang) {
        kabar = "Sebentar, halamannya dibuka."; web = null; teks = null
        try {
            if (tulisan) { teks = nouride.teks(h).text; kabar = null } else {
                val kanal = ArtifactFrame.kanalBaru(); val src = nouride.bukaArtifact(h, kanal)
                web = ArtifactFrame(c, nouride.alamat) { jenis, isi -> android.os.Handler(android.os.Looper.getMainLooper()).post { when (jenis) {
                    "termuat" -> kabar = null
                    "gagal" -> { web = null; kabar = "Halamannya nggak terbuka ($isi). Coba muat ulang." }
                    "mati" -> { web = null; kabar = "Halamannya berhenti sendiri. Coba muat ulang." }
                    "tautan" -> tautan = isi
                } } }.also { it.buka(src, kanal, judul) }
            }
        } catch (e: CancellationException) { throw e } catch (e: Exception) { kabar = "Halamannya gagal dibuka. ${e.message.orEmpty()}" }
    }
    Column(Modifier.fillMaxSize()) {
        Kepala(judul, { TombolIkon(R.drawable.ic_back, "Kembali") { p.kembali() } }) { TombolIkon(R.drawable.ic_reload, "Muat ulang") { ulang++ } }
        Box(Modifier.weight(1f).fillMaxWidth().testTag("artifact")) {
            web?.let { v -> androidx.compose.runtime.key(v) { AndroidView({ v }, Modifier.fillMaxSize()); DisposableEffect(v) { onDispose { v.destroy() } } } }
            teks?.let { Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp)) { if (h.path.endsWith(".csv", true)) Tabel(remember(it) { bacaCsv(it) }) else RichText(it) } }
            kabar?.let { Box(Modifier.fillMaxSize().background(w.latar).padding(32.dp), Alignment.Center) { Text(it, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, color = w.redup, textAlign = TextAlign.Center) } }
        }
        if (dari != null) MintaUbah(p, dari, h) { ulang++ }
    }
    tautan?.let { t -> AlertDialog({ tautan = null }, { Tombol("Buka", utama = true) { tautan = null; Uri.parse(t).takeIf { it.scheme == "https" || it.scheme == "http" }?.let { runCatching { c.startActivity(Intent(Intent.ACTION_VIEW, it)) } } } }, dismissButton = { Tombol("Batal") { tautan = null } }, title = { Text("Buka di browser?") }, text = { Text(t) }) }
}

@Composable
private fun MintaUbah(p: Pemandu, dari: Tempat, h: HalamanArtifact, berubah: () -> Unit) {
    val o = remember(dari) { p.pusat.obrolan(dari) }; val layar by o.layar.collectAsStateWithLifecycle(); IkutiSelamaTerlihat(o, dari, p)
    val akhir = layar.giliran.lastOrNull(); val jalan = akhir?.keadaan == Keadaan.Jalan; var ditunggu by remember { mutableStateOf(false) }
    LaunchedEffect(jalan) { if (jalan) ditunggu = true else if (ditunggu) { ditunggu = false; if (akhir?.artifact?.any { it.id == h.id } == true) berubah() } }
    Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
        val baris = when { akhir?.izin != null && akhir.izin?.putusan == null && jalan -> "Nunggu izinmu di obrolan"; jalan -> akhir?.langkah?.lastOrNull()?.teks ?: "Lagi mikir…"; else -> null }
        baris?.let { Text(it, Modifier.padding(horizontal = 12.dp, vertical = 6.dp).semantics { liveRegion = LiveRegionMode.Polite }, color = LocalPaimonColors.current.redup, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis) }
        MessageInput(p, "Minta ubah halaman ini", jalan = jalan, henti = { p.coba { o.hentikan() } }) { teks, berkas -> o.kirim("$teks\n\n(${h.path})", berkas) }
    }
}
