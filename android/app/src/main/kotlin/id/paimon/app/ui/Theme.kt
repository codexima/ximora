package id.paimon.app.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.LocalContentColor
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

/** Values come from `shared/colors.json`, the same as `styles.css` on the web. `shared/check.mjs` guards that. */
@Immutable
class PaimonColors(val dark: Boolean) {
    private fun color(day: Long, night: Long) = Color(0xFF000000 or (if (dark) night else day))
    val backdrop = color(0xffffff, 0x0a1a24)
    val ink = color(0x0b2233, 0xe4f1f8)
    val muted = color(0x45606f, 0x9bb6c4)
    val hairline = color(0xcfdfe9, 0x21404f)
    val tile = color(0xe6f3fb, 0x12303f)
    val raised = color(0xffffff, 0x102734)
    val accent = color(0x0a6591, 0x7fcdf5)
    val onAccent = color(0xffffff, 0x06293c)
    val danger = color(0xb3202e, 0xff9ea3)
    val roof = color(0xc41e4a, 0xff8fa3)
    val drawer = color(0xb9def5, 0x0f3247)
    val drawerInk = color(0x0b2a40, 0xe0f2fc)
    val drawerMuted = color(0x35586e, 0xa5c8da)
    val drawerSelected = color(0xdcf0fc, 0x1c4a64)
}

val LocalPaimonColors = staticCompositionLocalOf { PaimonColors(false) }

@OptIn(ExperimentalTextApi::class)
private val Jakarta = FontFamily(listOf(400, 500, 600, 700).map { Font(R.font.jakarta, FontWeight(it), variationSettings = FontVariation.Settings(FontVariation.weight(it))) })

private fun textStyleOf(sizeSp: Int, lineSp: Int, boldness: Int = 400) = TextStyle(fontFamily = Jakarta, fontSize = sizeSp.sp, lineHeight = lineSp.sp, fontWeight = FontWeight(boldness), letterSpacing = if (sizeSp >= 24) (-0.02).em else 0.em)

@Composable
fun PaimonTheme(contents: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme(); val w = remember(dark) { PaimonColors(dark) }
    val baseline = if (dark) darkColorScheme() else lightColorScheme()
    val palette = baseline.copy(
        primary = w.accent, onPrimary = w.onAccent, background = w.backdrop, onBackground = w.ink, surface = w.backdrop, onSurface = w.ink, onSurfaceVariant = w.muted, surfaceVariant = w.tile,
        surfaceContainer = w.raised, surfaceContainerHigh = w.raised, surfaceContainerHighest = w.tile, surfaceContainerLow = w.raised, secondaryContainer = w.tile, onSecondaryContainer = w.ink, outline = w.muted, outlineVariant = w.hairline, error = w.danger, onError = w.backdrop,
    )
    val typeScale = Typography(
        headlineMedium = textStyleOf(28, 34, 700), titleLarge = textStyleOf(20, 26, 700), titleMedium = textStyleOf(17, 24, 600), titleSmall = textStyleOf(15, 20, 600),
        bodyLarge = textStyleOf(16, 25), bodyMedium = textStyleOf(15, 22), bodySmall = textStyleOf(13, 18), labelLarge = textStyleOf(15, 20, 600), labelMedium = textStyleOf(13, 18, 600), labelSmall = textStyleOf(12, 16, 500),
    )
    // MaterialTheme does not set the content color, only a Surface does. Without this, text with no color of its own is black in both modes.
    CompositionLocalProvider(LocalPaimonColors provides w, LocalContentColor provides w.ink) { MaterialTheme(colorScheme = palette, typography = typeScale, content = contents) }
}
