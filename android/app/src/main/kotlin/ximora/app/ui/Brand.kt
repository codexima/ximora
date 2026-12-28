package ximora.app.ui

import android.content.Context
import android.graphics.BitmapFactory
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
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

private fun JsonElement?.numbers() = this!!.jsonArray.map { it.jsonPrimitive.float }
private fun JsonElement?.shapes() = this!!.jsonArray.map { it.jsonObject }.map { s ->
    Shape(s.getValue("c").jsonPrimitive.content, PathParser().parsePathString(s.getValue("d").jsonPrimitive.content).toPath(), s["w"]?.jsonPrimitive?.float, s["dash"]?.numbers()?.toFloatArray(), s["alpha"]?.jsonPrimitive?.float ?: 1f, s["hop"]?.jsonPrimitive?.int)
}
private fun JsonElement?.colors() = this!!.jsonArray.map { hexColor(it.jsonPrimitive.content) }
private fun hexColor(hex: String) = Color(0xFF000000 or hex.removePrefix("#").toLong(16))

private class Mark(part: JsonObject) { val box = part["box"].numbers(); val large = part["shapes"].shapes(); val small = part["small"].shapes() }
private class DrawnMascot(part: JsonObject) {
    val box = part["box"].numbers(); val colors = part.getValue("colors").jsonObject.mapValues { it.value.colors() }
    val poses = MascotState.entries.associateWith { part[it.name.lowercase()].shapes() }
}

/**
 * What this copy of the app looks like: the files of one folder under `brands/`, chosen when the app is built, over the drawings
 * that every copy shares (`shared/art/shapes.json`). The web client reads the same files. brands/README.md lists every setting.
 */
class Brand private constructor(private val c: Context) {
    private fun read(file: String) = Json.parseToJsonElement(c.assets.open(file).bufferedReader().use { it.readText() }).jsonObject
    private val settings = read("brand.json"); private val shared = read("shapes.json")
    private fun setting(name: String) = settings[name]?.jsonPrimitive?.content
    private val art = setting("art")?.let(::read)
    private fun image(file: String?) = file?.let { c.assets.open(it).use(BitmapFactory::decodeStream) }?.asImageBitmap()

    /** Only the colors this brand changes, light then dark. */
    val colors = settings["colors"]?.jsonObject?.mapValues { it.value.colors() }.orEmpty()
    /** A color in light mode. The artifact pictures always sit on white. */
    private val lightColors = AppColors(false, colors)
    private val tilePart = shared.getValue("tiles").jsonObject
    private val tileColors = (settings["tileColors"] ?: tilePart["colors"])!!.jsonArray.map { it.colors() }; private val tiles = tilePart.getValue("patterns").jsonArray.map { it.shapes() }
    private val cover = settings["cover"]?.jsonObject.let { (it?.get("colors")?.jsonPrimitive?.int ?: 0) to (it?.get("pattern")?.jsonPrimitive?.int ?: 0) }
    private val pictures = shared.getValue("pictures").jsonObject.mapValues { it.value.shapes() }
    private val busyBox = shared.getValue("busy").jsonObject["box"].numbers(); private val busy = shared.getValue("busy").jsonObject["shapes"].shapes()
    private val mark = art?.get("mark")?.jsonObject?.let(::Mark); private val mascot = art?.get("mascot")?.jsonObject?.let(::DrawnMascot)
    private val logo = image(setting("logo")); private val logoDark = image(setting("logoDark")) ?: logo
    private val poses = settings["mascot"]?.jsonObject?.let { m -> MascotState.entries.mapNotNull { s -> image(m[s.name.lowercase()]?.jsonPrimitive?.content)?.let { s to it } }.toMap() }.orEmpty()
    private val letter = (setting("name")?.trim()?.firstOrNull() ?: '?').uppercase()

    /** The logo: a drawing, an image file, or the first letter of the name. */
    @Composable
    fun Logo(iconSize: Dp, modifier: Modifier) {
        val w = LocalAppColors.current; val picture = if (w.dark) logoDark else logo
        if (picture != null) Image(picture, null, modifier.size(iconSize), contentScale = ContentScale.Fit)
        else if (mark != null) Canvas(modifier.size(iconSize)) { fitted(mark.box) { draw(if (iconSize < 32.dp) mark.small else mark.large) { when (it) { "main" -> w.ink; "you" -> w.roof; else -> w.accent } } } }
        else Box(modifier.size(iconSize).clip(RoundedCornerShape(iconSize * .28f)).background(w.accent).clearAndSetSemantics {}, Alignment.Center) { Text(letter, color = w.onAccent, style = MaterialTheme.typography.titleMedium.copy(fontSize = with(LocalDensity.current) { (iconSize * .56f).toSp() })) }
    }
    /** Without a mascot, the logo greets, three dots work, and next to a short line of text there is nothing. */
    @Composable
    fun Mascot(state: MascotState, width: Dp, modifier: Modifier) {
        val dark = LocalAppColors.current.dark; val accent = LocalAppColors.current.accent; val picture = poses[state]
        val clock = if (state == MascotState.Working && picture == null) rememberInfiniteTransition(label = "mascot").animateFloat(0f, 1f, infiniteRepeatable(tween(1100, easing = LinearEasing)), label = "hop") else null
        val jump = { turn: Int -> val t = ((clock?.value ?: 1f) - turn * .16f + 1f) % 1f; if (t < .6f) -9f * sin(PI * t / .6).toFloat() else 0f }
        if (picture != null) Image(picture, null, modifier.width(width), contentScale = ContentScale.FillWidth)
        else if (mascot != null) Canvas(modifier.size(width, width * (mascot.box[3] / mascot.box[2]))) { fitted(mascot.box) { draw(mascot.poses.getValue(state), jump) { mascot.colors.getValue(it)[if (dark) 1 else 0] } } }
        else when (state) {
            MascotState.Working -> Canvas(modifier.size(36.dp, 36.dp * (busyBox[3] / busyBox[2]))) { fitted(busyBox) { draw(busy, jump) { accent } } }
            MascotState.Hello, MascotState.Empty -> Logo(width * .66f, modifier)
            MascotState.Asking, MascotState.Offline -> Unit
        }
    }
    fun DrawScope.drawTiles(seed: String, tile: Float, area: Size) {
        val h = hash(seed); val (color, pattern) = if (seed == "main") cover else (h % 4u).toInt() to ((h shr 4) % 4u).toInt()
        val (a, b, c) = tileColors[color % 4]; val shapes = tiles[pattern % 4]; val k = tile / 40
        clipRect(0f, 0f, area.width, area.height) {
            drawRect(a, size = area); var y = 0f
            while (y < area.height) { var x = 0f; while (x < area.width) { withTransform({ translate(x, y); scale(k, k, Offset.Zero); clipRect(0f, 0f, 40f, 40f) }) { draw(shapes) { if (it == "b") b else c } }; x += tile }; y += tile }
        }
    }
    fun DrawScope.drawPicture(seed: String, picture: String) {
        drawRect(Color.White)
        fitted(listOf(0f, 0f, 96f, 72f)) { drawTiles(seed, 24f, Size(24f, 72f)); draw(pictures.getValue(picture)) { when (it) { "soft" -> lightColors.hairline; "lead" -> lightColors.accent; "loud" -> lightColors.roof; else -> tileColors[2][0] } } }
    }

    companion object {
        @Volatile private var loaded: Brand? = null
        /** Read once, and small enough to read while the first screen is drawn. */
        fun from(c: Context) = loaded ?: Brand(c.applicationContext).also { loaded = it }
    }
}
@Composable fun brand() = Brand.from(LocalContext.current)

private fun DrawScope.draw(shapes: List<Shape>, jump: (Int) -> Float = { 0f }, color: (String) -> Color) = shapes.forEach { s ->
    val style = s.width?.let { Stroke(it, cap = if (s.dash == null) StrokeCap.Round else StrokeCap.Butt, join = StrokeJoin.Round, pathEffect = s.dash?.let { d -> PathEffect.dashPathEffect(d) }) } ?: Fill
    translate(top = s.hop?.let(jump) ?: 0f) { drawPath(s.path, color(s.role), s.alpha, style) }
}
/** Fits a drawing's own box to the width of the canvas. */
private fun DrawScope.fitted(box: List<Float>, contents: DrawScope.() -> Unit) = withTransform({ val k = size.width / box[2]; scale(k, k, Offset.Zero); translate(-box[0], -box[1]) }) { contents() }

private fun hash(s: String) = s.fold(7u) { h, c -> h * 31u + c.code.toUInt() }

@Composable fun AppMark(iconSize: Dp = 28.dp, modifier: Modifier = Modifier) = brand().Logo(iconSize, modifier)

/** The tile pattern: always the same for the same name, on the web and here. */
@Composable
fun TilePattern(seed: String, modifier: Modifier = Modifier, tile: Dp = 40.dp) { val b = brand(); Canvas(modifier) { with(b) { drawTiles(seed, tile.toPx(), size) } } }

/** The picture of an artifact: its project's tile, and a sketch of its kind. `kind` is the word on its row. Made for a 4 to 3 frame. */
@Composable
fun ArtifactSketch(seed: String, kind: String, modifier: Modifier = Modifier) {
    val b = brand(); val picture = when { kind.startsWith("Tabel") -> "table"; kind.startsWith("Tulisan") || kind.startsWith("PDF") -> "text"; kind.startsWith("Gambar") || kind.startsWith("Video") -> "picture"; else -> "page" }
    Canvas(modifier) { with(b) { drawPicture(seed, picture) } }
}

enum class MascotState { Hello, Working, Asking, Offline, Empty }

/** The mascot, if this brand has one. It only decorates: the words next to it always say the same thing. It stands still when the phone's animations are off. */
@Composable fun Mascot(state: MascotState, width: Dp, modifier: Modifier = Modifier) = brand().Mascot(state, width, modifier)

/** A list with nothing in it yet, and what to do about that. */
@Composable
fun EmptyState(text: String, modifier: Modifier = Modifier) = Column(modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 28.dp), Arrangement.spacedBy(14.dp), Alignment.CenterHorizontally) {
    Mascot(MascotState.Empty, 120.dp)
    Text(text, Modifier.widthIn(max = 320.dp), color = LocalAppColors.current.muted, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
}
