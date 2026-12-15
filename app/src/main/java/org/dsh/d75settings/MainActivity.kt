package org.dsh.d75settings

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.lifecycle.viewmodel.compose.viewModel
import org.dsh.d75settings.ui.SettingsScreen
import org.dsh.d75settings.ui.SettingsViewModel
import org.dsh.d75settings.ui.theme.D75Theme

/**
 * Single-activity Compose entry point. The ViewModel owns the catalog + staged
 * state; "Open with" VIEW intents (profile files) funnel through [pendingUri]
 * into `vm.importFromUri` — cold start (onCreate) and warm (onNewIntent, which
 * requires launchMode=singleTask so staged edits survive) alike. Nothing is
 * ever auto-applied: the import only opens the preview sheet.
 */
class MainActivity : ComponentActivity() {

    private var pendingUri by mutableStateOf<Uri?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        handleViewIntent(intent)
        setContent {
            val baseDensity = LocalDensity.current
            CompositionLocalProvider(
                LocalDensity provides Density(baseDensity.density, baseDensity.fontScale * 1.25f),
            ) {
                D75Theme {
                    val vm: SettingsViewModel = viewModel()
                    val uri = pendingUri
                    LaunchedEffect(uri) {
                        if (uri != null) {
                            vm.importFromUri(uri)
                            pendingUri = null
                        }
                    }
                    SettingsScreen(vm)
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleViewIntent(intent)
    }

    /** ACTION_VIEW content:// or file:// uri → pending profile import (never auto-applied). */
    private fun handleViewIntent(intent: Intent?) {
        if (intent?.action == Intent.ACTION_VIEW) {
            intent.data?.let { pendingUri = it }
        }
    }
}