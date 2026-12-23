package id.paimon.app

import android.app.Application
import android.os.Build
import id.paimon.core.Nouride
import id.paimon.core.Obrolan
import id.paimon.core.Rumah
import id.paimon.core.SesiKawat
import id.paimon.core.Terkirim
import id.paimon.core.Tiruan
import id.paimon.core.alamatAman
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import kotlin.concurrent.thread

/** Tempat satu obrolan di Nouride. */
data class Tempat(val sesi: String, val agent: String, val chat: String, val gateway: String) {
    companion object {
        fun dari(s: SesiKawat) = Tempat(s.id, s.agentId, s.chatId, s.gatewayId)
        /** Id sesinya `agent:gateway:chat`; gateway-nya boleh berisi titik dua. */
        fun dari(t: Terkirim) = Tempat(t.sessionId, t.agentId, t.chatId, t.sessionId.removePrefix("${t.agentId}:").removeSuffix(":${t.chatId}"))
    }
}

/** Yang hidup selama proses app hidup. Sekarang isinya masih server tiruan di dalam HP, belum Nouride di VPS. */
class Pusat : Application() {
    val tiruan by lazy { Tiruan(contoh = true) }
    val nouride by lazy { Nouride(alamatAman(tiruan.alamat)!!) { tiruan.token } }
    val rumah by lazy { Rumah(nouride) }
    private val terbuka = ConcurrentHashMap<String, Obrolan>()
    fun obrolan(t: Tempat): Obrolan = terbuka.getOrPut(t.sesi) { Obrolan(nouride, t.agent, sesiAwal = t.sesi) }

    /** Soketnya disiapkan di jalur lain, karena Android melarangnya di jalur utama. */
    override fun onCreate() { super.onCreate(); catatKalauMati(); thread { rumah }.join() }

    /** Tidak ada pelapor crash: sebabnya cuma disimpan di HP, dan ditunjukkan waktu dibuka lagi. */
    val catatanMati by lazy { File(filesDir, "berhenti.txt") }
    private fun catatKalauMati() {
        val bawaan = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { t, e ->
            runCatching { catatanMati.writeText("PAIMON ${BuildConfig.VERSION_NAME}, Android ${Build.VERSION.RELEASE}, ${Build.MANUFACTURER} ${Build.MODEL}\n\n${e.stackTraceToString()}") }
            bawaan?.uncaughtException(t, e)
        }
    }
}
