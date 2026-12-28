package ximora.app

import android.app.UiModeManager
import android.content.Context
import android.graphics.Bitmap
import android.util.Log
import android.view.View
import android.view.ViewGroup
import android.view.accessibility.AccessibilityNodeInfo
import android.webkit.WebView
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.text.TextLayoutResult
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.runner.RunWith
import org.junit.runners.Parameterized
import java.io.File

/** The real app on an emulator, talking to the fake server inside it, once per theme. Its screenshots are uploaded too. */
@OptIn(ExperimentalTestApi::class)
@RunWith(Parameterized::class)
class ScreensTest(private val theme: String) {
    companion object { @JvmStatic @Parameterized.Parameters(name = "{0}") fun themes() = listOf("light", "dark"); private const val STARTER = "Delete last month's log" }
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    /** Runs before the activity starts, so the app opens in the theme under test. */
    @get:Rule(order = 0) val device = object : ExternalResource() {
        override fun before() { forgetThemeChoice(); chooseLanguage("id"); shellCommand("cmd uimode night ${if (theme == "dark") "yes" else "no"}") }
        override fun after() { forgetThemeChoice(); shellCommand("settings put system font_scale 1.0"); shellCommand("cmd uimode night no") }
    }
    private fun forgetThemeChoice() {
        val c = instrumentation.targetContext; c.getSharedPreferences("appearance", Context.MODE_PRIVATE).edit().clear().commit()
        c.getSystemService(UiModeManager::class.java).setApplicationNightMode(UiModeManager.MODE_NIGHT_AUTO)
    }
    /** The emulator is in English. Most tests read Indonesian, so that is picked first, the way a person would. */
    private fun chooseLanguage(id: String?) { instrumentation.targetContext.getSharedPreferences("appearance", Context.MODE_PRIVATE).edit().putString("language", id).commit() }
    /** The v2 rule keeps the app's coroutines on the main thread, as on a real phone. The first one ran them on whichever thread woke them, so a chat row could redraw in the middle of a layout. */
    @get:Rule(order = 1) val app = createAndroidComposeRule<MainActivity>()

    /** What a machine can judge from one screen: touch targets, text cut off without an ellipsis, and content that leaves the sides of the screen. */
    private fun checkLayout(name: String) {
        val pxPerDp = app.density.density; val issues = mutableListOf<String>()
        fun descendants(n: SemanticsNode): List<SemanticsNode> = listOf(n) + n.children.flatMap(::descendants)
        app.onAllNodes(isRoot(), useUnmergedTree = true).fetchSemanticsNodes().forEach { root -> descendants(root).filter { it.layoutInfo.isPlaced }.forEach { n ->
            val label = descendants(n).firstNotNullOfOrNull { x -> x.config.getOrNull(SemanticsProperties.Text)?.joinToString { it.text } ?: x.config.getOrNull(SemanticsProperties.ContentDescription)?.joinToString() }?.take(40)
            val onTap = n.config.getOrNull(SemanticsActions.OnClick) != null; val bounds = n.touchBoundsInRoot; val visible = n.boundsInRoot.height > 0 && n.boundsInRoot.width > 0
            if (onTap && visible && bounds.width < 47.5 * pxPerDp) issues += "narrow ${(bounds.width / pxPerDp).toInt()}dp: $label"
            // Rows at the edge of a scrolling list may be cut off, so height is measured from their real size.
            if (onTap && visible && maxOf(bounds.height, n.size.height.toFloat()) < 47.5 * pxPerDp) issues += "short ${(bounds.height / pxPerDp).toInt()}dp: $label"
            if (onTap && visible && label == null) issues += "button without a label"
            val layouts = mutableListOf<TextLayoutResult>(); n.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(layouts)
            layouts.firstOrNull()?.let { t -> if (visible && isClipped(t) && n.config.getOrNull(SemanticsActions.SetText) == null) issues += "clipped: $label" }
        } }
        assertTrue("$name: ${issues.distinct().joinToString("; ")}", issues.isEmpty())
    }
    /** `hasVisualOverflow` also fires on pixel rounding, so this measures for itself: letters outside their box, or a line that got no room. */
    private fun isClipped(t: TextLayoutResult): Boolean {
        val last = t.lineCount - 1; if (last < 0 || (0..last).any(t::isLineEllipsized)) return false
        return t.getLineBottom(last) > t.size.height + 2 || (0..last).any { t.getLineRight(it) > t.size.width + 2 } || t.getLineEnd(last) < t.layoutInput.text.length
    }
    private fun shellCommand(p: String) = instrumentation.uiAutomation.executeShellCommand(p).use { java.io.FileInputStream(it.fileDescriptor).readBytes() }

    /** What is in front, as package and texts. A slow emulator may show "System UI isn't responding" and dim the app behind it; that one is closed here. */
    private fun frontWindow(): String {
        fun all(n: AccessibilityNodeInfo): List<AccessibilityNodeInfo> = listOf(n) + (0 until n.childCount).mapNotNull(n::getChild).flatMap(::all)
        val nodes = instrumentation.uiAutomation.rootInActiveWindow?.let(::all) ?: return "no active window"; val owner = "${nodes[0].packageName}"
        if (owner == BuildConfig.APPLICATION_ID) return owner
        nodes.firstOrNull { it.viewIdResourceName in setOf("android:id/aerr_wait", "android:id/aerr_close") }?.let { it.performAction(AccessibilityNodeInfo.ACTION_CLICK); Thread.sleep(1500) }
        return "$owner: ${nodes.mapNotNull { it.text }.joinToString(" / ").take(200)}"
    }
    private fun screenshot(): Bitmap {
        var front = frontWindow(); var tries = 1; while (front != BuildConfig.APPLICATION_ID && tries++ < 5) { Log.i("screens", "$theme: in front of the app: $front"); Thread.sleep(700); front = frontWindow() }
        lastFront = front; return instrumentation.uiAutomation.takeScreenshot().copy(Bitmap.Config.ARGB_8888, false)
    }
    private var lastFront = ""
    private fun Bitmap.region(r: Rect): IntArray? {
        val left = r.left.toInt().coerceIn(0, width); val top = r.top.toInt().coerceIn(0, height); val w = r.right.toInt().coerceAtMost(width) - left; val h = r.bottom.toInt().coerceAtMost(height) - top
        return if (w < 4 || h < 4) null else IntArray(w * h).also { getPixels(it, 0, w, left, top, w, h) }
    }
    /** Clipped to what is visible, in screen pixels, because menus and dialogs live in windows of their own. */
    private fun SemanticsNode.onScreenBounds() = boundsInRoot.translate(positionOnScreen - positionInRoot)

    /** Reads the drawn pixels, so it sees what a person sees, whatever the code meant. The limits are WCAG AA: 4.5 for text, 3 for icons. */
    private fun unreadable(name: String, picture: Bitmap): List<String> {
        val issues = mutableListOf<String>(); var checked = 0; var lowest = 21.0; var lowestLabel = ""
        fun walk(n: SemanticsNode, disabled: Boolean, visit: (SemanticsNode) -> Unit) { val off = disabled || n.config.getOrNull(SemanticsProperties.Disabled) != null; if (!off) visit(n); n.children.forEach { walk(it, off, visit) } }
        fun inside(n: SemanticsNode): Boolean = n.config.getOrNull(SemanticsProperties.IsDialog) != null || n.config.getOrNull(SemanticsProperties.IsPopup) != null || n.children.any(::inside)
        val roots = app.onAllNodes(isRoot(), useUnmergedTree = true).fetchSemanticsNodes()
        // While a menu or dialog is open, what lies behind it is dimmed or covered.
        roots.filter(::inside).ifEmpty { roots }.forEach { root -> walk(root, false) { n ->
            val text = n.config.getOrNull(SemanticsProperties.Text)?.joinToString { it.text } ?: n.config.getOrNull(SemanticsProperties.EditableText)?.text
            val label = text ?: n.config.getOrNull(SemanticsProperties.ContentDescription)?.joinToString(); val box = n.boundsInRoot; val wideEnough = box.width >= minOf(n.size.width * .6f, 120 * app.density.density)
            if (!label.isNullOrBlank() && n.layoutInfo.isPlaced && wideEnough && box.height >= n.size.height * .6f) picture.region(n.onScreenBounds())?.let { pixels ->
                val ratio = drawnContrast(pixels); checked++; if (ratio < lowest) { lowest = ratio; lowestLabel = label.take(40) }
                if (ratio < if (text != null) 4.5 else 3.0) issues += "unreadable %.1f: %s".format(ratio, label.take(40))
            }
        } }
        Log.i("screens", "%s %s: %d texts and icons, lowest contrast %.1f (%s)".format(theme, name, checked, lowest, lowestLabel))
        return issues.distinct() + listOfNotNull("nothing was checked".takeIf { checked == 0 })
    }

    private fun capture(name: String) {
        app.waitForIdle(); Thread.sleep(700); checkLayout(name)
        // An answer that is still arriving can move the text between the measuring and the picture, so a finding has to last.
        var picture = screenshot(); var issues = unreadable(name, picture); var tries = 1
        while (issues.isNotEmpty() && tries++ < 3) { Thread.sleep(1000); app.waitForIdle(); picture = screenshot(); issues = unreadable(name, picture) }
        InstrumentationRegistry.getArguments().getString("additionalTestOutputDir")?.let { folder -> File(folder, "$theme-$name.png").apply { parentFile?.mkdirs() }.outputStream().use { picture.compress(Bitmap.CompressFormat.PNG, 100, it) } }
        assertTrue("$theme $name, in front: $lastFront: ${issues.joinToString("; ")}", issues.isEmpty())
    }
    private fun webViewSize(): String {
        fun find(v: View): WebView? = v as? WebView ?: (v as? ViewGroup)?.let { g -> (0 until g.childCount).firstNotNullOfOrNull { find(g.getChildAt(it)) } }
        var size = "no WebView"; app.runOnUiThread { find(app.activity.window.decorView)?.let { size = "WebView ${it.width}x${it.height}, page height ${it.contentHeight}, shown ${it.isShown}" } }; return size
    }
    /** The page inside the WebView follows the phone's theme too, and its text can be read. */
    private fun checkArtifactPage(dark: Boolean = theme == "dark") {
        val picture = screenshot(); val pixels = picture.region(app.onNodeWithTag("artifact").fetchSemanticsNode().onScreenBounds())!!
        val backdrop = luminance(backgroundOf(pixels)); val ratio = drawnContrast(pixels, .005)
        Log.i("screens", "%s artifact page: background %.2f, contrast %.1f".format(theme, backdrop, ratio))
        assertTrue("$theme artifact page: background $backdrop, contrast $ratio, ${webViewSize()}", (backdrop < .2) == dark && ratio >= 4.5)
    }
    private fun textsIn(n: SemanticsNode): List<String> = n.config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text } + n.children.flatMap(::textsIn)
    private fun onScreen() = app.onAllNodes(isRoot(), useUnmergedTree = true).fetchSemanticsNodes().flatMap(::textsIn)
    private fun waitForText(text: String, ms: Long = 20_000) = try { app.waitUntilAtLeastOneExists(hasText(text, substring = true), ms) } catch (e: androidx.compose.ui.test.ComposeTimeoutException) { throw AssertionError("no \"$text\" on screen: ${onScreen()}", e) }
    /** The newest thing has to be fully on screen without scrolling, also with the keyboard open. */
    private fun waitUntilWhole(text: String) {
        var seen = ""; try { app.waitUntil(10_000) { app.onAllNodes(hasText(text) and hasClickAction()).fetchSemanticsNodes().firstOrNull()?.let { n -> val list = app.onNodeWithTag("chat-body").fetchSemanticsNode().boundsInRoot; seen = "visible ${n.boundsInRoot}, size ${n.size}, list $list"; n.boundsInRoot.height >= n.size.height - 1 } == true } }
        catch (e: androidx.compose.ui.test.ComposeTimeoutException) { throw AssertionError("\"$text\" is partly hidden: $seen", e) }
    }
    private fun tapText(text: String) { app.waitUntilAtLeastOneExists(hasText(text, substring = true) and hasClickAction(), 15_000); app.onAllNodes(hasText(text, substring = true) and hasClickAction()).onFirst().performClick() }
    private fun tapIcon(name: String) { app.waitUntilAtLeastOneExists(hasContentDescription(name), 10_000); app.onAllNodes(hasContentDescription(name)).onFirst().performClick() }
    private fun sendMessage(text: String) { app.onNodeWithTag("message-input").performTextInput(text); tapIcon("Kirim") }
    private fun tab(name: String) { app.waitUntilAtLeastOneExists(hasText(name) and isSelectable(), 10_000); app.onNode(hasText(name) and isSelectable()).performClick() }

    private fun isDark(): Boolean { val picture = screenshot(); return luminance(backgroundOf(picture.region(Rect(0f, 0f, picture.width.toFloat(), picture.height.toFloat()))!!)) < .2 }
    private fun waitForDark(dark: Boolean, step: String) { var tries = 0; while ({ app.waitForIdle(); isDark() }() != dark && tries++ < 10) Thread.sleep(700); assertTrue("$theme, $step: dark should be $dark, in front: $lastFront", isDark() == dark) }
    @Test fun themeFollowsThePhone() { waitForText("Beda RAM dan swap"); waitForDark(theme == "dark", "at start") }
    /** Picks the opposite of the phone's theme, then goes back to following the phone. */
    @Test fun themeButton() {
        val dark = theme == "dark"; waitForText("Beda RAM dan swap"); tapIcon("Mode tampilan"); waitForText("Ikut HP"); capture("16-theme-menu")
        tapText(if (dark) "Terang" else "Gelap"); waitForDark(!dark, "after choosing"); waitForText("Beda RAM dan swap"); capture("16-other-theme")
        tab("Artifacts"); waitForText("Menu warung"); capture("16-other-theme-gallery"); tapText("Menu warung"); app.waitUntilDoesNotExist(hasText("halamannya", substring = true, ignoreCase = true), 30_000); Thread.sleep(3000); app.waitForIdle(); checkArtifactPage(!dark)
        val saved = File(instrumentation.targetContext.dataDir, "shared_prefs/appearance.xml").readText(); assertTrue("on disk: $saved", (if (dark) "Light" else "Dark") in saved)
        app.activityRule.scenario.recreate(); waitForDark(!dark, "after the screen is rebuilt"); tapIcon("Kembali"); tab("Obrolan"); waitForText("Beda RAM dan swap")
        tapIcon("Mode tampilan"); waitForText("Ikut HP"); tapText("Ikut HP"); waitForDark(dark, "after following the phone again")
    }
    /** Texts and labels that the app itself put on screen in the other language. Chats, projects and pages are someone's content. */
    private fun checkLanguage(language: String, screen: String) {
        fun labels(n: SemanticsNode): List<String> = n.config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text } + n.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty() + n.children.flatMap(::labels)
        val words = org.json.JSONObject(instrumentation.targetContext.assets.open("id.json").use { it.readBytes().decodeToString() }); val pairs = words.keys().asSequence().map { it to words.getString(it) }.filter { (en, id) -> en != id && !Regex("^\\{(?!n\\})|^Menu ").containsMatchIn(id) }.toList()
        fun matcher(texts: List<String>) = Regex(texts.joinToString("|") { t -> t.split(Regex("\\{\\w+\\}")).joinToString(".+") { Regex.escape(it) } })
        val english = matcher(pairs.map { it.first }); val indonesian = matcher(pairs.map { it.second })
        app.waitForIdle(); val all = app.onAllNodes(isRoot(), useUnmergedTree = true).fetchSemanticsNodes().flatMap(::labels); val (own, other) = if (language == "en") english to indonesian else indonesian to english
        assertTrue("nothing in $language on $screen: $all", all.any(own::matches))
        // Sent as a message, the starter names its chat. From then on it is the person's own words, on every screen but the one that offers it.
        val wrong = all.filter { other.matches(it) && !own.matches(it) && (it != STARTER || screen == "new chat") }; assertTrue("$screen in $language still shows $wrong", wrong.isEmpty())
    }
    /** Switches on the spot, stays after the screen is rebuilt, and every screen follows. */
    @Test fun languageButton() {
        waitForText("Beda RAM dan swap"); checkLanguage("id", "chats"); tapIcon("Bahasa"); waitForText("Ikut HP"); capture("40-language-menu"); tapText("English")
        waitForText("New chat"); waitForText("days ago"); checkLanguage("en", "chats"); capture("41-english-chats"); app.activityRule.scenario.recreate(); waitForText("New chat")
        tab("Projects"); waitForText("Warung Mbok Sri"); checkLanguage("en", "projects"); tapText("Warung Mbok Sri"); waitForText("New chat in this project"); waitForText("Menu warung"); waitForText("Kamu bantu urus"); checkLanguage("en", "project"); capture("42-english-project")
        tapIcon("Back"); tapIcon("Create project"); waitForText("May run commands"); checkLanguage("en", "new project"); capture("43-english-new-project"); tapIcon("Back"); tab("Artifacts"); waitForText("Kosakata minggu 1"); checkLanguage("en", "gallery"); capture("44-english-gallery")
        tab("Chats"); tapText("New chat"); waitForText("Where shall we start?"); checkLanguage("en", "new chat"); capture("45-english-new-chat"); app.onAllNodes(hasText(STARTER) and hasClickAction()).onFirst().performScrollTo().performClick()
        waitForText("Wants to run a command"); waitUntilWhole("Just once"); checkLanguage("en", "approval"); capture("46-english-approval"); tapText("Just once"); waitForText("The November log is deleted"); waitForText(" step"); checkLanguage("en", "answered")
        tapIcon("Back"); tapIcon("Connection"); waitForText("A practice server"); checkLanguage("en", "connection"); capture("47-english-connection"); tapIcon("Back"); tapIcon("Language"); waitForText("Follow phone"); tapText("Indonesia"); waitForText("Obrolan baru"); checkLanguage("id", "chats again")
    }
    /** Without a choice, the brand's own setting counts, and otherwise the phone's language, which is English here. */
    @Test fun firstLanguage() {
        chooseLanguage(null); app.activityRule.scenario.recreate(); waitForText("Beda RAM dan swap"); val indonesian = BuildConfig.FLAVOR == "paimon"
        waitForText(if (indonesian) "Obrolan baru" else "New chat"); checkLanguage(if (indonesian) "id" else "en", "the first screen")
        tapIcon(if (indonesian) "Bahasa" else "Language"); tapText(if (indonesian) "Ikut HP" else "Follow phone"); waitForText("New chat"); checkLanguage("en", "following the phone")
    }
    /** Each brand is an app of its own, with its own name on the first screen. */
    @Test fun brandName() { waitForText("Beda RAM dan swap"); waitForText(app.activity.getString(R.string.app_name)); assertTrue(instrumentation.targetContext.packageName, instrumentation.targetContext.packageName == BuildConfig.APPLICATION_ID) }
    @Test fun chatArtifactAndApproval() {
        waitForText("Beda RAM dan swap"); capture("01-chats"); tapText("Obrolan baru"); waitForText("Mulai dari mana?"); capture("02-new-chat")
        sendMessage("tolong bikin kalkulator"); waitForText("Kalkulator patungannya jadi"); capture("03-chat"); tapText("langkah"); capture("03-steps")
        tapText("Patungan"); app.waitUntilDoesNotExist(hasText("halamannya", substring = true, ignoreCase = true), 30_000); Thread.sleep(3000); app.waitForIdle(); capture("04-artifact"); checkArtifactPage(); tapIcon("Kembali"); waitForText("Kalkulator patungannya jadi")
        sendMessage("hapus log lama"); waitForText("rm -r logs/2026-11"); waitUntilWhole("Sekali ini"); capture("05-approval"); tapText("Sekali ini"); waitForText("sudah dihapus"); capture("06-approval-answered")
        tapIcon("Kembali"); waitForText("Beda RAM dan swap"); app.onNodeWithTag("search").performTextInput("swap"); app.waitUntilDoesNotExist(hasText("Kosakata minggu pertama"), 10_000); capture("07-search")
    }
    /** The heading of a new chat is the agent's own greeting, in its own language, and neutral when it has none. */
    @Test fun agentGreeting() {
        waitForText("Beda RAM dan swap"); tapText("Obrolan baru"); waitForText("Mulai dari mana?"); tapText("Tanpa proyek"); waitForText("Dijawab agent utama"); tapText("Warung Mbok Sri"); waitForText("Mau bikin apa buat warung hari ini?"); capture("48-agent-greeting")
        tapText("Warung Mbok Sri"); tapText("Belajar Korea"); waitForText("Mulai dari mana?")
    }
    @Test fun menusAndDialogs() {
        waitForText("Beda RAM dan swap"); tapText("Obrolan baru"); waitForText("Mulai dari mana?"); tapText("Tanpa proyek"); waitForText("Dijawab agent utama"); capture("08-project-menu")
        tapText("Belajar Korea"); app.onNodeWithTag("message-input").performTextInput("draf"); capture("08-draft"); tapIcon("Kembali")
        tapText("Beda RAM dan swap"); tapIcon("Pilihan lain"); waitForText("Hapus obrolan"); capture("09-chat-menu"); tapText("Hapus obrolan"); waitForText("Hapus obrolan ini?"); capture("09-delete-dialog"); tapText("Batal")
    }
    /** The practice server also holds an agent that wasn't made here, and chats in Telegram. None of them may show. */
    @Test fun otherAgentsStayOut() {
        fun none(screen: String) { app.waitForIdle(); onScreen().filter { "ustaka" in it || "Telegram" in it }.let { assertTrue("$screen shows $it", it.isEmpty()) } }
        waitForText("Beda RAM dan swap"); none("chats"); app.onNodeWithTag("search").performTextInput("soto"); Thread.sleep(1500); none("search"); tab("Proyek"); waitForText("Belajar Korea"); none("projects"); tab("Artifacts"); waitForText("Kosakata minggu 1"); none("gallery")
        tab("Obrolan"); tapText("Obrolan baru"); waitForText("Mulai dari mana?"); tapText("Tanpa proyek"); waitForText("Belajar Korea"); none("project menu")
    }
    @Test fun projectsAndGallery() {
        tab("Proyek"); waitForText("Warung Mbok Sri"); capture("10-projects"); tapText("Warung Mbok Sri"); waitForText("Obrolan baru di proyek ini"); waitForText("Menu warung"); waitForText("Kamu bantu urus"); capture("11-project")
        app.onNode(hasText("Ubah") and hasClickAction()).performScrollTo(); capture("11-project-lower"); tapText("Ubah"); app.onNodeWithTag("edit-instructions").performScrollTo(); capture("11-project-editing")
        tapIcon("Kembali"); tapIcon("Bikin proyek"); capture("12-new-project-empty"); app.onNodeWithTag("project-name").performTextInput("Skripsi"); app.onNodeWithTag("project-instructions").performTextInput("Jawab ringkas."); capture("12-new-project-filled")
        app.onAllNodes(hasText("Bikin proyek") and hasClickAction()).onFirst().performScrollTo().performClick(); waitForText("Belum ada obrolan di sini"); capture("12-new-project")
        tapIcon("Kembali"); tab("Artifacts"); waitForText("Kosakata minggu 1"); capture("13-gallery"); tapText("Harga"); waitForText("Nasi rames, komplit"); capture("14-table")
        tapIcon("Kembali"); tapText("Kosakata"); waitForText("terima kasih"); capture("15-document")
    }
    @Test fun artifactSandbox() { tapIcon("Sambungan"); waitForText("Server tiruan di HP ini"); capture("20-connection"); tapText("Tes kurungan artifact"); app.waitUntilAtLeastOneExists(hasText("Semua 13 tes lulus", substring = true) or hasText("tes gagal", substring = true), 90_000)
        val failures = app.onAllNodes(hasText("Gagal: ", substring = true)).fetchSemanticsNodes().map { it.config.getOrNull(SemanticsProperties.Text)?.joinToString { t -> t.text } }
        assertTrue("sandbox: $failures", failures.isEmpty()); capture("21-sandbox") }
    /** 1.6x system text, the setting most likely to push a button off screen. */
    @Test fun largeText() {
        shellCommand("settings put system font_scale 1.6"); Thread.sleep(2500)
        waitForText("Cari obrolan")
        // Chats that earlier tests started may push the sample ones below the screen at this size, so any loaded chat will do.
        app.waitUntilAtLeastOneExists(hasText("baru saja", substring = true) or hasText("lalu", substring = true), 20_000); capture("30-large-chats"); tapText("Obrolan baru"); waitForText("Mulai dari mana?"); capture("31-large-new-chat")
        sendMessage("hapus log lama"); waitForText("rm -r logs/2026-11"); capture("32-large-approval"); tapIcon("Kembali"); tab("Proyek"); tapText("Warung Mbok Sri"); waitForText("Menu warung"); capture("33-large-project")
        tapIcon("Kembali"); tab("Artifacts"); waitForText("Kosakata minggu 1"); capture("34-large-gallery")
        tab("Obrolan"); tapIcon("Bahasa"); tapText("English"); waitForText("New chat"); capture("35-large-english"); tapText("New chat"); waitForText("Where shall we start?"); capture("36-large-english-new-chat")
    }
}
