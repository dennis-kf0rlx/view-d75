package org.dsh.d75settings.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.delay
import org.dsh.d75settings.domain.CatalogSetting
import org.dsh.d75settings.domain.Formatting
import org.dsh.d75settings.domain.Taxonomy
import org.dsh.d75settings.domain.Value
import org.dsh.d75settings.domain.defaultValue
import org.dsh.d75settings.domain.isHighRisk
import org.dsh.d75settings.ui.theme.D75Danger
import org.dsh.d75settings.ui.theme.D75Ok
import org.dsh.d75settings.ui.theme.D75Outline
import org.dsh.d75settings.ui.theme.D75Primary
import org.dsh.d75settings.ui.theme.D75Star
import org.dsh.d75settings.ui.theme.D75Secondary
import org.dsh.d75settings.ui.theme.D75Tertiary
import org.dsh.d75settings.ui.theme.D75Surface
import org.dsh.d75settings.ui.theme.D75Surface2
import org.dsh.d75settings.ui.theme.D75Text
import org.dsh.d75settings.ui.theme.D75Text2
import org.dsh.d75settings.ui.theme.D75Text3
import org.dsh.d75settings.ui.theme.D75Warn

/**
 * Main settings screen: app bar + banner + search + sticky-header section list +
 * status strip + sticky apply bar. Mirrors the approved prototype layout.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SettingsScreen(vm: SettingsViewModel) {
    val ui by vm.ui.collectAsStateWithLifecycle()

    // --- profile import/export SAF launchers ---
    // MIME list includes text/plain + extension fallbacks because mail/file managers
    // mislabel JSON; no storage permission needed (SAF grants per-URI read access).
    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri -> uri?.let { vm.importFromUri(it) } }
    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json"),
    ) { uri -> uri?.let { vm.exportToUri(it) } }

    // Auto-dismiss message.
    LaunchedEffect(ui.message?.id) {
        if (ui.message != null) {
            delay(3500)
            vm.consumeMessage()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFF2B0A24), Color(0xFF140812), Color(0xFF1E0A06))
                )
            ),
    ) {
        AppTopBar(
            onOrder = { vm.showOrder(true) },
            onAbout = { vm.showAbout(true) },
            onRead = { vm.readFromBluetooth() },
            reading = ui.readingBridge,
            connected = ui.bridgeConnected,
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(2.dp)
                .background(Brush.horizontalGradient(listOf(D75Primary, D75Secondary, D75Tertiary))),
        )

        if (!ui.bannerDismissed && ui.transport == "NONE") {
            ProtoBanner(onDismiss = { vm.dismissBanner() })
        }

        SearchField(value = ui.searchQuery, onValueChange = vm::setSearch)

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextButton(onClick = vm::collapseAll, contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp, vertical = 2.dp)) {
                Text("Collapse all", color = D75Primary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            }
            TextButton(onClick = vm::expandAll, contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp, vertical = 2.dp)) {
                Text("Expand all", color = D75Text3, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            }
        }

        Box(modifier = Modifier.weight(1f)) {
            SettingsList(vm, ui)
        }

        if (ui.staged.isNotEmpty()) {
            ApplyBar(vm, ui)
        }
    }

    // Overlays
    val openId = ui.openDetailId
    if (openId != null) {
        vm.setting(openId)?.let { s -> DetailSheet(s, vm, ui) }
    }
    if (ui.showDescription) {
        // Manual description window; its Dialog window renders above the open sheet.
        vm.setting(ui.openDetailId)?.let { s ->
            ui.descriptions[s.id]?.let { d ->
                DescriptionDialog(s, d) { vm.showDescription(false) }
            }
        }
    }
    if (ui.confirmHighRisk) {
        ConfirmHighRiskDialog(vm, ui)
    }
    if (ui.showAbout) {
        AboutDialog(vm, ui)
    }
    if (ui.showOrder) {
        OrderSheet(
            vm = vm,
            ui = ui,
            onImport = {
                vm.showOrder(false)
                importLauncher.launch(
                    arrayOf(
                        "application/json",
                        "text/csv",
                        "text/comma-separated-values",
                        "text/plain",
                        "*.json",
                        "*.csv",
                    ),
                )
            },
            onExport = {
                vm.showOrder(false)
                vm.showExportWarning(true)
            },
        )
    }
    if (ui.showExportWarning) {
        ExportWarningDialog(
            settingCount = vm.settings.size,
            onConfirm = {
                vm.showExportWarning(false)
                val stamp = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date())
                exportLauncher.launch("thd75-profile-$stamp.json")
            },
            onDismiss = { vm.showExportWarning(false) },
        )
    }
    ui.profilePreview?.let { preview ->
        ProfileSheet(vm, preview)
    }
    ui.message?.let { t -> ToastOverlay(t) }
}

// ---------------------------------------------------------------- app bar

@Composable
private fun AppTopBar(onOrder: () -> Unit, onAbout: () -> Unit, onRead: () -> Unit, reading: Boolean, connected: Boolean) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(Brush.horizontalGradient(listOf(Color(0xFF4A0B3F), Color(0xFF7A1E22), Color(0xFF3F1A05))))
            .padding(horizontal = 4.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "TH-D75 Settings",
            color = D75Text,
            fontSize = 23.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.weight(1f).padding(start = 4.dp),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        TextButton(onClick = onRead, enabled = !reading, contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 6.dp, vertical = 2.dp)) {
            Text(
                text = if (reading) "Reading…" else if (connected) "Read" else "Connect",
                color = if (reading) D75Text3 else if (connected) D75Ok else D75Danger,
                fontWeight = FontWeight.SemiBold,
            )
        }
        IconButton(onClick = onOrder) {
            Icon(Icons.Filled.Settings, contentDescription = "Layout & profiles", tint = D75Text2)
        }
        TextButton(onClick = onAbout, contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 6.dp, vertical = 2.dp)) {
            Text("About", color = Color(0xFF9E9E9E), fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun ProtoBanner(onDismiss: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(D75Surface2)
            .padding(start = 14.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("ⓘ", color = D75Primary, fontSize = 17.sp)
        Spacer(Modifier.width(8.dp))
        Text(
            text = "No radio connected. Showing catalog defaults — tap Connect to connect.",
            color = D75Text2,
            fontSize = 14.5.sp,
            modifier = Modifier.weight(1f),
        )
        IconButton(onClick = onDismiss) {
            Icon(Icons.Filled.Close, contentDescription = "Dismiss", tint = D75Text3, modifier = Modifier.size(18.dp))
        }
    }
}

// ---------------------------------------------------------------- search

@Composable
private fun SearchField(value: String, onValueChange: (String) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 14.dp, end = 14.dp, top = 10.dp, bottom = 6.dp)
            .heightIn(min = 66.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(D75Surface2)
            .border(1.dp, D75Outline, RoundedCornerShape(24.dp))
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Filled.Search, contentDescription = null, tint = D75Text3, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(10.dp))
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            modifier = Modifier.weight(1f),
            singleLine = true,
            textStyle = MaterialTheme.typography.bodyMedium.copy(color = D75Text, fontSize = 18.sp),
            cursorBrush = SolidColor(D75Primary),
            decorationBox = { inner ->
                Box {
                    if (value.isEmpty()) {
                        Text("Search name, keyword, menu #…", color = D75Text3, fontSize = 18.sp)
                    }
                    inner()
                }
            },
        )
        if (value.isNotEmpty()) {
            IconButton(onClick = { onValueChange("") }) {
                Icon(Icons.Filled.Close, contentDescription = "Clear search", tint = D75Text3, modifier = Modifier.size(18.dp))
            }
        }
    }
}

// ---------------------------------------------------------------- list

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SettingsList(vm: SettingsViewModel, ui: SettingsUiState) {
    val all = vm.settings
    val byId = remember(all) { all.associateBy { it.id } }
    val query = ui.searchQuery.trim()

    LazyColumn(modifier = Modifier.fillMaxSize()) {
        if (query.isNotEmpty()) {
            val hits = all.filter { vm.matchesQuery(it, query) && vm.isVisible(vm.sectionOf(it)) }
            item(key = "search_head") {
                SearchResultsHeader(hits.size, all.size, query)
            }
            if (hits.isEmpty()) {
                item(key = "no_hits") {
                    EmptyHint("No settings match “$query”. Try a label word, keyword, or menu number (e.g. 510).")
                }
            }
            hits.forEach { s ->
                item(key = "hit_${s.id}") {
                    val section = vm.sectionOf(s)
                    val crumb = Formatting.breadcrumb(
                        sectionTitle = section.title,
                        subgroup = Taxonomy.subgroupOf(s.id),
                        menu = s.menu,
                    )
                    SettingRow(
                        setting = s,
                        committed = ui.values[s.id],
                        staged = ui.staged[s.id],
                        isFav = s.id in ui.favorites,
                        isUnverified = s.id in ui.unverified,
                        crumb = crumb,
                        onClick = { vm.openDetail(s.id) },
                        onToggleFav = { vm.toggleFavorite(s.id) },
                    )
                }
            }
        } else {
            for (section in vm.visibleSections()) {
                val count = if (section.virtual) ui.favorites.size
                else all.count { vm.sectionOf(it) == section }
                val highCount = if (section.virtual) {
                    all.count { it.id in ui.favorites && it.isHighRisk() }
                } else {
                    all.count { vm.sectionOf(it) == section && it.isHighRisk() }
                }
                val collapsed = section in ui.collapsedSections

                item(key = "sec_${section.id}") {
                    SectionHeader(
                        section = section,
                        count = count,
                        highRiskCount = highCount,
                        collapsed = collapsed,
                        onClick = { vm.toggleSection(section) },
                    )
                }
                if (collapsed) continue

                if (section.virtual) {
                    val favs = all.filter { it.id in ui.favorites }
                    if (favs.isEmpty()) {
                        item(key = "fav_empty") {
                            EmptyHint("No favorites yet — tap ☆ on any setting to pin it here.")
                        }
                    }
                    favs.forEach { s ->
                        item(key = "fav_${s.id}") {
                            SettingRow(
                                setting = s,
                                committed = ui.values[s.id],
                                staged = ui.staged[s.id],
                                isFav = true,
                                isUnverified = s.id in ui.unverified,
                                crumb = null,
                                onClick = { vm.openDetail(s.id) },
                                onToggleFav = { vm.toggleFavorite(s.id) },
                            )
                        }
                    }
                } else {
                    val placed = mutableSetOf<String>()
                    val groups = Taxonomy.subOrder[section].orEmpty()
                    for (g in groups) {
                        val ids = g.ids.filter { byId.containsKey(it) }
                        ids.forEach { placed.add(it) }
                        if (ids.isEmpty()) continue
                        val subKey = "${section.id}|${g.name}"
                        val subCollapsed = subKey in ui.collapsedSubgroups
                        item(key = "sub_$subKey") {
                            SubgroupLabel(
                                name = g.name,
                                count = ids.size,
                                collapsed = subCollapsed,
                                onClick = { vm.toggleSubgroup(subKey) },
                            )
                        }
                        if (subCollapsed) continue
                        for (id in ids) {
                            val s = byId[id] ?: continue
                            item(key = "row_$id") {
                                SettingRow(
                                    setting = s,
                                    committed = ui.values[id],
                                    staged = ui.staged[id],
                                    isFav = id in ui.favorites,
                                    isUnverified = id in ui.unverified,
                                    crumb = null,
                                    onClick = { vm.openDetail(id) },
                                    onToggleFav = { vm.toggleFavorite(id) },
                                )
                            }
                        }
                    }
                    // Safety net: any setting in this section not covered by a subgroup.
                    all.filter { vm.sectionOf(it) == section && it.id !in placed }.forEach { s ->
                        item(key = "left_${s.id}") {
                            SettingRow(
                                setting = s,
                                committed = ui.values[s.id],
                                staged = ui.staged[s.id],
                                isFav = s.id in ui.favorites,
                                isUnverified = s.id in ui.unverified,
                                crumb = null,
                                onClick = { vm.openDetail(s.id) },
                                onToggleFav = { vm.toggleFavorite(s.id) },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SearchResultsHeader(shown: Int, total: Int, query: String) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.background)
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        Text(
            "Search results — $shown of $total",
            color = D75Text2,
            fontSize = 15.5.sp,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

@Composable
private fun SectionHeader(
    section: Taxonomy.Section,
    count: Int,
    highRiskCount: Int,
    collapsed: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 74.dp)
            .background(MaterialTheme.colorScheme.background)
            .border(1.dp, D75Outline)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = if (collapsed) "▸" else "▾",
            color = D75Text3,
            fontSize = 14.5.sp,
            modifier = Modifier.width(16.dp),
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = section.title,
            color = D75Text,
            fontSize = 18.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.weight(1f),
        )
        if (highRiskCount > 0) {
            Text("⚠$highRiskCount", color = D75Warn, fontSize = 14.5.sp, modifier = Modifier.padding(end = 8.dp))
        }
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(12.dp))
                .background(D75Surface2)
                .border(1.dp, D75Outline, RoundedCornerShape(12.dp))
                .padding(horizontal = 9.dp, vertical = 2.dp),
        ) {
            Text("$count", color = D75Text2, fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun SubgroupLabel(name: String, count: Int, collapsed: Boolean, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .clickable(onClick = onClick)
            .padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = if (collapsed) "▸" else "▾",
            color = D75Text3,
            fontSize = 11.sp,
            modifier = Modifier.width(12.dp),
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = name.uppercase(),
            color = D75Text3,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.14.sp,
            modifier = Modifier.weight(1f),
        )
        Text("$count", color = D75Text3, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun SettingRow(
    setting: CatalogSetting,
    committed: Value?,
    staged: Value?,
    isFav: Boolean,
    isUnverified: Boolean,
    crumb: String?,
    onClick: () -> Unit,
    onToggleFav: () -> Unit,
) {
    val shown = staged ?: committed ?: setting.defaultValue()
    val isStaged = staged != null
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 74.dp)
            .background(MaterialTheme.colorScheme.surface)
            .clickable(onClick = onClick)
            .padding(start = 20.dp, end = 4.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                setting.label,
                color = D75Text,
                fontSize = 18.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (crumb != null) {
                Text(
                    crumb,
                    color = D75Text3,
                    fontSize = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (setting.isHighRisk()) {
            Icon(
                Icons.Filled.Warning,
                contentDescription = "High risk — confirm on apply",
                tint = D75Warn,
                modifier = Modifier.size(16.dp).padding(end = 4.dp),
            )
        }
        if (isUnverified) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .border(1.dp, D75Danger, RoundedCornerShape(8.dp))
                    .padding(horizontal = 6.dp, vertical = 1.dp),
            ) {
                Text("unverified", color = D75Danger, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.width(6.dp))
        }
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(end = 4.dp)) {
            if (isStaged) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(D75Primary),
                )
                Spacer(Modifier.width(6.dp))
            }
            Text(
                text = Formatting.formatValue(setting, shown),
                color = if (isStaged) D75Primary else D75Text2,
                fontSize = 16.sp,
                fontWeight = if (isStaged) FontWeight.SemiBold else FontWeight.Normal,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        IconButton(onClick = onToggleFav) {
            Icon(
                imageVector = if (isFav) Icons.Filled.Star else Icons.Filled.StarBorder,
                contentDescription = if (isFav) "Remove from favorites" else "Add to favorites",
                tint = if (isFav) D75Star else D75Text3,
            )
        }
    }
}

@Composable
private fun EmptyHint(text: String) {
    Text(
        text,
        color = D75Text3,
        fontSize = 16.sp,
        modifier = Modifier.padding(horizontal = 20.dp, vertical = 18.dp),
    )
}

// ---------------------------------------------------------------- status + apply bar

@Composable
private fun ApplyBar(vm: SettingsViewModel, ui: SettingsUiState) {
    val n = ui.dirtyCount
    val highCount = ui.staged.keys.count { vm.setting(it)?.isHighRisk() == true }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(D75Surface2)
            .border(1.dp, D75Warn.copy(alpha = 0.35f))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    buildString {
                        append("$n change")
                        if (n > 1) append("s")
                        append(" staged")
                    },
                    color = D75Text,
                    fontSize = 16.sp,
                )
                if (highCount > 0) {
                    Spacer(Modifier.width(6.dp))
                    Text("· ⚠$highCount high-risk", color = D75Warn, fontSize = 15.5.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
        TextButton(onClick = { vm.discardAll() }, enabled = !ui.applying) {
            Text("Discard", color = D75Danger, fontWeight = FontWeight.SemiBold)
        }
        Spacer(Modifier.width(4.dp))
        TextButton(
            onClick = { vm.requestApply() },
            enabled = !ui.applying,
            colors = androidx.compose.material3.ButtonDefaults.textButtonColors(
                contentColor = MaterialTheme.colorScheme.onPrimary,
                containerColor = D75Primary,
            ),
        ) {
            Text(if (ui.applying) "Writing…" else "Apply & verify", fontWeight = FontWeight.Bold)
        }
    }
}

// ---------------------------------------------------------------- toast

@Composable
private fun ToastOverlay(toast: UiMessage) {
    val accent = when (toast.kind) {
        MessageKind.OK -> D75Ok
        MessageKind.ERR -> D75Danger
        MessageKind.INFO -> D75Primary
    }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 76.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(D75Surface2)
            .border(1.dp, D75Outline, RoundedCornerShape(12.dp)),
    ) {
        Row(modifier = Modifier.padding(12.dp)) {
            Box(
                modifier = Modifier
                    .size(width = 4.dp, height = 20.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(accent),
            )
            Spacer(Modifier.width(10.dp))
            Text(toast.text, color = D75Text, fontSize = 16.sp, modifier = Modifier.weight(1f))
        }
    }
}
