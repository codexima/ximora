package ximora.app.screens

import ximora.core.said
import ximora.core.SaidException
import ximora.core.Said
import ximora.app.say
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ximora.app.tr
import ximora.app.ArtifactFrame
import ximora.app.R
import ximora.app.ChatPlace
import ximora.app.ui.TopBar
import ximora.app.ui.LocalAppColors
import ximora.app.ui.Table
import ximora.app.ui.AppButton
import ximora.app.ui.AppIconButton
import ximora.app.ui.RichText
import ximora.core.ArtifactPage
import ximora.core.TurnState
import ximora.core.parseCsv
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** A full-screen artifact. Messages sent from here go to the chat it came from, and the new result shows up right here. */
@Composable
fun ArtifactScreen(p: Navigator, h: ArtifactPage, title: String, from: ChatPlace?) {
    val w = LocalAppColors.current; val c = LocalContext.current; val nouride = p.app.nouride
    var reloadCount by remember { mutableIntStateOf(0) }; var notice by remember { mutableStateOf<Said?>(said("One moment, the page is opening.")) }; var link by remember { mutableStateOf<String?>(null) }
    var web by remember { mutableStateOf<ArtifactFrame?>(null) }; var text by remember { mutableStateOf<String?>(null) }; val typeScale = h.path.substringAfterLast('.').lowercase() in setOf("md", "csv")

    LaunchedEffect(h, reloadCount) {
        notice = said("One moment, the page is opening."); web = null; text = null
        try {
            if (typeScale) { text = nouride.text(h).text; notice = null } else {
                val channel = ArtifactFrame.newChannel(); val src = nouride.openArtifact(h, channel)
                // A WebView may only be made on the main thread.
                web = withContext(Dispatchers.Main) { ArtifactFrame(c, nouride.baseUrl) { kind, contents -> android.os.Handler(android.os.Looper.getMainLooper()).post { when (kind) {
                    "loaded" -> notice = null
                    "failed" -> { web = null; notice = said("The page didn't open ({reason}). Try reloading.", "reason" to contents.orEmpty()) }
                    "crashed" -> { web = null; notice = said("The page stopped by itself. Try reloading.") }
                    "link" -> link = contents
                } } }.also { it.show(src, channel, title) } }
            }
        } catch (e: CancellationException) { throw e } catch (e: Exception) { notice = said("The page failed to open. {reason}", "reason" to ((e as? SaidException)?.said ?: e.message.orEmpty())) }
    }
    Column(Modifier.fillMaxSize()) {
        TopBar(title, { AppIconButton(R.drawable.ic_back, tr("Back")) { p.goBack() } }) { AppIconButton(R.drawable.ic_reload, tr("Reload")) { reloadCount++ } }
        Box(Modifier.weight(1f).fillMaxWidth().testTag("artifact")) {
            web?.let { v -> androidx.compose.runtime.key(v) { AndroidView({ v }, Modifier.fillMaxSize()); DisposableEffect(v) { onDispose { v.destroy() } } } }
            text?.let { Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp)) { if (h.path.endsWith(".csv", true)) Table(remember(it) { parseCsv(it) }) else RichText(it) } }
            notice?.let { Box(Modifier.fillMaxSize().background(w.backdrop).padding(32.dp), Alignment.Center) { Text(say(it), Modifier.semantics { liveRegion = LiveRegionMode.Polite }, color = w.muted, textAlign = TextAlign.Center) } }
        }
        if (from != null) AskForChange(p, from, h) { reloadCount++ }
    }
    link?.let { t -> AlertDialog({ link = null }, { AppButton(tr("Open"), main = true) { link = null; Uri.parse(t).takeIf { it.scheme == "https" || it.scheme == "http" }?.let { runCatching { c.startActivity(Intent(Intent.ACTION_VIEW, it)) } } } }, dismissButton = { AppButton(tr("Cancel")) { link = null } }, title = { Text(tr("Open in the browser?")) }, text = { Text(t) }) }
}

@Composable
private fun AskForChange(p: Navigator, from: ChatPlace, h: ArtifactPage, onChanged: () -> Unit) {
    val o = remember(from) { p.app.chatFor(from) }; val state by o.state.collectAsStateWithLifecycle(); FollowWhileVisible(o, from, p)
    val last = state.exchanges.lastOrNull(); val isRunning = last?.state == TurnState.Running; var awaiting by remember { mutableStateOf(false) }
    LaunchedEffect(isRunning) { if (isRunning) awaiting = true else if (awaiting) { awaiting = false; if (last?.artifact?.any { it.id == h.id } == true) onChanged() } }
    Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
        val rows = when { last?.approvals != null && last.approvals?.decision == null && isRunning -> tr("Waiting for your approval in the chat"); isRunning -> last?.steps?.lastOrNull()?.text ?: tr("Thinking…"); else -> null }
        rows?.let { Text(it, Modifier.padding(horizontal = 12.dp, vertical = 6.dp).semantics { liveRegion = LiveRegionMode.Polite }, color = LocalAppColors.current.muted, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis) }
        MessageInput(p, tr("Ask for changes to this page"), isRunning = isRunning, onStop = { p.attempt { o.stopTurn() } }) { text, files -> o.send("$text\n\n(${h.path})", files) }
    }
}
