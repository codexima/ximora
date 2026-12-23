package id.paimon.app

import android.graphics.Bitmap
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Rule
import org.junit.Test
import java.io.File

/** App sungguhan di emulator, ke server tiruan di dalamnya. Tangkapan layarnya ikut diunggah. */
@OptIn(ExperimentalTestApi::class)
class LayarTes {
    @get:Rule val app = createAndroidComposeRule<Utama>()
    private val alat = InstrumentationRegistry.getInstrumentation()

    private fun potret(nama: String) {
        app.waitForIdle(); Thread.sleep(700)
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
    @Test fun kurunganArtifact() { ikon("Sambungan"); ada("Server tiruan di HP ini"); potret("20-sambungan"); ketuk("Tes kurungan artifact"); ada("Semua 13 tes lulus", 60_000); potret("21-kurungan") }
}
