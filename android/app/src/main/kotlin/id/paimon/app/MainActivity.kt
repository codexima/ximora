package id.paimon.app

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
import id.paimon.app.ui.Tombol

class MainActivity : ComponentActivity() {
    override fun onCreate(b: Bundle?) {
        super.onCreate(b); enableEdgeToEdge()
        val pusat = application as PaimonApplication
        setContent { PaimonTheme {
            var catatan by remember { mutableStateOf(pusat.catatanMati.takeIf { it.exists() }?.readText()) }
            catatan?.let { SebabMati(it) { pusat.catatanMati.delete(); catatan = null } } ?: AppShell(pusat)
        } }
    }
}

@Composable
private fun SebabMati(isi: String, lanjut: () -> Unit) {
    val c = LocalContext.current; val w = LocalPaimonColors.current
    Column(Modifier.fillMaxSize().background(w.latar).safeDrawingPadding().padding(24.dp), Arrangement.spacedBy(14.dp)) {
        Text("Tadi app-nya mati sendiri", style = MaterialTheme.typography.headlineMedium)
        Text("Catatan di bawah cuma ada di HP ini. Bagikan kalau mau dibetulkan.", color = w.redup)
        Tombol("Bagikan catatannya", utama = true) { c.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, isi), null)) }
        Tombol("Lanjut buka app", klik = lanjut)
        SelectionContainer(Modifier.weight(1f).verticalScroll(rememberScrollState())) { Text(isi, color = w.redup, style = MaterialTheme.typography.bodySmall) }
    }
}
