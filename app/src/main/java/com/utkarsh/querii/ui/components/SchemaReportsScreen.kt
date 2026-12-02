package com.utkarsh.querii.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.utkarsh.querii.model.ColumnStats
import com.utkarsh.querii.model.TableSchema
import com.utkarsh.querii.ui.QueriiUiState
import com.utkarsh.querii.ui.QueriiViewModel
import com.utkarsh.querii.ui.theme.LocalQueriiColors

@Composable
fun SchemaReportsScreen(
    state: QueriiUiState,
    vm: QueriiViewModel,
    modifier: Modifier = Modifier
) {
    val c = LocalQueriiColors.current
    var selectedSubTab by remember { mutableIntStateOf(0) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(c.bgBase)
            .padding(10.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(c.bgSurface)
            .border(1.dp, c.border, RoundedCornerShape(12.dp))
    ) {
        TabRow(
            selectedTabIndex = selectedSubTab,
            containerColor = c.bgMuted,
            contentColor = c.accent
        ) {
            Tab(
                selected = selectedSubTab == 0,
                onClick = { selectedSubTab = 0 },
                text = { Text("Schema (${state.schema.size})", fontWeight = FontWeight.SemiBold, fontSize = 12.sp) }
            )
            Tab(
                selected = selectedSubTab == 1,
                onClick = { selectedSubTab = 1 },
                text = { Text("Saved Reports (${state.customReports.size})", fontWeight = FontWeight.SemiBold, fontSize = 12.sp) }
            )
        }

        if (selectedSubTab == 0) {
            SchemaExplorerView(state = state, vm = vm)
        } else {
            SavedReportsView(state = state, vm = vm)
        }
    }

    state.columnStatsPopup?.let { stats ->
        ColumnStatsDialog(
            stats = stats,
            onDismiss = { vm.closeColumnStats() },
            onAddToFilter = { valStr -> vm.addFilterFromStats(stats.tableName, stats.columnName, valStr) }
        )
    }

    if (state.showCustomReportModal) {
        CreateCustomReportDialog(
            schema = state.schema,
            onDismiss = { vm.openCustomReportModal(false) },
            onSave = { title, icon, sql -> vm.saveCustomReport(title, icon, sql) }
        )
    }
}

@Composable
private fun SchemaExplorerView(state: QueriiUiState, vm: QueriiViewModel) {
    val c = LocalQueriiColors.current
    val activeTab = vm.activeTab()
    var expandedTables by remember(state.schema, activeTab.activeTable) {
        mutableStateOf(setOf(activeTab.activeTable).filter { it.isNotBlank() }.toSet())
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("Tap any column to inspect stats", fontSize = 11.sp, color = c.textDim)
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(c.accentBg)
                    .clickable { vm.copyFullSchemaText() }
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(Icons.Rounded.ContentCopy, contentDescription = null, tint = c.accent, modifier = Modifier.size(13.dp))
                Text("Copy", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = c.accent)
            }
        }
        HorizontalDivider(color = c.border)

        if (state.schema.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("Import a file or run CREATE TABLE to inspect schema", fontSize = 12.sp, color = c.textDim)
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(state.schema, key = { it.table }) { tbl ->
                    val isExpanded = tbl.table in expandedTables || state.schema.size == 1
                    val isActive = tbl.table in activeTab.selectedTables
                    val userCols = tbl.columns.filter { !it.name.startsWith("_") }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(c.bgMuted.copy(alpha = 0.45f))
                            .border(1.dp, if (isActive) c.accent else c.border, RoundedCornerShape(10.dp))
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    expandedTables = if (isExpanded) expandedTables - tbl.table else expandedTables + tbl.table
                                }
                                .padding(horizontal = 10.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = if (isExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                contentDescription = null,
                                tint = c.textMid,
                                modifier = Modifier.size(18.dp)
                            )
                            Text("📋", fontSize = 13.sp)
                            Text(
                                text = tbl.table,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.5.sp,
                                color = if (isActive) c.accent else c.textHead,
                                modifier = Modifier.weight(1f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                "${tbl.rowCount} rows · ${userCols.size} cols",
                                fontSize = 10.sp,
                                color = c.textDim
                            )
                        }

                        AnimatedVisibility(visible = isExpanded) {
                            Column(modifier = Modifier.fillMaxWidth().background(c.bgSurface)) {
                                HorizontalDivider(color = c.borderLight)
                                userCols.forEach { col ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { vm.openColumnStats(tbl.table, col.name) }
                                            .padding(horizontal = 14.dp, vertical = 7.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = col.name,
                                            fontFamily = FontFamily.Monospace,
                                            fontSize = 11.5.sp,
                                            color = c.textBody,
                                            modifier = Modifier.weight(1f),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        TypeBadge(col.type)
                                    }
                                    HorizontalDivider(color = c.borderLight)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SavedReportsView(state: QueriiUiState, vm: QueriiViewModel) {
    val c = LocalQueriiColors.current
    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("One-tap SQL reports", fontSize = 11.sp, color = c.textDim)
            Button(
                onClick = { vm.openCustomReportModal(true) },
                colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = c.textInv),
                shape = RoundedCornerShape(7.dp)
            ) {
                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(15.dp))
                Spacer(Modifier.width(3.dp))
                Text("Add Report", fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }
        }
        HorizontalDivider(color = c.border)

        if (state.customReports.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("No saved reports yet.\nTap + Add Report to save a reusable SQL report.", fontSize = 12.sp, color = c.textDim)
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                itemsIndexed(state.customReports) { idx, rpt ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(c.bgMuted.copy(alpha = 0.5f))
                            .border(1.dp, c.border, RoundedCornerShape(10.dp))
                            .clickable { vm.runCustomReport(rpt) }
                            .padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(rpt.icon, fontSize = 20.sp)
                        Column(modifier = Modifier.weight(1f)) {
                            Text(rpt.title, fontWeight = FontWeight.Bold, fontSize = 13.sp, color = c.textHead)
                            Text(rpt.sql.replace('\n', ' '), fontFamily = FontFamily.Monospace, fontSize = 10.sp, color = c.textDim, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        IconButton(onClick = { vm.runCustomReport(rpt) }, modifier = Modifier.size(30.dp)) {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = "Run", tint = c.accent)
                        }
                        IconButton(onClick = { vm.deleteCustomReport(idx) }, modifier = Modifier.size(30.dp)) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete", tint = c.danger, modifier = Modifier.size(17.dp))
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ColumnStatsDialog(
    stats: ColumnStats,
    onDismiss: () -> Unit,
    onAddToFilter: (String) -> Unit
) {
    val c = LocalQueriiColors.current
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = c.bgSurface,
        title = {
            Text("📊 Column Stats: ${stats.columnName}", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = c.textHead)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StatBox("Total Rows", stats.countTotal.toString(), c.textHead, Modifier.weight(1f))
                    StatBox("Distinct", stats.countDistinct.toString(), c.accent, Modifier.weight(1f))
                    StatBox("Empty/NULL", stats.countNull.toString(), c.danger, Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Column(
                        modifier = Modifier.weight(1f).clip(RoundedCornerShape(8.dp)).background(c.bgMuted).padding(8.dp)
                    ) {
                        Text("MIN", fontSize = 9.5.sp, fontWeight = FontWeight.Bold, color = c.textDim)
                        Text(stats.minVal ?: "—", fontFamily = FontFamily.Monospace, fontSize = 11.5.sp, color = c.textHead, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Column(
                        modifier = Modifier.weight(1f).clip(RoundedCornerShape(8.dp)).background(c.bgMuted).padding(8.dp)
                    ) {
                        Text("MAX", fontSize = 9.5.sp, fontWeight = FontWeight.Bold, color = c.textDim)
                        Text(stats.maxVal ?: "—", fontFamily = FontFamily.Monospace, fontSize = 11.5.sp, color = c.textHead, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                if (stats.sampleValues.isNotEmpty()) {
                    Text("Sample values (tap to filter):", fontSize = 11.sp, color = c.textDim)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        stats.sampleValues.forEach { sample ->
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(c.accentBg)
                                    .border(1.dp, c.accent.copy(alpha = 0.4f), RoundedCornerShape(6.dp))
                                    .clickable { onAddToFilter(sample) }
                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                            ) {
                                Text(sample, fontSize = 11.sp, color = c.accent, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onAddToFilter(stats.sampleValues.firstOrNull() ?: "") },
                colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = c.textInv)
            ) { Text("Add to Filter") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Close", color = c.textMid) }
        }
    )
}

@Composable
private fun StatBox(label: String, valStr: String, color: androidx.compose.ui.graphics.Color, modifier: Modifier = Modifier) {
    val c = LocalQueriiColors.current
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(c.bgMuted)
            .padding(vertical = 10.dp, horizontal = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(valStr, fontWeight = FontWeight.Bold, fontSize = 16.sp, color = color)
        Text(label, fontSize = 9.5.sp, color = c.textDim)
    }
}

@Composable
private fun CreateCustomReportDialog(
    schema: List<TableSchema>,
    onDismiss: () -> Unit,
    onSave: (title: String, icon: String, sql: String) -> Unit
) {
    val c = LocalQueriiColors.current
    var title by remember { mutableStateOf("") }
    var icon by remember { mutableStateOf("📌") }
    var sql by remember {
        mutableStateOf(
            schema.firstOrNull()?.let { "SELECT *\nFROM \"${it.table}\"\nLIMIT 100" } ?: "SELECT *\nFROM my_table\nLIMIT 100"
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = c.bgSurface,
        title = { Text("Create Saved Report", fontWeight = FontWeight.Bold, color = c.textHead) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it },
                        label = { Text("Report Title") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = icon,
                        onValueChange = { icon = it.take(2) },
                        label = { Text("Icon") },
                        singleLine = true,
                        modifier = Modifier.width(68.dp)
                    )
                }
                OutlinedTextField(
                    value = sql,
                    onValueChange = { sql = it },
                    label = { Text("SQL Query") },
                    textStyle = androidx.compose.ui.text.TextStyle(fontFamily = FontFamily.Monospace, fontSize = 11.5.sp),
                    minLines = 5,
                    maxLines = 8,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(title, icon, sql) },
                colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = c.textInv)
            ) { Text("Save Report") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel", color = c.textMid) }
        }
    )
}
