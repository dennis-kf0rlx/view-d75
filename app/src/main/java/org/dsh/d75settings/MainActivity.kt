package org.dsh.d75settings

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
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
            D75Theme {
                val vm: SettingsViewModel = viewModel()
                SettingsScreen(vm)
            }
        }
    }
}