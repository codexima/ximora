package id.paimon.core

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
 * Nouride tiruan yang hidup di 127.0.0.1, di dalam app atau di tes. Ditulis dari kontrak dan aturan header Nouride
 * 0.8.71, bukan dari kodenya: lolos di sini belum berarti lolos di Nouride asli.
 *
 * Yang sengaja sama persis: halaman artifact cuma menjawab iframe (`Sec-Fetch-Dest`), CSP-nya, tiketnya, cookie sesi,
 * dan bentuk stream-nya.
 */
class FakeServer(private val jeda: Long = 35, contoh: Boolean = false) : AutoCloseable {
    data class Catatan(val jalur: String, val dest: String?, val site: String?, val cookie: Boolean, val kode: Int)
    private class Turn(val id: String, val sesi: Sesi, val tanya: String, val messageId: String, val lampiran: List<String> = emptyList()) { @Volatile var berhenti = false; @Volatile var pilihan = emptyList<String>(); val langkah = CopyOnWriteArrayList<JsonObject>(); @Volatile var jawab = ""; @Volatile var status = "running"; var mulai = System.currentTimeMillis() }
    private class Sesi(val id: String, val agent: String, val chat: String) { @Volatile var judul: String? = null; @Volatile var diubah = System.currentTimeMillis(); @Volatile var jalan = false }
    private class Agent(val id: String, @Volatile var nama: String, val keterangan: String) { val berkas = ConcurrentHashMap(mapOf("SOUL.md" to "", "MEMORY.md" to "")) }
    private class Izin(val id: String, val perintah: String) { val putusan = java.util.concurrent.LinkedBlockingQueue<String>(); @Volatile var selesai = false }

    private val soket = ServerSocket(0, 50, InetAddress.getByName("127.0.0.1"))
    val alamat = "http://127.0.0.1:${soket.localPort}"
    val token = "coba"
    val catatan = CopyOnWriteArrayList<Catatan>()
    @Volatile var tukarToken = 0; private set
    private val acak = SecureRandom()
    private val sesi = ConcurrentHashMap.newKeySet<String>()
    private val tiket = ConcurrentHashMap<String, Pair<String, String>>()
    private val obrolan = CopyOnWriteArrayList<Sesi>()
    private val agents = CopyOnWriteArrayList(listOf(Agent(AGENT, "Agent utama", "Dipakai kalau obrolannya tidak di dalam proyek")))
    private val izin = ConcurrentHashMap<String, Izin>()
    private val koleksi = CopyOnWriteArrayList<Triple<String, String, CopyOnWriteArrayList<String>>>()
    /** Artifact yang ada: `agent` ke nama halaman di `resources/tiruan`, atau isi teksnya. */
    private val karya = ConcurrentHashMap<String, String>()
    private val penonton = CopyOnWriteArrayList<Socket>()
    private val saringan = ConcurrentHashMap<Socket, String>()
    private val kejadian = CopyOnWriteArrayList<JsonObject>()
    private val turns = CopyOnWriteArrayList<Turn>()
    private val kunci = Any()
    @Volatile private var hidup = true
    @Volatile var zaman = "z1"
    /** Berapa permintaan riwayat berikutnya yang dijatuhkan, buat tes. */
    @Volatile var jatuhkanRiwayat = 0

    init { thread(isDaemon = true, name = "tiruan") { while (hidup) runCatching { soket.accept() }.getOrNull()?.let { s -> thread(isDaemon = true) { runCatching { layani(s) }.onFailure { if (hidup && it !is java.io.IOException) it.printStackTrace() }; if (s !in penonton) runCatching { s.close() } } } } }
    override fun close() { hidup = false; soket.close(); putuskan() }
    fun putuskan() { penonton.forEach { runCatching { it.close() } }; penonton.clear() }
    fun habiskanSesi() { sesi.clear(); putuskan() }

    private fun rahasia() = ByteArray(32).also(acak::nextBytes).joinToString("") { "%02x".format(it) }
    private val berkasHalaman = mapOf("menu-warung.html" to "stall-menu.html", "patungan.html" to "split-bill.html", "uji.html" to "sandbox-test.html")
    private fun halaman(nama: String) = berkasHalaman[nama]?.let { javaClass.getResourceAsStream("/fake/$it") }?.use { it.readBytes().decodeToString() }

    private fun catat(t: Turn, kind: String, isi: JsonObjectBuilder.() -> Unit) = synchronized(kunci) {
        val b = buildJsonObject { put("seq", kejadian.size + 1); put("at", System.currentTimeMillis()); put("turnId", t.id); put("agentId", t.sesi.agent); put("gatewayId", GATEWAY); put("chatId", t.sesi.chat); put("kind", kind); put("data", buildJsonObject(isi)) }
        kejadian += b
        penonton.forEach { s -> tulis(s, blok(s, kejadian.size, b)) }
    }
    /** Yang bukan dari obrolan yang diikuti cuma memajukan kursornya, tanpa isi. */
    private fun blok(s: Socket, seq: Int, b: JsonObject) = if (saringan[s].let { it == null || it == b.kata("chatId") }) "id: $seq\ndata: $b\n\n" else "id: $seq\n\n"
    private fun tulis(s: Socket, teks: String) { runCatching { s.getOutputStream().apply { write(teks.toByteArray()); flush() } }.onFailure { penonton.remove(s) } }
    private fun siar(teks: String) = synchronized(kunci) { penonton.forEach { s -> tulis(s, teks) } }
    private fun langkah(t: Turn, kind: String, isi: JsonObjectBuilder.() -> Unit) { val n = t.langkah.size + 1; t.langkah += buildJsonObject { put("seq", n); put("at", System.currentTimeMillis()); put("kind", kind); isi() }; catat(t, kind) { put("step", n); isi() } }

    private fun jalankan(t: Turn) {
        fun bilang(teks: String) { for (p in teks.chunked(6)) { if (t.berhenti) return; val dari = t.jawab.length; t.jawab += p; catat(t, "reply") { put("from", dari); put("text", p) }; Thread.sleep(jeda) } }
        t.sesi.jalan = true
        catat(t, "turn") { put("phase", "start"); put("prompt", t.tanya); put("messageId", t.messageId); put("senderId", "u1") }
        val tanya = t.tanya.lowercase(); val uji = "uji" in tanya; val agent = t.sesi.agent
        when {
            uji || Regex("artifact|kalkulator|halaman").containsMatchIn(tanya) -> {
                val nama = if (uji) "uji" else "patungan"
                langkah(t, "tool") { put("text", "write artifacts/$nama/index.html"); put("callId", "c1"); put("name", "write") }
                for (kb in listOf("0.8", "2.1", "3.4")) { siar("event: thinking\ndata: ${buildJsonObject { put("turnId", t.id); put("text", "generating · $kb KB") }}\n\n"); Thread.sleep(jeda * 6) }
                karya["$agent artifacts/$nama/index.html"] = ""
                langkah(t, "tool_done") { put("text", "3.4 KB"); put("callId", "c1"); put("name", "write"); put("error", false); put("outcome", "ok"); put("page", "/artifacts/$agent/artifacts/$nama/index.html") }
                bilang(if (uji) "Halaman ujinya jadi. Buka kartunya buat lihat hasil tesnya." else "Kalkulator patungannya jadi. Buka kartunya, lalu ganti angkanya.")
            }
            "hapus" in tanya -> {
                langkah(t, "tool") { put("text", "exec rm log"); put("callId", "c1"); put("name", "exec") }
                val i = Izin("ap${izin.size + 1}", "rm -r logs/2026-11").also { izin[it.id] = it }
                langkah(t, "waiting") { put("text", "menunggu izin"); put("callId", "c1"); put("name", "exec"); put("approvalId", i.id) }
                var d: String? = null; while (d == null && !t.berhenti && hidup) d = i.putusan.poll(50, java.util.concurrent.TimeUnit.MILLISECONDS)
                val tolak = d == null || d == "deny"
                langkah(t, "tool_done") { put("text", if (tolak) "ditolak" else "selesai"); put("callId", "c1"); put("name", "exec"); put("error", tolak); put("outcome", if (tolak) "failed" else "ok") }
                bilang(if (tolak) "Oke, nggak jadi dihapus." else "Log bulan November sudah dihapus.")
            }
            "pilih" in tanya -> { bilang("Mau yang mana?"); t.pilihan = listOf("Yang ringkas", "Yang lengkap") }
            else -> bilang((if (t.lampiran.isEmpty()) "" else "File ${t.lampiran.joinToString()} sudah masuk. ") + "Ini jawaban dari server tiruan di HP-mu, belum dari Nouride. Kamu tadi nulis: \"${t.tanya}\". Coba minta kalkulator, nanti muncul artifact yang bisa dibuka.")
        }
        t.status = if (t.berhenti) "cancelled" else "done"; t.sesi.jalan = false; t.sesi.diubah = System.currentTimeMillis()
        catat(t, "turn") { put("phase", "end"); put("status", t.status); put("reply", t.jawab.take(4000)); put("replyChars", t.jawab.length) }
        // Nouride asli mengirim ini sesudah turn-nya selesai.
        catat(t, "usage") { put("inputTokens", 1); put("outputTokens", 1) }
    }

    init { if (contoh) isiContoh() }
    private fun isiContoh() {
        val kini = System.currentTimeMillis(); val jam = 3_600_000L
        agents += Agent("warung", "Warung Mbok Sri", "Menu, promosi, dan catatan jualan").apply { berkas["SOUL.md"] = "Kamu bantu urus Warung Mbok Sri.\n\nHarga selalu rupiah, tanpa desimal. Jangan janjikan promo yang belum disetujui."; berkas["MEMORY.md"] = "Prices are always shown in rupiah, no decimals." }
        agents += Agent("korea", "Belajar Korea", "Kosakata dan tata bahasa harian").apply { berkas["SOUL.md"] = "Ajari kosakata sehari-hari. Selalu tulis hangul, cara baca, dan artinya."; berkas["MEMORY.md"] = "" }
        koleksi += Triple("k1", "warung", CopyOnWriteArrayList(listOf("daftar-harga.csv", "nota-dua-minggu.csv")))
        karya["warung artifacts/menu-warung/index.html"] = "<title>Menu warung</title>"; karya["warung artifacts/harga/daftar.csv"] = "menu,harga\nSoto ayam,17000\n\"Nasi rames, komplit\",20000\nWedang jahe,7000\n"
        karya["korea artifacts/kosakata/minggu-1.md"] = "# Kosakata minggu 1\n\n- **안녕하세요** (annyeonghaseyo): halo\n- **감사합니다** (gamsahamnida): terima kasih\n- **물** (mul): air\n"
        fun lama(id: String, agent: String, judul: String, umur: Long, vararg isi: Triple<String, String, String?>) {
            val s = Sesi("$agent:$GATEWAY:$id", agent, id).also { it.judul = judul; it.diubah = kini - umur; obrolan += it }
            isi.forEachIndexed { i, (tanya, jawab, page) -> turns += Turn("$id-$i", s, tanya, "$id-m$i").apply { this.jawab = jawab; status = "done"; mulai = kini - umur - (isi.size - i) * 60_000L; page?.let { p -> langkah += buildJsonObject { put("seq", 1); put("kind", "tool_done"); put("text", "Tulis ${p.substringAfterLast('/')}"); put("name", "write"); put("page", p) } } } }
        }
        lama("menu", "warung", "Halaman menu buat pelanggan", jam / 2, Triple("Bikin halaman menu dari daftar harga ini.", "Menunya jadi. Ketuk **+** di tiap menu, totalnya langsung kehitung di bawah.", "/artifacts/warung/artifacts/menu-warung/index.html"), Triple("Sekalian daftar harganya dalam tabel.", "Ada di bawah ini, urut dari yang paling laku.", "/artifacts/warung/artifacts/harga/daftar.csv"))
        lama("promo", "warung", "Kalimat promosi buat status WA", 9 * jam, Triple("Bikinin 2 kalimat status WA buat soto ayam.", "1. Soto ayam udah mateng dari jam 7. Kuahnya bening, kenyangnya awet.\n2. Hujan gini paling pas soto anget. Masih ada sampai jam 2.", null))
        lama("kosakata", "korea", "Kosakata minggu pertama", 30 * jam, Triple("Rangkum kosakata minggu 1.", "Sudah kurangkum jadi satu halaman. Hafalkan tiga dulu.", "/artifacts/korea/artifacts/kosakata/minggu-1.md"))
        lama("ram", AGENT, "Beda RAM dan swap", 80 * jam, Triple("Jelasin beda RAM sama swap pakai analogi.", "RAM itu meja kerja, swap itu lemari di pojok kamar.\n\nBarang di meja langsung keambil. Begitu mejanya penuh, sebagian dipindah ke lemari, dan ambilnya jadi lama.", null))
    }

    private fun layani(s: Socket) {
        val masuk = BufferedInputStream(s.getInputStream()); val keluar = s.getOutputStream()
        fun baris(): String { val b = java.io.ByteArrayOutputStream(); while (true) { val c = masuk.read(); if (c < 0 || c == '\n'.code) break; if (c != '\r'.code) b.write(c) }; return b.toString("UTF-8") }
        val (cara, penuh) = baris().split(" ").takeIf { it.size >= 2 } ?: return
        val kepala = buildMap { while (true) { val b = baris(); if (b.isEmpty()) break; put(b.substringBefore(":").lowercase(), b.substringAfter(":").trim()) } }
        var namaFile = emptyList<String>()
        val badan = ByteArray(kepala["content-length"]?.toInt() ?: 0).also { var n = 0; while (n < it.size) { val r = masuk.read(it, n, it.size - n); if (r < 0) break; n += r } }.let { b -> namaFile = Regex("filename=\"([^\"]*)\"").findAll(b.decodeToString()).map { it.groupValues[1] }.toList(); b.decodeToString() }
        val jalur = penuh.substringBefore("?")
        val tanya = penuh.substringAfter("?", "").split("&").filter { "=" in it }.associate { it.substringBefore("=") to java.net.URLDecoder.decode(it.substringAfter("="), "UTF-8") }
        val dest = kepala["sec-fetch-dest"]
        fun jawab(kode: Int, isi: String, jenis: String = "application/json", vararg lain: Pair<String, String>) {
            catatan += Catatan(jalur.replace(Regex("[0-9a-f]{64}"), "<tiket>"), dest, kepala["sec-fetch-site"], "cookie" in kepala, kode)
            val b = isi.toByteArray()
            keluar.write(("HTTP/1.1 $kode X\r\nContent-Type: $jenis\r\nContent-Length: ${b.size}\r\nConnection: close\r\nCache-Control: no-store\r\n" + lain.joinToString("") { "${it.first}: ${it.second}\r\n" } + "\r\n").toByteArray()); keluar.write(b); keluar.flush()
        }
        if (jalur == "/health") return jawab(200, """{"status":"ok","eventProtocol":"1.12"}""")
        if (jalur.startsWith("/artifact/")) {
            val bagian = jalur.split("/"); val (_, path) = tiket[bagian.getOrNull(2)] ?: return jawab(404, "That page is not there any more.", "text/plain")
            if (dest != null && dest != "iframe") return jawab(404, "This page is shown inside Nouride, not in a tab of its own.", "text/plain")
            val html = halaman(path.split("/")[1] + ".html")?.takeIf { bagian.last() == "index.html" } ?: return jawab(404, "tidak ada", "text/plain")
            val folder = "http://${kepala["host"]}/artifact/${bagian[2]}/"
            return jawab(200, html, "text/html; charset=utf-8", "Content-Security-Policy" to "sandbox allow-scripts allow-downloads; default-src 'none'; script-src 'unsafe-inline' $folder; style-src 'unsafe-inline' $folder; img-src data: $folder; font-src data: $folder; media-src data: $folder; connect-src $folder; form-action 'none'; frame-ancestors 'self'; base-uri 'none'", "X-Frame-Options" to "SAMEORIGIN", "X-Content-Type-Options" to "nosniff")
        }
        if (!jalur.startsWith("/api/control/")) return jawab(404, """{"error":"not found"}""")
        if (cara != "GET" && (kepala["sec-fetch-site"] ?: "none") !in setOf("same-origin", "none")) return jawab(403, """{"error":"forbidden"}""")
        val isi = if (badan.isBlank() || "json" !in kepala["content-type"].orEmpty()) JsonObject(emptyMap()) else json.decodeFromString(JsonObject.serializer(), badan)
        val rute = "$cara " + jalur.removePrefix("/api/control/")
        val ruas = jalur.removePrefix("/api/control/").split("/").map { java.net.URLDecoder.decode(it.replace("+", "%2B"), "UTF-8") }
        if (rute == "POST auth/device") {
            if (isi.kata("token") != token) return jawab(401, """{"error":"this device's sign-in is not valid any more"}""")
            tukarToken++; val r = rahasia(); sesi += r
            return jawab(200, """{"user":{"id":"u1"},"expiresAt":0}""", "application/json", "Set-Cookie" to "nouride_session=$r; HttpOnly; Path=/; SameSite=Lax; Max-Age=604800")
        }
        if (kepala["cookie"]?.substringAfter("nouride_session=", "")?.substringBefore(";").orEmpty() !in sesi) return jawab(401, """{"error":"unauthorized"}""")
        fun turnJson(t: Turn) = buildJsonObject { put("id", t.id); put("messageId", t.messageId); put("status", t.status); put("prompt", t.tanya); put("reply", t.jawab); put("startedAt", t.mulai); if (t.pilihan.isNotEmpty()) put("question", buildJsonObject { put("text", t.jawab); putJsonArray("choices") { t.pilihan.forEach { add(it) } } }); putJsonArray("attachments") { t.lampiran.forEach { add(buildJsonObject { put("name", it); put("direction", "in") }) } }; putJsonArray("steps") { t.langkah.forEach { add(it) } } }
        when {
            rute == "GET auth/me" -> jawab(200, """{"kind":"user","role":"admin","user":{"id":"u1"}}""")
            rute == "GET status" -> jawab(200, buildJsonObject { put("status", "ok"); put("orchestrator", AGENT); putJsonArray("agents") { agents.forEach { a -> add(buildJsonObject { put("id", a.id); put("displayName", a.nama); put("headline", a.keterangan); put("enabled", true); put("provider", "tiruan"); put("model", "model-tiruan") }) } } }.toString())
            rute == "GET sessions" -> {
                val q = tanya["q"]?.lowercase()
                jawab(200, buildJsonObject { putJsonArray("sessions") { obrolan.filter { s -> q == null || q in s.judul.orEmpty().lowercase() || q in turns.firstOrNull { it.sesi === s }?.tanya.orEmpty().lowercase() }.sortedByDescending { it.diubah }.forEach { s -> add(buildJsonObject { put("id", s.id); put("agentId", s.agent); put("chatId", s.chat); put("gatewayId", GATEWAY); put("updatedAt", s.diubah); put("running", s.jalan); put("title", s.judul); put("kind", "private") }) } } }.toString())
            }
            ruas[0] == "sessions" && ruas.size == 2 && cara == "DELETE" -> { obrolan.removeIf { it.id == ruas[1] }; jawab(200, """{"ok":true}""") }
            rute == "POST chat/upload" -> jawab(200, buildJsonObject { putJsonArray("files") { namaFile.forEach { n -> add(buildJsonObject { put("path", "/up/$n"); put("name", n); put("mimeType", "application/octet-stream") }) } } }.toString())
            rute == "POST chat/send" -> {
                val lampiran = (isi["attachments"] as? kotlinx.serialization.json.JsonArray)?.mapNotNull { (it as? JsonObject)?.kata("filename") }.orEmpty(); val teks = isi.kata("text").orEmpty()
                val s2 = isi.kata("sessionId")?.let { id -> obrolan.find { it.id == id } } ?: isi.kata("agent")?.let { a ->
                    val n = obrolan.count { it.chat.startsWith(CHAT) }; val chat = if (n == 0) CHAT else "$CHAT-${n + 1}"
                    Sesi("$a:$GATEWAY:$chat", a, chat).also { it.judul = teks.take(40).ifEmpty { lampiran.firstOrNull() }; it.jalan = true; obrolan += it }
                } ?: return jawab(404, """{"error":"no such session"}""")
                val t = Turn("t${turns.size + 1}", s2, teks, "m${turns.size + 1}", lampiran); turns += t
                thread(isDaemon = true) { Thread.sleep(jeda * 4); jalankan(t) }
                jawab(200, buildJsonObject { put("sessionId", s2.id); put("chatId", s2.chat); put("messageId", t.messageId); put("agentId", s2.agent) }.toString())
            }
            rute == "POST stop" -> { turns.filter { it.sesi.chat == isi.kata("chatId") && it.status == "running" }.forEach { it.berhenti = true }; jawab(200, """{"stopped":1}""") }
            jalur.endsWith("/turns") && jatuhkanRiwayat > 0 -> { jatuhkanRiwayat--; s.close() }
            jalur.endsWith("/turns") -> jawab(200, buildJsonObject { putJsonArray("turns") { turns.filter { it.sesi.id == ruas[1] && it.status != "running" }.forEach { add(turnJson(it)) } } }.toString())
            jalur.endsWith("/live") -> jawab(200, buildJsonObject { turns.lastOrNull { it.sesi.id == ruas[1] }?.let { put("turn", turnJson(it)) } }.toString())
            ruas[0] == "sessions" && ruas.last() == "artifact" -> { val a = obrolan.find { it.id == ruas[1] }?.agent; jawab(200, buildJsonObject { putJsonArray("choices") { karya.keys.filter { it.startsWith("$a ") }.sorted().forEach { k -> add(buildJsonObject { put("path", k.substringAfter(' ')); put("name", k.split("/")[1]) }) } } }.toString()) }
            ruas[0] == "approvals" -> {
                val i = izin[ruas[1]] ?: return jawab(404, """{"error":"no such approval"}""")
                if (ruas.size == 2) jawab(200, buildJsonObject { put("approval", buildJsonObject { put("id", i.id); put("tool", "exec"); put("grantable", true); put("preview", buildJsonObject { put("kind", "command"); put("command", i.perintah) }) }) }.toString())
                else if (i.selesai) jawab(409, """{"error":"not pending"}""") else { i.selesai = true; i.putusan.put(ruas[2]); jawab(200, """{"ok":true}""") }
            }
            rute == "POST setup/agent" -> {
                val id = isi.kata("id").orEmpty(); if (agents.any { it.id == id }) return jawab(400, """{"error":"taken"}""")
                agents += Agent(id, isi.kata("display_name").orEmpty(), isi.kata("headline").orEmpty()).apply { berkas["SOUL.md"] = isi.kata("system_prompt").orEmpty() }
                jawab(200, """{"ok":true,"id":"$id"}""")
            }
            ruas[0] == "agents" && ruas.getOrNull(2) == "files" -> {
                val b = agents.find { it.id == ruas[1] }?.berkas ?: return jawab(404, """{"error":"no such agent"}""")
                if (cara == "GET") jawab(200, buildJsonObject { put("content", b[ruas[3]].orEmpty()) }.toString())
                else if (isi.kata("expected") != null && isi.kata("expected") != b[ruas[3]]) jawab(409, """{"error":"changed","plain":"Isinya baru diubah agent. Buka ulang, lalu simpan lagi."}""")
                else { b[ruas[3]] = isi.kata("content").orEmpty(); jawab(200, """{"ok":true}""") }
            }
            rute == "GET knowledge" -> jawab(200, buildJsonObject { putJsonArray("collections") { koleksi.forEach { k -> add(buildJsonObject { put("id", k.first); put("name", k.second); putJsonArray("agents") { add(k.second) }; put("archived", false) }) } } }.toString())
            rute == "POST knowledge" -> { val a = (isi["agents"] as kotlinx.serialization.json.JsonArray).first().let { (it as kotlinx.serialization.json.JsonPrimitive).content }; val id = "k${koleksi.size + 1}"; koleksi += Triple(id, a, CopyOnWriteArrayList()); jawab(201, """{"collection":{"id":"$id"}}""") }
            ruas[0] == "knowledge" -> {
                val k = koleksi.find { it.first == ruas[1] } ?: return jawab(404, """{"error":"no such collection"}""")
                if (cara == "POST") k.third.addAll(namaFile); if (cara == "DELETE") k.third.remove(tanya["path"])
                jawab(200, buildJsonObject { putJsonArray("documents") { k.third.forEach { n -> add(buildJsonObject { put("path", n); put("size", 2048); put("status", "indexed") }) } } }.toString())
            }
            rute == "GET artifacts/about" || rute == "GET artifacts/text" -> {
                val path = tanya["path"].orEmpty(); val teks = karya["${tanya["agent"]} $path"] ?: return jawab(404, """{"error":"x","plain":"Artifact itu sudah tidak ada."}""")
                val html = halaman(path.split("/").getOrElse(1) { "" } + ".html"); val jenis = when (path.substringAfterLast('.')) { "md" -> "markdown"; "csv" -> "table"; else -> "html" }
                val judul = html?.let { Regex("<title>(.*?)</title>").find(it)?.groupValues?.get(1) } ?: Regex("(?m)^# (.*)").find(teks)?.groupValues?.get(1)
                if (ruas[1] == "text") jawab(200, buildJsonObject { put("text", if (jenis == "html") html.orEmpty() else teks); put("sha256", "x") }.toString())
                else jawab(200, buildJsonObject { judul?.let { put("title", it) }; put("kind", jenis); putJsonArray("pages") { add(buildJsonObject { put("path", path); put("kind", jenis) }) } }.toString())
            }
            rute == "GET events" -> {
                val sejak = tanya["since"]?.toLong() ?: 0
                val l = kejadian.filter { it.angka("seq")!! > sejak && (tanya["turn"] == null || it.kata("turnId") == tanya["turn"]) }.take(tanya["limit"]?.toInt() ?: 1000)
                jawab(200, buildJsonObject { put("oldest", 1); put("latest", kejadian.size); putJsonArray("events") { l.forEach { add(it) } }; put("next", l.lastOrNull()?.angka("seq") ?: sejak) }.toString())
            }
            rute == "GET events/stream" -> { tanya["chat"]?.let { saringan[s] = it }; alirkan(s, keluar, kepala["last-event-id"]?.toLongOrNull()) }
            rute == "POST artifacts/view" -> {
                val r = rahasia(); tiket[r] = isi.kata("agent").orEmpty() to isi.kata("path").orEmpty()
                jawab(200, """{"src":"/artifact/$r/index.html"}""")
            }
            else -> jawab(404, """{"error":"not found"}""")
        }
    }

    private fun alirkan(s: Socket, keluar: OutputStream, terakhir: Long?) {
        synchronized(kunci) {
            val terbaru = kejadian.size.toLong(); val mulai = terakhir ?: terbaru
            val t = StringBuilder("HTTP/1.1 200 OK\r\nContent-Type: text/event-stream\r\nCache-Control: no-store\r\nConnection: close\r\n\r\nretry: 3000\n\n")
            t.append("event: hello\ndata: {\"version\":\"1.12\",\"oldest\":1,\"latest\":$terbaru,\"epoch\":\"$zaman\"}\n\n")
            if (mulai > terbaru) t.append("event: reset\ndata: {\"latest\":$terbaru}\n\n")
            t.append("id: ${minOf(mulai, terbaru)}\n\n")
            kejadian.drop(minOf(mulai, terbaru).toInt()).forEach { t.append(blok(s, it.angka("seq")!!.toInt(), it)) }
            penonton += s
            keluar.write(t.toString().toByteArray()); keluar.flush()
        }
        while (hidup && s in penonton) { Thread.sleep(15_000); siar(": keep-alive\n\n") }
    }
    companion object { const val AGENT = "nouva"; const val GATEWAY = "local:web"; const val CHAT = "web-coba"; const val SESI = "nouva:local:web:web-coba" }
}
