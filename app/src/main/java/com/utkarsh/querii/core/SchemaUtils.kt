package com.utkarsh.querii.core

import java.io.File

object SchemaUtils {
    private val DATE_PATTERNS = listOf(
        Regex("^\\d{4}-\\d{2}-\\d{2}$"),
        Regex("^\\d{1,2}[/\\-.]\\d{1,2}[/\\-.]\\d{2,4}$"),
        Regex("^\\d{1,2}[-\\s][A-Za-z]{3,9}[-\\s]\\d{2,4}$")
    )
    private val TIME_PATTERN = Regex("^\\d{1,2}:\\d{2}(:\\d{2})?$")

    fun looksLikeDate(v: String): Boolean {
        val trimmed = v.trim()
        return DATE_PATTERNS.any { it.matches(trimmed) }
    }

    fun looksLikeTime(v: String): Boolean = TIME_PATTERN.matches(v.trim())

    /**
     * Given a list of sample strings from a column, infer best SQLite column type:
     * INTEGER | REAL | DATE | TIME | TEXT
     */
    fun inferType(samples: List<String>): String {
        val nonEmpty = samples.map { it.trim() }.filter { it.isNotEmpty() }
        if (nonEmpty.isEmpty()) return "TEXT"

        if (nonEmpty.all { it.toLongOrNull() != null }) return "INTEGER"
        if (nonEmpty.all { it.toDoubleOrNull() != null && it.toDouble().isFinite() }) return "REAL"
        if (nonEmpty.all { looksLikeDate(it) }) return "DATE"
        if (nonEmpty.all { looksLikeTime(it) }) return "TIME"
        return "TEXT"
    }

    /**
     * Convert an arbitrary header string to a safe SQLite column/table identifier.
     */
    fun sanitiseIdentifier(name: String, existing: MutableSet<String>? = null): String {
        var s = name.trim()
            .replace(Regex("[^A-Za-z0-9_]"), "_")
            .replace(Regex("_+"), "_")
            .trim('_')
        if (s.isEmpty()) s = "col"
        if (s[0].isDigit()) s = "col_$s"
        s = s.lowercase()

        if (existing != null) {
            val base = s
            var counter = 2
            while (s in existing) {
                s = "${base}_$counter"
                counter++
            }
            existing.add(s)
        }
        return s
    }

    fun sanitiseTableName(filename: String, existing: MutableSet<String>? = null): String {
        val baseFile = File(filename).name
        val dot = baseFile.lastIndexOf('.')
        val stem = if (dot > 0) baseFile.substring(0, dot) else baseFile
        var name = sanitiseIdentifier(stem)
        if (name.isEmpty()) name = "sheet"

        if (existing != null) {
            val base = name
            var counter = 2
            while (name in existing) {
                name = "${base}_$counter"
                counter++
            }
            existing.add(name)
        }
        return name
    }

    fun sqlTypeToCategory(sqlType: String): String {
        return when (sqlType.uppercase()) {
            "INTEGER", "REAL", "NUMERIC", "FLOAT", "INT", "DOUBLE" -> "number"
            "DATE" -> "date"
            "TIME" -> "time"
            else -> "text"
        }
    }

    val TEXT_OPS = listOf(
        "contains", "equals", "starts with", "ends with",
        "not contains", "not equals", "is empty", "is not empty"
    )
    val DATE_OPS = listOf(
        "on", "before", "after", "between",
        "on or before", "on or after", "is empty", "is not empty"
    )
    val TIME_OPS = listOf(
        "before", "after", "equals", "is empty", "is not empty"
    )
    val NUMBER_OPS = listOf(
        "equals", "greater than", "less than", "greater or equal",
        "less or equal", "not equals", "between"
    )

    fun getOperatorsForCategory(category: String): List<String> = when (category) {
        "number" -> NUMBER_OPS
        "date" -> DATE_OPS
        "time" -> TIME_OPS
        else -> TEXT_OPS
    }

    fun quoteId(identifier: String): String = "\"${identifier.replace("\"", "\"\"")}\""
}
