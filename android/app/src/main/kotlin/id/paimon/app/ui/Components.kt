package id.paimon.app.ui

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** The PAIMON mark: the same shape as `Mark` in the web client. */
@Composable
fun AppMark(iconSize: Dp = 28.dp, modifier: Modifier = Modifier, requestBody: Color = LocalPaimonColors.current.ink) {
    val (roof, below) = remember { PathParser().parsePathString("M2 12 16 3l14 9v3H2z").toPath() to PathParser().parsePathString("M4 17h24v12h-4v-5a4 4 0 0 0-8 0v5h0v-5a4 4 0 0 0-8 0v5H4z").toPath() }
    Canvas(modifier.size(iconSize)) { scale(size.width / 32f, Offset.Zero) { drawPath(roof, Color(0xFFFF8FAB)); drawPath(below, requestBody) } }
}

private val PALETTES = listOf(listOf(0xFF0F3D42, 0xFFFF8FAB, 0xFFFFE3B0), listOf(0xFF7A1F3D, 0xFFFFC2D1, 0xFF8FD3C8), listOf(0xFF1F3A7A, 0xFFFFD166, 0xFFF4F7FF), listOf(0xFF5B3A0E, 0xFFFFCF5C, 0xFFFFF3D6), listOf(0xFF233B1C, 0xFFD8EC8F, 0xFFFF9F7A)).map { p -> p.map { Color(it) } }
private fun hash(s: String) = s.fold(7u) { h, c -> h * 31u + c.code.toUInt() }

/** The tile pattern: always the same for the same name, on the web and here. */
@Composable
fun TilePattern(seed: String, modifier: Modifier = Modifier, tile: Dp = 40.dp) {
    val h = if (seed == "paimon") 0u else hash(seed); val (a, b, c) = PALETTES[(h % 5u).toInt()]; val kind = ((h shr 4) % 3u).toInt()
    Canvas(modifier) {
        val p = tile.toPx(); fun dot(x: Float, y: Float, r: Float, w: Color) = drawCircle(w, r * p / 40, Offset(x, y))
        clipRect {
            drawRect(a); var y = 0f
            while (y < size.height) { var x = 0f; while (x < size.width) {
                clipRect(x, y, x + p, y + p) {
                    fun diamond(r: Float, w: Color) = drawPath(Path().apply { val s = r * p / 40; val m = p / 2; moveTo(x + m, y + m - s); lineTo(x + m + s, y + m); lineTo(x + m, y + m + s); lineTo(x + m - s, y + m); close() }, w)
                    val corners = listOf(x to y, x + p to y, x to y + p, x + p to y + p)
                    when (kind) {
                        0 -> { drawPath(Path().apply { val m = p / 2; for ((cornerX, cornerY) in corners) { val dirX = if (cornerX == x) 1 else -1; val dirY = if (cornerY == y) 1 else -1; moveTo(cornerX, cornerY); quadraticTo(cornerX + dirX * m * .08f, cornerY + dirY * m * .92f, cornerX + dirX * m, cornerY + dirY * m); quadraticTo(cornerX + dirX * m * .92f, cornerY + dirY * m * .08f, cornerX, cornerY); close() } }, b); dot(x + p / 2, y + p / 2, 4f, c) }
                        1 -> { diamond(18f, b); diamond(9f, a); corners.forEach { dot(it.first, it.second, 7f, c) } }
                        else -> { listOf(corners[0], corners[3]).forEach { dot(it.first, it.second, 18f, b); dot(it.first, it.second, 9f, a) }; listOf(corners[1], corners[2]).forEach { dot(it.first, it.second, 8f, c) } }
                    }
                }
                x += p }; y += p }
        }
    }
}

@Composable
fun AppIcon(@DrawableRes image: Int, modifier: Modifier = Modifier, color: Color = LocalPaimonColors.current.ink, iconSize: Dp = 21.dp) = Icon(painterResource(image), null, modifier.size(iconSize), color)

/** An icon button. Its area is 48 dp, and screen readers read its name. */
@Composable
fun AppIconButton(@DrawableRes image: Int, name: String, modifier: Modifier = Modifier, isActive: Boolean = true, color: Color = LocalPaimonColors.current.ink, onTap: () -> Unit) =
    IconButton(onTap, modifier.size(48.dp), isActive) { Icon(painterResource(image), name, Modifier.size(21.dp), if (isActive) color else color.copy(alpha = .4f)) }

@Composable
fun AppButton(text: String, modifier: Modifier = Modifier, main: Boolean = false, isActive: Boolean = true, @DrawableRes icon: Int? = null, onTap: () -> Unit) {
    val w = LocalPaimonColors.current; val shape = RoundedCornerShape(24.dp); val ink = if (main) w.onAccent else w.ink
    Row(
        modifier.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp).clip(shape).background(if (main) w.accent.copy(alpha = if (isActive) 1f else .45f) else Color.Transparent).then(if (main) Modifier else Modifier.border(1.dp, w.hairline, shape))
            .clickable(isActive, role = Role.Button, onClick = onTap).padding(horizontal = 18.dp, vertical = 10.dp),
        Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), Alignment.CenterVertically,
    ) { icon?.let { AppIcon(it, color = ink, iconSize = 18.dp) }; Text(text, color = if (isActive || main) ink else w.muted, style = MaterialTheme.typography.labelLarge) }
}

@Composable
fun TopBar(title: String, leading: @Composable () -> Unit, below: String? = null, trailing: @Composable RowScope.() -> Unit = {}) = Row(Modifier.fillMaxWidth().heightIn(min = 60.dp).padding(horizontal = 4.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
    leading()
    Column(Modifier.weight(1f).padding(horizontal = 6.dp)) {
        Text(title, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        below?.let { Text(it, color = LocalPaimonColors.current.muted, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis) }
    }
    trailing()
}

/** One list row that can be tapped. */
@Composable
fun PickRow(title: String, caption: String?, modifier: Modifier = Modifier, seed: String? = null, @DrawableRes icon: Int? = null, onTap: () -> Unit) = Row(
    modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).clickable(role = Role.Button, onClick = onTap).heightIn(min = 64.dp).padding(8.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically,
) {
    seed?.let { TilePattern(it, Modifier.size(48.dp).clip(RoundedCornerShape(12.dp)), 24.dp) }
    icon?.let { Box(Modifier.size(48.dp).clip(RoundedCornerShape(12.dp)).background(LocalPaimonColors.current.tile), Alignment.Center) { AppIcon(it) } }
    Column(Modifier.weight(1f)) {
        Text(title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
        if (!caption.isNullOrEmpty()) Text(caption, color = LocalPaimonColors.current.muted, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}
