package org.dsh.d75settings.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.dsh.d75settings.domain.Formatting
import org.dsh.d75settings.domain.Value
import org.dsh.d75settings.ui.theme.D75Danger
import org.dsh.d75settings.ui.theme.D75Outline
import org.dsh.d75settings.ui.theme.D75Primary
import org.dsh.d75settings.ui.theme.D75Surface2
import org.dsh.d75settings.ui.theme.D75Text
import org.dsh.d75settings.ui.theme.D75Text2
import org.dsh.d75settings.ui.theme.D75Text3
import org.dsh.d75settings.ui.theme.D75Warn

/** One preview row: label + breadcrumb, current → new (or the error reason). */
data class ProfilePreviewRow(
    val settingId: String?,
    val label: String,
    val breadcrumb: String,
    val currentText: String,
    /** Pre-formatted new value; null for error rows. */
    val newText: String?,
    /** Coerced value for staging; null for error rows. */
    val value: Value?,
    val error: String?,
    val note: String?,
    val highRisk: Boolean,
    val matching: Boolean,
)

/** Everything the preview sheet renders for one parsed profile. */
data class ProfileSheetState(
    val fileName: String,
    val description: String?,
    /** Non-null when the profile's radio.catalogSchema differs from the app's. */
    val schemaNote: String?,
    val rows: List<ProfilePreviewRow>,
    val toStage: Int,
    val alreadyMatching: Int,
    val skipped: Int,
    val highRiskCount: Int,
    /** True when a staged radio.BluetoothOnOff=false would trip the BT-off guard at apply. */
    val btGuardWarning: Boolean,
    val disconnected: Boolean,
)

/**
 * Tall profile preview sheet: file name + description + schema note, summary
 * counts, disconnected banner, scrollable rows (current → new, red error rows,
 * ⚠ high-risk), Cancel / Stage buttons. Preview + staging work disconnected;
 * Apply still requires Bluetooth via the existing runApply check.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileSheet(vm: SettingsViewModel, preview: ProfileSheetState) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = vm::dismissProfilePreview,
        sheetState = sheetState,
        modifier = Modifier.fillMaxHeight(0.94f),
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp)
                .padding(bottom = 24.dp),
        ) {
            Text(
                "Import profile",
                color = D75Text3,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.2.sp,
            )
            Text(
                preview.fileName,
                color = D75Text,
                fontSize = 21.5.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            preview.description?.let {
                Text(it, color = D75Text2, fontSize = 15.sp)
            }
            preview.schemaNote?.let {
                Text(it, color = D75Warn, fontSize = 14.sp)
            }
            Spacer(Modifier.heightIn(min = 8.dp))
            Text(
                buildString {
                    append("${preview.toStage} to stage")
                    append(" · ${preview.alreadyMatching} already matching")
                    append(" · ${preview.skipped} skipped")
                    if (preview.highRiskCount > 0) append(" · ⚠${preview.highRiskCount} high-risk")
                },
                color = D75Text,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.heightIn(min = 8.dp))
            if (preview.disconnected) {
                InfoBanner(
                    "Not connected — “current” values are catalog defaults. You can stage now; " +
                        "Apply & verify needs the radio connected. Tapping Read/Connect replaces " +
                        "current values and clears staged changes.",
                )
                Spacer(Modifier.heightIn(min = 8.dp))
            }
            if (preview.btGuardWarning) {
                InfoBanner(
                    "⚠ This profile turns Bluetooth OFF while you are connected over Bluetooth. " +
                        "Staging is fine, but Apply will be refused by the safety guard.",
                    warn = true,
                )
                Spacer(Modifier.heightIn(min = 8.dp))
            }

            LazyColumn(
                modifier = Modifier.weight(1f, fill = false),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                // No stable keys: duplicate-error rows would collide.
                items(preview.rows) { row ->
                    ProfileRowItem(row)
                }
            }

            Spacer(Modifier.heightIn(min = 12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.End,
            ) {
                TextButton(onClick = vm::dismissProfilePreview) {
                    Text("Cancel", color = D75Text2, fontWeight = FontWeight.SemiBold)
                }
                Spacer(Modifier.width(8.dp))
                Button(
                    onClick = vm::stageProfile,
                    enabled = preview.toStage > 0,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = D75Primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                    ),
                ) {
                    Text(
                        if (preview.toStage > 0) "Stage ${preview.toStage} changes" else "Nothing to stage",
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }
    }
}

@Composable
private fun ProfileRowItem(row: ProfilePreviewRow) {
    val error = row.error != null
    val dimmed = row.matching && !error
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 7.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    row.label,
                    color = when {
                        error -> D75Text2
                        dimmed -> D75Text3
                        else -> D75Text
                    },
                    fontSize = 16.sp,
                    fontWeight = if (dimmed || error) FontWeight.Normal else FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (row.breadcrumb.isNotBlank()) {
                    Text(
                        row.breadcrumb,
                        color = D75Text3,
                        fontSize = 12.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (row.highRisk && !error) {
                Text("⚠", color = D75Warn, fontSize = 16.sp, modifier = Modifier.padding(start = 6.dp))
            }
        }
        if (error) {
            Text(
                row.error ?: "",
                color = D75Danger,
                fontSize = 14.5.sp,
                modifier = Modifier.padding(top = 2.dp),
            )
        } else if (row.matching) {
            Text(
                "${row.currentText} · = same",
                color = D75Text3,
                fontSize = 14.5.sp,
                modifier = Modifier.padding(top = 2.dp),
            )
        } else {
            Text(
                buildString {
                    append(row.currentText)
                    append("  →  ")
                    append(row.newText ?: "")
                },
                color = if (row.highRisk) D75Warn else D75Primary,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(top = 2.dp),
            )
        }
        row.note?.let {
            Text(it, color = D75Text3, fontSize = 12.5.sp, modifier = Modifier.padding(top = 1.dp))
        }
    }
}

@Composable
private fun InfoBanner(text: String, warn: Boolean = false) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(D75Surface2)
            .border(
                1.dp,
                if (warn) D75Warn.copy(alpha = 0.5f) else D75Outline,
                RoundedCornerShape(12.dp),
            )
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text, color = if (warn) D75Warn else D75Text2, fontSize = 14.sp)
    }
}

/**
 * Export warning: the file contains personal data (callsigns, positions, beacon
 * text). Shown before the SAF CreateDocument picker.
 */
@Composable
fun ExportWarningDialog(settingCount: Int, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Export settings", color = D75Warn) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "The file will contain your current $settingCount settings, including " +
                        "callsigns, positions and beacon text — personal data.",
                    color = D75Text,
                    fontSize = 16.sp,
                )
                Text(
                    "It is written where you choose; view-d75 uploads nothing (the app has no " +
                        "network permission). Treat the file like a spare key to your radio setup.",
                    color = D75Text2,
                    fontSize = 15.sp,
                )
            }
        },
        confirmButton = {
            Button(onClick = onConfirm) {
                Text("Choose file…", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = D75Text2)
            }
        },
        containerColor = MaterialTheme.colorScheme.surface,
    )
}