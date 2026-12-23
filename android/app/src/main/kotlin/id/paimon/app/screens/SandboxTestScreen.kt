package id.paimon.app.screens

import android.content.Context
import android.content.Intent
import android.os.Build
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import id.paimon.app.ArtifactFrame
import id.paimon.app.BuildConfig
import id.paimon.app.R
import id.paimon.app.ui.Kepala
import id.paimon.app.ui.LocalPaimonColors
import id.paimon.app.ui.Tombol
import id.paimon.app.ui.TombolIkon
import id.paimon.core.HalamanArtifact
import id.paimon.core.Nouride
import id.paimon.core.FakeServer
import id.paimon.core.alamatAman
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject

data class HasilUji(val nama: String, val lulus: Boolean, val rinci: String?)

/** Tes kurungan artifact dengan WebView HP ini sendiri. Hasilnya bisa dibagikan. */
@Composable
fun SandboxTestScreen(p: Pemandu) {
    val c = LocalContext.current; val w = LocalPaimonColors.current; val gaya = MaterialTheme.typography; val hasil = remember { mutableStateListOf<HasilUji>() }; var ringkas by remember { mutableStateOf<String?>(null) }; val wadah = remember { FrameLayout(c) }
    LaunchedEffect(Unit) {
        // Server tiruan sendiri, supaya tidak ikut mencatat lalu lintas obrolan.
        val t = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { FakeServer() }
        try { kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) { ujiKurungan(c, wadah, t) { hasil += it } } } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) { hasil += HasilUji("Tesnya sendiri berhenti", false, e.toString()) } finally { t.close() }
        val gagal = hasil.count { !it.lulus }; val mesin = WebView.getCurrentWebViewPackage()?.let { "${it.packageName} ${it.versionName}" } ?: "WebView nggak ketemu"
        ringkas = "${if (gagal == 0) "Semua ${hasil.size} tes lulus" else "$gagal dari ${hasil.size} tes gagal"}\nAndroid ${Build.VERSION.RELEASE}, ${Build.MANUFACTURER} ${Build.MODEL}\n$mesin"
    }
    Column(Modifier.fillMaxSize()) {
        Kepala("Tes kurungan artifact", { TombolIkon(R.drawable.ic_back, "Kembali") { p.kembali() } })
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp).testTag("hasil-uji"), Arrangement.spacedBy(12.dp)) {
            Text(ringkas ?: "Lagi dites…", style = gaya.titleMedium)
            ringkas?.let { r -> Tombol("Bagikan hasilnya") { c.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, "PAIMON ${BuildConfig.VERSION_NAME}\n$r\n\n" + hasil.joinToString("\n") { (if (it.lulus) "LULUS  " else "GAGAL  ") + it.nama + (it.rinci?.let { x -> " ($x)" }.orEmpty()) }), null)) } }
            hasil.forEach { Column { Text((if (it.lulus) "Lulus: " else "Gagal: ") + it.nama, color = if (it.lulus) w.tinta else w.aksen, style = gaya.bodyLarge); it.rinci?.let { r -> Text(r, color = w.redup, style = gaya.bodySmall) } } }
            if (ringkas == null) AndroidView({ wadah }, Modifier.fillMaxWidth().height(120.dp))
        }
    }
}

private suspend fun ujiKurungan(c: Context, wadah: FrameLayout, t: FakeServer, tulis: (HasilUji) -> Unit) {
    val n = Nouride(alamatAman(t.alamat)!!) { t.token }
    fun catat(nama: String, ok: Boolean, rinci: String? = null) = tulis(HasilUji(nama, ok, rinci))
    val langsung = n.bukaArtifact(HalamanArtifact(FakeServer.AGENT, "artifacts/patungan/index.html"), ArtifactFrame.kanalBaru()); val kode = CompletableDeferred<Int>()
    val polos = WebView(c).apply { settings.javaScriptEnabled = false; webViewClient = object : WebViewClient() {
        override fun onReceivedHttpError(v: WebView, r: WebResourceRequest, e: WebResourceResponse) { if (r.isForMainFrame) kode.complete(e.statusCode) }
        override fun onPageFinished(v: WebView, url: String) { v.postDelayed({ kode.complete(200) }, 400) }
    } }
    polos.loadUrl(langsung.toString()); val k = withTimeoutOrNull(10_000) { kode.await() }; polos.destroy()
    val tujuanPolos = t.catatan.lastOrNull { it.jalur.startsWith("/artifact/") }?.dest
    catat("WebView menyebut tujuannya, jadi Nouride bisa menolak halaman di luar bingkai", k == 404 && tujuanPolos == "document", "dijawab $k, Sec-Fetch-Dest: $tujuanPolos")

    t.catatan.clear()
    val kanal = ArtifactFrame.kanalBaru(); val kabar = java.util.concurrent.CopyOnWriteArrayList<Pair<String, String?>>(); val uji = CompletableDeferred<JSONObject>()
    val web = ArtifactFrame(c, n.alamat) { jenis, isi -> kabar += jenis to isi; if (jenis == "uji") uji.complete(JSONObject(isi!!)) }
    wadah.addView(web, FrameLayout.LayoutParams(-1, -1))
    try {
        web.buka(n.bukaArtifact(HalamanArtifact(FakeServer.AGENT, "artifacts/uji/index.html"), kanal), kanal, "Halaman uji")
        val hasil = withTimeoutOrNull(15_000) { uji.await() }; delay(500)
        val x = t.catatan.lastOrNull { it.jalur.startsWith("/artifact/") }
        catat("Halaman artifact tampil di bingkai buatan app", x?.kode == 200 && x.dest == "iframe" && hasil != null, "dijawab ${x?.kode}, Sec-Fetch-Dest: ${x?.dest}, Sec-Fetch-Site: ${x?.site}")
        catat("Tidak ada cookie yang ikut", x != null && !x.cookie)
        if (hasil == null) catat("Halaman uji melapor lewat jalur resmi", false, "yang diterima: ${kabar.map { it.first }}") else {
            catat("Pesan dengan kanal palsu tidak diteruskan", hasil.optString("nrArtifact") == kanal && kabar.count { it.first == "uji" } == 1)
            val r = hasil.getJSONObject("hasil")
            mapOf("cookie" to "Halaman tidak bisa membaca cookie", "penyimpanan" to "Halaman tidak bisa menyentuh penyimpanan browser", "dokumenInduk" to "Halaman tidak bisa membaca bingkainya", "jembatanInduk" to "Halaman tidak bisa mengambil jembatan dari bingkai", "jembatanSendiri" to "Halaman tidak diberi jembatan ke app", "gantiHalaman" to "Halaman tidak bisa mengganti layar app", "apiNouride" to "Halaman tidak bisa memanggil API Nouride", "alamatLuar" to "Halaman tidak bisa menghubungi internet")
                .forEach { (kunci, nama) -> r.optString(kunci, "tidak dilaporkan").let { catat(nama, it == "ditolak", it.takeIf { s -> s != "ditolak" }) } }
        }
        catat("API Nouride tidak pernah menerima permintaan dari halaman", t.catatan.none { it.jalur.startsWith("/api/") && it.dest != null })
    } finally { wadah.removeView(web); web.destroy() }
}
