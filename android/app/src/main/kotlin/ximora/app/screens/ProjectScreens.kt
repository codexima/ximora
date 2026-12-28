package ximora.app.screens

import ximora.app.ui.kindName
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ximora.app.tr
import ximora.app.ChatPlace
import ximora.app.R
import ximora.app.ui.AppButton
import ximora.app.ui.AppIcon
import ximora.app.ui.AppIconButton
import ximora.app.ui.EmptyState
import ximora.app.ui.LocalAppColors
import ximora.app.ui.PickRow
import ximora.app.ui.RichText
import ximora.app.ui.TilePattern
import ximora.app.ui.TopBar
import ximora.core.ArtifactCard
import ximora.core.ProjectContents

@Composable
fun ProjectList(p: Navigator) {
    val contents by p.app.workspace.contents.collectAsStateWithLifecycle()
    Column(Modifier.fillMaxSize()) {
        TopBar(tr("Projects"), { Spacer(Modifier.width(8.dp)) }) { AppIconButton(R.drawable.ic_add, tr("Create project")) { p.goTo(Destination("new-project")) } }
        LazyColumn(Modifier.fillMaxSize().padding(horizontal = 8.dp).testTag("projects")) {
            items(contents.projects, key = { it.id }) { x -> PickRow(x.name, listOf(x.caption, tr("{n} chats", "n" to contents.chatsIn(x.id).size)).filter { it.isNotEmpty() }.joinToString("\n"), seed = x.id) { p.goTo(Destination.project(x.id)) } }
            item { Column(Modifier.padding(8.dp), Arrangement.spacedBy(12.dp)) { if (contents.ready && contents.projects.isEmpty()) EmptyState(tr("A project holds its own chats, files and instructions.")); AppButton(tr("Create project"), icon = R.drawable.ic_add) { p.goTo(Destination("new-project")) } } }
        }
    }
}

@Composable
private fun Section(title: String, actionSlot: @Composable () -> Unit = {}, contents: @Composable ColumnScope.() -> Unit) = Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
    Row(Modifier.heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) { Text(title, Modifier.weight(1f).semantics { heading() }, style = MaterialTheme.typography.titleMedium); actionSlot() }
    contents()
}

@Composable
fun ProjectScreen(p: Navigator, id: String) {
    val workspace by p.app.workspace.contents.collectAsStateWithLifecycle(); val project = workspace.projects.find { it.id == id }; val w = LocalAppColors.current; val type = MaterialTheme.typography; val c = LocalContext.current
    var contents by remember(id) { mutableStateOf<ProjectContents?>(null) }; var draft by rememberSaveable { mutableStateOf<String?>(null) }; var busy by remember { mutableStateOf(false) }
    LaunchedEffect(id) { p.attempt { contents = p.app.workspace.openProject(id) }; p.attempt { if (!p.app.workspace.contents.value.ready) p.app.workspace.refresh(); p.app.workspace.loadArtifacts(id) } }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { l: List<Uri> -> if (l.isNotEmpty()) { busy = true; p.attempt({ busy = false }) { val d = p.app.workspace.addFiles(id, readUploads(c, l)); contents = contents?.copy(files = d); busy = false } } }
    Column(Modifier.fillMaxSize()) {
        TopBar(project?.name ?: tr("Project"), { AppIconButton(R.drawable.ic_back, tr("Back")) { p.goBack() } }, project?.caption)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 24.dp).testTag("project-body"), Arrangement.spacedBy(18.dp)) {
            TilePattern(id, Modifier.fillMaxWidth().height(88.dp).clip(RoundedCornerShape(22.dp)), 44.dp)
            AppButton(tr("New chat in this project"), Modifier.fillMaxWidth(), main = true, icon = R.drawable.ic_compose) { p.goTo(Destination.home(id)) }
            Section(tr("Chats")) { val l = workspace.chatsIn(id); if (l.isEmpty()) Text(tr("No chats here yet."), color = w.muted, style = type.bodyMedium); l.forEach { s -> PickRow(s.title ?: tr("New chat"), if (s.running) tr("Working") else timeAgo(s.updatedAt), icon = R.drawable.ic_compose) { p.goTo(Destination.chat(ChatPlace.from(s))) } } }
            val artworks = workspace.artifact.filter { it.page.agent == id }
            if (artworks.isNotEmpty()) Section(tr("Artifacts")) { artworks.forEach { GalleryCard(p, it, null) } }
            Section(tr("Instructions"), { if (draft == null && contents != null) AppButton(tr("Edit")) { draft = contents!!.instructions } }) {
                val u = draft
                if (u != null) { OutlinedTextField(u, { draft = it }, Modifier.fillMaxWidth().testTag("edit-instructions").semantics { contentDescription = tr("Instructions") }, minLines = 5, shape = RoundedCornerShape(16.dp)); Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { AppButton(tr("Save"), main = true) { p.attempt { p.app.workspace.saveInstructions(id, u, contents!!.instructions); contents = contents!!.copy(instructions = u); draft = null } }; AppButton(tr("Cancel")) { draft = null } } }
                else contents?.let { if (it.instructions.isBlank()) Text(tr("No instructions yet."), color = w.muted, style = type.bodyMedium) else RichText(it.instructions) } ?: Text(tr("Loading…"), color = w.muted)
            }
            Section(tr("Files"), { AppButton(if (busy) tr("Uploading") else tr("Add"), isActive = !busy, icon = R.drawable.ic_attach) { picker.launch(arrayOf("*/*")) } }) {
                contents?.files?.let { l -> if (l.isEmpty()) Text(tr("Files you put here are only read by this project."), color = w.muted, style = type.bodyMedium); l.forEach { d -> Row(verticalAlignment = Alignment.CenterVertically) { AppIcon(R.drawable.ic_file, Modifier.padding(end = 0.dp), w.muted); Text(if (d.status == "unreadable") tr("{name}, can't be read", "name" to d.path) else d.path, Modifier.weight(1f).padding(horizontal = 12.dp), style = type.bodyMedium); AppIconButton(R.drawable.ic_close, tr("Delete {name}", "name" to d.path)) { p.attempt { contents = contents?.copy(files = p.app.workspace.deleteFile(id, d.path)) } } } } }
            }
            Section(tr("Agent's notes")) { Text(contents?.notes?.ifBlank { null } ?: tr("The agent writes here by itself."), color = w.muted, style = type.bodyMedium); Text(tr("Memory from chats is still mixed between projects."), color = w.muted, style = type.bodySmall) }
        }
    }
}

@Composable
fun NewProject(p: Navigator) {
    var name by rememberSaveable { mutableStateOf("") }; var about by rememberSaveable { mutableStateOf("") }; var instructions by rememberSaveable { mutableStateOf("") }; var shellCommand by rememberSaveable { mutableStateOf(false) }; var busy by remember { mutableStateOf(false) }; val w = LocalAppColors.current
    Column(Modifier.fillMaxSize()) {
        TopBar(tr("New project"), { AppIconButton(R.drawable.ic_back, tr("Back")) { p.goBack() } })
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp), Arrangement.spacedBy(16.dp)) {
            val shape = RoundedCornerShape(16.dp)
            OutlinedTextField(name, { name = it.take(60) }, Modifier.fillMaxWidth().testTag("project-name"), label = { Text(tr("Name")) }, singleLine = true, shape = shape)
            OutlinedTextField(about, { about = it.take(150) }, Modifier.fillMaxWidth(), label = { Text(tr("What for")) }, singleLine = true, shape = shape)
            OutlinedTextField(instructions, { instructions = it }, Modifier.fillMaxWidth().testTag("project-instructions"), label = { Text(tr("Instructions")) }, supportingText = { Text(tr("Read in every chat of this project.")) }, minLines = 5, shape = shape)
            Row(Modifier.fillMaxWidth().border(1.dp, w.hairline, shape).toggleable(shellCommand, role = Role.Switch) { shellCommand = it }.padding(16.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { Column(Modifier.weight(1f)) { Text(tr("May run commands"), style = MaterialTheme.typography.titleSmall); Text(tr("Every command still asks you first."), color = w.muted, style = MaterialTheme.typography.bodySmall) }; Switch(shellCommand, null) }
            AppButton(if (busy) tr("Creating…") else tr("Create project"), Modifier.fillMaxWidth(), main = true, isActive = name.isNotBlank() && !busy) { busy = true; p.attempt({ busy = false }) { val id = p.app.workspace.createProject(name, about, instructions, shellCommand); p.swap(Destination.project(id)) } }
        }
    }
}

@Composable
fun GalleryCard(p: Navigator, a: ArtifactCard, project: String?) = PickRow(a.title, listOfNotNull(kindName(a.kind, a.pages), project).joinToString(", "), seed = p.app.workspace.tileSeed(a.page.agent), sketchOf = a.kind) { p.goTo(Destination.artifact(a.page, a.title)) }

@Composable
fun Gallery(p: Navigator) {
    val workspace by p.app.workspace.contents.collectAsStateWithLifecycle(); var ready by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { p.attempt({ ready = true }) { if (!p.app.workspace.contents.value.ready) p.app.workspace.refresh(); p.app.workspace.loadArtifacts(); ready = true } }
    Column(Modifier.fillMaxSize()) {
        TopBar(tr("Artifacts"), { Spacer(Modifier.width(8.dp)) })
        LazyColumn(Modifier.fillMaxSize().padding(horizontal = 8.dp).testTag("gallery")) {
            items(workspace.artifact, key = { it.page.id }) { GalleryCard(p, it, workspace.projectName(it.page.agent)) }
            if (workspace.artifact.isEmpty()) item { if (ready) EmptyState(tr("No artifacts yet. Ask the agent to make something in a chat, and it will show up here.")) else Text(tr("Loading…"), Modifier.padding(8.dp), color = LocalAppColors.current.muted) }
        }
    }
}
