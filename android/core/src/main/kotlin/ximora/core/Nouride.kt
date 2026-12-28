package ximora.core

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.DeserializationStrategy
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import java.util.concurrent.TimeUnit

class Upload(val name: String, val kind: String, val contents: ByteArray)
enum class Decision(val wireName: String) { Once("allow-once"), Always("allow-always"), Deny("deny") }

/** `agents`: the Nouride agents to show besides the main one and the projects made here. */
data class ServerBrand(val name: String?, val agents: List<String> = emptyList())

class TokenRejected : SaidException(said("The token was refused. Make a new one on the VPS, then connect again."))
class NourideRejected(val code: Int, said: Said) : SaidException(said)

/** HTTPS is required, except for this machine itself, where the fake server lives. */
fun safeBaseUrl(text: String): HttpUrl? {
    val u = text.trim().trimEnd('/').toHttpUrlOrNull() ?: return null
    return u.takeIf { it.isHttps || it.host == "127.0.0.1" }
}

/** Session cookies live in memory only, and go back only to the Nouride that set them. */
private class CookieStore : CookieJar {
    private var contents = emptyList<Cookie>()
    @Synchronized override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) { contents = contents.filter { older -> cookies.none { it.name == older.name } } + cookies }
    @Synchronized override fun loadForRequest(url: HttpUrl) = contents.filter { it.matches(url) && it.expiresAt > System.currentTimeMillis() }
}

class Nouride(val baseUrl: HttpUrl, private val token: () -> String?) {
    val http: OkHttpClient = OkHttpClient.Builder().cookieJar(CookieStore()).followRedirects(false).callTimeout(60, TimeUnit.SECONDS).build()
    private val signInLock = Any()
    @Volatile private var generation = 0

    fun endpoint(route: String, vararg asked: Pair<String, String>): HttpUrl = baseUrl.newBuilder().addPathSegments("api/control").apply {
        route.split("/").forEach { addPathSegment(it) }
        asked.forEach { (k, v) -> addQueryParameter(k, v) }
    }.build()

    /** Exchanges the token for a session. Two requests rejected at once only need one exchange. */
    private fun signIn(seenGeneration: Int) = synchronized(signInLock) {
        if (seenGeneration != generation) return@synchronized
        val contents = buildJsonObject { put("token", token() ?: throw TokenRejected()) }.toString().toRequestBody(JSON)
        http.newCall(Request.Builder().url(endpoint("auth/device")).post(contents).build()).execute().use {
            if (it.code == 401) throw TokenRejected()
            if (!it.isSuccessful) throw NourideRejected(it.code, said("Nouride answered {code} while signing in.", "code" to it.code))
        }
        generation++
    }

    /** Runs a request, and if the session has expired, exchanges the token once and tries again. */
    fun callApi(client: OkHttpClient = http, make: () -> Request): Response {
        val seen = generation
        val r = client.newCall(make()).execute()
        if (r.code != 401) return r
        r.close(); signIn(seen)
        return client.newCall(make()).execute().also { if (it.code == 401) { it.close(); throw TokenRejected() } }
    }

    private suspend fun <T> json(method: DeserializationStrategy<T>, make: Request.Builder.() -> Unit): T = withContext(Dispatchers.IO) {
        callApi { Request.Builder().apply(make).build() }.use { r ->
            val text = r.body?.string().orEmpty()
            if (!r.isSuccessful) throw NourideRejected(r.code, runCatching { json.decodeFromString(JsonObject.serializer(), text).let { it.str("plain") ?: it.str("error") } }.getOrNull()?.let { Said(it) } ?: said("Nouride answered {code}.", "code" to r.code))
            json.decodeFromString(method, text)
        }
    }

    /** What this app takes from the web client's brand.json at the same address, so one file sets both. Null when there is none. */
    suspend fun brand(): ServerBrand? = withContext(Dispatchers.IO) { runCatching { readBrand() }.getOrNull() }
    /** Blocks, so not on the main thread. */
    fun brandName(): String? = readBrand()?.name
    private fun readBrand(): ServerBrand? = http.newCall(Request.Builder().url(baseUrl.newBuilder().addPathSegments("ximora/brand.json").build()).build()).execute().use { r ->
        if (!r.isSuccessful) null else runCatching { json.decodeFromString(JsonObject.serializer(), r.body?.string().orEmpty()) }.getOrNull()?.let { b ->
            ServerBrand(b.str("name")?.trim()?.takeIf { it.isNotEmpty() && it.length <= 40 }, (b["agents"] as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }.orEmpty())
        }
    }

    suspend fun whoAmI(): JsonObject = json(JsonObject.serializer()) { url(endpoint("auth/me")) }
    suspend fun history(session: String) = json(History.serializer()) { url(endpoint("sessions/$session/turns")) }.turns
    suspend fun liveTurn(session: String) = json(LiveTurnReply.serializer()) { url(endpoint("sessions/$session/live")) }.turn
    suspend fun rows(vararg asked: Pair<String, String>) = json(EventPage.serializer()) { url(endpoint("events", *asked)) }
    suspend fun send(text: String, session: String?, agent: String, attachments: List<UploadedFile> = emptyList()) = json(Sent.serializer()) {
        url(endpoint("chat/send")).post(requestBody {
            if (text.isNotEmpty()) put("text", text)
            if (session != null) put("sessionId", session) else put("agent", agent)
            if (attachments.isNotEmpty()) putJsonArray("attachments") { attachments.forEach { addJsonObject { put("path", it.path); put("mimeType", it.mimeType); put("filename", it.name) } } }
        })
    }
    suspend fun upload(files: List<Upload>) = json(UploadList.serializer()) { url(endpoint("chat/upload")).post(uploadForm(files)) }.files
    suspend fun stopTurn(chatId: String, gateway: String, agent: String) { json(JsonObject.serializer()) { url(endpoint("stop")).post(requestBody { put("chatId", chatId); put("gateway", gateway); put("agent", agent) }) } }
    suspend fun approvals(id: String) = json(SingleApproval.serializer()) { url(endpoint("approvals/$id")) }.approval
    /** Approvals already answered elsewhere, for example in Telegram, are rejected by Nouride with a 409. */
    suspend fun answerApproval(id: String, decision: Decision) { json(JsonObject.serializer()) { url(endpoint("approvals/$id/${decision.wireName}")).post(EMPTY_BODY) } }

    suspend fun status() = json(WireStatus.serializer()) { url(endpoint("status")) }
    suspend fun listSessions(agent: String, search: String? = null) = json(SessionList.serializer()) { url(if (search == null) endpoint("sessions", "limit" to "200", "agent" to agent) else endpoint("sessions", "limit" to "50", "agent" to agent, "q" to search)) }.sessions
    suspend fun deleteSession(id: String) { json(JsonObject.serializer()) { url(endpoint("sessions/$id")).delete() } }
    suspend fun sessionArtifacts(session: String) = json(SessionArtifacts.serializer()) { url(endpoint("sessions/$session/artifact")) }.choices
    suspend fun artifactInfo(h: ArtifactPage) = json(ArtifactInfo.serializer()) { url(endpoint("artifacts/about", "agent" to h.agent, "path" to h.path)) }
    suspend fun text(h: ArtifactPage) = json(ArtifactText.serializer()) { url(endpoint("artifacts/text", "agent" to h.agent, "path" to h.path)) }

    suspend fun files(agent: String, name: String) = json(FileContent.serializer()) { url(endpoint("agents/$agent/files/$name")) }.content
    /** Rejected when the content has changed since `expected` was read, because the agent writes there too. */
    suspend fun saveFile(agent: String, name: String, contents: String, expected: String) { json(JsonObject.serializer()) { url(endpoint("agents/$agent/files/$name")).post(requestBody { put("content", contents); put("expected", expected) }) } }
    /** Automatic approval is always off: any command from a new project still asks first. */
    suspend fun createAgent(id: String, name: String, caption: String, instructions: String, model: String, providerId: String?, allowCommands: Boolean) = json(CreatedAgent.serializer()) {
        url(endpoint("setup/agent")).post(requestBody { put("id", id); put("display_name", name); put("headline", caption.take(150)); put("system_prompt", instructions); put("model", model); providerId?.let { put("provider", it) }; put("allow_exec", allowCommands); put("auto_on", false) })
    }.id
    suspend fun knowledge() = json(CollectionList.serializer()) { url(endpoint("knowledge")) }.collections
    suspend fun createCollection(name: String, caption: String, agent: String) = json(SingleCollection.serializer()) { url(endpoint("knowledge")).post(requestBody { put("name", name.take(80)); put("description", caption.take(300)); putJsonArray("agents") { add(agent) } }) }.collection
    suspend fun listDocuments(knowledge: String) = json(DocumentList.serializer()) { url(endpoint("knowledge/$knowledge/documents")) }.documents
    suspend fun addDocuments(knowledge: String, files: List<Upload>) { json(JsonObject.serializer()) { url(endpoint("knowledge/$knowledge/documents")).post(uploadForm(files)) } }
    suspend fun deleteDocument(knowledge: String, path: String) { json(JsonObject.serializer()) { url(endpoint("knowledge/$knowledge/documents", "path" to path)).delete() } }

    private fun requestBody(contents: JsonObjectBuilder.() -> Unit) = buildJsonObject(contents).toString().toRequestBody(JSON)
    private fun uploadForm(files: List<Upload>): RequestBody {
        if (files.sumOf { it.contents.size.toLong() } > UPLOAD_LIMIT) throw SaidException(said("The files are too large. At most 100 MB at a time."))
        return MultipartBody.Builder().setType(MultipartBody.FORM).apply { files.forEach { addFormDataPart("files", it.name, it.contents.toRequestBody(it.kind.toMediaTypeOrNull())) } }.build()
    }
    /** The ticketed address of one artifact page. Rejected unless it is under `/artifact/` at the same address. */
    suspend fun openArtifact(h: ArtifactPage, channel: String): HttpUrl {
        val src = json(ArtifactUrl.serializer()) { url(endpoint("artifacts/view")).post(requestBody { put("agent", h.agent); put("path", h.path); put("channel", channel) }) }.src
        val u = baseUrl.resolve(src)
        if (u == null || u.scheme != baseUrl.scheme || u.host != baseUrl.host || u.port != baseUrl.port || u.pathSegments.first() != "artifact") throw SaidException(said("The artifact's address looks wrong, so it wasn't opened."))
        return u
    }
    companion object {
        private val JSON = "application/json".toMediaType()
        private val EMPTY_BODY = ByteArray(0).toRequestBody()
        /** The limit for one upload through Cloudflare on the Free and Pro plans. */
        private const val UPLOAD_LIMIT = 100L * 1024 * 1024
    }
}
