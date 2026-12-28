package ximora.core

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import java.io.BufferedInputStream
import java.io.OutputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.security.SecureRandom
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.concurrent.thread

/**
 * A fake Nouride on 127.0.0.1, inside the app or in tests. Written from the contract and header rules of Nouride 0.8.71,
 * not from its code: passing here doesn't yet mean passing on the real Nouride.
 *
 * Deliberately identical: artifact pages only answer an iframe (`Sec-Fetch-Dest`), their CSP, their tickets, the session
 * cookie, and the shape of the stream.
 */
class FakeServer(private val pause: Long = 35, withSamples: Boolean = false, private val brandFile: String? = null) : AutoCloseable {
    data class RequestLog(val route: String, val dest: String?, val site: String?, val cookie: Boolean, val code: Int)
    private class Turn(val id: String, val session: Session, val asked: String, val messageId: String, val attachments: List<String> = emptyList()) { @Volatile var stopped = false; @Volatile var choices = emptyList<String>(); val steps = CopyOnWriteArrayList<JsonObject>(); @Volatile var replyText = ""; @Volatile var status = "running"; var begin = System.currentTimeMillis() }
    private class Session(val id: String, val agent: String, val chat: String, val gateway: String = GATEWAY) { @Volatile var title: String? = null; @Volatile var changedAt = System.currentTimeMillis(); @Volatile var isRunning = false }
    private class Agent(val id: String, @Volatile var name: String, val caption: String) { val files = ConcurrentHashMap(mapOf("SOUL.md" to "", "MEMORY.md" to "")) }
    private class PendingApproval(val id: String, val shellCommand: String) { val decision = java.util.concurrent.LinkedBlockingQueue<String>(); @Volatile var finished = false }

    private val serverSocket = ServerSocket(0, 50, InetAddress.getByName("127.0.0.1"))
    val baseUrl = "http://127.0.0.1:${serverSocket.localPort}"
    val token = "trial"
    val requests = CopyOnWriteArrayList<RequestLog>()
    @Volatile var tokenExchanges = 0; private set
    private val secureRandom = SecureRandom()
    private val session = ConcurrentHashMap.newKeySet<String>()
    private val tickets = ConcurrentHashMap<String, Pair<String, String>>()
    private val chats = CopyOnWriteArrayList<Session>()
    private val agents = CopyOnWriteArrayList(listOf(Agent(AGENT, "Agent utama", "Dipakai kalau obrolannya tidak di dalam proyek")))
    private val approvals = ConcurrentHashMap<String, PendingApproval>()
    private val knowledge = CopyOnWriteArrayList<Triple<String, String, CopyOnWriteArrayList<String>>>()
    /** The artifacts that exist: `agent path` to the text of the file, or empty when the page comes from `resources/fake`. */
    private val artworks = ConcurrentHashMap<String, String>()
    private val listeners = CopyOnWriteArrayList<Socket>()
    private val chatFilters = ConcurrentHashMap<Socket, String>()
    private val eventLog = CopyOnWriteArrayList<JsonObject>()
    private val turns = CopyOnWriteArrayList<Turn>()
    private val lock = Any()
    @Volatile private var alive = true
    @Volatile var epoch = "z1"
    /** How many of the next history requests to drop, for tests. */
    @Volatile var historyFailures = 0

    init { thread(isDaemon = true, name = "fake-server") { while (alive) runCatching { serverSocket.accept() }.getOrNull()?.let { s -> thread(isDaemon = true) { runCatching { serve(s) }.onFailure { if (alive && it !is java.io.IOException) it.printStackTrace() }; if (s !in listeners) runCatching { s.close() } } } } }
    override fun close() { alive = false; serverSocket.close(); disconnectAll() }
    fun disconnectAll() { listeners.forEach { runCatching { it.close() } }; listeners.clear() }
    fun expireSessions() { session.clear(); disconnectAll() }

    private fun newSecret() = ByteArray(32).also(secureRandom::nextBytes).joinToString("") { "%02x".format(it) }
    private val pageFiles = mapOf("menu-warung.html" to "stall-menu.html", "patungan.html" to "split-bill.html", "uji.html" to "sandbox-test.html")
    private fun pageHtml(name: String) = pageFiles[name]?.let { javaClass.getResourceAsStream("/fake/$it") }?.use { it.readBytes().decodeToString() }

    private fun record(t: Turn, kind: String, contents: JsonObjectBuilder.() -> Unit) = synchronized(lock) {
        val b = buildJsonObject { put("seq", eventLog.size + 1); put("at", System.currentTimeMillis()); put("turnId", t.id); put("agentId", t.session.agent); put("gatewayId", t.session.gateway); put("chatId", t.session.chat); put("kind", kind); put("data", buildJsonObject(contents)) }
        eventLog += b
        listeners.forEach { s -> writeTo(s, sseBlock(s, eventLog.size, b)) }
    }
    /** Rows outside the followed chat only advance its cursor, without content. */
    private fun sseBlock(s: Socket, seq: Int, b: JsonObject) = if (chatFilters[s].let { it == null || it == b.str("chatId") }) "id: $seq\ndata: $b\n\n" else "id: $seq\n\n"
    private fun writeTo(s: Socket, text: String) { runCatching { s.getOutputStream().apply { write(text.toByteArray()); flush() } }.onFailure { listeners.remove(s) } }
    private fun broadcast(text: String) = synchronized(lock) { listeners.forEach { s -> writeTo(s, text) } }
    private fun addStep(t: Turn, kind: String, contents: JsonObjectBuilder.() -> Unit) { val n = t.steps.size + 1; t.steps += buildJsonObject { put("seq", n); put("at", System.currentTimeMillis()); put("kind", kind); contents() }; record(t, kind) { put("step", n); contents() } }

    private fun runTurn(t: Turn) {
        fun say(text: String) { for (p in text.chunked(6)) { if (t.stopped) return; val from = t.replyText.length; t.replyText += p; record(t, "reply") { put("from", from); put("text", p) }; Thread.sleep(pause) } }
        t.session.isRunning = true
        record(t, "turn") { put("phase", "start"); put("prompt", t.asked); put("messageId", t.messageId); put("senderId", "u1") }
        val asked = t.asked.lowercase(); val probe = "uji" in asked; val english = Regex("\\b(make|delete|pick|the|what|how)\\b").containsMatchIn(asked); val agent = t.session.agent
        when {
            probe || Regex("artifact|kalkulator|calculator|halaman").containsMatchIn(asked) -> {
                val name = if (probe) "uji" else "patungan"
                addStep(t, "tool") { put("text", "write artifacts/$name/index.html"); put("callId", "c1"); put("name", "write") }
                for (sizeKb in listOf("0.8", "2.1", "3.4")) { broadcast("event: thinking\ndata: ${buildJsonObject { put("turnId", t.id); put("text", "generating · $sizeKb KB") }}\n\n"); Thread.sleep(pause * 6) }
                artworks["$agent artifacts/$name/index.html"] = ""
                addStep(t, "tool_done") { put("text", "3.4 KB"); put("callId", "c1"); put("name", "write"); put("error", false); put("outcome", "ok"); put("page", "/artifacts/$agent/artifacts/$name/index.html") }
                say(if (probe) "Halaman ujinya jadi. Buka kartunya buat lihat hasil tesnya." else if (english) "The bill calculator is ready. Open the card, then change the numbers." else "Kalkulator patungannya jadi. Buka kartunya, lalu ganti angkanya.")
            }
            "hapus" in asked || "delete" in asked -> {
                addStep(t, "tool") { put("text", "exec rm log"); put("callId", "c1"); put("name", "exec") }
                val i = PendingApproval("ap${approvals.size + 1}", "rm -r logs/2026-11").also { approvals[it.id] = it }
                addStep(t, "waiting") { put("text", "menunggu izin"); put("callId", "c1"); put("name", "exec"); put("approvalId", i.id) }
                var d: String? = null; while (d == null && !t.stopped && alive) d = i.decision.poll(50, java.util.concurrent.TimeUnit.MILLISECONDS)
                val denied = d == null || d == "deny"
                addStep(t, "tool_done") { put("text", if (denied) "ditolak" else "selesai"); put("callId", "c1"); put("name", "exec"); put("error", denied); put("outcome", if (denied) "failed" else "ok") }
                say(if (english) { if (denied) "Okay, nothing was deleted." else "The November log is deleted." } else if (denied) "Oke, nggak jadi dihapus." else "Log bulan November sudah dihapus.")
            }
            "pilih" in asked || "pick" in asked -> { say(if (english) "Which one?" else "Mau yang mana?"); t.choices = if (english) listOf("The short one", "The full one") else listOf("Yang ringkas", "Yang lengkap") }
            else -> say((if (t.attachments.isEmpty()) "" else "File ${t.attachments.joinToString()} sudah masuk. ") + "Ini jawaban dari server tiruan di HP-mu, belum dari Nouride. Kamu tadi nulis: \"${t.asked}\". Coba minta kalkulator, nanti muncul artifact yang bisa dibuka.")
        }
        t.status = if (t.stopped) "cancelled" else "done"; t.session.isRunning = false; t.session.changedAt = System.currentTimeMillis()
        record(t, "turn") { put("phase", "end"); put("status", t.status); put("reply", t.replyText.take(4000)); put("replyChars", t.replyText.length) }
        // The real Nouride sends this after the turn has ended.
        record(t, "usage") { put("inputTokens", 1); put("outputTokens", 1) }
    }

    init { if (withSamples) addSamples() }
    private fun addSamples() {
        val now = System.currentTimeMillis(); val hourMs = 3_600_000L
        agents += Agent("ximora-warung", "Warung Mbok Sri", "Menu, promosi, dan catatan jualan").apply { files["SOUL.md"] = "Kamu bantu urus Warung Mbok Sri.\n\nHarga selalu rupiah, tanpa desimal. Jangan janjikan promo yang belum disetujui."; files["MEMORY.md"] = "Prices are always shown in rupiah, no decimals."; files["IDENTITY.md"] = "# IDENTITY\n\n- **Name:** Warung Mbok Sri\n- **Greeting:** Mau bikin apa buat warung hari ini?" }
        agents += Agent("ximora-korea", "Belajar Korea", "Kosakata dan tata bahasa harian").apply { files["SOUL.md"] = "Ajari kosakata sehari-hari. Selalu tulis hangul, cara baca, dan artinya."; files["MEMORY.md"] = "" }
        knowledge += Triple("k1", "ximora-warung", CopyOnWriteArrayList(listOf("daftar-harga.csv", "nota-dua-minggu.csv")))
        artworks["ximora-warung artifacts/menu-warung/index.html"] = "<title>Menu warung</title>"; artworks["ximora-warung artifacts/harga/daftar.csv"] = "menu,harga\nSoto ayam,17000\n\"Nasi rames, komplit\",20000\nWedang jahe,7000\n"
        artworks["ximora-korea artifacts/kosakata/minggu-1.md"] = "# Kosakata minggu 1\n\n- **안녕하세요** (annyeonghaseyo): halo\n- **감사합니다** (gamsahamnida): terima kasih\n- **물** (mul): air\n"
        fun pastChat(id: String, agent: String, title: String, age: Long, vararg contents: Triple<String, String, String?>, gateway: String = GATEWAY) {
            val s = Session("$agent:$gateway:$id", agent, id, gateway).also { it.title = title; it.changedAt = now - age; chats += it }
            contents.forEachIndexed { i, (asked, respond, page) -> turns += Turn("$id-$i", s, asked, "$id-m$i").apply { replyText = respond; status = "done"; begin = now - age - (contents.size - i) * 60_000L; page?.let { p -> steps += buildJsonObject { put("seq", 1); put("kind", "tool_done"); put("text", "Tulis ${p.substringAfterLast('/')}"); put("name", "write"); put("page", p) } } } }
        }
        pastChat("menu", "ximora-warung", "Halaman menu buat pelanggan", hourMs / 2, Triple("Bikin halaman menu dari daftar harga ini.", "Menunya jadi. Ketuk **+** di tiap menu, totalnya langsung kehitung di bawah.", "/artifacts/ximora-warung/artifacts/menu-warung/index.html"), Triple("Sekalian daftar harganya dalam tabel.", "Ada di bawah ini, urut dari yang paling laku.", "/artifacts/ximora-warung/artifacts/harga/daftar.csv"))
        pastChat("promo", "ximora-warung", "Kalimat promosi buat status WA", 9 * hourMs, Triple("Bikinin 2 kalimat status WA buat soto ayam.", "1. Soto ayam udah mateng dari jam 7. Kuahnya bening, kenyangnya awet.\n2. Hujan gini paling pas soto anget. Masih ada sampai jam 2.", null))
        pastChat("kosakata", "ximora-korea", "Kosakata minggu pertama", 30 * hourMs, Triple("Rangkum kosakata minggu 1.", "Sudah kurangkum jadi satu halaman. Hafalkan tiga dulu.", "/artifacts/ximora-korea/artifacts/kosakata/minggu-1.md"))
        // What the app has to leave out: an agent that wasn't made here, and chats that live in Telegram.
        agents += Agent("pustaka", "Pustaka", "Bukan buatan app ini"); artworks["pustaka artifacts/katalog/index.html"] = "<title>Katalog pustaka</title>"
        pastChat("rak", "pustaka", "Obrolan pustaka", hourMs / 4, Triple("Soto ada di rak mana?", "Di rak dua.", null))
        pastChat("55", "ximora-warung", "Warung lewat Telegram", hourMs / 5, Triple("ada soto?", "Ada, 17.000.", null), gateway = "telegram:main")
        pastChat("56", AGENT, "Utama lewat Telegram", hourMs / 6, Triple("soto apa?", "Soto ayam.", null), gateway = "telegram:main")
        pastChat("ram", AGENT, "Beda RAM dan swap", 80 * hourMs, Triple("Jelasin beda RAM sama swap pakai analogi.", "RAM itu meja kerja, swap itu lemari di pojok kamar.\n\nBarang di meja langsung keambil. Begitu mejanya penuh, sebagian dipindah ke lemari, dan ambilnya jadi lama.", null))
    }

    private fun serve(s: Socket) {
        val signIn = BufferedInputStream(s.getInputStream()); val output = s.getOutputStream()
        fun rows(): String { val b = java.io.ByteArrayOutputStream(); while (true) { val c = signIn.read(); if (c < 0 || c == '\n'.code) break; if (c != '\r'.code) b.write(c) }; return b.toString("UTF-8") }
        val (method, fullPath) = rows().split(" ").takeIf { it.size >= 2 } ?: return
        val headerMap = buildMap { while (true) { val b = rows(); if (b.isEmpty()) break; put(b.substringBefore(":").lowercase(), b.substringAfter(":").trim()) } }
        var fileNames = emptyList<String>()
        val requestBody = ByteArray(headerMap["content-length"]?.toInt() ?: 0).also { var n = 0; while (n < it.size) { val r = signIn.read(it, n, it.size - n); if (r < 0) break; n += r } }.let { b -> fileNames = Regex("filename=\"([^\"]*)\"").findAll(b.decodeToString()).map { it.groupValues[1] }.toList(); b.decodeToString() }
        val route = fullPath.substringBefore("?")
        val asked = fullPath.substringAfter("?", "").split("&").filter { "=" in it }.associate { it.substringBefore("=") to java.net.URLDecoder.decode(it.substringAfter("="), "UTF-8") }
        val dest = headerMap["sec-fetch-dest"]
        fun respond(code: Int, contents: String, kind: String = "application/json", vararg extraHeaders: Pair<String, String>) {
            requests += RequestLog(route.replace(Regex("[0-9a-f]{64}"), "<tiket>"), dest, headerMap["sec-fetch-site"], "cookie" in headerMap, code)
            val b = contents.toByteArray()
            output.write(("HTTP/1.1 $code X\r\nContent-Type: $kind\r\nContent-Length: ${b.size}\r\nConnection: close\r\nCache-Control: no-store\r\n" + extraHeaders.joinToString("") { "${it.first}: ${it.second}\r\n" } + "\r\n").toByteArray()); output.write(b); output.flush()
        }
        if (route == "/health") return respond(200, """{"status":"ok","eventProtocol":"1.12"}""")
        if (route.startsWith("/artifact/")) {
            val segments = route.split("/"); val (_, path) = tickets[segments.getOrNull(2)] ?: return respond(404, "That page is not there any more.", "text/plain")
            if (dest != null && dest != "iframe") return respond(404, "This page is shown inside Nouride, not in a tab of its own.", "text/plain")
            val html = pageHtml(path.split("/")[1] + ".html")?.takeIf { segments.last() == "index.html" } ?: return respond(404, "tidak ada", "text/plain")
            val folder = "http://${headerMap["host"]}/artifact/${segments[2]}/"
            return respond(200, html, "text/html; charset=utf-8", "Content-Security-Policy" to "sandbox allow-scripts allow-downloads; default-src 'none'; script-src 'unsafe-inline' $folder; style-src 'unsafe-inline' $folder; img-src data: $folder; font-src data: $folder; media-src data: $folder; connect-src $folder; form-action 'none'; frame-ancestors 'self'; base-uri 'none'", "X-Frame-Options" to "SAMEORIGIN", "X-Content-Type-Options" to "nosniff")
        }
        if (route == "/ximora/brand.json" && brandFile != null) return respond(200, brandFile)
        if (!route.startsWith("/api/control/")) return respond(404, """{"error":"not found"}""")
        if (method != "GET" && (headerMap["sec-fetch-site"] ?: "none") !in setOf("same-origin", "none")) return respond(403, """{"error":"forbidden"}""")
        val contents = if (requestBody.isBlank() || "json" !in headerMap["content-type"].orEmpty()) JsonObject(emptyMap()) else json.decodeFromString(JsonObject.serializer(), requestBody)
        val endpoint = "$method " + route.removePrefix("/api/control/")
        val pathParts = route.removePrefix("/api/control/").split("/").map { java.net.URLDecoder.decode(it.replace("+", "%2B"), "UTF-8") }
        if (endpoint == "POST auth/device") {
            if (contents.str("token") != token) return respond(401, """{"error":"this device's sign-in is not valid any more"}""")
            tokenExchanges++; val r = newSecret(); session += r
            return respond(200, """{"user":{"id":"u1"},"expiresAt":0}""", "application/json", "Set-Cookie" to "nouride_session=$r; HttpOnly; Path=/; SameSite=Lax; Max-Age=604800")
        }
        if (headerMap["cookie"]?.substringAfter("nouride_session=", "")?.substringBefore(";").orEmpty() !in session) return respond(401, """{"error":"unauthorized"}""")
        fun turnToJson(t: Turn) = buildJsonObject { put("id", t.id); put("messageId", t.messageId); put("status", t.status); put("prompt", t.asked); put("reply", t.replyText); put("startedAt", t.begin); if (t.choices.isNotEmpty()) put("question", buildJsonObject { put("text", t.replyText); putJsonArray("choices") { t.choices.forEach { add(it) } } }); putJsonArray("attachments") { t.attachments.forEach { add(buildJsonObject { put("name", it); put("direction", "in") }) } }; putJsonArray("steps") { t.steps.forEach { add(it) } } }
        when {
            endpoint == "GET auth/me" -> respond(200, """{"kind":"user","role":"admin","user":{"id":"u1"}}""")
            endpoint == "GET status" -> respond(200, buildJsonObject { put("status", "ok"); put("orchestrator", AGENT); putJsonArray("agents") { agents.forEach { a -> add(buildJsonObject { put("id", a.id); put("displayName", a.name); put("headline", a.caption); put("enabled", true); put("provider", "fake-server"); put("model", "fake-model") }) } } }.toString())
            endpoint == "GET sessions" -> {
                val q = asked["q"]?.lowercase()
                respond(200, buildJsonObject { putJsonArray("sessions") { chats.filter { s -> asked["agent"].let { it == null || it == s.agent } }.filter { s -> q == null || q in s.title.orEmpty().lowercase() || q in turns.firstOrNull { it.session === s }?.asked.orEmpty().lowercase() }.sortedByDescending { it.changedAt }.take(asked["limit"]?.toInt() ?: 50).forEach { s -> add(buildJsonObject { put("id", s.id); put("agentId", s.agent); put("chatId", s.chat); put("gatewayId", s.gateway); put("updatedAt", s.changedAt); put("running", s.isRunning); put("title", s.title); put("kind", "private") }) } } }.toString())
            }
            pathParts[0] == "sessions" && pathParts.size == 2 && method == "DELETE" -> { chats.removeIf { it.id == pathParts[1] }; respond(200, """{"ok":true}""") }
            endpoint == "POST chat/upload" -> respond(200, buildJsonObject { putJsonArray("files") { fileNames.forEach { n -> add(buildJsonObject { put("path", "/up/$n"); put("name", n); put("mimeType", "application/octet-stream") }) } } }.toString())
            endpoint == "POST chat/send" -> {
                val attachments = (contents["attachments"] as? kotlinx.serialization.json.JsonArray)?.mapNotNull { (it as? JsonObject)?.str("filename") }.orEmpty(); val text = contents.str("text").orEmpty()
                val s2 = contents.str("sessionId")?.let { id -> chats.find { it.id == id } } ?: contents.str("agent")?.let { a ->
                    val n = chats.count { it.chat.startsWith(CHAT) }; val chat = if (n == 0) CHAT else "$CHAT-${n + 1}"
                    Session("$a:$GATEWAY:$chat", a, chat).also { it.title = text.take(40).ifEmpty { attachments.firstOrNull() }; it.isRunning = true; chats += it }
                } ?: return respond(404, """{"error":"no such session"}""")
                val t = Turn("t${turns.size + 1}", s2, text, "m${turns.size + 1}", attachments); turns += t
                thread(isDaemon = true) { Thread.sleep(pause * 4); runTurn(t) }
                respond(200, buildJsonObject { put("sessionId", s2.id); put("chatId", s2.chat); put("messageId", t.messageId); put("agentId", s2.agent) }.toString())
            }
            endpoint == "POST stop" -> { turns.filter { it.session.chat == contents.str("chatId") && it.status == "running" }.forEach { it.stopped = true }; respond(200, """{"stopped":1}""") }
            route.endsWith("/turns") && historyFailures > 0 -> { historyFailures--; s.close() }
            route.endsWith("/turns") -> respond(200, buildJsonObject { putJsonArray("turns") { turns.filter { it.session.id == pathParts[1] && it.status != "running" }.forEach { add(turnToJson(it)) } } }.toString())
            route.endsWith("/live") -> respond(200, buildJsonObject { turns.lastOrNull { it.session.id == pathParts[1] }?.let { put("turn", turnToJson(it)) } }.toString())
            pathParts[0] == "sessions" && pathParts.last() == "artifact" -> { val a = chats.find { it.id == pathParts[1] }?.agent; respond(200, buildJsonObject { putJsonArray("choices") { artworks.keys.filter { it.startsWith("$a ") }.sorted().forEach { k -> add(buildJsonObject { put("path", k.substringAfter(' ')); put("name", k.split("/")[1]) }) } } }.toString()) }
            pathParts[0] == "approvals" -> {
                val i = approvals[pathParts[1]] ?: return respond(404, """{"error":"no such approval"}""")
                if (pathParts.size == 2) respond(200, buildJsonObject { put("approval", buildJsonObject { put("id", i.id); put("tool", "exec"); put("grantable", true); put("preview", buildJsonObject { put("kind", "command"); put("command", i.shellCommand) }) }) }.toString())
                else if (i.finished) respond(409, """{"error":"not pending"}""") else { i.finished = true; i.decision.put(pathParts[2]); respond(200, """{"ok":true}""") }
            }
            endpoint == "POST setup/agent" -> {
                val id = contents.str("id").orEmpty(); if (agents.any { it.id == id }) return respond(400, """{"error":"taken"}""")
                agents += Agent(id, contents.str("display_name").orEmpty(), contents.str("headline").orEmpty()).apply { files["SOUL.md"] = contents.str("system_prompt").orEmpty() }
                respond(200, """{"ok":true,"id":"$id"}""")
            }
            pathParts[0] == "agents" && pathParts.getOrNull(2) == "files" -> {
                val b = agents.find { it.id == pathParts[1] }?.files ?: return respond(404, """{"error":"no such agent"}""")
                if (method == "GET") respond(200, buildJsonObject { put("content", b[pathParts[3]].orEmpty()) }.toString())
                else if (contents.str("expected") != null && contents.str("expected") != b[pathParts[3]]) respond(409, """{"error":"changed","plain":"Isinya baru diubah agent. Buka ulang, lalu simpan lagi."}""")
                else { b[pathParts[3]] = contents.str("content").orEmpty(); respond(200, """{"ok":true}""") }
            }
            endpoint == "GET knowledge" -> respond(200, buildJsonObject { putJsonArray("collections") { knowledge.forEach { k -> add(buildJsonObject { put("id", k.first); put("name", k.second); putJsonArray("agents") { add(k.second) }; put("archived", false) }) } } }.toString())
            endpoint == "POST knowledge" -> { val a = (contents["agents"] as kotlinx.serialization.json.JsonArray).first().let { (it as kotlinx.serialization.json.JsonPrimitive).content }; val id = "k${knowledge.size + 1}"; knowledge += Triple(id, a, CopyOnWriteArrayList()); respond(201, """{"collection":{"id":"$id"}}""") }
            pathParts[0] == "knowledge" -> {
                val k = knowledge.find { it.first == pathParts[1] } ?: return respond(404, """{"error":"no such collection"}""")
                if (method == "POST") k.third.addAll(fileNames); if (method == "DELETE") k.third.remove(asked["path"])
                respond(200, buildJsonObject { putJsonArray("documents") { k.third.forEach { n -> add(buildJsonObject { put("path", n); put("size", 2048); put("status", "indexed") }) } } }.toString())
            }
            endpoint == "GET artifacts/about" || endpoint == "GET artifacts/text" -> {
                val path = asked["path"].orEmpty(); val text = artworks["${asked["agent"]} $path"] ?: return respond(404, """{"error":"x","plain":"Artifact itu sudah tidak ada."}""")
                val html = pageHtml(path.split("/").getOrElse(1) { "" } + ".html"); val kind = when (path.substringAfterLast('.')) { "md" -> "markdown"; "csv" -> "table"; else -> "html" }
                val title = html?.let { Regex("<title>(.*?)</title>").find(it)?.groupValues?.get(1) } ?: Regex("(?m)^# (.*)").find(text)?.groupValues?.get(1)
                if (pathParts[1] == "text") respond(200, buildJsonObject { put("text", if (kind == "html") html.orEmpty() else text); put("sha256", "x") }.toString())
                else respond(200, buildJsonObject { title?.let { put("title", it) }; put("kind", kind); putJsonArray("pages") { add(buildJsonObject { put("path", path); put("kind", kind) }) } }.toString())
            }
            endpoint == "GET events" -> {
                val since = asked["since"]?.toLong() ?: 0
                val l = eventLog.filter { it.num("seq")!! > since && (asked["turn"] == null || it.str("turnId") == asked["turn"]) }.take(asked["limit"]?.toInt() ?: 1000)
                respond(200, buildJsonObject { put("oldest", 1); put("latest", eventLog.size); putJsonArray("events") { l.forEach { add(it) } }; put("next", l.lastOrNull()?.num("seq") ?: since) }.toString())
            }
            endpoint == "GET events/stream" -> { asked["chat"]?.let { chatFilters[s] = it }; streamTo(s, output, headerMap["last-event-id"]?.toLongOrNull()) }
            endpoint == "POST artifacts/view" -> {
                val r = newSecret(); tickets[r] = contents.str("agent").orEmpty() to contents.str("path").orEmpty()
                respond(200, """{"src":"/artifact/$r/index.html"}""")
            }
            else -> respond(404, """{"error":"not found"}""")
        }
    }

    private fun streamTo(s: Socket, output: OutputStream, lastSeen: Long?) {
        synchronized(lock) {
            val newest = eventLog.size.toLong(); val begin = lastSeen ?: newest
            val t = StringBuilder("HTTP/1.1 200 OK\r\nContent-Type: text/event-stream\r\nCache-Control: no-store\r\nConnection: close\r\n\r\nretry: 3000\n\n")
            t.append("event: hello\ndata: {\"version\":\"1.12\",\"oldest\":1,\"latest\":$newest,\"epoch\":\"$epoch\"}\n\n")
            if (begin > newest) t.append("event: reset\ndata: {\"latest\":$newest}\n\n")
            t.append("id: ${minOf(begin, newest)}\n\n")
            eventLog.drop(minOf(begin, newest).toInt()).forEach { t.append(sseBlock(s, it.num("seq")!!.toInt(), it)) }
            listeners += s
            output.write(t.toString().toByteArray()); output.flush()
        }
        while (alive && s in listeners) { Thread.sleep(15_000); broadcast(": keep-alive\n\n") }
    }
    companion object { const val AGENT = "nouva"; const val GATEWAY = "local:web"; const val CHAT = "web-trial"; const val SESSION = "nouva:local:web:web-trial" }
}
