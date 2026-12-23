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

/** App sungguhan di emulator, ke server tiruan di dalamnya. Tangkapan layarnya ikut diunggah. */
@OptIn(ExperimentalTestApi::class)
class ScreensTest {
    @get:Rule val app = createAndroidComposeRule<MainActivity>()
    private val alat = InstrumentationRegistry.getInstrumentation()

    /** Yang bisa dinilai mesin dari satu layar: sasaran sentuh, teks yang terpotong tanpa titik-titik, dan isi yang keluar dari sisi layar. */
    private fun periksa(nama: String) {
        val rapat = app.density.density; val keluhan = mutableListOf<String>()
        fun semua(n: SemanticsNode): List<SemanticsNode> = listOf(n) + n.children.flatMap(::semua)
        app.onAllNodes(isRoot(), useUnmergedTree = true).fetchSemanticsNodes().forEach { akar -> semua(akar).filter { it.layoutInfo.isPlaced }.forEach { n ->
            val label = semua(n).firstNotNullOfOrNull { x -> x.config.getOrNull(SemanticsProperties.Text)?.joinToString { it.text } ?: x.config.getOrNull(SemanticsProperties.ContentDescription)?.joinToString() }?.take(40)
            val klik = n.config.getOrNull(SemanticsActions.OnClick) != null; val s = n.touchBoundsInRoot; val terlihat = n.boundsInRoot.height > 0 && n.boundsInRoot.width > 0
            if (klik && terlihat && s.width < 47.5 * rapat) keluhan += "sempit ${(s.width / rapat).toInt()}dp: $label"
            // Baris di tepi daftar yang bisa digeser boleh terpotong, jadi tingginya diukur dari ukuran aslinya.
            if (klik && terlihat && maxOf(s.height, n.size.height.toFloat()) < 47.5 * rapat) keluhan += "pendek ${(s.height / rapat).toInt()}dp: $label"
            if (klik && terlihat && label == null) keluhan += "tombol tanpa label"
            val tata = mutableListOf<TextLayoutResult>(); n.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(tata)
            tata.firstOrNull()?.let { t -> if (terlihat && terpotong(t) && n.config.getOrNull(SemanticsActions.SetText) == null) keluhan += "terpotong: $label" }
        } }
        assertTrue("$nama: ${keluhan.distinct().joinToString("; ")}", keluhan.isEmpty())
    }
    /** `hasVisualOverflow` ikut menyala karena pembulatan piksel, jadi diukur sendiri: ada huruf yang keluar dari kotaknya, atau baris yang tidak kebagian tempat. */
    private fun terpotong(t: TextLayoutResult): Boolean {
        val akhir = t.lineCount - 1; if (akhir < 0 || (0..akhir).any(t::isLineEllipsized)) return false
        return t.getLineBottom(akhir) > t.size.height + 2 || (0..akhir).any { t.getLineRight(it) > t.size.width + 2 } || t.getLineEnd(akhir) < t.layoutInput.text.length
    }
    private fun perintah(p: String) = alat.uiAutomation.executeShellCommand(p).use { java.io.FileInputStream(it.fileDescriptor).readBytes() }
    @After fun pulihkan() { perintah("settings put system font_scale 1.0"); perintah("cmd uimode night no") }

    private fun potret(nama: String) {
        app.waitForIdle(); Thread.sleep(700); periksa(nama)
        val folder = InstrumentationRegistry.getArguments().getString("additionalTestOutputDir") ?: return
        File(folder, "$nama.png").apply { parentFile?.mkdirs() }.outputStream().use { alat.uiAutomation.takeScreenshot().compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
    private fun ada(teks: String, ms: Long = 20_000) = app.waitUntilAtLeastOneExists(hasText(teks, substring = true), ms)
    private fun ketuk(teks: String) { app.waitUntilAtLeastOneExists(hasText(teks, substring = true) and hasClickAction(), 15_000); app.onAllNodes(hasText(teks, substring = true) and hasClickAction()).onFirst().performClick() }
    private fun ikon(nama: String) { app.waitUntilAtLeastOneExists(hasContentDescription(nama), 10_000); app.onAllNodes(hasContentDescription(nama)).onFirst().performClick() }
    private fun tulis(teks: String) { app.onNodeWithTag("kotak-pesan").performTextInput(teks); ikon("Kirim") }
    private fun tab(nama: String) { app.waitUntilAtLeastOneExists(hasText(nama) and isSelectable(), 10_000); app.onNode(hasText(nama) and isSelectable()).performClick() }

    @Test fun obrolanArtifactDanIzin() {
        ada("Beda RAM dan swap"); potret("01-obrolan-semua"); ketuk("Obrolan baru"); ada("Bismillah"); potret("02-obrolan-baru")
        tulis("tolong bikin kalkulator"); ada("Kalkulator patungannya jadi"); potret("03-obrolan")
        ketuk("Patungan"); Thread.sleep(3000); potret("04-artifact"); ikon("Kembali"); ada("Kalkulator patungannya jadi")
        tulis("hapus log lama"); ada("rm -r logs/2026-11"); potret("05-izin"); ketuk("Sekali ini"); ada("sudah dihapus"); potret("06-izin-dijawab")
        ikon("Kembali"); ada("Beda RAM dan swap"); app.onNodeWithTag("cari").performTextInput("swap"); app.waitUntilDoesNotExist(hasText("Kosakata minggu pertama"), 10_000); potret("07-cari")
    }
    @Test fun proyekDanGaleri() {
        tab("Proyek"); ada("Warung Mbok Sri"); potret("10-proyek"); ketuk("Warung Mbok Sri"); ada("Obrolan baru di proyek ini"); ada("Menu warung"); potret("11-isi-proyek")
        ikon("Kembali"); ikon("Bikin proyek"); app.onNodeWithTag("nama-proyek").performTextInput("Skripsi"); app.onNodeWithTag("instruksi-proyek").performTextInput("Jawab ringkas.")
        app.onAllNodes(hasText("Bikin proyek") and hasClickAction()).onFirst().performScrollTo().performClick(); ada("Belum ada obrolan di sini"); potret("12-proyek-baru")
        ikon("Kembali"); tab("Artifacts"); ada("Kosakata minggu 1"); potret("13-galeri"); ketuk("Harga"); ada("Nasi rames, komplit"); potret("14-tabel")
        ikon("Kembali"); ketuk("Kosakata"); ada("terima kasih"); potret("15-tulisan")
    }
    @Test fun kurunganArtifact() { ikon("Sambungan"); ada("Server tiruan di HP ini"); potret("20-sambungan"); ketuk("Tes kurungan artifact"); app.waitUntilAtLeastOneExists(hasText("Semua 13 tes lulus", substring = true) or hasText("tes gagal", substring = true), 90_000)
        val gagal = app.onAllNodes(hasText("Gagal: ", substring = true)).fetchSemanticsNodes().map { it.config.getOrNull(SemanticsProperties.Text)?.joinToString { t -> t.text } }
        assertTrue("kurungan: $gagal", gagal.isEmpty()); potret("21-kurungan") }
    /** Layar gelap dengan huruf sistem 1,6 kali, setelan yang paling gampang bikin tombol terdorong keluar. */
    @Test fun gelapDanHurufBesar() {
        perintah("settings put system font_scale 1.6"); perintah("cmd uimode night yes"); Thread.sleep(2500)
        ada("Beda RAM dan swap"); potret("30-besar-obrolan-semua"); ketuk("Obrolan baru"); ada("Bismillah"); potret("31-besar-obrolan-baru")
        tulis("hapus log lama"); ada("rm -r logs/2026-11"); potret("32-besar-izin"); ikon("Kembali"); tab("Proyek"); ketuk("Warung Mbok Sri"); ada("Menu warung"); potret("33-besar-proyek")
        ikon("Kembali"); tab("Artifacts"); ada("Kosakata minggu 1"); potret("34-besar-galeri")
    }
}
