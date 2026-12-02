package com.utkarsh.querii.core

/**
 * Pure Kotlin Markdown block & inline parser tailored for AI analytics chat responses.
 * Handles headings, bold/italic/strikethrough, snake_case-safe underscores, inline code,
 * GFM tables, lists, blockquotes, links, horizontal rules, and fenced SQL / non-SQL code blocks.
 */
object MarkdownParser {

    enum class TableAlign { LEFT, CENTER, RIGHT }

    data class ListItem(
        val indentLevel: Int,
        val marker: String,
        val text: String
    )

    sealed class MdBlock {
        data class Heading(val level: Int, val text: String) : MdBlock()
        data class Paragraph(val text: String) : MdBlock()
        data class BulletList(val items: List<ListItem>) : MdBlock()
        data class OrderedList(val items: List<ListItem>) : MdBlock()
        data class Blockquote(val text: String) : MdBlock()
        data class CodeBlock(val language: String, val code: String, val isSql: Boolean) : MdBlock()
        data class Table(
            val headers: List<String>,
            val alignments: List<TableAlign>,
            val rows: List<List<String>>
        ) : MdBlock()
        data object HorizontalRule : MdBlock()
    }

    sealed class MdInlineSpan {
        data class Plain(val text: String) : MdInlineSpan()
        data class Bold(val text: String) : MdInlineSpan()
        data class Italic(val text: String) : MdInlineSpan()
        data class BoldItalic(val text: String) : MdInlineSpan()
        data class Strike(val text: String) : MdInlineSpan()
        data class Code(val code: String) : MdInlineSpan()
        data class Link(val label: String, val url: String) : MdInlineSpan()
    }

    private val SQL_LANGS = setOf("sql", "sqlite", "sqlite3", "plsql", "postgres", "postgresql", "mysql")
    private val SQL_HEAD_RX = Regex("^(?:SELECT|WITH|INSERT|UPDATE|DELETE|CREATE|ALTER|DROP|PRAGMA|EXPLAIN)\\b", RegexOption.IGNORE_CASE)

    private val HEADING_RX = Regex("^\\s{0,3}(#{1,6})\\s+(.+?)(?:\\s+#+)?\\s*$")
    private val HR_RX = Regex("^\\s{0,3}([-*_])(?:\\s*\\1){2,}\\s*$")
    private val BULLET_RX = Regex("^(\\s*)[*+-]\\s+(.+)$")
    private val ORDERED_RX = Regex("^(\\s*)(\\d+[.)])\\s+(.+)$")
    private val FENCE_START_RX = Regex("^\\s{0,3}```([A-Za-z0-9_+.-]*)\\s*$")
    private val TABLE_SEP_CELL_RX = Regex("^:?-{2,}:?$")

    /**
     * Strips stray ReAct prompt scaffolding outside code fences while keeping Markdown intact.
     */
    fun cleanAgentScaffolding(raw: String): String {
        val out = StringBuilder()
        var inFence = false
        val lines = raw.replace("\r\n", "\n").split('\n')
        var skipActionInputBraceDepth = 0

        for (line in lines) {
            val trimmed = line.trim()
            if (trimmed.startsWith("```")) {
                inFence = !inFence
                skipActionInputBraceDepth = 0
                out.append(line).append('\n')
                continue
            }
            if (inFence) {
                out.append(line).append('\n')
                continue
            }
            if (skipActionInputBraceDepth > 0) {
                skipActionInputBraceDepth += line.count { it == '{' } - line.count { it == '}' }
                if (skipActionInputBraceDepth < 0) skipActionInputBraceDepth = 0
                continue
            }
            if (Regex("^(?:Thought|Action)\\s*:", RegexOption.IGNORE_CASE).containsMatchIn(trimmed)) {
                continue
            }
            if (Regex("^Action\\s+Input\\s*:\\s*\\{", RegexOption.IGNORE_CASE).containsMatchIn(trimmed)) {
                val bal = line.count { it == '{' } - line.count { it == '}' }
                if (bal > 0) skipActionInputBraceDepth = bal
                continue
            }
            out.append(line).append('\n')
        }
        return out.toString().trim()
    }

    fun isLikelySql(language: String, code: String): Boolean {
        val lang = language.trim().lowercase()
        if (lang in SQL_LANGS) return true
        if (lang.isNotEmpty() && lang !in SQL_LANGS) return false
        val stripped = code
            .replace(Regex("--.*$", RegexOption.MULTILINE), "")
            .replace(Regex("/\\*[\\s\\S]*?\\*/"), "")
            .trim()
        return SQL_HEAD_RX.containsMatchIn(stripped)
    }

    fun parseBlocks(rawMarkdown: String): List<MdBlock> {
        val cleaned = cleanAgentScaffolding(rawMarkdown)
        if (cleaned.isBlank()) return emptyList()

        val lines = cleaned.split('\n')
        val blocks = mutableListOf<MdBlock>()
        var i = 0

        fun isBlockStarter(idx: Int): Boolean {
            if (idx >= lines.size) return true
            val l = lines[idx]
            val t = l.trim()
            if (t.isEmpty()) return true
            if (FENCE_START_RX.matches(l)) return true
            if (HEADING_RX.matches(l)) return true
            if (HR_RX.matches(l)) return true
            if (t.startsWith(">")) return true
            if (BULLET_RX.matches(l)) return true
            if (ORDERED_RX.matches(l)) return true
            if (isTableHeaderAt(lines, idx)) return true
            return false
        }

        while (i < lines.size) {
            val line = lines[i]
            val trimmed = line.trim()

            if (trimmed.isEmpty()) {
                i++
                continue
            }

            // 1. Fenced code block
            val fenceMatch = FENCE_START_RX.matchEntire(line)
            if (fenceMatch != null) {
                val lang = fenceMatch.groupValues[1].trim()
                i++
                val codeLines = mutableListOf<String>()
                while (i < lines.size && !lines[i].trim().startsWith("```")) {
                    codeLines.add(lines[i])
                    i++
                }
                if (i < lines.size && lines[i].trim().startsWith("```")) i++
                val code = codeLines.joinToString("\n").trim('\n', '\r')
                if (code.isNotBlank()) {
                    blocks.add(MdBlock.CodeBlock(lang, code, isLikelySql(lang, code)))
                }
                continue
            }

            // 2. Horizontal rule
            if (HR_RX.matches(line)) {
                blocks.add(MdBlock.HorizontalRule)
                i++
                continue
            }

            // 3. Heading
            val headingMatch = HEADING_RX.matchEntire(line)
            if (headingMatch != null) {
                val level = headingMatch.groupValues[1].length.coerceIn(1, 6)
                val text = headingMatch.groupValues[2].trim()
                blocks.add(MdBlock.Heading(level, text))
                i++
                continue
            }

            // 4. Table
            if (isTableHeaderAt(lines, i)) {
                val headerCells = splitTableRow(lines[i])
                val sepCells = splitTableRow(lines[i + 1])
                val alignments = sepCells.map { cell ->
                    val c = cell.trim()
                    when {
                        c.startsWith(":") && c.endsWith(":") -> TableAlign.CENTER
                        c.endsWith(":") -> TableAlign.RIGHT
                        else -> TableAlign.LEFT
                    }
                }
                i += 2
                val rows = mutableListOf<List<String>>()
                while (i < lines.size) {
                    val rowLine = lines[i].trim()
                    if (rowLine.isEmpty() || !rowLine.contains('|')) break
                    val cells = splitTableRow(rowLine)
                    val normalized = List(headerCells.size) { colIdx ->
                        if (colIdx < cells.size) cells[colIdx] else ""
                    }
                    rows.add(normalized)
                    i++
                }
                blocks.add(MdBlock.Table(headerCells, alignments, rows))
                continue
            }

            // 5. Blockquote
            if (trimmed.startsWith(">")) {
                val quoteLines = mutableListOf<String>()
                while (i < lines.size && lines[i].trim().startsWith(">")) {
                    quoteLines.add(lines[i].trim().removePrefix(">").trimStart())
                    i++
                }
                blocks.add(MdBlock.Blockquote(quoteLines.joinToString("\n")))
                continue
            }

            // 6. Bullet list
            if (BULLET_RX.matches(line)) {
                val items = mutableListOf<ListItem>()
                while (i < lines.size) {
                    val m = BULLET_RX.matchEntire(lines[i]) ?: break
                    val indent = (m.groupValues[1].replace("\t", "  ").length / 2).coerceAtMost(3)
                    items.add(ListItem(indent, "•", m.groupValues[2].trim()))
                    i++
                }
                blocks.add(MdBlock.BulletList(items))
                continue
            }

            // 7. Ordered list
            if (ORDERED_RX.matches(line)) {
                val items = mutableListOf<ListItem>()
                while (i < lines.size) {
                    val m = ORDERED_RX.matchEntire(lines[i]) ?: break
                    val indent = (m.groupValues[1].replace("\t", "  ").length / 2).coerceAtMost(3)
                    val num = m.groupValues[2].trimEnd('.', ')') + "."
                    items.add(ListItem(indent, num, m.groupValues[3].trim()))
                    i++
                }
                blocks.add(MdBlock.OrderedList(items))
                continue
            }

            // 8. Paragraph (join contiguous plain lines until next block or blank)
            val paraLines = mutableListOf<String>()
            while (i < lines.size && !isBlockStarter(i)) {
                paraLines.add(lines[i].trimEnd())
                i++
            }
            if (paraLines.isNotEmpty()) {
                blocks.add(MdBlock.Paragraph(paraLines.joinToString("\n")))
            } else {
                i++
            }
        }

        return blocks
    }

    private fun isTableHeaderAt(lines: List<String>, idx: Int): Boolean {
        if (idx + 1 >= lines.size) return false
        val l1 = lines[idx].trim()
        val l2 = lines[idx + 1].trim()
        if (!l1.contains('|') || !l2.contains('|')) return false
        val hCells = splitTableRow(l1)
        val sCells = splitTableRow(l2)
        if (hCells.isEmpty() || sCells.size < hCells.size) return false
        return sCells.all { TABLE_SEP_CELL_RX.matches(it.trim()) }
    }

    private fun splitTableRow(rawLine: String): List<String> {
        var line = rawLine.trim()
        if (line.startsWith("|")) line = line.substring(1)
        if (line.endsWith("|") && !line.endsWith("\\|")) line = line.dropLast(1)
        val out = mutableListOf<String>()
        val cell = StringBuilder()
        var i = 0
        while (i < line.length) {
            val ch = line[i]
            if (ch == '\\' && i + 1 < line.length && line[i + 1] == '|') {
                cell.append('|')
                i += 2
            } else if (ch == '|') {
                out.add(cell.toString().trim())
                cell.clear()
                i++
            } else {
                cell.append(ch)
                i++
            }
        }
        out.add(cell.toString().trim())
        return out
    }

    /**
     * Tokenizes inline Markdown cleanly without mis-parsing snake_case identifiers like student_id.
     */
    fun parseInline(text: String): List<MdInlineSpan> {
        val spans = mutableListOf<MdInlineSpan>()
        val plain = StringBuilder()
        var i = 0
        val n = text.length

        fun flushPlain() {
            if (plain.isNotEmpty()) {
                spans.add(MdInlineSpan.Plain(plain.toString()))
                plain.clear()
            }
        }

        while (i < n) {
            val c = text[i]

            // Escaped character
            if (c == '\\' && i + 1 < n && text[i + 1] in setOf('*', '_', '`', '~', '[', ']', '\\', '|')) {
                plain.append(text[i + 1])
                i += 2
                continue
            }

            // Inline code (`code` or ``code``)
            if (c == '`') {
                val tickCount = if (i + 1 < n && text[i + 1] == '`') 2 else 1
                val delim = "`".repeat(tickCount)
                val close = text.indexOf(delim, i + tickCount)
                if (close > i + tickCount) {
                    flushPlain()
                    spans.add(MdInlineSpan.Code(text.substring(i + tickCount, close)))
                    i = close + tickCount
                    continue
                }
            }

            // Links [label](url)
            if (c == '[') {
                val closeBracket = text.indexOf(']', i + 1)
                if (closeBracket > i + 1 && closeBracket + 1 < n && text[closeBracket + 1] == '(') {
                    val closeParen = text.indexOf(')', closeBracket + 2)
                    if (closeParen > closeBracket + 2) {
                        val label = text.substring(i + 1, closeBracket)
                        val url = text.substring(closeBracket + 2, closeParen)
                        flushPlain()
                        spans.add(MdInlineSpan.Link(label, url))
                        i = closeParen + 1
                        continue
                    }
                }
            }

            // ***bold italic***
            if (i + 2 < n && text.startsWith("***", i)) {
                val close = text.indexOf("***", i + 3)
                if (close > i + 3) {
                    flushPlain()
                    spans.add(MdInlineSpan.BoldItalic(text.substring(i + 3, close)))
                    i = close + 3
                    continue
                }
            }

            // **bold** or __bold__
            if (i + 1 < n && (text.startsWith("**", i) || text.startsWith("__", i))) {
                val marker = text.substring(i, i + 2)
                val close = text.indexOf(marker, i + 2)
                if (close > i + 2) {
                    flushPlain()
                    spans.add(MdInlineSpan.Bold(text.substring(i + 2, close)))
                    i = close + 2
                    continue
                }
            }

            // ~~strikethrough~~
            if (i + 1 < n && text.startsWith("~~", i)) {
                val close = text.indexOf("~~", i + 2)
                if (close > i + 2) {
                    flushPlain()
                    spans.add(MdInlineSpan.Strike(text.substring(i + 2, close)))
                    i = close + 2
                    continue
                }
            }

            // *italic*
            if (c == '*' && i + 1 < n && text[i + 1] != ' ' && text[i + 1] != '*') {
                val close = text.indexOf('*', i + 1)
                if (close > i + 1 && text[close - 1] != ' ') {
                    flushPlain()
                    spans.add(MdInlineSpan.Italic(text.substring(i + 1, close)))
                    i = close + 1
                    continue
                }
            }

            // _italic_ — only at word boundary so snake_case_col NEVER turns italic!
            if (c == '_' && i + 1 < n && text[i + 1] != ' ' && text[i + 1] != '_') {
                val prevAlnum = i > 0 && text[i - 1].isLetterOrDigit()
                if (!prevAlnum) {
                    val close = text.indexOf('_', i + 1)
                    val nextAlnum = close > 0 && close + 1 < n && text[close + 1].isLetterOrDigit()
                    if (close > i + 1 && !nextAlnum && text[close - 1] != ' ') {
                        flushPlain()
                        spans.add(MdInlineSpan.Italic(text.substring(i + 1, close)))
                        i = close + 1
                        continue
                    }
                }
            }

            plain.append(c)
            i++
        }

        flushPlain()
        return spans
    }

    fun toPlainText(markdown: String): String {
        val blocks = parseBlocks(markdown)
        if (blocks.isEmpty()) return cleanAgentScaffolding(markdown)
        return blocks.joinToString("\n\n") { b ->
            when (b) {
                is MdBlock.Heading -> b.text
                is MdBlock.Paragraph -> inlineToPlain(b.text)
                is MdBlock.BulletList -> b.items.joinToString("\n") { "${"  ".repeat(it.indentLevel)}• ${inlineToPlain(it.text)}" }
                is MdBlock.OrderedList -> b.items.joinToString("\n") { "${"  ".repeat(it.indentLevel)}${it.marker} ${inlineToPlain(it.text)}" }
                is MdBlock.Blockquote -> b.text.lines().joinToString("\n") { "> ${inlineToPlain(it)}" }
                is MdBlock.CodeBlock -> b.code
                is MdBlock.Table -> {
                    val h = b.headers.joinToString("\t") { inlineToPlain(it) }
                    val r = b.rows.joinToString("\n") { row -> row.joinToString("\t") { inlineToPlain(it) } }
                    if (r.isEmpty()) h else "$h\n$r"
                }
                MdBlock.HorizontalRule -> "────────"
            }
        }
    }

    private fun inlineToPlain(text: String): String =
        parseInline(text).joinToString("") { s ->
            when (s) {
                is MdInlineSpan.Plain -> s.text
                is MdInlineSpan.Bold -> s.text
                is MdInlineSpan.Italic -> s.text
                is MdInlineSpan.BoldItalic -> s.text
                is MdInlineSpan.Strike -> s.text
                is MdInlineSpan.Code -> s.code
                is MdInlineSpan.Link -> "${s.label} (${s.url})"
            }
        }
}
