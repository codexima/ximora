package id.paimon.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp

sealed interface Blok {
    data class Judul(val tingkat: Int, val teks: String) : Blok
    data class Paragraf(val teks: String) : Blok
    data class Butir(val tanda: String, val dalam: Int, val teks: String) : Blok
    data class Kode(val teks: String) : Blok
    data class Tabel(val baris: List<List<String>>) : Blok
    data object Garis : Blok
}

private val BUTIR = Regex("^(\\s*)([-*+]|\\d+[.)])\\s+(.*)")
private val SEKAT = Regex("^\\s*\\|?\\s*:?-{2,}:?\\s*(\\|\\s*:?-{2,}:?\\s*)*\\|?\\s*$")

/** Markdown secukupnya untuk jawaban agent. Yang tidak dikenal tetap tampil sebagai teks, tidak ada yang dibuang. */
fun uraikan(teks: String): List<Blok> {
    val hasil = mutableListOf<Blok>(); val baris = teks.lines(); val para = StringBuilder(); var i = 0
    fun tutup() { if (para.isNotBlank()) hasil += Blok.Paragraf(para.toString().trim()); para.clear() }
    fun sel(b: String) = b.trim().removePrefix("|").removeSuffix("|").split("|").map { it.trim() }
    while (i < baris.size) {
        val b = baris[i]; val butir = BUTIR.find(b)
        when {
            b.trimStart().startsWith("```") -> { tutup(); val kode = mutableListOf<String>(); i++; while (i < baris.size && !baris[i].trimStart().startsWith("```")) kode += baris[i++]; hasil += Blok.Kode(kode.joinToString("\n")) }
            b.isBlank() -> tutup()
            Regex("^#{1,6} ").containsMatchIn(b) -> { tutup(); hasil += Blok.Judul(b.takeWhile { it == '#' }.length, b.trimStart('#').trim()) }
            Regex("^\\s*([-*_])(\\s*\\1){2,}\\s*$").matches(b) -> { tutup(); hasil += Blok.Garis }
            "|" in b && i + 1 < baris.size && SEKAT.matches(baris[i + 1]) -> { tutup(); val isi = mutableListOf(sel(b)); i += 2; while (i < baris.size && "|" in baris[i]) isi += sel(baris[i++]); hasil += Blok.Tabel(isi); i-- }
            butir != null -> { tutup(); hasil += Blok.Butir(butir.groupValues[2].let { if (it[0].isDigit()) it else "•" }, butir.groupValues[1].length / 2, butir.groupValues[3]) }
            else -> { val h = hasil.lastOrNull(); if (para.isEmpty() && h is Blok.Butir && b.startsWith("  ")) hasil[hasil.lastIndex] = h.copy(teks = h.teks + "\n" + b.trim()) else para.append(b.removePrefix("> ")).append('\n') }
        }
        i++
    }
    tutup()
    return hasil
}

private val DALAM = Regex("`([^`]+)`|\\*\\*(.+?)\\*\\*|__(.+?)__|(?<![\\w*])\\*([^*\\s][^*]*?)\\*(?!\\w)|\\[([^]]+)]\\((https?://[^)\\s]+)\\)|(https?://[^\\s)]+)")
fun hias(teks: String, w: PaimonColors): AnnotatedString = buildAnnotatedString {
    val tautan = TextLinkStyles(SpanStyle(color = w.aksen, textDecoration = TextDecoration.Underline)); var dari = 0
    for (m in DALAM.findAll(teks)) {
        append(teks.substring(dari, m.range.first)); dari = m.range.last + 1; val g = m.groupValues
        when {
            g[1].isNotEmpty() -> withStyle(SpanStyle(fontFamily = FontFamily.Monospace, background = w.petak)) { append(g[1]) }
            g[2].isNotEmpty() || g[3].isNotEmpty() -> withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(hias(g[2] + g[3], w)) }
            g[4].isNotEmpty() -> withStyle(SpanStyle(fontStyle = FontStyle.Italic)) { append(g[4]) }
            g[6].isNotEmpty() -> withLink(LinkAnnotation.Url(g[6], tautan)) { append(g[5]) }
            else -> withLink(LinkAnnotation.Url(g[7], tautan)) { append(g[7]) }
        }
    }
    append(teks.substring(dari))
}

@Composable
fun RichText(teks: String, modifier: Modifier = Modifier) {
    val w = LocalPaimonColors.current; val blok = remember(teks) { uraikan(teks) }; val gaya = MaterialTheme.typography
    SelectionContainer(modifier) { Column(verticalArrangement = Arrangement.spacedBy(10.dp)) { blok.forEach { b -> when (b) {
        is Blok.Judul -> Text(remember(b, w) { hias(b.teks, w) }, Modifier.padding(top = 6.dp).semantics { heading() }, style = if (b.tingkat == 1) gaya.titleLarge else gaya.titleMedium)
        is Blok.Paragraf -> Text(remember(b, w) { hias(b.teks, w) }, style = gaya.bodyLarge)
        is Blok.Butir -> Row(Modifier.padding(start = (b.dalam * 16).dp)) { Text(b.tanda, Modifier.widthIn(min = 22.dp).padding(end = 6.dp), color = w.redup, style = gaya.bodyLarge); Text(remember(b, w) { hias(b.teks, w) }, style = gaya.bodyLarge) }
        is Blok.Kode -> Text(b.teks, Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(w.petak).horizontalScroll(rememberScrollState()).padding(14.dp), style = gaya.bodySmall.copy(fontFamily = FontFamily.Monospace), softWrap = false)
        is Blok.Tabel -> Tabel(b.baris)
        Blok.Garis -> HorizontalDivider(color = w.garis)
    } } } }
}

/** Tabel yang digeser ke samping kalau tidak muat. Lebar kolomnya ikut isi terpanjang, ada batasnya. */
@Composable
fun Tabel(baris: List<List<String>>, modifier: Modifier = Modifier) {
    val w = LocalPaimonColors.current; val kolom = baris.maxOfOrNull { it.size } ?: 0
    val lebar = remember(baris) { (0 until kolom).map { k -> (baris.maxOf { it.getOrElse(k) { "" }.length } * 9 + 28).coerceIn(64, 260).dp } }
    Column(modifier.horizontalScroll(rememberScrollState()).width(IntrinsicSize.Max)) { baris.forEachIndexed { i, b ->
        Row(Modifier.background(if (i == 0) w.petak else Color.Transparent)) { (0 until kolom).forEach { k -> Text(remember(b, w) { hias(b.getOrElse(k) { "" }, w) }, Modifier.width(lebar[k]).padding(horizontal = 12.dp, vertical = 10.dp), style = MaterialTheme.typography.bodyMedium, fontWeight = if (i == 0) FontWeight.SemiBold else FontWeight.Normal) } }
        HorizontalDivider(color = w.garis)
    } }
}
