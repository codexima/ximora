package id.paimon.app.ui

import android.content.Context
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.float
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.math.PI
import kotlin.math.sin

/** `width` makes a shape a line. `hop` is a dot's turn to jump. */
private class Shape(val role: String, val path: Path, val width: Float?, val dash: FloatArray?, val alpha: Float, val hop: Int?)

/** Every drawing comes from `shared/art/shapes.json`, the same file the web client draws from. `shared/draw.mjs` writes it. */
private class Drawings(root: JsonObject) {
    private fun JsonElement?.numbers() = this!!.jsonArray.map { it.jsonPrimitive.float }
    private fun JsonElement?.shapes() = this!!.jsonArray.map { it.jsonObject }.map { s ->
        Shape(s.getValue("c").jsonPrimitive.content, PathParser().parsePathString(s.getValue("d").jsonPrimitive.content).toPath(), s["w"]?.jsonPrimitive?.float, s["dash"]?.numbers()?.toFloatArray(), s["alpha"]?.jsonPrimitive?.float ?: 1f, s["hop"]?.jsonPrimitive?.int)
    }
    private fun JsonElement?.colors() = this!!.jsonArray.map { hexColor(it.jsonPrimitive.content) }
    private val markPart = root.getValue("mark").jsonObject; private val tilePart = root.getValue("tiles").jsonObject; private val pakisPart = root.getValue("pakis").jsonObject
    val markBox = markPart["box"].numbers(); val mark = markPart["shapes"].shapes(); val smallMark = markPart["small"].shapes()
    val tileColors = tilePart.getValue("colors").jsonArray.map { it.colors() }; val tiles = tilePart.getValue("patterns").jsonArray.map { it.shapes() }
    val pictures = root.getValue("pictures").jsonObject.mapValues { it.value.shapes() }
    val pakisBox = pakisPart["box"].numbers(); val pakisColors = pakisPart.getValue("colors").jsonObject.mapValues { it.value.colors() }
    val pakis = PakisState.entries.associateWith { pakisPart[it.name.lowercase()].shapes() }

    companion object {
        @Volatile private var loaded: Drawings? = null
        /** Read once, and small enough to read while the first screen is drawn. */
        fun from(c: Context) = loaded ?: Drawings(Json.parseToJsonElement(c.assets.open("shapes.json").bufferedReader().use { it.readText() }).jsonObject).also { loaded = it }
    }
}

private fun hexColor(hex: String) = Color(0xFF000000 or hex.removePrefix("#").toLong(16))
@Composable private fun drawings() = Drawings.from(LocalContext.current)

private fun DrawScope.draw(shapes: List<Shape>, jump: (Int) -> Float = { 0f }, color: (String) -> Color) = shapes.forEach { s ->
    val style = s.width?.let { Stroke(it, cap = if (s.dash == null) StrokeCap.Round else StrokeCap.Butt, join = StrokeJoin.Round, pathEffect = s.dash?.let { d -> PathEffect.dashPathEffect(d) }) } ?: Fill
    translate(top = s.hop?.let(jump) ?: 0f) { drawPath(s.path, color(s.role), s.alpha, style) }
}
/** Fits a drawing's own box to the width of the canvas. */
private fun DrawScope.fitted(box: List<Float>, contents: DrawScope.() -> Unit) = withTransform({ val k = size.width / box[2]; scale(k, k, Offset.Zero); translate(-box[0], -box[1]) }) { contents() }

/** The logo. Its dot is you, its spiral is memory, and the row at its foot is the agents. */
@Composable
fun AppMark(iconSize: Dp = 28.dp, modifier: Modifier = Modifier) {
    val d = drawings(); val w = LocalPaimonColors.current
    Canvas(modifier.size(iconSize)) { fitted(d.markBox) { draw(if (iconSize < 32.dp) d.smallMark else d.mark) { when (it) { "main" -> w.ink; "you" -> w.roof; else -> w.accent } } } }
}

private fun hash(s: String) = s.fold(7u) { h, c -> h * 31u + c.code.toUInt() }
private fun DrawScope.drawTiles(d: Drawings, seed: String, tile: Float, area: Size) {
    val h = if (seed == "paimon") 0u else hash(seed); val (a, b, c) = d.tileColors[(h % 4u).toInt()]; val shapes = d.tiles[((h shr 4) % 4u).toInt()]; val k = tile / 40
    clipRect(0f, 0f, area.width, area.height) {
        drawRect(a, size = area); var y = 0f
        while (y < area.height) { var x = 0f; while (x < area.width) { withTransform({ translate(x, y); scale(k, k, Offset.Zero); clipRect(0f, 0f, 40f, 40f) }) { draw(shapes) { if (it == "b") b else c } }; x += tile }; y += tile }
    }
}

/** The tile pattern: always the same for the same name, on the web and here. */
@Composable
fun TilePattern(seed: String, modifier: Modifier = Modifier, tile: Dp = 40.dp) { val d = drawings(); Canvas(modifier) { drawTiles(d, seed, tile.toPx(), size) } }

/** The picture of an artifact: its project's tile, and a sketch of its kind. `kind` is the word on its row. Made for a 4 to 3 frame. */
@Composable
fun ArtifactSketch(seed: String, kind: String, modifier: Modifier = Modifier) {
    val d = drawings(); val shapes = d.pictures.getValue(when { kind.startsWith("Tabel") -> "table"; kind.startsWith("Tulisan") || kind.startsWith("PDF") -> "text"; kind.startsWith("Gambar") || kind.startsWith("Video") -> "picture"; else -> "page" })
    Canvas(modifier) { drawRect(Color.White); fitted(listOf(0f, 0f, 96f, 72f)) { drawTiles(d, seed, 24f, Size(24f, 72f)); draw(shapes) { hexColor(it) } } }
}

enum class PakisState { Hello, Working, Asking, Offline, Empty }

/** Pakis, the mascot. It only decorates: the words next to it always say the same thing. It stands still when the phone's animations are off. */
@Composable
fun Pakis(state: PakisState, width: Dp, modifier: Modifier = Modifier) {
    val d = drawings(); val dark = LocalPaimonColors.current.dark
    val clock = if (state == PakisState.Working) rememberInfiniteTransition(label = "pakis").animateFloat(0f, 1f, infiniteRepeatable(tween(1100, easing = LinearEasing)), label = "hop") else null
    Canvas(modifier.size(width, width * (d.pakisBox[3] / d.pakisBox[2]))) {
        val now = clock?.value ?: 1f
        fitted(d.pakisBox) { draw(d.pakis.getValue(state), jump = { turn -> val t = (now - turn * .16f + 1f) % 1f; if (t < .6f) -9f * sin(PI * t / .6).toFloat() else 0f }) { d.pakisColors.getValue(it)[if (dark) 1 else 0] } }
    }
}

/** A list with nothing in it yet, and what to do about that. */
@Composable
fun EmptyState(text: String, modifier: Modifier = Modifier) = Column(modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 28.dp), Arrangement.spacedBy(14.dp), Alignment.CenterHorizontally) {
    Pakis(PakisState.Empty, 120.dp)
    Text(text, Modifier.widthIn(max = 320.dp), color = LocalPaimonColors.current.muted, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
}
