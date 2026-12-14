package org.dsh.d75settings.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.dsh.d75settings.domain.CatalogSetting
import org.dsh.d75settings.domain.Formatting
import org.dsh.d75settings.domain.Taxonomy
import org.dsh.d75settings.domain.Value
import org.dsh.d75settings.domain.isHighRisk
import org.dsh.d75settings.ui.theme.D75Danger
import org.dsh.d75settings.ui.theme.D75Outline
import org.dsh.d75settings.ui.theme.D75Primary
import org.dsh.d75settings.ui.theme.D75Surface2
import org.dsh.d75settings.ui.theme.D75Text
import org.dsh.d75settings.ui.theme.D75Text2
import org.dsh.d75settings.ui.theme.D75Text3
import org.dsh.d75settings.ui.theme.D75Warn

/**
 * Consolidated high-risk confirm dialog: lists every staged high-risk setting
 * (label, section, old → new) before anything is written. PLAN §1 safety gate.
 */
@Composable
fun ConfirmHighRiskDialog(vm: SettingsViewModel, ui: SettingsUiState) {
    val rows = ui.staged.keys.mapNotNull { id ->
        val s = vm.setting(id) ?: return@mapNotNull null
        if (!s.isHighRisk()) return@mapNotNull null
        Triple(s, vm.sectionOf(s), id)
    }
    AlertDialog(
        onDismissRequest = vm::cancelConfirm,
        title = { Text("High-risk changes", color = D75Warn) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "These staged settings can affect radio operation. Review before applying:",
                    color = D75Text2,
                    fontSize = 15.5.sp,
                )
                for ((s, section, id) in rows) {
                    val old = ui.values[id]?.let { Formatting.formatValue(s, it) } ?: "—"
                    val new = ui.staged[id]?.let { Formatting.formatValue(s, it) } ?: "—"
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(D75Surface2, MaterialTheme.shapes.small)
                            .border(1.dp, D75Warn.copy(alpha = 0.4f), MaterialTheme.shapes.small)
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                    ) {
                        Text(s.label, color = D75Text, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                        Text(
                            "$section · $old → $new",
                            color = D75Text2,
                            fontSize = 15.sp,
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = vm::confirmHighRiskApply) {
                Text("Apply anyway", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = vm::cancelConfirm) {
                Text("Cancel", color = D75Text2)
            }
        },
        containerColor = MaterialTheme.colorScheme.surface,
    )
}

/** About dialog: what the app is, version, catalog, connection, safety, privacy, manual. */
@Composable
fun AboutDialog(vm: SettingsViewModel, ui: SettingsUiState) {
    val ctx = LocalContext.current
    val version = remember {
        try {
            ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName ?: "unknown"
        } catch (e: Exception) {
            "unknown"
        }
    }
    AlertDialog(
        onDismissRequest = { vm.showAbout(false) },
        title = { Text("About TH-D75 Settings") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    "A phone-first editor for every Kenwood TH-D75 setting. Search or browse all " +
                        "${vm.settings.size} MCP settings, read them from the radio over Bluetooth SPP, " +
                        "change them and apply with read-back verification.",
                    color = D75Text,
                    fontSize = 16.sp,
                )
                AboutLine("Version", version)
                AboutLine(
                    "Catalog",
                    "schema v${ui.schemaVersion} · ${vm.settings.size} settings" +
                        (if (ui.catalogVersion.isNotBlank()) " · generated ${ui.catalogVersion}" else ""),
                )
                AboutLine(
                    "Connection",
                    when {
                        !ui.bridgeConnected -> "Not connected"
                        ui.transport == "BT" -> "Bluetooth SPP"
                        else -> "LAN bridge (settings-ui)"
                    },
                )
                AboutLine(
                    "Safety",
                    "Changes are staged; nothing is written until Apply & verify. Only changed pages are " +
                        "written and immediately read back — a mismatch keeps changes staged. Turning " +
                        "Bluetooth off over a Bluetooth connection is refused.",
                )
                AboutLine(
                    "On-device",
                    "Favorites, section order and collapse state stay on this phone. No analytics, no " +
                        "logging, and no network use beyond the radio link.",
                )
                AboutLine(
                    "Manual",
                    "docs/VIEW-D75-USER-MANUAL.pdf — one page per setting with what it is, input help " +
                        "and clickable references.",
                )
                AboutLine("Tested on", "Kenwood TH-D75 firmware 1.03 over Bluetooth SPP")
            }
        },
        confirmButton = {
            TextButton(onClick = { vm.showAbout(false) }) {
                Text("Close", color = D75Primary)
            }
        },
        containerColor = MaterialTheme.colorScheme.surface,
    )
}

@Composable
private fun AboutLine(label: String, value: String) {
    Column {
        Text(label, color = D75Primary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        Text(value, color = D75Text2, fontSize = 15.sp)
    }
}

/** Section order panel: reorder (Favorites pinned on top), show/hide, reset. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OrderSheet(vm: SettingsViewModel, ui: SettingsUiState) {
    ModalBottomSheet(onDismissRequest = { vm.showOrder(false) }) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp)
                .padding(bottom = 24.dp),
        ) {
            Text(
                "Section order",
                color = D75Text,
                fontSize = 21.5.sp,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                "Favorites stays pinned on top. Arrows reorder; the eye toggles visibility.",
                color = D75Text3,
                fontSize = 15.sp,
            )
            Spacer(Modifier.heightIn(min = 10.dp))
            ui.sectionOrder.forEachIndexed { i, section ->
                val visible = vm.isVisible(section)
                val pinned = section == Taxonomy.Section.FAVORITES
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            section.title,
                            color = if (visible) D75Text else D75Text3,
                            fontSize = 18.sp,
                            fontWeight = if (visible) FontWeight.SemiBold else FontWeight.Normal,
                        )
                        Text(
                            if (pinned) "pinned" else section.id,
                            color = D75Text3,
                            fontSize = 14.sp,
                        )
                    }
                    if (!pinned) {
                        IconButton(
                            onClick = { vm.moveSection(section, up = true) },
                            enabled = i > 1, // index 1 sits right under pinned Favorites
                        ) {
                            Icon(
                                Icons.Filled.KeyboardArrowUp,
                                contentDescription = "Move ${section.title} up",
                                tint = if (i > 1) D75Text2 else D75Text3,
                            )
                        }
                        IconButton(
                            onClick = { vm.moveSection(section, up = false) },
                            enabled = i < ui.sectionOrder.lastIndex,
                        ) {
                            Icon(
                                Icons.Filled.KeyboardArrowDown,
                                contentDescription = "Move ${section.title} down",
                                tint = if (i < ui.sectionOrder.lastIndex) D75Text2 else D75Text3,
                            )
                        }
                        IconButton(onClick = { vm.toggleSectionVisible(section) }) {
                            Icon(
                                imageVector = if (visible) Icons.Filled.Visibility else Icons.Filled.VisibilityOff,
                                contentDescription = if (visible) "Hide ${section.title}" else "Show ${section.title}",
                                tint = if (visible) D75Primary else D75Text3,
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.heightIn(min = 8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = vm::resetOrder) {
                    Text("Reset to plan order", color = D75Primary)
                }
                Spacer(Modifier.weight(1f))
                Button(onClick = { vm.showOrder(false) }) {
                    Text("Done")
                }
            }
        }
    }
}