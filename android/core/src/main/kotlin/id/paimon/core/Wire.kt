package id.paimon.core

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.longOrNull

/** The Nouride data shapes that the app uses. Unknown keys are ignored, and missing ones get a safe value. */
val json = Json { ignoreUnknownKeys = true; coerceInputValues = true; explicitNulls = false }

@Serializable
data class EventRow(val seq: Long, val at: Long = 0, val turnId: String? = null, val agentId: String = "", val gatewayId: String = "", val chatId: String? = null, val kind: String = "", val data: JsonObject = JsonObject(emptyMap()))

@Serializable
data class EventPage(val oldest: Long = 0, val latest: Long = 0, val events: List<EventRow> = emptyList(), val next: Long = 0)

@Serializable
data class WireStep(val seq: Long = 0, val at: Long = 0, val kind: String = "", val text: String = "", val callId: String? = null, val name: String? = null, val error: Boolean = false, val outcome: String? = null, val page: String? = null, val approvalId: String? = null)

@Serializable
data class WireTurn(val id: String, val messageId: String? = null, val status: String = "done", val prompt: String = "", val reply: String = "", val error: String? = null, val system: Boolean = false, val startedAt: Long = 0, val steps: List<WireStep> = emptyList(), val question: WireQuestion? = null, val attachments: List<WireAttachment> = emptyList())
@Serializable data class WireQuestion(val text: String = "", val choices: List<String> = emptyList())
@Serializable data class WireAttachment(val name: String, val direction: String = "in")

@Serializable data class History(val turns: List<WireTurn> = emptyList())
@Serializable data class LiveTurnReply(val turn: WireTurn? = null)
@Serializable data class Sent(val sessionId: String, val chatId: String, val messageId: String = "", val agentId: String = "")
@Serializable data class ArtifactUrl(val src: String)

@Serializable data class WireAgent(val id: String, val displayName: String = "", val headline: String? = null, val enabled: Boolean = true, val provider: String = "", val model: String = "")
@Serializable data class WireStatus(val orchestrator: String? = null, val agents: List<WireAgent> = emptyList())
@Serializable data class WireSession(val id: String, val agentId: String, val chatId: String, val gatewayId: String, val updatedAt: Long = 0, val running: Boolean = false, val title: String? = null, val kind: String? = null)
@Serializable data class SessionList(val sessions: List<WireSession> = emptyList())
@Serializable data class ArtifactChoice(val path: String, val name: String = "")
@Serializable data class SessionArtifacts(val choices: List<ArtifactChoice> = emptyList())
@Serializable data class WirePage(val path: String, val kind: String = "html")
@Serializable data class ArtifactInfo(val title: String? = null, val kind: String = "html", val bytes: Long = 0, val pages: List<WirePage> = emptyList(), val sha256: String = "")
@Serializable data class ArtifactText(val text: String = "", val sha256: String = "", val masked: Boolean = false)
@Serializable data class WireHunk(val sign: String = "", val text: String = "")
@Serializable data class WirePreview(val kind: String = "", val command: String? = null, val path: String? = null, val json: String? = null, val hunk: List<WireHunk>? = null)
@Serializable data class WireApproval(val id: String, val tool: String = "", val reason: String? = null, val grantable: Boolean = true, val preview: WirePreview? = null)
@Serializable data class SingleApproval(val approval: WireApproval)
@Serializable data class FileContent(val content: String = "")
@Serializable data class WireCollection(val id: String, val name: String = "", val agents: List<String>? = null, val archived: Boolean = false)
@Serializable data class CollectionList(val collections: List<WireCollection> = emptyList())
@Serializable data class SingleCollection(val collection: WireCollection? = null)
@Serializable data class WireDocument(val path: String, val size: Long = 0, val status: String = "indexed")
@Serializable data class DocumentList(val documents: List<WireDocument> = emptyList())
@Serializable data class CreatedAgent(val id: String)
@Serializable data class UploadedFile(val path: String, val name: String = "", val mimeType: String = "")
@Serializable data class UploadList(val files: List<UploadedFile> = emptyList())

internal fun JsonObject.str(k: String): String? = (this[k] as? JsonPrimitive)?.contentOrNull
internal fun JsonObject.num(k: String): Long? = (this[k] as? JsonPrimitive)?.longOrNull
internal fun JsonElement?.numberList(): List<Long> = (this as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.longOrNull } ?: emptyList()
