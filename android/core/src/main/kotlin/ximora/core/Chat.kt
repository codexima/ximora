package ximora.core

import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import java.io.IOException

data class Exchange(val id: String, val question: String, val answer: String, val state: TurnState, val steps: List<Step> = emptyList(), val artifact: List<ArtifactPage> = emptyList(), val busy: String? = null, val failureText: String? = null, val approvals: ToolApproval? = null, val choices: List<String> = emptyList(), val attachments: List<String> = emptyList())
/** What the agent wants to run, shown in full before its buttons can be pressed. */
data class ToolApproval(val id: String, val title: Said, val contents: String, val canAllowAlways: Boolean, val decision: Decision? = null)

fun toolApprovalOf(a: WireApproval): ToolApproval {
    val p = a.preview
    val contents = if (p?.kind == "command") p.command else p?.hunk?.joinToString("\n") { "${it.sign} ${it.text}" } ?: p?.path ?: p?.json
    val title = when (p?.kind) { "command" -> said("Wants to run a command"); "new_file" -> said("Wants to create a new file"); "overwrite" -> said("Wants to overwrite a file"); "edit" -> p.path?.let { said("Wants to change {path}", "path" to it) } ?: said("Wants to change a file"); else -> said("Wants to use {tool}", "tool" to a.tool) }
    return ToolApproval(a.id, title, listOfNotNull(contents, a.reason).filter { it.isNotEmpty() }.joinToString("\n\n"), a.grantable)
}

data class ChatState(val exchanges: List<Exchange> = emptyList(), val connected: Boolean = false, val message: String? = null)

/** One open chat: its history plus the live stream, without duplicates. */
class Chat(private val nouride: Nouride, private val agent: String, private val eventStream: EventStream = EventStream(nouride), initialSession: String? = null) {
    private val live = linkedMapOf<String, LiveTurn>()
    private val busy = mutableMapOf<String, String>()
    private val approvals = mutableMapOf<String, ToolApproval>()
    @Volatile private var history = emptyList<WireTurn>()
    private var place: Pair<String, String>? = null
    var session: String? = initialSession; private set
    private val _state = MutableStateFlow(ChatState())
    val state: StateFlow<ChatState> = _state

    suspend fun send(text: String, files: List<Upload> = emptyList()): Sent =
        nouride.send(text, session, agent, if (files.isEmpty()) emptyList() else nouride.upload(files)).also { session = it.sessionId }
    suspend fun stopTurn() { place?.let { (chat, gateway) -> nouride.stopTurn(chat, gateway, agent) } }
    suspend fun respond(id: String, decision: Decision) {
        nouride.answerApproval(id, decision)
        synchronized(approvals) { approvals[id]?.let { approvals[id] = it.copy(decision = decision) } }
        _state.update { l -> l.copy(exchanges = l.exchanges.map { g -> if (g.approvals?.id == id) g.copy(approvals = g.approvals.copy(decision = decision)) else g }) }
    }

    /** History is fetched after the stream opens, so no row falls between the two. */
    suspend fun follow(session: String, chatId: String, gateway: String) {
        this.session = session; place = chatId to gateway
        var failures = 0
        while (true) try {
            // Rows are missed while nobody follows: start clean, and `load` fills them in again.
            live.clear(); busy.clear()
            eventStream.follow(chatId, gateway).collect { k ->
                when (k) {
                    StreamEvent.Connected -> { load(session); failures = 0; _state.update { it.copy(connected = true, message = null) } }
                    StreamEvent.Reload -> { live.clear(); busy.clear(); load(session) }
                    is StreamEvent.Arrived -> onRow(session, k.rows)
                    is StreamEvent.Busy -> busy[k.turnId] = k.text
                    is StreamEvent.Disconnected -> _state.update { it.copy(connected = false, message = k.cause) }
                }
                fetchApprovals()
                render()
            }
        } catch (e: TokenRejected) { throw e } catch (e: IOException) {
            // The stream is open but its history couldn't be fetched: keep what is drawn, then start over.
            _state.update { it.copy(connected = false, message = e.message ?: "The connection dropped.") }
            eventStream.waitBeforeRetry(failures++)
        }
    }

    private suspend fun onRow(session: String, b: EventRow) {
        val id = b.turnId ?: return
        busy.remove(id)
        // Late rows from a finished turn (`usage`, `compact`) don't open a new turn.
        if (id !in live && history.any { it.id == id }) return
        val t = live.getOrPut(id) { LiveTurn(id) }
        if (!t.absorb(b)) return
        // Suggested replies and attachments only exist in history, so a finished turn is read again from there.
        if (b.kind == "turn" && t.state != TurnState.Running) { render(); for (n in 0..1) { delay(150L * n); attempt { history = nouride.history(session) }; if (history.any { it.id == id }) { live.remove(id); break } } }
    }
    /** Also for a chat opened while its approval is already waiting: that request doesn't come through the stream again. */
    private suspend fun fetchApprovals() { for (t in live.values.filter { it.state == TurnState.Running }) t.summary().awaitingApproval?.let { id -> if (synchronized(approvals) { id !in approvals }) attempt { toolApprovalOf(nouride.approvals(id)).let { synchronized(approvals) { approvals[id] = it } } } } }
    /** A failure here can be skipped: what is drawn stays correct, only less complete. */
    private suspend fun attempt(block: suspend () -> Unit) { try { block() } catch (e: TokenRejected) { throw e } catch (_: IOException) {} }

    private suspend fun load(session: String) {
        history = nouride.history(session)
        val t = nouride.liveTurn(session) ?: return
        // A turn that is running, or that finished exactly between those two requests, isn't in history: read it from its start.
        if (t.id in live || history.any { it.id == t.id }) return
        val fresh = LiveTurn(t.id); var since = 0L
        do { val h = nouride.rows("turn" to t.id, "since" to "$since", "limit" to "1000"); h.events.forEach(fresh::absorb); val advanced = h.next > since; since = h.next } while (h.events.size == 1000 && advanced)
        live[t.id] = fresh
    }

    private fun render() {
        val older = history.filter { it.id !in live }.sortedBy { it.startedAt }.map { t -> summarize(t.steps, true).let { Exchange(t.id, if (t.system) "" else t.prompt, t.reply, turnStateOf(t.status), it.steps, it.artifact, failureText = t.error, choices = t.question?.choices.orEmpty(), attachments = t.attachments.filter { f -> f.direction == "in" }.map { f -> f.name }) } }
        val fresh = live.values.filter { !it.isSide }.map { t -> t.summary().let { Exchange(t.id, t.question, t.answer, t.state, it.steps, it.artifact, busy[t.id].takeIf { _ -> t.state == TurnState.Running }, t.failureText, it.awaitingApproval?.let { id -> synchronized(approvals) { approvals[id] } }) } }
        _state.update { it.copy(exchanges = older + fresh) }
    }
}
