package ximora.app.screens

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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ximora.app.BuildConfig
import ximora.app.R
import ximora.app.ui.PickRow
import ximora.app.ui.TopBar
import ximora.app.ui.LocalAppColors
import ximora.app.ui.AppIconButton

@Composable
fun ConnectionScreen(p: Navigator) {
    val w = LocalAppColors.current; val type = MaterialTheme.typography; val engine = remember { WebView.getCurrentWebViewPackage()?.let { "${it.packageName} ${it.versionName}" } ?: "WebView nggak ketemu" }
    Column(Modifier.fillMaxSize()) {
        TopBar("Sambungan", { AppIconButton(R.drawable.ic_back, "Kembali") { p.goBack() } })
        Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp), Arrangement.spacedBy(12.dp)) {
            Text("Server tiruan di HP ini", style = type.titleLarge)
            Text("Semua obrolan, proyek, dan artifact di sini contoh. Belum ada yang dikirim ke Nouride di VPS atau ke internet, dan isinya mulai lagi tiap app-nya dimatikan.", style = type.bodyLarge)
            Text("Sambungan ke VPS dipasang di versi berikutnya, setelah jalurnya siap.", color = w.muted, style = type.bodyLarge)
            PickRow("Tes kurungan artifact", "Ngecek kalau halaman buatan agent nggak bisa keluar dari tempatnya", icon = R.drawable.ic_test) { p.goTo(Destination("sandbox-test")) }
            Text("${p.app.appName.collectAsStateWithLifecycle().value} ${BuildConfig.VERSION_NAME}\n$engine", color = w.muted, style = type.bodySmall)
        }
    }
}
