package ximora.app.screens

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
import ximora.app.tr
import ximora.app.ArtifactFrame
import ximora.app.BuildConfig
import ximora.app.R
import ximora.app.ui.TopBar
import ximora.app.ui.LocalAppColors
import ximora.app.ui.AppButton
import ximora.app.ui.AppIconButton
import ximora.core.ArtifactPage
import ximora.core.Nouride
import ximora.core.FakeServer
import ximora.core.safeBaseUrl
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject

data class CheckResult(val name: String, val passed: Boolean, val detail: String?)

private fun resultLine(r: CheckResult) = if (r.passed) tr("Passed: {name}", "name" to r.name) else tr("Failed: {name}", "name" to r.name)

/** Tests the artifact sandbox with this phone's own WebView. The result can be shared. */
@Composable
fun SandboxTestScreen(p: Navigator) {
    val c = LocalContext.current; val w = LocalAppColors.current; val type = MaterialTheme.typography; val results = remember { mutableStateListOf<CheckResult>() }; var summaryLine by remember { mutableStateOf<String?>(null) }; val container = remember { FrameLayout(c) }
    LaunchedEffect(Unit) {
        // Its own fake server, so chat traffic isn't recorded along with it.
        val t = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { FakeServer() }
        try { kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) { checkSandbox(c, container, t) { results += it } } } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) { results += CheckResult(tr("The test itself stopped"), false, e.toString()) } finally { t.close() }
        val failures = results.count { !it.passed }; val engine = WebView.getCurrentWebViewPackage()?.let { "${it.packageName} ${it.versionName}" } ?: tr("No WebView found")
        summaryLine = "${if (failures == 0) tr("All {n} tests passed", "n" to results.size) else tr("{failed} of {n} tests failed", "failed" to failures, "n" to results.size)}\nAndroid ${Build.VERSION.RELEASE}, ${Build.MANUFACTURER} ${Build.MODEL}\n$engine"
    }
    Column(Modifier.fillMaxSize()) {
        TopBar(tr("Artifact sandbox test"), { AppIconButton(R.drawable.ic_back, tr("Back")) { p.goBack() } })
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp).testTag("check-results"), Arrangement.spacedBy(12.dp)) {
            Text(summaryLine ?: tr("Testing…"), style = type.titleMedium)
            summaryLine?.let { r -> AppButton(tr("Share the result")) { c.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, "${p.app.appName.value} ${BuildConfig.VERSION_NAME}\n$r\n\n" + results.joinToString("\n") { resultLine(it) + (it.detail?.let { x -> " ($x)" }.orEmpty()) }), null)) } }
            results.forEach { Column { Text(resultLine(it), color = if (it.passed) w.ink else w.accent, style = type.bodyLarge); it.detail?.let { r -> Text(r, color = w.muted, style = type.bodySmall) } } }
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
    record(tr("WebView says where a page is going, so Nouride can refuse one outside a frame"), k == 404 && plainDest == "document", "HTTP $k, Sec-Fetch-Dest: $plainDest")

    t.requests.clear()
    val channel = ArtifactFrame.newChannel(); val notice = java.util.concurrent.CopyOnWriteArrayList<Pair<String, String?>>(); val probe = CompletableDeferred<JSONObject>()
    val web = ArtifactFrame(c, n.baseUrl) { kind, contents -> notice += kind to contents; if (kind == "probe") probe.complete(JSONObject(contents!!)) }
    container.addView(web, FrameLayout.LayoutParams(-1, -1))
    try {
        web.show(n.openArtifact(ArtifactPage(FakeServer.AGENT, "artifacts/uji/index.html"), channel), channel, tr("Artifact sandbox test"))
        val results = withTimeoutOrNull(15_000) { probe.await() }; delay(500)
        val x = t.requests.lastOrNull { it.route.startsWith("/artifact/") }
        record(tr("The artifact page shows inside the app's own frame"), x?.code == 200 && x.dest == "iframe" && results != null, "HTTP ${x?.code}, Sec-Fetch-Dest: ${x?.dest}, Sec-Fetch-Site: ${x?.site}")
        record(tr("No cookie goes along"), x != null && !x.cookie)
        if (results == null) record(tr("The test page reports through the official channel"), false, "received: ${notice.map { it.first }}") else {
            record(tr("A message with a fake channel isn't passed on"), results.optString("nrArtifact") == channel && notice.count { it.first == "probe" } == 1)
            val r = results.getJSONObject("results")
            mapOf("cookie" to tr("The page can't read cookies"), "storage" to tr("The page can't touch the browser's storage"), "parentDocument" to tr("The page can't read its frame"), "parentBridge" to tr("The page can't take the bridge from its frame"), "ownBridge" to tr("The page isn't given a bridge to the app"), "replacePage" to tr("The page can't replace the app's screen"), "nourideApi" to tr("The page can't call Nouride's API"), "outsideAddress" to tr("The page can't reach the internet"))
                .forEach { (lock, name) -> r.optString(lock, "not reported").let { record(name, it == "denied", it.takeIf { s -> s != "denied" }) } }
        }
        record(tr("Nouride's API never got a request from the page"), t.requests.none { it.route.startsWith("/api/") && it.dest != null })
    } finally { container.removeView(web); web.destroy() }
}
