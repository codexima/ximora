package ximora.app.screens

import ximora.core.word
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ximora.app.tr
import ximora.app.ChatPlace
import ximora.app.R
import ximora.app.ui.AppButton
import ximora.app.ui.AppIconButton
import ximora.app.ui.LocalAppColors
import ximora.app.ui.Mascot
import ximora.app.ui.MascotState
import ximora.app.ui.TilePattern
import ximora.app.ui.TopBar
import ximora.core.Chat
import ximora.core.Upload

/** Starts a new chat, inside a project or not. */
suspend fun startChat(p: Navigator, project: String?, text: String, files: List<Upload>) {
    val app = p.app
    if (!app.workspace.contents.value.ready) app.workspace.refresh()
    val t = ChatPlace.from(Chat(app.nouride, project ?: app.workspace.contents.value.main).send(text, files))
    p.swap(Destination.chat(t)); app.workspace.refresh()
}

private val SUGGESTIONS = listOf(word("Make a calculator for splitting a bill"), word("Delete last month's log"), word("Help me pick one"))

@Composable
fun HomeScreen(p: Navigator, initialProject: String?) {
    val contents by p.app.workspace.contents.collectAsStateWithLifecycle(); var project by rememberSaveable { mutableStateOf(initialProject) }; val w = LocalAppColors.current
    // What an agent says is its own to decide. The app only has a neutral line, for an agent without a greeting.
    val agent = project ?: contents.main; val greeting = contents.greetings[agent]; LaunchedEffect(agent) { p.app.workspace.greet(project) }
    Column(Modifier.fillMaxSize()) {
        TopBar("", { AppIconButton(R.drawable.ic_back, tr("Back")) { p.goBack() } })
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp), Arrangement.spacedBy(12.dp)) {
            TilePattern(project ?: "main", Modifier.fillMaxWidth().height(112.dp).clip(RoundedCornerShape(24.dp)), 56.dp)
            Spacer(Modifier.height(4.dp))
            Mascot(MascotState.Hello, 88.dp)
            Text(greeting?.ifEmpty { null } ?: tr("Where shall we start?"), Modifier.alpha(if (greeting == null && agent.isNotEmpty()) 0f else 1f).semantics { heading() }, style = MaterialTheme.typography.headlineMedium)
            MessageInput(p, tr("Write anything"), project = contents.projects.find { it.id == project }, projectChoices = contents.projects, onPickProject = { project = it }) { text, files -> startChat(p, project, text, files) }
            if (initialProject == null) {
                SUGGESTIONS.map { tr(it) }.forEach { c -> AppButton(c) { p.attempt { startChat(p, project, c, emptyList()) } } }
                Text(tr("The answers still come from a practice server inside this phone, not from Nouride yet."), Modifier.padding(vertical = 8.dp), color = w.muted, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}
