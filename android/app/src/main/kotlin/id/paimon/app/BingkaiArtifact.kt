package id.paimon.app

import android.annotation.SuppressLint
import android.content.Context
import android.net.Uri
import android.webkit.CookieManager
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebMessage
import android.webkit.WebMessagePort
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import okhttp3.HttpUrl
import org.json.JSONObject
import java.security.SecureRandom

/**
 * WebView khusus artifact. Nouride cuma mau menyajikan halaman artifact ke dalam iframe, di halaman yang alamatnya sama.
 * Halaman itu `bingkai.html` dari dalam APK, dijawab lewat `shouldInterceptRequest` pada alamat Nouride.
 */
@SuppressLint("ViewConstructor", "SetJavaScriptEnabled")
class BingkaiArtifact(c: Context, private val alamat: HttpUrl, private val pesan: (jenis: String, isi: String?) -> Unit) : WebView(c) {
    private val asal = "${alamat.scheme}://${alamat.host}" + if (alamat.port == HttpUrl.defaultPort(alamat.scheme)) "" else ":${alamat.port}"
    private val induk = "$asal/__paimon/bingkai.html"
    private var tujuan: Triple<HttpUrl, String, String>? = null
    private var jalur: WebMessagePort? = null

    init {
        settings.apply {
            javaScriptEnabled = true
            allowFileAccess = false; allowContentAccess = false; domStorageEnabled = false; setGeolocationEnabled(false)
            cacheMode = WebSettings.LOAD_NO_CACHE; mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            safeBrowsingEnabled = false; setSupportMultipleWindows(false); javaScriptCanOpenWindowsAutomatically = false
        }
        CookieManager.getInstance().setAcceptCookie(false)
        CookieManager.getInstance().setAcceptThirdPartyCookies(this, false)
        setBackgroundColor(0)
        webViewClient = object : WebViewClient() {
            override fun shouldInterceptRequest(v: WebView, r: WebResourceRequest): WebResourceResponse? = when {
                r.url.toString() == induk -> bingkai()
                "${r.url.scheme}://${r.url.authority}" == asal && r.url.path?.startsWith("/artifact/") == true -> null
                else -> WebResourceResponse("text/plain", "utf-8", 403, "Ditutup", emptyMap(), "".byteInputStream())
            }
            /** Halaman induk tidak pernah pindah. Di dalam iframe, cuma sesama halaman artifact. */
            override fun shouldOverrideUrlLoading(v: WebView, r: WebResourceRequest): Boolean {
                val sesama = "${r.url.scheme}://${r.url.authority}" == asal && r.url.path?.startsWith("/artifact/") == true
                if (!sesama && r.hasGesture()) pesan("tautan", r.url.toString())
                return r.isForMainFrame || !sesama
            }
            override fun onPageFinished(v: WebView, url: String) { if (url == induk) serahkan() }
            override fun onReceivedHttpError(v: WebView, r: WebResourceRequest, e: WebResourceResponse) { if (r.url.path?.startsWith("/artifact/") == true) pesan("gagal", "${e.statusCode}") }
            override fun onReceivedError(v: WebView, r: WebResourceRequest, e: WebResourceError) { if (r.url.path?.startsWith("/artifact/") == true) pesan("gagal", e.description.toString()) }
            override fun onRenderProcessGone(v: WebView, d: RenderProcessGoneDetail): Boolean { pesan("mati", null); return true }
        }
    }

    fun buka(src: HttpUrl, kanal: String, judul: String) { tujuan = Triple(src, kanal, judul); jalur?.close(); jalur = null; loadUrl(induk) }

    private fun bingkai(): WebResourceResponse {
        val nonce = kanalBaru()
        val html = context.assets.open("bingkai.html").use { it.readBytes().decodeToString() }.replace("__NONCE__", nonce)
        val aturan = "default-src 'none'; script-src 'nonce-$nonce'; style-src 'unsafe-inline'; frame-src $asal/artifact/; base-uri 'none'; form-action 'none'"
        return WebResourceResponse("text/html", "utf-8", 200, "OK", mapOf("Content-Security-Policy" to aturan, "Cache-Control" to "no-store"), html.byteInputStream())
    }

    /** Jalur bicaranya sepasang port: ujung satunya cuma sampai ke halaman induk di alamat ini, tidak ke iframe mana pun. */
    private fun serahkan() {
        val (src, kanal, judul) = tujuan ?: return
        if (jalur != null) return
        val (sini, sana) = createWebMessageChannel().let { it[0] to it[1] }
        jalur = sini
        sini.setWebMessageCallback(object : WebMessagePort.WebMessageCallback() {
            override fun onMessage(p: WebMessagePort, m: WebMessage) { val j = runCatching { JSONObject(m.data ?: "") }.getOrNull() ?: return; pesan(j.optString("jenis"), j.optString("isi").ifEmpty { null }) }
        })
        postWebMessage(WebMessage(JSONObject().put("src", src.toString()).put("kanal", kanal).put("judul", judul).toString(), arrayOf(sana)), Uri.parse(asal))
    }

    companion object { private val acak = SecureRandom(); fun kanalBaru() = ByteArray(16).also(acak::nextBytes).joinToString("") { "%02x".format(it) } }
}
