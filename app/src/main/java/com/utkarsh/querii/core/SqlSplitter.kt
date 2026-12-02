package com.utkarsh.querii.core

/**
 * Quote-, comment-, and trigger-aware SQL statement splitter.
 * Matches core/db.py split_sql_statements() and supports SQLite CREATE TRIGGER ... BEGIN ... END blocks.
 */
object SqlSplitter {
    fun splitSqlStatements(sql: String): List<String> {
        val statements = mutableListOf<String>()
        val current = StringBuilder()
        var inSingleQuote = false
        var inDoubleQuote = false
        var inBacktick = false
        var inLineComment = false
        var inBlockComment = false
        var sawCreate = false
        var sawTrigger = false
        var inTriggerBlock = false
        var caseDepth = 0
        var i = 0
        val n = sql.length

        while (i < n) {
            val c = sql[i]
            val nextC = if (i + 1 < n) sql[i + 1] else '\u0000'

            if (inLineComment) {
                current.append(c)
                if (c == '\n') inLineComment = false
                i++
                continue
            }

            if (inBlockComment) {
                current.append(c)
                if (c == '*' && nextC == '/') {
                    current.append('/')
                    i += 2
                    inBlockComment = false
                    continue
                }
                i++
                continue
            }

            if (inSingleQuote) {
                current.append(c)
                if (c == '\\' && nextC != '\u0000') {
                    current.append(nextC)
                    i += 2
                    continue
                } else if (c == '\'' && nextC == '\'') {
                    current.append('\'')
                    i += 2
                    continue
                } else if (c == '\'') {
                    inSingleQuote = false
                }
                i++
                continue
            }

            if (inDoubleQuote) {
                current.append(c)
                if (c == '\\' && nextC != '\u0000') {
                    current.append(nextC)
                    i += 2
                    continue
                } else if (c == '"' && nextC == '"') {
                    current.append('"')
                    i += 2
                    continue
                } else if (c == '"') {
                    inDoubleQuote = false
                }
                i++
                continue
            }

            if (inBacktick) {
                current.append(c)
                if (c == '`') inBacktick = false
                i++
                continue
            }

            if (c == '-' && nextC == '-') {
                inLineComment = true
                current.append("--")
                i += 2
                continue
            }

            if (c == '/' && nextC == '*') {
                inBlockComment = true
                current.append("/*")
                i += 2
                continue
            }

            if (c == '\'') {
                inSingleQuote = true
                current.append(c)
                i++
                continue
            }

            if (c == '"') {
                inDoubleQuote = true
                current.append(c)
                i++
                continue
            }

            if (c == '`') {
                inBacktick = true
                current.append(c)
                i++
                continue
            }

            // Track unquoted SQL keywords for CREATE TRIGGER ... BEGIN ... END blocks
            if (c.isLetterOrDigit() || c == '_') {
                val start = i
                while (i < n && (sql[i].isLetterOrDigit() || sql[i] == '_')) {
                    current.append(sql[i])
                    i++
                }
                val word = sql.substring(start, i).uppercase()
                when (word) {
                    "CREATE" -> if (!sawTrigger) sawCreate = true
                    "TRIGGER" -> if (sawCreate) sawTrigger = true
                    "BEGIN" -> if (sawTrigger && !inTriggerBlock) inTriggerBlock = true
                    "CASE" -> if (inTriggerBlock) caseDepth++
                    "END" -> if (inTriggerBlock) {
                        if (caseDepth > 0) caseDepth-- else inTriggerBlock = false
                    }
                }
                continue
            }

            if (c == ';' && !inTriggerBlock) {
                val stmt = current.toString().trim()
                if (stmt.isNotEmpty()) statements.add(stmt)
                current.clear()
                sawCreate = false
                sawTrigger = false
                caseDepth = 0
                i++
                continue
            }

            current.append(c)
            i++
        }

        val lastStmt = current.toString().trim()
        if (lastStmt.isNotEmpty()) statements.add(lastStmt)
        return statements
    }
}
