package id.paimon.app.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import id.paimon.app.R

/** Nilainya dari `shared/colors.json`, sama dengan `styles.css` di web. `shared/check.mjs` menjaganya. */
@Immutable
class PaimonColors(private val gelap: Boolean) {
    private fun warna(terang: Long, malam: Long) = Color(0xFF000000 or (if (gelap) malam else terang))
    val latar = warna(0xffffff, 0x0c2224)
    val tinta = warna(0x10282a, 0xe6f0ee)
    val redup = warna(0x4d6866, 0x9bb5b2)
    val garis = warna(0xd8e3e1, 0x234447)
    val petak = warna(0xeaf3f1, 0x15363a)
    val angkat = warna(0xffffff, 0x12302f)
    val aksen = warna(0xc02a58, 0xff8fab)
    val diAksen = warna(0xffffff, 0x33061a)
    val laci = warna(0x0f3d42, 0x071718)
    val laciTinta = warna(0xe3f1ef, 0xe3f1ef)
    val laciRedup = warna(0x9fc1bd, 0x9fc1bd)
    val laciPilih = warna(0x1d5359, 0x143033)
}

val LocalPaimonColors = staticCompositionLocalOf { PaimonColors(false) }

@OptIn(ExperimentalTextApi::class)
private val Jakarta = FontFamily(listOf(400, 500, 600, 700).map { Font(R.font.jakarta, FontWeight(it), variationSettings = FontVariation.Settings(FontVariation.weight(it))) })

private fun huruf(ukuran: Int, baris: Int, tebal: Int = 400) = TextStyle(fontFamily = Jakarta, fontSize = ukuran.sp, lineHeight = baris.sp, fontWeight = FontWeight(tebal), letterSpacing = if (ukuran >= 24) (-0.02).em else 0.em)

@Composable
fun PaimonTheme(isi: @Composable () -> Unit) {
    val gelap = isSystemInDarkTheme(); val w = remember(gelap) { PaimonColors(gelap) }
    val dasar = if (gelap) darkColorScheme() else lightColorScheme()
    val skema = dasar.copy(
        primary = w.aksen, onPrimary = w.diAksen, background = w.latar, onBackground = w.tinta, surface = w.latar, onSurface = w.tinta, onSurfaceVariant = w.redup, surfaceVariant = w.petak,
        surfaceContainer = w.angkat, surfaceContainerHigh = w.angkat, surfaceContainerHighest = w.petak, surfaceContainerLow = w.angkat, secondaryContainer = w.petak, onSecondaryContainer = w.tinta, outline = w.redup, outlineVariant = w.garis, error = w.aksen, onError = w.diAksen,
    )
    val tulisan = Typography(
        headlineMedium = huruf(28, 34, 700), titleLarge = huruf(20, 26, 700), titleMedium = huruf(17, 24, 600), titleSmall = huruf(15, 20, 600),
        bodyLarge = huruf(16, 25), bodyMedium = huruf(15, 22), bodySmall = huruf(13, 18), labelLarge = huruf(15, 20, 600), labelMedium = huruf(13, 18, 600), labelSmall = huruf(12, 16, 500),
    )
    CompositionLocalProvider(LocalPaimonColors provides w) { MaterialTheme(colorScheme = skema, typography = tulisan, content = isi) }
}
