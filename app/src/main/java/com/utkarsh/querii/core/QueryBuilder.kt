package com.utkarsh.querii.core

import com.utkarsh.querii.model.ColumnMeta
import com.utkarsh.querii.model.DestructiveActionInfo
import com.utkarsh.querii.model.FilterNode
import com.utkarsh.querii.model.GroupByPill
import com.utkarsh.querii.model.JoinClause
import com.utkarsh.querii.model.QuerySpec
import com.utkarsh.querii.model.SelectPill
import com.utkarsh.querii.model.SqlTemplate

object QueryBuilder {

    data class BuiltQuery(
        val parameterizedSql: String,
        val params: Array<String>,
        val displaySql: String
    )

    private fun escSqlLiteral(v: String): String = v.replace("'", "''")

    private fun buildClause(
        colExpr: String,
        category: String,
        op: String,
        rawVal: String,
        rawVal2: String,
        rhsType: String = "value"
    ): Triple<String, String, List<String>> {
        val val1 = rawVal.trim()
        val val2 = rawVal2.trim()

        if (val1.isEmpty() && op !in listOf("between", "is empty", "is not empty")) {
            return Triple("", "", emptyList())
        }

        if (rhsType == "column") {
            if (val1.isEmpty()) return Triple("", "", emptyList())
            val rCol = if ('.' in val1) {
                val (tPart, cPart) = val1.split('.', limit = 2)
                "${SchemaUtils.quoteId(tPart)}.${SchemaUtils.quoteId(cPart)}"
            } else {
                SchemaUtils.quoteId(val1)
            }
            val expr = when (op.lowercase()) {
                "equals", "=" -> "$colExpr = $rCol"
                "not equals", "!=", "<>" -> "$colExpr != $rCol"
                "greater than", ">", "after" -> "$colExpr > $rCol"
                "less than", "<", "before" -> "$colExpr < $rCol"
                "greater or equal", ">=", "on or after" -> "$colExpr >= $rCol"
                "less or equal", "<=", "on or before" -> "$colExpr <= $rCol"
                "contains" -> "LOWER($colExpr) LIKE '%' || LOWER($rCol) || '%'"
                "not contains" -> "LOWER($colExpr) NOT LIKE '%' || LOWER($rCol) || '%'"
                "starts with" -> "LOWER($colExpr) LIKE LOWER($rCol) || '%'"
                "ends with" -> "LOWER($colExpr) LIKE '%' || LOWER($rCol)"
                else -> "$colExpr = $rCol"
            }
            return Triple(expr, expr, emptyList())
        }

        if (op == "is empty") {
            val s = "($colExpr IS NULL OR $colExpr = '')"
            return Triple(s, s, emptyList())
        }
        if (op == "is not empty") {
            val s = "($colExpr IS NOT NULL AND $colExpr != '')"
            return Triple(s, s, emptyList())
        }

        when (category) {
            "text" -> {
                val e1 = escSqlLiteral(val1)
                return when (op) {
                    "contains" -> Triple("LOWER($colExpr) LIKE LOWER(?)", "LOWER($colExpr) LIKE LOWER('%$e1%')", listOf("%$val1%"))
                    "not contains" -> Triple("LOWER($colExpr) NOT LIKE LOWER(?)", "LOWER($colExpr) NOT LIKE LOWER('%$e1%')", listOf("%$val1%"))
                    "equals" -> Triple("LOWER($colExpr) = LOWER(?)", "LOWER($colExpr) = LOWER('$e1')", listOf(val1))
                    "starts with" -> Triple("LOWER($colExpr) LIKE LOWER(?)", "LOWER($colExpr) LIKE LOWER('$e1%')", listOf("$val1%"))
                    "ends with" -> Triple("LOWER($colExpr) LIKE LOWER(?)", "LOWER($colExpr) LIKE LOWER('%$e1')", listOf("%$val1"))
                    "not equals" -> Triple("LOWER($colExpr) != LOWER(?)", "LOWER($colExpr) != LOWER('$e1')", listOf(val1))
                    else -> Triple("", "", emptyList())
                }
            }
            "date", "time" -> {
                val e1 = escSqlLiteral(val1)
                val e2 = escSqlLiteral(val2)
                if (op == "between" && val1.isNotEmpty() && val2.isNotEmpty()) {
                    return Triple("$colExpr BETWEEN ? AND ?", "$colExpr BETWEEN '$e1' AND '$e2'", listOf(val1, val2))
                }
                return when (op) {
                    "on", "equals" -> Triple("$colExpr = ?", "$colExpr = '$e1'", listOf(val1))
                    "before" -> Triple("$colExpr < ?", "$colExpr < '$e1'", listOf(val1))
                    "after" -> Triple("$colExpr > ?", "$colExpr > '$e1'", listOf(val1))
                    "on or before" -> Triple("$colExpr <= ?", "$colExpr <= '$e1'", listOf(val1))
                    "on or after" -> Triple("$colExpr >= ?", "$colExpr >= '$e1'", listOf(val1))
                    else -> Triple("", "", emptyList())
                }
            }
            "number" -> {
                if (op == "between") {
                    if (val1.toDoubleOrNull() == null || val2.toDoubleOrNull() == null) return Triple("", "", emptyList())
                    return Triple("$colExpr BETWEEN ? AND ?", "$colExpr BETWEEN $val1 AND $val2", listOf(val1, val2))
                }
                if (val1.toDoubleOrNull() == null) return Triple("", "", emptyList())
                return when (op) {
                    "equals" -> Triple("$colExpr = ?", "$colExpr = $val1", listOf(val1))
                    "greater than" -> Triple("$colExpr > ?", "$colExpr > $val1", listOf(val1))
                    "less than" -> Triple("$colExpr < ?", "$colExpr < $val1", listOf(val1))
                    "greater or equal" -> Triple("$colExpr >= ?", "$colExpr >= $val1", listOf(val1))
                    "less or equal" -> Triple("$colExpr <= ?", "$colExpr <= $val1", listOf(val1))
                    "not equals" -> Triple("$colExpr != ?", "$colExpr != $val1", listOf(val1))
                    else -> Triple("", "", emptyList())
                }
            }
        }
        return Triple("", "", emptyList())
    }

    private fun formatColRef(tablePrefix: String, field: String): String {
        val cleanPrefix = tablePrefix.trimEnd('.')
        return if ('.' in field) {
            val (t, c) = field.split('.', limit = 2)
            "${SchemaUtils.quoteId(t)}.${SchemaUtils.quoteId(c)}"
        } else if (cleanPrefix.isNotEmpty()) {
            "${SchemaUtils.quoteId(cleanPrefix)}.${SchemaUtils.quoteId(field)}"
        } else {
            SchemaUtils.quoteId(field)
        }
    }

    private fun buildItem(item: FilterNode, first: Boolean): Triple<String, String, List<String>> {
        return when (item) {
            is FilterNode.Condition -> {
                if (item.field.isBlank()) return Triple("", "", emptyList())
                val prefix = if (first) "" else "${item.joiner.ifBlank { "AND" }} "
                val col = formatColRef(item.tablePrefix, item.field)
                val (p, d, params) = buildClause(col, item.category, item.operator, item.value, item.value2, item.rhsType)
                if (p.isEmpty()) Triple("", "", emptyList()) else Triple(prefix + p, prefix + d, params)
            }
            is FilterNode.Group -> {
                val (innerP, innerD, params) = buildGroupInner(item.items)
                if (innerP.isEmpty()) return Triple("", "", emptyList())
                val prefix = if (first) "" else "${item.joiner.ifBlank { "OR" }} "
                Triple("$prefix($innerP)", "$prefix($innerD)", params)
            }
        }
    }

    private fun buildGroupInner(items: List<FilterNode>): Triple<String, String, List<String>> {
        val partsP = mutableListOf<String>()
        val partsD = mutableListOf<String>()
        val allParams = mutableListOf<String>()
        for (item in items) {
            val (p, d, params) = buildItem(item, first = partsP.isEmpty())
            if (p.isNotEmpty()) {
                partsP.add(p)
                partsD.add(d)
                allParams.addAll(params)
            }
        }
        return Triple(partsP.joinToString(" "), partsD.joinToString(" "), allParams)
    }

    fun buildWhereTree(groups: List<FilterNode.Group>): Triple<String, Array<String>, String> {
        if (groups.isEmpty()) return Triple("", emptyArray(), "")
        val allP = mutableListOf<String>()
        val allD = mutableListOf<String>()
        val allParams = mutableListOf<String>()

        for (grp in groups) {
            val (innerP, innerD, params) = buildGroupInner(grp.items)
            if (innerP.isEmpty()) continue
            val prefix = if (allP.isEmpty()) "" else "${grp.joiner.ifBlank { "OR" }} "
            val needsWrap = grp.items.size > 1 || grp.items.any { it is FilterNode.Group }
            if (needsWrap) {
                allP.add("$prefix($innerP)")
                allD.add("$prefix($innerD)")
            } else {
                allP.add("$prefix$innerP")
                allD.add("$prefix$innerD")
            }
            allParams.addAll(params)
        }

        if (allP.isEmpty()) return Triple("", emptyArray(), "")
        return Triple("WHERE ${allP.joinToString(" ")}", allParams.toTypedArray(), "WHERE ${allD.joinToString(" ")}")
    }

    fun buildSql(spec: QuerySpec): BuiltQuery {
        val fromClause = buildString {
            append(SchemaUtils.quoteId(spec.table))
            if (spec.joinTables.isNotEmpty() && spec.joinClauses.isNotEmpty()) {
                spec.joinTables.zip(spec.joinClauses).forEach { (jt, jc) ->
                    if (jc.isNotBlank()) {
                        append("\n  LEFT JOIN ${SchemaUtils.quoteId(jt)} ON $jc")
                    }
                }
            }
        }

        val (whereP, params, whereD) = buildWhereTree(spec.filterGroups)

        val selectClause = if (spec.selectExprs.isNotEmpty()) {
            spec.selectExprs.zip(spec.selectLabels).joinToString(",\n    ") { (expr, lbl) ->
                "$expr AS ${SchemaUtils.quoteId(lbl)}"
            }
        } else {
            "*"
        }

        val baseP = "SELECT\n    $selectClause\nFROM $fromClause\n$whereP".trim()
        val baseD = "SELECT\n    $selectClause\nFROM $fromClause\n$whereD".trim()

        val groupSql = if (spec.groupByExprs.isNotEmpty()) "GROUP BY ${spec.groupByExprs.joinToString(", ")}" else ""
        val havingSql = if (spec.having.isNotBlank() && spec.groupByExprs.isNotEmpty()) "HAVING ${spec.having}" else ""
        val orderSql = if (spec.orderBy.isNotBlank() && spec.groupByExprs.isEmpty()) {
            val od = if (spec.orderDir.equals("DESC", ignoreCase = true)) "DESC" else "ASC"
            val colRef = if ('.' in spec.orderBy) {
                val (t, c) = spec.orderBy.split('.', limit = 2)
                "${SchemaUtils.quoteId(t)}.${SchemaUtils.quoteId(c)}"
            } else {
                SchemaUtils.quoteId(spec.orderBy)
            }
            "ORDER BY $colRef $od"
        } else ""
        val limitSql = if (spec.limit > 0) "LIMIT ${spec.limit}" else ""

        val sqlP = listOf(baseP, groupSql, havingSql, orderSql, limitSql).filter { it.isNotEmpty() }.joinToString("\n")
        val sqlD = listOf(baseD, groupSql, havingSql, orderSql, limitSql).filter { it.isNotEmpty() }.joinToString("\n")
        return BuiltQuery(sqlP, params, sqlD)
    }

    fun buildHavingClause(agg: String, op: String, val1: String, val2: String): String {
        val a = agg.trim()
        if (a.isEmpty()) return ""
        val v1 = val1.trim()
        val v2 = val2.trim()
        return when {
            op == "IS NULL" || op == "IS NOT NULL" -> "$a $op"
            (op == "BETWEEN" || op == "NOT BETWEEN") && v1.isNotEmpty() && v2.isNotEmpty() -> "$a $op $v1 AND $v2"
            op == "IN" && v1.isNotEmpty() -> "$a IN ($v1)"
            op == "LIKE" && v1.isNotEmpty() -> {
                val lVal = if (v1.startsWith("'") && v1.endsWith("'")) v1 else "'${escSqlLiteral(v1)}'"
                "$a LIKE $lVal"
            }
            v1.isNotEmpty() -> "$a $op $v1"
            else -> ""
        }
    }

    fun generateSqlPreview(
        table: String,
        filterGroups: List<FilterNode.Group>,
        sortCol: String,
        sortDir: String,
        limit: Int,
        selectPills: List<SelectPill>,
        groupByPills: List<GroupByPill>,
        havingAgg: String,
        havingOp: String,
        havingVal: String,
        havingVal2: String,
        selectedTables: List<String>,
        joinClauses: List<JoinClause>
    ): String {
        if (table.isBlank()) return ""
        val having = buildHavingClause(havingAgg, havingOp, havingVal, havingVal2)
        val spec = QuerySpec(
            table = table,
            filterGroups = filterGroups,
            orderBy = sortCol,
            orderDir = sortDir,
            limit = limit,
            selectExprs = selectPills.map { it.expr },
            selectLabels = selectPills.map { it.label },
            groupByExprs = groupByPills.map { it.expr },
            having = having,
            joinTables = selectedTables.filter { it != table },
            joinClauses = joinClauses.map { it.sqlClause }.filter { it.isNotBlank() }
        )
        return buildSql(spec).displaySql
    }

    /**
     * Zero-mutation background sorting — matches buildSortedQuery() in web/app.js.
     */
    fun buildSortedQuery(baseSql: String, col: String, dir: String): String {
        val clean = baseSql.trim().replace(Regex(";\\s*$"), "")
        val safeDir = if (dir.equals("DESC", ignoreCase = true)) "DESC" else "ASC"
        val escapedCol = SchemaUtils.quoteId(col)

        val orderLimitRegex = Regex("^([\\s\\S]+?)\\s+ORDER\\s+BY\\s+[\\s\\S]+?\\s+(LIMIT\\s+\\d+(?:\\s+OFFSET\\s+\\d+)?)$", RegexOption.IGNORE_CASE)
        orderLimitRegex.matchEntire(clean)?.let {
            return "${it.groupValues[1]} ORDER BY $escapedCol $safeDir ${it.groupValues[2]}"
        }

        val limitRegex = Regex("^([\\s\\S]+?)\\s+(LIMIT\\s+\\d+(?:\\s+OFFSET\\s+\\d+)?)$", RegexOption.IGNORE_CASE)
        limitRegex.matchEntire(clean)?.let {
            return "${it.groupValues[1]} ORDER BY $escapedCol $safeDir ${it.groupValues[2]}"
        }

        val orderOnlyRegex = Regex("^([\\s\\S]+?)\\s+ORDER\\s+BY\\s+[^()]+$", RegexOption.IGNORE_CASE)
        orderOnlyRegex.matchEntire(clean)?.let {
            return "${it.groupValues[1]} ORDER BY $escapedCol $safeDir"
        }

        return "SELECT * FROM (\n  $clean\n) ORDER BY $escapedCol $safeDir"
    }

    /**
     * Plain-English SQL Explainer — matches generateExplanation() in web/app.js.
     */
    data class ExplanationItem(val icon: String, val label: String, val detail: String)

    fun generateExplanation(sql: String): List<ExplanationItem> {
        val s = sql.replace(Regex("\\s+"), " ").trim()
        if (s.isEmpty()) return emptyList()
        val parts = mutableListOf<ExplanationItem>()

        Regex("SELECT\\s+([\\s\\S]+?)\\s+FROM", RegexOption.IGNORE_CASE).find(s)?.let { m ->
            val cols = m.groupValues[1].trim()
            if (cols == "*") {
                parts.add(ExplanationItem("📋", "Selects all columns", "All columns from the table"))
            } else {
                parts.add(ExplanationItem("📋", "Selects", cols))
            }
        }

        Regex("FROM\\s+[\"`']?([\\w.]+)[\"`']?", RegexOption.IGNORE_CASE).find(s)?.let { m ->
            parts.add(ExplanationItem("🗂", "From table", m.groupValues[1]))
        }

        Regex("(?:LEFT\\s+|INNER\\s+|RIGHT\\s+)?JOIN\\s+[\"`']?([\\w.]+)[\"`']?\\s+ON\\s+(.+?)(?=\\s+(?:LEFT|INNER|RIGHT|WHERE|GROUP\\s+BY|HAVING|ORDER\\s+BY|LIMIT|$))", RegexOption.IGNORE_CASE)
            .findAll(s).forEach { m ->
                parts.add(ExplanationItem("🔗", "Joined with", m.value.trim()))
            }

        Regex("WHERE\\s+([\\s\\S]+?)(?=\\s+GROUP\\s+BY|\\s+ORDER\\s+BY|\\s+HAVING|\\s+LIMIT|$)", RegexOption.IGNORE_CASE)
            .find(s)?.let { m ->
                parts.add(ExplanationItem("🔍", "Filters rows where", m.groupValues[1].trim()))
            }

        Regex("GROUP\\s+BY\\s+([\\s\\S]+?)(?=\\s+HAVING|\\s+ORDER\\s+BY|\\s+LIMIT|$)", RegexOption.IGNORE_CASE)
            .find(s)?.let { m ->
                parts.add(ExplanationItem("📦", "Groups results by", m.groupValues[1].trim()))
            }

        Regex("HAVING\\s+([\\s\\S]+?)(?=\\s+ORDER\\s+BY|\\s+LIMIT|$)", RegexOption.IGNORE_CASE)
            .find(s)?.let { m ->
                parts.add(ExplanationItem("🔢", "Having (filters groups)", m.groupValues[1].trim()))
            }

        Regex("ORDER\\s+BY\\s+([\\s\\S]+?)(?=\\s+LIMIT|$)", RegexOption.IGNORE_CASE)
            .find(s)?.let { m ->
                val clause = m.groupValues[1].trim()
                val dir = if (clause.contains("DESC", ignoreCase = true)) "newest/largest first (↓)" else "oldest/smallest first (↑)"
                parts.add(ExplanationItem("↕", "Sorted by", "$clause — $dir"))
            }

        Regex("LIMIT\\s+(\\d+)", RegexOption.IGNORE_CASE).find(s)?.let { m ->
            parts.add(ExplanationItem("🔢", "Shows at most", "${m.groupValues[1]} rows"))
        }

        if (parts.isEmpty()) {
            val upper = s.uppercase()
            when {
                upper.startsWith("INSERT") -> parts.add(ExplanationItem("➕", "Inserts rows", s.take(120)))
                upper.startsWith("UPDATE") -> parts.add(ExplanationItem("✏️", "Updates existing rows", s.take(120)))
                upper.startsWith("DELETE") -> parts.add(ExplanationItem("🗑", "Deletes rows", s.take(120)))
                upper.startsWith("CREATE") -> parts.add(ExplanationItem("🧱", "Creates table/view", s.take(120)))
                upper.startsWith("ALTER") -> parts.add(ExplanationItem("🔧", "Alters table schema", s.take(120)))
                upper.startsWith("DROP") -> parts.add(ExplanationItem("💣", "Drops table/view", s.take(120)))
                upper.startsWith("WITH") -> parts.add(ExplanationItem("🧩", "Common Table Expression (CTE)", s.take(160)))
                upper.startsWith("EXPLAIN") -> parts.add(ExplanationItem("🔎", "Explains SQLite query plan", s.take(120)))
            }
        }
        return parts
    }

    /**
     * Toddler-Proof Safety Inspection for Destructive DML/DDL.
     */
    fun analyzeDestructiveQuery(rawSql: String): DestructiveActionInfo? {
        val sql = rawSql
            .replace(Regex("--.*$", RegexOption.MULTILINE), "")
            .replace(Regex("/\\*[\\s\\S]*?\\*/"), "")
            .trim()
        if (sql.isEmpty()) return null

        Regex("^DROP\\s+TABLE\\s+(?:IF\\s+EXISTS\\s+)?[\"`'\\[]?([a-zA-Z0-9_ ]+)[\"`'\\]]?", RegexOption.IGNORE_CASE)
            .find(sql)?.let { m ->
                val tbl = m.groupValues[1].trim()
                return DestructiveActionInfo(
                    action = "DROP TABLE",
                    table = tbl,
                    badge = "DROP TABLE: Permanent Deletion of Table \"$tbl\"",
                    detail = "You are attempting to delete the entire table \"$tbl\" and all its data and column definitions.\nThis action is permanent and CANNOT be undone!",
                    sql = rawSql
                )
            }

        Regex("^DROP\\s+VIEW\\s+(?:IF\\s+EXISTS\\s+)?[\"`'\\[]?([a-zA-Z0-9_ ]+)[\"`'\\]]?", RegexOption.IGNORE_CASE)
            .find(sql)?.let { m ->
                val vw = m.groupValues[1].trim()
                return DestructiveActionInfo(
                    action = "DROP VIEW",
                    table = vw,
                    badge = "DROP VIEW: Deletion of View \"$vw\"",
                    detail = "You are attempting to permanently drop the view \"$vw\".",
                    sql = rawSql
                )
            }

        Regex("^TRUNCATE(?:\\s+TABLE)?\\s+[\"`'\\[]?([a-zA-Z0-9_ ]+)[\"`'\\]]?", RegexOption.IGNORE_CASE)
            .find(sql)?.let { m ->
                val tbl = m.groupValues[1].trim()
                return DestructiveActionInfo(
                    action = "TRUNCATE",
                    table = tbl,
                    badge = "TRUNCATE: Erasing all rows from \"$tbl\"",
                    detail = "You are attempting to erase every single row inside table \"$tbl\".\nTable structure remains, but all data will be lost!",
                    sql = rawSql
                )
            }

        Regex("^DELETE\\s+FROM\\s+[\"`'\\[]?([a-zA-Z0-9_ ]+)[\"`'\\]]?", RegexOption.IGNORE_CASE)
            .find(sql)?.let { m ->
                if (!Regex("\\bWHERE\\b", RegexOption.IGNORE_CASE).containsMatchIn(sql)) {
                    val tbl = m.groupValues[1].trim()
                    return DestructiveActionInfo(
                        action = "DELETE ALL",
                        table = tbl,
                        badge = "UNCONSTRAINED DELETE: Deleting ALL rows in \"$tbl\"",
                        detail = "Your DELETE query does NOT have a WHERE clause!\nEvery single row in table \"$tbl\" will be deleted immediately.",
                        sql = rawSql
                    )
                }
            }

        Regex("^UPDATE\\s+[\"`'\\[]?([a-zA-Z0-9_ ]+)[\"`'\\]]?\\s+SET\\b", RegexOption.IGNORE_CASE)
            .find(sql)?.let { m ->
                if (!Regex("\\bWHERE\\b", RegexOption.IGNORE_CASE).containsMatchIn(sql)) {
                    val tbl = m.groupValues[1].trim()
                    return DestructiveActionInfo(
                        action = "UPDATE ALL",
                        table = tbl,
                        badge = "UNCONSTRAINED UPDATE: Overwriting ALL rows in \"$tbl\"",
                        detail = "Your UPDATE query does NOT have a WHERE clause!\nEvery row in table \"$tbl\" will be overwritten with the specified values.",
                        sql = rawSql
                    )
                }
            }

        return null
    }

    val SQL_TEMPLATES = listOf(
        SqlTemplate("📋", "Select all rows", "SELECT *\nFROM \"your_table\"\nLIMIT 100"),
        SqlTemplate("🔢", "Count by group", "SELECT \"column_name\", COUNT(*) AS count\nFROM \"your_table\"\nGROUP BY \"column_name\"\nORDER BY count DESC"),
        SqlTemplate("🔍", "Search text column", "SELECT *\nFROM \"your_table\"\nWHERE LOWER(\"column_name\") LIKE LOWER('%search_term%')"),
        SqlTemplate("📅", "Filter by date range", "SELECT *\nFROM \"your_table\"\nWHERE \"date_column\" BETWEEN '2024-01-01' AND '2024-12-31'\nORDER BY \"date_column\""),
        SqlTemplate("🔗", "JOIN two tables", "SELECT t1.*, t2.\"col_from_t2\"\nFROM \"table_one\" t1\nLEFT JOIN \"table_two\" t2\n  ON t1.\"id_column\" = t2.\"id_column\"\nLIMIT 100"),
        SqlTemplate("📊", "SUM & AVG by group", "SELECT\n  \"group_column\",\n  COUNT(*) AS rows,\n  SUM(\"amount_column\") AS total,\n  ROUND(AVG(\"amount_column\"), 2) AS average\nFROM \"your_table\"\nGROUP BY \"group_column\"\nORDER BY total DESC"),
        SqlTemplate("🔂", "Find duplicates", "SELECT \"column_name\", COUNT(*) AS occurrences\nFROM \"your_table\"\nGROUP BY \"column_name\"\nHAVING COUNT(*) > 1\nORDER BY occurrences DESC"),
        SqlTemplate("❓", "Find empty / NULL rows", "SELECT *\nFROM \"your_table\"\nWHERE \"column_name\" IS NULL\n   OR \"column_name\" = ''"),
        SqlTemplate("🏆", "Top N rows", "SELECT *\nFROM \"your_table\"\nORDER BY \"value_column\" DESC\nLIMIT 10"),
        SqlTemplate("🔀", "Complex WHERE with groups", "SELECT *\nFROM \"your_table\"\nWHERE\n  (\"status\" = 'active' AND \"amount\" > 100)\n  OR (\"status\" = 'pending' AND \"date\" > '2024-01-01')\nLIMIT 500")
    )

    fun applyTemplateTableNames(
        sql: String,
        activeTable: String,
        selectedTables: List<String>,
        columns: List<ColumnMeta>
    ): String {
        val tbl1 = if (selectedTables.isNotEmpty()) SchemaUtils.quoteId(selectedTables[0]) else "\"your_table\""
        val tbl2 = if (selectedTables.size > 1) SchemaUtils.quoteId(selectedTables[1]) else "\"table_two\""
        val tbl = if (activeTable.isNotBlank()) SchemaUtils.quoteId(activeTable) else "\"your_table\""

        val firstCol = columns.firstOrNull()?.name ?: "column_name"
        val numCol = columns.firstOrNull { it.category == "number" }?.name ?: "amount_column"
        val dateCol = columns.firstOrNull { it.category == "date" }?.name ?: "date_column"

        return sql
            .replace("\"table_one\"", tbl1)
            .replace("\"table_two\"", tbl2)
            .replace("\"your_table\"", tbl)
            .replace("\"column_name\"", SchemaUtils.quoteId(firstCol))
            .replace("\"amount_column\"", SchemaUtils.quoteId(numCol))
            .replace("\"group_column\"", SchemaUtils.quoteId(firstCol))
            .replace("\"value_column\"", SchemaUtils.quoteId(numCol))
            .replace("\"date_column\"", SchemaUtils.quoteId(dateCol))
    }
}
