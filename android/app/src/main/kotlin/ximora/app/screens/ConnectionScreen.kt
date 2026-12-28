package ximora.app.screens

import android.webkit.WebView
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ximora.app.tr
import ximora.app.BuildConfig
import ximora.app.R
import ximora.app.ui.PickRow
import ximora.app.ui.TopBar
import ximora.app.ui.LocalAppColors
import ximora.app.ui.AppIconButton

@Composable
fun ConnectionScreen(p: Navigator) {
    val w = LocalAppColors.current; val type = MaterialTheme.typography; val engine = remember { WebView.getCurrentWebViewPackage()?.let { "${it.packageName} ${it.versionName}" } ?: tr("No WebView found") }
    Column(Modifier.fillMaxSize()) {
        TopBar(tr("Connection"), { AppIconButton(R.drawable.ic_back, tr("Back")) { p.goBack() } })
        Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp), Arrangement.spacedBy(12.dp)) {
            Text(tr("A practice server on this phone"), style = type.titleLarge)
            Text(tr("Every chat, project and artifact here is a sample. Nothing has been sent to Nouride on the VPS or to the internet, and it all starts over each time the app is closed."), style = type.bodyLarge)
            Text(tr("The connection to the VPS comes in a later version, once its route is ready."), color = w.muted, style = type.bodyLarge)
            PickRow(tr("Artifact sandbox test"), tr("Checks that pages made by the agent can't get out of their place"), icon = R.drawable.ic_test) { p.goTo(Destination("sandbox-test")) }
            Text("${p.app.appName.collectAsStateWithLifecycle().value} ${BuildConfig.VERSION_NAME}\n$engine", color = w.muted, style = type.bodySmall)
        }
    }
}
