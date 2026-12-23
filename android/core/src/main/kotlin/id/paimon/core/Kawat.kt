package id.paimon.core

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.longOrNull

/** Bentuk data dari Nouride yang dipakai app. Kunci yang tidak dikenal diabaikan, yang hilang diberi nilai aman. */
val json = Json { ignoreUnknownKeys = true; coerceInputValues = true; explicitNulls = false }

@Serializable
data class Baris(val seq: Long, val at: Long = 0, val turnId: String? = null, val agentId: String = "", val gatewayId: String = "", val chatId: String? = null, val kind: String = "", val data: JsonObject = JsonObject(emptyMap()))

@Serializable
data class HalamanBaris(val oldest: Long = 0, val latest: Long = 0, val events: List<Baris> = emptyList(), val next: Long = 0)

@Serializable
data class LangkahKawat(val seq: Long = 0, val at: Long = 0, val kind: String = "", val text: String = "", val callId: String? = null, val name: String? = null, val error: Boolean = false, val outcome: String? = null, val page: String? = null, val approvalId: String? = null)

@Serializable
data class TurnKawat(val id: String, val messageId: String? = null, val status: String = "done", val prompt: String = "", val reply: String = "", val error: String? = null, val system: Boolean = false, val startedAt: Long = 0, val steps: List<LangkahKawat> = emptyList(), val question: TanyaKawat? = null, val attachments: List<LampiranKawat> = emptyList())
@Serializable data class TanyaKawat(val text: String = "", val choices: List<String> = emptyList())
@Serializable data class LampiranKawat(val name: String, val direction: String = "in")

@Serializable data class Riwayat(val turns: List<TurnKawat> = emptyList())
@Serializable data class YangJalan(val turn: TurnKawat? = null)
@Serializable data class Terkirim(val sessionId: String, val chatId: String, val messageId: String = "", val agentId: String = "")
@Serializable data class AlamatArtifact(val src: String)

@Serializable data class AgentKawat(val id: String, val displayName: String = "", val headline: String? = null, val enabled: Boolean = true, val provider: String = "", val model: String = "")
@Serializable data class StatusKawat(val orchestrator: String? = null, val agents: List<AgentKawat> = emptyList())
@Serializable data class SesiKawat(val id: String, val agentId: String, val chatId: String, val gatewayId: String, val updatedAt: Long = 0, val running: Boolean = false, val title: String? = null, val kind: String? = null)
@Serializable data class DaftarSesi(val sessions: List<SesiKawat> = emptyList())
@Serializable data class PilihanArtifact(val path: String, val name: String = "")
@Serializable data class ArtifactSesi(val choices: List<PilihanArtifact> = emptyList())
@Serializable data class HalamanKawat(val path: String, val kind: String = "html")
@Serializable data class TentangArtifact(val title: String? = null, val kind: String = "html", val bytes: Long = 0, val pages: List<HalamanKawat> = emptyList(), val sha256: String = "")
@Serializable data class TeksArtifact(val text: String = "", val sha256: String = "", val masked: Boolean = false)
@Serializable data class PotonganKawat(val sign: String = "", val text: String = "")
@Serializable data class PratinjauKawat(val kind: String = "", val command: String? = null, val path: String? = null, val json: String? = null, val hunk: List<PotonganKawat>? = null)
@Serializable data class IzinKawat(val id: String, val tool: String = "", val reason: String? = null, val grantable: Boolean = true, val preview: PratinjauKawat? = null)
@Serializable data class SatuIzin(val approval: IzinKawat)
@Serializable data class IsiBerkas(val content: String = "")
@Serializable data class KoleksiKawat(val id: String, val name: String = "", val agents: List<String>? = null, val archived: Boolean = false)
@Serializable data class DaftarKoleksi(val collections: List<KoleksiKawat> = emptyList())
@Serializable data class SatuKoleksi(val collection: KoleksiKawat? = null)
@Serializable data class DokumenKawat(val path: String, val size: Long = 0, val status: String = "indexed")
@Serializable data class DaftarDokumen(val documents: List<DokumenKawat> = emptyList())
@Serializable data class AgentBaru(val id: String)
@Serializable data class BerkasTerunggah(val path: String, val name: String = "", val mimeType: String = "")
@Serializable data class DaftarUnggahan(val files: List<BerkasTerunggah> = emptyList())

internal fun JsonObject.kata(k: String): String? = (this[k] as? JsonPrimitive)?.contentOrNull
internal fun JsonObject.angka(k: String): Long? = (this[k] as? JsonPrimitive)?.longOrNull
internal fun JsonElement?.daftarAngka(): List<Long> = (this as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.longOrNull } ?: emptyList()
