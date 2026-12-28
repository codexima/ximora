package ximora.core

import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update

/** One project is one agent, plus one file collection that only that agent reads. */
data class Project(val id: String, val name: String, val caption: String, val model: String)
data class ProjectContents(val instructions: String, val notes: String, val files: List<WireDocument>)
data class ArtifactCard(val page: ArtifactPage, val title: String, /** `html`, `markdown`, `table` and so on, as Nouride names it. */ val kind: String, val pages: Int = 1)
data class WorkspaceState(val ready: Boolean = false, val main: String = "", val projects: List<Project> = emptyList(), val chats: List<WireSession> = emptyList(), val artifact: List<ArtifactCard> = emptyList(), /** How each agent opens a new chat, in its own words; "" when it has none, missing until it is read. */ val greetings: Map<String, String> = emptyMap()) {
    fun chatsIn(project: String?) = chats.filter { it.agentId == (project ?: main) }
    fun projectName(agent: String) = projects.find { it.id == agent }?.name
}

/** The lists outside a chat: past chats, projects and artifacts. */
class Workspace(private val nouride: Nouride) {
    private val _contents = MutableStateFlow(WorkspaceState())
    val contents: StateFlow<WorkspaceState> = _contents
    @Volatile private var agents = emptyList<WireAgent>()
    @Volatile private var listed = emptyList<String>()
    /** One chat of each shown agent, whichever app it is in: only a way to ask for that agent's artifacts. */
    private val doors = java.util.concurrent.ConcurrentHashMap<String, String>()

    /** Every agent that is not the main one, not a project made here and not listed in brand.json stays in Nouride's own dashboard. */
    suspend fun refresh() = coroutineScope {
        val settings = async { nouride.brand() }; val s = nouride.status(); agents = s.agents; settings.await()?.let { listed = it.agents }
        val main = (agents.find { it.id == s.orchestrator } ?: agents.firstOrNull())?.id.orEmpty()
        val session = sessions(main)
        _contents.update { it.copy(ready = true, main = main, projects = agents.filter { a -> a.enabled && a.id != main && Shown.agent(a.id, main, listed) }.map { a -> Project(a.id, a.displayName.ifEmpty { a.id }, a.headline.orEmpty(), a.model) }, chats = session.sortedByDescending { x -> x.updatedAt }) }
    }
    /** Asked per agent, so a busy hidden agent can't push the shown chats off the page that Nouride answers with. */
    private suspend fun sessions(main: String, search: String? = null) = coroutineScope {
        val all = agents.filter { it.enabled && Shown.agent(it.id, main, listed) }.map { a -> async { nouride.listSessions(a.id, search) } }.awaitAll().flatten().filter { it.kind == null || it.kind == "private" }
        all.forEach { doors.putIfAbsent(it.agentId, it.id) }
        all.filterNot { Shown.isChatApp(it.gatewayId) }
    }
    /** Nouride searches titles and first questions. */
    suspend fun search(text: String) = sessions(_contents.value.main, text.trim()).sortedByDescending { it.updatedAt }
    suspend fun discard(session: String) { nouride.deleteSession(session); _contents.update { it.copy(chats = it.chats.filter { x -> x.id != session }) } }

    /** Its list is served through a chat, so one chat per agent is enough. */
    suspend fun loadArtifacts(project: String? = null) = coroutineScope {
        val workspace = _contents.value
        val results = (if (project != null) listOf(project) else listOf(workspace.main) + workspace.projects.map { it.id }).map { agent ->
            async { (workspace.chats.find { it.agentId == agent }?.id ?: doors[agent])?.let { door -> agent to nouride.sessionArtifacts(door).map { ArtifactPage(agent, it.path) }.distinctBy { it.id }.map { h -> async { artifactCard(h) } }.awaitAll() } }
        }.awaitAll().filterNotNull()
        _contents.update { it.copy(artifact = it.artifact.filter { a -> results.none { h -> h.first == a.page.agent } } + results.flatMap { h -> h.second }) }
    }
    private suspend fun artifactCard(h: ArtifactPage): ArtifactCard {
        val t = try { nouride.artifactInfo(h) } catch (_: NourideRejected) { ArtifactInfo() }
        return ArtifactCard(t.pages.firstOrNull()?.let { h.copy(path = it.path) } ?: h, t.title ?: prettify(h.name), t.kind, t.pages.size)
    }

    /** What a project's tile is drawn from. Outside every project it is the app's own tile. */
    fun tileSeed(agent: String) = agent.takeIf { contents.value.projectName(it) != null } ?: "main"

    /** Read again on every visit, because the owner or the agent may have changed it. Without an answer, what was known stays. */
    suspend fun greet(project: String?) {
        val agent = project ?: _contents.value.main.ifEmpty { return }
        val g = try { greetingIn(nouride.files(agent, "IDENTITY.md")) } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (_: Exception) { _contents.value.greetings[agent].orEmpty() }
        _contents.update { it.copy(greetings = it.greetings + (agent to g)) }
    }
    suspend fun openProject(id: String): ProjectContents = coroutineScope {
        val instructions = async { nouride.files(id, "SOUL.md") }; val notes = async { nouride.files(id, "MEMORY.md") }
        val files = async { knowledge(id)?.let { nouride.listDocuments(it) }.orEmpty() }
        ProjectContents(instructions.await(), notes.await(), files.await())
    }
    suspend fun saveInstructions(id: String, fresh: String, expected: String) = nouride.saveFile(id, "SOUL.md", fresh, expected)
    suspend fun createProject(name: String, caption: String, instructions: String, allowCommands: Boolean): String {
        val main = agents.find { it.id == _contents.value.main }
        val id = nouride.createAgent(Shown.newProjectId(name, agents.map { it.id }.toSet()), name.trim(), caption.trim(), instructions.trim(), main?.model.orEmpty(), main?.provider?.ifEmpty { null }, allowCommands)
        refresh()
        return id
    }
    suspend fun addFiles(id: String, files: List<Upload>): List<WireDocument> {
        val p = _contents.value.projects.find { it.id == id }
        // The name could clash with another collection, so the agent's id is added.
        val k = knowledge(id) ?: nouride.createCollection("${p?.name ?: id} ($id)", p?.caption.orEmpty(), id)?.id ?: throw NourideRejected(0, said("The place for the project's files couldn't be made."))
        nouride.addDocuments(k, files)
        return nouride.listDocuments(k)
    }
    suspend fun deleteFile(id: String, path: String): List<WireDocument> { val k = knowledge(id) ?: return emptyList(); nouride.deleteDocument(k, path); return nouride.listDocuments(k) }
    private suspend fun knowledge(id: String) = nouride.knowledge().find { !it.archived && it.agents == listOf(id) }?.id

    companion object {
        /** The `Greeting:` line of an agent's IDENTITY.md, beside the `Name:` and `Headline:` that Nouride keeps there. Shown as plain text, and cut when it is no longer a greeting. */
        fun greetingIn(identity: String) = identity.lineSequence().map { it.replace(Regex("^\\s*[-*+]\\s+"), "").replace(Regex("\\*\\*|__"), "").trim() }
            .firstOrNull { it.startsWith("greeting", ignoreCase = true) && it.drop(8).trimStart().startsWith(":") }?.substringAfter(":")?.trim().orEmpty().let { if (it.length > 120) it.take(119).trimEnd() + "…" else it }
        fun prettify(name: String) = name.replace(Regex("[-_]"), " ").replaceFirstChar { it.uppercase() }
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
