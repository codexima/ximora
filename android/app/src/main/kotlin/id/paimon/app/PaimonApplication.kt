package id.paimon.app

import android.app.Application
import android.os.Build
import id.paimon.core.Nouride
import id.paimon.core.Chat
import id.paimon.core.Workspace
import id.paimon.core.WireSession
import id.paimon.core.Sent
import id.paimon.core.FakeServer
import id.paimon.core.safeBaseUrl
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import kotlin.concurrent.thread

/** Where one chat lives in Nouride. */
data class ChatPlace(val session: String, val agent: String, val chat: String, val gateway: String) {
    companion object {
        fun from(s: WireSession) = ChatPlace(s.id, s.agentId, s.chatId, s.gatewayId)
        /** A session id is `agent:gateway:chat`; the gateway may contain colons. */
        fun from(t: Sent) = ChatPlace(t.sessionId, t.agentId, t.chatId, t.sessionId.removePrefix("${t.agentId}:").removeSuffix(":${t.chatId}"))
    }
}

/** Lives as long as the app process. For now it holds the fake server inside the phone, not Nouride on the VPS. */
class PaimonApplication : Application() {
    val fakeServer by lazy { FakeServer(withSamples = true) }
    val nouride by lazy { Nouride(safeBaseUrl(fakeServer.baseUrl)!!) { fakeServer.token } }
    val workspace by lazy { Workspace(nouride) }
    private val openChats = ConcurrentHashMap<String, Chat>()
    fun chatFor(t: ChatPlace): Chat = openChats.getOrPut(t.session) { Chat(nouride, t.agent, initialSession = t.session) }

    /** Its socket is opened on another thread, because Android forbids that on the main one. */
    override fun onCreate() { super.onCreate(); recordCrashes(); thread { workspace }.join() }

    /** There is no crash reporter: the cause is only kept on the phone, and shown the next time the app opens. */
    val crashReport by lazy { File(filesDir, "crash.txt") }
    private fun recordCrashes() {
        val previousHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { t, e ->
            runCatching { crashReport.writeText("PAIMON ${BuildConfig.VERSION_NAME}, Android ${Build.VERSION.RELEASE}, ${Build.MANUFACTURER} ${Build.MODEL}\n\n${e.stackTraceToString()}") }
            previousHandler?.uncaughtException(t, e)
        }
    }
}
