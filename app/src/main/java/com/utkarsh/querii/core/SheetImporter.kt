package com.utkarsh.querii.core

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.google.gson.JsonArray
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.utkarsh.querii.model.ColumnInfo
import com.utkarsh.querii.model.ImportPreview
import io.requery.android.database.sqlite.SQLiteDatabase
import jxl.CellType
import jxl.DateCell
import jxl.Workbook
import org.jsoup.Jsoup
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.BufferedInputStream
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.io.InputStreamReader
import java.nio.charset.StandardCharsets
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.zip.ZipFile

/**
 * Multi-format spreadsheet & database importer.
 * Supports: .csv, .tsv, .xlsx, .xlsm, .xls (BIFF8, XML 2003, HTML table, misnamed xlsx, csv),
 * .ods, .json, and .db/.sqlite files.
 */
object SheetImporter {

    data class SheetTableData(
        val sheetNames: List<String>,
        val selectedSheetIndex: Int,
        val headers: List<String>,
        val dataRows: List<List<String>>
    )

    fun cacheUriToInternalFile(context: Context, uri: Uri): Pair<String, File> {
        val displayName = resolveFileName(context, uri)
        val cacheDir = File(context.cacheDir, "import_cache").apply { mkdirs() }
        // Clean old cache files beyond 8 to keep storage tidy
        cacheDir.listFiles()?.sortedByDescending { it.lastModified() }?.drop(8)?.forEach { it.delete() }

        val safeName = displayName.replace(Regex("[^A-Za-z0-9._-]"), "_")
        val target = File(cacheDir, "${System.currentTimeMillis()}_$safeName")
        context.contentResolver.openInputStream(uri)?.use { input ->
            FileOutputStream(target).use { output ->
                input.copyTo(output, bufferSize = 65536)
            }
        } ?: throw IllegalArgumentException("Unable to open selected file")
        return displayName to target
    }

    fun resolveFileName(context: Context, uri: Uri): String {
        if (uri.scheme == "content") {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) {
                        val name = cursor.getString(idx)
                        if (!name.isNullOrBlank()) return name
                    }
                }
            }
        }
        return uri.lastPathSegment?.substringAfterLast('/')?.ifBlank { null } ?: "imported_sheet.csv"
    }

    fun previewFile(
        file: File,
        originalFilename: String,
        sourceUriString: String = "",
        headerRowIndex: Int = 0,
        sheetIndex: Int = 0,
        existingTables: Set<String> = emptySet()
    ): ImportPreview {
        val raw = readSheetData(file, originalFilename, headerRowIndex, sheetIndex)
        val rawHeaders = raw.headers.toMutableList()
        if (rawHeaders.isEmpty()) {
            throw IllegalArgumentException("No columns detected in '$originalFilename'.")
        }
        while (rawHeaders.isNotEmpty() && rawHeaders.last().isBlank()) {
            rawHeaders.removeAt(rawHeaders.lastIndex)
        }
        val ncols = rawHeaders.size
        if (ncols == 0) {
            throw IllegalArgumentException("No non-empty column headers detected.")
        }

        val cleanedRows = ArrayList<List<String>>(raw.dataRows.size)
        for (r in raw.dataRows) {
            val padded = List(ncols) { idx -> if (idx < r.size) r[idx] else "" }
            if (padded.any { it.isNotBlank() }) {
                cleanedRows.add(padded)
            }
        }

        val warnings = mutableListOf<String>()
        if (cleanedRows.isEmpty()) {
            warnings.add("No data rows found after the header row.")
        }

        val sampleSlice = cleanedRows.take(200)
        val seenNames = mutableSetOf<String>()
        val columns = rawHeaders.mapIndexed { i, hdr ->
            val colSamples = sampleSlice.mapNotNull { row -> row[i].takeIf { it.isNotBlank() } }
            val sqlType = SchemaUtils.inferType(colSamples)
            val sqliteName = SchemaUtils.sanitiseIdentifier(hdr.ifBlank { "col_${i + 1}" }, seenNames)
            ColumnInfo(
                rawName = hdr.ifBlank { "col_${i + 1}" },
                sqliteName = sqliteName,
                sqlType = sqlType,
                samples = colSamples.take(5)
            )
        }

        val candidateTable = SchemaUtils.sanitiseTableName(originalFilename)
        return ImportPreview(
            filename = originalFilename,
            sourceUriString = sourceUriString,
            cachedFilePath = file.absolutePath,
            sheetNames = raw.sheetNames,
            selectedSheetIndex = raw.selectedSheetIndex,
            headerRowIndex = headerRowIndex,
            columns = columns,
            rowCount = cleanedRows.size,
            sampleRows = cleanedRows.take(5),
            warnings = warnings,
            alreadyExists = candidateTable in existingTables
        )
    }

    fun readAllRows(
        file: File,
        originalFilename: String,
        headerRowIndex: Int = 0,
        sheetIndex: Int = 0,
        ncols: Int = 0
    ): List<List<String>> {
        val raw = readSheetData(file, originalFilename, headerRowIndex, sheetIndex)
        val targetCols = if (ncols > 0) ncols else raw.headers.size
        val cleaned = ArrayList<List<String>>(raw.dataRows.size)
        for (row in raw.dataRows) {
            val padded = if (targetCols > 0) {
                List(targetCols) { i -> if (i < row.size) row[i] else "" }
            } else row
            if (padded.any { it.isNotBlank() }) {
                cleaned.add(padded)
            }
        }
        return cleaned
    }

    private fun readSheetData(
        file: File,
        originalFilename: String,
        headerRowIndex: Int,
        sheetIndex: Int
    ): SheetTableData {
        if (!file.exists() || !file.canRead()) {
            throw IllegalArgumentException("File cannot be read: $originalFilename")
        }
        val ext = originalFilename.substringAfterLast('.', "").lowercase(Locale.ROOT)
        return when (ext) {
            "csv", "tsv", "txt" -> readCsvFile(file, headerRowIndex)
            "xlsx", "xlsm" -> readXlsxFile(file, headerRowIndex, sheetIndex)
            "ods" -> readOdsFile(file, headerRowIndex, sheetIndex)
            "xls" -> readXlsFile(file, headerRowIndex, sheetIndex)
            "json" -> readJsonFile(file)
            "db", "sqlite", "sqlite3" -> readSqliteFile(file, sheetIndex)
            else -> {
                // Magic sniff fallback
                val magic = ByteArray(4096)
                val readLen = FileInputStream(file).use { it.read(magic) }
                if (readLen >= 4 && magic[0] == 0x50.toByte() && magic[1] == 0x4B.toByte()) {
                    readXlsxFile(file, headerRowIndex, sheetIndex)
                } else {
                    readCsvFile(file, headerRowIndex)
                }
            }
        }
    }

    // ── CSV / TSV ──────────────────────────────────────────────────────────────

    private fun readCsvFile(file: File, headerRowIndex: Int): SheetTableData {
        val bytes = file.readBytes()
        var text = String(bytes, StandardCharsets.UTF_8)
        if (text.startsWith("\uFEFF")) text = text.substring(1)
        return readCsvFromText(text, headerRowIndex)
    }

    fun readCsvFromText(text: String, headerRowIndex: Int = 0): SheetTableData {
        val cleanText = text.removePrefix("\uFEFF")
        val delimiter = sniffDelimiter(cleanText)
        val rows = parseDelimitedRecords(cleanText, delimiter)
        if (rows.size <= headerRowIndex) {
            throw IllegalArgumentException("The CSV file appears empty or header row ${headerRowIndex + 1} is out of range.")
        }
        val headers = rows[headerRowIndex].mapIndexed { i, h -> h.trim().ifEmpty { "col_${i + 1}" } }
        val dataRows = rows.drop(headerRowIndex + 1)
        return SheetTableData(listOf("Sheet1"), 0, headers, dataRows)
    }

    private fun sniffDelimiter(text: String): Char {
        val sampleLines = text.lineSequence().take(10).filter { it.isNotBlank() }.toList()
        if (sampleLines.isEmpty()) return ','
        val candidates = listOf(',', '\t', ';', '|')
        var best = ','
        var bestScore = -1
        for (delim in candidates) {
            val counts = sampleLines.map { line -> countUnquoted(line, delim) }
            val minC = counts.minOrNull() ?: 0
            val sumC = counts.sum()
            val consistentBonus = if (counts.distinct().size == 1 && minC > 0) 100 else 0
            val score = sumC + consistentBonus
            if (minC > 0 && score > bestScore) {
                bestScore = score
                best = delim
            } else if (bestScore <= 0 && sumC > 0 && sumC > bestScore) {
                bestScore = sumC
                best = delim
            }
        }
        return best
    }

    private fun countUnquoted(line: String, delim: Char): Int {
        var inQuotes = false
        var count = 0
        for (ch in line) {
            if (ch == '"') inQuotes = !inQuotes
            else if (ch == delim && !inQuotes) count++
        }
        return count
    }

    fun parseDelimitedRecords(text: String, delim: Char): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        var currentRow = mutableListOf<String>()
        val cell = StringBuilder()
        var inQuotes = false
        var i = 0
        val n = text.length

        while (i < n) {
            val c = text[i]
            if (inQuotes) {
                if (c == '"') {
                    if (i + 1 < n && text[i + 1] == '"') {
                        cell.append('"')
                        i += 2
                        continue
                    } else {
                        inQuotes = false
                    }
                } else {
                    cell.append(c)
                }
            } else {
                when (c) {
                    '"' -> inQuotes = true
                    delim -> {
                        currentRow.add(cell.toString().trim())
                        cell.clear()
                    }
                    '\r' -> {
                        if (i + 1 < n && text[i + 1] == '\n') i++
                        currentRow.add(cell.toString().trim())
                        cell.clear()
                        rows.add(currentRow)
                        currentRow = mutableListOf()
                    }
                    '\n' -> {
                        currentRow.add(cell.toString().trim())
                        cell.clear()
                        rows.add(currentRow)
                        currentRow = mutableListOf()
                    }
                    else -> cell.append(c)
                }
            }
            i++
        }
        if (cell.isNotEmpty() || currentRow.isNotEmpty()) {
            currentRow.add(cell.toString().trim())
            rows.add(currentRow)
        }
        return rows
    }

    // ── XLSX / XLSM (Streaming Zip + XmlPullParser) ────────────────────────────

    private fun readXlsxFile(file: File, headerRowIndex: Int, sheetIndex: Int): SheetTableData {
        ZipFile(file).use { zip ->
            val sharedStrings = parseXlsxSharedStrings(zip)
            val dateStyleIds = parseXlsxDateStyleIndices(zip)
            val sheets = parseXlsxSheetCatalog(zip)
            if (sheets.isEmpty()) throw IllegalArgumentException("No worksheets found in Excel file.")

            val safeIdx = sheetIndex.coerceIn(0, sheets.lastIndex)
            val targetPath = sheets[safeIdx].second
            val entry = zip.getEntry(targetPath)
                ?: zip.getEntry(targetPath.trimStart('/'))
                ?: throw IllegalArgumentException("Worksheet '$targetPath' not found inside archive.")

            val allRows = zip.getInputStream(entry).use { parseXlsxSheetRows(it, sharedStrings, dateStyleIds) }
            if (allRows.size <= headerRowIndex) {
                throw IllegalArgumentException("Worksheet '${sheets[safeIdx].first}' appears empty or header row ${headerRowIndex + 1} is out of range.")
            }

            val headers = allRows[headerRowIndex].mapIndexed { i, h ->
                val clean = h.trim()
                if (clean.isEmpty() || clean.equals("none", true) || clean.equals("nan", true)) "col_${i + 1}" else clean
            }
            return SheetTableData(
                sheetNames = sheets.map { it.first },
                selectedSheetIndex = safeIdx,
                headers = headers,
                dataRows = allRows.drop(headerRowIndex + 1)
            )
        }
    }

    private fun newXmlParser(stream: InputStream): XmlPullParser {
        val factory = XmlPullParserFactory.newInstance()
        factory.isNamespaceAware = false
        return factory.newPullParser().apply {
            setInput(InputStreamReader(BufferedInputStream(stream), StandardCharsets.UTF_8))
        }
    }

    private fun parseXlsxSharedStrings(zip: ZipFile): List<String> {
        val entry = zip.getEntry("xl/sharedStrings.xml") ?: return emptyList()
        val result = ArrayList<String>()
        zip.getInputStream(entry).use { stream ->
            val parser = newXmlParser(stream)
            var insideSi = false
            var insideT = false
            val sb = StringBuilder()
            var event = parser.eventType
            while (event != XmlPullParser.END_DOCUMENT) {
                when (event) {
                    XmlPullParser.START_TAG -> {
                        val name = parser.name.substringAfterLast(':')
                        if (name == "si") {
                            insideSi = true
                            sb.clear()
                        } else if (insideSi && name == "t") {
                            insideT = true
                        }
                    }
                    XmlPullParser.TEXT -> {
                        if (insideSi && insideT) sb.append(parser.text)
                    }
                    XmlPullParser.END_TAG -> {
                        val name = parser.name.substringAfterLast(':')
                        if (name == "t") insideT = false
                        else if (name == "si") {
                            result.add(sb.toString())
                            insideSi = false
                        }
                    }
                }
                event = parser.next()
            }
        }
        return result
    }

    private fun parseXlsxDateStyleIndices(zip: ZipFile): Set<Int> {
        val entry = zip.getEntry("xl/styles.xml") ?: return emptySet()
        val builtInDateFmtIds = setOf(14, 15, 16, 17, 22, 27, 28, 29, 30, 31, 36, 45, 46, 47, 50, 51, 52, 53, 54, 55, 56, 57, 58)
        val customDateFmtIds = mutableSetOf<Int>()
        val dateStyleIndices = mutableSetOf<Int>()

        zip.getInputStream(entry).use { stream ->
            val parser = newXmlParser(stream)
            var inCellXfs = false
            var xfIndex = 0
            var event = parser.eventType
            while (event != XmlPullParser.END_DOCUMENT) {
                when (event) {
                    XmlPullParser.START_TAG -> {
                        val name = parser.name.substringAfterLast(':')
                        when (name) {
                            "numFmt" -> {
                                val fmtId = parser.getAttributeValue(null, "numFmtId")?.toIntOrNull()
                                val code = parser.getAttributeValue(null, "formatCode")?.lowercase() ?: ""
                                if (fmtId != null && (code.contains("yy") || code.contains("dd") || code.contains("mm"))) {
                                    customDateFmtIds.add(fmtId)
                                }
                            }
                            "cellXfs" -> {
                                inCellXfs = true
                                xfIndex = 0
                            }
                            "xf" -> if (inCellXfs) {
                                val numFmtId = parser.getAttributeValue(null, "numFmtId")?.toIntOrNull() ?: 0
                                if (numFmtId in builtInDateFmtIds || numFmtId in customDateFmtIds) {
                                    dateStyleIndices.add(xfIndex)
                                }
                                xfIndex++
                            }
                        }
                    }
                    XmlPullParser.END_TAG -> {
                        if (parser.name.substringAfterLast(':') == "cellXfs") inCellXfs = false
                    }
                }
                event = parser.next()
            }
        }
        return dateStyleIndices
    }

    private fun parseXlsxSheetCatalog(zip: ZipFile): List<Pair<String, String>> {
        val rels = mutableMapOf<String, String>()
        zip.getEntry("xl/_rels/workbook.xml.rels")?.let { relEntry ->
            zip.getInputStream(relEntry).use { stream ->
                val parser = newXmlParser(stream)
                var event = parser.eventType
                while (event != XmlPullParser.END_DOCUMENT) {
                    if (event == XmlPullParser.START_TAG && parser.name.substringAfterLast(':') == "Relationship") {
                        val id = parser.getAttributeValue(null, "Id")
                        val target = parser.getAttributeValue(null, "Target")
                        if (id != null && target != null) {
                            val normalized = if (target.startsWith("/")) target.trimStart('/')
                            else if (target.startsWith("xl/")) target
                            else "xl/$target"
                            rels[id] = normalized
                        }
                    }
                    event = parser.next()
                }
            }
        }

        val sheets = mutableListOf<Pair<String, String>>()
        zip.getEntry("xl/workbook.xml")?.let { wbEntry ->
            zip.getInputStream(wbEntry).use { stream ->
                val parser = newXmlParser(stream)
                var event = parser.eventType
                while (event != XmlPullParser.END_DOCUMENT) {
                    if (event == XmlPullParser.START_TAG && parser.name.substringAfterLast(':') == "sheet") {
                        val name = parser.getAttributeValue(null, "name") ?: "Sheet${sheets.size + 1}"
                        val rId = parser.getAttributeValue(null, "r:id")
                            ?: (0 until parser.attributeCount).firstOrNull {
                                parser.getAttributeName(it).endsWith(":id") || parser.getAttributeName(it) == "id"
                            }?.let { parser.getAttributeValue(it) }
                        val sheetId = parser.getAttributeValue(null, "sheetId")
                        val path = rId?.let { rels[it] } ?: "xl/worksheets/sheet${sheetId ?: (sheets.size + 1)}.xml"
                        sheets.add(name to path)
                    }
                    event = parser.next()
                }
            }
        }

        if (sheets.isEmpty()) {
            // Fallback scan entries
            zip.entries().toList()
                .filter { it.name.startsWith("xl/worksheets/sheet") && it.name.endsWith(".xml") }
                .sortedBy { it.name }
                .forEachIndexed { idx, e -> sheets.add("Sheet${idx + 1}" to e.name) }
        }
        return sheets
    }

    private fun parseXlsxSheetRows(
        stream: InputStream,
        sharedStrings: List<String>,
        dateStyleIds: Set<Int>
    ): List<List<String>> {
        val rows = ArrayList<List<String>>()
        val parser = newXmlParser(stream)

        var currentRow: MutableList<String>? = null
        var cellType = ""
        var cellStyleIdx = -1
        var cellColIdx = -1
        var inVal = false
        var inInlineT = false
        val valBuilder = StringBuilder()

        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> {
                    when (parser.name.substringAfterLast(':')) {
                        "row" -> currentRow = mutableListOf()
                        "c" -> {
                            cellType = parser.getAttributeValue(null, "t") ?: ""
                            cellStyleIdx = parser.getAttributeValue(null, "s")?.toIntOrNull() ?: -1
                            val ref = parser.getAttributeValue(null, "r")
                            cellColIdx = if (ref != null) colRefToIndex(ref) else (currentRow?.size ?: 0)
                            valBuilder.clear()
                        }
                        "v" -> inVal = true
                        "t" -> if (cellType == "inlineStr") inInlineT = true
                    }
                }
                XmlPullParser.TEXT -> {
                    if (inVal || inInlineT) valBuilder.append(parser.text)
                }
                XmlPullParser.END_TAG -> {
                    when (parser.name.substringAfterLast(':')) {
                        "v" -> inVal = false
                        "t" -> inInlineT = false
                        "c" -> {
                            val row = currentRow
                            if (row != null) {
                                while (row.size < cellColIdx) row.add("")
                                val raw = valBuilder.toString()
                                val formatted = formatXlsxCell(raw, cellType, cellStyleIdx, sharedStrings, dateStyleIds)
                                if (cellColIdx == row.size) row.add(formatted)
                                else if (cellColIdx in row.indices) row[cellColIdx] = formatted
                            }
                        }
                        "row" -> {
                            currentRow?.let { r ->
                                while (r.isNotEmpty() && r.last().isBlank()) r.removeAt(r.lastIndex)
                                if (r.any { it.isNotBlank() }) rows.add(r)
                            }
                            currentRow = null
                        }
                    }
                }
            }
            event = parser.next()
        }
        return rows
    }

    private fun colRefToIndex(cellRef: String): Int {
        var idx = 0
        for (ch in cellRef) {
            if (ch in 'A'..'Z') idx = idx * 26 + (ch - 'A' + 1)
            else if (ch in 'a'..'z') idx = idx * 26 + (ch - 'a' + 1)
            else break
        }
        return (idx - 1).coerceAtLeast(0)
    }

    private fun formatXlsxCell(
        raw: String,
        type: String,
        styleIdx: Int,
        sharedStrings: List<String>,
        dateStyleIds: Set<Int>
    ): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return ""
        return when (type) {
            "s" -> {
                val ssIdx = trimmed.toIntOrNull()
                if (ssIdx != null && ssIdx in sharedStrings.indices) sharedStrings[ssIdx].trim() else trimmed
            }
            "b" -> if (trimmed == "1") "true" else "false"
            "str", "inlineStr", "e" -> trimmed
            else -> {
                val num = trimmed.toDoubleOrNull()
                if (num != null) {
                    if (styleIdx in dateStyleIds && num > 1.0 && num < 2958466.0) {
                        excelSerialToIsoDate(num)
                    } else if (num % 1.0 == 0.0 && num >= Long.MIN_VALUE.toDouble() && num <= Long.MAX_VALUE.toDouble()) {
                        num.toLong().toString()
                    } else {
                        trimmed
                    }
                } else trimmed
            }
        }
    }

    private fun excelSerialToIsoDate(serial: Double): String {
        // Excel epoch 1899-12-30 UTC
        val wholeDays = serial.toLong()
        val adjustedDays = if (wholeDays > 60) wholeDays else wholeDays + 1
        val millis = (adjustedDays - 25569L) * 86400_000L
        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        return sdf.format(Date(millis))
    }

    // ── ODS (OpenDocument Spreadsheet) ─────────────────────────────────────────

    private fun readOdsFile(file: File, headerRowIndex: Int, sheetIndex: Int): SheetTableData {
        ZipFile(file).use { zip ->
            val content = zip.getEntry("content.xml")
                ?: throw IllegalArgumentException("Invalid ODS file: missing content.xml.")

            val sheets = mutableListOf<Pair<String, List<List<String>>>>()
            zip.getInputStream(content).use { stream ->
                val parser = newXmlParser(stream)
                var currentSheetName = ""
                var currentRows = mutableListOf<List<String>>()
                var currentRow: MutableList<String>? = null
                var currentCellText = StringBuilder()
                var cellRepeat = 1
                var rowRepeat = 1
                var inCell = false
                var inTextP = false

                var event = parser.eventType
                while (event != XmlPullParser.END_DOCUMENT) {
                    when (event) {
                        XmlPullParser.START_TAG -> {
                            val name = parser.name.substringAfterLast(':')
                            when (name) {
                                "table" -> {
                                    currentSheetName = parser.getAttributeValue(null, "table:name")
                                        ?: parser.getAttributeValue(null, "name")
                                        ?: "Sheet${sheets.size + 1}"
                                    currentRows = mutableListOf()
                                }
                                "table-row" -> {
                                    currentRow = mutableListOf()
                                    rowRepeat = (parser.getAttributeValue(null, "table:number-rows-repeated")
                                        ?: parser.getAttributeValue(null, "number-rows-repeated"))?.toIntOrNull()?.coerceAtMost(500) ?: 1
                                }
                                "table-cell" -> {
                                    inCell = true
                                    currentCellText.clear()
                                    cellRepeat = (parser.getAttributeValue(null, "table:number-columns-repeated")
                                        ?: parser.getAttributeValue(null, "number-columns-repeated"))?.toIntOrNull()?.coerceAtMost(500) ?: 1
                                }
                                "p" -> if (inCell) {
                                    if (currentCellText.isNotEmpty()) currentCellText.append(' ')
                                    inTextP = true
                                }
                            }
                        }
                        XmlPullParser.TEXT -> {
                            if (inCell && inTextP) currentCellText.append(parser.text)
                        }
                        XmlPullParser.END_TAG -> {
                            val name = parser.name.substringAfterLast(':')
                            when (name) {
                                "p" -> inTextP = false
                                "table-cell" -> {
                                    inCell = false
                                    val v = currentCellText.toString().trim()
                                    currentRow?.let { row ->
                                        // Avoid repeating trailing empty cells unnecessarily
                                        if (v.isNotEmpty() || cellRepeat <= 32) {
                                            repeat(cellRepeat) { row.add(v) }
                                        }
                                    }
                                }
                                "table-row" -> {
                                    currentRow?.let { row ->
                                        while (row.isNotEmpty() && row.last().isBlank()) row.removeAt(row.lastIndex)
                                        if (row.any { it.isNotBlank() }) {
                                            repeat(rowRepeat.coerceAtMost(20)) { currentRows.add(row.toList()) }
                                        }
                                    }
                                    currentRow = null
                                }
                                "table" -> {
                                    if (currentRows.isNotEmpty()) {
                                        sheets.add(currentSheetName to currentRows)
                                    }
                                }
                            }
                        }
                    }
                    event = parser.next()
                }
            }

            if (sheets.isEmpty()) throw IllegalArgumentException("No sheets found in ODS file.")
            val safeIdx = sheetIndex.coerceIn(0, sheets.lastIndex)
            val allRows = sheets[safeIdx].second
            if (allRows.size <= headerRowIndex) {
                throw IllegalArgumentException("ODS sheet appears empty or header row ${headerRowIndex + 1} is out of range.")
            }
            val headers = allRows[headerRowIndex].mapIndexed { i, h -> h.trim().ifEmpty { "col_${i + 1}" } }
            return SheetTableData(
                sheetNames = sheets.map { it.first },
                selectedSheetIndex = safeIdx,
                headers = headers,
                dataRows = allRows.drop(headerRowIndex + 1)
            )
        }
    }

    // ── XLS (Magic sniff: XLSX, XML 2003, HTML table, BIFF5/8 via JXL, CSV) ─────

    private fun readXlsFile(file: File, headerRowIndex: Int, sheetIndex: Int): SheetTableData {
        val magicBytes = ByteArray(4096)
        val n = FileInputStream(file).use { it.read(magicBytes) }
        val head = magicBytes.copyOf(n.coerceAtLeast(0))

        // 1. Misnamed XLSX (PK\x03\x04)
        if (head.size >= 4 && head[0] == 0x50.toByte() && head[1] == 0x4B.toByte()) {
            return readXlsxFile(file, headerRowIndex, sheetIndex)
        }

        val headStr = String(head, StandardCharsets.UTF_8)
        val lowerHead = headStr.lowercase(Locale.ROOT)

        // 2. XML Spreadsheet 2003
        if ("<?xml" in lowerHead || "<workbook" in lowerHead || "urn:schemas-microsoft-com:office:spreadsheet" in lowerHead) {
            runCatching { return readXmlSpreadsheet2003(file, headerRowIndex, sheetIndex) }
        }

        // 3. HTML table misnamed as .xls (common in ERP/school portals)
        if ("<html" in lowerHead || "<!doctype" in lowerHead || "<table" in lowerHead) {
            runCatching { return readHtmlTableAsXls(file, headerRowIndex) }
        }

        // 4. Standard Binary BIFF5/BIFF8 .xls via JXL
        try {
            val wb = Workbook.getWorkbook(file)
            try {
                val sheetNames = wb.sheetNames.toList()
                if (sheetNames.isEmpty()) throw IllegalArgumentException("Workbook contains no sheets.")
                val safeIdx = sheetIndex.coerceIn(0, sheetNames.lastIndex)
                val sheet = wb.getSheet(safeIdx)
                if (sheet.rows <= headerRowIndex) {
                    throw IllegalArgumentException("Sheet '${sheetNames[safeIdx]}' is empty or header row is out of range.")
                }

                val ncols = sheet.columns
                val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }
                fun readCell(r: Int, c: Int): String {
                    val cell = sheet.getCell(c, r)
                    return when (cell.type) {
                        CellType.EMPTY -> ""
                        CellType.DATE -> (cell as? DateCell)?.date?.let { sdf.format(it) } ?: cell.contents.trim()
                        else -> {
                            val s = cell.contents.trim()
                            // Clean trailing .0 on integer floats when JXL formats numbers
                            if (s.endsWith(".0") && s.dropLast(2).toLongOrNull() != null) s.dropLast(2) else s
                        }
                    }
                }

                val headers = (0 until ncols).map { c -> readCell(headerRowIndex, c).ifEmpty { "col_${c + 1}" } }
                val rows = (headerRowIndex + 1 until sheet.rows).map { r ->
                    (0 until ncols).map { c -> readCell(r, c) }
                }
                return SheetTableData(sheetNames, safeIdx, headers, rows)
            } finally {
                wb.close()
            }
        } catch (e: Exception) {
            // 5. Fallback: HTML table without early <html header, or plain CSV
            runCatching { return readHtmlTableAsXls(file, headerRowIndex) }
            runCatching { return readCsvFile(file, headerRowIndex) }
            throw IllegalArgumentException("Data in '${file.name}' is not compatible (${e.message ?: "unreadable .xls format"}).")
        }
    }

    private fun readXmlSpreadsheet2003(file: File, headerRowIndex: Int, sheetIndex: Int): SheetTableData {
        val sheets = mutableListOf<Pair<String, List<List<String>>>>()
        FileInputStream(file).use { stream ->
            val parser = newXmlParser(stream)
            var currentSheetName = "Sheet1"
            var tableRows = mutableListOf<List<String>>()
            var rowData: MutableList<String>? = null
            var curCol = 0
            var inData = false
            val dataText = StringBuilder()

            var event = parser.eventType
            while (event != XmlPullParser.END_DOCUMENT) {
                when (event) {
                    XmlPullParser.START_TAG -> {
                        when (parser.name.substringAfterLast(':')) {
                            "Worksheet" -> {
                                currentSheetName = parser.getAttributeValue(null, "ss:Name")
                                    ?: parser.getAttributeValue(null, "Name")
                                    ?: "Sheet${sheets.size + 1}"
                                tableRows = mutableListOf()
                            }
                            "Row" -> {
                                rowData = mutableListOf()
                                curCol = 0
                            }
                            "Cell" -> {
                                val idxAttr = parser.getAttributeValue(null, "ss:Index")
                                    ?: parser.getAttributeValue(null, "Index")
                                val targetCol = idxAttr?.toIntOrNull()?.minus(1)
                                if (targetCol != null) {
                                    while (curCol < targetCol) {
                                        rowData?.add("")
                                        curCol++
                                    }
                                }
                            }
                            "Data" -> {
                                inData = true
                                dataText.clear()
                            }
                        }
                    }
                    XmlPullParser.TEXT -> if (inData) dataText.append(parser.text)
                    XmlPullParser.END_TAG -> {
                        when (parser.name.substringAfterLast(':')) {
                            "Data" -> inData = false
                            "Cell" -> {
                                rowData?.add(dataText.toString().trim())
                                curCol++
                                dataText.clear()
                            }
                            "Row" -> {
                                rowData?.let { r -> if (r.any { it.isNotBlank() }) tableRows.add(r) }
                                rowData = null
                            }
                            "Worksheet" -> {
                                if (tableRows.isNotEmpty()) sheets.add(currentSheetName to tableRows)
                            }
                        }
                    }
                }
                event = parser.next()
            }
        }
        if (sheets.isEmpty()) throw IllegalArgumentException("No worksheet table found in XML Spreadsheet.")
        val safeIdx = sheetIndex.coerceIn(0, sheets.lastIndex)
        val allRows = sheets[safeIdx].second
        if (allRows.size <= headerRowIndex) throw IllegalArgumentException("XML Spreadsheet header row out of range.")
        val headers = allRows[headerRowIndex].mapIndexed { i, h -> h.ifBlank { "col_${i + 1}" } }
        return SheetTableData(sheets.map { it.first }, safeIdx, headers, allRows.drop(headerRowIndex + 1))
    }

    private fun readHtmlTableAsXls(file: File, headerRowIndex: Int): SheetTableData {
        val doc = Jsoup.parse(file, "UTF-8")
        val allRows = mutableListOf<List<String>>()
        for (tr in doc.select("tr")) {
            val cells = tr.select("th, td").map { it.text().trim() }
            if (cells.any { it.isNotEmpty() }) allRows.add(cells)
        }
        if (allRows.size <= headerRowIndex) {
            throw IllegalArgumentException("No HTML table rows found in file.")
        }
        val headers = allRows[headerRowIndex].mapIndexed { i, h -> h.ifBlank { "col_${i + 1}" } }
        return SheetTableData(listOf("HTML Table"), 0, headers, allRows.drop(headerRowIndex + 1))
    }

    // ── JSON ──────────────────────────────────────────────────────────────────

    private fun readJsonFile(file: File): SheetTableData {
        val rawText = file.readText(StandardCharsets.UTF_8).trim()
        val parsed = JsonParser.parseString(rawText)

        fun elemToStr(el: JsonElement?): String {
            if (el == null || el.isJsonNull) return ""
            return if (el.isJsonPrimitive) el.asJsonPrimitive.asString else el.toString()
        }

        if (parsed.isJsonArray) {
            val arr = parsed.asJsonArray
            if (arr.size() == 0) throw IllegalArgumentException("JSON array is empty.")
            if (arr[0].isJsonObject) {
                val keySet = LinkedHashSet<String>()
                for (el in arr) {
                    if (el.isJsonObject) keySet.addAll(el.asJsonObject.keySet())
                }
                val headers = keySet.toList()
                val rows = arr.mapNotNull { el ->
                    if (!el.isJsonObject) null
                    else {
                        val obj = el.asJsonObject
                        headers.map { k -> elemToStr(obj.get(k)) }
                    }
                }
                return SheetTableData(listOf("JSON"), 0, headers, rows)
            } else if (arr[0].isJsonArray) {
                val matrix = arr.map { r -> r.asJsonArray.map { elemToStr(it) } }
                val headers = matrix.first().mapIndexed { i, h -> h.ifBlank { "col_${i + 1}" } }
                return SheetTableData(listOf("JSON"), 0, headers, matrix.drop(1))
            }
        } else if (parsed.isJsonObject) {
            val obj = parsed.asJsonObject
            if (obj.has("columns") && obj.has("rows")) {
                val cols = obj.getAsJsonArray("columns").map { elemToStr(it) }
                val rows = obj.getAsJsonArray("rows").map { r ->
                    if (r.isJsonArray) r.asJsonArray.map { elemToStr(it) }
                    else if (r.isJsonObject) cols.map { c -> elemToStr(r.asJsonObject.get(c)) }
                    else emptyList()
                }
                return SheetTableData(listOf("JSON"), 0, cols, rows)
            }
            // Check if object wraps a single array property e.g. {"records": [...]}
            for (k in obj.keySet()) {
                val child = obj.get(k)
                if (child.isJsonArray && child.asJsonArray.size() > 0 && child.asJsonArray[0].isJsonObject) {
                    val keySet = LinkedHashSet<String>()
                    child.asJsonArray.forEach { if (it.isJsonObject) keySet.addAll(it.asJsonObject.keySet()) }
                    val headers = keySet.toList()
                    val rows = child.asJsonArray.map { el -> headers.map { c -> elemToStr(el.asJsonObject.get(c)) } }
                    return SheetTableData(listOf(k), 0, headers, rows)
                }
            }
        }
        throw IllegalArgumentException("JSON must be an array of objects or {columns, rows}.")
    }

    // ── External SQLite (.db / .sqlite) ───────────────────────────────────────

    private fun readSqliteFile(file: File, sheetIndex: Int): SheetTableData {
        val db = SQLiteDatabase.openDatabase(file.absolutePath, null, SQLiteDatabase.OPEN_READONLY)
        return try {
            val tables = mutableListOf<String>()
            db.rawQuery(
                "SELECT name FROM sqlite_master WHERE type='table' AND name NOT LIKE 'sqlite_%' ORDER BY name",
                null
            ).use { cur ->
                while (cur.moveToNext()) tables.add(cur.getString(0))
            }
            if (tables.isEmpty()) throw IllegalArgumentException("No tables found in SQLite database.")
            val safeIdx = sheetIndex.coerceIn(0, tables.lastIndex)
            val tbl = tables[safeIdx]
            val qTbl = SchemaUtils.quoteId(tbl)

            val cols = mutableListOf<String>()
            db.rawQuery("PRAGMA table_info($qTbl)", null).use { cur ->
                val nameIdx = cur.getColumnIndex("name")
                while (cur.moveToNext()) {
                    val cname = cur.getString(nameIdx)
                    if (cname != "_row_id" && cname != "_source") cols.add(cname)
                }
            }
            if (cols.isEmpty()) throw IllegalArgumentException("Table '$tbl' has no readable columns.")

            val colList = cols.joinToString(", ") { SchemaUtils.quoteId(it) }
            val rows = mutableListOf<List<String>>()
            db.rawQuery("SELECT $colList FROM $qTbl", null).use { cur ->
                while (cur.moveToNext()) {
                    rows.add(List(cols.size) { i -> cur.getString(i) ?: "" })
                }
            }
            SheetTableData(tables, safeIdx, cols, rows)
        } finally {
            db.close()
        }
    }
}
