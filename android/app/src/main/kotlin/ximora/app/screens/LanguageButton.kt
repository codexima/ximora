package ximora.app.screens

import androidx.compose.foundation.layout.Box
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import ximora.app.LanguageChoice
import ximora.app.R
import ximora.app.tr
import ximora.app.ui.AppIcon
import ximora.app.ui.AppIconButton
import ximora.app.ui.LocalAppColors

/** The interface's language. A language is always listed under its own name, so it can be found from the wrong one. */
@Composable
fun LanguageButton() {
    val c = LocalContext.current; var expanded by remember { mutableStateOf(false) }; var choice by remember { mutableStateOf(LanguageChoice.read(c)) }
    Box {
        AppIconButton(R.drawable.ic_language, tr("Language")) { expanded = true }
        DropdownMenu(expanded, { expanded = false }, containerColor = LocalAppColors.current.raised) {
            listOf(LanguageChoice.Indonesian to "Indonesia", LanguageChoice.English to "English", LanguageChoice.Phone to tr("Follow phone")).forEach { (option, name) ->
                DropdownMenuItem({ Text(name) }, { expanded = false; choice = option; option.apply(c) }, Modifier.semantics { selected = choice == option }, trailingIcon = { if (choice == option) AppIcon(R.drawable.ic_check) })
            }
        }
    }
}
