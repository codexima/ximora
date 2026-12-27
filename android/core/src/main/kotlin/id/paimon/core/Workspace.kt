package id.paimon.core

import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import java.text.Normalizer

/** One project is one agent, plus one file collection that only that agent reads. */
data class Project(val id: String, val name: String, val caption: String, val model: String)
data class ProjectContents(val instructions: String, val notes: String, val files: List<WireDocument>)
data class ArtifactCard(val page: ArtifactPage, val title: String, val kind: String)
data class WorkspaceState(val ready: Boolean = false, val main: String = "", val projects: List<Project> = emptyList(), val chats: List<WireSession> = emptyList(), val artifact: List<ArtifactCard> = emptyList()) {
    fun chatsIn(project: String?) = chats.filter { it.agentId == (project ?: main) }
    fun projectName(agent: String) = projects.find { it.id == agent }?.name
}

/** The lists outside a chat: past chats, projects and artifacts. */
class Workspace(private val nouride: Nouride) {
    private val _contents = MutableStateFlow(WorkspaceState())
    val contents: StateFlow<WorkspaceState> = _contents
    @Volatile private var agents = emptyList<WireAgent>()

    suspend fun refresh() {
        val s = nouride.status(); agents = s.agents
        val main = (agents.find { it.id == s.orchestrator } ?: agents.firstOrNull())?.id.orEmpty()
        val session = nouride.listSessions().filter { it.kind == null || it.kind == "private" }
        _contents.update { it.copy(ready = true, main = main, projects = agents.filter { a -> a.enabled && a.id != main }.map { a -> Project(a.id, a.displayName.ifEmpty { a.id }, a.headline.orEmpty(), a.model) }, chats = session.sortedByDescending { x -> x.updatedAt }) }
    }
    /** Nouride searches titles and first questions. */
    suspend fun search(text: String) = nouride.listSessions(text.trim()).filter { it.kind == null || it.kind == "private" }
    suspend fun discard(session: String) { nouride.deleteSession(session); _contents.update { it.copy(chats = it.chats.filter { x -> x.id != session }) } }

    /** Its list is served through a chat, so one chat per agent is enough. */
    suspend fun loadArtifacts(project: String? = null) = coroutineScope {
        val workspace = _contents.value
        val results = (if (project != null) listOf(project) else agents.filter { it.enabled }.map { it.id }).map { agent ->
            async { workspace.chats.find { it.agentId == agent }?.let { s -> agent to nouride.sessionArtifacts(s.id).map { ArtifactPage(agent, it.path) }.distinctBy { it.id }.map { h -> async { artifactCard(h) } }.awaitAll() } }
        }.awaitAll().filterNotNull()
        _contents.update { it.copy(artifact = it.artifact.filter { a -> results.none { h -> h.first == a.page.agent } } + results.flatMap { h -> h.second }) }
    }
    private suspend fun artifactCard(h: ArtifactPage): ArtifactCard {
        val t = try { nouride.artifactInfo(h) } catch (_: NourideRejected) { ArtifactInfo() }
        val kind = KIND_NAMES[t.kind] ?: t.kind
        return ArtifactCard(t.pages.firstOrNull()?.let { h.copy(path = it.path) } ?: h, t.title ?: prettify(h.name), if (t.pages.size > 1) "$kind, ${t.pages.size} halaman" else kind)
    }

    /** What a project's tile is drawn from. Outside every project it is PAIMON's own tile. */
    fun tileSeed(agent: String) = agent.takeIf { contents.value.projectName(it) != null } ?: "paimon"

    suspend fun openProject(id: String): ProjectContents = coroutineScope {
        val instructions = async { nouride.files(id, "SOUL.md") }; val notes = async { nouride.files(id, "MEMORY.md") }
        val files = async { knowledge(id)?.let { nouride.listDocuments(it) }.orEmpty() }
        ProjectContents(instructions.await(), notes.await(), files.await())
    }
    suspend fun saveInstructions(id: String, fresh: String, expected: String) = nouride.saveFile(id, "SOUL.md", fresh, expected)
    suspend fun createProject(name: String, caption: String, instructions: String, allowCommands: Boolean): String {
        val main = agents.find { it.id == _contents.value.main }
        val id = nouride.createAgent(newId(name, agents.map { it.id }.toSet()), name.trim(), caption.trim(), instructions.trim(), main?.model.orEmpty(), main?.provider?.ifEmpty { null }, allowCommands)
        refresh()
        return id
    }
    suspend fun addFiles(id: String, files: List<Upload>): List<WireDocument> {
        val p = _contents.value.projects.find { it.id == id }
        // The name could clash with another collection, so the agent's id is added.
        val k = knowledge(id) ?: nouride.createCollection("${p?.name ?: id} ($id)", p?.caption.orEmpty(), id)?.id ?: throw NourideRejected(0, "Tempat file proyeknya belum bisa dibuat.")
        nouride.addDocuments(k, files)
        return nouride.listDocuments(k)
    }
    suspend fun deleteFile(id: String, path: String): List<WireDocument> { val k = knowledge(id) ?: return emptyList(); nouride.deleteDocument(k, path); return nouride.listDocuments(k) }
    private suspend fun knowledge(id: String) = nouride.knowledge().find { !it.archived && it.agents == listOf(id) }?.id

    companion object {
        private val KIND_NAMES = mapOf("html" to "Halaman", "markdown" to "Tulisan", "table" to "Tabel", "pdf" to "PDF", "picture" to "Gambar", "video" to "Video", "audio" to "Suara")
        fun prettify(name: String) = name.replace(Regex("[-_]"), " ").replaceFirstChar { it.uppercase() }
        /** Lowercase letters, digits and hyphens, without clashing with an existing one. */
        fun newId(name: String, taken: Set<String>): String {
            val plain = Normalizer.normalize(name.lowercase(), Normalizer.Form.NFKD).replace(Regex("[^a-z0-9]+"), "-").replace(Regex("^[^a-z]+|-+$"), "").take(26).trimEnd('-')
            val baseline = when { plain.isEmpty() -> "proyek"; plain.length < 2 -> "$plain-proyek"; else -> plain }
            return generateSequence(1) { it + 1 }.map { if (it == 1) baseline else "$baseline-$it" }.first { it !in taken }
        }
    }
}

/** Parses CSV, with quotes and commas inside cells. */
fun parseCsv(text: String): List<List<String>> {
    val results = mutableListOf<List<String>>(); var rows = mutableListOf<String>(); val cells = StringBuilder(); var quoted = false; var i = 0
    while (i < text.length) {
        val c = text[i]
        when {
            quoted && c == '"' && text.getOrNull(i + 1) == '"' -> { cells.append('"'); i++ }
            c == '"' -> quoted = !quoted
            !quoted && c == ',' -> { rows += cells.toString(); cells.clear() }
            !quoted && c == '\n' -> { rows += cells.toString().trimEnd('\r'); cells.clear(); results += rows; rows = mutableListOf() }
            else -> cells.append(c)
        }
        i++
    }
    if (cells.isNotEmpty() || rows.isNotEmpty()) { rows += cells.toString(); results += rows }
    return results
}
