package id.paimon.app

import android.annotation.SuppressLint
import android.content.Context
import android.net.Uri
import android.view.ViewGroup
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
 * The WebView for artifacts. Nouride only serves an artifact page into an iframe, on a page with the same address.
 * That page is `frame.html` from inside the APK, answered through `shouldInterceptRequest` at Nouride's address.
 */
@SuppressLint("ViewConstructor", "SetJavaScriptEnabled")
class ArtifactFrame(c: Context, private val baseUrl: HttpUrl, private val message: (kind: String, contents: String?) -> Unit) : WebView(c) {
    private val origin = "${baseUrl.scheme}://${baseUrl.host}" + if (baseUrl.port == HttpUrl.defaultPort(baseUrl.scheme)) "" else ":${baseUrl.port}"
    private val framePageUrl = "$origin/__paimon/frame.html"
    private var target: Triple<HttpUrl, String, String>? = null
    private var port: WebMessagePort? = null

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
        // Compose measures a view without layout params as wrap_content, and a WebView then gives `height:100%` nothing, so the page stays blank.
        layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        webViewClient = object : WebViewClient() {
            override fun shouldInterceptRequest(v: WebView, r: WebResourceRequest): WebResourceResponse? = when {
                r.url.toString() == framePageUrl -> framePage()
                "${r.url.scheme}://${r.url.authority}" == origin && r.url.path?.startsWith("/artifact/") == true -> null
                else -> WebResourceResponse("text/plain", "utf-8", 403, "Ditutup", emptyMap(), "".byteInputStream())
            }
            /** The parent page never navigates. Inside the iframe, only other artifact pages are allowed. */
            override fun shouldOverrideUrlLoading(v: WebView, r: WebResourceRequest): Boolean {
                val sameOrigin = "${r.url.scheme}://${r.url.authority}" == origin && r.url.path?.startsWith("/artifact/") == true
                if (!sameOrigin && r.hasGesture()) message("link", r.url.toString())
                return r.isForMainFrame || !sameOrigin
            }
            override fun onPageFinished(v: WebView, url: String) { if (url == framePageUrl) handOver() }
            override fun onReceivedHttpError(v: WebView, r: WebResourceRequest, e: WebResourceResponse) { if (r.url.path?.startsWith("/artifact/") == true) message("failed", "${e.statusCode}") }
            override fun onReceivedError(v: WebView, r: WebResourceRequest, e: WebResourceError) { if (r.url.path?.startsWith("/artifact/") == true) message("failed", e.description.toString()) }
            override fun onRenderProcessGone(v: WebView, d: RenderProcessGoneDetail): Boolean { message("crashed", null); return true }
        }
    }

    fun show(src: HttpUrl, channel: String, title: String) { target = Triple(src, channel, title); port?.close(); port = null; loadUrl(framePageUrl) }

    private fun framePage(): WebResourceResponse {
        val nonce = newChannel()
        val html = context.assets.open("frame.html").use { it.readBytes().decodeToString() }.replace("__NONCE__", nonce)
        val policy = "default-src 'none'; script-src 'nonce-$nonce'; style-src 'unsafe-inline'; frame-src $origin/artifact/; base-uri 'none'; form-action 'none'"
        return WebResourceResponse("text/html", "utf-8", 200, "OK", mapOf("Content-Security-Policy" to policy, "Cache-Control" to "no-store"), html.byteInputStream())
    }

    /** They talk over a pair of ports: the far end only reaches the parent page at this address, never an iframe. */
    private fun handOver() {
        val (src, channel, title) = target ?: return
        if (port != null) return
        val (localEnd, remoteEnd) = createWebMessageChannel().let { it[0] to it[1] }
        port = localEnd
        localEnd.setWebMessageCallback(object : WebMessagePort.WebMessageCallback() {
            override fun onMessage(p: WebMessagePort, m: WebMessage) { val j = runCatching { JSONObject(m.data ?: "") }.getOrNull() ?: return; message(j.optString("kind"), j.optString("payload").ifEmpty { null }) }
        })
        postWebMessage(WebMessage(JSONObject().put("src", src.toString()).put("channel", channel).put("title", title).toString(), arrayOf(remoteEnd)), Uri.parse(origin))
    }

    companion object { private val secureRandom = SecureRandom(); fun newChannel() = ByteArray(16).also(secureRandom::nextBytes).joinToString("") { "%02x".format(it) } }
}
