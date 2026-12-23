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
import id.paimon.app.ui.TopBar
import id.paimon.app.ui.LocalPaimonColors
import id.paimon.app.ui.AppButton
import id.paimon.app.ui.AppIconButton
import id.paimon.core.ArtifactPage
import id.paimon.core.Nouride
import id.paimon.core.FakeServer
import id.paimon.core.safeBaseUrl
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject

data class CheckResult(val name: String, val passed: Boolean, val detail: String?)

/** Tests the artifact sandbox with this phone's own WebView. The result can be shared. */
@Composable
fun SandboxTestScreen(p: Navigator) {
    val c = LocalContext.current; val w = LocalPaimonColors.current; val type = MaterialTheme.typography; val results = remember { mutableStateListOf<CheckResult>() }; var summaryLine by remember { mutableStateOf<String?>(null) }; val container = remember { FrameLayout(c) }
    LaunchedEffect(Unit) {
        // Its own fake server, so chat traffic isn't recorded along with it.
        val t = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { FakeServer() }
        try { kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) { checkSandbox(c, container, t) { results += it } } } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) { results += CheckResult("Tesnya sendiri berhenti", false, e.toString()) } finally { t.close() }
        val failures = results.count { !it.passed }; val engine = WebView.getCurrentWebViewPackage()?.let { "${it.packageName} ${it.versionName}" } ?: "WebView nggak ketemu"
        summaryLine = "${if (failures == 0) "Semua ${results.size} tes lulus" else "$failures dari ${results.size} tes gagal"}\nAndroid ${Build.VERSION.RELEASE}, ${Build.MANUFACTURER} ${Build.MODEL}\n$engine"
    }
    Column(Modifier.fillMaxSize()) {
        TopBar("Tes kurungan artifact", { AppIconButton(R.drawable.ic_back, "Kembali") { p.goBack() } })
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp).testTag("check-results"), Arrangement.spacedBy(12.dp)) {
            Text(summaryLine ?: "Lagi dites…", style = type.titleMedium)
            summaryLine?.let { r -> AppButton("Bagikan hasilnya") { c.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, "PAIMON ${BuildConfig.VERSION_NAME}\n$r\n\n" + results.joinToString("\n") { (if (it.passed) "LULUS  " else "GAGAL  ") + it.name + (it.detail?.let { x -> " ($x)" }.orEmpty()) }), null)) } }
            results.forEach { Column { Text((if (it.passed) "Lulus: " else "Gagal: ") + it.name, color = if (it.passed) w.ink else w.accent, style = type.bodyLarge); it.detail?.let { r -> Text(r, color = w.muted, style = type.bodySmall) } } }
            if (summaryLine == null) AndroidView({ container }, Modifier.fillMaxWidth().height(120.dp))
        }
    }
}

private suspend fun checkSandbox(c: Context, container: FrameLayout, t: FakeServer, report: (CheckResult) -> Unit) {
    val n = Nouride(safeBaseUrl(t.baseUrl)!!) { t.token }
    fun record(name: String, ok: Boolean, detail: String? = null) = report(CheckResult(name, ok, detail))
    val directUrl = n.openArtifact(ArtifactPage(FakeServer.AGENT, "artifacts/patungan/index.html"), ArtifactFrame.newChannel()); val code = CompletableDeferred<Int>()
    val plain = WebView(c).apply { settings.javaScriptEnabled = false; webViewClient = object : WebViewClient() {
        override fun onReceivedHttpError(v: WebView, r: WebResourceRequest, e: WebResourceResponse) { if (r.isForMainFrame) code.complete(e.statusCode) }
        override fun onPageFinished(v: WebView, url: String) { v.postDelayed({ code.complete(200) }, 400) }
    } }
    plain.loadUrl(directUrl.toString()); val k = withTimeoutOrNull(10_000) { code.await() }; plain.destroy()
    val plainDest = t.requests.lastOrNull { it.route.startsWith("/artifact/") }?.dest
    record("WebView menyebut tujuannya, jadi Nouride bisa menolak halaman di luar bingkai", k == 404 && plainDest == "document", "dijawab $k, Sec-Fetch-Dest: $plainDest")

    t.requests.clear()
    val channel = ArtifactFrame.newChannel(); val notice = java.util.concurrent.CopyOnWriteArrayList<Pair<String, String?>>(); val probe = CompletableDeferred<JSONObject>()
    val web = ArtifactFrame(c, n.baseUrl) { kind, contents -> notice += kind to contents; if (kind == "probe") probe.complete(JSONObject(contents!!)) }
    container.addView(web, FrameLayout.LayoutParams(-1, -1))
    try {
        web.show(n.openArtifact(ArtifactPage(FakeServer.AGENT, "artifacts/uji/index.html"), channel), channel, "Halaman uji")
        val results = withTimeoutOrNull(15_000) { probe.await() }; delay(500)
        val x = t.requests.lastOrNull { it.route.startsWith("/artifact/") }
        record("Halaman artifact tampil di bingkai buatan app", x?.code == 200 && x.dest == "iframe" && results != null, "dijawab ${x?.code}, Sec-Fetch-Dest: ${x?.dest}, Sec-Fetch-Site: ${x?.site}")
        record("Tidak ada cookie yang ikut", x != null && !x.cookie)
        if (results == null) record("Halaman uji melapor lewat jalur resmi", false, "yang diterima: ${notice.map { it.first }}") else {
            record("Pesan dengan kanal palsu tidak diteruskan", results.optString("nrArtifact") == channel && notice.count { it.first == "probe" } == 1)
            val r = results.getJSONObject("results")
            mapOf("cookie" to "Halaman tidak bisa membaca cookie", "storage" to "Halaman tidak bisa menyentuh penyimpanan browser", "parentDocument" to "Halaman tidak bisa membaca bingkainya", "parentBridge" to "Halaman tidak bisa mengambil jembatan dari bingkai", "ownBridge" to "Halaman tidak diberi jembatan ke app", "replacePage" to "Halaman tidak bisa mengganti layar app", "nourideApi" to "Halaman tidak bisa memanggil API Nouride", "outsideAddress" to "Halaman tidak bisa menghubungi internet")
                .forEach { (lock, name) -> r.optString(lock, "tidak dilaporkan").let { record(name, it == "denied", it.takeIf { s -> s != "denied" }) } }
        }
        record("API Nouride tidak pernah menerima permintaan dari halaman", t.requests.none { it.route.startsWith("/api/") && it.dest != null })
    } finally { container.removeView(web); web.destroy() }
}
