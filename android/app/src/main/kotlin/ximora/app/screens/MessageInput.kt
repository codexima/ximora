package ximora.app.screens

import ximora.core.said
import ximora.core.SaidException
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
import ximora.app.tr
import ximora.app.R
import ximora.app.ui.AppIcon
import ximora.app.ui.LocalAppColors
import ximora.app.ui.AppIconButton
import ximora.core.Upload
import ximora.core.Project
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Read when sending, not when picking, so large files don't stay in memory. */
suspend fun readUploads(c: Context, uris: List<Uri>): List<Upload> = withContext(Dispatchers.IO) {
    var budget = 100L * 1024 * 1024
    uris.map { u ->
        budget -= uploadSize(c, u); if (budget < 0) throw SaidException(said("The files are too large. At most 100 MB at a time."))
        Upload(uploadName(c, u), c.contentResolver.getType(u) ?: "application/octet-stream", c.contentResolver.openInputStream(u)?.use { it.readBytes() } ?: throw SaidException(said("The file can't be read.")))
    }
}
private fun uploadSize(c: Context, u: Uri) = c.contentResolver.query(u, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { if (it.moveToFirst() && !it.isNull(0)) it.getLong(0) else 0L } ?: 0L
fun uploadName(c: Context, u: Uri) = c.contentResolver.query(u, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { if (it.moveToFirst()) it.getString(0) else null } ?: u.lastPathSegment ?: "file"

/**
 * The message box. `send` returns normally when the message arrived; otherwise the text goes back into the box, and
 * nothing is resent silently.
 */
@Composable
fun MessageInput(p: Navigator, hint: String, modifier: Modifier = Modifier, isRunning: Boolean = false, project: Project? = null, projectChoices: List<Project>? = null, onPickProject: (String?) -> Unit = {}, onStop: () -> Unit = {}, send: suspend (String, List<Upload>) -> Unit) {
    val w = LocalAppColors.current; val c = LocalContext.current; val type = MaterialTheme.typography
    var text by rememberSaveable { mutableStateOf("") }; val files = remember { mutableStateListOf<Uri>() }; var busy by remember { mutableStateOf(false) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { files += it.filter { u -> u !in files } }
    val ready = !busy && (text.isNotBlank() || files.isNotEmpty())
    fun submitDraft() {
        val t = text.trim(); val b = files.toList(); text = ""; files.clear(); busy = true
        p.attempt({ if (text.isEmpty()) text = t; if (files.isEmpty()) files += b; busy = false }) { send(t, readUploads(c, b)); busy = false }
    }
    Column(modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(w.raised).border(1.dp, w.hairline, RoundedCornerShape(24.dp)).padding(6.dp)) {
        if (files.isNotEmpty()) Row(Modifier.horizontalScroll(rememberScrollState()).padding(start = 8.dp, top = 4.dp), Arrangement.spacedBy(6.dp)) { files.forEach { u -> Row(Modifier.clip(RoundedCornerShape(14.dp)).background(w.tile).padding(start = 12.dp), verticalAlignment = Alignment.CenterVertically) { val name = remember(u) { uploadName(c, u) }; Text(name, Modifier.widthIn(max = 200.dp), style = type.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis); AppIconButton(R.drawable.ic_close, tr("Remove {name}", "name" to name)) { files -= u } } } }
        BasicTextField(text, { text = it }, Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(horizontal = 12.dp, vertical = 12.dp).testTag("message-input").semantics { contentDescription = hint }, maxLines = 7, textStyle = type.bodyLarge.copy(color = w.ink), cursorBrush = SolidColor(w.accent), keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences), decorationBox = { d -> Box { if (text.isEmpty()) Text(hint, color = w.muted, style = type.bodyLarge); d() } })
        Row(verticalAlignment = Alignment.CenterVertically) {
            AppIconButton(R.drawable.ic_add, tr("Attach a file")) { picker.launch(arrayOf("*/*")) }
            projectChoices?.let { l ->
                var expanded by remember { mutableStateOf(false) }
                Box(Modifier.weight(1f)) { Row(Modifier.clip(RoundedCornerShape(18.dp)).clickable(role = Role.Button, onClickLabel = tr("Choose a project")) { expanded = true }.heightIn(min = 48.dp).padding(horizontal = 10.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) { AppIcon(R.drawable.ic_project, color = w.muted, iconSize = 18.dp); Text(project?.name ?: tr("No project"), color = w.muted, style = type.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                    DropdownMenu(expanded, { expanded = false }, containerColor = w.raised) { (listOf<Project?>(null) + l).forEach { x -> DropdownMenuItem({ Column { Text(x?.name ?: tr("No project"), style = type.titleSmall); Text(x?.caption ?: tr("Answered by the main agent"), color = w.muted, style = type.bodySmall) } }, { expanded = false; onPickProject(x?.id) }) } } }
            }
            if (projectChoices == null) Spacer(Modifier.weight(1f))
            if (isRunning) AppIconButton(R.drawable.ic_stop, tr("Stop"), onTap = onStop)
            IconButton({ submitDraft() }, Modifier.size(48.dp), ready) { Box(Modifier.size(42.dp).clip(CircleShape).background(if (ready) w.accent else w.tile), Alignment.Center) { Icon(painterResource(R.drawable.ic_send), tr("Send"), Modifier.size(20.dp), if (ready) w.onAccent else w.muted) } }
        }
    }
}
