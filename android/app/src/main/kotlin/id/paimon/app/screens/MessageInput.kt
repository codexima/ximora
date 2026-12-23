package id.paimon.app.screens

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import id.paimon.app.R
import id.paimon.app.ui.Ikon
import id.paimon.app.ui.LocalPaimonColors
import id.paimon.app.ui.TombolIkon
import id.paimon.core.Berkas
import id.paimon.core.Proyek
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException

/** Dibaca waktu dikirim, bukan waktu dipilih, supaya file besar tidak menetap di memori. */
suspend fun bacaBerkas(c: Context, alamat: List<Uri>): List<Berkas> = withContext(Dispatchers.IO) {
    var sisa = 100L * 1024 * 1024
    alamat.map { u ->
        sisa -= ukuran(c, u); if (sisa < 0) throw IOException("File-nya kebesaran. Sekali kirim paling banyak 100 MB.")
        Berkas(namaBerkas(c, u), c.contentResolver.getType(u) ?: "application/octet-stream", c.contentResolver.openInputStream(u)?.use { it.readBytes() } ?: throw IOException("File-nya nggak bisa dibaca."))
    }
}
private fun ukuran(c: Context, u: Uri) = c.contentResolver.query(u, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { if (it.moveToFirst() && !it.isNull(0)) it.getLong(0) else 0L } ?: 0L
fun namaBerkas(c: Context, u: Uri) = c.contentResolver.query(u, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { if (it.moveToFirst()) it.getString(0) else null } ?: u.lastPathSegment ?: "file"

/**
 * Kotak pesan. `kirim` mengembalikan true kalau pesannya sampai; kalau tidak, tulisannya dikembalikan ke kotak dan tidak
 * ada yang dikirim ulang diam-diam.
 */
@Composable
fun MessageInput(p: Pemandu, petunjuk: String, modifier: Modifier = Modifier, jalan: Boolean = false, proyek: Proyek? = null, daftarProyek: List<Proyek>? = null, pilihProyek: (String?) -> Unit = {}, henti: () -> Unit = {}, kirim: suspend (String, List<Berkas>) -> Unit) {
    val w = LocalPaimonColors.current; val c = LocalContext.current; val gaya = MaterialTheme.typography
    var teks by rememberSaveable { mutableStateOf("") }; val berkas = remember { mutableStateListOf<Uri>() }; var sibuk by remember { mutableStateOf(false) }
    val ambil = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { berkas += it.filter { u -> u !in berkas } }
    val siap = !sibuk && (teks.isNotBlank() || berkas.isNotEmpty())
    fun lepas() {
        val t = teks.trim(); val b = berkas.toList(); teks = ""; berkas.clear(); sibuk = true
        p.coba({ if (teks.isEmpty()) teks = t; if (berkas.isEmpty()) berkas += b; sibuk = false }) { kirim(t, bacaBerkas(c, b)); sibuk = false }
    }
    Column(modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(w.angkat).border(1.dp, w.garis, RoundedCornerShape(24.dp)).padding(6.dp)) {
        if (berkas.isNotEmpty()) Row(Modifier.horizontalScroll(rememberScrollState()).padding(start = 8.dp, top = 4.dp), Arrangement.spacedBy(6.dp)) { berkas.forEach { u -> Row(Modifier.clip(RoundedCornerShape(14.dp)).background(w.petak).padding(start = 12.dp), verticalAlignment = Alignment.CenterVertically) { val nama = remember(u) { namaBerkas(c, u) }; Text(nama, Modifier.widthIn(max = 200.dp), style = gaya.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis); TombolIkon(R.drawable.ic_close, "Lepas $nama") { berkas -= u } } } }
        BasicTextField(teks, { teks = it }, Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(horizontal = 12.dp, vertical = 12.dp).testTag("kotak-pesan").semantics { contentDescription = petunjuk }, maxLines = 7, textStyle = gaya.bodyLarge.copy(color = w.tinta), cursorBrush = SolidColor(w.aksen), keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences), decorationBox = { d -> Box { if (teks.isEmpty()) Text(petunjuk, color = w.redup, style = gaya.bodyLarge); d() } })
        Row(verticalAlignment = Alignment.CenterVertically) {
            TombolIkon(R.drawable.ic_add, "Lampirkan file") { ambil.launch(arrayOf("*/*")) }
            daftarProyek?.let { l ->
                var buka by remember { mutableStateOf(false) }
                Box(Modifier.weight(1f)) { Row(Modifier.clip(RoundedCornerShape(18.dp)).clickable(role = Role.Button, onClickLabel = "Pilih proyek") { buka = true }.heightIn(min = 48.dp).padding(horizontal = 10.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) { Ikon(R.drawable.ic_project, warna = w.redup, ukuran = 18.dp); Text(proyek?.nama ?: "Tanpa proyek", color = w.redup, style = gaya.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                    DropdownMenu(buka, { buka = false }, containerColor = w.angkat) { (listOf<Proyek?>(null) + l).forEach { x -> DropdownMenuItem({ Column { Text(x?.nama ?: "Tanpa proyek", style = gaya.titleSmall); Text(x?.keterangan ?: "Dijawab agent utama", color = w.redup, style = gaya.bodySmall) } }, { buka = false; pilihProyek(x?.id) }) } } }
            }
            if (daftarProyek == null) Spacer(Modifier.weight(1f))
            if (jalan) TombolIkon(R.drawable.ic_stop, "Hentikan", klik = henti)
            IconButton({ lepas() }, Modifier.size(48.dp), siap) { Box(Modifier.size(42.dp).clip(CircleShape).background(if (siap) w.aksen else w.petak), Alignment.Center) { Icon(painterResource(R.drawable.ic_send), "Kirim", Modifier.size(20.dp), if (siap) w.diAksen else w.redup) } }
        }
    }
}
