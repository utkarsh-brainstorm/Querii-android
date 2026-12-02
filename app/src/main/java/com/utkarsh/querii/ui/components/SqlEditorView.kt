package com.utkarsh.querii.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Schema
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.utkarsh.querii.core.QueryBuilder
import com.utkarsh.querii.model.TableSchema
import com.utkarsh.querii.model.WorkspaceTabState
import com.utkarsh.querii.ui.QueriiUiState
import com.utkarsh.querii.ui.QueriiViewModel
import com.utkarsh.querii.ui.theme.LocalQueriiColors

@Composable
fun SqlEditorPanel(
    tab: WorkspaceTabState,
    state: QueriiUiState,
    vm: QueriiViewModel,
    pane: String = "primary",
    compactMode: Boolean = false,
    onRunClicked: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val c = LocalQueriiColors.current
    var showSchemaStrip by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(c.bgSurface)
            .border(1.dp, c.border, RoundedCornerShape(12.dp))
    ) {
        // Toolbar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(c.bgBase)
                .padding(horizontal = 10.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Text(
                text = if (pane == "secondary") "SQL B" else "SQL",
                fontWeight = FontWeight.Bold,
                fontSize = 13.sp,
                color = c.textHead
            )
            Spacer(Modifier.weight(1f))

            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (pane == "primary") {
                    SqlToolBtn("📝 Templates") { vm.setShowTemplatesModal(true) }
                    SqlToolBtn("💡 Explain") { vm.explainSql() }
                    SqlToolBtn(
                        label = "📋 Schema",
                        active = showSchemaStrip
                    ) { showSchemaStrip = !showSchemaStrip }
                }
                SqlToolBtn("Clear") { vm.clearSql(tab.id) }
                Button(
                    onClick = {
                        vm.runSql(pane = pane, switchToResults = false)
                        onRunClicked()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = c.textInv),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                    shape = RoundedCornerShape(7.dp),
                    modifier = Modifier.height(30.dp)
                ) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(3.dp))
                    Text("Run", fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
        HorizontalDivider(color = c.border)

        // Collapsible Quick Schema Reference Strip
        AnimatedVisibility(
            visible = showSchemaStrip && pane == "primary",
            enter = expandVertically(),
            exit = shrinkVertically()
        ) {
            SchemaQuickInsertStrip(
                schema = state.schema,
                activeTable = tab.activeTable,
                onInsertCol = { vm.insertColumnIntoSql(it) },
                onClose = { showSchemaStrip = false }
            )
        }

        // Line-Numbered Code Editor
        val lineCount = remember(tab.sql) { maxOf(1, tab.sql.count { it == '\n' } + 1) }
        val lineNumbers = remember(lineCount) { (1..lineCount).joinToString("\n") }
        val vScroll = rememberScrollState()

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .then(if (compactMode) Modifier.height(120.dp) else Modifier.weight(1f).heightIn(min = 140.dp))
                .background(c.bgSurface)
                .verticalScroll(vScroll)
        ) {
            Box(
                modifier = Modifier
                    .width(36.dp)
                    .fillMaxHeight()
                    .background(c.bgMuted)
                    .padding(vertical = 8.dp, horizontal = 4.dp)
            ) {
                Text(
                    text = lineNumbers,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.5.sp,
                    lineHeight = 18.sp,
                    color = c.textDim,
                    textAlign = TextAlign.End,
                    modifier = Modifier.fillMaxWidth()
                )
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 10.dp, vertical = 8.dp)
            ) {
                if (tab.sql.isEmpty()) {
                    Text(
                        text = "-- Write SQL (SELECT, WITH, INSERT, UPDATE, DELETE, CREATE, ALTER)…",
                        fontFamily = FontFamily.Monospace,
                        fontSize = 12.sp,
                        color = c.textDim
                    )
                }
                BasicTextField(
                    value = tab.sql,
                    onValueChange = { vm.updateSqlText(tab.id, it) },
                    textStyle = TextStyle(
                        fontFamily = FontFamily.Monospace,
                        fontSize = 12.sp,
                        lineHeight = 18.sp,
                        color = c.textHead
                    ),
                    cursorBrush = SolidColor(c.accent),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        // SQL Explainer Card
        AnimatedVisibility(
            visible = state.showExplainer && pane == "primary",
            enter = expandVertically(),
            exit = shrinkVertically()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(c.accentBg.copy(alpha = 0.45f))
                    .border(1.dp, c.borderLight)
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        Icon(Icons.Rounded.Lightbulb, contentDescription = null, tint = c.accent, modifier = Modifier.size(16.dp))
                        Text("SQL Explainer", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = c.textHead)
                    }
                    Icon(
                        Icons.Rounded.Close,
                        contentDescription = "Close Explainer",
                        tint = c.textDim,
                        modifier = Modifier.size(16.dp).clickable { vm.closeExplainer() }
                    )
                }
                if (state.explainerItems.isEmpty()) {
                    Text("Could not break down this statement. Try a SELECT/WITH/DML query.", fontSize = 11.sp, color = c.textDim)
                } else {
                    state.explainerItems.forEach { item ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Text(item.icon, fontSize = 12.sp)
                            Column {
                                Text(item.label, fontWeight = FontWeight.SemiBold, fontSize = 11.sp, color = c.textHead)
                                Text(item.detail, fontFamily = FontFamily.Monospace, fontSize = 10.5.sp, color = c.textMid)
                            }
                        }
                    }
                }
            }
        }

        // Status footer
        HorizontalDivider(color = c.border)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(c.bgBase)
                .padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = tab.sqlStatus.ifBlank { "Ready · SQLite 3.49 WAL" },
                fontFamily = FontFamily.Monospace,
                fontSize = 10.5.sp,
                color = if (tab.sqlStatus.startsWith("⚠")) c.danger else c.textDim,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }

    if (state.showTemplatesModal && pane == "primary") {
        SqlTemplatesModal(
            tab = tab,
            onDismiss = { vm.setShowTemplatesModal(false) },
            onSelectTemplate = { vm.applySqlTemplate(it) }
        )
    }
}

@Composable
private fun SqlToolBtn(
    label: String,
    active: Boolean = false,
    onClick: () -> Unit
) {
    val c = LocalQueriiColors.current
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(if (active) c.accentBg else c.bgSurface)
            .border(1.dp, if (active) c.accent else c.border, RoundedCornerShape(6.dp))
            .clickable { onClick() }
            .padding(horizontal = 8.dp, vertical = 5.dp)
    ) {
        Text(
            text = label,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            color = if (active) c.accent else c.textBody,
            maxLines = 1
        )
    }
}

@Composable
private fun SchemaQuickInsertStrip(
    schema: List<TableSchema>,
    activeTable: String,
    onInsertCol: (String) -> Unit,
    onClose: () -> Unit
) {
    val c = LocalQueriiColors.current
    val ordered = remember(schema, activeTable) {
        schema.sortedByDescending { it.table == activeTable }
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(c.bgMuted)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Icon(Icons.Rounded.Schema, contentDescription = null, tint = c.accent, modifier = Modifier.size(14.dp))
                Text("Tap a column to insert into SQL:", fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold, color = c.textMid)
            }
            Icon(Icons.Rounded.Close, contentDescription = null, tint = c.textDim, modifier = Modifier.size(15.dp).clickable { onClose() })
        }
        ordered.take(4).forEach { tbl ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(5.dp))
                        .background(c.accentBg)
                        .clickable { onInsertCol(tbl.table) }
                        .padding(horizontal = 6.dp, vertical = 3.dp)
                ) {
                    Text(tbl.table, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = 10.5.sp, color = c.accent)
                }
                tbl.columns.filter { !it.name.startsWith("_") }.forEach { col ->
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(5.dp))
                            .background(c.bgSurface)
                            .border(1.dp, c.border, RoundedCornerShape(5.dp))
                            .clickable { onInsertCol(col.name) }
                            .padding(horizontal = 6.dp, vertical = 3.dp)
                    ) {
                        Text("${col.name}:${col.type}", fontFamily = FontFamily.Monospace, fontSize = 10.sp, color = c.textBody)
                    }
                }
            }
        }
    }
}

@Composable
fun SqlTemplatesModal(
    tab: WorkspaceTabState,
    onDismiss: () -> Unit,
    onSelectTemplate: (String) -> Unit
) {
    val c = LocalQueriiColors.current
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = c.bgSurface,
        title = { Text("📝 SQL Templates", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = c.textHead) },
        text = {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 160.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.heightIn(max = 420.dp)
            ) {
                items(QueryBuilder.SQL_TEMPLATES) { tmpl ->
                    val preview = QueryBuilder.applyTemplateTableNames(tmpl.sql, tab.activeTable, tab.selectedTables, tab.tableColumns)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(9.dp))
                            .background(c.bgMuted)
                            .border(1.dp, c.border, RoundedCornerShape(9.dp))
                            .clickable { onSelectTemplate(tmpl.sql) }
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(tmpl.icon, fontSize = 18.sp)
                        Text(tmpl.title, fontWeight = FontWeight.Bold, fontSize = 12.sp, color = c.textHead)
                        Text(
                            preview.take(75) + if (preview.length > 75) "…" else "",
                            fontFamily = FontFamily.Monospace,
                            fontSize = 9.5.sp,
                            color = c.textDim,
                            lineHeight = 13.sp,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close", color = c.textMid) }
        }
    )
}
