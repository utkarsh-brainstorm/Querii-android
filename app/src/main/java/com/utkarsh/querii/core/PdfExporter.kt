package com.utkarsh.querii.core

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.util.Base64
import androidx.core.content.FileProvider
import com.utkarsh.querii.model.PdfExportConfig
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

object PdfExporter {

    val PDF_PRESETS: Map<String, String> = mapOf(
        "executive" to """
/* 🏢 EXECUTIVE SLATE — Complete Style Template */
:root {
  --paper: #ffffff;
  --navy: #0f172a;
  --navy-light: #1e293b;
  --gold: #b7791f;
  --accent: #b7791f;
  --text: #111827;
  --muted: #64748b;
  --border: #cbd5e1;
  --border-light: #e2e8f0;
  --row-alt: #f8fafc;
  --table-head-bg: #0f172a;
  --table-head-text: #ffffff;
  --header-bg: #f8fafc;
  --data-font-weight: 400;
}
.pdf-page-sheet, .page { background: var(--paper); color: var(--text); font-family: "Libron", Georgia, serif; }
.school-header, .masthead { background: var(--header-bg); border: 1px solid var(--border); border-top: 3px solid var(--gold); border-radius: 10px; padding: 12px 20px; margin-bottom: 14px; }
.data-table thead th { background: var(--table-head-bg); color: var(--table-head-text); border-bottom: 2px solid var(--gold); }
        """.trimIndent(),

        "minimal" to """
/* 📰 FINANCIAL MINIMAL — Complete Style Template */
:root {
  --paper: #ffffff;
  --navy: #1e293b;
  --navy-light: #334155;
  --gold: #64748b;
  --accent: #64748b;
  --text: #0f172a;
  --muted: #64748b;
  --border: #cbd5e1;
  --border-light: #e2e8f0;
  --row-alt: #fafafa;
  --table-head-bg: #f1f5f9;
  --table-head-text: #0f172a;
  --header-bg: #ffffff;
  --data-font-weight: 400;
}
.pdf-page-sheet, .page { background: var(--paper); color: var(--text); font-family: sans-serif; }
.data-table { font-size: 8pt; }
.data-table tbody td { font-family: monospace; }
        """.trimIndent(),

        "emerald" to """
/* 🌲 EMERALD CORPORATE — Complete Style Template */
:root {
  --paper: #ffffff;
  --navy: #064e3b;
  --navy-light: #065f46;
  --gold: #059669;
  --accent: #059669;
  --text: #062b21;
  --muted: #047857;
  --border: #a7f3d0;
  --border-light: #d1fae5;
  --row-alt: #f0fdf4;
  --table-head-bg: #064e3b;
  --table-head-text: #ffffff;
  --header-bg: #f0fdf4;
  --data-font-weight: 400;
}
.pdf-page-sheet, .page { background: var(--paper); color: var(--text); font-family: "Libron", Georgia, serif; }
        """.trimIndent(),

        "tech" to """
/* 🟣 MODERN TECH — Complete Style Template */
:root {
  --paper: #ffffff;
  --navy: #312e81;
  --navy-light: #3730a3;
  --gold: #6366f1;
  --accent: #6366f1;
  --text: #1e1b4b;
  --muted: #6366f1;
  --border: #c7d2fe;
  --border-light: #e0e7ff;
  --row-alt: #f5f3ff;
  --table-head-bg: #312e81;
  --table-head-text: #ffffff;
  --header-bg: #f5f3ff;
  --data-font-weight: 400;
}
.pdf-page-sheet, .page { background: var(--paper); color: var(--text); font-family: sans-serif; }
        """.trimIndent(),

        "compact" to """
/* 📏 DENSE COMPACT — Complete Style Template */
:root {
  --paper: #ffffff;
  --navy: #0f172a;
  --navy-light: #1e293b;
  --gold: #b7791f;
  --accent: #b7791f;
  --text: #0f172a;
  --muted: #64748b;
  --border: #cbd5e1;
  --border-light: #e2e8f0;
  --row-alt: #f8fafc;
  --table-head-bg: #0f172a;
  --table-head-text: #ffffff;
  --header-bg: #f8fafc;
  --data-font-weight: 400;
}
.pdf-page-sheet, .page { padding: 8mm 10mm; font-family: sans-serif; }
.data-table { font-size: 7.5pt; line-height: 1.25; }
        """.trimIndent()
    )

    data class ColSpecs(
        val widths: Map<String, Float>,
        val headers: Map<String, String>
    )

    /**
     * Continuous-substring token-aware column width & header solver.
     * Matches core/exporter.py compute_default_col_specs() 1:1.
     */
    fun computeDefaultColSpecs(
        columns: List<String>,
        rows: List<Map<String, String?>>,
        shortenHeaders: Boolean = true
    ): ColSpecs {
        if (columns.isEmpty()) return ColSpecs(emptyMap(), emptyMap())
        val weights = LinkedHashMap<String, Pair<Float, String>>()

        for (c in columns) {
            val cleanHeader = c.replace('_', ' ').trim()
            val hLen = cleanHeader.length
            var maxTokenLen = 0
            for (r in rows) {
                val sVal = r[c]?.trim() ?: continue
                if (sVal.isNotEmpty()) {
                    for (token in sVal.split(Regex("\\s+"))) {
                        if (token.length > maxTokenLen) maxTokenLen = token.length
                    }
                }
            }
            val effectiveW = if (maxTokenLen > 0) max(maxTokenLen, 4) else max(hLen, 4)
            val dispName = if (shortenHeaders && hLen > effectiveW) {
                val truncLen = max(2, effectiveW - 2)
                cleanHeader.take(truncLen).trimEnd() + ".."
            } else {
                cleanHeader
            }
            weights[c] = effectiveW.toFloat() to dispName
        }

        val totalWeight = weights.values.sumOf { it.first.toDouble() }.toFloat().coerceAtLeast(1f)
        val colWidths = LinkedHashMap<String, Float>()
        val colHeaders = LinkedHashMap<String, String>()
        var rem = 100f

        columns.forEachIndexed { idx, c ->
            val (w, disp) = weights.getValue(c)
            val pct = if (idx == columns.lastIndex) {
                max(3f, (rem * 10f).roundToInt() / 10f)
            } else {
                val p = max(3f, (((w / totalWeight) * 100f) * 10f).roundToInt() / 10f)
                rem -= p
                p
            }
            colWidths[c] = pct
            colHeaders[c] = disp
        }
        return ColSpecs(colWidths, colHeaders)
    }

    // ── CSV / PDF Output to Android Downloads ─────────────────────────────────

    data class SavedExportFile(
        val displayName: String,
        val displayPath: String,
        val contentUri: Uri
    )

    fun exportCsvToDownloads(
        context: Context,
        columns: List<String>,
        rows: List<Map<String, String?>>,
        baseName: String
    ): SavedExportFile {
        val safeStem = baseName.replace(Regex("[^A-Za-z0-9_.-]"), "_").ifBlank { "querii_export" }
        val fileName = if (safeStem.endsWith(".csv", true)) safeStem else "$safeStem.csv"
        val csvContent = buildCsvString(columns, rows)
        return writeBytesToDownloads(
            context = context,
            fileName = fileName,
            mimeType = "text/csv",
            writer = { out ->
                // UTF-8 BOM + CSV data for Excel compatibility
                out.write(byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()))
                out.write(csvContent.toByteArray(Charsets.UTF_8))
            }
        )
    }

    fun buildCsvString(columns: List<String>, rows: List<Map<String, String?>>): String {
        fun escCsv(v: String): String {
            return if (v.contains(',') || v.contains('"') || v.contains('\n') || v.contains('\r')) {
                "\"" + v.replace("\"", "\"\"") + "\""
            } else v
        }
        val sb = StringBuilder()
        sb.append(columns.joinToString(",") { escCsv(it) }).append('\n')
        for (row in rows) {
            sb.append(columns.joinToString(",") { col -> escCsv(row[col] ?: "") }).append('\n')
        }
        return sb.toString()
    }

    fun buildTsvString(columns: List<String>, rows: List<Map<String, String?>>): String {
        val sb = StringBuilder()
        sb.append(columns.joinToString("\t")).append('\n')
        for (row in rows) {
            sb.append(columns.joinToString("\t") { col -> (row[col] ?: "").replace('\t', ' ').replace('\n', ' ') }).append('\n')
        }
        return sb.toString()
    }

    private fun writeBytesToDownloads(
        context: Context,
        fileName: String,
        mimeType: String,
        writer: (OutputStream) -> Unit
    ): SavedExportFile {
        // Always write a local shareable copy in app filesDir/exports
        val localDir = File(context.filesDir, "exports").apply { mkdirs() }
        val localFile = File(localDir, fileName)
        FileOutputStream(localFile).use { writer(it) }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val resolver = context.contentResolver
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                put(MediaStore.Downloads.MIME_TYPE, mimeType)
                put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/Querii")
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
            val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
            if (uri != null) {
                resolver.openOutputStream(uri)?.use { out ->
                    localFile.inputStream().use { it.copyTo(out) }
                }
                values.clear()
                values.put(MediaStore.Downloads.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
                return SavedExportFile(
                    displayName = fileName,
                    displayPath = "Download/Querii/$fileName",
                    contentUri = uri
                )
            }
        }

        // Legacy fallback (< Android 10 or if MediaStore failed)
        @Suppress("DEPRECATION")
        val dlDir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "Querii")
        runCatching {
            dlDir.mkdirs()
            val outFile = File(dlDir, fileName)
            localFile.copyTo(outFile, overwrite = true)
            val providerUri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", outFile)
            return SavedExportFile(fileName, outFile.absolutePath, providerUri)
        }

        val providerUri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", localFile)
        return SavedExportFile(fileName, localFile.absolutePath, providerUri)
    }

    // ── CSS Variable Parser for Native Vector PDF Styling ─────────────────────

    private data class PdfStyleTokens(
        val paper: Int = Color.WHITE,
        val navy: Int = Color.parseColor("#0F172A"),
        val gold: Int = Color.parseColor("#B7791F"),
        val text: Int = Color.parseColor("#111827"),
        val muted: Int = Color.parseColor("#64748B"),
        val border: Int = Color.parseColor("#CBD5E1"),
        val borderLight: Int = Color.parseColor("#E2E8F0"),
        val rowAlt: Int = Color.parseColor("#F8FAFC"),
        val tableHeadBg: Int = Color.parseColor("#0F172A"),
        val tableHeadText: Int = Color.WHITE,
        val headerBg: Int = Color.parseColor("#F8FAFC"),
        val tableFontPt: Float = 8.0f
    )

    private fun parseCssTokens(css: String): PdfStyleTokens {
        if (css.isBlank()) return PdfStyleTokens()
        fun extractColor(varName: String, fallback: Int): Int {
            val match = Regex("$varName\\s*:\\s*(#[0-9a-fA-F]{3,8}|black|white)", RegexOption.IGNORE_CASE).find(css)
            val raw = match?.groupValues?.getOrNull(1)?.trim() ?: return fallback
            return runCatching {
                when (raw.lowercase()) {
                    "black" -> Color.BLACK
                    "white" -> Color.WHITE
                    else -> {
                        val normalized = if (raw.length == 4 && raw.startsWith("#")) {
                            "#${raw[1]}${raw[1]}${raw[2]}${raw[2]}${raw[3]}${raw[3]}"
                        } else raw
                        Color.parseColor(normalized)
                    }
                }
            }.getOrDefault(fallback)
        }
        val fontMatch = Regex("font-size\\s*:\\s*(\\d+(?:\\.\\d+)?)pt", RegexOption.IGNORE_CASE).find(css)
        val pt = fontMatch?.groupValues?.getOrNull(1)?.toFloatOrNull()?.coerceIn(5.5f, 13f) ?: 8.0f

        return PdfStyleTokens(
            paper = extractColor("--paper", Color.WHITE),
            navy = extractColor("--navy", Color.parseColor("#0F172A")),
            gold = extractColor("--gold", extractColor("--accent", Color.parseColor("#B7791F"))),
            text = extractColor("--text", Color.parseColor("#111827")),
            muted = extractColor("--muted", Color.parseColor("#64748B")),
            border = extractColor("--border", Color.parseColor("#CBD5E1")),
            borderLight = extractColor("--border-light", Color.parseColor("#E2E8F0")),
            rowAlt = extractColor("--row-alt", Color.parseColor("#F8FAFC")),
            tableHeadBg = extractColor("--table-head-bg", Color.parseColor("#0F172A")),
            tableHeadText = extractColor("--table-head-text", Color.WHITE),
            headerBg = extractColor("--header-bg", Color.parseColor("#F8FAFC")),
            tableFontPt = pt
        )
    }

    // ── Fast Native Vector PDF Renderer (android.graphics.pdf.PdfDocument) ─────

    fun exportPdfVector(
        context: Context,
        columns: List<String>,
        rows: List<Map<String, String?>>,
        config: PdfExportConfig,
        logoB64: String,
        sqlDisplay: String,
        sourceLabel: String
    ): SavedExportFile {
        // Prepare active columns & rows including extraCols and extraBlankRows
        val effectiveCols = columns.toMutableList()
        for (ec in config.extraCols) {
            val clean = ec.trim()
            if (clean.isNotEmpty() && clean !in effectiveCols) effectiveCols.add(clean)
        }
        val visibleCols = if (config.colVisible != null) {
            effectiveCols.filter { it in config.colVisible }
        } else {
            effectiveCols
        }
        require(visibleCols.isNotEmpty()) { "At least one column must be visible to export PDF." }

        val effectiveRows = rows.mapTo(ArrayList(rows.size + config.extraBlankRows)) { it.toMutableMap() }
        if (config.extraBlankRows > 0) {
            repeat(config.extraBlankRows) {
                effectiveRows.add(LinkedHashMap<String, String?>().apply {
                    visibleCols.forEach { put(it, "") }
                })
            }
        }

        val defaultSpecs = computeDefaultColSpecs(visibleCols, effectiveRows, config.shortenHeaders)
        val rawWidths = visibleCols.map { col ->
            (config.colWidths[col] ?: defaultSpecs.widths[col] ?: (100f / visibleCols.size)).coerceAtLeast(1f)
        }
        val widthSum = rawWidths.sum().coerceAtLeast(1f)
        val headersMap = visibleCols.associateWith { col ->
            config.colHeaders[col]?.takeIf { it.isNotBlank() } ?: defaultSpecs.headers[col] ?: col.replace('_', ' ')
        }

        // Page geometry in PostScript points (1/72 inch)
        var (baseW, baseH) = when (config.pageSize) {
            "A3" -> 842f to 1191f
            "Letter" -> 612f to 792f
            else -> 595f to 842f // A4
        }
        if (config.orientation.equals("landscape", true)) {
            val tmp = baseW; baseW = baseH; baseH = tmp
        }

        val scale = config.scale.coerceIn(0.5f, 1.5f)
        val tokens = parseCssTokens(config.customCss)
        val libronReg = runCatching { Typeface.createFromAsset(context.assets, "fonts/Libron-Regular.ttf") }.getOrDefault(Typeface.SERIF)
        val libronBold = runCatching { Typeface.createFromAsset(context.assets, "fonts/Libron-Bold.ttf") }.getOrDefault(Typeface.create(Typeface.SERIF, Typeface.BOLD))
        val monoFont = Typeface.MONOSPACE

        val marginH = 34f
        val marginTop = 34f
        val marginBottom = 34f
        val usableW = baseW - 2f * marginH
        val colPts = rawWidths.map { (it / widthSum) * usableW }

        val cellFontSz = tokens.tableFontPt * scale
        val headerFontSz = (tokens.tableFontPt - 0.5f).coerceAtLeast(5.5f) * scale
        val cellPadH = 5f * scale
        val cellPadV = 4f * scale

        val cellTextPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = if (config.boldData) libronBold else libronReg
            textSize = cellFontSz
            color = tokens.text
        }
        val nullTextPaint = TextPaint(cellTextPaint).apply {
            color = tokens.muted
        }
        val thTextPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = libronBold
            textSize = headerFontSz
            color = tokens.tableHeadText
        }

        val logoBitmap: Bitmap? = if (config.includeLogo && logoB64.isNotBlank()) {
            runCatching {
                val bytes = Base64.decode(logoB64, Base64.DEFAULT)
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
            }.getOrNull()
        } else null

        // Precompute StaticLayouts for all table rows so wrapping & pagination are exact
        val thHeight = (20f * scale).coerceAtLeast(16f)
        data class PreparedRow(val layouts: List<StaticLayout>, val height: Float)

        val preparedRows = effectiveRows.map { row ->
            var maxH = 18f * scale
            val layouts = visibleCols.mapIndexed { ci, col ->
                val txt = row[col]?.let { if (it.isBlank()) " " else it } ?: "—"
                val paint = if (row[col] == null) nullTextPaint else cellTextPaint
                val availTextW = (colPts[ci] - 2f * cellPadH).roundToInt().coerceAtLeast(8)
                val sl = StaticLayout.Builder.obtain(txt, 0, txt.length, paint, availTextW)
                    .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                    .setLineSpacing(0f, 1.15f)
                    .setIncludePad(false)
                    .build()
                maxH = max(maxH, sl.height + 2f * cellPadV)
                sl
            }
            PreparedRow(layouts, maxH)
        }

        // Compute header masthead height on page 1
        val orgBannerH = if (config.orgName.isNotBlank() || logoBitmap != null) 54f * scale else 0f
        val titleBlockH = 38f * scale
        val page1HeaderH = orgBannerH + titleBlockH + 8f

        val sqlLinesText = if (config.includeSql && sqlDisplay.isNotBlank()) sqlDisplay.take(2500) else ""
        val sqlPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = monoFont
            textSize = 6.8f * scale
            color = tokens.text
        }
        val sqlLayout: StaticLayout? = if (sqlLinesText.isNotEmpty()) {
            StaticLayout.Builder.obtain(sqlLinesText, 0, sqlLinesText.length, sqlPaint, (usableW - 16f).roundToInt().coerceAtLeast(60))
                .setLineSpacing(0f, 1.2f)
                .build()
        } else null
        val sqlBoxH = if (sqlLayout != null) sqlLayout.height + 28f else 0f

        val footerReserve = 24f

        // Compute continuous height OR paginate into discrete pages
        data class PageSlice(val startRow: Int, val endRowExclusive: Int, val includeSqlOnThisPage: Boolean, val pageHeight: Float)
        val pageSlices = mutableListOf<PageSlice>()

        if (config.continuous) {
            val totalRowsH = preparedRows.sumOf { it.height.toDouble() }.toFloat()
            val totalNeededH = marginTop + page1HeaderH + thHeight + totalRowsH + sqlBoxH + footerReserve + marginBottom + 24f
            pageSlices.add(PageSlice(0, preparedRows.size, sqlLayout != null, max(baseH, totalNeededH)))
        } else {
            var idx = 0
            var isFirst = true
            while (idx < preparedRows.size || isFirst) {
                val topUsed = marginTop + (if (isFirst) page1HeaderH else 18f) + thHeight
                val maxTableBottom = baseH - marginBottom - footerReserve
                var curY = topUsed
                val startIdx = idx
                while (idx < preparedRows.size && curY + preparedRows[idx].height <= maxTableBottom) {
                    curY += preparedRows[idx].height
                    idx++
                }
                // Guard against a giant single row exceeding page height
                if (idx == startIdx && idx < preparedRows.size) {
                    curY += preparedRows[idx].height
                    idx++
                }
                val isLastData = idx >= preparedRows.size
                val fitsSql = isLastData && sqlLayout != null && (curY + sqlBoxH + 12f <= maxTableBottom)
                pageSlices.add(PageSlice(startIdx, idx, fitsSql, baseH))
                isFirst = false
                if (isLastData && sqlLayout != null && !fitsSql) {
                    // Add overflow page purely for SQL block
                    pageSlices.add(PageSlice(preparedRows.size, preparedRows.size, true, baseH))
                }
                if (preparedRows.isEmpty()) break
            }
        }

        val doc = PdfDocument()
        val genTimestamp = SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault()).format(Date())
        val totalPages = pageSlices.size

        try {
            pageSlices.forEachIndexed { pageIdx, slice ->
                val pageWInt = baseW.roundToInt()
                val pageHInt = slice.pageHeight.roundToInt()
                val pageInfo = PdfDocument.PageInfo.Builder(pageWInt, pageHInt, pageIdx + 1).create()
                val page = doc.startPage(pageInfo)
                val canvas = page.canvas

                // 1. Paper Background
                canvas.drawColor(tokens.paper)

                // 2. Watermark Layer (diagonal text + centered faded logo)
                if (config.includeWatermark) {
                    drawWatermark(
                        canvas = canvas,
                        pageW = baseW,
                        pageH = slice.pageHeight,
                        wmLabel = (config.orgName.ifBlank { "QUERII" }).uppercase(Locale.getDefault()) + " • ",
                        logo = logoBitmap,
                        boldFont = libronBold
                    )
                }

                // 3. Decorative Outer Double Frame
                drawDocumentFrame(canvas, baseW, slice.pageHeight, tokens.border)

                var curY = marginTop

                // 4. Masthead & Document Title (Page 1) OR Compact Running Header
                if (pageIdx == 0) {
                    if (orgBannerH > 0f) {
                        val headerRect = RectF(marginH, curY, baseW - marginH, curY + orgBannerH - 8f)
                        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = tokens.headerBg; style = Paint.Style.FILL }
                        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = tokens.border; style = Paint.Style.STROKE; strokeWidth = 0.8f }
                        val goldPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = tokens.gold; style = Paint.Style.FILL }
                        canvas.drawRoundRect(headerRect, 8f, 8f, fillPaint)
                        canvas.drawRoundRect(headerRect, 8f, 8f, borderPaint)
                        canvas.drawRect(headerRect.left + 2f, headerRect.top, headerRect.right - 2f, headerRect.top + 2.5f, goldPaint)

                        val orgTitle = config.orgName.ifBlank { "Querii" }
                        val orgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                            typeface = libronBold
                            textSize = 15f * scale
                            color = tokens.navy
                        }
                        val textW = orgPaint.measureText(orgTitle)
                        val logoSz = if (logoBitmap != null) (orgBannerH - 18f).coerceAtLeast(24f) else 0f
                        val gap = if (logoBitmap != null) 10f else 0f
                        val groupW = logoSz + gap + textW
                        var startX = (baseW - groupW) / 2f
                        if (logoBitmap != null) {
                            val topLogo = headerRect.centerY() - logoSz / 2f
                            val dst = RectF(startX, topLogo, startX + logoSz, topLogo + logoSz)
                            canvas.drawBitmap(logoBitmap, null, dst, Paint(Paint.FILTER_BITMAP_FLAG))
                            startX += logoSz + gap
                        }
                        val fm = orgPaint.fontMetrics
                        val textY = headerRect.centerY() - (fm.ascent + fm.descent) / 2f
                        canvas.drawText(orgTitle, startX, textY, orgPaint)
                        curY += orgBannerH
                    }

                    // Gold accent bar + Title + Navy divider
                    val accentBarW = 42f
                    val goldPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = tokens.gold }
                    canvas.drawRoundRect(
                        RectF((baseW - accentBarW) / 2f, curY, (baseW + accentBarW) / 2f, curY + 2.5f),
                        2f, 2f, goldPaint
                    )
                    curY += 18f * scale
                    val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        typeface = libronBold
                        textSize = 16.5f * scale
                        color = tokens.navy
                        textAlign = Paint.Align.CENTER
                    }
                    canvas.drawText(config.title.ifBlank { "Query Results" }, baseW / 2f, curY, titlePaint)
                    curY += 8f
                    val navyLinePaint = Paint().apply { color = tokens.navy; strokeWidth = 1.6f }
                    canvas.drawLine(marginH, curY, baseW - marginH, curY, navyLinePaint)
                    curY += 10f
                } else {
                    val runPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        typeface = libronReg
                        textSize = 7.5f * scale
                        color = tokens.muted
                    }
                    val runTxt = if (config.orgName.isNotBlank()) "${config.title}  •  ${config.orgName}" else config.title
                    canvas.drawText(runTxt, marginH, curY + 8f, runPaint)
                    curY += 16f
                }

                // 5. Data Table (if this slice has rows or is page 1)
                if (slice.startRow < slice.endRowExclusive || (pageIdx == 0 && preparedRows.isEmpty())) {
                    // Draw Table Header
                    val thRect = RectF(marginH, curY, baseW - marginH, curY + thHeight)
                    val thBgPaint = Paint().apply { color = tokens.tableHeadBg; style = Paint.Style.FILL }
                    val thGoldPaint = Paint().apply { color = tokens.gold; strokeWidth = 1.5f }
                    canvas.drawRect(thRect, thBgPaint)
                    canvas.drawLine(thRect.left, thRect.bottom, thRect.right, thRect.bottom, thGoldPaint)

                    var xCur = marginH
                    val vGridPaint = Paint().apply { color = tokens.border; strokeWidth = 0.5f }
                    visibleCols.forEachIndexed { ci, col ->
                        val cw = colPts[ci]
                        val lbl = headersMap[col] ?: col
                        val clipped = ellipsizeToWidth(lbl.uppercase(Locale.getDefault()), thTextPaint, cw - 2f * cellPadH)
                        val fm = thTextPaint.fontMetrics
                        val ty = curY + thHeight / 2f - (fm.ascent + fm.descent) / 2f
                        canvas.drawText(clipped, xCur + cellPadH, ty, thTextPaint)
                        if (config.showGridLines && ci < visibleCols.lastIndex) {
                            canvas.drawLine(xCur + cw, curY, xCur + cw, curY + thHeight, vGridPaint)
                        }
                        xCur += cw
                    }
                    curY += thHeight

                    // Draw Rows
                    val rowBgAltPaint = Paint().apply { color = tokens.rowAlt; style = Paint.Style.FILL }
                    val rowBgEvenPaint = Paint().apply { color = tokens.paper; style = Paint.Style.FILL }
                    val rowBorderPaint = Paint().apply { color = tokens.borderLight; strokeWidth = 0.5f }
                    val tableStartY = thRect.top

                    for (rIdx in slice.startRow until slice.endRowExclusive) {
                        val pr = preparedRows[rIdx]
                        val rRect = RectF(marginH, curY, baseW - marginH, curY + pr.height)
                        canvas.drawRect(rRect, if (rIdx % 2 == 1) rowBgAltPaint else rowBgEvenPaint)

                        var cellX = marginH
                        pr.layouts.forEachIndexed { ci, sl ->
                            val cw = colPts[ci]
                            canvas.save()
                            canvas.translate(cellX + cellPadH, curY + cellPadV)
                            sl.draw(canvas)
                            canvas.restore()
                            if (config.showGridLines && ci < visibleCols.lastIndex) {
                                canvas.drawLine(cellX + cw, curY, cellX + cw, curY + pr.height, vGridPaint)
                            }
                            cellX += cw
                        }
                        canvas.drawLine(marginH, curY + pr.height, baseW - marginH, curY + pr.height, rowBorderPaint)
                        curY += pr.height
                    }

                    // Outer table border
                    val outerTblPaint = Paint().apply { color = tokens.border; style = Paint.Style.STROKE; strokeWidth = 0.7f }
                    canvas.drawRect(marginH, tableStartY, baseW - marginH, curY, outerTblPaint)
                }

                // 6. Optional SQL Box
                if (slice.includeSqlOnThisPage && sqlLayout != null) {
                    curY += 10f
                    val boxRect = RectF(marginH, curY, baseW - marginH, curY + sqlBoxH)
                    val boxBg = Paint().apply { color = tokens.rowAlt; style = Paint.Style.FILL }
                    val boxBorder = Paint().apply { color = tokens.border; style = Paint.Style.STROKE; strokeWidth = 0.7f }
                    canvas.drawRoundRect(boxRect, 5f, 5f, boxBg)
                    canvas.drawRoundRect(boxRect, 5f, 5f, boxBorder)
                    val sqlLblPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        typeface = libronBold
                        textSize = 6.5f * scale
                        color = tokens.muted
                    }
                    canvas.drawText("SQL QUERY", marginH + 8f, curY + 11f, sqlLblPaint)
                    canvas.save()
                    canvas.translate(marginH + 8f, curY + 17f)
                    sqlLayout.draw(canvas)
                    canvas.restore()
                }

                // 7. Page Footer
                val footerY = slice.pageHeight - marginBottom + 6f
                val footerLinePaint = Paint().apply { color = tokens.borderLight; strokeWidth = 0.7f }
                canvas.drawLine(marginH, footerY - 11f, baseW - marginH, footerY - 11f, footerLinePaint)

                val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    typeface = libronReg
                    textSize = 7f
                    color = tokens.muted
                }
                val leftFooter = buildString {
                    append("Generated: $genTimestamp  •  Records: ${rows.size}")
                    if (config.includeSource && sourceLabel.isNotBlank()) {
                        append("  •  Source: $sourceLabel")
                    }
                }
                canvas.drawText(leftFooter, marginH, footerY, footerPaint)

                val pageText = "Page ${pageIdx + 1} of $totalPages"
                val pwText = footerPaint.measureText(pageText)
                canvas.drawText(pageText, baseW - marginH - pwText, footerY, footerPaint)

                doc.finishPage(page)
            }

            val safeTitle = config.title.replace(Regex("[^A-Za-z0-9_.-]"), "_").ifBlank { "querii_report" }
            val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            val pdfFileName = "${safeTitle}_$stamp.pdf"
            return writeBytesToDownloads(
                context = context,
                fileName = pdfFileName,
                mimeType = "application/pdf",
                writer = { out -> doc.writeTo(out) }
            )
        } finally {
            doc.close()
        }
    }

    private fun drawDocumentFrame(canvas: Canvas, pageW: Float, pageH: Float, borderColor: Int) {
        val m = 16f
        val outerPaint = Paint().apply {
            color = borderColor
            style = Paint.Style.STROKE
            strokeWidth = 1.0f
        }
        val innerPaint = Paint().apply {
            color = Color.argb(120, Color.red(borderColor), Color.green(borderColor), Color.blue(borderColor))
            style = Paint.Style.STROKE
            strokeWidth = 0.45f
        }
        canvas.drawRect(m, m, pageW - m, pageH - m, outerPaint)
        canvas.drawRect(m + 4f, m + 4f, pageW - m - 4f, pageH - m - 4f, innerPaint)
    }

    private fun drawWatermark(
        canvas: Canvas,
        pageW: Float,
        pageH: Float,
        wmLabel: String,
        logo: Bitmap?,
        boldFont: Typeface
    ) {
        // Dense diagonal watermark text
        canvas.save()
        canvas.clipRect(18f, 18f, pageW - 18f, pageH - 18f)
        val wmPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = boldFont
            textSize = 10.5f
            color = Color.argb(14, 71, 85, 105)
        }
        val stepX = wmPaint.measureText(wmLabel).coerceAtLeast(110f)
        val stepY = 20f
        canvas.rotate(-28f, pageW / 2f, pageH / 2f)
        var y = -pageH * 0.5f
        var rowIdx = 0
        while (y < pageH * 1.5f) {
            var x = -pageW * 0.5f + (if (rowIdx % 2 == 1) -35f else 0f)
            while (x < pageW * 1.5f) {
                canvas.drawText(wmLabel, x, y, wmPaint)
                x += stepX
            }
            y += stepY
            rowIdx++
        }
        canvas.restore()

        // Centered grayscale faded logo watermark
        if (logo != null) {
            val size = min(pageW, pageH) * 0.46f
            val cx = pageW / 2f
            val cy = pageH / 2f
            val dst = RectF(cx - size / 2f, cy - size / 2f, cx + size / 2f, cy + size / 2f)
            val cm = ColorMatrix().apply { setSaturation(0f) }
            val wmLogoPaint = Paint(Paint.FILTER_BITMAP_FLAG).apply {
                alpha = 14
                colorFilter = ColorMatrixColorFilter(cm)
            }
            canvas.drawBitmap(logo, null, dst, wmLogoPaint)
        }
    }

    private fun ellipsizeToWidth(text: String, paint: Paint, maxWidth: Float): String {
        if (maxWidth <= 4f) return ""
        if (paint.measureText(text) <= maxWidth) return text
        val ell = "…"
        var lo = 0
        var hi = text.length
        while (lo < hi) {
            val mid = (lo + hi + 1) / 2
            if (paint.measureText(text.substring(0, mid) + ell) <= maxWidth) lo = mid else hi = mid - 1
        }
        return if (lo <= 0) "" else text.substring(0, lo) + ell
    }

    // ── Live HTML Preview Builder (Ultra Dev Mode WebView) ────────────────────

    fun buildPdfPreviewHtml(
        columns: List<String>,
        rows: List<Map<String, String?>>,
        config: PdfExportConfig,
        logoB64: String,
        sqlDisplay: String
    ): String {
        val effectiveCols = columns.toMutableList()
        for (ec in config.extraCols) {
            val clean = ec.trim()
            if (clean.isNotEmpty() && clean !in effectiveCols) effectiveCols.add(clean)
        }
        val visibleCols = if (config.colVisible != null) effectiveCols.filter { it in config.colVisible } else effectiveCols
        val effectiveRows = rows.mapTo(ArrayList()) { it.toMutableMap() }
        if (config.extraBlankRows > 0) {
            repeat(config.extraBlankRows) {
                effectiveRows.add(LinkedHashMap<String, String?>().apply { visibleCols.forEach { put(it, "") } })
            }
        }

        val defaultSpecs = computeDefaultColSpecs(visibleCols, effectiveRows, config.shortenHeaders)
        val colWidths = visibleCols.associateWith { config.colWidths[it] ?: defaultSpecs.widths[it] ?: (100f / max(1, visibleCols.size)) }
        val colHeaders = visibleCols.associateWith { config.colHeaders[it]?.takeIf { h -> h.isNotBlank() } ?: defaultSpecs.headers[it] ?: it.replace('_', ' ') }

        val maxPreview = if (config.orientation == "landscape") 18 else 26
        val previewRows = if (effectiveRows.size > maxPreview) effectiveRows.take(maxPreview) else effectiveRows

        var (pw, ph) = when (config.pageSize) {
            "A3" -> "297mm" to "420mm"
            "Letter" -> "216mm" to "279mm"
            else -> "210mm" to "297mm"
        }
        if (config.orientation == "landscape") {
            val tmp = pw; pw = ph; ph = tmp
        }

        fun he(s: String): String = s
            .replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")

        val scale = config.scale.coerceIn(0.4f, 2.0f)
        val logoSrc = if (config.includeLogo && logoB64.isNotBlank()) "data:image/png;base64,$logoB64" else ""
        val orgDisplay = he(config.orgName.ifBlank { "Querii" })
        val wmText = (config.orgName.ifBlank { "QUERII" }).uppercase(Locale.getDefault()) + " • "
        val genDate = SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault()).format(Date())

        val colGroup = visibleCols.mapIndexed { i, c ->
            "<col class=\"col-$i\" style=\"width:${colWidths[c]}%\">"
        }.joinToString("")
        val theadCells = visibleCols.mapIndexed { i, c ->
            "<th style=\"width:${colWidths[c]}%\" data-idx=\"$i\"><span class=\"th-content\">${he(colHeaders[c] ?: c)}</span></th>"
        }.joinToString("")
        val tbodyRows = previewRows.mapIndexed { idx, row ->
            val cls = if (idx % 2 == 0) "even" else "odd"
            val tds = visibleCols.joinToString("") { c ->
                val v = row[c]
                val txt = when {
                    v == null -> "<span class=\"cell-null\">—</span>"
                    v.isBlank() -> "&nbsp;"
                    else -> he(v)
                }
                "<td style=\"width:${colWidths[c]}%\">$txt</td>"
            }
            "<tr class=\"$cls\">$tds</tr>"
        }.joinToString("\n")

        val sqlBlock = if (config.includeSql && sqlDisplay.isNotBlank()) {
            """<section class="sql-block"><div class="sql-label">SQL Query</div><pre class="sql-pre">${he(sqlDisplay.take(3000))}</pre></section>"""
        } else ""

        val watermarkHtml = if (config.includeWatermark) {
            val wmRows = (0..18).joinToString("") { r ->
                val shift = if (r % 2 == 1) " style=\"transform:translateX(-40px)\"" else ""
                val items = (0..10).joinToString("") { "<span class=\"watermark-item\">${he(wmText)}</span>" }
                "<div class=\"watermark-row\"$shift>$items</div>"
            }
            val wmLogo = if (logoSrc.isNotBlank()) "<img src=\"$logoSrc\" class=\"logo-watermark\" alt=\"\">" else ""
            """
            <div class="watermark-area" aria-hidden="true">
              <div class="watermark-text">$wmRows</div>
              <div class="logo-watermark-zone">$wmLogo</div>
            </div>
            """.trimIndent()
        } else ""

        val headerLogo = if (logoSrc.isNotBlank()) "<img src=\"$logoSrc\" alt=\"Logo\" class=\"school-logo report-logo\">" else ""
        val gridClass = if (config.showGridLines) " grid-lines" else ""

        val enforcedGeometry = if (config.fullOverride) "" else """
        :root { --page-w: $pw !important; --page-h: $ph !important; }
        .pdf-page-sheet, .page { width: $pw !important; max-width: $pw !important; height: $ph !important; max-height: $ph !important; }
        .data-table { table-layout: fixed !important; width: 100% !important; }
        """.trimIndent()

        return """<!DOCTYPE html>
<html lang="en">
<head>
  <meta charset="UTF-8">
  <meta name="viewport" content="width=device-width, initial-scale=1.0">
  <style>
    @font-face { font-family: 'Libron'; src: url('file:///android_asset/fonts/Libron-Regular.ttf') format('truetype'); font-weight: 400; }
    @font-face { font-family: 'Libron'; src: url('file:///android_asset/fonts/Libron-Bold.ttf') format('truetype'); font-weight: 700; }
    @font-face { font-family: 'Libron'; src: url('file:///android_asset/fonts/Libron-Italic.ttf') format('truetype'); font-weight: 400; font-style: italic; }
    :root {
      --page-w: $pw; --page-h: $ph; --paper: #ffffff; --navy: #0f172a; --gold: #b7791f;
      --accent: #b7791f; --text: #111827; --muted: #64748b; --border: #cbd5e1;
      --border-light: #e2e8f0; --row-alt: #f8fafc; --table-head-bg: #0f172a;
      --table-head-text: #ffffff; --header-bg: #f8fafc;
      --data-font-weight: ${if (config.boldData) "700" else "400"};
    }
    * { box-sizing: border-box; }
    html, body { margin: 0; padding: 0; background: #334155; color: var(--text); font-family: 'Libron', Georgia, serif; font-size: 8.5pt; }
    .preview-viewport { padding: 16px; display: inline-block; min-width: 100%; text-align: center; }
    .pdf-page-sheet, .page {
      display: inline-block; text-align: left; width: var(--page-w); height: var(--page-h); overflow: hidden;
      background: var(--paper); padding: 12mm 14mm; position: relative;
      border: 1px solid #94a3b8; box-shadow: 0 12px 30px rgba(0,0,0,0.35);
      transform-origin: top left;
    }
    .sheet-content { position: relative; z-index: 10; width: 100%; zoom: $scale; }
    .document-frame { position: absolute; top: 6mm; right: 6mm; bottom: 6mm; left: 6mm; border: 1.2px solid #9ca8b7; pointer-events: none; z-index: 30; }
    .document-frame::after { content: ""; position: absolute; top: 2mm; right: 2mm; bottom: 2mm; left: 2mm; border: .5px solid #e1e6eb; }
    .watermark-area { position: absolute; inset: 0; overflow: hidden; pointer-events: none; z-index: 0; }
    .watermark-text { position: absolute; left: -30%; top: -30%; width: 180%; height: 180%; transform: rotate(-28deg); opacity: .055; }
    .watermark-row { display: flex; white-space: nowrap; height: 22px; font-family: sans-serif; font-size: 11px; font-weight: 800; color: #475569; }
    .watermark-item { flex-shrink: 0; }
    .logo-watermark-zone { position: absolute; width: 120mm; height: 120mm; left: 50%; top: 50%; transform: translate(-50%,-50%); display: flex; align-items: center; justify-content: center; }
    .logo-watermark { width: 120mm; height: 120mm; object-fit: contain; opacity: .045; filter: grayscale(100%); }
    .school-header, .masthead { display: flex; align-items: center; justify-content: center; gap: 16px; padding: 10px 16px; background: var(--header-bg); border: 1px solid var(--border); border-top: 3px solid var(--gold); border-radius: 10px; margin-bottom: 12px; }
    .school-logo, .report-logo { width: 52px; height: 52px; object-fit: contain; border-radius: 6px; }
    .school-info h2, .org-title { margin: 0; font-size: 19px; font-weight: 800; color: var(--navy); }
    .document-heading { display: flex; flex-direction: column; align-items: center; padding: 2px 0 8px; margin-bottom: 12px; border-bottom: 2px solid var(--navy); text-align: center; }
    .heading-accent { width: 48px; height: 3px; margin-bottom: 5px; background: var(--gold); border-radius: 4px; }
    .title, .report-title { margin: 0; font-size: 20px; font-weight: 800; color: var(--navy); }
    .data-table { width: 100%; border-collapse: separate; border-spacing: 0; table-layout: fixed; font-size: 8.5pt; border: 1px solid var(--border); border-radius: 8px; overflow: hidden; }
    .data-table thead th { background: var(--table-head-bg); color: var(--table-head-text); padding: 6px 7px; font-size: 8pt; font-weight: 700; text-align: left; border-bottom: 2px solid var(--gold); text-transform: uppercase; white-space: nowrap; overflow: hidden; text-overflow: ellipsis; }
    .data-table tbody td { padding: 5px 7px; border-bottom: 1px solid var(--border-light); color: var(--text); font-weight: var(--data-font-weight); word-break: break-word; background: #fff; }
    .data-table tbody tr:nth-child(even) td { background: var(--row-alt); }
    .data-table.grid-lines th, .data-table.grid-lines td { border-right: 1px solid var(--border); }
    .report-footer { display: flex; justify-content: space-between; margin-top: 10px; padding-top: 6px; border-top: 1px solid var(--border-light); font-size: 7.5pt; color: var(--muted); font-weight: 600; }
    .sql-block { margin-top: 10px; background: #f8fafc; border: 1px solid var(--border); border-radius: 6px; padding: 8px 10px; }
    .sql-label { font-size: 7pt; font-weight: 700; text-transform: uppercase; color: var(--muted); margin-bottom: 3px; }
    .sql-pre { margin: 0; font-family: monospace; font-size: 7pt; color: #334155; white-space: pre-wrap; word-break: break-all; }
    ${config.customCss}
    $enforcedGeometry
  </style>
</head>
<body>
  <div class="preview-viewport">
    <main class="pdf-page-sheet page" id="pdfPageSheet">
      <div class="document-frame" aria-hidden="true"></div>
      $watermarkHtml
      <div class="sheet-content">
        <header class="school-header masthead">$headerLogo<div class="school-info"><h2 class="org-title">$orgDisplay</h2></div></header>
        <section class="document-heading"><div class="heading-accent"></div><h1 class="title report-title">${he(config.title)}</h1></section>
        <div class="data-table-wrap">
          <table class="data-table$gridClass"><colgroup>$colGroup</colgroup><thead><tr>$theadCells</tr></thead><tbody>$tbodyRows</tbody></table>
        </div>
        <footer class="report-footer"><div>Generated: $genDate</div><div>Page 1 Preview</div></footer>
        $sqlBlock
      </div>
    </main>
  </div>
</body>
</html>"""
    }

    // ── Dev Workspace Sandbox Files (style.css, data.csv, render.py) ──────────

    private fun devDir(context: Context): File = File(context.filesDir, "querii_dev").apply { mkdirs() }

    private val allowedDevFiles = setOf("data.csv", "style.css", "render.py")

    fun writeDevFiles(
        context: Context,
        columns: List<String>,
        rows: List<Map<String, String?>>,
        config: PdfExportConfig
    ): Map<String, String> {
        val dir = devDir(context)
        val csvText = buildCsvString(columns, rows)
        val cssHeader = """
/*
 * Querii Dev Mode — Custom CSS
 * Page: ${config.pageSize} ${config.orientation}
 */

""".trimStart()
        val cssText = cssHeader + config.customCss
        val renderPy = """
#!/usr/bin/env python3
\"\"\"Querii Dev Mode — Standalone Report Runner\"\"\"
# Page: ${config.pageSize} ${config.orientation}
# Title: ${config.title}
# Organisation: ${config.orgName}
import csv
with open('data.csv', encoding='utf-8-sig') as f:
    r = csv.DictReader(f)
    print(f"Loaded {sum(1 for _ in r)} rows")
        """.trimIndent()

        File(dir, "data.csv").writeText(csvText)
        File(dir, "style.css").writeText(cssText)
        File(dir, "render.py").writeText(renderPy)

        return mapOf(
            "data.csv" to csvText,
            "style.css" to cssText,
            "render.py" to renderPy
        )
    }

    fun readDevFile(context: Context, name: String): String {
        val clean = File(name.trim()).name
        require(clean in allowedDevFiles && name.trim() == clean) {
            "Permission Denied: Only style.css, data.csv, and render.py may be accessed."
        }
        val f = File(devDir(context), clean)
        return if (f.exists()) f.readText() else ""
    }

    fun writeDevFile(context: Context, name: String, content: String) {
        val clean = File(name.trim()).name
        require(clean in allowedDevFiles && name.trim() == clean) {
            "Permission Denied: Only style.css, data.csv, and render.py may be modified."
        }
        File(devDir(context), clean).writeText(content)
    }

    fun buildCopyAiRequirementPrompt(columns: List<String>, config: PdfExportConfig): String {
        val visCols = if (config.colVisible != null) columns.filter { it in config.colVisible } else columns
        val landscape = config.orientation == "landscape"
        var w = when (config.pageSize) { "A3" -> "297mm"; "Letter" -> "216mm"; else -> "210mm" }
        var h = when (config.pageSize) { "A3" -> "420mm"; "Letter" -> "279mm"; else -> "297mm" }
        if (landscape) { val tmp = w; w = h; h = tmp }

        val widthLines = visCols.mapIndexed { i, c ->
            val pct = config.colWidths[c] ?: (100f / max(1, visCols.size))
            "  - Column ${i + 1} (`$c`): ${pct}%"
        }.joinToString("\n")

        return """
# Querii Executive PDF Custom CSS — AI Generation Specification

## 1. Document Context & Geometry
- Page Size: ${config.pageSize} ($w × $h)
- Orientation: ${config.orientation}
- Document Title: "${config.title}"
- Organisation: "${config.orgName.ifBlank { "Querii" }}"
- Total Visible Columns (${visCols.size}): ${visCols.joinToString(", ")}

### Active Columns & Widths:
$widthLines

## 2. CSS Variables Available to Override (:root)
```css
:root {
  --paper: #ffffff;
  --navy: #0f172a;
  --gold: #b7791f;
  --text: #111827;
  --muted: #64748b;
  --border: #cbd5e1;
  --border-light: #e2e8f0;
  --row-alt: #f8fafc;
  --table-head-bg: #0f172a;
  --table-head-text: #ffffff;
  --header-bg: #f8fafc;
}
```
Output pure declarative CSS inside a ```css ... ``` block.
        """.trimIndent()
    }
}
