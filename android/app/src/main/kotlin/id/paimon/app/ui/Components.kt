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

/** Lambang PAIMON: bentuk yang sama dengan `Mark` di web. */
@Composable
fun Lambang(ukuran: Dp = 28.dp, modifier: Modifier = Modifier, badan: Color = LocalPaimonColors.current.tinta) {
    val (atas, bawah) = remember { PathParser().parsePathString("M2 12 16 3l14 9v3H2z").toPath() to PathParser().parsePathString("M4 17h24v12h-4v-5a4 4 0 0 0-8 0v5h0v-5a4 4 0 0 0-8 0v5H4z").toPath() }
    Canvas(modifier.size(ukuran)) { scale(size.width / 32f, Offset.Zero) { drawPath(atas, Color(0xFFFF8FAB)); drawPath(bawah, badan) } }
}

private val PALET = listOf(listOf(0xFF0F3D42, 0xFFFF8FAB, 0xFFFFE3B0), listOf(0xFF7A1F3D, 0xFFFFC2D1, 0xFF8FD3C8), listOf(0xFF1F3A7A, 0xFFFFD166, 0xFFF4F7FF), listOf(0xFF5B3A0E, 0xFFFFCF5C, 0xFFFFF3D6), listOf(0xFF233B1C, 0xFFD8EC8F, 0xFFFF9F7A)).map { p -> p.map { Color(it) } }
private fun sidik(s: String) = s.fold(7u) { h, c -> h * 31u + c.code.toUInt() }

/** Pola tegel: tetap sama untuk nama yang sama, di web maupun di sini. */
@Composable
fun Tegel(benih: String, modifier: Modifier = Modifier, petak: Dp = 40.dp) {
    val h = if (benih == "paimon") 0u else sidik(benih); val (a, b, c) = PALET[(h % 5u).toInt()]; val jenis = ((h shr 4) % 3u).toInt()
    Canvas(modifier) {
        val p = petak.toPx(); fun bulat(x: Float, y: Float, r: Float, w: Color) = drawCircle(w, r * p / 40, Offset(x, y))
        clipRect {
            drawRect(a); var y = 0f
            while (y < size.height) { var x = 0f; while (x < size.width) {
                clipRect(x, y, x + p, y + p) {
                    fun ketupat(r: Float, w: Color) = drawPath(Path().apply { val s = r * p / 40; val m = p / 2; moveTo(x + m, y + m - s); lineTo(x + m + s, y + m); lineTo(x + m, y + m + s); lineTo(x + m - s, y + m); close() }, w)
                    val sudut = listOf(x to y, x + p to y, x to y + p, x + p to y + p)
                    when (jenis) {
                        0 -> { drawPath(Path().apply { val m = p / 2; for ((sx, sy) in sudut) { val kx = if (sx == x) 1 else -1; val ky = if (sy == y) 1 else -1; moveTo(sx, sy); quadraticTo(sx + kx * m * .08f, sy + ky * m * .92f, sx + kx * m, sy + ky * m); quadraticTo(sx + kx * m * .92f, sy + ky * m * .08f, sx, sy); close() } }, b); bulat(x + p / 2, y + p / 2, 4f, c) }
                        1 -> { ketupat(18f, b); ketupat(9f, a); sudut.forEach { bulat(it.first, it.second, 7f, c) } }
                        else -> { listOf(sudut[0], sudut[3]).forEach { bulat(it.first, it.second, 18f, b); bulat(it.first, it.second, 9f, a) }; listOf(sudut[1], sudut[2]).forEach { bulat(it.first, it.second, 8f, c) } }
                    }
                }
                x += p }; y += p }
        }
    }
}

@Composable
fun Ikon(@DrawableRes gambar: Int, modifier: Modifier = Modifier, warna: Color = LocalPaimonColors.current.tinta, ukuran: Dp = 21.dp) = Icon(painterResource(gambar), null, modifier.size(ukuran), warna)

/** Tombol ikon. Areanya 48 dp, dan namanya dibacakan pembaca layar. */
@Composable
fun TombolIkon(@DrawableRes gambar: Int, nama: String, modifier: Modifier = Modifier, aktif: Boolean = true, warna: Color = LocalPaimonColors.current.tinta, klik: () -> Unit) =
    IconButton(klik, modifier.size(48.dp), aktif) { Icon(painterResource(gambar), nama, Modifier.size(21.dp), if (aktif) warna else warna.copy(alpha = .4f)) }

@Composable
fun Tombol(teks: String, modifier: Modifier = Modifier, utama: Boolean = false, aktif: Boolean = true, @DrawableRes ikon: Int? = null, klik: () -> Unit) {
    val w = LocalPaimonColors.current; val bentuk = RoundedCornerShape(24.dp); val tinta = if (utama) w.diAksen else w.tinta
    Row(
        modifier.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp).clip(bentuk).background(if (utama) w.aksen.copy(alpha = if (aktif) 1f else .45f) else Color.Transparent).then(if (utama) Modifier else Modifier.border(1.dp, w.garis, bentuk))
            .clickable(aktif, role = Role.Button, onClick = klik).padding(horizontal = 18.dp, vertical = 10.dp),
        Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), Alignment.CenterVertically,
    ) { ikon?.let { Ikon(it, warna = tinta, ukuran = 18.dp) }; Text(teks, color = if (aktif || utama) tinta else w.redup, style = MaterialTheme.typography.labelLarge) }
}

@Composable
fun Kepala(judul: String, kiri: @Composable () -> Unit, bawah: String? = null, kanan: @Composable RowScope.() -> Unit = {}) = Row(Modifier.fillMaxWidth().heightIn(min = 60.dp).padding(horizontal = 4.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
    kiri()
    Column(Modifier.weight(1f).padding(horizontal = 6.dp)) {
        Text(judul, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        bawah?.let { Text(it, color = LocalPaimonColors.current.redup, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis) }
    }
    kanan()
}

/** Satu baris daftar yang bisa diketuk. */
@Composable
fun BarisPilih(judul: String, keterangan: String?, modifier: Modifier = Modifier, benih: String? = null, @DrawableRes ikon: Int? = null, klik: () -> Unit) = Row(
    modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).clickable(role = Role.Button, onClick = klik).heightIn(min = 64.dp).padding(8.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically,
) {
    benih?.let { Tegel(it, Modifier.size(48.dp).clip(RoundedCornerShape(12.dp)), 24.dp) }
    ikon?.let { Box(Modifier.size(48.dp).clip(RoundedCornerShape(12.dp)).background(LocalPaimonColors.current.petak), Alignment.Center) { Ikon(it) } }
    Column(Modifier.weight(1f)) {
        Text(judul, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
        if (!keterangan.isNullOrEmpty()) Text(keterangan, color = LocalPaimonColors.current.redup, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}
