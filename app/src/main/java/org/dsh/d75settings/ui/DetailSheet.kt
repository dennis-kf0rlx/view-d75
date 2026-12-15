package org.dsh.d75settings.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.dsh.d75settings.domain.CatalogSetting
import org.dsh.d75settings.domain.Formatting
import org.dsh.d75settings.domain.Taxonomy
import org.dsh.d75settings.domain.ValidateResult
import org.dsh.d75settings.domain.Value
import org.dsh.d75settings.domain.ValueValidator
import org.dsh.d75settings.domain.defaultValue
import org.dsh.d75settings.domain.isHighRisk
import org.dsh.d75settings.domain.optionList
import org.dsh.d75settings.ui.theme.D75Danger
import org.dsh.d75settings.ui.theme.D75Outline
import org.dsh.d75settings.ui.theme.D75Primary
import org.dsh.d75settings.ui.theme.D75Star
import org.dsh.d75settings.ui.theme.D75Surface2
import org.dsh.d75settings.ui.theme.D75Surface3
import org.dsh.d75settings.ui.theme.D75Text
import org.dsh.d75settings.ui.theme.D75Text2
import org.dsh.d75settings.ui.theme.D75Text3
import org.dsh.d75settings.ui.theme.D75Warn

/**
 * Setting detail bottom sheet: breadcrumb + menu number, current value, a
 * type-appropriate control (select/toggle/number/text) with catalog-meta validation,
 * Revert, Apply & verify, and a help/hint line. Mirrors the prototype's detail sheet.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DetailSheet(setting: CatalogSetting, vm: SettingsViewModel, ui: SettingsUiState) {
    val committed = ui.values[setting.id] ?: setting.defaultValue()
    val staged = ui.staged[setting.id]
    val shown = staged ?: committed
    val isFav = setting.id in ui.favorites
    val section = vm.sectionOf(setting)
    val crumb = Formatting.breadcrumb(section.title, Taxonomy.subgroupOf(setting.id), setting.menu)
    val help = Formatting.metaHint(setting)

    // Local edit buffers for number/text, synced when the committed value changes
    // (apply / external revert) but NOT while typing (typing only mutates staged).
    var numText by remember(setting.id) { mutableStateOf(shown.asNumberString()) }
    var textInput by remember(setting.id) { mutableStateOf(shown.asTextString()) }
    var fieldError by remember(setting.id) { mutableStateOf<String?>(null) }
    LaunchedEffect(setting.id, committed) {
        val base = ui.staged[setting.id] ?: committed
        numText = base.asNumberString()
        textInput = base.asTextString()
    }

    ModalBottomSheet(
        onDismissRequest = { vm.closeDetail() },
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surface,
        dragHandle = {
            Box(
                modifier = Modifier
                    .padding(top = 10.dp, bottom = 2.dp)
                    .size(width = 36.dp, height = 4.dp)
                    .background(D75Text3.copy(alpha = 0.5f), RoundedCornerShape(2.dp)),
            )
        },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .navigationBarsPadding(),
        ) {
            // Pinned at the top: Re-read / Revert / Apply & verify, never scrolls away
            Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp).padding(top = 4.dp)) {
            // Actions
            Spacer(Modifier.heightIn(min = 12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = { vm.readFromRadio(setting.id) }) {
                    Text("↺ Re-read from radio", color = D75Primary, fontSize = 15.5.sp)
                }
                if (staged != null) {
                    TextButton(onClick = {
                        vm.revertValue(setting.id)
                        numText = committed.asNumberString()
                        textInput = committed.asTextString()
                        fieldError = null
                    }) {
                        Text("Revert", color = D75Primary, fontSize = 15.5.sp)
                    }
                }
            }
            if (staged != null) {
                Spacer(Modifier.heightIn(min = 8.dp))
                TextButton(
                    onClick = { vm.requestApply() },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    val n = ui.dirtyCount
                    Text("Apply & verify ($n)", color = D75Primary, fontWeight = FontWeight.Bold)
                }
            }            }
            Box(modifier = Modifier.fillMaxWidth().heightIn(min = 1.dp).background(D75Outline))
            Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp)) {
            // Breadcrumb + favorite star
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    crumb,
                    color = D75Text3,
                    fontSize = 15.sp,
                    modifier = Modifier.weight(1f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                IconButton(onClick = { vm.toggleFavorite(setting.id) }) {
                    Icon(
                        imageVector = if (isFav) Icons.Filled.Star else Icons.Filled.StarBorder,
                        contentDescription = if (isFav) "Remove from favorites" else "Add to favorites",
                        tint = if (isFav) D75Star else D75Text3,
                    )
                }
            }

            // Title + info (manual description) + risk chip
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    setting.label,
                    color = D75Text,
                    fontSize = 23.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (ui.descriptions.containsKey(setting.id)) {
                    IconButton(onClick = { vm.showDescription(true) }) {
                        Icon(
                            imageVector = Icons.Filled.Info,
                            contentDescription = "About this setting — what it does and how to set it",
                            tint = D75Text3,
                        )
                    }
                }
                if (setting.isHighRisk()) {
                    Spacer(Modifier.width(8.dp))
                    Box(
                        modifier = Modifier
                            .border(1.dp, D75Warn, RoundedCornerShape(10.dp))
                            .padding(horizontal = 8.dp, vertical = 2.dp),
                    ) {
                        Text("⚠ high-risk", color = D75Warn, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
            Spacer(Modifier.heightIn(min = 6.dp))

            // Current value
            Text(
                "Current (read from radio): ",
                color = D75Text2,
                fontSize = 16.sp,
            )
            Text(
                Formatting.formatValue(setting, committed),
                color = D75Text,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.heightIn(min = 12.dp))

            }
            Column(
                modifier = Modifier
                    .weight(1f, fill = false)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 18.dp),
            ) {
            }
            Column(
                modifier = Modifier
                    .weight(1f, fill = false)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 18.dp),
            ) {
            // Control
            Text(
                "NEW VALUE",
                color = D75Text3,
                fontSize = 14.5.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.08.sp,
            )
            Spacer(Modifier.heightIn(min = 8.dp))
            when {
                setting.type == "select" -> SelectControl(setting, shown, vm)
                setting.type == "toggle" || setting.meta.kind == "bool" || setting.meta.kind == "bit" ->
                    ToggleControl(setting, shown, vm)
                setting.type == "number" -> NumberControl(
                    setting = setting,
                    numText = numText,
                    onText = {
                        numText = it
                        val r = ValueValidator.validateNumberString(setting, it)
                        fieldError = (r as? ValidateResult.Err)?.message
                        if (r is ValidateResult.Ok) vm.stageValue(setting.id, r.value)
                    },
                    onStep = { delta ->
                        val cur = numText.toIntOrNull() ?: (committed as? Value.Num)?.v ?: 0
                        val next = (cur + delta * (setting.step ?: 1)).toString()
                        numText = next
                        val r = ValueValidator.validateNumberString(setting, next)
                        fieldError = (r as? ValidateResult.Err)?.message
                        if (r is ValidateResult.Ok) vm.stageValue(setting.id, r.value)
                    },
                )
                setting.type == "text" -> TextControl(
                    setting = setting,
                    textInput = textInput,
                    onText = {
                        textInput = it
                        val r = ValueValidator.validateTextString(setting, it)
                        fieldError = (r as? ValidateResult.Err)?.message
                        if (r is ValidateResult.Ok) vm.stageValue(setting.id, r.value)
                    },
                )
                else -> Text("Unsupported control type: ${setting.type}", color = D75Text2)
            }

            if (fieldError != null) {
                Spacer(Modifier.heightIn(min = 8.dp))
                Text(fieldError!!, color = D75Danger, fontSize = 15.5.sp, fontWeight = FontWeight.SemiBold)
            }

            // Staged line
            if (staged != null) {
                Spacer(Modifier.heightIn(min = 10.dp))
                Text(
                    "Staged: " + Formatting.formatValue(setting, staged),
                    color = D75Primary,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }

            // Help
            if (help.isNotBlank()) {
                Spacer(Modifier.heightIn(min = 14.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(D75Surface2, RoundedCornerShape(12.dp))
                        .border(1.dp, D75Outline, RoundedCornerShape(12.dp))
                        .padding(12.dp),
                ) {
                    Column {
                        Text(
                            "CATALOG HELP",
                            color = D75Text3,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.06.sp,
                        )
                        Spacer(Modifier.heightIn(min = 3.dp))
                        Text(help, color = D75Text2, fontSize = 15.sp)
                    }
                }
            }

            }
            Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp).padding(bottom = 16.dp)) {
            }
        }
    }
}

// ---------------------------------------------------------------- controls

@Composable
private fun SelectControl(setting: CatalogSetting, shown: Value, vm: SettingsViewModel) {
    val options = setting.optionList()
    val selectedRaw = (shown as? Value.Num)?.v
    Column(modifier = Modifier.fillMaxWidth()) {
        options.forEach { opt ->
            val selected = opt.raw == selectedRaw
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 64.dp)
                    .background(
                        if (selected) D75Primary.copy(alpha = 0.12f) else D75Surface2,
                        RoundedCornerShape(12.dp),
                    )
                    .border(
                        1.dp,
                        if (selected) D75Primary else D75Outline,
                        RoundedCornerShape(12.dp),
                    )
                    .clickable { vm.stageValue(setting.id, Value.Num(opt.raw)) }
                    .padding(horizontal = 14.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    opt.label,
                    color = if (selected) D75Primary else D75Text,
                    fontSize = 18.sp,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                    modifier = Modifier.weight(1f),
                )
                if (selected) {
                    Icon(Icons.Filled.Check, contentDescription = null, tint = D75Primary, modifier = Modifier.size(18.dp))
                }
            }
            Spacer(Modifier.heightIn(min = 6.dp))
        }
        if (options.isEmpty()) {
            Text("No options defined for this setting.", color = D75Text3, fontSize = 15.5.sp)
        }
    }
}

@Composable
private fun ToggleControl(setting: CatalogSetting, shown: Value, vm: SettingsViewModel) {
    val on = shown is Value.Flag && shown.v
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 72.dp)
            .background(D75Surface2, RoundedCornerShape(14.dp))
            .border(1.dp, D75Outline, RoundedCornerShape(14.dp))
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(if (on) "On" else "Off", color = D75Text, fontSize = 18.sp, modifier = Modifier.weight(1f))
        Switch(
            checked = on,
            onCheckedChange = { vm.stageValue(setting.id, Value.Flag(it)) },
            colors = SwitchDefaults.colors(
                checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                checkedTrackColor = D75Primary,
                uncheckedTrackColor = D75Surface3,
            ),
        )
    }
}

@Composable
private fun NumberControl(
    setting: CatalogSetting,
    numText: String,
    onText: (String) -> Unit,
    onStep: (Int) -> Unit,
) {
    val lo = setting.min ?: setting.meta.min ?: 0
    val hi = setting.max ?: setting.meta.max ?: 255
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        StepButton(label = "−", onClick = { onStep(-1) })
        Spacer(Modifier.width(8.dp))
        androidx.compose.material3.OutlinedTextField(
            value = numText,
            onValueChange = onText,
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            textStyle = androidx.compose.ui.text.TextStyle(fontSize = 20.sp),
            modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.width(8.dp))
        StepButton(label = "+", onClick = { onStep(1) })
    }
    Spacer(Modifier.heightIn(min = 6.dp))
    Text(
        "Allowed $lo – $hi" + (if (!setting.allowed_values.isNullOrEmpty()) " · restricted set" else ""),
        color = D75Text3,
        fontSize = 14.5.sp,
    )
}

@Composable
private fun StepButton(label: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(width = 66.dp, height = 66.dp)
            .background(D75Surface2, RoundedCornerShape(14.dp))
            .border(1.dp, D75Outline, RoundedCornerShape(14.dp))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, color = D75Text, fontSize = 26.5.sp)
    }
}

@Composable
private fun TextControl(setting: CatalogSetting, textInput: String, onText: (String) -> Unit) {
    val maxLen = setting.meta.length ?: setting.maxlength ?: 16
    val enc = setting.meta.encoding
    androidx.compose.material3.OutlinedTextField(
        value = textInput,
        onValueChange = onText,
        singleLine = true,
        textStyle = androidx.compose.ui.text.TextStyle(fontSize = 20.sp),
        modifier = Modifier.fillMaxWidth(),
    )
    Spacer(Modifier.heightIn(min = 6.dp))
    Text(
        buildString {
            append("${textInput.length} / $maxLen")
            if (!enc.isNullOrBlank() && !enc.equals("utf8", true) && !enc.equals("utf-8", true)) {
                append(" · $enc")
            }
        },
        color = D75Text3,
        fontSize = 14.5.sp,
    )
}

// ---------------------------------------------------------------- helpers

private fun Value.asNumberString(): String = when (this) {
    is Value.Num -> v.toString()
    is Value.Flag -> (if (v) 1 else 0).toString()
    is Value.Text -> v
}

private fun Value.asTextString(): String = when (this) {
    is Value.Text -> v
    is Value.Num -> v.toString()
    is Value.Flag -> (if (v) "1" else "0")
}
