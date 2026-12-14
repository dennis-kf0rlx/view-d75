package org.dsh.d75settings.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

/**
 * Dark-first Material 3 theme. The app is deliberately dark-only (matches the web
 * console's high-contrast dark theme); there is no light variant in M1.
 */
private val D75DarkColors = darkColorScheme(
    primary = D75Primary,
    onPrimary = D75OnPrimary,
    primaryContainer = D75PrimaryDim,
    onPrimaryContainer = D75Text,
    secondary = D75Secondary,
    onSecondary = D75OnPrimary,
    secondaryContainer = D75Surface3,
    onSecondaryContainer = D75Text,
    tertiary = D75Tertiary,
    onTertiary = D75OnPrimary,
    background = D75Screen,
    onBackground = D75Text,
    surface = D75Surface,
    onSurface = D75Text,
    surfaceVariant = D75Surface2,
    onSurfaceVariant = D75Text2,
    outline = D75Outline,
    outlineVariant = D75Outline2,
    inverseSurface = D75Text,
    inverseOnSurface = D75Screen,
    error = D75Danger,
    onError = D75OnPrimary,
    errorContainer = D75Surface2,
    onErrorContainer = D75Danger,
)

@Composable
fun D75Theme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = D75DarkColors,
        content = content,
    )
}
