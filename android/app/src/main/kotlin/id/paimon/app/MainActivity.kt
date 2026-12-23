package id.paimon.app

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import id.paimon.app.screens.AppShell
import id.paimon.app.ui.LocalPaimonColors
import id.paimon.app.ui.PaimonTheme
import id.paimon.app.ui.AppButton

class MainActivity : ComponentActivity() {
    override fun attachBaseContext(base: Context) { super.attachBaseContext(base); ThemeChoice.read(base).overrideConfiguration()?.let(::applyOverrideConfiguration) }
    override fun onCreate(b: Bundle?) {
        super.onCreate(b); enableEdgeToEdge()
        val app = application as PaimonApplication
        setContent { PaimonTheme {
            var notes by remember { mutableStateOf(app.crashReport.takeIf { it.exists() }?.readText()) }
            notes?.let { CrashScreen(it) { app.crashReport.delete(); notes = null } } ?: AppShell(app)
        } }
    }
}

@Composable
private fun CrashScreen(contents: String, onContinue: () -> Unit) {
    val c = LocalContext.current; val w = LocalPaimonColors.current
    Column(Modifier.fillMaxSize().background(w.backdrop).safeDrawingPadding().padding(24.dp), Arrangement.spacedBy(14.dp)) {
        Text("Tadi app-nya mati sendiri", style = MaterialTheme.typography.headlineMedium)
        Text("Catatan di bawah cuma ada di HP ini. Bagikan kalau mau dibetulkan.", color = w.muted)
        AppButton("Bagikan catatannya", main = true) { c.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, contents), null)) }
        AppButton("Lanjut buka app", onTap = onContinue)
        SelectionContainer(Modifier.weight(1f).verticalScroll(rememberScrollState())) { Text(contents, color = w.muted, style = MaterialTheme.typography.bodySmall) }
    }
}
