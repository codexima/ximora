package id.paimon.app

import android.graphics.Bitmap
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.text.TextLayoutResult
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.io.File

/** The real app on an emulator, talking to the fake server inside it. Its screenshots are uploaded too. */
@OptIn(ExperimentalTestApi::class)
class ScreensTest {
    @get:Rule val app = createAndroidComposeRule<MainActivity>()
    private val instrumentation = InstrumentationRegistry.getInstrumentation()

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
    @After fun restoreDevice() { shellCommand("settings put system font_scale 1.0"); shellCommand("cmd uimode night no") }

    private fun capture(name: String) {
        app.waitForIdle(); Thread.sleep(700); checkLayout(name)
        val folder = InstrumentationRegistry.getArguments().getString("additionalTestOutputDir") ?: return
        File(folder, "$name.png").apply { parentFile?.mkdirs() }.outputStream().use { instrumentation.uiAutomation.takeScreenshot().compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
    private fun textsIn(n: SemanticsNode): List<String> = n.config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text } + n.children.flatMap(::textsIn)
    private fun onScreen() = app.onAllNodes(isRoot(), useUnmergedTree = true).fetchSemanticsNodes().flatMap(::textsIn)
    private fun waitForText(text: String, ms: Long = 20_000) = try { app.waitUntilAtLeastOneExists(hasText(text, substring = true), ms) } catch (e: androidx.compose.ui.test.ComposeTimeoutException) { throw AssertionError("no \"$text\" on screen: ${onScreen()}", e) }
    private fun tapText(text: String) { app.waitUntilAtLeastOneExists(hasText(text, substring = true) and hasClickAction(), 15_000); app.onAllNodes(hasText(text, substring = true) and hasClickAction()).onFirst().performClick() }
    private fun tapIcon(name: String) { app.waitUntilAtLeastOneExists(hasContentDescription(name), 10_000); app.onAllNodes(hasContentDescription(name)).onFirst().performClick() }
    private fun sendMessage(text: String) { app.onNodeWithTag("message-input").performTextInput(text); tapIcon("Kirim") }
    private fun tab(name: String) { app.waitUntilAtLeastOneExists(hasText(name) and isSelectable(), 10_000); app.onNode(hasText(name) and isSelectable()).performClick() }

    @Test fun chatArtifactAndApproval() {
        waitForText("Beda RAM dan swap"); capture("01-chats"); tapText("Obrolan baru"); waitForText("Bismillah"); capture("02-new-chat")
        sendMessage("tolong bikin kalkulator"); waitForText("Kalkulator patungannya jadi"); capture("03-chat")
        tapText("Patungan"); Thread.sleep(3000); capture("04-artifact"); tapIcon("Kembali"); waitForText("Kalkulator patungannya jadi")
        sendMessage("hapus log lama"); waitForText("rm -r logs/2026-11"); capture("05-approval"); tapText("Sekali ini"); waitForText("sudah dihapus"); capture("06-approval-answered")
        tapIcon("Kembali"); waitForText("Beda RAM dan swap"); app.onNodeWithTag("search").performTextInput("swap"); app.waitUntilDoesNotExist(hasText("Kosakata minggu pertama"), 10_000); capture("07-search")
    }
    @Test fun projectsAndGallery() {
        tab("Proyek"); waitForText("Warung Mbok Sri"); capture("10-projects"); tapText("Warung Mbok Sri"); waitForText("Obrolan baru di proyek ini"); waitForText("Menu warung"); capture("11-project")
        tapIcon("Kembali"); tapIcon("Bikin proyek"); app.onNodeWithTag("project-name").performTextInput("Skripsi"); app.onNodeWithTag("project-instructions").performTextInput("Jawab ringkas.")
        app.onAllNodes(hasText("Bikin proyek") and hasClickAction()).onFirst().performScrollTo().performClick(); waitForText("Belum ada obrolan di sini"); capture("12-new-project")
        tapIcon("Kembali"); tab("Artifacts"); waitForText("Kosakata minggu 1"); capture("13-gallery"); tapText("Harga"); waitForText("Nasi rames, komplit"); capture("14-table")
        tapIcon("Kembali"); tapText("Kosakata"); waitForText("terima kasih"); capture("15-document")
    }
    @Test fun artifactSandbox() { tapIcon("Sambungan"); waitForText("Server tiruan di HP ini"); capture("20-connection"); tapText("Tes kurungan artifact"); app.waitUntilAtLeastOneExists(hasText("Semua 13 tes lulus", substring = true) or hasText("tes gagal", substring = true), 90_000)
        val failures = app.onAllNodes(hasText("Gagal: ", substring = true)).fetchSemanticsNodes().map { it.config.getOrNull(SemanticsProperties.Text)?.joinToString { t -> t.text } }
        assertTrue("sandbox: $failures", failures.isEmpty()); capture("21-sandbox") }
    /** Dark theme with 1.6x system text, the setting most likely to push a button off screen. */
    @Test fun darkThemeAndLargeText() {
        shellCommand("settings put system font_scale 1.6"); shellCommand("cmd uimode night yes"); Thread.sleep(2500)
        waitForText("Beda RAM dan swap"); capture("30-large-chats"); tapText("Obrolan baru"); waitForText("Bismillah"); capture("31-large-new-chat")
        sendMessage("hapus log lama"); waitForText("rm -r logs/2026-11"); capture("32-large-approval"); tapIcon("Kembali"); tab("Proyek"); tapText("Warung Mbok Sri"); waitForText("Menu warung"); capture("33-large-project")
        tapIcon("Kembali"); tab("Artifacts"); waitForText("Kosakata minggu 1"); capture("34-large-gallery")
    }
}
