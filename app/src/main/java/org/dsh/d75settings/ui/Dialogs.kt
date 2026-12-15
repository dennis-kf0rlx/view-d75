package org.dsh.d75settings.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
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
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import org.dsh.d75settings.domain.CatalogSetting
import org.dsh.d75settings.domain.Formatting
import org.dsh.d75settings.domain.SettingDescription
import org.dsh.d75settings.domain.Taxonomy
import org.dsh.d75settings.domain.Value
import org.dsh.d75settings.domain.isHighRisk
import org.dsh.d75settings.ui.theme.D75Danger
import org.dsh.d75settings.ui.theme.D75Outline
import org.dsh.d75settings.ui.theme.D75Primary
import org.dsh.d75settings.ui.theme.D75Secondary
import org.dsh.d75settings.ui.theme.D75Surface
import org.dsh.d75settings.ui.theme.D75Surface2
import org.dsh.d75settings.ui.theme.D75Tertiary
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

/** About dialog. */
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
        title = { Text("TH-D75 Settings") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    "Edit every TH-D75 menu setting from your phone over Bluetooth. All " +
                        "${vm.settings.size} settings, searchable by name or menu number.",
                    color = D75Text, fontSize = 16.sp,
                )
                Text(
                    "Version $version · catalog schema v${ui.schemaVersion}" +
                        (if (ui.catalogVersion.isNotBlank()) ", generated ${ui.catalogVersion}" else ""),
                    color = D75Text2, fontSize = 15.sp,
                )
                Text(
                    if (!ui.bridgeConnected) "Not connected to the radio." else "Connected over Bluetooth.",
                    color = D75Text2, fontSize = 15.sp,
                )
                Text(
                    "Nothing changes on the radio until you tap Apply & verify. Only the pages that " +
                        "changed get written, then read back to make sure they stuck.",
                    color = D75Text2, fontSize = 15.sp,
                )
                Text(
                    "Favorites and layout stay on this phone. Nothing is logged or sent anywhere.",
                    color = D75Text2, fontSize = 15.sp,
                )
                Text(
                    "Manual: docs/VIEW-D75-USER-MANUAL.pdf",
                    color = D75Text2, fontSize = 15.sp,
                )
                Text(
                    "Tested on TH-D75 firmware 1.03.",
                    color = D75Text3, fontSize = 14.sp,
                )
                Text(
                    "Written by DSH models: DeepSeek v4.1-Flash and local Qwen4-35B-A3B (c3).",
                    color = D75Text2, fontSize = 15.sp,
                )
                Text(
                    "Created, directed and supervised by Dennis Hill (KF0RLX). Human review and testing by Dennis Hill (KF0RLX).",
                    color = D75Text2, fontSize = 15.sp,
                )
                Text(
                    "MIT License. Provided as-is, without warranty of any kind. Use at your own risk.",
                    color = D75Text3, fontSize = 14.sp,
                )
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

/**
 * Manual description window for one setting: "what it does" + "how to set it" from
 * the bundled descriptions.json asset (generated from docs/manual-descriptions-v2.json).
 * Read-only; opens over the detail sheet. Outside tap / Back closes only this window.
 */
@Composable
fun DescriptionDialog(setting: CatalogSetting, description: SettingDescription, onClose: () -> Unit) {
    val section = Taxonomy.sectionOf(setting.category, setting.id)
    Dialog(
        onDismissRequest = onClose,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(20.dp),
            contentAlignment = Alignment.Center,
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 620.dp),
                shape = RoundedCornerShape(24.dp),
                color = D75Surface,
                border = BorderStroke(1.dp, D75Outline),
            ) {
                Column {
                    // Gradient accent bar: pink -> orange -> yellow
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(3.dp)
                            .background(Brush.horizontalGradient(listOf(D75Primary, D75Secondary, D75Tertiary))),
                    )
                    Column(modifier = Modifier.padding(22.dp)) {
                        // Header
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Filled.Info,
                                contentDescription = null,
                                tint = D75Text3,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                "FROM THE USER MANUAL",
                                color = D75Text3,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 1.5.sp,
                            )
                        }
                        Spacer(Modifier.heightIn(min = 8.dp))
                        Text(
                            setting.label,
                            color = D75Text,
                            fontSize = 22.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Spacer(Modifier.heightIn(min = 2.dp))
                        Text(
                            Formatting.breadcrumb(section.title, Taxonomy.subgroupOf(setting.id), setting.menu),
                            color = D75Text3,
                            fontSize = 14.5.sp,
                        )
                        Spacer(Modifier.heightIn(min = 12.dp))
                        Box(modifier = Modifier.fillMaxWidth().heightIn(min = 1.dp).background(D75Outline))
                        Spacer(Modifier.heightIn(min = 12.dp))
                        // Scrollable body
                        Column(
                            modifier = Modifier
                                .weight(1f, fill = false)
                                .verticalScroll(rememberScrollState()),
                        ) {
                            Text(
                                "WHAT IT DOES",
                                color = D75Text3,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.08.sp,
                            )
                            Spacer(Modifier.heightIn(min = 4.dp))
                            Text(
                                description.what,
                                color = D75Text,
                                fontSize = 16.sp,
                                lineHeight = 22.sp,
                            )
                            Spacer(Modifier.heightIn(min = 14.dp))
                            Text(
                                "HOW TO SET IT",
                                color = D75Text3,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.08.sp,
                            )
                            Spacer(Modifier.heightIn(min = 4.dp))
                            Text(
                                description.input,
                                color = D75Text,
                                fontSize = 16.sp,
                                lineHeight = 22.sp,
                            )
                        }
                        Spacer(Modifier.heightIn(min = 12.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End,
                        ) {
                            TextButton(onClick = onClose) {
                                Text("Close", color = D75Primary)
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Layout + profile actions panel, then section reorder (Favorites pinned on top), show/hide, reset. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OrderSheet(vm: SettingsViewModel, ui: SettingsUiState, onImport: () -> Unit, onExport: () -> Unit) {
    ModalBottomSheet(onDismissRequest = { vm.showOrder(false) }) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp)
                .padding(bottom = 24.dp),
        ) {
            Text(
                "Layout & profiles",
                color = D75Text,
                fontSize = 21.5.sp,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                "Favorites always stays on top. Arrows reorder; the eye toggles visibility.",
                color = D75Text3,
                fontSize = 15.sp,
            )
            Spacer(Modifier.heightIn(min = 10.dp))
            // --- profile actions (top rows; the gear sheet is not screenshotted in the manual) ---
            ActionRow(
                title = "Import profile…",
                subtitle = "Load a .json or .csv of settings — preview first, stage second.",
                onClick = onImport,
            )
            Spacer(Modifier.heightIn(min = 6.dp))
            ActionRow(
                title = "Export settings…",
                subtitle = "Save all ${vm.settings.size} current values to a file you choose.",
                onClick = onExport,
            )
            Spacer(Modifier.heightIn(min = 6.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 1.dp)
                    .background(D75Outline),
            )
            Spacer(Modifier.heightIn(min = 6.dp))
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
                            if (pinned) "always first" else section.id,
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

/** Tappable sheet row: title + subtitle, used for the profile import/export actions. */
@Composable
private fun ActionRow(title: String, subtitle: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .background(D75Surface2)
            .border(1.dp, D75Outline, MaterialTheme.shapes.medium)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, color = D75Text, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
            Text(subtitle, color = D75Text3, fontSize = 13.5.sp)
        }
        Text("›", color = D75Primary, fontSize = 22.sp, fontWeight = FontWeight.Bold)
    }
}