package ximora.app.screens

import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.isSystemInDarkTheme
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
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import ximora.app.tr
import ximora.app.R
import ximora.app.ThemeChoice
import ximora.app.ui.AppIcon
import ximora.app.ui.AppIconButton
import ximora.app.ui.LocalAppColors

/** A sun or a moon, whichever is on now. Its menu picks light, dark, or the phone's own setting. */
@Composable
fun ThemeButton() {
    val activity = LocalActivity.current ?: return; var expanded by remember { mutableStateOf(false) }; var choice by remember { mutableStateOf(ThemeChoice.read(activity)) }
    Box {
        AppIconButton(if (isSystemInDarkTheme()) R.drawable.ic_dark else R.drawable.ic_light, tr("Appearance")) { expanded = true }
        DropdownMenu(expanded, { expanded = false }, containerColor = LocalAppColors.current.raised) {
            listOf(Triple(ThemeChoice.Light, tr("Light"), R.drawable.ic_light), Triple(ThemeChoice.Dark, tr("Dark"), R.drawable.ic_dark), Triple(ThemeChoice.Phone, tr("Follow phone"), R.drawable.ic_phone)).forEach { (option, name, icon) ->
                DropdownMenuItem({ Text(name) }, { expanded = false; choice = option; option.apply(activity) }, Modifier.semantics { selected = choice == option }, { AppIcon(icon) }, { if (choice == option) AppIcon(R.drawable.ic_check) })
            }
        }
    }
}
