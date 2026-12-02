package com.utkarsh.querii.ui

import android.app.Application
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.google.gson.Gson
import com.google.gson.JsonParser
import com.google.gson.reflect.TypeToken
import com.utkarsh.querii.QueriiApp
import com.utkarsh.querii.core.AiAgentEngine
import com.utkarsh.querii.core.PdfExporter
import com.utkarsh.querii.core.QueryBuilder
import com.utkarsh.querii.core.SchemaUtils
import com.utkarsh.querii.core.SheetImporter
import com.utkarsh.querii.model.AiAgentStep
import com.utkarsh.querii.model.AiChatMessage
import com.utkarsh.querii.model.AiChatSession
import com.utkarsh.querii.model.AiSettings
import com.utkarsh.querii.model.ColumnMeta
import com.utkarsh.querii.model.ColumnStats
import com.utkarsh.querii.model.CsvEditorState
import com.utkarsh.querii.model.CustomPdfStyle
import com.utkarsh.querii.model.CustomReport
import com.utkarsh.querii.model.DestructiveActionInfo
import com.utkarsh.querii.model.DevDesignSnapshot
import com.utkarsh.querii.model.FilterNode
import com.utkarsh.querii.model.GroupByPill
import com.utkarsh.querii.model.ImportLogEntry
import com.utkarsh.querii.model.ImportPreview
import com.utkarsh.querii.model.JoinClause
import com.utkarsh.querii.model.PdfExportConfig
import com.utkarsh.querii.model.QueryExecutionResult
import com.utkarsh.querii.model.QueryLogEntry
import com.utkarsh.querii.model.QuerySpec
import com.utkarsh.querii.model.SelectPill
import com.utkarsh.querii.model.TableSchema
import com.utkarsh.querii.model.ToastLevel
import com.utkarsh.querii.model.ToastMessage
import com.utkarsh.querii.model.WorkspaceTabState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.UUID

enum class MainNavDestination { QUERY, DATA, SCHEMA, AI }
enum class QuerySubPane { FILTER, SQL, RESULTS }

data class QueriiUiState(
    val themeId: String = "mono",
    val uiScale: Float = 1.0f,
    val orgName: String = "",
    val orgLogoBannerB64: String = "",
    val orgLogoSquareB64: String = "",

    val mainNav: MainNavDestination = MainNavDestination.QUERY,
    val querySubPane: QuerySubPane = QuerySubPane.SQL,
    val showSqlAboveResults: Boolean = true,

    // Multi-Tab & Split View
    val tabs: List<WorkspaceTabState> = listOf(WorkspaceTabState()),
    val activeTabId: String = "tab_1",
    val secondaryTabId: String? = null,
    val splitActive: Boolean = false,
    val focusedPane: String = "primary", // "primary" | "secondary"

    // Query Results per tabId
    val tabResults: Map<String, QueryExecutionResult> = emptyMap(),
    val sortColumnByTab: Map<String, Pair<String, String>> = emptyMap(),

    // Search & Filters on active Results Grid
    val rowSearchTerm: String = "",
    val colFilterTerm: String = "",
    val currentRowMatchIdx: Int = 0,
    val explainerItems: List<QueryBuilder.ExplanationItem> = emptyList(),
    val showExplainer: Boolean = false,

    // Schema & Import
    val schema: List<TableSchema> = emptyList(),
    val importHistory: List<ImportLogEntry> = emptyList(),
    val lastImportFileAvailable: Boolean = false,
    val isImporting: Boolean = false,
    val importPreview: ImportPreview? = null,
    val selectedImportOverwrite: Boolean = false,

    // File List Selection
    val fileListSearch: String = "",
    val fileListSortBy: String = "date", // "date" | "table"
    val fileListSortAsc: Boolean = false,

    // Modals & Popups
    val showSettingsModal: Boolean = false,
    val settingsInitialTab: Int = 0,
    val showTemplatesModal: Boolean = false,
    val showCustomReportModal: Boolean = false,
    val showAiSettingsModal: Boolean = false,
    val showAiHistoryModal: Boolean = false,
    val columnStatsPopup: ColumnStats? = null,
    val destructiveSafetyInfo: DestructiveActionInfo? = null,
    val safetyCountdownSeconds: Int = 0,

    // CSV Editor
    val csvEditor: CsvEditorState = CsvEditorState(),

    // Custom Reports & Query Log
    val customReports: List<CustomReport> = emptyList(),
    val queryLogs: List<QueryLogEntry> = emptyList(),
    val queryLogSearch: String = "",

    // Advanced DB Admin
    val advancedSqlResult: String = "",
    val dbSizeLabel: String = "",

    // AI Assistant
    val aiSettings: AiSettings = AiSettings(),
    val aiIsSending: Boolean = false,
    val aiLiveSteps: List<AiAgentStep> = emptyList(),
    val aiSessions: List<AiChatSession> = emptyList(),

    // PDF Export & Ultra Dev Mode
    val showPdfExportModal: Boolean = false,
    val showUltraDevMode: Boolean = false,
    val pdfDevModeEnabled: Boolean = false,
    val pdfDefaultCss: String = "",
    val pdfConfig: PdfExportConfig = PdfExportConfig(),
    val customPdfStyles: List<CustomPdfStyle> = emptyList(),
    val devPreviewHtml: String = "",
    val devFileBuffers: Map<String, String> = emptyMap(),
    val devActiveFileTab: String = "style.css",
    val devZoomMode: String = "fit", // "fit" | "100" | "custom"
    val devCustomZoom: Float = 1.0f,
    val devAiHistory: List<AiChatMessage> = emptyList(),
    val devAiSending: Boolean = false,
    val devCanUndoAi: Boolean = false,
    val lastExportedFile: PdfExporter.SavedExportFile? = null,

    // Toast
    val toast: ToastMessage? = null,
    val isRunningQuery: Boolean = false
)

class QueriiViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as QueriiApp
    private val db = app.db
    private val aiEngine = app.aiEngine
    private val gson = Gson()

    private val _state = MutableStateFlow(QueriiUiState())
    val state: StateFlow<QueriiUiState> = _state.asStateFlow()

    private var tabSeq = 1
    private var lastCachedPreviewFile: ImportPreview? = null
    private var pendingSafetyPane: String = "primary"
    private var safetyTimerJob: Job? = null
    private var saveSessionJob: Job? = null
    private var devPreviewJob: Job? = null
    private var filterDebounceJob: Job? = null
    private var toastJob: Job? = null
    private var devUndoSnapshot: DevDesignSnapshot? = null

    init {
        loadInitialState()
    }

    private fun loadInitialState() {
        viewModelScope.launch(Dispatchers.IO) {
            db.initDb()
            val themeId = db.getSetting("ap_theme", "mono").ifBlank { "mono" }
            val uiScale = db.getSetting("ap_zoom", "1.0").toFloatOrNull()?.coerceIn(0.6f, 1.6f) ?: 1.0f
            val orgName = db.getSetting("org_name", "")
            val bannerLogo = db.getSetting("org_logo_b64", "")
            val sqLogo = db.getSetting("org_logo_sq_b64", "")
            val pdfCss = db.getSetting("pdf_custom_css", "")
            val pdfDevMode = db.getSetting("pdf_dev_mode", "0") == "1"
            val pdfSaveFolder = db.getSetting("ap_pdf_dir", "")

            val reportsJson = db.getSetting("ap_custom_reports", "[]")
            val reportsType = object : TypeToken<List<CustomReport>>() {}.type
            val reports: List<CustomReport> = runCatching { gson.fromJson<List<CustomReport>>(reportsJson, reportsType) }.getOrDefault(emptyList())

            val fallbackChainRaw = db.getSetting("ai_fallback_chain", "")
            val chain = if (fallbackChainRaw.startsWith("[")) {
                runCatching { gson.fromJson<List<String>>(fallbackChainRaw, object : TypeToken<List<String>>() {}.type) }.getOrNull()
                    ?: listOf("openrouter", "gemini", "nvidia")
            } else listOf("openrouter", "gemini", "nvidia")

            val aiSettings = AiSettings(
                provider = db.getSetting("ai_provider", "gemini").ifBlank { "gemini" },
                openrouterKey = db.getSetting("ai_openrouter_key", ""),
                openrouterModel = db.getSetting("ai_openrouter_model", "openrouter/free").ifBlank { "openrouter/free" },
                geminiKey = db.getSetting("ai_gemini_key", ""),
                geminiModel = db.getSetting("ai_gemini_model", "gemini-2.5-flash").ifBlank { "gemini-2.5-flash" },
                nvidiaKey = db.getSetting("ai_nvidia_key", ""),
                nvidiaModel = db.getSetting("ai_nvidia_model", "nvidia/nemotron-3-ultra-550b-a55b").ifBlank { "nvidia/nemotron-3-ultra-550b-a55b" },
                fallbackChain = chain
            )

            val schema = db.getSchema(includeRowCount = true)
            val history = db.getImportHistory()
            val styles = db.getPdfStyles()
            val logs = db.getQueryLog()
            val sessions = db.getAiSessions(50)

            val restoredTabs = restorePersistedTabs(schema)
            val tabsList = restoredTabs?.first ?: listOf(
                WorkspaceTabState(
                    id = "tab_1",
                    title = "Query 1",
                    activeTable = schema.firstOrNull()?.table ?: "",
                    selectedTables = schema.firstOrNull()?.let { listOf(it.table) } ?: emptyList(),
                    tableColumns = schema.firstOrNull()?.columns?.filter { !it.name.startsWith("_") } ?: emptyList(),
                    sql = schema.firstOrNull()?.let { "SELECT *\nFROM ${SchemaUtils.quoteId(it.table)}\nLIMIT 5000" } ?: ""
                )
            )
            tabSeq = tabsList.maxOfOrNull { it.id.removePrefix("tab_").toIntOrNull() ?: 1 } ?: 1

            _state.update {
                it.copy(
                    themeId = themeId,
                    uiScale = uiScale,
                    orgName = orgName,
                    orgLogoBannerB64 = bannerLogo,
                    orgLogoSquareB64 = sqLogo,
                    pdfDefaultCss = pdfCss,
                    pdfDevModeEnabled = pdfDevMode,
                    pdfConfig = it.pdfConfig.copy(orgName = orgName, customCss = pdfCss, saveFolderUri = pdfSaveFolder),
                    customPdfStyles = styles,
                    customReports = reports,
                    aiSettings = aiSettings,
                    schema = schema,
                    importHistory = history,
                    queryLogs = logs,
                    aiSessions = sessions,
                    tabs = tabsList,
                    activeTabId = restoredTabs?.second ?: tabsList.first().id,
                    secondaryTabId = restoredTabs?.third,
                    splitActive = restoredTabs?.fourth ?: false,
                    dbSizeLabel = formatDbSize()
                )
            }

            // Load initial table preview if a table is selected
            val active = activeTab()
            if (active.activeTable.isNotBlank() && active.sql.isNotBlank()) {
                runSqlInternal(active.sql, active.id, logToHistory = false)
            }
        }
    }

    private data class Quad<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)

    private fun restorePersistedTabs(schema: List<TableSchema>): Quad<List<WorkspaceTabState>, String, String?, Boolean>? {
        val raw = db.getPersistedTabs() ?: return null
        return runCatching {
            val obj = JsonParser.parseString(raw).asJsonObject
            val tabsArr = obj.getAsJsonArray("tabs") ?: return null
            if (tabsArr.size() == 0) return null
            val validNames = schema.map { it.table }.toSet()
            val listType = object : TypeToken<List<WorkspaceTabState>>() {}.type
            val parsed: List<WorkspaceTabState> = gson.fromJson(tabsArr, listType)
            val cleaned = parsed.map { tab ->
                val validSelected = tab.selectedTables.filter { it in validNames }
                val validActive = if (tab.activeTable in validNames) tab.activeTable else validSelected.firstOrNull() ?: (validNames.firstOrNull() ?: "")
                val cols = if (validActive.isNotBlank()) {
                    schema.firstOrNull { it.table == validActive }?.columns?.filter { !it.name.startsWith("_") } ?: emptyList()
                } else emptyList()
                tab.copy(
                    activeTable = validActive,
                    selectedTables = if (validSelected.isNotEmpty()) validSelected else if (validActive.isNotBlank()) listOf(validActive) else emptyList(),
                    tableColumns = cols
                )
            }
            val activeId = obj.get("activeTabId")?.asString?.takeIf { id -> cleaned.any { it.id == id } } ?: cleaned.first().id
            val secId = obj.get("secondaryTabId")?.takeIf { !it.isJsonNull }?.asString?.takeIf { id -> cleaned.any { it.id == id } }
            val split = obj.get("splitActive")?.asBoolean == true && cleaned.size >= 2
            Quad(cleaned, activeId, secId, split)
        }.getOrNull()
    }

    private fun scheduleSessionSave() {
        saveSessionJob?.cancel()
        saveSessionJob = viewModelScope.launch(Dispatchers.IO) {
            delay(650)
            saveSessionNow()
        }
    }

    fun saveSessionNow() {
        val s = _state.value
        val payload = mapOf(
            "tabs" to s.tabs,
            "activeTabId" to s.activeTabId,
            "secondaryTabId" to s.secondaryTabId,
            "splitActive" to s.splitActive,
            "focusedPane" to s.focusedPane
        )
        runCatching { db.savePersistedTabs(gson.toJson(payload)) }
    }

    fun checkpointDatabase() {
        viewModelScope.launch(Dispatchers.IO) {
            saveSessionNow()
            db.checkpointDb()
        }
    }

    // ── Active Tab Helpers ────────────────────────────────────────────────────

    fun activeTab(): WorkspaceTabState {
        val s = _state.value
        return s.tabs.firstOrNull { it.id == s.activeTabId } ?: s.tabs.first()
    }

    fun secondaryTab(): WorkspaceTabState? {
        val s = _state.value
        return s.secondaryTabId?.let { id -> s.tabs.firstOrNull { it.id == id } }
    }

    private fun updateTab(tabId: String, transform: (WorkspaceTabState) -> WorkspaceTabState) {
        _state.update { s ->
            s.copy(tabs = s.tabs.map { if (it.id == tabId) transform(it) else it })
        }
        scheduleSessionSave()
    }

    // ── Navigation & Chrome ───────────────────────────────────────────────────

    fun setMainNav(dest: MainNavDestination) {
        _state.update { it.copy(mainNav = dest) }
    }

    fun setQuerySubPane(pane: QuerySubPane) {
        _state.update { it.copy(querySubPane = pane) }
    }

    fun toggleSqlAboveResults() {
        _state.update { it.copy(showSqlAboveResults = !it.showSqlAboveResults) }
    }

    fun showToast(text: String, level: ToastLevel = ToastLevel.INFO) {
        val msg = ToastMessage(text = text, level = level)
        _state.update { it.copy(toast = msg) }
        toastJob?.cancel()
        toastJob = viewModelScope.launch {
            delay(3600)
            _state.update { if (it.toast?.id == msg.id) it.copy(toast = null) else it }
        }
    }

    fun dismissToast() {
        _state.update { it.copy(toast = null) }
    }

    fun adjustUiScale(delta: Float) {
        val next = ((_state.value.uiScale + delta) * 10f).toInt() / 10f
        setUiScale(next)
    }

    fun setUiScale(scale: Float) {
        val clamped = scale.coerceIn(0.6f, 1.6f)
        _state.update { it.copy(uiScale = clamped) }
        viewModelScope.launch(Dispatchers.IO) { db.setSetting("ap_zoom", clamped.toString()) }
    }

    // ── Multi-Tab & Split View ────────────────────────────────────────────────

    fun createNewTab() {
        tabSeq++
        val newId = "tab_$tabSeq"
        val cur = activeTab()
        val newTab = WorkspaceTabState(
            id = newId,
            title = "Query $tabSeq",
            activeTable = cur.activeTable,
            selectedTables = cur.selectedTables,
            tableColumns = cur.tableColumns,
            sql = if (cur.activeTable.isNotBlank()) "SELECT *\nFROM ${SchemaUtils.quoteId(cur.activeTable)}\nLIMIT 5000" else ""
        )
        _state.update { s ->
            s.copy(tabs = s.tabs + newTab, activeTabId = newId, focusedPane = "primary")
        }
        scheduleSessionSave()
    }

    fun switchTab(tabId: String, forPane: String = _state.value.focusedPane) {
        _state.update { s ->
            if (s.splitActive && forPane == "secondary") {
                s.copy(secondaryTabId = tabId, focusedPane = "secondary")
            } else {
                s.copy(activeTabId = tabId, focusedPane = "primary")
            }
        }
        scheduleSessionSave()
    }

    fun closeTab(tabId: String) {
        val s = _state.value
        if (s.tabs.size <= 1) {
            showToast("Cannot close the only tab.", ToastLevel.WARN)
            return
        }
        val idx = s.tabs.indexOfFirst { it.id == tabId }
        val remaining = s.tabs.filterNot { it.id == tabId }
        val nextActive = if (s.activeTabId == tabId) {
            remaining[idx.coerceAtMost(remaining.lastIndex)].id
        } else s.activeTabId
        val nextSec = if (s.secondaryTabId == tabId) {
            remaining.firstOrNull { it.id != nextActive }?.id ?: remaining.first().id
        } else s.secondaryTabId

        _state.update {
            it.copy(
                tabs = remaining,
                activeTabId = nextActive,
                secondaryTabId = nextSec,
                tabResults = it.tabResults - tabId
            )
        }
        scheduleSessionSave()
    }

    fun renameTab(tabId: String, newTitle: String) {
        val clean = newTitle.trim()
        if (clean.isEmpty()) return
        updateTab(tabId) { it.copy(title = clean) }
    }

    fun toggleSplitView() {
        val s = _state.value
        if (s.splitActive) {
            _state.update { it.copy(splitActive = false, focusedPane = "primary") }
        } else {
            if (s.tabs.size < 2) {
                tabSeq++
                val secId = "tab_$tabSeq"
                val cur = activeTab()
                val secTab = WorkspaceTabState(
                    id = secId,
                    title = "Compare $tabSeq",
                    activeTable = cur.activeTable,
                    selectedTables = cur.selectedTables,
                    tableColumns = cur.tableColumns,
                    sql = cur.sql
                )
                _state.update {
                    it.copy(
                        tabs = it.tabs + secTab,
                        secondaryTabId = secId,
                        splitActive = true,
                        querySubPane = QuerySubPane.RESULTS
                    )
                }
            } else {
                val secId = s.secondaryTabId?.takeIf { id -> s.tabs.any { it.id == id } && id != s.activeTabId }
                    ?: s.tabs.first { it.id != s.activeTabId }.id
                _state.update { it.copy(secondaryTabId = secId, splitActive = true, querySubPane = QuerySubPane.RESULTS) }
            }
        }
        scheduleSessionSave()
    }

    fun setFocusedPane(pane: String) {
        _state.update { it.copy(focusedPane = pane) }
    }

    fun selectSecondaryTab(tabId: String) {
        _state.update { it.copy(secondaryTabId = tabId) }
        scheduleSessionSave()
    }

    // ── Table Selection & Multi-Table JOIN Mode ───────────────────────────────

    fun refreshSchema(selectTable: String? = null, runDefaultQuery: Boolean = false) {
        viewModelScope.launch(Dispatchers.IO) {
            val schema = db.getSchema(includeRowCount = true)
            val history = db.getImportHistory()
            _state.update {
                it.copy(
                    schema = schema,
                    importHistory = history,
                    dbSizeLabel = formatDbSize()
                )
            }
            if (selectTable != null && schema.any { it.table == selectTable }) {
                selectTablesForActiveTab(listOf(selectTable), runQuery = runDefaultQuery)
            } else if (activeTab().activeTable.isBlank() && schema.isNotEmpty()) {
                selectTablesForActiveTab(listOf(schema.first().table), runQuery = runDefaultQuery)
            }
        }
    }

    fun selectSingleTable(tableName: String, runQuery: Boolean = true) {
        selectTablesForActiveTab(listOf(tableName), runQuery = runQuery)
    }

    fun selectTablesForActiveTab(tables: List<String>, runQuery: Boolean = true) {
        val valid = tables.distinct().filter { t -> _state.value.schema.any { it.table == t } }
        if (valid.isEmpty()) return

        val tabId = activeTab().id
        val primary = valid.first()
        val schemaMap = _state.value.schema.associateBy { it.table }

        val mergedCols = if (valid.size == 1) {
            schemaMap[primary]?.columns?.filter { !it.name.startsWith("_") } ?: emptyList()
        } else {
            valid.flatMap { tbl ->
                (schemaMap[tbl]?.columns ?: emptyList())
                    .filter { !it.name.startsWith("_") }
                    .map { it.copy(tablePrefix = "$tbl.") }
            }
        }

        val suggestedJoins = mutableListOf<JoinClause>()
        if (valid.size >= 2) {
            val cols1 = schemaMap[valid[0]]?.columns?.filter { !it.name.startsWith("_") }?.map { it.name } ?: emptyList()
            val cols2 = schemaMap[valid[1]]?.columns?.filter { !it.name.startsWith("_") }?.map { it.name } ?: emptyList()
            val shared = cols1.firstOrNull { it in cols2 }
            if (shared != null) {
                suggestedJoins.add(JoinClause(table1 = valid[0], col1 = shared, table2 = valid[1], col2 = shared))
                showToast("JOIN suggestion: \"$shared\" matched across tables!", ToastLevel.INFO)
            }
        }

        updateTab(tabId) { t ->
            t.copy(
                activeTable = primary,
                selectedTables = valid,
                joinClauses = suggestedJoins,
                tableColumns = mergedCols,
                filterGroups = emptyList(),
                selectPills = emptyList(),
                groupByPills = emptyList(),
                havingAgg = "",
                havingVal = "",
                havingVal2 = "",
                sortCol = ""
            )
        }

        if (runQuery) {
            runFilterForActiveTab()
        }
    }

    fun exitJoinMode() {
        val cur = activeTab()
        if (cur.activeTable.isNotBlank()) {
            selectTablesForActiveTab(listOf(cur.activeTable), runQuery = true)
        }
    }

    fun addJoinClause() {
        val cur = activeTab()
        val t1 = cur.selectedTables.getOrNull(0) ?: cur.activeTable
        val t2 = cur.selectedTables.getOrNull(1) ?: cur.activeTable
        updateTab(cur.id) {
            it.copy(joinClauses = it.joinClauses + JoinClause(table1 = t1, col1 = "", table2 = t2, col2 = ""))
        }
    }

    fun updateJoinClause(id: String, table1: String? = null, col1: String? = null, table2: String? = null, col2: String? = null) {
        val cur = activeTab()
        updateTab(cur.id) { t ->
            t.copy(
                joinClauses = t.joinClauses.map { jc ->
                    if (jc.id == id) jc.copy(
                        table1 = table1 ?: jc.table1,
                        col1 = col1 ?: jc.col1,
                        table2 = table2 ?: jc.table2,
                        col2 = col2 ?: jc.col2
                    ) else jc
                }
            )
        }
        scheduleSqlPreview()
    }

    fun removeJoinClause(id: String) {
        val cur = activeTab()
        updateTab(cur.id) { t -> t.copy(joinClauses = t.joinClauses.filterNot { it.id == id }) }
        scheduleSqlPreview()
    }

    // ── Nested Visual Filter Builder & Aggregate Builder ──────────────────────

    fun addTopFilterGroup() {
        val cur = activeTab()
        if (cur.tableColumns.isEmpty()) {
            showToast("Select or import a table first.", ToastLevel.WARN)
            return
        }
        val firstCol = cur.tableColumns.first()
        val cond = defaultConditionFor(firstCol, cur)
        val grp = FilterNode.Group(joiner = "OR", items = listOf(cond))
        updateTab(cur.id) { it.copy(filterGroups = it.filterGroups + grp) }
        scheduleSqlPreview()
    }

    fun addTopLevelCondition() {
        val cur = activeTab()
        if (cur.tableColumns.isEmpty()) {
            showToast("Select or import a table first.", ToastLevel.WARN)
            return
        }
        val firstCol = cur.tableColumns.first()
        val cond = defaultConditionFor(firstCol, cur)
        val groups = cur.filterGroups.toMutableList()
        if (groups.isEmpty()) {
            groups.add(FilterNode.Group(joiner = "AND", items = listOf(cond)))
        } else {
            val last = groups.last()
            groups[groups.lastIndex] = last.copy(items = last.items + cond)
        }
        updateTab(cur.id) { it.copy(filterGroups = groups) }
        scheduleSqlPreview()
    }

    fun addConditionToGroup(groupId: String) {
        val cur = activeTab()
        val firstCol = cur.tableColumns.firstOrNull() ?: return
        val cond = defaultConditionFor(firstCol, cur)
        val updated = mapGroupTree(cur.filterGroups) { g ->
            if (g.id == groupId) g.copy(items = g.items + cond) else g
        }
        updateTab(cur.id) { it.copy(filterGroups = updated) }
        scheduleSqlPreview()
    }

    fun addSubGroup(parentGroupId: String) {
        val cur = activeTab()
        val firstCol = cur.tableColumns.firstOrNull() ?: return
        val sub = FilterNode.Group(joiner = "OR", items = listOf(defaultConditionFor(firstCol, cur)))
        val updated = mapGroupTree(cur.filterGroups) { g ->
            if (g.id == parentGroupId) g.copy(items = g.items + sub) else g
        }
        updateTab(cur.id) { it.copy(filterGroups = updated) }
        scheduleSqlPreview()
    }

    fun removeFilterNode(nodeId: String) {
        val cur = activeTab()
        fun removeFromList(items: List<FilterNode>): List<FilterNode> {
            return items.mapNotNull { node ->
                if (node.id == nodeId) null
                else if (node is FilterNode.Group) {
                    val cleaned = removeFromList(node.items)
                    if (cleaned.isEmpty()) null else node.copy(items = cleaned)
                } else node
            }
        }
        val cleaned = cur.filterGroups.mapNotNull { g ->
            if (g.id == nodeId) null
            else {
                val inner = removeFromList(g.items)
                if (inner.isEmpty()) null else g.copy(items = inner)
            }
        }
        updateTab(cur.id) { it.copy(filterGroups = cleaned) }
        scheduleSqlPreview()
    }

    fun toggleNodeJoiner(nodeId: String) {
        val cur = activeTab()
        fun toggleInList(items: List<FilterNode>): List<FilterNode> = items.map { node ->
            when (node) {
                is FilterNode.Condition -> if (node.id == nodeId) node.copy(joiner = if (node.joiner == "AND") "OR" else "AND") else node
                is FilterNode.Group -> {
                    val toggledSelf = if (node.id == nodeId) node.copy(joiner = if (node.joiner == "AND") "OR" else "AND") else node
                    toggledSelf.copy(items = toggleInList(toggledSelf.items))
                }
            }
        }
        val updated = cur.filterGroups.map { g ->
            val toggled = if (g.id == nodeId) g.copy(joiner = if (g.joiner == "AND") "OR" else "AND") else g
            toggled.copy(items = toggleInList(toggled.items))
        }
        updateTab(cur.id) { it.copy(filterGroups = updated) }
        scheduleSqlPreview()
    }

    fun updateCondition(condId: String, updater: (FilterNode.Condition) -> FilterNode.Condition) {
        val cur = activeTab()
        fun mapList(items: List<FilterNode>): List<FilterNode> = items.map { node ->
            when (node) {
                is FilterNode.Condition -> if (node.id == condId) updater(node) else node
                is FilterNode.Group -> node.copy(items = mapList(node.items))
            }
        }
        val updated = cur.filterGroups.map { it.copy(items = mapList(it.items)) }
        updateTab(cur.id) { it.copy(filterGroups = updated) }
        scheduleSqlPreview()
    }

    fun changeConditionField(condId: String, fieldValue: String) {
        val cur = activeTab()
        val bareName = fieldValue.substringAfterLast('.')
        val prefix = if ('.' in fieldValue) fieldValue.substringBeforeLast('.') + "." else ""
        val meta = cur.tableColumns.firstOrNull { it.name == bareName && (prefix.isEmpty() || it.tablePrefix == prefix) }
            ?: cur.tableColumns.firstOrNull { it.name == bareName }
        updateCondition(condId) { c ->
            val cat = meta?.category ?: "text"
            val ops = meta?.operators ?: SchemaUtils.TEXT_OPS
            c.copy(
                field = bareName,
                tablePrefix = prefix,
                category = cat,
                operator = ops.firstOrNull() ?: "equals",
                value = "",
                value2 = ""
            )
        }
    }

    private fun defaultConditionFor(col: ColumnMeta, tab: WorkspaceTabState): FilterNode.Condition {
        return FilterNode.Condition(
            field = col.name,
            operator = col.operators.firstOrNull() ?: "contains",
            category = col.category,
            tablePrefix = if (tab.selectedTables.size > 1) col.tablePrefix.ifEmpty { "${tab.activeTable}." } else ""
        )
    }

    private fun mapGroupTree(groups: List<FilterNode.Group>, transform: (FilterNode.Group) -> FilterNode.Group): List<FilterNode.Group> {
        fun mapNode(node: FilterNode): FilterNode = when (node) {
            is FilterNode.Condition -> node
            is FilterNode.Group -> transform(node.copy(items = node.items.map { mapNode(it) }))
        }
        return groups.map { transform(it.copy(items = it.items.map { n -> mapNode(n) })) }
    }

    // Aggregate & Sort / Limit
    fun addSelectPill(pill: SelectPill) {
        val cur = activeTab()
        updateTab(cur.id) { it.copy(selectPills = it.selectPills + pill) }
        scheduleSqlPreview()
    }

    fun removeSelectPill(idx: Int) {
        val cur = activeTab()
        updateTab(cur.id) { it.copy(selectPills = it.selectPills.filterIndexed { i, _ -> i != idx }) }
        scheduleSqlPreview()
    }

    fun addGroupByPill(pill: GroupByPill) {
        val cur = activeTab()
        updateTab(cur.id) { it.copy(groupByPills = it.groupByPills + pill) }
        scheduleSqlPreview()
    }

    fun removeGroupByPill(idx: Int) {
        val cur = activeTab()
        updateTab(cur.id) { it.copy(groupByPills = it.groupByPills.filterIndexed { i, _ -> i != idx }) }
        scheduleSqlPreview()
    }

    fun updateHaving(agg: String? = null, op: String? = null, v1: String? = null, v2: String? = null) {
        val cur = activeTab()
        updateTab(cur.id) {
            it.copy(
                havingAgg = agg ?: it.havingAgg,
                havingOp = op ?: it.havingOp,
                havingVal = v1 ?: it.havingVal,
                havingVal2 = v2 ?: it.havingVal2
            )
        }
        scheduleSqlPreview()
    }

    fun clearHaving() {
        val cur = activeTab()
        updateTab(cur.id) { it.copy(havingAgg = "", havingOp = ">", havingVal = "", havingVal2 = "") }
        scheduleSqlPreview()
    }

    fun updateSortAndLimit(sortCol: String? = null, sortDir: String? = null, limit: String? = null) {
        val cur = activeTab()
        updateTab(cur.id) {
            it.copy(
                sortCol = sortCol ?: it.sortCol,
                sortDir = sortDir ?: it.sortDir,
                limit = limit ?: it.limit
            )
        }
        scheduleSqlPreview()
    }

    fun resetFilters() {
        val cur = activeTab()
        updateTab(cur.id) {
            it.copy(
                filterGroups = emptyList(),
                selectPills = emptyList(),
                groupByPills = emptyList(),
                havingAgg = "",
                havingOp = ">",
                havingVal = "",
                havingVal2 = "",
                sortCol = "",
                sortDir = "ASC",
                limit = "5000",
                sql = if (it.activeTable.isNotBlank()) "SELECT *\nFROM ${SchemaUtils.quoteId(it.activeTable)}\nLIMIT 5000" else ""
            )
        }
    }

    private fun scheduleSqlPreview() {
        filterDebounceJob?.cancel()
        filterDebounceJob = viewModelScope.launch {
            delay(180)
            val cur = activeTab()
            val previewSql = QueryBuilder.generateSqlPreview(
                table = cur.activeTable,
                filterGroups = cur.filterGroups,
                sortCol = cur.sortCol,
                sortDir = cur.sortDir,
                limit = cur.limit.toIntOrNull() ?: 5000,
                selectPills = cur.selectPills,
                groupByPills = cur.groupByPills,
                havingAgg = cur.havingAgg,
                havingOp = cur.havingOp,
                havingVal = cur.havingVal,
                havingVal2 = cur.havingVal2,
                selectedTables = cur.selectedTables,
                joinClauses = cur.joinClauses
            )
            if (previewSql.isNotBlank()) {
                updateTab(cur.id) { it.copy(sql = previewSql) }
            }
        }
    }

    fun runFilterForActiveTab(switchToResults: Boolean = false) {
        val cur = activeTab()
        if (cur.activeTable.isBlank()) {
            showToast("Select or import a table first.", ToastLevel.WARN)
            return
        }
        val having = QueryBuilder.buildHavingClause(cur.havingAgg, cur.havingOp, cur.havingVal, cur.havingVal2)
        val spec = QuerySpec(
            table = cur.activeTable,
            filterGroups = cur.filterGroups,
            orderBy = cur.sortCol,
            orderDir = cur.sortDir,
            limit = cur.limit.toIntOrNull() ?: 5000,
            selectExprs = cur.selectPills.map { it.expr },
            selectLabels = cur.selectPills.map { it.label },
            groupByExprs = cur.groupByPills.map { it.expr },
            having = having,
            joinTables = cur.selectedTables.filter { it != cur.activeTable },
            joinClauses = cur.joinClauses.map { it.sqlClause }.filter { it.isNotBlank() }
        )
        val built = QueryBuilder.buildSql(spec)

        viewModelScope.launch {
            _state.update { it.copy(isRunningQuery = true) }
            updateTab(cur.id) { it.copy(sql = built.displaySql, lastExecutedSql = built.displaySql, sqlStatus = "Running…") }
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val res = db.executeQueryFull(built.parameterizedSql, built.params)
                    val snapshotJson = gson.toJson(
                        mapOf(
                            "table" to cur.activeTable,
                            "groups" to cur.filterGroups,
                            "sortCol" to cur.sortCol,
                            "sortDir" to cur.sortDir,
                            "limit" to (cur.limit.toIntOrNull() ?: 5000),
                            "selectPills" to cur.selectPills,
                            "groupByPills" to cur.groupByPills,
                            "havingAgg" to cur.havingAgg,
                            "havingOp" to cur.havingOp,
                            "havingVal" to cur.havingVal,
                            "havingVal2" to cur.havingVal2,
                            "selectedTables" to cur.selectedTables,
                            "joinClauses" to cur.joinClauses
                        )
                    )
                    db.logQuery(built.displaySql, res.totalCount, source = "filter", builderStateJson = snapshotJson)
                    res
                }
            }
            result.onSuccess { res ->
                val logs = withContext(Dispatchers.IO) { db.getQueryLog() }
                _state.update { s ->
                    s.copy(
                        isRunningQuery = false,
                        tabResults = s.tabResults + (cur.id to res),
                        sortColumnByTab = s.sortColumnByTab - cur.id,
                        rowSearchTerm = "",
                        colFilterTerm = "",
                        queryLogs = logs,
                        querySubPane = if (switchToResults) QuerySubPane.RESULTS else s.querySubPane
                    )
                }
                updateTab(cur.id) { it.copy(sqlStatus = "${res.totalCount} rows · ${res.durationMs}ms", currentPage = 0) }
            }.onFailure { err ->
                _state.update { it.copy(isRunningQuery = false) }
                updateTab(cur.id) { it.copy(sqlStatus = "⚠ ${err.message}") }
                showToast("Filter error: ${err.message}", ToastLevel.ERROR)
            }
        }
    }

    // ── SQL Editor Execution & Safety Guard ───────────────────────────────────

    fun updateSqlText(tabId: String, sql: String) {
        updateTab(tabId) { it.copy(sql = sql) }
    }

    fun clearSql(tabId: String) {
        updateTab(tabId) { it.copy(sql = "", sqlStatus = "") }
    }

    fun setShowTemplatesModal(show: Boolean) {
        _state.update { it.copy(showTemplatesModal = show) }
    }

    fun explainSql() {
        val sql = activeTab().sql.trim()
        if (sql.isEmpty()) {
            showToast("Write or generate a SQL query first.", ToastLevel.WARN)
            return
        }
        val items = QueryBuilder.generateExplanation(sql)
        _state.update { it.copy(explainerItems = items, showExplainer = true) }
    }

    fun closeExplainer() {
        _state.update { it.copy(showExplainer = false) }
    }

    fun insertColumnIntoSql(colName: String) {
        val cur = activeTab()
        val quoted = SchemaUtils.quoteId(colName)
        val sep = if (cur.sql.isNotBlank() && !cur.sql.endsWith(" ") && !cur.sql.endsWith("\n")) " " else ""
        updateTab(cur.id) { it.copy(sql = it.sql + sep + quoted) }
        showToast("Inserted $quoted")
    }

    fun applySqlTemplate(rawTemplateSql: String) {
        val cur = activeTab()
        val filled = QueryBuilder.applyTemplateTableNames(rawTemplateSql, cur.activeTable, cur.selectedTables, cur.tableColumns)
        updateTab(cur.id) { it.copy(sql = filled) }
        _state.update { it.copy(showTemplatesModal = false, mainNav = MainNavDestination.QUERY, querySubPane = QuerySubPane.SQL) }
        showToast("Template inserted with active table schema!", ToastLevel.SUCCESS)
    }

    fun runSql(pane: String = "primary", switchToResults: Boolean = false) {
        val tab = if (pane == "secondary") secondaryTab() ?: activeTab() else activeTab()
        val sql = tab.sql.trim()
        if (sql.isEmpty()) return

        val danger = QueryBuilder.analyzeDestructiveQuery(sql)
        if (danger != null) {
            triggerDestructiveSafety(danger, pane)
            return
        }

        viewModelScope.launch {
            runSqlInternal(sql, tab.id, logToHistory = true, switchToResults = switchToResults)
        }
    }

    /**
     * Executes an SQL snippet directly inside the AI Agent screen (populating its bottom output table)
     * without switching away from MainNavDestination.AI.
     */
    fun runAiSqlInline(sql: String) {
        val clean = sql.trim()
        if (clean.isEmpty()) return
        val tab = activeTab()
        updateTab(tab.id) { it.copy(sql = clean) }
        val danger = QueryBuilder.analyzeDestructiveQuery(clean)
        if (danger != null) {
            triggerDestructiveSafety(danger, "primary")
            return
        }
        viewModelScope.launch {
            runSqlInternal(clean, tab.id, logToHistory = true, switchToResults = false)
        }
    }

    private fun triggerDestructiveSafety(danger: DestructiveActionInfo, pane: String) {
        pendingSafetyPane = pane
        _state.update { it.copy(destructiveSafetyInfo = danger, safetyCountdownSeconds = 2) }
        viewModelScope.launch(Dispatchers.IO) {
            val cnt = runCatching { db.getTableRowCount(danger.table) }.getOrDefault(-1L)
            _state.update { s ->
                s.destructiveSafetyInfo?.let { info -> s.copy(destructiveSafetyInfo = info.copy(rowCount = cnt)) } ?: s
            }
        }
        safetyTimerJob?.cancel()
        safetyTimerJob = viewModelScope.launch {
            delay(1000)
            _state.update { it.copy(safetyCountdownSeconds = 1) }
            delay(1000)
            _state.update { it.copy(safetyCountdownSeconds = 0) }
        }
    }

    fun dismissDestructiveSafetyModal() {
        safetyTimerJob?.cancel()
        _state.update { it.copy(destructiveSafetyInfo = null, safetyCountdownSeconds = 0) }
    }

    fun confirmDestructiveQuery() {
        val danger = _state.value.destructiveSafetyInfo ?: return
        val pane = pendingSafetyPane
        dismissDestructiveSafetyModal()
        val tab = if (pane == "secondary") secondaryTab() ?: activeTab() else activeTab()
        viewModelScope.launch {
            runSqlInternal(danger.sql, tab.id, logToHistory = true)
        }
    }

    private suspend fun runSqlInternal(
        sql: String,
        tabId: String,
        logToHistory: Boolean,
        switchToResults: Boolean = false
    ) {
        _state.update { it.copy(isRunningQuery = true) }
        updateTab(tabId) { it.copy(lastExecutedSql = sql, sqlStatus = "Running…") }

        val result = withContext(Dispatchers.IO) {
            runCatching {
                val res = db.executeQueryFull(sql)
                if (logToHistory) {
                    val countVal = if (res.columns.isNotEmpty()) res.totalCount else res.affectedRows
                    db.logQuery(sql, countVal, source = "manual")
                }
                res
            }
        }

        result.onSuccess { res ->
            val newLogs = if (logToHistory) withContext(Dispatchers.IO) { db.getQueryLog() } else _state.value.queryLogs
            _state.update { s ->
                s.copy(
                    isRunningQuery = false,
                    tabResults = s.tabResults + (tabId to res),
                    sortColumnByTab = s.sortColumnByTab - tabId,
                    rowSearchTerm = "",
                    colFilterTerm = "",
                    queryLogs = newLogs,
                    querySubPane = if (switchToResults) QuerySubPane.RESULTS else s.querySubPane
                )
            }
            val statusStr = if (res.columns.isEmpty()) res.message else "${res.totalCount} rows · ${res.durationMs}ms"
            updateTab(tabId) { it.copy(sqlStatus = statusStr, currentPage = 0) }

            if (res.isMutation) {
                refreshSchema(selectTable = res.targetTable, runDefaultQuery = false)
                showToast(res.message, ToastLevel.SUCCESS)
            }
        }.onFailure { err ->
            _state.update { it.copy(isRunningQuery = false) }
            updateTab(tabId) { it.copy(sqlStatus = "⚠ ${err.message}") }
            showToast(err.message ?: "Query failed", ToastLevel.ERROR)
        }
    }

    /**
     * Zero-mutation column header sorting — preserves user's SQL editor text!
     */
    fun toggleColumnSort(col: String, tabId: String = activeTab().id) {
        val tab = _state.value.tabs.firstOrNull { it.id == tabId } ?: return
        val baseSql = tab.lastExecutedSql.ifBlank { tab.sql.trim() }.ifBlank {
            if (tab.activeTable.isNotBlank()) "SELECT * FROM ${SchemaUtils.quoteId(tab.activeTable)} LIMIT 5000" else ""
        }
        if (baseSql.isBlank()) return

        val prev = _state.value.sortColumnByTab[tabId]
        val nextDir = if (prev?.first == col && prev.second == "ASC") "DESC" else "ASC"
        val sortedSql = QueryBuilder.buildSortedQuery(baseSql, col, nextDir)

        viewModelScope.launch {
            _state.update { it.copy(isRunningQuery = true) }
            updateTab(tabId) { it.copy(sqlStatus = "Sorting by $col $nextDir…") }
            val result = withContext(Dispatchers.IO) { runCatching { db.executeQueryFull(sortedSql) } }
            result.onSuccess { res ->
                _state.update { s ->
                    s.copy(
                        isRunningQuery = false,
                        tabResults = s.tabResults + (tabId to res),
                        sortColumnByTab = s.sortColumnByTab + (tabId to (col to nextDir))
                    )
                }
                updateTab(tabId) { it.copy(sqlStatus = "${res.totalCount} rows (sorted $col $nextDir)", currentPage = 0) }
            }.onFailure { err ->
                _state.update { it.copy(isRunningQuery = false) }
                showToast("Sort error: ${err.message}", ToastLevel.ERROR)
            }
        }
    }

    // ── Results Pagination, Global Search, Copy & Export ──────────────────────

    fun setTabPage(tabId: String, page: Int) {
        updateTab(tabId) { it.copy(currentPage = page.coerceAtLeast(0)) }
    }

    fun setRowSearchTerm(term: String) {
        _state.update { it.copy(rowSearchTerm = term, currentRowMatchIdx = 0) }
    }

    fun cycleNextRowMatch(totalMatches: Int) {
        if (totalMatches <= 0) return
        _state.update { it.copy(currentRowMatchIdx = (it.currentRowMatchIdx + 1) % totalMatches) }
    }

    fun setColFilterTerm(term: String) {
        _state.update { it.copy(colFilterTerm = term) }
    }

    fun copyTextToClipboard(text: String, toastMessage: String = "Copied to clipboard!") {
        val cm = app.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("Querii", text))
        showToast(toastMessage, ToastLevel.SUCCESS)
    }

    fun copyResultsCsv(tabId: String = activeTab().id) {
        val res = _state.value.tabResults[tabId] ?: return
        if (res.columns.isEmpty()) return
        val tsv = PdfExporter.buildTsvString(res.columns, res.rows)
        copyTextToClipboard(tsv, "Copied ${res.rows.size} rows to clipboard!")
    }

    fun exportResultsCsv(tabId: String = activeTab().id) {
        val res = _state.value.tabResults[tabId] ?: return
        if (res.columns.isEmpty()) return
        val tab = _state.value.tabs.firstOrNull { it.id == tabId }
        val baseName = tab?.activeTable?.ifBlank { tab.title } ?: "querii_export"
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                PdfExporter.exportCsvToDownloads(app, res.columns, res.rows, baseName)
            }.onSuccess { saved ->
                _state.update { it.copy(lastExportedFile = saved) }
                showToast("Saved CSV: ${saved.displayPath}", ToastLevel.SUCCESS)
            }.onFailure { err ->
                showToast("CSV export failed: ${err.message}", ToastLevel.ERROR)
            }
        }
    }

    // ── Sheet Import Flow ─────────────────────────────────────────────────────

    fun importFromUri(uri: Uri) {
        viewModelScope.launch {
            _state.update { it.copy(isImporting = true) }
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val (filename, cached) = SheetImporter.cacheUriToInternalFile(app, uri)
                    val existing = db.getAllTableNames().toSet()
                    SheetImporter.previewFile(
                        file = cached,
                        originalFilename = filename,
                        sourceUriString = uri.toString(),
                        headerRowIndex = 0,
                        sheetIndex = 0,
                        existingTables = existing
                    )
                }
            }
            result.onSuccess { preview ->
                lastCachedPreviewFile = preview
                _state.update {
                    it.copy(isImporting = false, importPreview = preview, selectedImportOverwrite = preview.alreadyExists)
                }
            }.onFailure { err ->
                _state.update { it.copy(isImporting = false) }
                showToast("Import error: ${err.message}", ToastLevel.ERROR)
            }
        }
    }

    fun reimportLastFile() {
        val prev = lastCachedPreviewFile
        if (prev != null && File(prev.cachedFilePath).exists()) {
            _state.update { it.copy(importPreview = prev, selectedImportOverwrite = true) }
            return
        }
        val uriStr = db.getSetting("last_import_filepath")
        if (uriStr.isNotBlank()) {
            runCatching { importFromUri(Uri.parse(uriStr)) }.onFailure {
                showToast("Select a file to import.", ToastLevel.WARN)
            }
        } else {
            showToast("No recent import file available.", ToastLevel.WARN)
        }
    }

    fun rePreviewImport(headerRow1Based: Int, sheetIndex: Int) {
        val cur = _state.value.importPreview ?: return
        val hdrIdx = (headerRow1Based - 1).coerceAtLeast(0)
        viewModelScope.launch {
            val res = withContext(Dispatchers.IO) {
                runCatching {
                    SheetImporter.previewFile(
                        file = File(cur.cachedFilePath),
                        originalFilename = cur.filename,
                        sourceUriString = cur.sourceUriString,
                        headerRowIndex = hdrIdx,
                        sheetIndex = sheetIndex,
                        existingTables = db.getAllTableNames().toSet()
                    )
                }
            }
            res.onSuccess { updated ->
                _state.update { it.copy(importPreview = updated) }
            }.onFailure { err ->
                showToast("Re-detect failed: ${err.message}", ToastLevel.ERROR)
            }
        }
    }

    fun dismissImportPreview() {
        _state.update { it.copy(importPreview = null) }
    }

    fun confirmImport(overwrite: Boolean, customTableName: String) {
        val prev = _state.value.importPreview ?: return
        viewModelScope.launch {
            _state.update { it.copy(isImporting = true, importPreview = null) }
            val res = withContext(Dispatchers.IO) {
                runCatching {
                    db.importSheet(preview = prev, overwrite = overwrite, customTableName = customTableName.trim())
                }
            }
            res.onSuccess { imported ->
                lastCachedPreviewFile = prev
                _state.update { it.copy(isImporting = false, lastImportFileAvailable = true, mainNav = MainNavDestination.QUERY, querySubPane = QuerySubPane.RESULTS) }
                refreshSchema(selectTable = imported.tableName, runDefaultQuery = true)
                showToast("Imported ${imported.inserted} rows into '${imported.tableName}'!", ToastLevel.SUCCESS)
            }.onFailure { err ->
                _state.update { it.copy(isImporting = false) }
                showToast("Import failed: ${err.message}", ToastLevel.ERROR)
            }
        }
    }

    fun dropTable(tableName: String) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { db.dropTable(tableName) }
            refreshSchema(runDefaultQuery = false)
            _state.update { s ->
                s.copy(
                    tabs = s.tabs.map { t ->
                        val rem = t.selectedTables.filter { it != tableName }
                        val nextActive = if (t.activeTable == tableName) (rem.firstOrNull() ?: "") else t.activeTable
                        t.copy(activeTable = nextActive, selectedTables = rem)
                    }
                )
            }
            showToast("Table '$tableName' deleted.", ToastLevel.INFO)
        }
    }

    fun setFileListSearch(term: String) {
        _state.update { it.copy(fileListSearch = term) }
    }

    fun toggleFileListSort(by: String) {
        _state.update { s ->
            if (s.fileListSortBy == by) s.copy(fileListSortAsc = !s.fileListSortAsc)
            else s.copy(fileListSortBy = by, fileListSortAsc = by == "table")
        }
    }

    // ── CSV Spreadsheet Editor ────────────────────────────────────────────────

    fun openNewCsvEditor(tableName: String) {
        val clean = SchemaUtils.sanitiseTableName(tableName)
        _state.update {
            it.copy(
                csvEditor = CsvEditorState(
                    isOpen = true,
                    tableName = clean,
                    isNew = true,
                    columns = listOf("Column1", "Column2", "Column3"),
                    rows = listOf(listOf("", "", "")),
                    activeRow = 0,
                    activeCol = 0
                )
            )
        }
    }

    fun openCsvEditorForTable(tableName: String) {
        viewModelScope.launch {
            val res = withContext(Dispatchers.IO) { runCatching { db.getTableAsCsv(tableName) } }
            res.onSuccess { (cols, rows) ->
                _state.update {
                    it.copy(
                        csvEditor = CsvEditorState(
                            isOpen = true,
                            tableName = tableName,
                            isNew = false,
                            columns = cols.ifEmpty { listOf("Column1") },
                            rows = rows.ifEmpty { listOf(List(cols.size.coerceAtLeast(1)) { "" }) },
                            activeRow = 0,
                            activeCol = 0
                        )
                    )
                }
            }.onFailure { err ->
                showToast("Error loading table: ${err.message}", ToastLevel.ERROR)
            }
        }
    }

    fun closeCsvEditor() {
        _state.update { it.copy(csvEditor = CsvEditorState()) }
    }

    fun csvSetFocus(row: Int, col: Int) {
        _state.update { it.copy(csvEditor = it.csvEditor.copy(activeRow = row, activeCol = col)) }
    }

    fun csvUpdateCell(rowIdx: Int, colIdx: Int, value: String) {
        _state.update { s ->
            val ed = s.csvEditor
            val rows = ed.rows.mapIndexed { r, row ->
                if (r != rowIdx) row
                else row.toMutableList().apply {
                    while (size <= colIdx) add("")
                    this[colIdx] = value
                }
            }
            s.copy(csvEditor = ed.copy(rows = rows))
        }
    }

    fun csvRenameColumn(colIdx: Int, newName: String) {
        _state.update { s ->
            val ed = s.csvEditor
            val cols = ed.columns.mapIndexed { c, old -> if (c == colIdx) newName else old }
            s.copy(csvEditor = ed.copy(columns = cols))
        }
    }

    fun csvAddRows(count: Int) {
        val n = count.coerceIn(1, 500)
        _state.update { s ->
            val ed = s.csvEditor
            val insertAt = if (ed.activeRow in ed.rows.indices) ed.activeRow + 1 else ed.rows.size
            val newRows = List(n) { List(ed.columns.size) { "" } }
            val updated = ed.rows.toMutableList().apply { addAll(insertAt, newRows) }
            s.copy(csvEditor = ed.copy(rows = updated, activeRow = insertAt))
        }
    }

    fun csvAddCols(count: Int) {
        val n = count.coerceIn(1, 50)
        _state.update { s ->
            val ed = s.csvEditor
            val insertAt = if (ed.activeCol in ed.columns.indices) ed.activeCol + 1 else ed.columns.size
            val newCols = mutableListOf<String>()
            var num = ed.columns.size + 1
            repeat(n) {
                while ("Column$num" in ed.columns || "Column$num" in newCols) num++
                newCols.add("Column$num")
            }
            val updatedCols = ed.columns.toMutableList().apply { addAll(insertAt, newCols) }
            val updatedRows = ed.rows.map { r ->
                r.toMutableList().apply { repeat(n) { add(insertAt, "") } }
            }
            s.copy(csvEditor = ed.copy(columns = updatedCols, rows = updatedRows, activeCol = insertAt))
        }
    }

    fun csvDeleteRow(rowIdx: Int) {
        val ed = _state.value.csvEditor
        if (ed.rows.size <= 1) {
            _state.update { it.copy(csvEditor = ed.copy(rows = listOf(List(ed.columns.size) { "" }))) }
            showToast("Row cleared (table requires at least 1 row).", ToastLevel.INFO)
            return
        }
        viewModelScope.launch {
            _state.update { it.copy(csvEditor = it.csvEditor.copy(vanishingRow = rowIdx)) }
            delay(170)
            _state.update { s ->
                val cur = s.csvEditor
                val nextRows = cur.rows.filterIndexed { i, _ -> i != rowIdx }
                s.copy(csvEditor = cur.copy(rows = nextRows, vanishingRow = null, activeRow = cur.activeRow.coerceAtMost(nextRows.lastIndex)))
            }
        }
    }

    fun csvDeleteCol(colIdx: Int) {
        val ed = _state.value.csvEditor
        if (ed.columns.size <= 1) {
            showToast("Must keep at least 1 column.", ToastLevel.WARN)
            return
        }
        viewModelScope.launch {
            _state.update { it.copy(csvEditor = it.csvEditor.copy(vanishingCol = colIdx)) }
            delay(170)
            _state.update { s ->
                val cur = s.csvEditor
                val nextCols = cur.columns.filterIndexed { i, _ -> i != colIdx }
                val nextRows = cur.rows.map { r -> r.filterIndexed { i, _ -> i != colIdx } }
                s.copy(csvEditor = cur.copy(columns = nextCols, rows = nextRows, vanishingCol = null, activeCol = cur.activeCol.coerceAtMost(nextCols.lastIndex)))
            }
        }
    }

    fun csvMoveRow(fromIdx: Int, toIdx: Int) {
        _state.update { s ->
            val ed = s.csvEditor
            if (fromIdx !in ed.rows.indices || toIdx !in ed.rows.indices || fromIdx == toIdx) return@update s
            val mut = ed.rows.toMutableList()
            val item = mut.removeAt(fromIdx)
            mut.add(toIdx, item)
            s.copy(csvEditor = ed.copy(rows = mut, activeRow = toIdx))
        }
    }

    fun csvMoveCol(fromIdx: Int, toIdx: Int) {
        _state.update { s ->
            val ed = s.csvEditor
            if (fromIdx !in ed.columns.indices || toIdx !in ed.columns.indices || fromIdx == toIdx) return@update s
            val colsMut = ed.columns.toMutableList()
            val colName = colsMut.removeAt(fromIdx)
            colsMut.add(toIdx, colName)
            val rowsMut = ed.rows.map { r ->
                val rm = r.toMutableList()
                val v = rm.removeAt(fromIdx)
                rm.add(toIdx, v)
                rm
            }
            s.copy(csvEditor = ed.copy(columns = colsMut, rows = rowsMut, activeCol = toIdx))
        }
    }

    fun csvPasteTabular(clipText: String, targetRow: Int?, targetCol: Int?) {
        if (clipText.isBlank()) return
        val delim = if ('\t' in clipText) '\t' else ','
        val parsed = SheetImporter.parseDelimitedRecords(clipText.trim(), delim).filter { row -> row.any { it.isNotEmpty() } }
        if (parsed.isEmpty()) return

        _state.update { s ->
            val ed = s.csvEditor
            val isBlankTable = ed.rows.size <= 1 && ed.rows.firstOrNull()?.all { it.isBlank() } == true
            if (targetRow == null || (isBlankTable && targetRow == 0 && parsed.size > 1)) {
                val headers = parsed[0].mapIndexed { idx, h -> h.ifBlank { "col_${idx + 1}" } }
                val data = if (parsed.size > 1) {
                    parsed.drop(1).map { r -> List(headers.size) { ci -> r.getOrElse(ci) { "" } } }
                } else {
                    listOf(List(headers.size) { "" })
                }
                s.copy(csvEditor = ed.copy(columns = headers, rows = data))
            } else {
                val r0 = targetRow
                val c0 = targetCol ?: 0
                val maxCols = maxOf(ed.columns.size, parsed.maxOf { it.size } + c0)
                val newCols = ed.columns.toMutableList()
                while (newCols.size < maxCols) newCols.add("Column${newCols.size + 1}")
                val newRows = ed.rows.map { r -> r.toMutableList().apply { while (size < maxCols) add("") } }.toMutableList()
                while (newRows.size < r0 + parsed.size) {
                    newRows.add(MutableList(maxCols) { "" })
                }
                parsed.forEachIndexed { dr, pr ->
                    pr.forEachIndexed { dc, cell ->
                        newRows[r0 + dr][c0 + dc] = cell
                    }
                }
                s.copy(csvEditor = ed.copy(columns = newCols, rows = newRows))
            }
        }
        showToast("Pasted ${parsed.size} row(s) into spreadsheet", ToastLevel.SUCCESS)
    }

    fun csvSaveToDb() {
        val ed = _state.value.csvEditor
        val cols = ed.columns.mapIndexed { i, c -> c.trim().ifEmpty { "col_${i + 1}" } }
        val nonEmptyRows = ed.rows.filter { r -> r.any { it.isNotBlank() } }
            .ifEmpty { listOf(List(cols.size) { "" }) }

        viewModelScope.launch {
            _state.update { it.copy(csvEditor = ed.copy(isSaving = true)) }
            val res = withContext(Dispatchers.IO) {
                runCatching { db.saveCsvTable(ed.tableName, cols, nonEmptyRows, ed.isNew) }
            }
            res.onSuccess { saved ->
                _state.update { it.copy(csvEditor = CsvEditorState()) }
                refreshSchema(selectTable = saved.tableName, runDefaultQuery = true)
                showToast("Saved table '${saved.tableName}' (${saved.inserted} rows)", ToastLevel.SUCCESS)
            }.onFailure { err ->
                _state.update { it.copy(csvEditor = ed.copy(isSaving = false)) }
                showToast("Save failed: ${err.message}", ToastLevel.ERROR)
            }
        }
    }

    // ── Column Stats & Saved Reports ──────────────────────────────────────────

    fun openColumnStats(tableName: String, colName: String) {
        viewModelScope.launch {
            val res = withContext(Dispatchers.IO) { runCatching { db.getColumnStats(tableName, colName) } }
            res.onSuccess { stats ->
                _state.update { it.copy(columnStatsPopup = stats) }
            }.onFailure { err ->
                showToast("Stats error: ${err.message}", ToastLevel.ERROR)
            }
        }
    }

    fun closeColumnStats() {
        _state.update { it.copy(columnStatsPopup = null) }
    }

    fun addFilterFromStats(tableName: String, colName: String, sampleValue: String = "") {
        closeColumnStats()
        val cur = activeTab()
        if (cur.activeTable != tableName) {
            selectSingleTable(tableName, runQuery = false)
        }
        val tab = activeTab()
        val meta = tab.tableColumns.firstOrNull { it.name == colName }
        val op = if (sampleValue.isNotBlank()) "equals" else (meta?.operators?.firstOrNull() ?: "contains")
        val cond = FilterNode.Condition(
            field = colName,
            operator = op,
            value = sampleValue,
            category = meta?.category ?: "text",
            tablePrefix = if (tab.selectedTables.size > 1) "$tableName." else ""
        )
        val groups = tab.filterGroups.toMutableList()
        if (groups.isEmpty()) {
            groups.add(FilterNode.Group(joiner = "AND", items = listOf(cond)))
        } else {
            val last = groups.last()
            groups[groups.lastIndex] = last.copy(items = last.items + cond)
        }
        updateTab(tab.id) { it.copy(filterGroups = groups) }
        _state.update { it.copy(mainNav = MainNavDestination.QUERY, querySubPane = QuerySubPane.FILTER) }
        scheduleSqlPreview()
        showToast("Added filter on \"$colName\"", ToastLevel.SUCCESS)
    }

    fun copyFullSchemaText() {
        val text = buildString {
            _state.value.schema.forEach { t ->
                val cols = t.columns.filter { !it.name.startsWith("_") }
                appendLine("Table \"${t.table}\" (${t.rowCount} rows):")
                cols.forEach { c -> appendLine("  - ${c.name}: ${c.type}") }
                appendLine()
            }
        }
        if (text.isBlank()) {
            showToast("No tables imported yet.", ToastLevel.WARN)
            return
        }
        copyTextToClipboard(text, "Schema copied to clipboard!")
    }

    fun openCustomReportModal(show: Boolean) {
        _state.update { it.copy(showCustomReportModal = show) }
    }

    fun saveCustomReport(title: String, icon: String, sql: String) {
        val t = title.trim()
        val s = sql.trim()
        if (t.isEmpty() || s.isEmpty()) {
            showToast("Title and SQL are required.", ToastLevel.WARN)
            return
        }
        val updated = _state.value.customReports + CustomReport(t, icon.ifBlank { "📌" }, s)
        _state.update { it.copy(customReports = updated, showCustomReportModal = false) }
        viewModelScope.launch(Dispatchers.IO) {
            db.setSetting("ap_custom_reports", gson.toJson(updated))
        }
        showToast("Saved report '$t'", ToastLevel.SUCCESS)
    }

    fun runCustomReport(report: CustomReport) {
        val cur = activeTab()
        updateTab(cur.id) { it.copy(sql = report.sql) }
        _state.update { it.copy(mainNav = MainNavDestination.QUERY, querySubPane = QuerySubPane.RESULTS) }
        viewModelScope.launch { runSqlInternal(report.sql, cur.id, logToHistory = true, switchToResults = true) }
    }

    fun deleteCustomReport(index: Int) {
        val updated = _state.value.customReports.filterIndexed { i, _ -> i != index }
        _state.update { it.copy(customReports = updated) }
        viewModelScope.launch(Dispatchers.IO) {
            db.setSetting("ap_custom_reports", gson.toJson(updated))
        }
    }

    // ── Autonomous ReAct AI Agent + Live Sequential Execution ─────────────────

    fun setAiContextMode(mode: String, customTables: List<String> = emptyList()) {
        val cur = activeTab()
        updateTab(cur.id) { it.copy(aiContextMode = mode, aiContextSelection = customTables) }
    }

    fun sendAiChatMessage(promptText: String) {
        val text = promptText.trim()
        if (text.isEmpty() || _state.value.aiIsSending) return

        val s = _state.value
        val hasAnyKey = s.aiSettings.openrouterKey.isNotBlank() ||
            s.aiSettings.geminiKey.isNotBlank() ||
            s.aiSettings.nvidiaKey.isNotBlank()
        if (!hasAnyKey) {
            _state.update { it.copy(showAiSettingsModal = true) }
            showToast("Configure an API key (OpenRouter, Gemini, or NVIDIA) first.", ToastLevel.WARN)
            return
        }

        val tab = activeTab()
        val userMsg = AiChatMessage(role = "user", content = text)
        val updatedMsgs = tab.aiChatHistory + userMsg
        updateTab(tab.id) { it.copy(aiChatHistory = updatedMsgs) }

        _state.update {
            it.copy(
                aiIsSending = true,
                aiLiveSteps = listOf(
                    AiAgentStep(
                        stepIndex = 0,
                        status = "thinking",
                        thought = "Analyzing intent, inspecting schema & planning execution…"
                    )
                )
            )
        }

        viewModelScope.launch {
            val sysPrompt = aiEngine.buildDataAiSystemPrompt(
                schema = _state.value.schema,
                contextMode = tab.aiContextMode,
                selectedContextTables = tab.aiContextSelection,
                activeTables = tab.selectedTables.ifEmpty { listOfNotNull(tab.activeTable.takeIf { it.isNotBlank() }) }
            )

            val res = runCatching {
                aiEngine.sendAiChat(
                    aiSettings = _state.value.aiSettings,
                    messages = updatedMsgs,
                    systemPrompt = sysPrompt,
                    enableAgent = true,
                    onStepLive = { step ->
                        // Reflect agent's live SQL inspection directly in SQL editor!
                        val stepSql = runCatching {
                            if (step.inputJson.startsWith("{")) {
                                JsonParser.parseString(step.inputJson).asJsonObject.get("sql")?.asString
                            } else null
                        }.getOrNull()
                        if (!stepSql.isNullOrBlank() && step.status == "executing") {
                            updateTab(tab.id) { it.copy(sql = stepSql, sqlStatus = "Agent executing ${step.action}…") }
                        }

                        _state.update { curState ->
                            val list = curState.aiLiveSteps.toMutableList()
                            val idx = list.indexOfFirst { it.stepIndex == step.stepIndex && step.stepIndex > 0 }
                            if (idx >= 0) list[idx] = step else list.add(step)
                            curState.copy(aiLiveSteps = list)
                        }
                    },
                    onDbResultLive = { liveRes ->
                        _state.update { curState ->
                            curState.copy(
                                tabResults = curState.tabResults + (tab.id to liveRes),
                                sortColumnByTab = curState.sortColumnByTab - tab.id,
                                rowSearchTerm = "",
                                colFilterTerm = ""
                            )
                        }
                        if (liveRes.isMutation) {
                            refreshSchema(selectTable = liveRes.targetTable, runDefaultQuery = false)
                        }
                    }
                )
            }

            res.onSuccess { resp ->
                if (resp.fallbackOccurred && resp.fallbackNote.isNotBlank()) {
                    showToast(resp.fallbackNote, ToastLevel.INFO)
                }
                val botMsg = AiChatMessage(
                    role = "assistant",
                    content = resp.text,
                    reasoning = resp.reasoning,
                    agentSteps = resp.agentSteps
                )
                val finalMsgs = updatedMsgs + botMsg
                updateTab(tab.id) { it.copy(aiChatHistory = finalMsgs) }
                _state.update { it.copy(aiIsSending = false, aiLiveSteps = emptyList()) }

                // Save AI session to SQLite history
                saveCurrentTabAiSession(tab.id, finalMsgs, resp.provider, resp.model)

                // Ensure any extracted non-mutating final SQL queries also execute into the live Output Table
                // (without double-executing mutations already run via db_execute_sql).
                val extractedQueries = aiEngine.extractAllSqlFromResponse(resp.text)
                val nonDupQueries = extractedQueries.filter { q ->
                    val normQ = q.trim().trimEnd(';')
                    val normLast = resp.lastDbResult?.executedSql?.trim()?.trimEnd(';') ?: ""
                    val alreadyRanSame = normQ.equals(normLast, ignoreCase = true)
                    val isReadOnly = Regex("^\\s*(?:SELECT|WITH|EXPLAIN|PRAGMA)\\b", RegexOption.IGNORE_CASE).containsMatchIn(q)
                    !alreadyRanSame && (isReadOnly || resp.lastDbResult?.isMutation != true)
                }
                if (nonDupQueries.isNotEmpty()) {
                    executeAiQueriesSequentially(tab.id, nonDupQueries)
                } else if (resp.lastDbResult != null) {
                    val lastRes = resp.lastDbResult
                    _state.update { curState ->
                        curState.copy(
                            tabResults = curState.tabResults + (tab.id to lastRes),
                            sortColumnByTab = curState.sortColumnByTab - tab.id
                        )
                    }
                }
            }.onFailure { err ->
                val errMsg = AiChatMessage(
                    role = "assistant",
                    content = "⚠️ **Error calling AI service**: ${err.message}\n\nPlease verify your API key in **AI Settings (⚙️)**."
                )
                updateTab(tab.id) { it.copy(aiChatHistory = updatedMsgs + errMsg) }
                _state.update { it.copy(aiIsSending = false, aiLiveSteps = emptyList()) }
                showToast("AI Error: ${err.message}", ToastLevel.ERROR)
            }
        }
    }

    private fun executeAiQueriesSequentially(tabId: String, queries: List<String>) {
        viewModelScope.launch {
            queries.forEachIndexed { idx, sql ->
                if (idx > 0) delay(650)
                updateTab(tabId) { it.copy(sql = sql, sqlStatus = "Executing (${idx + 1}/${queries.size})…") }
                runSqlInternal(sql, tabId, logToHistory = true, switchToResults = false)
            }
        }
    }

    fun loadAiSqlToEditor(sql: String, runImmediately: Boolean) {
        val cur = activeTab()
        updateTab(cur.id) { it.copy(sql = sql) }
        _state.update { it.copy(mainNav = MainNavDestination.QUERY, querySubPane = if (runImmediately) QuerySubPane.RESULTS else QuerySubPane.SQL) }
        if (runImmediately) {
            runSql("primary", switchToResults = true)
        } else {
            showToast("SQL pasted into editor", ToastLevel.SUCCESS)
        }
    }

    fun clearActiveTabAiChat() {
        val cur = activeTab()
        updateTab(cur.id) { it.copy(aiChatHistory = emptyList()) }
        showToast("AI chat cleared for ${cur.title}", ToastLevel.INFO)
    }

    private fun saveCurrentTabAiSession(tabId: String, msgs: List<AiChatMessage>, provider: String, model: String) {
        if (msgs.isEmpty()) return
        val firstUser = msgs.firstOrNull { it.role == "user" }?.content?.take(48) ?: "AI Session"
        viewModelScope.launch(Dispatchers.IO) {
            db.saveAiSession(
                sessionId = "sess_$tabId",
                title = firstUser,
                provider = provider,
                model = model,
                messages = msgs
            )
            val sessions = db.getAiSessions(50)
            _state.update { it.copy(aiSessions = sessions) }
        }
    }

    fun openAiHistoryModal(show: Boolean) {
        if (show) {
            viewModelScope.launch(Dispatchers.IO) {
                val sessions = db.getAiSessions(50)
                _state.update { it.copy(aiSessions = sessions, showAiHistoryModal = true) }
            }
        } else {
            _state.update { it.copy(showAiHistoryModal = false) }
        }
    }

    fun restoreAiSession(session: AiChatSession) {
        val cur = activeTab()
        updateTab(cur.id) { it.copy(aiChatHistory = session.messages) }
        _state.update { it.copy(showAiHistoryModal = false) }
        showToast("Restored AI session '${session.title}'", ToastLevel.SUCCESS)
    }

    fun deleteAiSession(sessionId: String) {
        viewModelScope.launch(Dispatchers.IO) {
            db.deleteAiSession(sessionId)
            val sessions = db.getAiSessions(50)
            _state.update { it.copy(aiSessions = sessions) }
        }
    }

    fun openAiSettingsModal(show: Boolean) {
        _state.update { it.copy(showAiSettingsModal = show) }
    }

    fun saveAiSettings(newSettings: AiSettings) {
        _state.update { it.copy(aiSettings = newSettings, showAiSettingsModal = false) }
        viewModelScope.launch(Dispatchers.IO) {
            db.saveSettings(
                mapOf(
                    "ai_provider" to newSettings.provider,
                    "ai_openrouter_key" to newSettings.openrouterKey,
                    "ai_openrouter_model" to newSettings.openrouterModel,
                    "ai_gemini_key" to newSettings.geminiKey,
                    "ai_gemini_model" to newSettings.geminiModel,
                    "ai_nvidia_key" to newSettings.nvidiaKey,
                    "ai_nvidia_model" to newSettings.nvidiaModel,
                    "ai_fallback_chain" to gson.toJson(newSettings.fallbackChain)
                )
            )
        }
        showToast("AI settings saved!", ToastLevel.SUCCESS)
    }

    // ── PDF Export Dialog & Ultra Dev Mode Studio ─────────────────────────────

    fun openPdfExportModal() {
        val res = _state.value.tabResults[activeTab().id]
        if (res == null || res.columns.isEmpty()) {
            showToast("Run a query first to export PDF.", ToastLevel.WARN)
            return
        }
        val curTab = activeTab()
        val defaultTitle = curTab.activeTable.ifBlank { curTab.title }
        val specs = PdfExporter.computeDefaultColSpecs(res.columns, res.rows, shortenHeaders = true)
        _state.update { s ->
            s.copy(
                showPdfExportModal = true,
                pdfConfig = s.pdfConfig.copy(
                    title = defaultTitle,
                    orgName = s.orgName,
                    customCss = s.pdfConfig.customCss.ifBlank { s.pdfDefaultCss },
                    colWidths = specs.widths,
                    colHeaders = specs.headers,
                    colVisible = null,
                    extraCols = emptyList(),
                    extraBlankRows = 0
                )
            )
        }
    }

    fun closePdfExportModal() {
        _state.update { it.copy(showPdfExportModal = false) }
    }

    fun updatePdfConfig(updater: (PdfExportConfig) -> PdfExportConfig) {
        _state.update { it.copy(pdfConfig = updater(it.pdfConfig)) }
        if (_state.value.showUltraDevMode) scheduleDevPreviewRefresh()
    }

    fun openUltraDevMode() {
        val res = _state.value.tabResults[activeTab().id]
        if (res == null || res.columns.isEmpty()) {
            showToast("Run a query first to open Ultra Dev Mode.", ToastLevel.WARN)
            return
        }
        val curTab = activeTab()
        val cfg = _state.value.pdfConfig.let { existing ->
            val specs = PdfExporter.computeDefaultColSpecs(res.columns, res.rows, existing.shortenHeaders)
            existing.copy(
                title = existing.title.ifBlank { curTab.activeTable.ifBlank { "Query Results" } },
                orgName = existing.orgName.ifBlank { _state.value.orgName },
                customCss = existing.customCss.ifBlank { _state.value.pdfDefaultCss.ifBlank { PdfExporter.PDF_PRESETS["executive"].orEmpty() } },
                colWidths = if (existing.colWidths.isEmpty()) specs.widths else existing.colWidths,
                colHeaders = if (existing.colHeaders.isEmpty()) specs.headers else existing.colHeaders
            )
        }
        viewModelScope.launch(Dispatchers.IO) {
            val files = PdfExporter.writeDevFiles(app, res.columns, res.rows, cfg)
            val html = buildDevPreviewHtml(cfg, files, res)
            _state.update {
                it.copy(
                    showPdfExportModal = false,
                    showUltraDevMode = true,
                    pdfConfig = cfg,
                    devFileBuffers = files,
                    devPreviewHtml = html
                )
            }
        }
    }

    fun closeUltraDevMode() {
        _state.update { s ->
            s.copy(showUltraDevMode = false, pdfDefaultCss = s.pdfConfig.customCss)
        }
    }

    private fun buildDevPreviewHtml(
        cfg: PdfExportConfig,
        files: Map<String, String>,
        res: QueryExecutionResult
    ): String {
        val (cols, rows) = resolveDevDataset(res, files["data.csv"], cfg.extraCols)
        val logo = _state.value.orgLogoSquareB64.ifBlank { _state.value.orgLogoBannerB64 }
        return PdfExporter.buildPdfPreviewHtml(
            columns = cols,
            rows = rows,
            config = cfg,
            logoB64 = logo,
            sqlDisplay = activeTab().sql
        )
    }

    private fun resolveDevDataset(
        res: QueryExecutionResult,
        customCsv: String?,
        extraCols: List<String>
    ): Pair<List<String>, List<Map<String, String?>>> {
        val basePair = if (!customCsv.isNullOrBlank()) {
            runCatching {
                val parsed = SheetImporter.readCsvFromText(customCsv, 0)
                val cols = parsed.headers
                val rows = parsed.dataRows.map { r ->
                    LinkedHashMap<String, String?>().apply {
                        cols.forEachIndexed { idx, c -> put(c, r.getOrNull(idx) ?: "") }
                    }
                }
                cols to rows
            }.getOrElse { res.columns to res.rows }
        } else {
            res.columns to res.rows
        }

        val colsMut = basePair.first.toMutableList()
        val rowsMut = basePair.second.map { it.toMutableMap() }
        extraCols.forEach { ec ->
            if (ec.isNotBlank() && ec !in colsMut) {
                colsMut.add(ec)
                rowsMut.forEach { it[ec] = "" }
            }
        }
        return colsMut to rowsMut
    }

    fun scheduleDevPreviewRefresh() {
        devPreviewJob?.cancel()
        devPreviewJob = viewModelScope.launch(Dispatchers.IO) {
            delay(220)
            val res = _state.value.tabResults[activeTab().id] ?: return@launch
            val s = _state.value
            val html = buildDevPreviewHtml(s.pdfConfig, s.devFileBuffers, res)
            _state.update { it.copy(devPreviewHtml = html) }
        }
    }

    fun applyPdfPreset(presetKey: String) {
        val css = PdfExporter.PDF_PRESETS[presetKey] ?: return
        updatePdfConfig { it.copy(customCss = css) }
        _state.update { it.copy(devFileBuffers = it.devFileBuffers + ("style.css" to css)) }
        showToast("Applied '$presetKey' PDF preset", ToastLevel.SUCCESS)
    }

    fun saveCustomPdfStyle(name: String, css: String) {
        if (name.isBlank() || css.isBlank()) {
            showToast("Style name and CSS are required.", ToastLevel.WARN)
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            db.savePdfStyle(name, css)
            val styles = db.getPdfStyles()
            _state.update { it.copy(customPdfStyles = styles) }
            showToast("Saved custom style '$name'", ToastLevel.SUCCESS)
        }
    }

    fun deleteCustomPdfStyle(name: String) {
        viewModelScope.launch(Dispatchers.IO) {
            db.deletePdfStyle(name)
            val styles = db.getPdfStyles()
            _state.update { it.copy(customPdfStyles = styles) }
            showToast("Deleted style '$name'", ToastLevel.INFO)
        }
    }

    fun setPdfCssAsDefault(css: String) {
        _state.update { it.copy(pdfDefaultCss = css) }
        viewModelScope.launch(Dispatchers.IO) { db.setSetting("pdf_custom_css", css) }
        showToast("Saved as default PDF style!", ToastLevel.SUCCESS)
    }

    fun distributePdfColumnsEvenly() {
        val res = _state.value.tabResults[activeTab().id] ?: return
        val cfg = _state.value.pdfConfig
        val allCols = (res.columns + cfg.extraCols).distinct()
        val visCols = if (cfg.colVisible != null) allCols.filter { it in cfg.colVisible } else allCols
        if (visCols.isEmpty()) return
        val equalW = (100f / visCols.size).coerceAtLeast(3f)
        val newWidths = cfg.colWidths.toMutableMap().apply {
            visCols.forEach { put(it, (equalW * 10f).toInt() / 10f) }
        }
        updatePdfConfig { it.copy(colWidths = newWidths) }
        showToast("Distributed ${visCols.size} columns evenly", ToastLevel.INFO)
    }

    fun resetPdfColumns() {
        val res = _state.value.tabResults[activeTab().id] ?: return
        val cfg = _state.value.pdfConfig
        val allCols = (res.columns + cfg.extraCols).distinct()
        val specs = PdfExporter.computeDefaultColSpecs(allCols, res.rows, cfg.shortenHeaders)
        updatePdfConfig { it.copy(colWidths = specs.widths, colHeaders = specs.headers, colVisible = null) }
        showToast("Column layout reset", ToastLevel.INFO)
    }

    fun addExtraPdfColumn(colName: String) {
        val clean = colName.trim()
        if (clean.isEmpty()) return
        val res = _state.value.tabResults[activeTab().id] ?: return
        val cfg = _state.value.pdfConfig
        if (clean in res.columns || clean in cfg.extraCols) {
            showToast("Column '$clean' already exists", ToastLevel.WARN)
            return
        }
        val nextExtra = cfg.extraCols + clean
        val allCols = res.columns + nextExtra
        val specs = PdfExporter.computeDefaultColSpecs(allCols, res.rows, cfg.shortenHeaders)
        updatePdfConfig {
            it.copy(
                extraCols = nextExtra,
                colWidths = specs.widths,
                colHeaders = it.colHeaders + (clean to clean.replace('_', ' ')),
                colVisible = it.colVisible?.plus(clean)
            )
        }
        showToast("Added extra column '$clean'", ToastLevel.SUCCESS)
    }

    fun removeExtraPdfColumn(colName: String) {
        val res = _state.value.tabResults[activeTab().id] ?: return
        val cfg = _state.value.pdfConfig
        val nextExtra = cfg.extraCols.filterNot { it == colName }
        val specs = PdfExporter.computeDefaultColSpecs(res.columns + nextExtra, res.rows, cfg.shortenHeaders)
        updatePdfConfig {
            it.copy(
                extraCols = nextExtra,
                colWidths = specs.widths,
                colHeaders = it.colHeaders - colName,
                colVisible = it.colVisible?.minus(colName)
            )
        }
    }

    fun setDevFileTab(fileTab: String) {
        _state.update { it.copy(devActiveFileTab = fileTab) }
    }

    fun updateDevFileContent(fileTab: String, content: String) {
        _state.update { s ->
            val nextBuf = s.devFileBuffers + (fileTab to content)
            val nextCfg = if (fileTab == "style.css") s.pdfConfig.copy(customCss = content) else s.pdfConfig
            s.copy(devFileBuffers = nextBuf, pdfConfig = nextCfg)
        }
        if (fileTab == "style.css" || fileTab == "data.csv") scheduleDevPreviewRefresh()
    }

    fun saveDevFileToDisk(fileTab: String) {
        val content = _state.value.devFileBuffers[fileTab] ?: return
        viewModelScope.launch(Dispatchers.IO) {
            runCatching { PdfExporter.writeDevFile(app, fileTab, content) }
                .onSuccess { showToast("Saved $fileTab", ToastLevel.SUCCESS) }
                .onFailure { showToast("Save failed: ${it.message}", ToastLevel.ERROR) }
        }
    }

    fun setDevZoom(mode: String, customScale: Float = _state.value.devCustomZoom) {
        _state.update { it.copy(devZoomMode = mode, devCustomZoom = customScale.coerceIn(0.25f, 3.0f)) }
    }

    fun sendPdfDesignAiMessage(prompt: String) {
        val text = prompt.trim()
        if (text.isEmpty() || _state.value.devAiSending) return
        val s = _state.value
        val hasAnyKey = s.aiSettings.openrouterKey.isNotBlank() ||
            s.aiSettings.geminiKey.isNotBlank() ||
            s.aiSettings.nvidiaKey.isNotBlank()
        if (!hasAnyKey) {
            _state.update { it.copy(showAiSettingsModal = true) }
            showToast("Configure an AI API key first.", ToastLevel.WARN)
            return
        }

        val res = s.tabResults[activeTab().id] ?: return
        devUndoSnapshot = DevDesignSnapshot(
            config = s.pdfConfig,
            fileBuf = s.devFileBuffers,
            extraCols = s.pdfConfig.extraCols
        )
        val userMsg = AiChatMessage(role = "user", content = text)
        val history = s.devAiHistory + userMsg
        _state.update { it.copy(devAiHistory = history, devAiSending = true, devCanUndoAi = true) }

        viewModelScope.launch {
            val allCols = (res.columns + s.pdfConfig.extraCols).distinct()
            val csvText = s.devFileBuffers["data.csv"].orEmpty().ifBlank { PdfExporter.buildCsvString(res.columns, res.rows) }
            val pyText = s.devFileBuffers["render.py"].orEmpty()
            val sysPrompt = aiEngine.buildPdfDesignSystemPrompt(s.pdfConfig, allCols, csvText, pyText)

            val aiRes = runCatching {
                aiEngine.sendAiChat(
                    aiSettings = s.aiSettings,
                    messages = history,
                    systemPrompt = sysPrompt,
                    enableAgent = false
                )
            }
            aiRes.onSuccess { resp ->
                val applied = aiEngine.applyPdfDesignAiReply(resp.text, _state.value.pdfConfig, allCols, _state.value.devFileBuffers)
                val html = withContext(Dispatchers.IO) { buildDevPreviewHtml(applied.updatedConfig, applied.updatedFiles, res) }
                val botMsg = AiChatMessage(
                    role = "assistant",
                    content = (if (applied.changesSummary.isNotEmpty()) "✨ **Applied (${applied.changesSummary.joinToString(" · ")})**\n\n" else "") + resp.text
                )
                _state.update {
                    it.copy(
                        pdfConfig = applied.updatedConfig,
                        devFileBuffers = applied.updatedFiles,
                        devPreviewHtml = html,
                        devAiHistory = history + botMsg,
                        devAiSending = false
                    )
                }
            }.onFailure { err ->
                val errMsg = AiChatMessage(role = "assistant", content = "⚠️ Error: ${err.message}")
                _state.update { it.copy(devAiHistory = history + errMsg, devAiSending = false) }
            }
        }
    }

    fun undoPdfDesignAi() {
        val snap = devUndoSnapshot ?: return
        devUndoSnapshot = null
        val res = _state.value.tabResults[activeTab().id]
        viewModelScope.launch {
            val html = if (res != null) withContext(Dispatchers.IO) { buildDevPreviewHtml(snap.config, snap.fileBuf, res) } else _state.value.devPreviewHtml
            _state.update {
                it.copy(
                    pdfConfig = snap.config,
                    devFileBuffers = snap.fileBuf,
                    devPreviewHtml = html,
                    devCanUndoAi = false
                )
            }
            showToast("Reverted last AI design change", ToastLevel.SUCCESS)
        }
    }

    fun exportPdfNow() {
        val res = _state.value.tabResults[activeTab().id] ?: return
        val s = _state.value
        val (cols, rows) = if (s.showUltraDevMode) {
            resolveDevDataset(res, s.devFileBuffers["data.csv"], s.pdfConfig.extraCols)
        } else {
            res.columns to res.rows
        }
        val logo = s.orgLogoSquareB64.ifBlank { s.orgLogoBannerB64 }
        val sqlDisplay = activeTab().sql

        viewModelScope.launch {
            val exportRes = withContext(Dispatchers.IO) {
                runCatching {
                    PdfExporter.exportPdfVector(
                        context = app,
                        columns = cols,
                        rows = rows,
                        config = s.pdfConfig,
                        logoB64 = logo,
                        sqlDisplay = sqlDisplay,
                        sourceLabel = activeTab().activeTable
                    )
                }
            }
            exportRes.onSuccess { saved ->
                _state.update { it.copy(showPdfExportModal = false, lastExportedFile = saved) }
                showToast("PDF exported: ${saved.displayPath}", ToastLevel.SUCCESS)
            }.onFailure { err ->
                showToast("PDF export failed: ${err.message}", ToastLevel.ERROR)
            }
        }
    }

    fun openSavedFile(saved: PdfExporter.SavedExportFile) {
        val mime = if (saved.displayName.endsWith(".pdf", true)) "application/pdf" else "text/csv"
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(saved.contentUri, mime)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { app.startActivity(intent) }.onFailure {
            shareSavedFile(saved)
        }
    }

    fun shareSavedFile(saved: PdfExporter.SavedExportFile) {
        val mime = if (saved.displayName.endsWith(".pdf", true)) "application/pdf" else "text/csv"
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mime
            putExtra(Intent.EXTRA_STREAM, saved.contentUri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(intent, "Share ${saved.displayName}").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { app.startActivity(chooser) }
    }

    // ── Settings, Themes, Logos, Query Log, Advanced DB Admin ─────────────────

    fun openSettings(initialTab: Int = 0) {
        viewModelScope.launch(Dispatchers.IO) {
            val logs = db.getQueryLog()
            val styles = db.getPdfStyles()
            _state.update {
                it.copy(
                    showSettingsModal = true,
                    settingsInitialTab = initialTab,
                    queryLogs = logs,
                    customPdfStyles = styles,
                    dbSizeLabel = formatDbSize()
                )
            }
        }
    }

    fun closeSettings() {
        _state.update { it.copy(showSettingsModal = false) }
    }

    fun applyTheme(themeId: String) {
        _state.update { it.copy(themeId = themeId) }
        viewModelScope.launch(Dispatchers.IO) { db.setSetting("ap_theme", themeId) }
    }

    fun saveOrgAndPdfSettings(orgName: String, pdfDevMode: Boolean, defaultCss: String) {
        _state.update {
            it.copy(
                orgName = orgName.trim(),
                pdfDevModeEnabled = pdfDevMode,
                pdfDefaultCss = defaultCss,
                pdfConfig = it.pdfConfig.copy(orgName = orgName.trim(), customCss = defaultCss)
            )
        }
        viewModelScope.launch(Dispatchers.IO) {
            db.saveSettings(
                mapOf(
                    "org_name" to orgName.trim(),
                    "pdf_dev_mode" to if (pdfDevMode) "1" else "0",
                    "pdf_custom_css" to defaultCss
                )
            )
        }
        showToast("Settings saved!", ToastLevel.SUCCESS)
    }

    fun uploadLogoFromUri(uri: Uri, isSquare: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                val bytes = app.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                    ?: throw IllegalArgumentException("Cannot read image")
                val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                    ?: throw IllegalArgumentException("Invalid image format")
                // Scale cleanly to max 512px for crisp PDF headers while keeping DB lightweight
                val maxDim = 512f
                val scale = minOf(maxDim / bmp.width, maxDim / bmp.height, 1f)
                val scaled = if (scale < 1f) {
                    Bitmap.createScaledBitmap(bmp, (bmp.width * scale).toInt(), (bmp.height * scale).toInt(), true)
                } else bmp
                val baos = ByteArrayOutputStream()
                scaled.compress(Bitmap.CompressFormat.PNG, 95, baos)
                Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)
            }.onSuccess { b64 ->
                if (isSquare) {
                    db.setSetting("org_logo_sq_b64", b64)
                    _state.update { it.copy(orgLogoSquareB64 = b64) }
                } else {
                    db.setSetting("org_logo_b64", b64)
                    _state.update { it.copy(orgLogoBannerB64 = b64) }
                }
                showToast("Logo uploaded!", ToastLevel.SUCCESS)
            }.onFailure { err ->
                showToast("Logo upload failed: ${err.message}", ToastLevel.ERROR)
            }
        }
    }

    fun clearLogo(isSquare: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            if (isSquare) {
                db.setSetting("org_logo_sq_b64", "")
                _state.update { it.copy(orgLogoSquareB64 = "") }
            } else {
                db.setSetting("org_logo_b64", "")
                _state.update { it.copy(orgLogoBannerB64 = "") }
            }
            showToast("Logo removed", ToastLevel.INFO)
        }
    }

    fun setQueryLogSearch(term: String) {
        _state.update { it.copy(queryLogSearch = term) }
    }

    fun useQueryLogEntry(entry: QueryLogEntry) {
        val cur = activeTab()
        var restoredBuilder = false
        if (!entry.builderStateJson.isNullOrBlank()) {
            runCatching {
                val obj = JsonParser.parseString(entry.builderStateJson).asJsonObject
                val tbl = obj.get("table")?.asString ?: cur.activeTable
                val sortCol = obj.get("sortCol")?.asString ?: ""
                val sortDir = obj.get("sortDir")?.asString ?: "ASC"
                val lim = obj.get("limit")?.asInt?.toString() ?: "5000"
                val selectPills: List<SelectPill> = obj.get("selectPills")?.let {
                    gson.fromJson(it, object : TypeToken<List<SelectPill>>() {}.type)
                } ?: emptyList()
                val groupByPills: List<GroupByPill> = obj.get("groupByPills")?.let {
                    gson.fromJson(it, object : TypeToken<List<GroupByPill>>() {}.type)
                } ?: emptyList()
                val groups = parseFilterGroupsJson(obj.get("groups"))

                val cols = _state.value.schema.firstOrNull { it.table == tbl }?.columns?.filter { !it.name.startsWith("_") } ?: cur.tableColumns
                updateTab(cur.id) {
                    it.copy(
                        activeTable = tbl,
                        selectedTables = listOf(tbl),
                        tableColumns = cols,
                        filterGroups = groups,
                        selectPills = selectPills,
                        groupByPills = groupByPills,
                        havingAgg = obj.get("havingAgg")?.asString ?: "",
                        havingOp = obj.get("havingOp")?.asString ?: ">",
                        havingVal = obj.get("havingVal")?.asString ?: "",
                        havingVal2 = obj.get("havingVal2")?.asString ?: "",
                        sortCol = sortCol,
                        sortDir = sortDir,
                        limit = lim,
                        sql = entry.sqlText
                    )
                }
                restoredBuilder = true
            }
        }
        if (!restoredBuilder) {
            updateTab(cur.id) { it.copy(sql = entry.sqlText) }
        }
        _state.update {
            it.copy(
                showSettingsModal = false,
                mainNav = MainNavDestination.QUERY,
                querySubPane = QuerySubPane.RESULTS
            )
        }
        viewModelScope.launch { runSqlInternal(entry.sqlText, cur.id, logToHistory = false, switchToResults = true) }
        showToast(if (restoredBuilder) "Restored query & visual filters!" else "Query restored & executed!", ToastLevel.SUCCESS)
    }

    private fun parseFilterGroupsJson(el: com.google.gson.JsonElement?): List<FilterNode.Group> {
        if (el == null || !el.isJsonArray) return emptyList()
        fun parseNode(obj: com.google.gson.JsonObject): FilterNode {
            if (obj.has("items")) {
                val items = obj.getAsJsonArray("items").map { parseNode(it.asJsonObject) }
                return FilterNode.Group(
                    id = obj.get("id")?.asString ?: UUID.randomUUID().toString().take(8),
                    joiner = obj.get("joiner")?.asString ?: "OR",
                    items = items
                )
            }
            return FilterNode.Condition(
                id = obj.get("id")?.asString ?: UUID.randomUUID().toString().take(8),
                joiner = obj.get("joiner")?.asString ?: "AND",
                field = obj.get("field")?.asString ?: "",
                operator = obj.get("operator")?.asString ?: "equals",
                value = obj.get("value")?.asString ?: "",
                value2 = obj.get("value2")?.asString ?: "",
                category = obj.get("category")?.asString ?: "text",
                tablePrefix = obj.get("tablePrefix")?.asString ?: "",
                rhsType = obj.get("rhsType")?.asString ?: "value"
            )
        }
        return el.asJsonArray.mapNotNull { runCatching { parseNode(it.asJsonObject) as? FilterNode.Group }.getOrNull() }
    }

    fun clearQueryLog() {
        viewModelScope.launch(Dispatchers.IO) {
            db.clearQueryLog()
            _state.update { it.copy(queryLogs = emptyList()) }
            showToast("Query log cleared", ToastLevel.INFO)
        }
    }

    fun runAdvancedRawSql(sql: String) {
        if (sql.isBlank()) return
        viewModelScope.launch(Dispatchers.IO) {
            val out = runCatching {
                val res = db.executeQueryFull(sql)
                if (res.columns.isNotEmpty()) {
                    val preview = res.rows.take(100).joinToString("\n") { r ->
                        res.columns.joinToString(" | ") { c -> "${c}=${r[c]}" }
                    }
                    "Columns: ${res.columns.joinToString(", ")}\nRows (${res.rows.size}):\n$preview"
                } else {
                    res.message
                }
            }.getOrElse { "ERROR: ${it.message}" }
            _state.update { it.copy(advancedSqlResult = out) }
            refreshSchema(runDefaultQuery = false)
        }
    }

    fun dropAllImportedTables() {
        viewModelScope.launch(Dispatchers.IO) {
            val dropped = db.dropAllTables()
            _state.update { s ->
                s.copy(
                    advancedSqlResult = "Dropped ${dropped.size} table(s): ${dropped.joinToString(", ").ifBlank { "none" }}",
                    tabResults = emptyMap(),
                    tabs = listOf(WorkspaceTabState()),
                    activeTabId = "tab_1"
                )
            }
            refreshSchema(runDefaultQuery = false)
            showToast("Dropped ${dropped.size} table(s)", ToastLevel.INFO)
        }
    }

    fun vacuumDatabase() {
        viewModelScope.launch(Dispatchers.IO) {
            db.vacuumDatabase()
            _state.update { it.copy(advancedSqlResult = "VACUUM complete.", dbSizeLabel = formatDbSize()) }
            showToast("Database vacuumed!", ToastLevel.SUCCESS)
        }
    }

    fun deleteEntireDatabase() {
        viewModelScope.launch(Dispatchers.IO) {
            db.deleteDatabase()
            _state.update {
                QueriiUiState(
                    showSettingsModal = true,
                    settingsInitialTab = 4,
                    advancedSqlResult = "Database deleted and re-initialized cleanly.",
                    dbSizeLabel = formatDbSize()
                )
            }
            showToast("Database reset cleanly", ToastLevel.INFO)
        }
    }

    private fun formatDbSize(): String {
        val bytes = db.dbFile.length()
        return when {
            bytes < 1024 -> "$bytes B"
            bytes < 1024 * 1024 -> "${bytes / 1024} KB"
            else -> String.format("%.2f MB", bytes / (1024f * 1024f))
        }
    }
}
