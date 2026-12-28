import ximora.core.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import kotlin.test.*

class WorkspaceTest {
    private fun nouride(t: FakeServer) = Nouride(safeBaseUrl(t.baseUrl)!!) { t.token }
    private fun runCase(block: suspend CoroutineScope.(FakeServer, Nouride, Workspace) -> Unit) = runBlocking { FakeServer(2, withSamples = true).use { t -> val n = nouride(t); val r = Workspace(n); r.refresh(); withTimeout(20_000) { block(t, n, r) } } }

    @Test fun `project chats do not leak into other projects`() = runCase { _, _, r ->
        val i = r.contents.value; assertEquals(listOf("ximora-warung", "ximora-korea"), i.projects.map { it.id })
        assertEquals(2, i.chatsIn("ximora-warung").size); assertEquals(1, i.chatsIn("ximora-korea").size); assertEquals(listOf("Beda RAM dan swap"), i.chatsIn(null).map { it.title }); assertTrue(i.chatsIn("ximora-korea").none { it.agentId != "ximora-korea" })
    }
    @Test fun `creating a project with instructions and files, automatic approval off`() = runCase { _, n, r ->
        val id = r.createProject("Skripsi Bab 3", "Metode", "Jawab ringkas.", false); assertEquals("ximora-skripsi-bab-3", id); assertTrue(r.contents.value.projects.any { it.name == "Skripsi Bab 3" })
        assertEquals(listOf("catatan.md"), r.addFiles(id, listOf(Upload("catatan.md", "text/markdown", "halo".toByteArray()))).map { it.path })
        assertEquals("Jawab ringkas.", r.openProject(id).instructions); r.saveInstructions(id, "Jawab panjang.", "Jawab ringkas."); assertEquals("Jawab panjang.", r.openProject(id).instructions)
        assertFailsWith<NourideRejected> { r.saveInstructions(id, "x", "yang lama") }; assertEquals(emptyList(), r.deleteFile(id, "catatan.md"))
        n.send("halo", null, id); r.refresh(); assertEquals(1, r.contents.value.chatsIn(id).size); assertEquals(2, r.contents.value.chatsIn("ximora-warung").size)
    }
    @Test fun `other agents and Telegram chats are nowhere, until brand json lists the agent`() = runBlocking {
        suspend fun look(brand: String?) = FakeServer(2, withSamples = true, brandFile = brand).use { t -> val r = Workspace(nouride(t)); r.refresh(); r.loadArtifacts(); val i = r.contents.value; Triple(i.projects.map { it.id }, (i.chats + r.search("soto")).mapNotNull { it.title }.toSet(), i.artifact.map { it.page.agent }.toSet()) }
        for (brand in listOf(null, "{}", """{"agents":"pustaka"}""", """{"agents":["nobody"]}""", "not json")) look(brand).let { (projects, titles, artifact) -> assertEquals(listOf("ximora-warung", "ximora-korea"), projects, brand); assertTrue(titles.none { "ustaka" in it || "Telegram" in it }, "$brand: $titles"); assertTrue("Beda RAM dan swap" in titles); assertEquals(setOf("ximora-warung", "ximora-korea"), artifact, brand) }
        look("""{"agents":["pustaka"]}""").let { (projects, titles, artifact) -> assertEquals(listOf("ximora-warung", "ximora-korea", "pustaka"), projects); assertTrue("Obrolan pustaka" in titles && titles.none { "Telegram" in it }, "$titles"); assertTrue("pustaka" in artifact) }
    }
    @Test fun `the id of a new project`() {
        val taken = setOf("ximora-shop", "ximora-shop-2")
        for ((name, id) in listOf("Shop" to "ximora-shop-3", "3 Kopi & Teh" to "ximora-3-kopi-teh", "한국어" to "ximora-project", "é" to "ximora-e", "a".repeat(60) to "ximora-" + "a".repeat(21))) { assertEquals(id, Shown.newProjectId(name, taken)); assertTrue(Regex("[a-z][a-z0-9-]{1,31}").matches(id)) }
        assertEquals(listOf("telegram:main", "discord:x", "whatsapp:y"), listOf("telegram:main", "discord:x", "whatsapp:y", "local:web", "telegram").filter(Shown::isChatApp))
    }
    @Test fun `a gallery across projects, and the text of its files`() = runCase { _, n, r ->
        r.loadArtifacts(); val a = r.contents.value.artifact; assertEquals(setOf("Menu warung", "Harga", "Kosakata minggu 1"), a.map { it.title }.toSet()); assertEquals(setOf("html", "table", "markdown"), a.map { it.kind }.toSet())
        assertTrue(n.text(a.first { it.kind == "markdown" }.page).text.startsWith("# Kosakata"))
        r.loadArtifacts("ximora-korea"); assertEquals(3, r.contents.value.artifact.size)
    }
    @Test fun `the app takes its name from the server, and keeps its own when there is none`() {
        for ((file, name) in listOf("""{"name":" Rumah "}""" to "Rumah", """{"name":""}""" to null, "not json" to null, null to null)) FakeServer(2, brandFile = file).use { assertEquals(name, nouride(it).brandName()) }
    }
    @Test fun `searching and deleting chats`() = runCase { _, _, r -> val h = r.search("swap"); assertEquals("Beda RAM dan swap", h.single().title); r.discard(h.single().id); r.refresh(); assertTrue(r.contents.value.chatsIn(null).isEmpty()) }

    private suspend fun openChat(s: CoroutineScope, n: Nouride, agent: String, text: String, files: List<Upload> = emptyList()): Pair<Chat, Job> { val o = Chat(n, agent); val k = o.send(text, files); return o to s.launch(Dispatchers.Default) { o.follow(k.sessionId, k.chatId, FakeServer.GATEWAY) } }
    @Test fun `a greeting comes from the agent's own IDENTITY file`() = runCase { _, n, _ ->
        val r = Workspace(n); r.greet(null); assertEquals(emptyMap(), r.contents.value.greetings, "no agent known yet"); r.refresh(); r.greet(null); r.greet("ximora-warung"); r.greet("ximora-korea"); r.greet("gone")
        assertEquals(mapOf(FakeServer.AGENT to "", "ximora-warung" to "Mau bikin apa buat warung hari ini?", "ximora-korea" to "", "gone" to ""), r.contents.value.greetings)
        n.saveFile("ximora-warung", "IDENTITY.md", "- **Name:** Warung", n.files("ximora-warung", "IDENTITY.md")); r.greet("ximora-warung"); assertEquals("", r.contents.value.greetings["ximora-warung"], "taken out of the file")
    }
    @Test fun `the greeting line in the shapes people write it`() {
        for ((text, expected) in listOf("- **Greeting:** Halo: apa kabar?" to "Halo: apa kabar?", "greeting : Hi" to "Hi", "* __Greeting__: Hey" to "Hey", "Greeting:" to "", "- **Headline:** Greeting: no" to "", "Greetings from Bio" to "", "" to "")) assertEquals(expected, Workspace.greetingIn("# IDENTITY\r\n\r\n- **Name:** A\r\n$text\r\n"), text)
        assertEquals(120, Workspace.greetingIn("Greeting: " + "a".repeat(400)).length)
    }
    @Test fun `an approval is shown, answered, and the work goes on`() = runCase { _, n, _ ->
        val (o, j) = openChat(this, n, FakeServer.AGENT, "hapus log lama"); val i = o.state.first { it.exchanges.lastOrNull()?.approvals != null }.exchanges.last().approvals!!
        assertEquals("rm -r logs/2026-11", i.contents); o.respond(i.id, Decision.Once); assertEquals("Log bulan November sudah dihapus.", o.state.first { it.exchanges.last().state == TurnState.Done }.exchanges.last().answer)
        assertFailsWith<NourideRejected> { o.respond(i.id, Decision.Deny) }; j.cancelAndJoin()
    }
    @Test fun `a chat opened while its approval is waiting still shows it`() = runCase { _, n, _ ->
        val k = Chat(n, FakeServer.AGENT).send("hapus log lama"); delay(400)
        val o = Chat(n, FakeServer.AGENT, initialSession = k.sessionId); val j = launch(Dispatchers.Default) { o.follow(k.sessionId, k.chatId, FakeServer.GATEWAY) }
        assertEquals("rm -r logs/2026-11", o.state.first { it.exchanges.lastOrNull()?.approvals != null }.exchanges.last().approvals!!.contents); j.cancelAndJoin()
    }
    @Test fun `suggested replies appear after the turn, late rows do not create a ghost turn`() = runCase { _, n, _ -> val (o, j) = openChat(this, n, FakeServer.AGENT, "tolong pilih"); assertEquals(listOf("Yang ringkas", "Yang lengkap"), o.state.first { it.exchanges.lastOrNull()?.choices?.isNotEmpty() == true }.exchanges.last().choices); delay(300); assertEquals(1, o.state.value.exchanges.size); j.cancelAndJoin() }
    @Test fun `attachments arrive`() = runCase { _, n, _ -> val (o, j) = openChat(this, n, "ximora-korea", "lihat ini", listOf(Upload("foto.jpg", "image/jpeg", byteArrayOf(1, 2, 3)))); val g = o.state.first { it.exchanges.lastOrNull()?.attachments?.isNotEmpty() == true }.exchanges.last(); assertEquals(listOf("foto.jpg"), g.attachments); assertTrue(g.answer.startsWith("File foto.jpg")); j.cancelAndJoin() }
    @Test fun `two running chats do not mix`() = runCase { _, n, _ ->
        val (a, jobA) = openChat(this, n, FakeServer.AGENT, "a".repeat(300)); val (b, jobB) = openChat(this, n, "ximora-korea", "b".repeat(300))
        for ((o, h) in listOf(a to "a", b to "b")) { val g = o.state.first { it.exchanges.isNotEmpty() && it.exchanges.all { x -> x.state == TurnState.Done } }.exchanges.single(); assertTrue(h.repeat(300) in g.answer) }
        jobA.cancelAndJoin(); jobB.cancelAndJoin()
    }
    @Test fun `stopping midway`() = runBlocking { FakeServer(20).use { t -> val n = nouride(t); val (o, j) = openChat(this, n, FakeServer.AGENT, "c".repeat(900)); withTimeout(20_000) { o.state.first { (it.exchanges.lastOrNull()?.answer?.length ?: 0) > 30 }; o.stopTurn(); val g = o.state.first { it.exchanges.last().state == TurnState.Stopped }.exchanges.single(); assertTrue(g.answer.length < 900) }; j.cancelAndJoin() } }
}
