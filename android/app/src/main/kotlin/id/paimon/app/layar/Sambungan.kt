package id.paimon.app.layar

import android.webkit.WebView
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import id.paimon.app.BuildConfig
import id.paimon.app.R
import id.paimon.app.rupa.BarisPilih
import id.paimon.app.rupa.Kepala
import id.paimon.app.rupa.LocalWarna
import id.paimon.app.rupa.TombolIkon

@Composable
fun Sambungan(p: Pemandu) {
    val w = LocalWarna.current; val gaya = MaterialTheme.typography; val mesin = remember { WebView.getCurrentWebViewPackage()?.let { "${it.packageName} ${it.versionName}" } ?: "WebView nggak ketemu" }
    Column(Modifier.fillMaxSize()) {
        Kepala("Sambungan", { TombolIkon(R.drawable.ik_kembali, "Kembali") { p.kembali() } })
        Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp), Arrangement.spacedBy(12.dp)) {
            Text("Server tiruan di HP ini", style = gaya.titleLarge)
            Text("Semua obrolan, proyek, dan artifact di sini contoh. Belum ada yang dikirim ke Nouride di VPS atau ke internet, dan isinya mulai lagi tiap app-nya dimatikan.", style = gaya.bodyLarge)
            Text("Sambungan ke VPS dipasang di versi berikutnya, setelah jalurnya siap.", color = w.redup, style = gaya.bodyLarge)
            BarisPilih("Tes kurungan artifact", "Ngecek kalau halaman buatan agent nggak bisa keluar dari tempatnya", ikon = R.drawable.ik_tes) { p.ke(Tujuan("tes")) }
            Text("PAIMON ${BuildConfig.VERSION_NAME}\n$mesin", color = w.redup, style = gaya.bodySmall)
        }
    }
}
