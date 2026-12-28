package ximora.app.screens

import ximora.core.word
import ximora.core.ArtifactPage
import ximora.app.ui.kindName
import ximora.app.say
import ximora.app.reasonOf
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
import ximora.app.tr
import ximora.app.ChatPlace
import ximora.app.R
import ximora.app.ui.AppButton
import ximora.app.ui.AppIcon
import ximora.app.ui.AppIconButton
import ximora.app.ui.LocalAppColors
import ximora.app.ui.Mascot
import ximora.app.ui.MascotState
import ximora.app.ui.PickRow
import ximora.app.ui.RichText
import ximora.app.ui.TopBar
import ximora.core.Chat
import ximora.core.Decision
import ximora.core.Exchange
import ximora.core.ToolApproval
import ximora.core.TurnState
import ximora.core.Workspace
import kotlinx.coroutines.CancellationException

/** The stream only lives while its screen is visible. */
@Composable
fun FollowWhileVisible(o: Chat, t: ChatPlace, p: Navigator) {
    val live = LocalLifecycleOwner.current
    LaunchedEffect(o) { live.repeatOnLifecycle(Lifecycle.State.STARTED) { try { o.follow(t.session, t.chat, t.gateway) } catch (e: CancellationException) { throw e } catch (e: Exception) { p.notify(reasonOf(e, tr("The chat stopped. Open the app again."))) } } }
}

@Composable
fun ChatScreen(p: Navigator, t: ChatPlace) {
    val o = remember(t) { p.app.chatFor(t) }; val state by o.state.collectAsStateWithLifecycle(); val workspace by p.app.workspace.contents.collectAsStateWithLifecycle(); val w = LocalAppColors.current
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
        TopBar(session?.title ?: tr("New chat"), { AppIconButton(R.drawable.ic_back, tr("Back")) { p.goBack() } }, workspace.projectName(t.agent)) {
            workspace.projects.find { it.id == t.agent }?.let { AppIconButton(R.drawable.ic_project, tr("Open project {name}", "name" to it.name)) { p.goTo(Destination.project(it.id)) } }
            Box { AppIconButton(R.drawable.ic_more, tr("More options")) { menu = true }; DropdownMenu(menu, { menu = false }, containerColor = w.raised) { DropdownMenuItem({ Text(tr("Delete chat"), color = w.danger) }, { menu = false; confirming = true }) } }
        }
        if (confirming) AlertDialog({ confirming = false }, { AppButton(tr("Delete"), danger = true) { confirming = false; p.attempt { p.app.workspace.discard(t.session); p.goBack() } } }, dismissButton = { AppButton(tr("Cancel")) { confirming = false } }, title = { Text(tr("Delete this chat?")) }, text = { Text(tr("It disappears from Nouride too, and can't be brought back.")) })
        if (!state.connected && state.message != null) Row(Modifier.fillMaxWidth().background(w.tile).padding(horizontal = 16.dp, vertical = 8.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { Mascot(MascotState.Offline, 48.dp); Text(tr("Reconnecting. What is already here can still be read."), Modifier.semantics { liveRegion = LiveRegionMode.Polite }, style = MaterialTheme.typography.bodySmall) }
        LazyColumn(Modifier.weight(1f).fillMaxWidth().testTag("chat-body"), listState, contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(24.dp)) {
            if (state.exchanges.isEmpty()) item { Text(tr("Opening…"), color = w.muted) }
            items(state.exchanges, key = { it.id }) { g -> ExchangeView(p, t, o, g, g === last) }
            item(key = "end") { Box(Modifier) }
        }
        MessageInput(p, if (isRunning) tr("Interrupt the work") else tr("Reply"), Modifier.padding(horizontal = 12.dp, vertical = 8.dp), isRunning, onStop = { p.attempt { o.stopTurn() } }) { text, files -> following = true; o.send(text, files) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ExchangeView(p: Navigator, t: ChatPlace, o: Chat, g: Exchange, last: Boolean) = Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp)) {
    val w = LocalAppColors.current; val type = MaterialTheme.typography
    if (g.question.isNotEmpty() || g.attachments.isNotEmpty()) Column(Modifier.align(Alignment.End).padding(start = 40.dp).clip(RoundedCornerShape(20.dp)).background(w.tile).padding(horizontal = 16.dp, vertical = 11.dp), Arrangement.spacedBy(6.dp)) {
        g.attachments.forEach { Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) { AppIcon(R.drawable.ic_file, color = w.muted, iconSize = 17.dp); Text(it, style = type.bodySmall) } }
        if (g.question.isNotEmpty()) SelectionContainer { Text(g.question, style = type.bodyLarge) }
    }
    if (g.steps.isNotEmpty()) StepsView(g)
    if (g.answer.isNotEmpty()) RichText(g.answer) else if (g.state == TurnState.Running && g.steps.isEmpty()) Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) { Mascot(MascotState.Working, 44.dp); Text(tr("Thinking…"), color = w.muted, style = type.bodyMedium) }
    if (g.asksNow) Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.Bottom) { Mascot(MascotState.Asking, 56.dp); Text(tr("The agent needs your approval."), color = w.muted, style = type.bodyMedium) }
    g.approvals?.let { ApprovalCard(it, g.state == TurnState.Running) { decision -> p.attempt { o.respond(it.id, decision) } } }
    g.artifact.forEach { a -> PickRow(Workspace.prettify(a.name), kindOf(a).let { if (it == "html") tr("Page, tap to open") else kindName(it) }, Modifier.border(1.dp, w.hairline, RoundedCornerShape(16.dp)), seed = p.app.workspace.tileSeed(t.agent), sketchOf = kindOf(a)) { p.goTo(Destination.artifact(a, Workspace.prettify(a.name), t)) } }
    if (last && g.choices.isNotEmpty()) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { g.choices.forEach { x -> AppButton(x) { p.attempt { o.send(x) } } } }
    when (g.state) { TurnState.Failed -> tr("Stopped because it failed. {reason}", "reason" to g.failureText.orEmpty()); TurnState.Stopped -> tr("Stopped"); else -> null }?.let { Text(it, color = if (g.state == TurnState.Failed) w.danger else w.muted, style = type.bodyMedium) }
}

/** Before its details are known, the file's name says enough. */
private fun kindOf(a: ArtifactPage) = when (a.path.substringAfterLast('.')) { "md" -> "markdown"; "csv" -> "table"; else -> "html" }

/** An approval is on screen and still waits for an answer. */
private val Exchange.asksNow get() = state == TurnState.Running && approvals?.let { it.decision == null } == true

/** One short line, with the details on tap. */
@Composable
private fun StepsView(g: Exchange) {
    val w = LocalAppColors.current; val type = MaterialTheme.typography; var expanded by rememberSaveable(g.id) { mutableStateOf(false) }; val s = g.steps.last(); val progress = g.busy?.substringAfter("· ")
    val summaryLine = when { g.state == TurnState.Running && progress != null -> "${s.text}, $progress"; g.state == TurnState.Running -> s.text; else -> tr(if (g.steps.any { it.state == TurnState.Failed }) word("{n} steps, some failed") else word("{n} steps"), "n" to g.steps.size) }
    Column {
        Row(Modifier.clip(RoundedCornerShape(12.dp)).clickable(role = Role.Button, onClickLabel = if (expanded) tr("Hide details") else tr("Show details")) { expanded = !expanded }.heightIn(min = 48.dp).padding(end = 8.dp), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) { if (g.state == TurnState.Running && !g.asksNow) Mascot(MascotState.Working, 44.dp, Modifier.padding(end = 4.dp)); Text(summaryLine, Modifier.weight(1f, false), color = w.muted, style = type.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis); AppIcon(if (expanded) R.drawable.ic_expand else R.drawable.ic_forward, color = w.muted, iconSize = 16.dp) }
        if (expanded) Column(Modifier.clip(RoundedCornerShape(14.dp)).background(w.tile).fillMaxWidth().padding(14.dp), Arrangement.spacedBy(10.dp)) { g.steps.forEach { l -> Column { Text(when (l.state) { TurnState.Failed -> tr("{step}, failed", "step" to l.text); TurnState.Running -> tr("{step}, running", "step" to l.text); else -> l.text }, color = if (l.state == TurnState.Failed) w.danger else w.ink, style = type.bodyMedium); l.detail?.let { Text(it, color = w.muted, style = type.bodySmall) } } } }
    }
}

/** The full command is always readable above its buttons. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ApprovalCard(i: ToolApproval, live: Boolean, respond: (Decision) -> Unit) {
    val w = LocalAppColors.current; val type = MaterialTheme.typography
    Column(Modifier.fillMaxWidth().border(1.5.dp, w.accent, RoundedCornerShape(18.dp)).padding(16.dp).testTag("approval-card"), Arrangement.spacedBy(12.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) { AppIcon(R.drawable.ic_permission, color = w.accent); Text(say(i.title), style = type.titleSmall) }
        if (i.contents.isNotEmpty()) SelectionContainer { Text(i.contents, Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(w.tile).horizontalScroll(rememberScrollState()).padding(12.dp).widthIn(min = 200.dp), style = type.bodySmall.copy(fontFamily = FontFamily.Monospace)) }
        when {
            i.decision != null -> Text(when (i.decision!!) { Decision.Once -> tr("You allowed this once"); Decision.Always -> tr("You always allow this"); Decision.Deny -> tr("You denied this") }, color = w.muted, style = type.bodyMedium)
            live -> FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { AppButton(tr("Just once"), main = true) { respond(Decision.Once) }; if (i.canAllowAlways) AppButton(tr("Always")) { respond(Decision.Always) }; AppButton(tr("Deny")) { respond(Decision.Deny) } }
            else -> Text(tr("Expired"), color = w.muted, style = type.bodyMedium)
        }
    }
}
