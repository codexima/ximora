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

sealed interface Block {
    data class Heading(val level: Int, val text: String) : Block
    data class Paragraph(val text: String) : Block
    data class Bullet(val marker: String, val indent: Int, val text: String) : Block
    data class Code(val text: String) : Block
    data class Table(val rows: List<List<String>>) : Block
    data object Divider : Block
}

private val BULLET = Regex("^(\\s*)([-*+]|\\d+[.)])\\s+(.*)")
private val TABLE_DIVIDER = Regex("^\\s*\\|?\\s*:?-{2,}:?\\s*(\\|\\s*:?-{2,}:?\\s*)*\\|?\\s*$")

/** Just enough Markdown for agent replies. Anything unknown still shows as text; nothing is dropped. */
fun parseBlocks(text: String): List<Block> {
    val results = mutableListOf<Block>(); val rows = text.lines(); val paragraphText = StringBuilder(); var i = 0
    fun flushBlock() { if (paragraphText.isNotBlank()) results += Block.Paragraph(paragraphText.toString().trim()); paragraphText.clear() }
    fun cells(b: String) = b.trim().removePrefix("|").removeSuffix("|").split("|").map { it.trim() }
    while (i < rows.size) {
        val b = rows[i]; val bulletMatch = BULLET.find(b)
        when {
            b.trimStart().startsWith("```") -> { flushBlock(); val code = mutableListOf<String>(); i++; while (i < rows.size && !rows[i].trimStart().startsWith("```")) code += rows[i++]; results += Block.Code(code.joinToString("\n")) }
            b.isBlank() -> flushBlock()
            Regex("^#{1,6} ").containsMatchIn(b) -> { flushBlock(); results += Block.Heading(b.takeWhile { it == '#' }.length, b.trimStart('#').trim()) }
            Regex("^\\s*([-*_])(\\s*\\1){2,}\\s*$").matches(b) -> { flushBlock(); results += Block.Divider }
            "|" in b && i + 1 < rows.size && TABLE_DIVIDER.matches(rows[i + 1]) -> { flushBlock(); val contents = mutableListOf(cells(b)); i += 2; while (i < rows.size && "|" in rows[i]) contents += cells(rows[i++]); results += Block.Table(contents); i-- }
            bulletMatch != null -> { flushBlock(); results += Block.Bullet(bulletMatch.groupValues[2].let { if (it[0].isDigit()) it else "•" }, bulletMatch.groupValues[1].length / 2, bulletMatch.groupValues[3]) }
            else -> { val h = results.lastOrNull(); if (paragraphText.isEmpty() && h is Block.Bullet && b.startsWith("  ")) results[results.lastIndex] = h.copy(text = h.text + "\n" + b.trim()) else paragraphText.append(b.removePrefix("> ")).append('\n') }
        }
        i++
    }
    flushBlock()
    return results
}

private val INLINE = Regex("`([^`]+)`|\\*\\*(.+?)\\*\\*|__(.+?)__|(?<![\\w*])\\*([^*\\s][^*]*?)\\*(?!\\w)|\\[([^]]+)]\\((https?://[^)\\s]+)\\)|(https?://[^\\s)]+)")
fun styled(text: String, w: PaimonColors): AnnotatedString = buildAnnotatedString {
    val link = TextLinkStyles(SpanStyle(color = w.accent, textDecoration = TextDecoration.Underline)); var from = 0
    for (m in INLINE.findAll(text)) {
        append(text.substring(from, m.range.first)); from = m.range.last + 1; val g = m.groupValues
        when {
            g[1].isNotEmpty() -> withStyle(SpanStyle(fontFamily = FontFamily.Monospace, background = w.tile)) { append(g[1]) }
            g[2].isNotEmpty() || g[3].isNotEmpty() -> withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(styled(g[2] + g[3], w)) }
            g[4].isNotEmpty() -> withStyle(SpanStyle(fontStyle = FontStyle.Italic)) { append(g[4]) }
            g[6].isNotEmpty() -> withLink(LinkAnnotation.Url(g[6], link)) { append(g[5]) }
            else -> withLink(LinkAnnotation.Url(g[7], link)) { append(g[7]) }
        }
    }
    append(text.substring(from))
}

@Composable
fun RichText(text: String, modifier: Modifier = Modifier) {
    val w = LocalPaimonColors.current; val sseBlock = remember(text) { parseBlocks(text) }; val type = MaterialTheme.typography
    SelectionContainer(modifier) { Column(verticalArrangement = Arrangement.spacedBy(10.dp)) { sseBlock.forEach { b -> when (b) {
        is Block.Heading -> Text(remember(b, w) { styled(b.text, w) }, Modifier.padding(top = 6.dp).semantics { heading() }, style = if (b.level == 1) type.titleLarge else type.titleMedium)
        is Block.Paragraph -> Text(remember(b, w) { styled(b.text, w) }, style = type.bodyLarge)
        is Block.Bullet -> Row(Modifier.padding(start = (b.indent * 16).dp)) { Text(b.marker, Modifier.widthIn(min = 22.dp).padding(end = 6.dp), color = w.muted, style = type.bodyLarge); Text(remember(b, w) { styled(b.text, w) }, style = type.bodyLarge) }
        is Block.Code -> Text(b.text, Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(w.tile).horizontalScroll(rememberScrollState()).padding(14.dp), style = type.bodySmall.copy(fontFamily = FontFamily.Monospace), softWrap = false)
        is Block.Table -> Table(b.rows)
        Block.Divider -> HorizontalDivider(color = w.hairline)
    } } } }
}

/** A table that scrolls sideways when it doesn't fit. Column widths follow the longest content, up to a limit. */
@Composable
fun Table(rows: List<List<String>>, modifier: Modifier = Modifier) {
    val w = LocalPaimonColors.current; val columnCount = rows.maxOfOrNull { it.size } ?: 0
    val columnWidths = remember(rows) { (0 until columnCount).map { k -> (rows.maxOf { it.getOrElse(k) { "" }.length } * 9 + 28).coerceIn(64, 260).dp } }
    Column(modifier.horizontalScroll(rememberScrollState()).width(IntrinsicSize.Max)) { rows.forEachIndexed { i, b ->
        Row(Modifier.background(if (i == 0) w.tile else Color.Transparent)) { (0 until columnCount).forEach { k -> Text(remember(b, w) { styled(b.getOrElse(k) { "" }, w) }, Modifier.width(columnWidths[k]).padding(horizontal = 12.dp, vertical = 10.dp), style = MaterialTheme.typography.bodyMedium, fontWeight = if (i == 0) FontWeight.SemiBold else FontWeight.Normal) } }
        HorizontalDivider(color = w.hairline)
    } }
}
