package org.dsh.d75settings.ui

import android.Manifest
import android.app.Application
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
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
import org.dsh.d75settings.domain.Formatting
import org.dsh.d75settings.domain.Taxonomy
import org.dsh.d75settings.domain.Taxonomy.Section
import org.dsh.d75settings.domain.Value
import org.dsh.d75settings.domain.defaultValue
import org.dsh.d75settings.domain.isHighRisk
import org.dsh.d75settings.transport.BtSppTransport
import org.dsh.d75settings.transport.HttpBridge
import org.dsh.d75settings.transport.RadioRead
import org.dsh.d75settings.transport.RadioWrite
import org.dsh.d75settings.transport.MockRadio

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
    val showAbout: Boolean = false,
    val showOrder: Boolean = false,
    val confirmHighRisk: Boolean = false,
    val applying: Boolean = false,
    val readingBridge: Boolean = false,
    val bridgeConnected: Boolean = false,
    val bridgeInfo: String = "",
    /** MOCK | BRIDGE | BT — which transport supplied the current values. */
    val transport: String = "MOCK",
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

    /** MOCK transport seam (PLAN §3.3). Seeded + unit-tested; M1 does not call it for real I/O. */
    val mockRadio: MockRadio = MockRadio()

    private val prefsRepo: PrefsRepository = PrefsRepository.create(app)

    private val _ui = MutableStateFlow(SettingsUiState())
    val ui: StateFlow<SettingsUiState> = _ui.asStateFlow()

    private var toastSeq = 0L

    private val BRIDGE_URL = "http://127.0.0.1:8098" // M2 test: adb reverse tcp:8098 tcp:8098 (LAN AP isolation blocks phone->M18)

    init {
        catalogFile = runCatching { loadCatalog() }.getOrElse { CatalogFile() }
        settings = catalogFile.settings
        byId = settings.associateBy { it.id }
        mockRadio.seed(catalogFile)
        val committed = settings.associate { it.id to it.defaultValue() }
        _ui.value = _ui.value.copy(
            loading = false,
            catalogVersion = catalogFile.generated,
            schemaVersion = catalogFile.schema_version,
            values = committed,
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

    fun closeDetail() = _ui.update { it.copy(openDetailId = null) }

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

    // --- M2: read over the HTTP bridge (settings-ui on the LAN owns the radio) ---

    /** M4: read all settings straight from the radio over Bluetooth Classic SPP. */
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

    fun readFromBridge() {
        if (_ui.value.readingBridge) return
        _ui.update { it.copy(readingBridge = true) }
        viewModelScope.launch {
            val result = runCatching {
                withContext(Dispatchers.IO) { HttpBridge.readAll(BRIDGE_URL, settings) }
            }
            result.onSuccess { r ->
                _ui.update { st ->
                    st.copy(
                        readingBridge = false,
                        bridgeConnected = true,
                        bridgeInfo = "bridge ${r.model} ${r.firmware} · read @ ${r.readAt}",
                        transport = "BRIDGE",
                        values = r.values,
                        staged = emptyMap(),
                        unverified = emptySet(),
                    )
                }
                showMessage("Read ${r.values.size} values from radio (bridge)", MessageKind.OK)
            }.onFailure { e ->
                _ui.update { it.copy(readingBridge = false, bridgeConnected = false, bridgeInfo = "") }
                showMessage("Bridge read failed: ${e.message}", MessageKind.ERR)
            }
        }
    }

    fun readFromRadio(id: String) {
        revertValue(id)
        val s = byId[id] ?: return
        val cur = _ui.value.values[id] ?: return
        showMessage("Read from radio (mock): " + Formatting.formatValue(s, cur), MessageKind.INFO)
    }

    fun discardAll() {
        _ui.update { it.copy(staged = emptyMap(), unverified = emptySet()) }
        showMessage("Discarded all staged changes.", MessageKind.INFO)
    }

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
    fun btGuardBlocked(): Boolean {
        // Live in M4: the active transport is Bluetooth when values came over SPP.
        val transportIsBluetooth = _ui.value.transport == "BT"
        val staged = _ui.value.staged["radio.BluetoothOnOff"]
        return transportIsBluetooth && staged is Value.Flag && !staged.v
    }

    private fun runApply(ids: List<String>) {
        val mode = _ui.value.transport
        val stagedNow = _ui.value.staged
        val changes = ids.associateWith { stagedNow[it]!! }
        when (mode) {
            "BT" -> { btApply(changes); return }
            "BRIDGE" -> { bridgeApply(changes); return }
        }
        viewModelScope.launch {
            _ui.update { it.copy(applying = true) }
            delay(APPLY_SIM_MS)
            _ui.update { st ->
                val values = st.values.toMutableMap()
                for (id in ids) st.staged[id]?.let { values[id] = it }
                val staged = st.staged.toMutableMap(); ids.forEach { staged.remove(it) }
                st.copy(
                    applying = false,
                    values = values,
                    staged = staged,
                    unverified = st.unverified - ids.toSet(),
                    message = nextMessage(
                        "Verify passed — ${ids.size} written & read back OK. Radio released (mock).",
                        MessageKind.OK,
                    ),
                )
            }
        }
    }

    /** M4: write staged changes over Bluetooth SPP with read-back verify. */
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

    /** M3: write staged changes through the HTTP bridge; server backs up and verifies. */
    private fun bridgeApply(changes: Map<String, Value>) {
        viewModelScope.launch {
            _ui.update { it.copy(applying = true) }
            val res = runCatching {
                withContext(Dispatchers.IO) { HttpBridge.apply(BRIDGE_URL, changes, confirmHighRisk = true) }
            }
            res.onSuccess { r ->
                _ui.update { st ->
                    val values = st.values.toMutableMap()
                    for ((id, el) in r.values) {
                        val setting = byId[id] ?: continue
                        values[id] = when (setting.type) {
                            "toggle" -> Value.Flag(el.jsonPrimitive.booleanOrNull ?: false)
                            "select", "number" -> Value.Num(el.jsonPrimitive.intOrNull ?: 0)
                            else -> Value.Text(el.jsonPrimitive.contentOrNull ?: "")
                        }
                    }
                    st.copy(
                        applying = false,
                        values = values,
                        staged = emptyMap(),
                        unverified = emptySet(),
                        bridgeInfo = "bridge TH-D75 · wrote ${r.written} verified ${r.verified}",
                        message = nextMessage(
                            "Verify passed — ${r.written} written & read back OK" +
                                if (r.settingsMode) " (session held)" else " (radio released)",
                            MessageKind.OK,
                        ),
                    )
                }
            }.onFailure { e ->
                _ui.update { it.copy(applying = false) }
                _ui.update { st -> st.copy(message = nextMessage("Apply failed: ${e.message}", MessageKind.ERR)) }
            }
        }
    }

    // --- dialogs / banner ---

    fun showAbout(show: Boolean) = _ui.update { it.copy(showAbout = show) }
    fun showOrder(show: Boolean) = _ui.update { it.copy(showOrder = show) }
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
        private const val APPLY_SIM_MS = 700L
        private val DEFAULT_FAVORITES = setOf(
            "aprs.MyCallsign",
            "aprs.BeaconTxInterval",
            "radio.BacklightTimer",
            "gps.BatterySaver",
        )
    }
}
