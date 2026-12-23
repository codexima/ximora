package id.paimon.core

import java.net.URLDecoder

/** From Nouride events to the chat that gets drawn. The rules match `reduce.ts` on the web, and so do the tests. */
enum class TurnState { Running, Done, Failed, Stopped }

data class Step(val id: Long, val text: String, val state: TurnState, val detail: String? = null)
data class ArtifactPage(val agent: String, val path: String) {
    /** One artifact is one folder: `artifacts/<name>/…`, or else the file itself. */
    val id: String get() = path.split("/").let { "$agent:" + if (it[0] == "artifacts" && it.size > 2) it[1] else path }
    val name: String get() = path.split("/").let { if (it[0] == "artifacts" && it.size > 2) it[1] else it.last() }
}
data class Summary(val steps: List<Step>, val artifact: List<ArtifactPage>, val awaitingApproval: String?)

fun artifactOf(page: String?): ArtifactPage? {
    val m = Regex("^/artifacts/([^/?#]+)/([^?#]+)$").find(page ?: return null) ?: return null
    fun decode(s: String) = URLDecoder.decode(s.replace("+", "%2B"), "UTF-8")
    return runCatching { ArtifactPage(decode(m.groupValues[1]), m.groupValues[2].split("/").joinToString("/") { decode(it) }) }.getOrNull()
}

fun summarize(entries: List<WireStep>, finished: Boolean): Summary {
    val results = mutableListOf<Step>()
    val openItems = mutableMapOf<String, Int>()
    val pages = linkedMapOf<String, ArtifactPage>()
    var waitBeforeRetry: String? = null
    for (s in entries) when (s.kind) {
        "tool" -> { results += Step(s.seq, s.text, TurnState.Running); s.callId?.let { openItems[it] = results.lastIndex } }
        "tool_done" -> {
            // `exit` is a command that ran and answered no, not a failure of the tool.
            val failures = s.outcome?.let { it != "ok" && it != "exit" } ?: s.error
            val last = if (failures) TurnState.Failed else TurnState.Done
            val i = s.callId?.let(openItems::remove)
            if (i != null) results[i] = results[i].copy(state = last, detail = s.text) else results += Step(s.seq, s.text, last)
            artifactOf(s.page)?.let { pages.putIfAbsent(it.id, it) }
            waitBeforeRetry = null
        }
        "waiting" -> { waitBeforeRetry = s.approvalId; results += Step(s.seq, s.text, TurnState.Done) }
        "note", "retry", "compact", "reasoning" -> results += Step(s.seq, s.text.lineSequence().firstOrNull().orEmpty().take(160), TurnState.Done)
    }
    if (finished) for (i in openItems.values) results[i] = results[i].copy(state = TurnState.Failed)
    return Summary(results, pages.values.toList(), waitBeforeRetry)
}

fun turnStateOf(status: String?): TurnState = when (status) { "running" -> TurnState.Running; "failed" -> TurnState.Failed; "cancelled", "interrupted" -> TurnState.Stopped; else -> TurnState.Done }

private val STEP_KINDS = setOf("reasoning", "tool", "tool_done", "note", "waiting", "steer", "steer_reply", "retry", "compact")

/** A turn that is running. The same row may arrive twice (replay, reconnect). */
class LiveTurn(val id: String) {
    private val rows = sortedMapOf<Long, WireStep>()
    private var seq = 0L
    var answer = ""; private set
    var question = ""; private set
    var messageId: String? = null; private set
    var failureText: String? = null; private set
    var state = TurnState.Running; private set
    /** Delegated work in the same chat (`via` at its start): not part of the conversation. */
    var isSide = false; private set

    fun absorb(b: EventRow): Boolean {
        if (b.seq <= seq) return false
        seq = b.seq
        val d = b.data
        when {
            b.kind == "turn" && d.str("phase") == "start" -> { question = d.str("prompt").orEmpty(); messageId = d.str("messageId"); isSide = d.str("via") != null }
            b.kind == "turn" -> {
                state = if (d.str("phase") == "note") TurnState.Done else turnStateOf(d.str("status"))
                failureText = d.str("error")
                if (question.isEmpty()) question = d.str("prompt").orEmpty()
                // The reply in the last row is cut at 4,000 characters: use it only when it is complete.
                val fullReply = d.str("reply").orEmpty()
                val replyLength = d.num("replyChars")
                if (fullReply.isNotEmpty() && (replyLength == null || replyLength == fullReply.length.toLong())) answer = fullReply
            }
            // Joined at position `from`: Nouride may replace the tail.
            b.kind == "reply" -> answer = answer.take((d.num("from") ?: 0).toInt()) + d.str("text").orEmpty()
            b.kind == "unstep" -> d["steps"].numberList().forEach(rows::remove)
            b.kind in STEP_KINDS -> d.num("step")?.let { rows[it] = json.decodeFromJsonElement(WireStep.serializer(), d).copy(seq = it, at = b.at, kind = b.kind) }
        }
        return true
    }
    fun summary() = summarize(rows.values.toList(), state != TurnState.Running)
}
