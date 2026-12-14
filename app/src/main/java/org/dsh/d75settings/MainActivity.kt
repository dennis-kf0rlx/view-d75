package org.dsh.d75settings

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.lifecycle.viewmodel.compose.viewModel
import org.dsh.d75settings.ui.SettingsScreen
import org.dsh.d75settings.ui.SettingsViewModel
import org.dsh.d75settings.ui.theme.D75Theme

/**
 * Single-activity Compose entry point. M1 is mock-only: no radio permissions, no
 * transport wiring — the ViewModel owns the catalog + staged state.
 */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            val baseDensity = LocalDensity.current
            CompositionLocalProvider(
                LocalDensity provides Density(baseDensity.density, baseDensity.fontScale * 1.25f),
            ) {
                D75Theme {
                    val vm: SettingsViewModel = viewModel()
                    SettingsScreen(vm)
                }
            }
        }
    }
}