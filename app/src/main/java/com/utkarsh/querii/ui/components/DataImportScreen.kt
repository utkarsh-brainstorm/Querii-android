package com.utkarsh.querii.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.utkarsh.querii.core.SchemaUtils
import com.utkarsh.querii.model.ImportPreview
import com.utkarsh.querii.ui.MainNavDestination
import com.utkarsh.querii.ui.QueriiUiState
import com.utkarsh.querii.ui.QueriiViewModel
import com.utkarsh.querii.ui.QuerySubPane
import com.utkarsh.querii.ui.theme.LocalQueriiColors

@Composable
fun DataImportScreen(
    state: QueriiUiState,
    vm: QueriiViewModel,
    onBrowseSheetFile: () -> Unit,
    onCreateNewCsv: (String) -> Unit
) {
    val c = LocalQueriiColors.current
    val activeTab = vm.activeTab()
    var checkedTables by remember(state.schema, activeTab.selectedTables) {
        mutableStateOf(activeTab.selectedTables.toSet())
    }
    var showNewCsvDialog by remember { mutableStateOf(false) }
    var dropConfirmTable by remember { mutableStateOf<String?>(null) }

    val histMap = remember(state.importHistory) {
        state.importHistory.associateBy { it.tableName }
    }

    val fileItems = remember(state.schema, histMap, state.fileListSearch, state.fileListSortBy, state.fileListSortAsc) {
        val base = state.schema.map { tbl ->
            val h = histMap[tbl.table]
            val userCols = tbl.columns.count { !it.name.startsWith("_") }
            val fname = h?.filename ?: "—"
            val lower = fname.lowercase()
            val isCsv = lower.endsWith(".csv") || lower == "csv_editor" || (!lower.endsWith(".xls") && !lower.endsWith(".xlsx") && !lower.endsWith(".ods"))
            FileRowItem(
                table = tbl.table,
                filename = fname,
                importedAt = h?.importedAt?.take(19)?.replace('T', ' ') ?: "SQL Table",
                rows = tbl.rowCount,
                cols = userCols,
                isCsv = isCsv
            )
        }.filter { item ->
            state.fileListSearch.isBlank() ||
                item.table.contains(state.fileListSearch, true) ||
                item.filename.contains(state.fileListSearch, true)
        }
        val sorted = when (state.fileListSortBy) {
            "table" -> base.sortedBy { it.table.lowercase() }
            else -> base.sortedBy { it.importedAt }
        }
        if (state.fileListSortAsc) sorted else sorted.reversed()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(c.bgBase)
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Import Dropzone Card
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(c.bgSurface)
                .border(1.dp, c.border, RoundedCornerShape(12.dp))
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(c.bgMuted)
                    .border(1.5.dp, c.accent.copy(alpha = 0.55f), RoundedCornerShape(10.dp))
                    .clickable { onBrowseSheetFile() }
                    .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Icon(Icons.Rounded.FolderOpen, contentDescription = null, tint = c.accent, modifier = Modifier.size(28.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "Tap to import a spreadsheet or database",
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        color = c.textHead
                    )
                    Text(
                        "CSV · TSV · XLS · XLSX · XLSM · ODS · JSON · SQLite (.db)",
                        fontSize = 10.5.sp,
                        color = c.textDim
                    )
                }
            }

            AnimatedVisibility(visible = state.isImporting) {
                LinearProgressIndicator(
                    color = c.accent,
                    trackColor = c.bgMuted,
                    modifier = Modifier.fillMaxWidth().height(3.dp)
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = onBrowseSheetFile,
                    colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = c.textInv),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Browse File…", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }
                OutlinedButton(
                    onClick = { showNewCsvDialog = true },
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, tint = c.textHead, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("New CSV Sheet", color = c.textHead, fontSize = 12.sp)
                }
                if (state.lastImportFileAvailable) {
                    OutlinedButton(
                        onClick = { vm.reimportLastFile() },
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Icon(Icons.Rounded.Refresh, contentDescription = "Re-import", tint = c.accent, modifier = Modifier.size(16.dp))
                    }
                }
            }
        }

        // File List Card
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(c.bgSurface)
                .border(1.dp, c.border, RoundedCornerShape(12.dp))
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(c.bgBase)
                    .padding(horizontal = 12.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("📁 File List — Imported Tables", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = c.textHead)
                    Text("Check 1 table for normal mode, or 2+ for JOIN mode.", fontSize = 10.sp, color = c.textDim)
                }
                Button(
                    onClick = {
                        if (checkedTables.isNotEmpty()) {
                            vm.selectTablesForActiveTab(checkedTables.toList(), runQuery = true)
                            vm.setMainNav(MainNavDestination.QUERY)
                            vm.setQuerySubPane(QuerySubPane.RESULTS)
                        }
                    },
                    enabled = checkedTables.isNotEmpty(),
                    colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = c.textInv),
                    shape = RoundedCornerShape(7.dp)
                ) {
                    Text(
                        if (checkedTables.size > 1) "JOIN (${checkedTables.size})" else "Use Selected ▶",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
            HorizontalDivider(color = c.border)

            // Search & Sort Controls
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                CompactInput(
                    value = state.fileListSearch,
                    onValueChange = { vm.setFileListSearch(it) },
                    placeholder = "🔍 Search tables or files…",
                    modifier = Modifier.weight(1f)
                )
                SortChip(
                    label = "Name",
                    active = state.fileListSortBy == "table",
                    asc = state.fileListSortAsc
                ) { vm.toggleFileListSort("table") }
                SortChip(
                    label = "Date",
                    active = state.fileListSortBy == "date",
                    asc = state.fileListSortAsc
                ) { vm.toggleFileListSort("date") }
            }
            HorizontalDivider(color = c.borderLight)

            if (fileItems.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        if (state.schema.isEmpty()) "No tables imported yet. Tap Browse File above!" else "No matching tables.",
                        fontSize = 12.sp,
                        color = c.textDim
                    )
                }
            } else {
                LazyColumn(modifier = Modifier.fillMaxSize()) {
                    items(fileItems, key = { it.table }) { item ->
                        val isChecked = item.table in checkedTables
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(if (isChecked) c.accentBg.copy(alpha = 0.45f) else c.bgSurface)
                                .clickable {
                                    checkedTables = if (isChecked) checkedTables - item.table else checkedTables + item.table
                                }
                                .padding(horizontal = 8.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Checkbox(
                                checked = isChecked,
                                onCheckedChange = {
                                    checkedTables = if (it) checkedTables + item.table else checkedTables - item.table
                                }
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = item.table,
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.5.sp,
                                    color = c.textHead,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${item.filename}  •  ${item.rows} rows · ${item.cols} cols",
                                    fontSize = 10.5.sp,
                                    color = c.textMid,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = item.importedAt,
                                    fontSize = 9.5.sp,
                                    color = c.textDim
                                )
                            }
                            if (item.isCsv) {
                                IconButton(
                                    onClick = { vm.openCsvEditorForTable(item.table) },
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Icon(Icons.Rounded.Edit, contentDescription = "Edit CSV", tint = c.accent, modifier = Modifier.size(17.dp))
                                }
                            }
                            TextButton(
                                onClick = {
                                    vm.selectSingleTable(item.table, runQuery = true)
                                    vm.setMainNav(MainNavDestination.QUERY)
                                    vm.setQuerySubPane(QuerySubPane.RESULTS)
                                }
                            ) {
                                Text("Use", color = c.accent, fontWeight = FontWeight.Bold, fontSize = 11.5.sp)
                            }
                            IconButton(
                                onClick = { dropConfirmTable = item.table },
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Drop table", tint = c.danger, modifier = Modifier.size(17.dp))
                            }
                        }
                        HorizontalDivider(color = c.borderLight)
                    }
                }
            }
        }
    }

    if (showNewCsvDialog) {
        NewCsvNameDialog(
            onDismiss = { showNewCsvDialog = false },
            onConfirm = { name ->
                showNewCsvDialog = false
                onCreateNewCsv(name)
            }
        )
    }

    dropConfirmTable?.let { tbl ->
        AlertDialog(
            onDismissRequest = { dropConfirmTable = null },
            containerColor = c.bgSurface,
            title = { Text("Delete Table?", fontWeight = FontWeight.Bold, color = c.textHead) },
            text = { Text("Delete table \"$tbl\" and all its rows permanently?", color = c.textBody, fontSize = 12.5.sp) },
            confirmButton = {
                Button(
                    onClick = {
                        vm.dropTable(tbl)
                        dropConfirmTable = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = c.danger, contentColor = androidx.compose.ui.graphics.Color.White)
                ) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { dropConfirmTable = null }) { Text("Cancel", color = c.textMid) }
            }
        )
    }

    state.importPreview?.let { preview ->
        ImportPreviewModal(
            preview = preview,
            onDismiss = { vm.dismissImportPreview() },
            onRePreview = { hdr1Based, sheetIdx -> vm.rePreviewImport(hdr1Based, sheetIdx) },
            onConfirm = { overwrite, customTableName -> vm.confirmImport(overwrite, customTableName) }
        )
    }
}

private data class FileRowItem(
    val table: String,
    val filename: String,
    val importedAt: String,
    val rows: Long,
    val cols: Int,
    val isCsv: Boolean
)

@Composable
private fun SortChip(label: String, active: Boolean, asc: Boolean, onClick: () -> Unit) {
    val c = LocalQueriiColors.current
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(if (active) c.accentBg else c.bgMuted)
            .border(1.dp, if (active) c.accent else c.border, RoundedCornerShape(6.dp))
            .clickable { onClick() }
            .padding(horizontal = 8.dp, vertical = 6.dp)
    ) {
        val arrow = if (!active) "↕" else if (asc) "▲" else "▼"
        Text("$label $arrow", fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold, color = if (active) c.accent else c.textMid)
    }
}

@Composable
fun ImportPreviewModal(
    preview: ImportPreview,
    onDismiss: () -> Unit,
    onRePreview: (headerRow1Based: Int, sheetIndex: Int) -> Unit,
    onConfirm: (overwrite: Boolean, customTableName: String) -> Unit
) {
    val c = LocalQueriiColors.current
    var headerRowText by remember(preview.headerRowIndex) { mutableStateOf((preview.headerRowIndex + 1).toString()) }
    var tableName by remember(preview.filename) { mutableStateOf(SchemaUtils.sanitiseTableName(preview.filename)) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .heightIn(max = 680.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(c.bgSurface)
                .border(1.dp, c.border, RoundedCornerShape(14.dp))
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(c.bgBase)
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Import Preview", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = c.textHead)
                Text("✕", fontSize = 16.sp, color = c.textMid, modifier = Modifier.clickable { onDismiss() }.padding(4.dp))
            }
            HorizontalDivider(color = c.border)

            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(preview.filename, fontWeight = FontWeight.Bold, fontSize = 13.5.sp, color = c.textHead)
                Text("${preview.rowCount} data rows · ${preview.columns.size} columns detected", fontSize = 11.sp, color = c.textDim)

                if (preview.sheetNames.size > 1) {
                    Text("SHEET / TABLE IN FILE", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = c.textDim)
                    ScrollableTabRow(
                        selectedTabIndex = preview.selectedSheetIndex.coerceIn(0, preview.sheetNames.lastIndex),
                        containerColor = c.bgMuted,
                        edgePadding = 4.dp
                    ) {
                        preview.sheetNames.forEachIndexed { idx, sName ->
                            Tab(
                                selected = idx == preview.selectedSheetIndex,
                                onClick = {
                                    onRePreview(headerRowText.toIntOrNull() ?: 1, idx)
                                },
                                text = { Text(sName, fontSize = 11.sp, maxLines = 1) }
                            )
                        }
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Bottom) {
                    Column(modifier = Modifier.weight(0.45f)) {
                        Text("Header row", fontSize = 10.sp, color = c.textDim)
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                            OutlinedTextField(
                                value = headerRowText,
                                onValueChange = { headerRowText = it.filter { ch -> ch.isDigit() } },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                modifier = Modifier.width(68.dp)
                            )
                            OutlinedButton(
                                onClick = { onRePreview((headerRowText.toIntOrNull() ?: 1).coerceAtLeast(1), preview.selectedSheetIndex) }
                            ) {
                                Text("Re-detect", fontSize = 10.5.sp, color = c.accent)
                            }
                        }
                    }
                    Column(modifier = Modifier.weight(0.55f)) {
                        Text("Table name (SQL)", fontSize = 10.sp, color = c.textDim)
                        OutlinedTextField(
                            value = tableName,
                            onValueChange = { tableName = it },
                            singleLine = true,
                            textStyle = androidx.compose.ui.text.TextStyle(fontFamily = FontFamily.Monospace, fontSize = 12.sp),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }

                Text("DETECTED SCHEMA", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = c.textDim)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .border(1.dp, c.border, RoundedCornerShape(8.dp))
                ) {
                    preview.columns.forEachIndexed { idx, col ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(if (idx % 2 == 1) c.tableRowAlt else c.bgSurface)
                                .padding(horizontal = 10.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text("${idx + 1}", fontSize = 10.sp, color = c.textDim, modifier = Modifier.width(20.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(col.sqliteName, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = 11.5.sp, color = c.textHead)
                                Text("Raw: ${col.rawName} · ${col.samples.take(2).joinToString(", ")}", fontSize = 10.sp, color = c.textDim, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            TypeBadge(col.sqlType)
                        }
                        if (idx < preview.columns.lastIndex) HorizontalDivider(color = c.borderLight)
                    }
                }

                if (preview.sampleRows.isNotEmpty()) {
                    Text("SAMPLE ROWS (FIRST ${preview.sampleRows.size})", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = c.textDim)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .clip(RoundedCornerShape(8.dp))
                            .border(1.dp, c.border, RoundedCornerShape(8.dp))
                    ) {
                        Row(modifier = Modifier.background(c.bgMuted).padding(6.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            preview.columns.forEach { col ->
                                Text(col.sqliteName, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = 10.5.sp, color = c.textHead, modifier = Modifier.width(96.dp), maxLines = 1)
                            }
                        }
                        preview.sampleRows.forEach { row ->
                            HorizontalDivider(color = c.borderLight)
                            Row(modifier = Modifier.padding(6.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                preview.columns.indices.forEach { ci ->
                                    Text(row.getOrElse(ci) { "" }, fontSize = 10.5.sp, color = c.textBody, modifier = Modifier.width(96.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                }

                if (preview.warnings.isNotEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(6.dp))
                            .background(c.dangerBg)
                            .border(1.dp, c.danger, RoundedCornerShape(6.dp))
                            .padding(8.dp)
                    ) {
                        Text(preview.warnings.joinToString("\n"), fontSize = 11.sp, color = c.danger)
                    }
                }

                if (preview.alreadyExists) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(6.dp))
                            .background(c.warnBg)
                            .border(1.dp, c.warn, RoundedCornerShape(6.dp))
                            .padding(8.dp)
                    ) {
                        Text("⚠ A table named '$tableName' already exists. Choose Overwrite to replace it or Append rows.", fontSize = 11.sp, color = c.warn)
                    }
                }
            }

            HorizontalDivider(color = c.border)
            Row(
                modifier = Modifier.fillMaxWidth().background(c.bgBase).padding(12.dp),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(onClick = onDismiss) { Text("Cancel", color = c.textMid) }
                if (preview.alreadyExists) {
                    OutlinedButton(onClick = { onConfirm(false, tableName) }) { Text("Append", fontSize = 12.sp, color = c.textHead) }
                    Spacer(Modifier.width(6.dp))
                    Button(
                        onClick = { onConfirm(true, tableName) },
                        colors = ButtonDefaults.buttonColors(containerColor = c.warn, contentColor = androidx.compose.ui.graphics.Color.Black)
                    ) { Text("Overwrite", fontSize = 12.sp, fontWeight = FontWeight.Bold) }
                } else {
                    Button(
                        onClick = { onConfirm(false, tableName) },
                        colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = c.textInv)
                    ) { Text("Import ▶", fontSize = 12.sp, fontWeight = FontWeight.Bold) }
                }
            }
        }
    }
}

@Composable
fun TypeBadge(sqlType: String) {
    val c = LocalQueriiColors.current
    val upper = sqlType.uppercase()
    val (bg, fg) = when (upper) {
        "INTEGER" -> c.accentBg to c.accent
        "REAL", "NUMERIC", "FLOAT" -> c.purple.copy(alpha = 0.16f) to c.purple
        "DATE", "TIME" -> c.okBg to c.ok
        else -> c.bgMuted to c.textMid
    }
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(4.dp))
            .background(bg)
            .padding(horizontal = 6.dp, vertical = 2.dp)
    ) {
        Text(upper, fontFamily = FontFamily.Monospace, fontSize = 9.5.sp, fontWeight = FontWeight.Bold, color = fg)
    }
}
