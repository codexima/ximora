package id.paimon.app.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.paimon.app.ChatPlace
import id.paimon.app.R
import id.paimon.app.ui.AppButton
import id.paimon.app.ui.AppIconButton
import id.paimon.app.ui.LocalPaimonColors
import id.paimon.app.ui.Pakis
import id.paimon.app.ui.PakisState
import id.paimon.app.ui.TilePattern
import id.paimon.app.ui.TopBar
import id.paimon.core.Chat
import id.paimon.core.Upload

/** Starts a new chat, inside a project or not. */
suspend fun startChat(p: Navigator, project: String?, text: String, files: List<Upload>) {
    val app = p.app
    if (!app.workspace.contents.value.ready) app.workspace.refresh()
    val t = ChatPlace.from(Chat(app.nouride, project ?: app.workspace.contents.value.main).send(text, files))
    p.swap(Destination.chat(t)); app.workspace.refresh()
}

private val SUGGESTIONS = listOf("Bikin kalkulator patungan makan", "Hapus log bulan lalu", "Bantu aku pilih satu")

@Composable
fun HomeScreen(p: Navigator, initialProject: String?) {
    val contents by p.app.workspace.contents.collectAsStateWithLifecycle(); var project by rememberSaveable { mutableStateOf(initialProject) }; val w = LocalPaimonColors.current
    Column(Modifier.fillMaxSize()) {
        TopBar("", { AppIconButton(R.drawable.ic_back, "Kembali") { p.goBack() } })
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp), Arrangement.spacedBy(12.dp)) {
            TilePattern(project ?: "paimon", Modifier.fillMaxWidth().height(112.dp).clip(RoundedCornerShape(24.dp)), 56.dp)
            Spacer(Modifier.height(4.dp))
            Pakis(PakisState.Hello, 88.dp)
            Text("Bismillah, mulai dari mana?", Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineMedium)
            MessageInput(p, "Tulis apa aja", project = contents.projects.find { it.id == project }, projectChoices = contents.projects, onPickProject = { project = it }) { text, files -> startChat(p, project, text, files) }
            if (initialProject == null) {
                SUGGESTIONS.forEach { c -> AppButton(c) { p.attempt { startChat(p, project, c, emptyList()) } } }
                Text("Yang menjawab masih server tiruan di dalam HP ini, belum Nouride.", Modifier.padding(vertical = 8.dp), color = w.muted, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}
