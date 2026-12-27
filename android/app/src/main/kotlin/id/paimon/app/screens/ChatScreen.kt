package id.paimon.app.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import id.paimon.app.ChatPlace
import id.paimon.app.R
import id.paimon.app.ui.AppButton
import id.paimon.app.ui.AppIcon
import id.paimon.app.ui.AppIconButton
import id.paimon.app.ui.LocalPaimonColors
import id.paimon.app.ui.Pakis
import id.paimon.app.ui.PakisState
import id.paimon.app.ui.PickRow
import id.paimon.app.ui.RichText
import id.paimon.app.ui.TopBar
import id.paimon.core.Chat
import id.paimon.core.Decision
import id.paimon.core.Exchange
import id.paimon.core.ToolApproval
import id.paimon.core.TurnState
import id.paimon.core.Workspace
import kotlinx.coroutines.CancellationException

/** The stream only lives while its screen is visible. */
@Composable
fun FollowWhileVisible(o: Chat, t: ChatPlace, p: Navigator) {
    val live = LocalLifecycleOwner.current
    LaunchedEffect(o) { live.repeatOnLifecycle(Lifecycle.State.STARTED) { try { o.follow(t.session, t.chat, t.gateway) } catch (e: CancellationException) { throw e } catch (e: Exception) { p.notify(e.message ?: "Obrolannya berhenti. Buka ulang app-nya.") } } }
}

@Composable
fun ChatScreen(p: Navigator, t: ChatPlace) {
    val o = remember(t) { p.app.chatFor(t) }; val state by o.state.collectAsStateWithLifecycle(); val workspace by p.app.workspace.contents.collectAsStateWithLifecycle(); val w = LocalPaimonColors.current
    FollowWhileVisible(o, t, p)
    val listState = rememberLazyListState(); var following by rememberSaveable { mutableStateOf(true) }; val last = state.exchanges.lastOrNull(); val isRunning = last?.state == TurnState.Running
    // The view follows along while you are at the bottom. Once you scroll up, it stays where you are.
    LaunchedEffect(listState) { snapshotFlow { listState.isScrollInProgress to listState.canScrollForward }.collect { (dragging, canScrollDown) -> if (dragging) following = !canScrollDown else if (!canScrollDown && listState.layoutInfo.totalItemsCount > 1) following = true } }
    LaunchedEffect(last, state.exchanges.size) { if (following && state.exchanges.isNotEmpty()) listState.requestScrollToItem(state.exchanges.size) }
    // The keyboard makes the list shorter from below. Without this it would cover the newest lines, such as the approval buttons.
    // It asks for a scroll instead of forcing one, because the height can change in the middle of a layout pass, where forcing one crashes.
    LaunchedEffect(listState) { snapshotFlow { listState.layoutInfo.viewportSize.height }.collect { if (following && listState.layoutInfo.totalItemsCount > 1) listState.requestScrollToItem(listState.layoutInfo.totalItemsCount - 1) } }
    LaunchedEffect(isRunning) { if (!isRunning && last != null) p.attempt { p.app.workspace.refresh() } }

    Column(Modifier.fillMaxSize()) {
        val session = workspace.chats.find { it.id == t.session }; var menu by remember { mutableStateOf(false) }; var confirming by remember { mutableStateOf(false) }
        TopBar(session?.title ?: "Obrolan baru", { AppIconButton(R.drawable.ic_back, "Kembali") { p.goBack() } }, workspace.projectName(t.agent)) {
            workspace.projects.find { it.id == t.agent }?.let { AppIconButton(R.drawable.ic_project, "Buka proyek ${it.name}") { p.goTo(Destination.project(it.id)) } }
            Box { AppIconButton(R.drawable.ic_more, "Pilihan lain") { menu = true }; DropdownMenu(menu, { menu = false }, containerColor = w.raised) { DropdownMenuItem({ Text("Hapus obrolan", color = w.danger) }, { menu = false; confirming = true }) } }
        }
        if (confirming) AlertDialog({ confirming = false }, { AppButton("Hapus", danger = true) { confirming = false; p.attempt { p.app.workspace.discard(t.session); p.goBack() } } }, dismissButton = { AppButton("Batal") { confirming = false } }, title = { Text("Hapus obrolan ini?") }, text = { Text("Isinya hilang dari Nouride juga, dan nggak bisa dibalikin.") })
        if (!state.connected && state.message != null) Row(Modifier.fillMaxWidth().background(w.tile).padding(horizontal = 16.dp, vertical = 8.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { Pakis(PakisState.Offline, 48.dp); Text("Lagi nyambung lagi. Yang sudah ada tetap bisa dibaca.", Modifier.semantics { liveRegion = LiveRegionMode.Polite }, style = MaterialTheme.typography.bodySmall) }
        LazyColumn(Modifier.weight(1f).fillMaxWidth().testTag("chat-body"), listState, contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(24.dp)) {
            if (state.exchanges.isEmpty()) item { Text("Lagi dibuka…", color = w.muted) }
            items(state.exchanges, key = { it.id }) { g -> ExchangeView(p, t, o, g, g === last) }
            item(key = "end") { Box(Modifier) }
        }
        MessageInput(p, if (isRunning) "Sela kerjanya" else "Balas", Modifier.padding(horizontal = 12.dp, vertical = 8.dp), isRunning, onStop = { p.attempt { o.stopTurn() } }) { text, files -> following = true; o.send(text, files) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ExchangeView(p: Navigator, t: ChatPlace, o: Chat, g: Exchange, last: Boolean) = Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp)) {
    val w = LocalPaimonColors.current; val type = MaterialTheme.typography
    if (g.question.isNotEmpty() || g.attachments.isNotEmpty()) Column(Modifier.align(Alignment.End).padding(start = 40.dp).clip(RoundedCornerShape(20.dp)).background(w.tile).padding(horizontal = 16.dp, vertical = 11.dp), Arrangement.spacedBy(6.dp)) {
        g.attachments.forEach { Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) { AppIcon(R.drawable.ic_file, color = w.muted, iconSize = 17.dp); Text(it, style = type.bodySmall) } }
        if (g.question.isNotEmpty()) SelectionContainer { Text(g.question, style = type.bodyLarge) }
    }
    if (g.steps.isNotEmpty()) StepsView(g)
    if (g.answer.isNotEmpty()) RichText(g.answer) else if (g.state == TurnState.Running && g.steps.isEmpty()) Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) { Pakis(PakisState.Working, 44.dp); Text("Lagi mikir…", color = w.muted, style = type.bodyMedium) }
    if (g.asksNow) Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.Bottom) { Pakis(PakisState.Asking, 56.dp); Text("Agent butuh izinmu.", color = w.muted, style = type.bodyMedium) }
    g.approvals?.let { ApprovalCard(it, g.state == TurnState.Running) { decision -> p.attempt { o.respond(it.id, decision) } } }
    g.artifact.forEach { a -> PickRow(Workspace.prettify(a.name), if (a.path.endsWith(".md")) "Tulisan" else if (a.path.endsWith(".csv")) "Tabel" else "Halaman, ketuk buat buka", Modifier.border(1.dp, w.hairline, RoundedCornerShape(16.dp)), seed = p.app.workspace.tileSeed(t.agent), sketchOf = if (a.path.endsWith(".md")) "Tulisan" else if (a.path.endsWith(".csv")) "Tabel" else "Halaman") { p.goTo(Destination.artifact(a, Workspace.prettify(a.name), t)) } }
    if (last && g.choices.isNotEmpty()) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { g.choices.forEach { x -> AppButton(x) { p.attempt { o.send(x) } } } }
    when (g.state) { TurnState.Failed -> "Berhenti karena gagal. ${g.failureText.orEmpty()}"; TurnState.Stopped -> "Dihentikan"; else -> null }?.let { Text(it, color = if (g.state == TurnState.Failed) w.danger else w.muted, style = type.bodyMedium) }
}

/** An approval is on screen and still waits for an answer. */
private val Exchange.asksNow get() = state == TurnState.Running && approvals?.let { it.decision == null } == true

/** One short line, with the details on tap. */
@Composable
private fun StepsView(g: Exchange) {
    val w = LocalPaimonColors.current; val type = MaterialTheme.typography; var expanded by rememberSaveable(g.id) { mutableStateOf(false) }; val s = g.steps.last(); val progress = g.busy?.substringAfter("· ")
    val summaryLine = when { g.state == TurnState.Running && progress != null -> "${s.text}, $progress"; g.state == TurnState.Running -> s.text; else -> "${g.steps.size} langkah" + if (g.steps.any { it.state == TurnState.Failed }) ", ada yang gagal" else "" }
    Column {
        Row(Modifier.clip(RoundedCornerShape(12.dp)).clickable(role = Role.Button, onClickLabel = if (expanded) "Tutup rincian" else "Lihat rincian") { expanded = !expanded }.heightIn(min = 48.dp).padding(end = 8.dp), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) { if (g.state == TurnState.Running && !g.asksNow) Pakis(PakisState.Working, 44.dp, Modifier.padding(end = 4.dp)); Text(summaryLine, Modifier.weight(1f, false), color = w.muted, style = type.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis); AppIcon(if (expanded) R.drawable.ic_expand else R.drawable.ic_forward, color = w.muted, iconSize = 16.dp) }
        if (expanded) Column(Modifier.clip(RoundedCornerShape(14.dp)).background(w.tile).fillMaxWidth().padding(14.dp), Arrangement.spacedBy(10.dp)) { g.steps.forEach { l -> Column { Text(l.text + when (l.state) { TurnState.Failed -> ", gagal"; TurnState.Running -> ", lagi jalan"; else -> "" }, color = if (l.state == TurnState.Failed) w.danger else w.ink, style = type.bodyMedium); l.detail?.let { Text(it, color = w.muted, style = type.bodySmall) } } } }
    }
}

/** The full command is always readable above its buttons. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ApprovalCard(i: ToolApproval, live: Boolean, respond: (Decision) -> Unit) {
    val w = LocalPaimonColors.current; val type = MaterialTheme.typography
    Column(Modifier.fillMaxWidth().border(1.5.dp, w.accent, RoundedCornerShape(18.dp)).padding(16.dp).testTag("approval-card"), Arrangement.spacedBy(12.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) { AppIcon(R.drawable.ic_permission, color = w.accent); Text(i.title, style = type.titleSmall) }
        if (i.contents.isNotEmpty()) SelectionContainer { Text(i.contents, Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(w.tile).horizontalScroll(rememberScrollState()).padding(12.dp).widthIn(min = 200.dp), style = type.bodySmall.copy(fontFamily = FontFamily.Monospace)) }
        when {
            i.decision != null -> Text(when (i.decision!!) { Decision.Once -> "Kamu izinkan sekali"; Decision.Always -> "Kamu izinkan seterusnya"; Decision.Deny -> "Kamu tolak" }, color = w.muted, style = type.bodyMedium)
            live -> FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { AppButton("Sekali ini", main = true) { respond(Decision.Once) }; if (i.canAllowAlways) AppButton("Selalu") { respond(Decision.Always) }; AppButton("Tolak") { respond(Decision.Deny) } }
            else -> Text("Sudah lewat", color = w.muted, style = type.bodyMedium)
        }
    }
}
