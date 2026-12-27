package id.paimon.app.screens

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
import id.paimon.app.ChatPlace
import id.paimon.app.R
import id.paimon.app.ui.AppButton
import id.paimon.app.ui.AppIcon
import id.paimon.app.ui.AppIconButton
import id.paimon.app.ui.EmptyState
import id.paimon.app.ui.LocalPaimonColors
import id.paimon.app.ui.PickRow
import id.paimon.app.ui.RichText
import id.paimon.app.ui.TilePattern
import id.paimon.app.ui.TopBar
import id.paimon.core.ArtifactCard
import id.paimon.core.ProjectContents

@Composable
fun ProjectList(p: Navigator) {
    val contents by p.app.workspace.contents.collectAsStateWithLifecycle()
    Column(Modifier.fillMaxSize()) {
        TopBar("Proyek", { Spacer(Modifier.width(8.dp)) }) { AppIconButton(R.drawable.ic_add, "Bikin proyek") { p.goTo(Destination("new-project")) } }
        LazyColumn(Modifier.fillMaxSize().padding(horizontal = 8.dp).testTag("projects")) {
            items(contents.projects, key = { it.id }) { x -> PickRow(x.name, listOf(x.caption, "${contents.chatsIn(x.id).size} obrolan").filter { it.isNotEmpty() }.joinToString("\n"), seed = x.id) { p.goTo(Destination.project(x.id)) } }
            item { Column(Modifier.padding(8.dp), Arrangement.spacedBy(12.dp)) { if (contents.ready && contents.projects.isEmpty()) EmptyState("Satu proyek menampung obrolan, file, dan instruksinya sendiri."); AppButton("Bikin proyek", icon = R.drawable.ic_add) { p.goTo(Destination("new-project")) } } }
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
    val workspace by p.app.workspace.contents.collectAsStateWithLifecycle(); val project = workspace.projects.find { it.id == id }; val w = LocalPaimonColors.current; val type = MaterialTheme.typography; val c = LocalContext.current
    var contents by remember(id) { mutableStateOf<ProjectContents?>(null) }; var draft by rememberSaveable { mutableStateOf<String?>(null) }; var busy by remember { mutableStateOf(false) }
    LaunchedEffect(id) { p.attempt { contents = p.app.workspace.openProject(id) }; p.attempt { if (!p.app.workspace.contents.value.ready) p.app.workspace.refresh(); p.app.workspace.loadArtifacts(id) } }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { l: List<Uri> -> if (l.isNotEmpty()) { busy = true; p.attempt({ busy = false }) { val d = p.app.workspace.addFiles(id, readUploads(c, l)); contents = contents?.copy(files = d); busy = false } } }
    Column(Modifier.fillMaxSize()) {
        TopBar(project?.name ?: "Proyek", { AppIconButton(R.drawable.ic_back, "Kembali") { p.goBack() } }, project?.caption)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 24.dp).testTag("project-body"), Arrangement.spacedBy(18.dp)) {
            TilePattern(id, Modifier.fillMaxWidth().height(88.dp).clip(RoundedCornerShape(22.dp)), 44.dp)
            AppButton("Obrolan baru di proyek ini", Modifier.fillMaxWidth(), main = true, icon = R.drawable.ic_compose) { p.goTo(Destination.home(id)) }
            Section("Obrolan") { val l = workspace.chatsIn(id); if (l.isEmpty()) Text("Belum ada obrolan di sini.", color = w.muted, style = type.bodyMedium); l.forEach { s -> PickRow(s.title ?: "Obrolan baru", if (s.running) "Lagi kerja" else timeAgo(s.updatedAt), icon = R.drawable.ic_compose) { p.goTo(Destination.chat(ChatPlace.from(s))) } } }
            val artworks = workspace.artifact.filter { it.page.agent == id }
            if (artworks.isNotEmpty()) Section("Artifacts") { artworks.forEach { GalleryCard(p, it, null) } }
            Section("Instruksi", { if (draft == null && contents != null) AppButton("Ubah") { draft = contents!!.instructions } }) {
                val u = draft
                if (u != null) { OutlinedTextField(u, { draft = it }, Modifier.fillMaxWidth().testTag("edit-instructions").semantics { contentDescription = "Instruksi" }, minLines = 5, shape = RoundedCornerShape(16.dp)); Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { AppButton("Simpan", main = true) { p.attempt { p.app.workspace.saveInstructions(id, u, contents!!.instructions); contents = contents!!.copy(instructions = u); draft = null } }; AppButton("Batal") { draft = null } } }
                else contents?.let { if (it.instructions.isBlank()) Text("Belum ada instruksi.", color = w.muted, style = type.bodyMedium) else RichText(it.instructions) } ?: Text("Lagi diambil…", color = w.muted)
            }
            Section("File", { AppButton(if (busy) "Lagi diunggah" else "Tambah", isActive = !busy, icon = R.drawable.ic_attach) { picker.launch(arrayOf("*/*")) } }) {
                contents?.files?.let { l -> if (l.isEmpty()) Text("File yang kamu taruh di sini cuma dibaca proyek ini.", color = w.muted, style = type.bodyMedium); l.forEach { d -> Row(verticalAlignment = Alignment.CenterVertically) { AppIcon(R.drawable.ic_file, Modifier.padding(end = 0.dp), w.muted); Text(d.path + if (d.status == "unreadable") ", nggak bisa dibaca" else "", Modifier.weight(1f).padding(horizontal = 12.dp), style = type.bodyMedium); AppIconButton(R.drawable.ic_close, "Hapus ${d.path}") { p.attempt { contents = contents?.copy(files = p.app.workspace.deleteFile(id, d.path)) } } } } }
            }
            Section("Catatan agent") { Text(contents?.notes?.ifBlank { null } ?: "Agent bakal nulis sendiri di sini.", color = w.muted, style = type.bodyMedium); Text("Ingatan dari obrolan masih nyampur antar proyek.", color = w.muted, style = type.bodySmall) }
        }
    }
}

@Composable
fun NewProject(p: Navigator) {
    var name by rememberSaveable { mutableStateOf("") }; var about by rememberSaveable { mutableStateOf("") }; var instructions by rememberSaveable { mutableStateOf("") }; var shellCommand by rememberSaveable { mutableStateOf(false) }; var busy by remember { mutableStateOf(false) }; val w = LocalPaimonColors.current
    Column(Modifier.fillMaxSize()) {
        TopBar("Proyek baru", { AppIconButton(R.drawable.ic_back, "Kembali") { p.goBack() } })
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp), Arrangement.spacedBy(16.dp)) {
            val shape = RoundedCornerShape(16.dp)
            OutlinedTextField(name, { name = it.take(60) }, Modifier.fillMaxWidth().testTag("project-name"), label = { Text("Nama") }, singleLine = true, shape = shape)
            OutlinedTextField(about, { about = it.take(150) }, Modifier.fillMaxWidth(), label = { Text("Buat apa") }, singleLine = true, shape = shape)
            OutlinedTextField(instructions, { instructions = it }, Modifier.fillMaxWidth().testTag("project-instructions"), label = { Text("Instruksi") }, supportingText = { Text("Dibaca di tiap obrolan proyek ini.") }, minLines = 5, shape = shape)
            Row(Modifier.fillMaxWidth().border(1.dp, w.hairline, shape).toggleable(shellCommand, role = Role.Switch) { shellCommand = it }.padding(16.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { Column(Modifier.weight(1f)) { Text("Boleh menjalankan perintah", style = MaterialTheme.typography.titleSmall); Text("Tiap perintah tetap nanya dulu ke kamu.", color = w.muted, style = MaterialTheme.typography.bodySmall) }; Switch(shellCommand, null) }
            AppButton(if (busy) "Lagi dibikin" else "Bikin proyek", Modifier.fillMaxWidth(), main = true, isActive = name.isNotBlank() && !busy) { busy = true; p.attempt({ busy = false }) { val id = p.app.workspace.createProject(name, about, instructions, shellCommand); p.swap(Destination.project(id)) } }
        }
    }
}

@Composable
fun GalleryCard(p: Navigator, a: ArtifactCard, project: String?) = PickRow(a.title, listOfNotNull(a.kind, project).joinToString(", "), seed = p.app.workspace.tileSeed(a.page.agent), sketchOf = a.kind) { p.goTo(Destination.artifact(a.page, a.title)) }

@Composable
fun Gallery(p: Navigator) {
    val workspace by p.app.workspace.contents.collectAsStateWithLifecycle(); var ready by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { p.attempt({ ready = true }) { if (!p.app.workspace.contents.value.ready) p.app.workspace.refresh(); p.app.workspace.loadArtifacts(); ready = true } }
    Column(Modifier.fillMaxSize()) {
        TopBar("Artifacts", { Spacer(Modifier.width(8.dp)) })
        LazyColumn(Modifier.fillMaxSize().padding(horizontal = 8.dp).testTag("gallery")) {
            items(workspace.artifact, key = { it.page.id }) { GalleryCard(p, it, workspace.projectName(it.page.agent)) }
            if (workspace.artifact.isEmpty()) item { if (ready) EmptyState("Belum ada artifact. Minta agent bikin sesuatu di obrolan, nanti kumpul di sini.") else Text("Lagi diambil…", Modifier.padding(8.dp), color = LocalPaimonColors.current.muted) }
        }
    }
}
