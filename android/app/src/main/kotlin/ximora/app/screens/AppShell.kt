package ximora.app.screens

import ximora.core.word
import ximora.app.shortDate
import ximora.app.reasonOf
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ximora.app.tr
import ximora.app.ChatPlace
import ximora.app.XimoraApplication
import ximora.app.R
import ximora.app.ui.AppButton
import ximora.app.ui.AppIcon
import ximora.app.ui.AppIconButton
import ximora.app.ui.AppMark
import ximora.app.ui.EmptyState
import ximora.app.ui.LocalAppColors
import ximora.app.ui.PickRow
import ximora.core.ArtifactPage
import ximora.core.WireSession
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** One screen on the back stack. Saved as text, so it survives Android killing the app in the background. */
data class Destination(val kind: String, val contents: List<String> = emptyList()) {
    val place get() = ChatPlace(contents[0], contents[1], contents[2], contents[3])
    companion object {
        fun home(project: String? = null) = Destination("home", listOfNotNull(project))
        fun chat(t: ChatPlace) = Destination("chat", listOf(t.session, t.agent, t.chat, t.gateway))
        fun project(id: String) = Destination("project", listOf(id))
        fun artifact(h: ArtifactPage, title: String, from: ChatPlace? = null) = Destination("artifact", listOf(h.agent, h.path, title) + (from?.let { listOf(it.session, it.agent, it.chat, it.gateway) }.orEmpty()))
    }
}

/** Moves between screens, and reports failures without closing the screen. */
class Navigator(val backStack: SnapshotStateList<Destination>, val app: XimoraApplication, private val notice: SnackbarHostState, private val scope: kotlinx.coroutines.CoroutineScope) {
    fun goTo(t: Destination) { if (backStack.last() != t) backStack += t }
    /** Switches tabs: the back stack starts over, and Back returns to the chats tab before leaving the app. */
    fun main(t: Destination) { val fresh = listOf(Destination("chats"), t).distinct(); if (backStack.toList() != fresh) { backStack.clear(); backStack += fresh } }
    fun swap(t: Destination) { backStack[backStack.lastIndex] = t }
    fun goBack() { if (backStack.size > 1) backStack.removeAt(backStack.lastIndex) }
    fun attempt(onFail: () -> Unit = {}, action: suspend () -> Unit) = scope.launch { try { action() } catch (e: CancellationException) { throw e } catch (e: Exception) { onFail(); notify(reasonOf(e, tr("Something failed. Try again."))) } }
    fun notify(text: String) { scope.launch { notice.currentSnackbarData?.dismiss(); notice.showSnackbar(text) } }
}

private val StackSaver = Saver<SnapshotStateList<Destination>, ArrayList<String>>(
    save = { l -> ArrayList(l.map { t -> (listOf(t.kind) + t.contents).joinToString("\u0000") }) },
    restore = { l -> mutableStateListOf<Destination>().apply { addAll(l.map { s -> s.split("\u0000").let { Destination(it[0], it.drop(1)) } }) } },
)

private val TABS = listOf(Triple("chats", word("Chats"), R.drawable.ic_chat), Triple("projects", word("Projects"), R.drawable.ic_project), Triple("gallery", word("Artifacts"), R.drawable.ic_artifact))

/** Three tabs at the bottom. The bar disappears inside a chat or an artifact, so the message box gets the lowest spot. */
@Composable
fun AppShell(app: XimoraApplication) {
    val w = LocalAppColors.current; val scope = rememberCoroutineScope(); val notice = remember { SnackbarHostState() }
    val backStack = rememberSaveable(saver = StackSaver) { mutableStateListOf(Destination("chats")) }
    val navigator = remember { Navigator(backStack, app, notice, scope) }
    val stateHolder = rememberSaveableStateHolder(); val current = backStack.last(); val onTab = TABS.any { it.first == current.kind }
    LifecycleResumeEffect(Unit) { navigator.attempt { app.workspace.refresh() }; onPauseOrDispose {} }
    LaunchedEffect(current.kind) { if (onTab) navigator.attempt { app.workspace.refresh() } }
    BackHandler(backStack.size > 1) { navigator.goBack() }

    Column(Modifier.fillMaxSize().background(w.backdrop).windowInsetsPadding(WindowInsets.safeDrawing), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.weight(1f).widthIn(max = 760.dp).fillMaxWidth()) {
            stateHolder.SaveableStateProvider("${backStack.size}|$current") { Box(Modifier.fillMaxSize()) { when (current.kind) {
                "chat" -> ChatScreen(navigator, current.place)
                "project" -> ProjectScreen(navigator, current.contents[0])
                "projects" -> ProjectList(navigator)
                "new-project" -> NewProject(navigator)
                "gallery" -> Gallery(navigator)
                "artifact" -> ArtifactScreen(navigator, ArtifactPage(current.contents[0], current.contents[1]), current.contents[2], if (current.contents.size > 3) Destination("chat", current.contents.drop(3)).place else null)
                "connection" -> ConnectionScreen(navigator)
                "sandbox-test" -> SandboxTestScreen(navigator)
                "home" -> HomeScreen(navigator, current.contents.firstOrNull())
                else -> ChatList(navigator)
            } } }
            SnackbarHost(notice, Modifier.align(Alignment.BottomCenter).padding(bottom = if (onTab) 8.dp else 84.dp))
        }
        if (onTab) NavigationBar(containerColor = w.backdrop, tonalElevation = 0.dp, windowInsets = WindowInsets(0, 0, 0, 0)) { TABS.forEach { (kind, name, icon) ->
            NavigationBarItem(current.kind == kind, { navigator.main(Destination(kind)) }, { Icon(painterResource(icon), null, Modifier.size(23.dp)) }, label = { Text(tr(name)) }, colors = NavigationBarItemDefaults.colors(selectedIconColor = w.onAccent, selectedTextColor = w.ink, indicatorColor = w.accent, unselectedIconColor = w.muted, unselectedTextColor = w.muted))
        } }
    }
}

/** The first tab: start a new chat, or continue an old one. */
@Composable
private fun ChatList(p: Navigator) {
    val w = LocalAppColors.current; val contents by p.app.workspace.contents.collectAsStateWithLifecycle(); val type = MaterialTheme.typography
    var search by rememberSaveable { mutableStateOf("") }; var found by remember { mutableStateOf<List<WireSession>?>(null) }
    // Nouride searches titles and first questions; while waiting, what is already here is filtered locally.
    LaunchedEffect(search) { found = null; if (search.isBlank()) return@LaunchedEffect; delay(300); try { found = p.app.workspace.search(search) } catch (e: CancellationException) { throw e } catch (e: Exception) { p.notify(reasonOf(e, tr("The search failed."))) } }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 6.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { AppMark(); Text(p.app.appName.collectAsStateWithLifecycle().value, Modifier.weight(1f).semantics { heading() }, style = type.titleLarge); Row { ThemeButton(); LanguageButton(); AppIconButton(R.drawable.ic_connection, tr("Connection")) { p.goTo(Destination("connection")) } } }
        Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), Arrangement.spacedBy(10.dp)) {
            AppButton(tr("New chat"), Modifier.fillMaxWidth(), main = true, icon = R.drawable.ic_compose) { p.goTo(Destination.home()) }
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(w.tile).heightIn(min = 48.dp).padding(start = 16.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                AppIcon(R.drawable.ic_search, color = w.muted, iconSize = 18.dp)
                BasicTextField(search, { search = it }, Modifier.weight(1f).heightIn(min = 48.dp).testTag("search").semantics { contentDescription = tr("Search chats") }, singleLine = true, textStyle = type.bodyLarge.copy(color = w.ink), cursorBrush = SolidColor(w.accent), decorationBox = { d -> Box(contentAlignment = Alignment.CenterStart) { if (search.isEmpty()) Text(tr("Search chats"), color = w.muted, style = type.bodyLarge); d() } })
                if (search.isNotEmpty()) AppIconButton(R.drawable.ic_close, tr("Clear search")) { search = "" }
            }
        }
        val entries = found ?: if (search.isBlank()) contents.chats else contents.chats.filter { it.title.orEmpty().contains(search.trim(), true) }
        LazyColumn(Modifier.weight(1f).padding(horizontal = 8.dp).testTag("chat-list")) {
            if (entries.isEmpty()) item { if (search.isBlank() && contents.ready) EmptyState(tr("No chats yet. Start the first one with the button above.")) else Text(if (search.isBlank()) tr("Loading…") else tr("Nothing matches."), Modifier.padding(12.dp), color = w.muted, style = type.bodyMedium) }
            items(entries, key = { it.id }) { s -> PickRow(s.title ?: tr("New chat"), if (s.running) tr("Working") else listOfNotNull(contents.projectName(s.agentId), timeAgo(s.updatedAt)).joinToString(", "), seed = s.agentId.takeIf { contents.projectName(it) != null } ?: "main") { p.goTo(Destination.chat(ChatPlace.from(s))) } }
        }
    }
}

fun timeAgo(at: Long, now: Long = System.currentTimeMillis()): String {
    val m = (now - at) / 60_000
    return when { m < 1 -> tr("just now"); m < 60 -> tr("{n} minutes ago", "n" to m); m < 24 * 60 -> tr("{n} hours ago", "n" to m / 60); m < 7 * 24 * 60 -> tr("{n} days ago", "n" to m / 1440); else -> shortDate(at) }
}
