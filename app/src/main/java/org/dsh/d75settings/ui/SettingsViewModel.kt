package org.dsh.d75settings.ui

import android.Manifest
import android.app.Application
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.coroutines.launch
import org.dsh.d75settings.data.PrefsRepository
import org.dsh.d75settings.domain.CatalogFile
import org.dsh.d75settings.domain.CatalogParser
import org.dsh.d75settings.domain.CatalogSetting
import org.dsh.d75settings.domain.DescriptionsParser
import org.dsh.d75settings.domain.Formatting
import org.dsh.d75settings.domain.ProfileCsv
import org.dsh.d75settings.domain.ProfileExport
import org.dsh.d75settings.domain.ProfileImport
import org.dsh.d75settings.domain.ProfileParseOutcome
import org.dsh.d75settings.domain.ProfileRow
import org.dsh.d75settings.domain.SettingDescription
import org.dsh.d75settings.domain.Taxonomy
import org.dsh.d75settings.domain.Taxonomy.Section
import org.dsh.d75settings.domain.Value
import org.dsh.d75settings.domain.defaultValue
import org.dsh.d75settings.domain.isHighRisk
import org.dsh.d75settings.transport.BtSppTransport
import org.dsh.d75settings.transport.RadioRead
import org.dsh.d75settings.transport.RadioWrite
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException

enum class MessageKind { INFO, OK, ERR }

data class UiMessage(val id: Long, val text: String, val kind: MessageKind)

/** Single immutable snapshot of everything the screen renders. */
data class SettingsUiState(
    val loading: Boolean = true,
    val catalogVersion: String = "",
    val schemaVersion: Int = 0,
    val searchQuery: String = "",
    /** Committed (in-memory radio) values, id -> value. */
    val values: Map<String, Value> = emptyMap(),
    /** Staged (pending) changes, id -> value. */
    val staged: Map<String, Value> = emptyMap(),
    val unverified: Set<String> = emptySet(),
    val favorites: Set<String> = emptySet(),
    val sectionOrder: List<Section> = Taxonomy.defaultOrder,
    val hiddenSections: Set<Section> = emptySet(),
    val collapsedSections: Set<Section> = emptySet(),
    val collapsedSubgroups: Set<String> = emptySet(),
    val bannerDismissed: Boolean = false,
    val openDetailId: String? = null,
    /** Manual descriptions (what/input per setting id); static, loaded from the asset. */
    val descriptions: Map<String, SettingDescription> = emptyMap(),
    val showDescription: Boolean = false,
    val showAbout: Boolean = false,
    val showOrder: Boolean = false,
    /** Parsed profile awaiting preview/stage; null when no preview is open. */
    val profilePreview: ProfileSheetState? = null,
    val showExportWarning: Boolean = false,
    val confirmHighRisk: Boolean = false,
    val applying: Boolean = false,
    val readingBridge: Boolean = false,
    val bridgeConnected: Boolean = false,
    val bridgeInfo: String = "",
    /** NONE | BT — which transport supplied the current values. */
    val transport: String = "NONE",
    val message: UiMessage? = null,
) {
    /** Number of staged (pending) changes. */
    val dirtyCount: Int get() = staged.size
}

class SettingsViewModel(application: Application) : AndroidViewModel(application) {

    private val app: Application get() = getApplication()

    // --- catalog (static for the session) ---
    val catalogFile: CatalogFile
    val settings: List<CatalogSetting>
    private val byId: Map<String, CatalogSetting>

    private val prefsRepo: PrefsRepository = PrefsRepository.create(app)

    private val _ui = MutableStateFlow(SettingsUiState())
    val ui: StateFlow<SettingsUiState> = _ui.asStateFlow()

    private var toastSeq = 0L

    init {
        catalogFile = runCatching { loadCatalog() }.getOrElse { CatalogFile() }
        settings = catalogFile.settings
        byId = settings.associateBy { it.id }
        val committed = settings.associate { it.id to it.defaultValue() }
        val descriptions = runCatching { loadDescriptions() }.getOrElse { emptyMap() }
        _ui.value = _ui.value.copy(
            loading = false,
            catalogVersion = catalogFile.generated,
            schemaVersion = catalogFile.schema_version,
            values = committed,
            descriptions = descriptions,
        )
        loadPrefs()
        autoRead()
    }

    /** Connect at launch; on failure the user gets an error toast. */
    private fun autoRead() {
        if (Build.VERSION.SDK_INT >= 31 &&
            app.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED
        ) {
            showMessage("Bluetooth permission not granted — allow it, then tap Read.", MessageKind.ERR)
            return
        }
        readFromBluetooth()
    }

    private fun loadCatalog(): CatalogFile =
        app.assets.open(ASSET_CATALOG).bufferedReader().use { it.readText() }
            .let { CatalogParser.parse(it) }

    private fun loadDescriptions(): Map<String, SettingDescription> =
        app.assets.open(ASSET_DESCRIPTIONS).bufferedReader().use { it.readText() }
            .let { DescriptionsParser.parse(it) }

    private fun loadPrefs() {
        viewModelScope.launch {
            val p = prefsRepo.prefs.first()
            val firstRun = !p.initialized
            _ui.update { st ->
                st.copy(
                    favorites = if (firstRun) DEFAULT_FAVORITES else p.favorites,
                    sectionOrder = parseOrder(p.sectionOrder),
                    hiddenSections = parseSections(p.hiddenSections),
                    // Startup: everything folded; the user can expand from here.
                    collapsedSections = Section.values().toSet(),
                    collapsedSubgroups = Taxonomy.subOrder.flatMap { (sec, groups) ->
                        groups.map { "${sec.id}|${it.name}" }
                    }.toSet(),
                    bannerDismissed = p.bannerDismissed,
                )
            }
            if (firstRun) {
                // Persist the seeded defaults too — otherwise the next launch reads an
                // empty favorites set (initialized=true, favorites never written).
                prefsRepo.setFavorites(DEFAULT_FAVORITES)
                prefsRepo.setInitialized(true)
            }
        }
    }

    // --- derived helpers ---

    fun setting(id: String?): CatalogSetting? = id?.let { byId[it] }

    fun sectionOf(s: CatalogSetting): Section = Taxonomy.sectionOf(s.category, s.id)

    fun isVisible(section: Section): Boolean =
        section == Section.FAVORITES || section !in _ui.value.hiddenSections

    fun visibleSections(): List<Section> =
        _ui.value.sectionOrder.filter { isVisible(it) }

    fun matchesQuery(s: CatalogSetting, q: String): Boolean {
        if (q.isBlank()) return true
        val query = q.trim().lowercase()
        return s.label.lowercase().contains(query) ||
            s.keywords.lowercase().contains(query) ||
            s.menu.lowercase().contains(query)
    }

    // --- search ---

    fun setSearch(q: String) = _ui.update { it.copy(searchQuery = q) }

    // --- favorites ---

    fun toggleFavorite(id: String) {
        _ui.update { st ->
            val favs = st.favorites.toMutableSet()
            if (!favs.add(id)) favs.remove(id)
            st.copy(favorites = favs)
        }
        persist { it.setFavorites(_ui.value.favorites) }
    }

    // --- section / subgroup collapse ---

    fun collapseAll() {
        val sections = Section.values().toSet()
        val subgroups = Taxonomy.subOrder.flatMap { (sec, groups) ->
            groups.map { "${sec.id}|${it.name}" }
        }.toSet()
        _ui.update { it.copy(collapsedSections = sections, collapsedSubgroups = subgroups) }
        persist {
            it.setCollapsedSections(sections.map { s -> s.id }.toSet())
            it.setCollapsedSubgroups(subgroups)
        }
    }

    fun expandAll() {
        _ui.update { it.copy(collapsedSections = emptySet(), collapsedSubgroups = emptySet()) }
        persist {
            it.setCollapsedSections(emptySet())
            it.setCollapsedSubgroups(emptySet())
        }
    }

    fun toggleSection(section: Section) {
        _ui.update { st ->
            val c = st.collapsedSections.toMutableSet()
            if (!c.add(section)) c.remove(section)
            st.copy(collapsedSections = c)
        }
        persist { it.setCollapsedSections(_ui.value.collapsedSections.map { s -> s.id }.toSet()) }
    }

    fun toggleSubgroup(key: String) {
        _ui.update { st ->
            val c = st.collapsedSubgroups.toMutableSet()
            if (!c.add(key)) c.remove(key)
            st.copy(collapsedSubgroups = c)
        }
        persist { it.setCollapsedSubgroups(_ui.value.collapsedSubgroups) }
    }

    // --- section order panel ---

    fun moveSection(section: Section, up: Boolean) {
        if (section == Section.FAVORITES) return
        _ui.update { st ->
            val order = st.sectionOrder.toMutableList()
            val i = order.indexOf(section)
            if (i < 0) return@update st
            val j = if (up) i - 1 else i + 1
            if (j < 0 || j >= order.size || order[j] == Section.FAVORITES) return@update st
            val tmp = order[i]; order[i] = order[j]; order[j] = tmp
            st.copy(sectionOrder = order)
        }
        persistOrder()
    }

    fun toggleSectionVisible(section: Section) {
        if (section == Section.FAVORITES) return
        _ui.update { st ->
            val h = st.hiddenSections.toMutableSet()
            if (!h.add(section)) h.remove(section)
            st.copy(hiddenSections = h)
        }
        persist { it.setHiddenSections(_ui.value.hiddenSections.map { s -> s.id }.toSet()) }
    }

    fun resetOrder() {
        _ui.update { it.copy(sectionOrder = Taxonomy.defaultOrder, hiddenSections = emptySet()) }
        persistOrder()
        persist { it.setHiddenSections(emptySet()) }
        showMessage("Section order reset to plan order.", MessageKind.INFO)
    }

    private fun persistOrder() =
        persist { it.setSectionOrder(_ui.value.sectionOrder.joinToString(",") { s -> s.id }) }

    // --- detail sheet ---

    fun openDetail(id: String) = _ui.update { it.copy(openDetailId = id) }

    fun closeDetail() = _ui.update { it.copy(openDetailId = null, showDescription = false) }

    // --- staging ---

    /** Stage a validated typed value. If it equals the committed value, it is unstaged. */
    fun stageValue(id: String, value: Value) {
        _ui.update { st ->
            val staged = st.staged.toMutableMap()
            val unv = st.unverified.toMutableSet()
            if (st.values[id] == value) staged.remove(id) else staged[id] = value
            unv.remove(id)
            st.copy(staged = staged, unverified = unv)
        }
    }

    fun revertValue(id: String) {
        _ui.update { st ->
            val staged = st.staged.toMutableMap(); staged.remove(id)
            st.copy(staged = staged, unverified = st.unverified - id)
        }
    }

    /** Read all settings straight from the radio over Bluetooth Classic SPP. */
    fun readFromBluetooth() {
        if (_ui.value.readingBridge) return
        _ui.update { it.copy(readingBridge = true, bridgeConnected = false, bridgeInfo = "") }
        viewModelScope.launch {
            val res = runCatching {
                withContext(Dispatchers.IO) {
                    val adapter = (app.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager)?.adapter
                        ?: error("no Bluetooth adapter")
                    if (!adapter.isEnabled) error("Bluetooth is off")
                    val transport = BtSppTransport(adapter)
                    RadioRead.readAll(transport, settings)
                }
            }
            res.onSuccess { values ->
                _ui.update { st ->
                    st.copy(
                        readingBridge = false,
                        bridgeConnected = true,
                        bridgeInfo = "Bluetooth SPP · ${values.size} settings",
                        transport = "BT",
                        values = values,
                        staged = emptyMap(),
                        unverified = emptySet(),
                    )
                }
                showMessage("Read ${values.size} values over Bluetooth SPP", MessageKind.OK)
            }.onFailure { e ->
                _ui.update { it.copy(readingBridge = false) }
                showMessage("Bluetooth read failed: ${e.message}", MessageKind.ERR)
            }
        }
    }

    /** Re-read one setting straight from the radio over Bluetooth. */
    fun readFromRadio(id: String) {
        val s = byId[id] ?: return
        if (_ui.value.readingBridge) return
        viewModelScope.launch {
            val res = runCatching {
                withContext(Dispatchers.IO) {
                    val adapter = (app.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager)?.adapter
                        ?: error("no Bluetooth adapter")
                    if (!adapter.isEnabled) error("Bluetooth is off")
                    RadioRead.readOne(BtSppTransport(adapter), s)
                }
            }
            res.onSuccess { v ->
                _ui.update { st ->
                    st.copy(
                        values = st.values + (id to v),
                        staged = st.staged - id,
                        unverified = st.unverified - id,
                    )
                }
                showMessage("Read ${s.label} from radio", MessageKind.OK)
            }.onFailure { e ->
                showMessage("Bluetooth read failed: ${e.message}", MessageKind.ERR)
            }
        }
    }

    fun discardAll() {
        _ui.update { it.copy(staged = emptyMap(), unverified = emptySet()) }
        showMessage("Discarded all staged changes.", MessageKind.INFO)
    }

    // --- profile import / export ------------------------------------------

    /**
     * Read a user-picked profile file (SAF uri), capped at [MAX_IMPORT_BYTES],
     * strict-UTF-8, dispatch JSON vs CSV, and open the preview sheet — or show
     * an error toast. Nothing is staged or applied here; the URI grant is
     * temporary and is never persisted.
     */
    fun importFromUri(uri: Uri) {
        viewModelScope.launch {
            val fileName = withContext(Dispatchers.IO) { queryFileName(uri) }
            val res = runCatching {
                withContext(Dispatchers.IO) {
                    val bytes = readCapped(uri)
                    val text = decodeUtf8Strict(bytes)
                    val trimmed = text.trimStart()
                    if (trimmed.startsWith("{") || trimmed.startsWith("[")) {
                        ProfileImport.parseJson(text, settings)
                    } else {
                        ProfileCsv.parse(text, settings)
                    }
                }
            }
            res.onSuccess { outcome ->
                when (outcome) {
                    is ProfileParseOutcome.Failure ->
                        showMessage("Import failed: ${outcome.message}", MessageKind.ERR)
                    is ProfileParseOutcome.Success -> {
                        val preview = buildPreview(outcome.result, fileName)
                        _ui.update { it.copy(profilePreview = preview) }
                    }
                }
            }.onFailure { e ->
                showMessage("Import failed: ${e.message ?: "cannot read file."}", MessageKind.ERR)
            }
        }
    }

    fun dismissProfilePreview() = _ui.update { it.copy(profilePreview = null) }

    fun showExportWarning(show: Boolean) = _ui.update { it.copy(showExportWarning = show) }

    /**
     * Merge the preview's valid rows into `staged`: last-wins over existing
     * staged entries for those ids; rows that already match the committed value
     * are skipped. Unrelated staged entries are preserved. Closes the sheet.
     */
    fun stageProfile() {
        val st0 = _ui.value
        val preview = st0.profilePreview ?: return
        val staged = st0.staged.toMutableMap()
        val unv = st0.unverified.toMutableSet()
        var n = 0
        for (row in preview.rows) {
            val id = row.settingId ?: continue
            val v = row.value ?: continue // error rows never stage
            if (st0.values[id] == v) continue // already matching — skip
            staged[id] = v // last-wins over any existing staged entry
            unv.remove(id)
            n++
        }
        _ui.update { it.copy(staged = staged, unverified = unv, profilePreview = null) }
        if (n > 0) {
            showMessage("$n changes staged — review, then Apply & verify", MessageKind.OK)
        } else {
            showMessage("Nothing to stage — all profile values already match.", MessageKind.INFO)
        }
    }

    /** Write all current (committed) values as canonical profile JSON to [uri]. */
    fun exportToUri(uri: Uri) {
        viewModelScope.launch {
            val res = runCatching {
                withContext(Dispatchers.IO) {
                    val st = _ui.value
                    val appVersion = runCatching {
                        app.packageManager.getPackageInfo(app.packageName, 0).versionName ?: "unknown"
                    }.getOrDefault("unknown")
                    val json = ProfileExport.build(
                        values = st.values,
                        settings = settings,
                        appVersion = appVersion,
                        catalogSchema = st.schemaVersion,
                    )
                    app.contentResolver.openOutputStream(uri, "w")?.use { out ->
                        out.write(json.toByteArray(Charsets.UTF_8))
                    } ?: error("Cannot open the destination for writing.")
                }
            }
            res.onSuccess {
                val name = queryFileName(uri)
                showMessage("Exported $name", MessageKind.OK)
            }.onFailure { e ->
                showMessage("Export failed: ${e.message ?: "cannot write file."}", MessageKind.ERR)
            }
        }
    }

    /** Build the preview state: per-row display text + summary counts. */
    private fun buildPreview(
        result: org.dsh.d75settings.domain.ProfileParseResult,
        fileName: String,
    ): ProfileSheetState {
        val st = _ui.value
        val rows = result.rows.map { row -> toPreviewRow(row, st.values) }
        val valid = rows.filter { it.error == null && it.value != null }
        val toStage = valid.count { st.values[it.settingId] != it.value }
        val matching = valid.size - toStage
        val skipped = rows.count { it.error != null }
        val highRisk = valid.count {
            it.highRisk && st.values[it.settingId] != it.value
        }
        val schemaNote = result.catalogSchema?.let {
            if (it != st.schemaVersion) {
                "Profile was made against catalog schema v$it (this app: v${st.schemaVersion}). " +
                    "Ids are the contract — anything unknown becomes an error row below."
            } else null
        }
        val btGuard = st.transport == "BT" &&
            result.rows.any {
                it.setting?.id == "radio.BluetoothOnOff" && it.value == Value.Flag(false)
            }
        return ProfileSheetState(
            fileName = fileName,
            description = result.description,
            schemaNote = schemaNote,
            rows = rows,
            toStage = toStage,
            alreadyMatching = matching,
            skipped = skipped,
            highRiskCount = highRisk,
            btGuardWarning = btGuard,
            disconnected = st.transport != "BT",
        )
    }

    private fun toPreviewRow(row: ProfileRow, current: Map<String, Value>): ProfilePreviewRow {
        val setting = row.setting
        val cur = setting?.let { current[it.id] }
        return ProfilePreviewRow(
            settingId = setting?.id,
            label = setting?.label ?: row.key,
            breadcrumb = setting?.let {
                Formatting.breadcrumb(sectionOf(it).title, Taxonomy.subgroupOf(it.id), it.menu)
            } ?: "",
            currentText = cur?.let { Formatting.formatValue(setting!!, it) } ?: "—",
            newText = if (row.error == null && setting != null && row.value != null) {
                Formatting.formatValue(setting, row.value)
            } else null,
            value = row.value,
            error = row.error,
            note = row.note,
            highRisk = setting?.isHighRisk() == true,
            matching = row.error == null && row.value != null && cur == row.value,
        )
    }

    /** Incremental read with a hard size cap (reject at cap+1, never buffer more). */
    private fun readCapped(uri: Uri): ByteArray {
        val input = app.contentResolver.openInputStream(uri) ?: error("Cannot open the file.")
        return input.use { ins ->
            val out = ByteArrayOutputStream()
            val buf = ByteArray(8192)
            var total = 0
            while (true) {
                val n = ins.read(buf)
                if (n < 0) break
                total += n
                if (total > MAX_IMPORT_BYTES) {
                    error("File is too large (limit is ${MAX_IMPORT_BYTES / 1024} KB).")
                }
                out.write(buf, 0, n)
            }
            out.toByteArray()
        }
    }

    /** Strict UTF-8 decode (invalid bytes are an error, not replacement chars); BOM stripped. */
    private fun decodeUtf8Strict(bytes: ByteArray): String {
        var start = 0
        if (bytes.size >= 3 &&
            bytes[0] == 0xEF.toByte() && bytes[1] == 0xBB.toByte() && bytes[2] == 0xBF.toByte()
        ) {
            start = 3 // UTF-8 BOM
        }
        return try {
            Charsets.UTF_8.newDecoder()
                .decode(ByteBuffer.wrap(bytes, start, bytes.size - start))
                .toString()
        } catch (e: CharacterCodingException) {
            error("File is not valid UTF-8.")
        }
    }

    /** Best-effort display name for toasts/preview header; never throws. */
    private fun queryFileName(uri: Uri): String =
        runCatching {
            app.contentResolver.query(uri, null, null, null, null)?.use { c ->
                val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0 && c.moveToFirst()) c.getString(idx) else null
            }
        }.getOrNull() ?: uri.lastPathSegment ?: "profile"

    // --- apply / verify simulation ---

    fun requestApply() {
        val st = _ui.value
        if (st.applying) return
        if (btGuardBlocked()) {
            showMessage(
                "Refusing: turning Bluetooth off would drop this Bluetooth session. Use USB or keep it on.",
                MessageKind.ERR,
            )
            return
        }
        val ids = st.staged.keys.toList()
        if (ids.isEmpty()) return
        val hasHigh = ids.any { byId[it]?.isHighRisk() == true }
        if (hasHigh) _ui.update { it.copy(confirmHighRisk = true) } else runApply(ids)
    }

    fun confirmHighRiskApply() {
        _ui.update { it.copy(confirmHighRisk = false) }
        runApply(_ui.value.staged.keys.toList())
    }

    fun cancelConfirm() = _ui.update { it.copy(confirmHighRisk = false) }

    /** True when a BluetoothOnOff=off change is staged AND the session runs over Bluetooth. */
    fun btGuardBlocked(): Boolean = isBtOffGuardBlocked(_ui.value.transport, _ui.value.staged)

    private fun runApply(ids: List<String>) {
        val stagedNow = _ui.value.staged
        val changes = ids.associateWith { stagedNow[it]!! }
        if (_ui.value.transport != "BT") {
            showMessage("Not connected over Bluetooth — tap Connect first. Nothing was written.", MessageKind.ERR)
            return
        }
        btApply(changes)
    }

    /** Write staged changes over Bluetooth SPP with read-back verify. */
    private fun btApply(changes: Map<String, Value>) {
        viewModelScope.launch {
            _ui.update { it.copy(applying = true) }
            val res = runCatching {
                withContext(Dispatchers.IO) {
                    val adapter = (app.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager)?.adapter
                        ?: error("no Bluetooth adapter")
                    val transport = BtSppTransport(adapter)
                    RadioWrite.apply(transport, settings, changes)
                }
            }
            res.onSuccess { written ->
                _ui.update { st ->
                    val values = st.values.toMutableMap()
                    st.staged.forEach { (id, v) -> values[id] = v }
                    st.copy(
                        applying = false,
                        values = values,
                        staged = emptyMap(),
                        unverified = emptySet(),
                        bridgeInfo = "Bluetooth SPP · verified ${changes.size}",
                        message = nextMessage(
                            "Verify passed — ${changes.size} written & read back OK (Bluetooth)",
                            MessageKind.OK,
                        ),
                    )
                }
            }.onFailure { e ->
                _ui.update { it.copy(applying = false) }
                _ui.update { st -> st.copy(message = nextMessage("Bluetooth write failed: ${e.message}", MessageKind.ERR)) }
            }
        }
    }


    // --- dialogs / banner ---

    fun showAbout(show: Boolean) = _ui.update { it.copy(showAbout = show) }
    fun showOrder(show: Boolean) = _ui.update { it.copy(showOrder = show) }
    fun showDescription(show: Boolean) = _ui.update { it.copy(showDescription = show) }
    fun dismissBanner() {
        _ui.update { it.copy(bannerDismissed = true) }
        persist { it.setBannerDismissed(true) }
    }

    // --- toast ---

    fun showMessage(text: String, kind: MessageKind) {
        _ui.update { it.copy(message = nextMessage(text, kind)) }
    }

    fun consumeMessage() = _ui.update { it.copy(message = null) }

    private fun nextMessage(text: String, kind: MessageKind): UiMessage =
        UiMessage(++toastSeq, text, kind)

    // --- prefs persistence ---

    private fun persist(block: suspend (PrefsRepository) -> Unit) {
        viewModelScope.launch { runCatching { block(prefsRepo) } }
    }

    private fun parseOrder(serialized: String): List<Section> {
        if (serialized.isBlank()) return Taxonomy.defaultOrder
        val byKey = Section.entries.associateBy { it.id }
        val parsed = serialized.split(",").mapNotNull { byKey[it.trim()] }.distinct().toMutableList()
        for (d in Taxonomy.defaultOrder) if (d !in parsed) parsed.add(d)
        // Favorites stays pinned on top.
        parsed.remove(Section.FAVORITES)
        parsed.add(0, Section.FAVORITES)
        return parsed
    }

    private fun parseSections(set: Set<String>): Set<Section> {
        val byKey = Section.entries.associateBy { it.id }
        return set.mapNotNull { byKey[it] }.toSet()
    }

    companion object {
        private const val ASSET_CATALOG = "catalog.json"
        private const val ASSET_DESCRIPTIONS = "descriptions.json"

        /** Import size cap: full export is ~20 KB, catalog 148 KB — 256 KB is generous. */
        const val MAX_IMPORT_BYTES = 256 * 1024

        /**
         * Pure BT-off-over-BT guard (testable without Android): refuse staging
         * apply of radio.BluetoothOnOff=false while the session runs over BT.
         */
        fun isBtOffGuardBlocked(transport: String, staged: Map<String, Value>): Boolean =
            transport == "BT" && staged["radio.BluetoothOnOff"] == Value.Flag(false)

        private val DEFAULT_FAVORITES = setOf(
            "aprs.MyCallsign",
            "aprs.BeaconTxInterval",
            "radio.BacklightTimer",
            "gps.BatterySaver",
        )
    }
}
