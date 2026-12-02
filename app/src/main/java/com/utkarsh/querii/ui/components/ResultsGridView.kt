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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.utkarsh.querii.model.QueryExecutionResult
import com.utkarsh.querii.model.WorkspaceTabState
import com.utkarsh.querii.ui.QueriiUiState
import com.utkarsh.querii.ui.QueriiViewModel
import com.utkarsh.querii.ui.theme.LocalQueriiColors
import kotlin.math.ceil
import kotlin.math.max

private const val GRID_PAGE_SIZE = 200

@Composable
fun ResultsGridPanel(
    tab: WorkspaceTabState,
    state: QueriiUiState,
    vm: QueriiViewModel,
    pane: String = "primary",
    modifier: Modifier = Modifier
) {
    val c = LocalQueriiColors.current
    val result: QueryExecutionResult? = state.tabResults[tab.id]
    val sortPair = state.sortColumnByTab[tab.id]
    var showSearchBar by remember { mutableStateOf(false) }
    var inspectedCell by remember { mutableStateOf<Triple<String, String, Map<String, String?>>?>(null) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(12.dp))
            .background(c.bgSurface)
            .border(1.dp, c.border, RoundedCornerShape(12.dp))
    ) {
        // Results Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(c.bgSurface)
                .padding(horizontal = 10.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = if (pane == "secondary") "Results B" else "Results",
                fontWeight = FontWeight.Bold,
                fontSize = 13.sp,
                color = c.textHead
            )
            if (result != null && result.columns.isNotEmpty()) {
                Text(
                    text = "${result.totalCount} rows · ${result.columns.size} cols",
                    fontFamily = FontFamily.Monospace,
                    fontSize = 10.5.sp,
                    color = c.textDim
                )
            }
            Spacer(Modifier.weight(1f))

            val hasData = result != null && result.columns.isNotEmpty() && result.rows.isNotEmpty()
            if (hasData && pane == "primary") {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(if (showSearchBar) c.accentBg else c.bgMuted)
                        .clickable { showSearchBar = !showSearchBar }
                        .padding(6.dp)
                ) {
                    Icon(Icons.Rounded.Search, contentDescription = "Search Grid", tint = if (showSearchBar) c.accent else c.textBody, modifier = Modifier.size(15.dp))
                }
            }
            ActionMiniBtn("CSV", Icons.Rounded.Download, enabled = hasData) { vm.exportResultsCsv(tab.id) }
            ActionMiniBtn("Copy", Icons.Rounded.ContentCopy, enabled = hasData) { vm.copyResultsCsv(tab.id) }
            if (pane == "primary") {
                ActionMiniBtn("PDF", Icons.Rounded.PictureAsPdf, enabled = hasData) { vm.openPdfExportModal() }
            }
        }

        AnimatedVisibility(visible = state.isRunningQuery) {
            LinearProgressIndicator(
                color = c.accent,
                trackColor = c.bgMuted,
                modifier = Modifier.fillMaxWidth().height(2.dp)
            )
        }

        // Global In-Memory Search & Column Name Filter Bar
        AnimatedVisibility(visible = showSearchBar && pane == "primary" && result != null && result.rows.isNotEmpty()) {
            val rows = result?.rows ?: emptyList()
            val visibleCols = remember(result?.columns, state.colFilterTerm) {
                val cols = result?.columns ?: emptyList()
                if (state.colFilterTerm.isBlank()) cols
                else cols.filter { it.contains(state.colFilterTerm, ignoreCase = true) }
            }
            val matchingRowIndices = remember(rows, visibleCols, state.rowSearchTerm) {
                if (state.rowSearchTerm.isBlank()) emptyList()
                else {
                    val needle = state.rowSearchTerm
                    rows.mapIndexedNotNull { idx, row ->
                        if (visibleCols.any { col -> (row[col] ?: "").contains(needle, ignoreCase = true) }) idx else null
                    }
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(c.bgMuted)
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    CompactInput(
                        value = state.rowSearchTerm,
                        onValueChange = { vm.setRowSearchTerm(it) },
                        placeholder = "🔍 Global Search…",
                        modifier = Modifier.weight(1f)
                    )
                    if (state.rowSearchTerm.isNotBlank()) {
                        val badge = if (matchingRowIndices.isEmpty()) "0"
                        else "${(state.currentRowMatchIdx % matchingRowIndices.size) + 1}/${matchingRowIndices.size}"
                        Text(badge, fontFamily = FontFamily.Monospace, fontSize = 10.5.sp, color = c.accent, fontWeight = FontWeight.Bold)
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(c.accent)
                                .clickable(enabled = matchingRowIndices.isNotEmpty()) {
                                    vm.cycleNextRowMatch(matchingRowIndices.size)
                                    val targetRow = matchingRowIndices[(state.currentRowMatchIdx + 1) % matchingRowIndices.size]
                                    vm.setTabPage(tab.id, targetRow / GRID_PAGE_SIZE)
                                }
                                .padding(horizontal = 8.dp, vertical = 6.dp)
                        ) {
                            Text("Next", fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = c.textInv)
                        }
                    }
                }
                if ((result?.columns?.size ?: 0) > 6) {
                    CompactInput(
                        value = state.colFilterTerm,
                        onValueChange = { vm.setColFilterTerm(it) },
                        placeholder = "Filter columns by name…",
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
        HorizontalDivider(color = c.border)

        // Body
        when {
            result == null -> {
                EmptyResultsPlaceholder(modifier = Modifier.weight(1f))
            }
            result.columns.isEmpty() && result.isMutation -> {
                MutationSuccessCard(
                    message = result.message,
                    createdTable = result.targetTable,
                    onQuickQuery = { tbl ->
                        val sql = "SELECT * FROM \"${tbl.replace("\"", "\"\"")}\" LIMIT 100"
                        vm.updateSqlText(tab.id, sql)
                        vm.runSql(pane = pane)
                    },
                    modifier = Modifier.weight(1f)
                )
            }
            result.columns.isEmpty() || result.rows.isEmpty() -> {
                EmptyResultsPlaceholder(
                    title = if (result.columns.isNotEmpty()) "0 matching rows" else "No results yet",
                    subtitle = if (result.columns.isNotEmpty()) "Query returned zero rows" else "Import a file, then search or run a query",
                    modifier = Modifier.weight(1f)
                )
            }
            else -> {
                val allCols = result.columns
                val visibleCols = remember(allCols, state.colFilterTerm) {
                    if (state.colFilterTerm.isBlank() || pane != "primary") allCols
                    else allCols.filter { it.contains(state.colFilterTerm, ignoreCase = true) }
                }.ifEmpty { allCols }

                val totalRows = result.rows.size
                val totalPages = max(1, ceil(totalRows / GRID_PAGE_SIZE.toDouble()).toInt())
                val safePage = tab.currentPage.coerceIn(0, totalPages - 1)
                val startIdx = safePage * GRID_PAGE_SIZE
                val endIdx = minOf(totalRows, startIdx + GRID_PAGE_SIZE)
                val pageRows = remember(result.rows, startIdx, endIdx) {
                    result.rows.subList(startIdx, endIdx)
                }

                // Compute clean proportional column widths in dp based on header + first 40 rows
                val colWidthsDp: List<Dp> = remember(visibleCols, pageRows) {
                    visibleCols.map { col ->
                        var maxLen = col.length
                        for (i in 0 until minOf(40, pageRows.size)) {
                            val len = pageRows[i][col]?.length ?: 1
                            if (len > maxLen) maxLen = len
                        }
                        (maxLen.coerceIn(6, 28) * 8 + 24).dp
                    }
                }

                // Pagination Bar
                if (totalPages > 1) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(c.bgMuted)
                            .padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            "Rows ${startIdx + 1}–$endIdx of $totalRows",
                            fontFamily = FontFamily.Monospace,
                            fontSize = 10.5.sp,
                            color = c.textMid
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                            PageNavBtn("«", enabled = safePage > 0) { vm.setTabPage(tab.id, 0) }
                            PageNavBtn("‹", enabled = safePage > 0) { vm.setTabPage(tab.id, safePage - 1) }
                            Text("${safePage + 1} / $totalPages", fontFamily = FontFamily.Monospace, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = c.textHead)
                            PageNavBtn("›", enabled = safePage < totalPages - 1) { vm.setTabPage(tab.id, safePage + 1) }
                            PageNavBtn("»", enabled = safePage < totalPages - 1) { vm.setTabPage(tab.id, totalPages - 1) }
                        }
                    }
                    HorizontalDivider(color = c.border)
                }

                // Scrollable Data Grid
                val hScroll = rememberScrollState()
                val vListState = rememberLazyListState()

                // Auto scroll to active search match
                val matchingPageIndices = remember(pageRows, visibleCols, state.rowSearchTerm) {
                    if (state.rowSearchTerm.isBlank() || pane != "primary") emptyList()
                    else pageRows.mapIndexedNotNull { idx, r ->
                        if (visibleCols.any { col -> (r[col] ?: "").contains(state.rowSearchTerm, ignoreCase = true) }) idx else null
                    }
                }
                LaunchedEffect(state.currentRowMatchIdx, matchingPageIndices) {
                    if (matchingPageIndices.isNotEmpty()) {
                        val target = matchingPageIndices[state.currentRowMatchIdx % matchingPageIndices.size]
                        vListState.animateScrollToItem(target)
                    }
                }

                Column(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    // Sticky Sortable Header
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(hScroll)
                            .background(c.bgMuted)
                    ) {
                        visibleCols.forEachIndexed { ci, colName ->
                            val isSorted = sortPair?.first == colName
                            Row(
                                modifier = Modifier
                                    .width(colWidthsDp[ci])
                                    .clickable { vm.toggleColumnSort(colName, tab.id) }
                                    .border(0.5.dp, c.borderLight)
                                    .padding(horizontal = 8.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = colName,
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 11.sp,
                                    color = if (isSorted) c.accent else c.textHead,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                if (isSorted) {
                                    Icon(
                                        imageVector = if (sortPair?.second == "ASC") Icons.Rounded.ArrowUpward else Icons.Rounded.ArrowDownward,
                                        contentDescription = null,
                                        tint = c.accent,
                                        modifier = Modifier.size(13.dp)
                                    )
                                }
                            }
                        }
                    }
                    HorizontalDivider(color = c.border, thickness = 1.dp)

                    // Virtualized Rows
                    LazyColumn(
                        state = vListState,
                        modifier = Modifier.fillMaxSize()
                    ) {
                        itemsIndexed(pageRows) { rowIdx, rowMap ->
                            val bg = if (rowIdx % 2 == 1) c.tableRowAlt else c.bgSurface
                            val isFocusedMatchRow = matchingPageIndices.isNotEmpty() &&
                                rowIdx == matchingPageIndices[state.currentRowMatchIdx % matchingPageIndices.size]

                            Row(
                                modifier = Modifier
                                    .horizontalScroll(hScroll)
                                    .background(if (isFocusedMatchRow) c.warnBg else bg)
                            ) {
                                visibleCols.forEachIndexed { ci, colName ->
                                    val rawVal = rowMap[colName]
                                    val displayTxt = rawVal ?: "NULL"
                                    val needle = if (pane == "primary") state.rowSearchTerm else ""

                                    Box(
                                        modifier = Modifier
                                            .width(colWidthsDp[ci])
                                            .border(0.5.dp, c.borderLight)
                                            .clickable { inspectedCell = Triple(colName, rawVal ?: "", rowMap) }
                                            .padding(horizontal = 8.dp, vertical = 7.dp),
                                        contentAlignment = Alignment.CenterStart
                                    ) {
                                        if (needle.isNotBlank() && rawVal != null && rawVal.contains(needle, ignoreCase = true)) {
                                            val annotated = buildAnnotatedString {
                                                var cursor = 0
                                                val lower = rawVal.lowercase()
                                                val lNeedle = needle.lowercase()
                                                while (cursor < rawVal.length) {
                                                    val hit = lower.indexOf(lNeedle, cursor)
                                                    if (hit < 0) {
                                                        append(rawVal.substring(cursor))
                                                        break
                                                    }
                                                    if (hit > cursor) append(rawVal.substring(cursor, hit))
                                                    withStyle(SpanStyle(background = Color(0xFFFDE68A), color = Color.Black, fontWeight = FontWeight.Bold)) {
                                                        append(rawVal.substring(hit, hit + needle.length))
                                                    }
                                                    cursor = hit + needle.length
                                                }
                                            }
                                            Text(annotated, fontSize = 11.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        } else {
                                            Text(
                                                text = displayTxt,
                                                fontSize = 11.5.sp,
                                                color = if (rawVal == null) c.textDim else c.textBody,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    inspectedCell?.let { (colName, cellVal, fullRow) ->
        AlertDialog(
            onDismissRequest = { inspectedCell = null },
            containerColor = c.bgSurface,
            title = {
                Text("Cell: $colName", fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = c.textHead)
            },
            text = {
                Column(
                    modifier = Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(c.bgMuted)
                            .border(1.dp, c.border, RoundedCornerShape(8.dp))
                            .padding(10.dp)
                    ) {
                        Text(
                            text = cellVal.ifEmpty { "(empty / NULL)" },
                            fontFamily = FontFamily.Monospace,
                            fontSize = 12.sp,
                            color = c.textHead
                        )
                    }
                    Text("FULL ROW", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = c.textDim)
                    fullRow.forEach { (k, v) ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(k, fontFamily = FontFamily.Monospace, fontSize = 10.5.sp, color = c.textMid, modifier = Modifier.weight(0.42f))
                            Text(v ?: "NULL", fontSize = 11.sp, color = c.textHead, modifier = Modifier.weight(0.58f))
                        }
                        HorizontalDivider(color = c.borderLight)
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        vm.copyTextToClipboard(cellVal, "Cell copied!")
                        inspectedCell = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = c.textInv)
                ) { Text("Copy Cell") }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = {
                        val rowStr = fullRow.values.joinToString("\t") { it ?: "" }
                        vm.copyTextToClipboard(rowStr, "Row copied as TSV!")
                        inspectedCell = null
                    }) { Text("Copy Row", color = c.accent) }
                    TextButton(onClick = { inspectedCell = null }) { Text("Close", color = c.textMid) }
                }
            }
        )
    }
}

@Composable
private fun ActionMiniBtn(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    enabled: Boolean,
    onClick: () -> Unit
) {
    val c = LocalQueriiColors.current
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(if (enabled) c.bgMuted else c.bgMuted.copy(alpha = 0.4f))
            .border(1.dp, c.border, RoundedCornerShape(6.dp))
            .clickable(enabled = enabled) { onClick() }
            .padding(horizontal = 7.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Icon(icon, contentDescription = label, tint = if (enabled) c.textHead else c.textDim, modifier = Modifier.size(13.dp))
        Text(label, fontSize = 10.5.sp, fontWeight = FontWeight.Medium, color = if (enabled) c.textHead else c.textDim)
    }
}

@Composable
private fun PageNavBtn(label: String, enabled: Boolean, onClick: () -> Unit) {
    val c = LocalQueriiColors.current
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(5.dp))
            .background(if (enabled) c.bgSurface else Color.Transparent)
            .border(1.dp, c.border, RoundedCornerShape(5.dp))
            .clickable(enabled = enabled) { onClick() }
            .padding(horizontal = 8.dp, vertical = 3.dp)
    ) {
        Text(label, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = if (enabled) c.textHead else c.textDim)
    }
}

@Composable
private fun EmptyResultsPlaceholder(
    title: String = "No results yet",
    subtitle: String = "Import a file, then search or run a query",
    modifier: Modifier = Modifier
) {
    val c = LocalQueriiColors.current
    Column(
        modifier = modifier.fillMaxWidth().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text("⚡", fontSize = 36.sp, color = c.textDim)
        Spacer(Modifier.height(6.dp))
        Text(title, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = c.textMid)
        Text(subtitle, fontSize = 11.5.sp, color = c.textDim)
    }
}

@Composable
private fun MutationSuccessCard(
    message: String,
    createdTable: String?,
    onQuickQuery: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val c = LocalQueriiColors.current
    Column(
        modifier = modifier.fillMaxWidth().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(CircleShape)
                .background(c.okBg)
                .border(1.5.dp, c.ok, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Rounded.Check, contentDescription = null, tint = c.ok, modifier = Modifier.size(26.dp))
        }
        Spacer(Modifier.height(12.dp))
        Text("Query Executed Successfully", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = c.textHead)
        Spacer(Modifier.height(8.dp))
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(6.dp))
                .background(c.okBg)
                .border(1.dp, c.ok, RoundedCornerShape(6.dp))
                .padding(horizontal = 12.dp, vertical = 6.dp)
        ) {
            Text(message, fontFamily = FontFamily.Monospace, fontSize = 11.5.sp, color = c.ok)
        }
        if (!createdTable.isNullOrBlank()) {
            Spacer(Modifier.height(12.dp))
            Text(
                "Table '$createdTable' is active in schema.",
                fontSize = 12.sp,
                color = c.textMid
            )
            Spacer(Modifier.height(8.dp))
            OutlinedButton(onClick = { onQuickQuery(createdTable) }) {
                Text("SELECT * FROM \"$createdTable\" LIMIT 100", fontFamily = FontFamily.Monospace, fontSize = 11.sp, color = c.accent)
            }
        }
    }
}
