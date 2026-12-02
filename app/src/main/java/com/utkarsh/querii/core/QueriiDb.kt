package com.utkarsh.querii.core

import android.content.Context
import android.database.Cursor
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import com.utkarsh.querii.model.AiChatMessage
import com.utkarsh.querii.model.AiChatSession
import com.utkarsh.querii.model.ColumnInfo
import com.utkarsh.querii.model.ColumnMeta
import com.utkarsh.querii.model.ColumnStats
import com.utkarsh.querii.model.CustomPdfStyle
import com.utkarsh.querii.model.ImportLogEntry
import com.utkarsh.querii.model.ImportPreview
import com.utkarsh.querii.model.ImportResult
import com.utkarsh.querii.model.QueryExecutionResult
import com.utkarsh.querii.model.QueryLogEntry
import com.utkarsh.querii.model.TableSchema
import io.requery.android.database.sqlite.SQLiteDatabase
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class QueriiDb(private val context: Context) {

    private val gson = Gson()
    private val dbLock = Any()
    private var database: SQLiteDatabase? = null

    val dbFile: File
        get() = File(context.filesDir, "querii.db")

    val internalTables = setOf(
        "import_log",
        "app_settings",
        "query_log",
        "ai_chat_sessions"
    )

    private fun openOrGetDb(): SQLiteDatabase {
        synchronized(dbLock) {
            val existing = database
            if (existing != null && existing.isOpen) return existing

            dbFile.parentFile?.mkdirs()
            val db = SQLiteDatabase.openOrCreateDatabase(dbFile.absolutePath, null)
            applyPragmas(db)
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS import_log (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    filename TEXT NOT NULL,
                    table_name TEXT NOT NULL,
                    imported_at DATETIME NOT NULL,
                    rows_imported INTEGER,
                    col_count INTEGER,
                    header_row INTEGER DEFAULT 0,
                    overwritten INTEGER DEFAULT 0
                )
                """.trimIndent()
            )
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS app_settings (
                    key TEXT PRIMARY KEY,
                    value TEXT
                )
                """.trimIndent()
            )
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS query_log (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    sql_text TEXT NOT NULL,
                    ran_at DATETIME NOT NULL DEFAULT (datetime('now','localtime')),
                    row_count INTEGER DEFAULT 0,
                    source TEXT DEFAULT 'manual',
                    builder_state TEXT
                )
                """.trimIndent()
            )
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS ai_chat_sessions (
                    id TEXT PRIMARY KEY,
                    title TEXT NOT NULL,
                    provider TEXT,
                    model TEXT,
                    messages_json TEXT NOT NULL,
                    created_at DATETIME NOT NULL DEFAULT (datetime('now','localtime')),
                    updated_at DATETIME NOT NULL DEFAULT (datetime('now','localtime'))
                )
                """.trimIndent()
            )
            // Migration guard for older DBs
            runCatching { db.execSQL("ALTER TABLE query_log ADD COLUMN builder_state TEXT") }

            database = db
            return db
        }
    }

    private fun applyPragmas(db: SQLiteDatabase) {
        val pragmas = listOf(
            "PRAGMA journal_mode=WAL",
            "PRAGMA synchronous=NORMAL",
            "PRAGMA cache_size=-64000",
            "PRAGMA mmap_size=268435456",
            "PRAGMA temp_store=MEMORY",
            "PRAGMA foreign_keys=ON"
        )
        for (p in pragmas) {
            runCatching {
                db.rawQuery(p, null).use { it.moveToFirst() }
            }
        }
    }

    fun initDb() {
        openOrGetDb()
    }

    fun checkpointDb() {
        synchronized(dbLock) {
            val db = database ?: return
            if (!db.isOpen) return
            runCatching { db.rawQuery("PRAGMA wal_checkpoint(TRUNCATE)", null).use { it.moveToFirst() } }
            runCatching { db.execSQL("PRAGMA optimize") }
        }
    }

    // ── Settings ──────────────────────────────────────────────────────────────

    fun getSetting(key: String, default: String = ""): String = synchronized(dbLock) {
        val db = openOrGetDb()
        db.rawQuery("SELECT value FROM app_settings WHERE key=?", arrayOf(key)).use { cur ->
            if (cur.moveToFirst()) cur.getString(0) ?: default else default
        }
    }

    fun setSetting(key: String, value: String) = synchronized(dbLock) {
        val db = openOrGetDb()
        db.execSQL("INSERT OR REPLACE INTO app_settings(key, value) VALUES (?, ?)", arrayOf<Any>(key, value))
    }

    fun saveSettings(settings: Map<String, String>) = synchronized(dbLock) {
        val db = openOrGetDb()
        db.beginTransactionNonExclusive()
        try {
            for ((k, v) in settings) {
                db.execSQL("INSERT OR REPLACE INTO app_settings(key, value) VALUES (?, ?)", arrayOf<Any>(k, v))
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    // ── Schema Introspection ──────────────────────────────────────────────────

    fun getAllTableNames(): List<String> = synchronized(dbLock) {
        val db = openOrGetDb()
        val list = mutableListOf<String>()
        db.rawQuery(
            """
            SELECT name FROM sqlite_master
            WHERE type='table'
              AND name NOT LIKE 'sqlite_%'
              AND name NOT IN ('import_log', 'app_settings', 'query_log', 'ai_chat_sessions')
            ORDER BY name
            """.trimIndent(),
            null
        ).use { cur ->
            while (cur.moveToNext()) list.add(cur.getString(0))
        }
        list
    }

    fun getTableColumns(table: String, includeInternalCols: Boolean = false): List<ColumnMeta> = synchronized(dbLock) {
        val db = openOrGetDb()
        val qTbl = SchemaUtils.quoteId(table)
        val result = mutableListOf<ColumnMeta>()
        db.rawQuery("PRAGMA table_info($qTbl)", null).use { cur ->
            val nameIdx = cur.getColumnIndex("name")
            val typeIdx = cur.getColumnIndex("type")
            while (cur.moveToNext()) {
                val name = cur.getString(nameIdx) ?: continue
                if (!includeInternalCols && name.startsWith("_")) continue
                val type = (cur.getString(typeIdx) ?: "TEXT").ifBlank { "TEXT" }
                val cat = SchemaUtils.sqlTypeToCategory(type)
                result.add(
                    ColumnMeta(
                        name = name,
                        type = type,
                        category = cat,
                        operators = SchemaUtils.getOperatorsForCategory(cat)
                    )
                )
            }
        }
        result
    }

    fun getTableRowCount(table: String): Long = synchronized(dbLock) {
        val db = openOrGetDb()
        val qTbl = SchemaUtils.quoteId(table)
        return runCatching {
            db.rawQuery("SELECT COUNT(*) FROM $qTbl", null).use { cur ->
                if (cur.moveToFirst()) cur.getLong(0) else 0L
            }
        }.getOrDefault(0L)
    }

    fun getSchema(includeRowCount: Boolean = true): List<TableSchema> = synchronized(dbLock) {
        val db = openOrGetDb()
        val tables = getAllTableNames()
        return tables.map { table ->
            val cols = getTableColumns(table, includeInternalCols = true)
            val samples = mutableListOf<Map<String, String?>>()
            runCatching {
                db.rawQuery("SELECT * FROM ${SchemaUtils.quoteId(table)} LIMIT 3", null).use { cur ->
                    val colNames = cur.columnNames
                    while (cur.moveToNext()) {
                        val map = LinkedHashMap<String, String?>()
                        for (i in colNames.indices) {
                            map[colNames[i]] = readCursorValue(cur, i)
                        }
                        samples.add(map)
                    }
                }
            }
            val rc = if (includeRowCount) getTableRowCount(table) else 0L
            TableSchema(table = table, columns = cols, sampleRows = samples, rowCount = rc)
        }
    }

    fun getColumnStats(tableName: String, colName: String): ColumnStats = synchronized(dbLock) {
        val db = openOrGetDb()
        val qTbl = SchemaUtils.quoteId(tableName)
        val qCol = SchemaUtils.quoteId(colName)
        var total = 0L
        var distinct = 0L
        var nullCount = 0L
        var minVal: String? = null
        var maxVal: String? = null

        val statsSql = """
            SELECT
                COUNT(*) AS count_total,
                COUNT(DISTINCT $qCol) AS count_distinct,
                SUM(CASE WHEN $qCol IS NULL OR $qCol = '' THEN 1 ELSE 0 END) AS count_null,
                MIN($qCol) AS min_val,
                MAX($qCol) AS max_val
            FROM $qTbl
        """.trimIndent()
        db.rawQuery(statsSql, null).use { cur ->
            if (cur.moveToFirst()) {
                total = cur.getLong(0)
                distinct = cur.getLong(1)
                nullCount = cur.getLong(2)
                minVal = readCursorValue(cur, 3)
                maxVal = readCursorValue(cur, 4)
            }
        }

        val samples = mutableListOf<String>()
        db.rawQuery(
            "SELECT DISTINCT $qCol FROM $qTbl WHERE $qCol IS NOT NULL AND $qCol != '' LIMIT 8",
            null
        ).use { cur ->
            while (cur.moveToNext()) {
                readCursorValue(cur, 0)?.let { samples.add(it) }
            }
        }

        ColumnStats(
            tableName = tableName,
            columnName = colName,
            countTotal = total,
            countDistinct = distinct,
            countNull = nullCount,
            minVal = minVal,
            maxVal = maxVal,
            sampleValues = samples
        )
    }

    // ── Backup & Sheet Import ─────────────────────────────────────────────────

    private fun createRollingBackup() {
        runCatching {
            checkpointDb()
            if (!dbFile.exists()) return
            val backupDir = File(context.filesDir, "backups").apply { mkdirs() }
            val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            val target = File(backupDir, "querii_backup_$stamp.db")
            dbFile.copyTo(target, overwrite = true)
            val backups = backupDir.listFiles { f -> f.name.startsWith("querii_backup_") && f.name.endsWith(".db") }
                ?.sortedBy { it.name }
                ?: emptyList()
            if (backups.size > 12) {
                backups.take(backups.size - 12).forEach { it.delete() }
            }
        }
    }

    fun importSheet(
        preview: ImportPreview,
        overwrite: Boolean = false,
        customTableName: String = "",
        rawRows: List<List<String>>? = null
    ): ImportResult = synchronized(dbLock) {
        createRollingBackup()
        val db = openOrGetDb()
        val existing = getAllTableNames().toMutableSet()

        val tname = if (customTableName.isNotBlank()) {
            SchemaUtils.sanitiseTableName(customTableName, existing = null)
        } else {
            SchemaUtils.sanitiseTableName(preview.filename, existing = existing)
        }

        val allRows = rawRows ?: SheetImporter.readAllRows(
            file = File(preview.cachedFilePath),
            originalFilename = preview.filename,
            headerRowIndex = preview.headerRowIndex,
            sheetIndex = preview.selectedSheetIndex,
            ncols = preview.columns.size
        )

        val qTbl = SchemaUtils.quoteId(tname)
        val colNamesSql = preview.columns.joinToString(", ") { SchemaUtils.quoteId(it.sqliteName) }
        val placeholders = List(preview.columns.size) { "?" }.joinToString(", ")
        val insertSql = "INSERT INTO $qTbl (_source, $colNamesSql) VALUES (?, $placeholders)"
        val src = preview.filename.ifBlank { "csv_editor" }

        var inserted = 0
        var skipped = 0

        db.beginTransactionNonExclusive()
        try {
            if (overwrite && tname in existing) {
                db.execSQL("DROP TABLE IF EXISTS $qTbl")
            }

            val colDefs = mutableListOf("_row_id INTEGER PRIMARY KEY AUTOINCREMENT", "_source TEXT")
            preview.columns.forEach { c ->
                colDefs.add("${SchemaUtils.quoteId(c.sqliteName)} ${c.sqlType}")
            }
            db.execSQL("CREATE TABLE IF NOT EXISTS $qTbl (${colDefs.joinToString(", ")})")

            val stmt = db.compileStatement(insertSql)
            try {
                for (row in allRows) {
                    try {
                        stmt.clearBindings()
                        stmt.bindString(1, src)
                        for (i in preview.columns.indices) {
                            val col = preview.columns[i]
                            val valStr = if (i < row.size) row[i].trim() else ""
                            val bindIdx = i + 2
                            if (valStr.isEmpty()) {
                                stmt.bindNull(bindIdx)
                            } else {
                                when (col.sqlType) {
                                    "INTEGER" -> {
                                        val longVal = valStr.toLongOrNull() ?: valStr.toDoubleOrNull()?.toLong()
                                        if (longVal != null) stmt.bindLong(bindIdx, longVal) else stmt.bindString(bindIdx, valStr)
                                    }
                                    "REAL" -> {
                                        val dblVal = valStr.toDoubleOrNull()
                                        if (dblVal != null) stmt.bindDouble(bindIdx, dblVal) else stmt.bindString(bindIdx, valStr)
                                    }
                                    else -> stmt.bindString(bindIdx, valStr)
                                }
                            }
                        }
                        stmt.executeInsert()
                        inserted++
                    } catch (_: Exception) {
                        skipped++
                    }
                }
            } finally {
                stmt.close()
            }

            val nowIso = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US).format(Date())
            db.execSQL(
                """
                INSERT INTO import_log
                (filename, table_name, imported_at, rows_imported, col_count, header_row, overwritten)
                VALUES (?, ?, ?, ?, ?, ?, ?)
                """.trimIndent(),
                arrayOf<Any>(
                    preview.filename,
                    tname,
                    nowIso,
                    inserted,
                    preview.columns.size,
                    preview.headerRowIndex,
                    if (overwrite) 1 else 0
                )
            )

            if (preview.sourceUriString.isNotBlank()) {
                db.execSQL(
                    "INSERT OR REPLACE INTO app_settings(key, value) VALUES ('last_import_filepath', ?)",
                    arrayOf<Any>(preview.sourceUriString)
                )
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }

        ImportResult(
            tableName = tname,
            filename = preview.filename,
            inserted = inserted,
            skipped = skipped,
            colCount = preview.columns.size
        )
    }

    // ── CSV Editor Support ────────────────────────────────────────────────────

    fun getTableAsCsv(tableName: String): Pair<List<String>, List<List<String>>> = synchronized(dbLock) {
        val db = openOrGetDb()
        val cols = getTableColumns(tableName, includeInternalCols = false).map { it.name }
        require(cols.isNotEmpty()) { "No editable columns found in '$tableName'" }
        val colSql = cols.joinToString(", ") { SchemaUtils.quoteId(it) }
        val rows = mutableListOf<List<String>>()
        db.rawQuery("SELECT $colSql FROM ${SchemaUtils.quoteId(tableName)}", null).use { cur ->
            while (cur.moveToNext()) {
                rows.add(List(cols.size) { i -> readCursorValue(cur, i) ?: "" })
            }
        }
        cols to rows
    }

    fun saveCsvTable(tableName: String, columns: List<String>, rows: List<List<String>>, isNew: Boolean): ImportResult {
        val safeName = if (isNew) {
            SchemaUtils.sanitiseTableName(tableName, existing = getAllTableNames().toMutableSet())
        } else {
            SchemaUtils.sanitiseTableName(tableName, existing = null)
        }
        val seen = mutableSetOf<String>()
        val colInfos = columns.mapIndexed { i, raw ->
            val samples = rows.take(200).mapNotNull { r -> r.getOrNull(i)?.takeIf { it.isNotBlank() } }
            val sqlType = SchemaUtils.inferType(samples)
            val sqliteName = SchemaUtils.sanitiseIdentifier(raw.ifBlank { "col_${i + 1}" }, seen)
            ColumnInfo(rawName = raw.ifBlank { "col_${i + 1}" }, sqliteName = sqliteName, sqlType = sqlType, samples = samples.take(5))
        }
        val cleaned = rows.map { r -> List(columns.size) { i -> r.getOrNull(i) ?: "" } }
        val preview = ImportPreview(
            filename = "$safeName.csv",
            sourceUriString = "",
            cachedFilePath = "",
            columns = colInfos,
            rowCount = cleaned.size,
            sampleRows = cleaned.take(5)
        )
        return importSheet(
            preview = preview,
            overwrite = true,
            customTableName = safeName,
            rawRows = cleaned
        )
    }

    // ── Generic Query Executor (Single + Multi-statement Atomic) ──────────────

    private fun queryTotalChanges(db: SQLiteDatabase): Long {
        return db.rawQuery("SELECT total_changes()", null).use { cur ->
            if (cur.moveToFirst()) cur.getLong(0) else 0L
        }
    }

    private fun stripSqlComments(stmt: String): String {
        return stmt
            .replace(Regex("/\\*[\\s\\S]*?\\*/"), "")
            .replace(Regex("--[^\\n]*"), "")
            .trim()
    }

    private fun extractTable(pattern: Regex, cleanSql: String): String? {
        return pattern.find(cleanSql)?.groupValues?.getOrNull(1)?.trim('"', '`', '\'', '[', ']')
    }

    private fun isRowReturningStatement(cleanSql: String): Boolean {
        val upper = cleanSql.uppercase(Locale.ROOT).trimStart()
        if (upper.startsWith("SELECT") || upper.startsWith("WITH") || upper.startsWith("EXPLAIN")) return true
        if (upper.startsWith("PRAGMA") && '=' !in upper) return true
        if (Regex("\\bRETURNING\\b", RegexOption.IGNORE_CASE).containsMatchIn(cleanSql)) return true
        return false
    }

    private fun executeCursorQuery(db: SQLiteDatabase, sql: String, params: Array<String>? = null): Pair<List<String>, List<Map<String, String?>>> {
        db.rawQuery(sql, params).use { cur ->
            val cols = cur.columnNames?.toList() ?: emptyList()
            val rows = ArrayList<Map<String, String?>>()
            while (cur.moveToNext()) {
                val map = LinkedHashMap<String, String?>(cols.size)
                for (i in cols.indices) {
                    map[cols[i]] = readCursorValue(cur, i)
                }
                rows.add(map)
            }
            return cols to rows
        }
    }

    fun executeQueryFull(sql: String, params: Array<String>? = null): QueryExecutionResult = synchronized(dbLock) {
        val startMs = System.currentTimeMillis()
        val stmts = SqlSplitter.splitSqlStatements(sql)
        if (stmts.isEmpty()) {
            return QueryExecutionResult(executedSql = sql)
        }
        val db = openOrGetDb()

        val dropPat = Regex("\\bDROP\\s+TABLE\\s+(?:IF\\s+EXISTS\\s+)?([a-zA-Z0-9_`\"'\\[\\]]+)", RegexOption.IGNORE_CASE)
        val createPat = Regex("\\bCREATE\\s+(?:TABLE|VIEW)\\s+(?:IF\\s+NOT\\s+EXISTS\\s+)?([a-zA-Z0-9_`\"'\\[\\]]+)", RegexOption.IGNORE_CASE)
        val insUpdDelPat = Regex("\\b(?:INSERT\\s+INTO|UPDATE|DELETE\\s+FROM)\\s+([a-zA-Z0-9_`\"'\\[\\]]+)", RegexOption.IGNORE_CASE)

        var cols: List<String> = emptyList()
        var rows: List<Map<String, String?>> = emptyList()
        var targetTable: String? = null
        val createdTables = mutableListOf<String>()
        val droppedTables = mutableListOf<String>()
        val insertedTables = mutableListOf<String>()

        val changesBefore = queryTotalChanges(db)

        if (stmts.size == 1) {
            val stmt = stmts[0]
            val clean = stripSqlComments(stmt)
            if (clean.isNotEmpty()) {
                if (isRowReturningStatement(clean)) {
                    val (c, r) = executeCursorQuery(db, stmt, params)
                    cols = c
                    rows = r
                } else {
                    if (params != null && params.isNotEmpty()) {
                        db.execSQL(stmt, params)
                    } else {
                        db.execSQL(stmt)
                    }
                }

                extractTable(dropPat, clean)?.let { dTbl ->
                    db.execSQL("DELETE FROM import_log WHERE table_name = ?", arrayOf<Any>(dTbl))
                    targetTable = dTbl
                }
                extractTable(createPat, clean)?.let { cTbl ->
                    targetTable = cTbl
                    if (cols.isEmpty()) {
                        runCatching {
                            val (c, r) = executeCursorQuery(db, "SELECT * FROM ${SchemaUtils.quoteId(cTbl)} LIMIT 100")
                            cols = c
                            rows = r
                        }
                    }
                }
                extractTable(insUpdDelPat, clean)?.let { iTbl ->
                    if (targetTable == null) targetTable = iTbl
                }
            }
        } else {
            db.beginTransactionNonExclusive()
            try {
                for (stmt in stmts) {
                    val clean = stripSqlComments(stmt)
                    if (clean.isEmpty()) continue
                    if (isRowReturningStatement(clean)) {
                        val (c, r) = executeCursorQuery(db, stmt, null)
                        cols = c
                        rows = r
                    } else {
                        db.execSQL(stmt)
                    }
                    extractTable(createPat, clean)?.let {
                        createdTables.add(it)
                        targetTable = it
                    }
                    extractTable(dropPat, clean)?.let { droppedTables.add(it) }
                    extractTable(insUpdDelPat, clean)?.let {
                        insertedTables.add(it)
                        if (targetTable == null) targetTable = it
                    }
                }
                for (dTbl in droppedTables) {
                    db.execSQL("DELETE FROM import_log WHERE table_name = ?", arrayOf<Any>(dTbl))
                }
                db.setTransactionSuccessful()
            } finally {
                db.endTransaction()
            }

            if (cols.isEmpty() && (createdTables.isNotEmpty() || insertedTables.isNotEmpty())) {
                val candTbl = if (createdTables.isNotEmpty()) createdTables.last() else insertedTables.last()
                runCatching {
                    val (c, r) = executeCursorQuery(db, "SELECT * FROM ${SchemaUtils.quoteId(candTbl)} LIMIT 200")
                    cols = c
                    rows = r
                    targetTable = candTbl
                }
            }
        }

        val totalAffected = (queryTotalChanges(db) - changesBefore).toInt().coerceAtLeast(0)
        val isMutation = totalAffected > 0 || targetTable != null
        val msg = when {
            targetTable != null && cols.isEmpty() ->
                "Table '$targetTable' modified successfully ($totalAffected rows affected)."
            targetTable != null && cols.isNotEmpty() && isMutation ->
                "Query OK — Loaded ${rows.size} row(s) from '$targetTable'."
            totalAffected > 0 ->
                "Query OK — $totalAffected row(s) affected."
            else -> "Query executed successfully."
        }

        QueryExecutionResult(
            columns = cols,
            rows = rows,
            totalCount = rows.size,
            affectedRows = totalAffected,
            targetTable = targetTable,
            isMutation = isMutation,
            message = msg,
            executedSql = sql,
            durationMs = System.currentTimeMillis() - startMs
        )
    }

    private fun readCursorValue(cur: Cursor, idx: Int): String? {
        return when (cur.getType(idx)) {
            Cursor.FIELD_TYPE_NULL -> null
            Cursor.FIELD_TYPE_BLOB -> "[BLOB ${cur.getBlob(idx)?.size ?: 0} bytes]"
            else -> cur.getString(idx)
        }
    }

    // ── Table & DB Maintenance ────────────────────────────────────────────────

    fun dropTable(tableName: String) = synchronized(dbLock) {
        val db = openOrGetDb()
        db.execSQL("DROP TABLE IF EXISTS ${SchemaUtils.quoteId(tableName)}")
        db.execSQL("DELETE FROM import_log WHERE table_name = ?", arrayOf<Any>(tableName))
    }

    fun dropAllTables(): List<String> = synchronized(dbLock) {
        val db = openOrGetDb()
        val tables = getAllTableNames()
        db.beginTransactionNonExclusive()
        try {
            tables.forEach { t ->
                db.execSQL("DROP TABLE IF EXISTS ${SchemaUtils.quoteId(t)}")
            }
            db.execSQL("DELETE FROM import_log")
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        tables
    }

    fun vacuumDatabase() = synchronized(dbLock) {
        openOrGetDb().execSQL("VACUUM")
    }

    fun deleteDatabase() = synchronized(dbLock) {
        runCatching { database?.close() }
        database = null
        dbFile.delete()
        File(dbFile.absolutePath + "-wal").delete()
        File(dbFile.absolutePath + "-shm").delete()
        initDb()
    }

    // ── Import History & Query Log ────────────────────────────────────────────

    fun getImportHistory(): List<ImportLogEntry> = synchronized(dbLock) {
        val db = openOrGetDb()
        val list = mutableListOf<ImportLogEntry>()
        db.rawQuery(
            "SELECT id, filename, table_name, imported_at, rows_imported, col_count, header_row, overwritten FROM import_log ORDER BY imported_at DESC",
            null
        ).use { cur ->
            while (cur.moveToNext()) {
                list.add(
                    ImportLogEntry(
                        id = cur.getLong(0),
                        filename = cur.getString(1) ?: "",
                        tableName = cur.getString(2) ?: "",
                        importedAt = cur.getString(3) ?: "",
                        rowsImported = cur.getInt(4),
                        colCount = cur.getInt(5),
                        headerRow = cur.getInt(6),
                        overwritten = cur.getInt(7) == 1
                    )
                )
            }
        }
        list
    }

    fun logQuery(sql: String, rowCount: Int, source: String = "manual", builderStateJson: String? = null) = synchronized(dbLock) {
        val stripped = sql.trim()
        if (stripped.length < 4) return
        val db = openOrGetDb()
        db.execSQL(
            "INSERT INTO query_log (sql_text, row_count, source, builder_state) VALUES (?, ?, ?, ?)",
            arrayOf<Any?>(stripped, rowCount, source, builderStateJson)
        )
        db.execSQL(
            "DELETE FROM query_log WHERE id NOT IN (SELECT id FROM query_log ORDER BY id DESC LIMIT 500)"
        )
    }

    fun getQueryLog(): List<QueryLogEntry> = synchronized(dbLock) {
        val db = openOrGetDb()
        val list = mutableListOf<QueryLogEntry>()
        db.rawQuery(
            "SELECT id, sql_text, ran_at, row_count, source, builder_state FROM query_log ORDER BY id DESC LIMIT 500",
            null
        ).use { cur ->
            while (cur.moveToNext()) {
                list.add(
                    QueryLogEntry(
                        id = cur.getLong(0),
                        sqlText = cur.getString(1) ?: "",
                        ranAt = cur.getString(2) ?: "",
                        rowCount = cur.getInt(3),
                        source = cur.getString(4) ?: "manual",
                        builderStateJson = cur.getString(5)
                    )
                )
            }
        }
        list
    }

    fun clearQueryLog() = synchronized(dbLock) {
        openOrGetDb().execSQL("DELETE FROM query_log")
    }

    // ── AI Chat Sessions & Persisted Tabs ─────────────────────────────────────

    fun saveAiSession(sessionId: String, title: String, provider: String, model: String, messages: List<AiChatMessage>) = synchronized(dbLock) {
        val db = openOrGetDb()
        val msgJson = gson.toJson(messages)
        db.execSQL(
            """
            INSERT INTO ai_chat_sessions (id, title, provider, model, messages_json, updated_at)
            VALUES (?, ?, ?, ?, ?, datetime('now', 'localtime'))
            ON CONFLICT(id) DO UPDATE SET
                title = excluded.title,
                provider = excluded.provider,
                model = excluded.model,
                messages_json = excluded.messages_json,
                updated_at = excluded.updated_at
            """.trimIndent(),
            arrayOf<Any>(sessionId, title, provider, model, msgJson)
        )
    }

    fun getAiSessions(limit: Int = 50): List<AiChatSession> = synchronized(dbLock) {
        val db = openOrGetDb()
        val list = mutableListOf<AiChatSession>()
        val listType = object : TypeToken<List<AiChatMessage>>() {}.type
        db.rawQuery(
            "SELECT id, title, provider, model, messages_json, created_at, updated_at FROM ai_chat_sessions ORDER BY updated_at DESC LIMIT ?",
            arrayOf(limit.toString())
        ).use { cur ->
            while (cur.moveToNext()) {
                val rawJson = cur.getString(4) ?: "[]"
                val msgs: List<AiChatMessage> = runCatching { gson.fromJson<List<AiChatMessage>>(rawJson, listType) }
                    .getOrDefault(emptyList())
                list.add(
                    AiChatSession(
                        id = cur.getString(0) ?: "",
                        title = cur.getString(1) ?: "Chat",
                        provider = cur.getString(2) ?: "",
                        model = cur.getString(3) ?: "",
                        messages = msgs,
                        createdAt = cur.getString(5) ?: "",
                        updatedAt = cur.getString(6) ?: ""
                    )
                )
            }
        }
        list
    }

    fun deleteAiSession(sessionId: String) = synchronized(dbLock) {
        openOrGetDb().execSQL("DELETE FROM ai_chat_sessions WHERE id = ?", arrayOf<Any>(sessionId))
    }

    fun savePersistedTabs(json: String) = setSetting("persisted_tabs_session", json)

    fun getPersistedTabs(): String? = getSetting("persisted_tabs_session").takeIf { it.isNotBlank() }

    // ── Custom PDF Styles ─────────────────────────────────────────────────────

    fun getPdfStyles(): List<CustomPdfStyle> {
        val raw = getSetting("pdf_custom_styles", "[]")
        val type = object : TypeToken<List<CustomPdfStyle>>() {}.type
        return runCatching { gson.fromJson<List<CustomPdfStyle>>(raw, type) ?: emptyList() }.getOrDefault(emptyList())
    }

    fun savePdfStyle(name: String, css: String) {
        val clean = name.trim()
        if (clean.isEmpty()) return
        val existing = getPdfStyles().toMutableList()
        val idx = existing.indexOfFirst { it.name == clean }
        if (idx >= 0) existing[idx] = CustomPdfStyle(clean, css) else existing.add(CustomPdfStyle(clean, css))
        setSetting("pdf_custom_styles", gson.toJson(existing))
    }

    fun deletePdfStyle(name: String) {
        val updated = getPdfStyles().filterNot { it.name == name }
        setSetting("pdf_custom_styles", gson.toJson(updated))
    }
}
