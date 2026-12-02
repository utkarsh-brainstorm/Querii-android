package com.utkarsh.querii.model

import java.util.UUID

// ── Schema & Import Models ──────────────────────────────────────────────────

data class ColumnInfo(
    val rawName: String,
    val sqliteName: String,
    val sqlType: String, // INTEGER | REAL | DATE | TIME | TEXT
    val samples: List<String> = emptyList()
)

data class ColumnMeta(
    val name: String,
    val type: String,
    val category: String = "text", // text | number | date | time
    val operators: List<String> = emptyList(),
    val tablePrefix: String = ""
)

data class TableSchema(
    val table: String,
    val columns: List<ColumnMeta>,
    val sampleRows: List<Map<String, String?>> = emptyList(),
    val rowCount: Long = 0L
)

data class ColumnStats(
    val tableName: String,
    val columnName: String,
    val countTotal: Long,
    val countDistinct: Long,
    val countNull: Long,
    val minVal: String?,
    val maxVal: String?,
    val sampleValues: List<String>
)

data class ImportPreview(
    val filename: String,
    val sourceUriString: String,
    val cachedFilePath: String,
    val sheetNames: List<String> = emptyList(),
    val selectedSheetIndex: Int = 0,
    val headerRowIndex: Int = 0,
    val columns: List<ColumnInfo> = emptyList(),
    val rowCount: Int = 0,
    val sampleRows: List<List<String>> = emptyList(),
    val warnings: List<String> = emptyList(),
    val alreadyExists: Boolean = false
)

data class ImportLogEntry(
    val id: Long,
    val filename: String,
    val tableName: String,
    val importedAt: String,
    val rowsImported: Int,
    val colCount: Int,
    val headerRow: Int,
    val overwritten: Boolean
)

data class ImportResult(
    val tableName: String,
    val filename: String,
    val inserted: Int,
    val skipped: Int,
    val colCount: Int
)

// ── Visual Filter & Query Models ────────────────────────────────────────────

sealed class FilterNode {
    abstract val id: String
    abstract val joiner: String // AND | OR

    data class Condition(
        override val id: String = "c_" + UUID.randomUUID().toString().take(8),
        override val joiner: String = "AND",
        val field: String = "",
        val operator: String = "contains",
        val value: String = "",
        val value2: String = "",
        val category: String = "text",
        val tablePrefix: String = "",
        val rhsType: String = "value" // "value" | "column"
    ) : FilterNode()

    data class Group(
        override val id: String = "g_" + UUID.randomUUID().toString().take(8),
        override val joiner: String = "OR",
        val items: List<FilterNode> = emptyList()
    ) : FilterNode()
}

data class JoinClause(
    val id: String = "jc_" + UUID.randomUUID().toString().take(8),
    val table1: String,
    val col1: String,
    val table2: String,
    val col2: String
) {
    val sqlClause: String
        get() = if (col1.isNotBlank() && col2.isNotBlank()) {
            "\"${table1.replace("\"", "\"\"")}\".\"${col1.replace("\"", "\"\"")}\" = " +
                "\"${table2.replace("\"", "\"\"")}\".\"${col2.replace("\"", "\"\"")}\""
        } else ""
}

data class SelectPill(
    val expr: String,
    val label: String,
    val isAgg: Boolean = false
)

data class GroupByPill(
    val expr: String,
    val label: String
)

data class QuerySpec(
    val table: String,
    val filterGroups: List<FilterNode.Group> = emptyList(),
    val orderBy: String = "",
    val orderDir: String = "ASC",
    val limit: Int = 5000,
    val selectExprs: List<String> = emptyList(),
    val selectLabels: List<String> = emptyList(),
    val groupByExprs: List<String> = emptyList(),
    val having: String = "",
    val joinTables: List<String> = emptyList(),
    val joinClauses: List<String> = emptyList()
)

data class QueryExecutionResult(
    val columns: List<String> = emptyList(),
    val rows: List<Map<String, String?>> = emptyList(),
    val totalCount: Int = 0,
    val affectedRows: Int = 0,
    val targetTable: String? = null,
    val isMutation: Boolean = false,
    val message: String = "",
    val executedSql: String = "",
    val durationMs: Long = 0L
)

data class BuilderStateSnapshot(
    val table: String = "",
    val groups: List<FilterNode.Group> = emptyList(),
    val sortCol: String = "",
    val sortDir: String = "ASC",
    val limit: Int = 5000,
    val selectPills: List<SelectPill> = emptyList(),
    val groupByPills: List<GroupByPill> = emptyList(),
    val havingAgg: String = "",
    val havingOp: String = ">",
    val havingVal: String = "",
    val havingVal2: String = "",
    val joinTables: List<String> = emptyList(),
    val joinClauses: List<JoinClause> = emptyList()
)

data class QueryLogEntry(
    val id: Long,
    val sqlText: String,
    val ranAt: String,
    val rowCount: Int,
    val source: String, // "manual" | "filter" | "ai"
    val builderStateJson: String? = null
)

data class DestructiveActionInfo(
    val action: String,
    val table: String,
    val badge: String,
    val detail: String,
    val sql: String,
    val rowCount: Long = -1L
)

// ── Reports & CSV Editor Models ─────────────────────────────────────────────

data class CustomReport(
    val title: String,
    val icon: String = "📌",
    val sql: String
)

data class SqlTemplate(
    val icon: String,
    val title: String,
    val sql: String
)

data class CsvEditorState(
    val isOpen: Boolean = false,
    val tableName: String = "",
    val isNew: Boolean = true,
    val columns: List<String> = emptyList(),
    val rows: List<List<String>> = emptyList(),
    val activeRow: Int = 0,
    val activeCol: Int = 0,
    val vanishingRow: Int? = null,
    val vanishingCol: Int? = null,
    val isSaving: Boolean = false
)

// ── AI Assistant Models ─────────────────────────────────────────────────────

enum class AiProvider(val id: String, val displayName: String, val keyHint: String, val keyUrl: String) {
    OPENROUTER("openrouter", "OpenRouter", "sk-or-v1-...", "https://openrouter.ai/keys"),
    GEMINI("gemini", "Google Gemini", "AIzaSy...", "https://aistudio.google.com/app/apikey"),
    NVIDIA("nvidia", "NVIDIA NIM", "nvapi-...", "https://build.nvidia.com/");

    companion object {
        fun fromId(id: String): AiProvider = entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: OPENROUTER
    }
}

data class AiSettings(
    val provider: String = "gemini",
    val openrouterKey: String = "",
    val openrouterModel: String = "openrouter/free",
    val geminiKey: String = "",
    val geminiModel: String = "gemini-2.5-flash",
    val nvidiaKey: String = "",
    val nvidiaModel: String = "nvidia/nemotron-3-ultra-550b-a55b",
    val fallbackChain: List<String> = listOf("openrouter", "gemini", "nvidia")
)

data class AiAgentStep(
    val stepIndex: Int,
    val status: String, // "thinking" | "executing" | "done" | "error" | "completed"
    val thought: String = "",
    val action: String = "",
    val inputJson: String = "",
    val observation: String = ""
)

data class AiChatMessage(
    val id: String = UUID.randomUUID().toString().take(8),
    val role: String, // "user" | "assistant"
    val content: String,
    val reasoning: String = "",
    val agentSteps: List<AiAgentStep> = emptyList(),
    val timestamp: Long = System.currentTimeMillis()
)

data class AiChatSession(
    val id: String,
    val title: String,
    val provider: String,
    val model: String,
    val messages: List<AiChatMessage>,
    val createdAt: String,
    val updatedAt: String
)

// ── PDF & Ultra Dev Mode Models ─────────────────────────────────────────────

data class CustomPdfStyle(
    val name: String,
    val css: String
)

data class PdfExportConfig(
    val title: String = "Query Results",
    val orgName: String = "",
    val includeLogo: Boolean = true,
    val includeWatermark: Boolean = true,
    val pageSize: String = "A4",        // A4 | A3 | Letter
    val orientation: String = "portrait", // portrait | landscape
    val scale: Float = 1.0f,            // 1.0 | 0.8 | 0.6 | 1.2
    val continuous: Boolean = false,
    val includeSql: Boolean = true,
    val includeSource: Boolean = true,
    val useCustomHtmlCss: Boolean = false,
    val boldData: Boolean = false,
    val showGridLines: Boolean = false,
    val customCss: String = "",
    val colWidths: Map<String, Float> = emptyMap(),
    val colHeaders: Map<String, String> = emptyMap(),
    val colVisible: Set<String>? = null, // null = all
    val extraBlankRows: Int = 0,
    val extraCols: List<String> = emptyList(),
    val shortenHeaders: Boolean = true,
    val fullOverride: Boolean = false,
    val saveFolderUri: String = ""
)

data class DevDesignSnapshot(
    val config: PdfExportConfig,
    val fileBuf: Map<String, String>,
    val extraCols: List<String>
)

// ── Multi-Tab Workspace State ───────────────────────────────────────────────

data class WorkspaceTabState(
    val id: String = "tab_1",
    val title: String = "Query 1",
    val activeTable: String = "",
    val selectedTables: List<String> = emptyList(),
    val joinClauses: List<JoinClause> = emptyList(),
    val tableColumns: List<ColumnMeta> = emptyList(),
    val sql: String = "",
    val lastExecutedSql: String = "",
    val filterGroups: List<FilterNode.Group> = emptyList(),
    val selectPills: List<SelectPill> = emptyList(),
    val groupByPills: List<GroupByPill> = emptyList(),
    val havingAgg: String = "",
    val havingOp: String = ">",
    val havingVal: String = "",
    val havingVal2: String = "",
    val sortCol: String = "",
    val sortDir: String = "ASC",
    val limit: String = "5000",
    val sqlStatus: String = "",
    val currentPage: Int = 0,
    val aiChatHistory: List<AiChatMessage> = emptyList(),
    val aiContextSelection: List<String> = emptyList(), // empty with mode="__ALL__" or "__ACTIVE__" or explicit list
    val aiContextMode: String = "__ALL__" // "__ACTIVE__" | "__ALL__" | "__NONE__" | "__CUSTOM__"
)

enum class ToastLevel { INFO, SUCCESS, WARN, ERROR }

data class ToastMessage(
    val id: Long = System.currentTimeMillis(),
    val text: String,
    val level: ToastLevel = ToastLevel.INFO
)
