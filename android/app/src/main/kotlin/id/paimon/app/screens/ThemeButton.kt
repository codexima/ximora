package id.paimon.app.screens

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
import id.paimon.app.R
import id.paimon.app.ThemeChoice
import id.paimon.app.ui.AppIcon
import id.paimon.app.ui.AppIconButton
import id.paimon.app.ui.LocalPaimonColors

/** A sun or a moon, whichever is on now. Its menu picks light, dark, or the phone's own setting. */
@Composable
fun ThemeButton() {
    val activity = LocalActivity.current ?: return; var expanded by remember { mutableStateOf(false) }; var choice by remember { mutableStateOf(ThemeChoice.read(activity)) }
    Box {
        AppIconButton(if (isSystemInDarkTheme()) R.drawable.ic_dark else R.drawable.ic_light, "Mode tampilan") { expanded = true }
        DropdownMenu(expanded, { expanded = false }, containerColor = LocalPaimonColors.current.raised) {
            listOf(Triple(ThemeChoice.Light, "Terang", R.drawable.ic_light), Triple(ThemeChoice.Dark, "Gelap", R.drawable.ic_dark), Triple(ThemeChoice.Phone, "Ikut HP", R.drawable.ic_phone)).forEach { (option, name, icon) ->
                DropdownMenuItem({ Text(name) }, { expanded = false; choice = option; option.apply(activity) }, Modifier.semantics { selected = choice == option }, { AppIcon(icon) }, { if (choice == option) AppIcon(R.drawable.ic_check) })
            }
        }
    }
}
