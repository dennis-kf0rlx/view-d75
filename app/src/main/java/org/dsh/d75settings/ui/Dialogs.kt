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
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
                    fontSize = 13.sp,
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
                        Text(s.label, color = D75Text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                        Text(
                            "$section · $old → $new",
                            color = D75Text2,
                            fontSize = 12.5.sp,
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

/** About dialog: build/catalog info + the debug toggle for simulated verify failure. */
@Composable
fun AboutDialog(vm: SettingsViewModel, ui: SettingsUiState) {
    AlertDialog(
        onDismissRequest = { vm.showAbout(false) },
        title = { Text("About TH-D75 Settings") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    "Version 0.1.0-mock — M1 (mock transport, no radio hardware).",
                    color = D75Text,
                    fontSize = 13.5.sp,
                )
                Text(
                    "Catalog: schema v${ui.schemaVersion} · ${vm.settings.size} settings" +
                        (if (ui.catalogVersion.isNotBlank()) " · generated ${ui.catalogVersion}" else ""),
                    color = D75Text2,
                    fontSize = 12.5.sp,
                )
                Text(
                    "Favorites, section order, and collapse state persist on-device (DataStore). " +
                        "Nothing is logged.",
                    color = D75Text3,
                    fontSize = 12.sp,
                )
                Spacer(Modifier.heightIn(min = 6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "Simulate verify failure",
                            color = D75Text,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            "Debug: the next Apply & verify reports a read-back mismatch " +
                                "and keeps changes staged (one-shot).",
                            color = D75Text3,
                            fontSize = 12.sp,
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    Switch(
                        checked = ui.simulateVerifyFailure,
                        onCheckedChange = vm::setSimulateVerifyFailure,
                    )
                }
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
                fontSize = 18.sp,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                "Favorites stays pinned on top. Arrows reorder; the eye toggles visibility.",
                color = D75Text3,
                fontSize = 12.5.sp,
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
                            fontSize = 15.sp,
                            fontWeight = if (visible) FontWeight.SemiBold else FontWeight.Normal,
                        )
                        Text(
                            if (pinned) "pinned" else section.id,
                            color = D75Text3,
                            fontSize = 11.5.sp,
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