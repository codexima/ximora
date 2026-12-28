import ximora.core.*
import kotlinx.serialization.json.*
import kotlin.test.*

/** Runs `shared/cases/reducer.json`, the same cases as `cases.test.mjs` on the web. */
class ReducerTest {
    private val cases = json.parseToJsonElement(javaClass.getResource("/reducer.json")!!.readText()).jsonArray.map { it.jsonObject }

    @Test fun `shared cases`() {
        assertTrue(cases.size >= 10)
        for (k in cases) {
            val name = k["name"]!!.jsonPrimitive.content; val t = LiveTurn("t1"); val h = k["expect"]!!.jsonObject
            val rows = k["rows"]!!.jsonArray.mapIndexed { i, b -> EventRow(i + 1L, 1000L + i * 100, "t1", "a", "local", "c", b.jsonArray[0].jsonPrimitive.content, b.jsonArray[1].jsonObject) }
            rows.forEach(t::absorb)
            if (k["repeat"] != null) rows.forEach { assertFalse(t.absorb(it), name) }
            val b = t.summary()
            assertEquals(h["answer"]!!.jsonPrimitive.content, t.answer, name); assertEquals(h["state"]!!.jsonPrimitive.content, t.state.name.lowercase(), name)
            assertEquals(h["side"] != null, t.isSide, name)
            h["steps"]?.let { l -> assertEquals(l.jsonArray.map { x -> x.jsonArray.map { it.jsonPrimitive.content } }, b.steps.map { listOfNotNull(it.text, it.state.name.lowercase(), it.detail) }, name) }
            if ("approval" in h) assertEquals(h["approval"]!!.jsonPrimitive.contentOrNull, b.awaitingApproval, name)
            h["artifact"]?.let { l -> assertEquals(l.jsonArray.map { x -> x.jsonArray.map { it.jsonPrimitive.content } }, b.artifact.map { listOf(it.id, it.path) }, name) }
        }
    }
    @Test fun `artifact addresses`() {
        val a = artifactOf("/artifacts/nova/artifacts/menu%20baru/index.html")!!
        assertEquals("artifacts/menu baru/index.html", a.path); assertEquals("nova:menu baru", a.id); assertEquals("menu baru", a.name)
        assertNull(artifactOf("/automations/x")); assertEquals("nova:artifacts/satu.html", ArtifactPage("nova", "artifacts/satu.html").id)
    }
    @Test fun `plain HTTP is rejected except on this machine`() {
        assertNull(safeBaseUrl("http://vps.contoh.test")); assertNull(safeBaseUrl("bukan alamat")); assertNotNull(safeBaseUrl("https://vps.contoh.test/")); assertNotNull(safeBaseUrl("http://127.0.0.1:4180"))
    }
    @Test fun `an approval shows its whole command`() {
        assertEquals("rm x", toolApprovalOf(WireApproval("1", "exec", preview = WirePreview("command", command = "rm x"))).contents)
        val u = toolApprovalOf(WireApproval("1", "edit", reason = "biar rapi", preview = WirePreview("edit", path = "a", hunk = listOf(WireHunk("-", "b"), WireHunk("+", "c")))))
        assertEquals("- b\n+ c\n\nbiar rapi", u.contents); assertEquals(said("Wants to change {path}", "path" to "a"), u.title); assertFalse(toolApprovalOf(WireApproval("1", "x", grantable = false)).canAllowAlways)
    }
    @Test fun `a table with commas and quotes`() = assertEquals(listOf(listOf("item", "total"), listOf("Soto, ayam", "17"), listOf("6\" pipa", "")), parseCsv("item,total\r\n\"Soto, ayam\",17\n\"6\"\" pipa\",\n"))
    @Test fun `ids for new projects`() {
        assertEquals("warung-mbok-sri", Workspace.newId("Warung Mbok Sri!", emptySet())); assertEquals("warung-2", Workspace.newId("Warung", setOf("warung"))); assertEquals("proyek", Workspace.newId("한국어", emptySet())); assertEquals("a-proyek", Workspace.newId("A", emptySet()))
    }
}
