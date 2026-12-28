package ximora.app

import android.app.Application
import android.os.Build
import kotlinx.coroutines.flow.MutableStateFlow
import ximora.core.Nouride
import ximora.core.Chat
import ximora.core.Workspace
import ximora.core.WireSession
import ximora.core.Sent
import ximora.core.FakeServer
import ximora.core.safeBaseUrl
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
class XimoraApplication : Application() {
    val fakeServer by lazy { FakeServer(withSamples = true) }
    val nouride by lazy { Nouride(safeBaseUrl(fakeServer.baseUrl)!!) { fakeServer.token } }
    val workspace by lazy { Workspace(nouride) }
    /** The name inside the app. It starts as the one the app was built with, and follows the web client's brand.json once the server has answered. */
    val appName by lazy { MutableStateFlow(names.getString("name", null) ?: getString(R.string.app_name)) }
    private val names by lazy { getSharedPreferences("brand", MODE_PRIVATE) }
    private fun followServerName() { val name = runCatching { nouride.brandName() }.getOrNull() ?: return; if (name != appName.value) { names.edit().putString("name", name).apply(); appName.value = name } }

    private val openChats = ConcurrentHashMap<String, Chat>()
    fun chatFor(t: ChatPlace): Chat = openChats.getOrPut(t.session) { Chat(nouride, t.agent, initialSession = t.session) }

    /** Its socket is opened on another thread, because Android forbids that on the main one. */
    override fun onCreate() { super.onCreate(); AppWords.load(this); recordCrashes(); thread { workspace }.join(); thread { followServerName() } }

    /** There is no crash reporter: the cause is only kept on the phone, and shown the next time the app opens. */
    val crashReport by lazy { File(filesDir, "crash.txt") }
    private fun recordCrashes() {
        val previousHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { t, e ->
            runCatching { crashReport.writeText("${appName.value} ${BuildConfig.VERSION_NAME}, Android ${Build.VERSION.RELEASE}, ${Build.MANUFACTURER} ${Build.MODEL}\n\n${e.stackTraceToString()}") }
            previousHandler?.uncaughtException(t, e)
        }
    }
}
