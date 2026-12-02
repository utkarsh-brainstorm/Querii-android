package com.utkarsh.querii.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.utkarsh.querii.core.SchemaUtils
import com.utkarsh.querii.model.ColumnMeta
import com.utkarsh.querii.model.FilterNode
import com.utkarsh.querii.model.GroupByPill
import com.utkarsh.querii.model.SelectPill
import com.utkarsh.querii.model.TableSchema
import com.utkarsh.querii.model.WorkspaceTabState
import com.utkarsh.querii.ui.QueriiViewModel
import com.utkarsh.querii.ui.theme.LocalQueriiColors

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FilterBuilderPanel(
    tab: WorkspaceTabState,
    allSchemas: List<TableSchema>,
    vm: QueriiViewModel,
    onAfterSearch: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val c = LocalQueriiColors.current
    var showTablePicker by remember { mutableStateOf(false) }
    var colSearchFilter by remember { mutableStateOf("") }
    var aggExpanded by remember { mutableStateOf(false) }
    var showSelectColPicker by remember { mutableStateOf(false) }
    var showGroupByPicker by remember { mutableStateOf(false) }

    val filteredColumns = remember(tab.tableColumns, colSearchFilter) {
        if (colSearchFilter.isBlank()) tab.tableColumns
        else tab.tableColumns.filter { it.name.contains(colSearchFilter, ignoreCase = true) }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(c.bgSurface)
    ) {
        // Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(c.bgBase)
                .padding(horizontal = 12.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("Search & Filter", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = c.textHead)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "+ Condition",
                    color = c.accent,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .clickable { vm.addTopLevelCondition() }
                        .padding(horizontal = 6.dp, vertical = 3.dp)
                )
                Text("|", color = c.textDim, fontSize = 11.sp)
                Text(
                    text = "+ Group",
                    color = c.accent,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .clickable { vm.addTopFilterGroup() }
                        .padding(horizontal = 6.dp, vertical = 3.dp)
                )
            }
        }
        HorizontalDivider(color = c.border)

        // Table selector (Single + Multi-table JOIN mode)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(c.bgMuted)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text("TABLE", fontSize = 10.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, color = c.textDim)
            Row(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(7.dp))
                    .background(c.bgSurface)
                    .border(1.dp, c.border, RoundedCornerShape(7.dp))
                    .clickable { showTablePicker = true }
                    .padding(horizontal = 10.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                val label = when {
                    tab.selectedTables.size > 1 -> "${tab.selectedTables.joinToString(" ⋈ ")} (JOIN)"
                    tab.activeTable.isNotBlank() -> "${tab.activeTable} (${tab.tableColumns.size} cols)"
                    else -> "— no tables yet —"
                }
                Text(
                    text = label,
                    color = c.textHead,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Icon(Icons.Rounded.ArrowDropDown, contentDescription = null, tint = c.textMid, modifier = Modifier.size(18.dp))
            }
            if (tab.activeTable.isNotBlank() && tab.selectedTables.size <= 1) {
                IconButton(
                    onClick = { vm.dropTable(tab.activeTable) },
                    modifier = Modifier.size(28.dp)
                ) {
                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete table", tint = c.danger, modifier = Modifier.size(17.dp))
                }
            }
        }
        HorizontalDivider(color = c.border)

        // JOIN MODE Bar
        AnimatedVisibility(visible = tab.selectedTables.size > 1) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(c.bgMuted)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("⋈ JOIN MODE", color = c.purple, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        Text(
                            tab.selectedTables.joinToString(" ⋈ "),
                            color = c.textDim,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 10.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Text(
                        "✕ Exit",
                        color = c.danger,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.clickable { vm.exitJoinMode() }
                    )
                }

                tab.joinClauses.forEach { jc ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text("${jc.table1}.", fontSize = 10.sp, fontFamily = FontFamily.Monospace, color = c.textDim)
                        CompactInput(
                            value = jc.col1,
                            onValueChange = { vm.updateJoinClause(jc.id, col1 = it) },
                            placeholder = "col1",
                            modifier = Modifier.weight(1f)
                        )
                        Text("=", color = c.accent, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        Text("${jc.table2}.", fontSize = 10.sp, fontFamily = FontFamily.Monospace, color = c.textDim)
                        CompactInput(
                            value = jc.col2,
                            onValueChange = { vm.updateJoinClause(jc.id, col2 = it) },
                            placeholder = "col2",
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = { vm.removeJoinClause(jc.id) }, modifier = Modifier.size(22.dp)) {
                            Icon(Icons.Rounded.Close, contentDescription = "Remove join", tint = c.danger, modifier = Modifier.size(14.dp))
                        }
                    }
                }
                Text(
                    "+ Add join condition",
                    color = c.accent,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.clickable { vm.addJoinClause() }
                )
            }
        }

        // Scrollable Filter Groups + Aggregate Section
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(10.dp)
                .animateContentSize(spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessMediumLow)),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (tab.tableColumns.size > 6) {
                CompactInput(
                    value = colSearchFilter,
                    onValueChange = { colSearchFilter = it },
                    placeholder = "🔍 Search columns…",
                    modifier = Modifier.fillMaxWidth()
                )
            }

            if (tab.filterGroups.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(c.bgMuted.copy(alpha = 0.6f))
                        .border(1.dp, c.borderLight, RoundedCornerShape(10.dp))
                        .padding(18.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (tab.activeTable.isBlank()) "Import or select a table to build visual filters"
                        else "Tap + Condition or + Group above to filter rows visually",
                        fontSize = 11.5.sp,
                        color = c.textDim
                    )
                }
            } else {
                tab.filterGroups.forEachIndexed { idx, group ->
                    FilterGroupCard(
                        group = group,
                        index = idx,
                        isTopLevel = true,
                        columns = filteredColumns.ifEmpty { tab.tableColumns },
                        isMultiTable = tab.selectedTables.size > 1,
                        vm = vm
                    )
                }
            }

            // Aggregate & Group Collapsible Card
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(c.bgMuted)
                    .border(1.dp, c.border, RoundedCornerShape(10.dp))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { aggExpanded = !aggExpanded }
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("📊 Aggregate & Group", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = c.textHead)
                    Icon(
                        imageVector = if (aggExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                        contentDescription = null,
                        tint = c.textDim,
                        modifier = Modifier.size(18.dp)
                    )
                }

                AnimatedVisibility(
                    visible = aggExpanded,
                    enter = expandVertically(),
                    exit = shrinkVertically()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 12.dp, end = 12.dp, bottom = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        // SELECT columns / aggregates
                        Text("SELECT COLUMNS", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = c.textDim)
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            tab.selectPills.forEachIndexed { idx, pill ->
                                Row(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(if (pill.isAgg) c.accentBg else c.bgSurface)
                                        .border(1.dp, if (pill.isAgg) c.accent else c.border, RoundedCornerShape(999.dp))
                                        .padding(horizontal = 8.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(pill.label, fontSize = 11.sp, color = if (pill.isAgg) c.accent else c.textHead, fontFamily = FontFamily.Monospace)
                                    Icon(
                                        Icons.Rounded.Close,
                                        contentDescription = "Remove",
                                        tint = c.textDim,
                                        modifier = Modifier.size(13.dp).clickable { vm.removeSelectPill(idx) }
                                    )
                                }
                            }
                        }
                        Box {
                            OutlinedButton(
                                onClick = { showSelectColPicker = true },
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(7.dp)
                            ) {
                                Text("+ Add column or aggregate…", fontSize = 11.5.sp, color = c.textBody)
                            }
                            DropdownMenu(
                                expanded = showSelectColPicker,
                                onDismissRequest = { showSelectColPicker = false },
                                modifier = Modifier.background(c.bgSurface).heightIn(max = 320.dp)
                            ) {
                                DropdownMenuItem(
                                    text = { Text("COUNT(*)", fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, color = c.accent) },
                                    onClick = {
                                        vm.addSelectPill(SelectPill("COUNT(*)", "COUNT(*)", isAgg = true))
                                        showSelectColPicker = false
                                    }
                                )
                                tab.tableColumns.forEach { col ->
                                    DropdownMenuItem(
                                        text = { Text(col.name, fontFamily = FontFamily.Monospace, color = c.textHead) },
                                        onClick = {
                                            vm.addSelectPill(SelectPill(SchemaUtils.quoteId(col.name), col.name, isAgg = false))
                                            showSelectColPicker = false
                                        }
                                    )
                                }
                                HorizontalDivider(color = c.border)
                                listOf("SUM", "AVG", "MIN", "MAX").forEach { fn ->
                                    tab.tableColumns.forEach { col ->
                                        val lbl = "$fn(${col.name})"
                                        val expr = "$fn(${SchemaUtils.quoteId(col.name)})"
                                        DropdownMenuItem(
                                            text = { Text(lbl, fontFamily = FontFamily.Monospace, fontSize = 12.sp, color = c.accent) },
                                            onClick = {
                                                vm.addSelectPill(SelectPill(expr, lbl, isAgg = true))
                                                showSelectColPicker = false
                                            }
                                        )
                                    }
                                }
                            }
                        }

                        // GROUP BY
                        Text("GROUP BY", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = c.textDim)
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            tab.groupByPills.forEachIndexed { idx, pill ->
                                Row(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(c.bgSurface)
                                        .border(1.dp, c.border, RoundedCornerShape(999.dp))
                                        .padding(horizontal = 8.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(pill.label, fontSize = 11.sp, color = c.textHead, fontFamily = FontFamily.Monospace)
                                    Icon(
                                        Icons.Rounded.Close,
                                        contentDescription = "Remove",
                                        tint = c.textDim,
                                        modifier = Modifier.size(13.dp).clickable { vm.removeGroupByPill(idx) }
                                    )
                                }
                            }
                        }
                        Box {
                            OutlinedButton(
                                onClick = { showGroupByPicker = true },
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(7.dp)
                            ) {
                                Text("+ Add group field…", fontSize = 11.5.sp, color = c.textBody)
                            }
                            DropdownMenu(
                                expanded = showGroupByPicker,
                                onDismissRequest = { showGroupByPicker = false },
                                modifier = Modifier.background(c.bgSurface).heightIn(max = 280.dp)
                            ) {
                                tab.tableColumns.forEach { col ->
                                    DropdownMenuItem(
                                        text = { Text(col.name, fontFamily = FontFamily.Monospace, color = c.textHead) },
                                        onClick = {
                                            vm.addGroupByPill(GroupByPill(SchemaUtils.quoteId(col.name), col.name))
                                            showGroupByPicker = false
                                        }
                                    )
                                }
                            }
                        }

                        // HAVING
                        Text("HAVING (requires GROUP BY)", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = c.textDim)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                            CompactInput(
                                value = tab.havingAgg,
                                onValueChange = { vm.updateHaving(agg = it) },
                                placeholder = "e.g. COUNT(*)",
                                modifier = Modifier.weight(1.2f)
                            )
                            var showHavingOp by remember { mutableStateOf(false) }
                            Box(modifier = Modifier.weight(0.9f)) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(c.bgSurface)
                                        .border(1.dp, c.border, RoundedCornerShape(6.dp))
                                        .clickable { showHavingOp = true }
                                        .padding(horizontal = 8.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(tab.havingOp, fontSize = 11.sp, color = c.textHead, maxLines = 1)
                                    Icon(Icons.Rounded.ArrowDropDown, contentDescription = null, tint = c.textDim, modifier = Modifier.size(16.dp))
                                }
                                DropdownMenu(
                                    expanded = showHavingOp,
                                    onDismissRequest = { showHavingOp = false },
                                    modifier = Modifier.background(c.bgSurface)
                                ) {
                                    listOf(">", ">=", "<", "<=", "=", "!=", "BETWEEN", "NOT BETWEEN", "IS NULL", "IS NOT NULL", "LIKE", "IN").forEach { op ->
                                        DropdownMenuItem(
                                            text = { Text(op, fontSize = 12.sp, color = c.textHead) },
                                            onClick = { vm.updateHaving(op = op); showHavingOp = false }
                                        )
                                    }
                                }
                            }
                        }
                        if (tab.havingOp !in listOf("IS NULL", "IS NOT NULL")) {
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                CompactInput(
                                    value = tab.havingVal,
                                    onValueChange = { vm.updateHaving(v1 = it) },
                                    placeholder = when (tab.havingOp) {
                                        "BETWEEN", "NOT BETWEEN" -> "min"
                                        "LIKE" -> "'%val%'"
                                        "IN" -> "1, 2, 3"
                                        else -> "val"
                                    },
                                    modifier = Modifier.weight(1f)
                                )
                                if (tab.havingOp == "BETWEEN" || tab.havingOp == "NOT BETWEEN") {
                                    Text("and", fontSize = 10.sp, color = c.textDim)
                                    CompactInput(
                                        value = tab.havingVal2,
                                        onValueChange = { vm.updateHaving(v2 = it) },
                                        placeholder = "max",
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                Text(
                                    "✕",
                                    color = c.danger,
                                    fontSize = 13.sp,
                                    modifier = Modifier.clickable { vm.clearHaving() }.padding(4.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        // Bottom Sort, Limit & Action Buttons
        HorizontalDivider(color = c.border)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(c.bgMuted)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Sort", fontSize = 11.sp, color = c.textDim, modifier = Modifier.width(34.dp))
                var showSortMenu by remember { mutableStateOf(false) }
                Box(modifier = Modifier.weight(1f)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(6.dp))
                            .background(c.bgSurface)
                            .border(1.dp, c.border, RoundedCornerShape(6.dp))
                            .clickable { showSortMenu = true }
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            tab.sortCol.ifBlank { "— none —" },
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace,
                            color = c.textHead,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Icon(Icons.Rounded.ArrowDropDown, contentDescription = null, tint = c.textDim, modifier = Modifier.size(16.dp))
                    }
                    DropdownMenu(
                        expanded = showSortMenu,
                        onDismissRequest = { showSortMenu = false },
                        modifier = Modifier.background(c.bgSurface).heightIn(max = 280.dp)
                    ) {
                        DropdownMenuItem(
                            text = { Text("— none —", color = c.textDim) },
                            onClick = { vm.updateSortAndLimit(sortCol = ""); showSortMenu = false }
                        )
                        tab.tableColumns.forEach { col ->
                            DropdownMenuItem(
                                text = { Text(col.name, fontFamily = FontFamily.Monospace, color = c.textHead) },
                                onClick = { vm.updateSortAndLimit(sortCol = col.name); showSortMenu = false }
                            )
                        }
                    }
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(c.bgSurface)
                        .border(1.dp, c.border, RoundedCornerShape(6.dp))
                        .clickable {
                            val next = if (tab.sortDir == "ASC") "DESC" else "ASC"
                            vm.updateSortAndLimit(sortDir = next)
                        }
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Text(
                        if (tab.sortDir == "DESC") "↓ Desc" else "↑ Asc",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = c.textHead
                    )
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Limit", fontSize = 11.sp, color = c.textDim, modifier = Modifier.width(34.dp))
                CompactInput(
                    value = tab.limit,
                    onValueChange = { vm.updateSortAndLimit(limit = it.filter { ch -> ch.isDigit() }) },
                    placeholder = "5000",
                    numeric = true,
                    modifier = Modifier.weight(1f)
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = {
                        vm.runFilterForActiveTab(switchToResults = true)
                        onAfterSearch()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = c.textInv),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.weight(1f).height(40.dp)
                ) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(17.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Search", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                }
                OutlinedButton(
                    onClick = { vm.resetFilters() },
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.height(40.dp)
                ) {
                    Icon(Icons.Rounded.Refresh, contentDescription = null, tint = c.textBody, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Reset", color = c.textBody, fontSize = 12.sp)
                }
            }
        }
    }

    if (showTablePicker) {
        TableMultiSelectDialog(
            allTables = allSchemas,
            currentlySelected = tab.selectedTables,
            onDismiss = { showTablePicker = false },
            onApply = { chosen ->
                showTablePicker = false
                if (chosen.isNotEmpty()) vm.selectTablesForActiveTab(chosen, runQuery = true)
            }
        )
    }
}

@Composable
private fun FilterGroupCard(
    group: FilterNode.Group,
    index: Int,
    isTopLevel: Boolean,
    columns: List<ColumnMeta>,
    isMultiTable: Boolean,
    vm: QueriiViewModel
) {
    val c = LocalQueriiColors.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(if (isTopLevel) c.bgSurface else c.bgMuted)
            .border(1.dp, if (isTopLevel) c.accent.copy(alpha = 0.45f) else c.purple.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
            .padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (index > 0 || !isTopLevel) {
                    JoinerPill(
                        joiner = group.joiner,
                        onClick = { vm.toggleNodeJoiner(group.id) }
                    )
                }
                Text(
                    if (isTopLevel) "GROUP" else "SUB-GROUP",
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = c.textDim
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "+ Condition",
                    color = c.accent,
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.clickable { vm.addConditionToGroup(group.id) }
                )
                Text(
                    "⊞ Sub-group",
                    color = c.purple,
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.clickable { vm.addSubGroup(group.id) }
                )
                Text(
                    "✕",
                    color = c.danger,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.clickable { vm.removeFilterNode(group.id) }.padding(horizontal = 3.dp)
                )
            }
        }

        group.items.forEachIndexed { itemIdx, node ->
            when (node) {
                is FilterNode.Condition -> FilterConditionCard(
                    cond = node,
                    showJoiner = itemIdx > 0,
                    columns = columns,
                    isMultiTable = isMultiTable,
                    vm = vm
                )
                is FilterNode.Group -> FilterGroupCard(
                    group = node,
                    index = itemIdx,
                    isTopLevel = false,
                    columns = columns,
                    isMultiTable = isMultiTable,
                    vm = vm
                )
            }
        }
    }
}

@Composable
private fun FilterConditionCard(
    cond: FilterNode.Condition,
    showJoiner: Boolean,
    columns: List<ColumnMeta>,
    isMultiTable: Boolean,
    vm: QueriiViewModel
) {
    val c = LocalQueriiColors.current
    val meta = columns.firstOrNull { it.name == cond.field }
    val operators = meta?.operators ?: SchemaUtils.getOperatorsForCategory(cond.category)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(c.bgMuted.copy(alpha = 0.7f))
            .border(1.dp, c.borderLight, RoundedCornerShape(8.dp))
            .padding(7.dp),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        if (showJoiner) {
            JoinerPill(joiner = cond.joiner, onClick = { vm.toggleNodeJoiner(cond.id) })
        }

        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            // Field dropdown (searchable)
            var showFieldMenu by remember { mutableStateOf(false) }
            Box {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(6.dp))
                        .background(c.bgSurface)
                        .border(1.dp, c.border, RoundedCornerShape(6.dp))
                        .clickable { showFieldMenu = true }
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    val fDisp = if (isMultiTable && cond.tablePrefix.isNotBlank()) "${cond.tablePrefix}${cond.field}" else cond.field
                    Text(fDisp, fontFamily = FontFamily.Monospace, fontSize = 11.5.sp, color = c.textHead, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Icon(Icons.Rounded.ArrowDropDown, contentDescription = null, tint = c.textDim, modifier = Modifier.size(16.dp))
                }
                DropdownMenu(
                    expanded = showFieldMenu,
                    onDismissRequest = { showFieldMenu = false },
                    modifier = Modifier.background(c.bgSurface).heightIn(max = 280.dp)
                ) {
                    columns.forEach { col ->
                        val valStr = if (isMultiTable && col.tablePrefix.isNotBlank()) "${col.tablePrefix}${col.name}" else col.name
                        DropdownMenuItem(
                            text = { Text("$valStr (${col.type})", fontFamily = FontFamily.Monospace, fontSize = 11.5.sp, color = c.textHead) },
                            onClick = { vm.changeConditionField(cond.id, valStr); showFieldMenu = false }
                        )
                    }
                }
            }

            // Operator + RHS Mode Toggle
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
                var showOpMenu by remember { mutableStateOf(false) }
                Box(modifier = Modifier.weight(1f)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(6.dp))
                            .background(c.bgSurface)
                            .border(1.dp, c.border, RoundedCornerShape(6.dp))
                            .clickable { showOpMenu = true }
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(cond.operator, fontSize = 11.5.sp, color = c.textBody, maxLines = 1)
                        Icon(Icons.Rounded.ArrowDropDown, contentDescription = null, tint = c.textDim, modifier = Modifier.size(16.dp))
                    }
                    DropdownMenu(
                        expanded = showOpMenu,
                        onDismissRequest = { showOpMenu = false },
                        modifier = Modifier.background(c.bgSurface)
                    ) {
                        operators.forEach { op ->
                            DropdownMenuItem(
                                text = { Text(op, fontSize = 12.sp, color = c.textHead) },
                                onClick = {
                                    vm.updateCondition(cond.id) { it.copy(operator = op, value = "", value2 = "") }
                                    showOpMenu = false
                                }
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(if (cond.rhsType == "column") c.accentBg else c.bgSurface)
                        .border(1.dp, if (cond.rhsType == "column") c.accent else c.border, RoundedCornerShape(6.dp))
                        .clickable {
                            val nextRhs = if (cond.rhsType == "column") "value" else "column"
                            vm.updateCondition(cond.id) { it.copy(rhsType = nextRhs, value = "", value2 = "") }
                        }
                        .padding(horizontal = 8.dp, vertical = 6.dp)
                ) {
                    Text(
                        if (cond.rhsType == "column") "⊞ Col" else "123 Val",
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (cond.rhsType == "column") c.accent else c.textMid
                    )
                }
            }

            // Value / Target Column Input
            if (cond.operator != "is empty" && cond.operator != "is not empty") {
                if (cond.rhsType == "column") {
                    var showTargetCol by remember { mutableStateOf(false) }
                    Box {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(6.dp))
                                .background(c.bgSurface)
                                .border(1.dp, c.border, RoundedCornerShape(6.dp))
                                .clickable { showTargetCol = true }
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                cond.value.ifBlank { "— Select Target Column —" },
                                fontFamily = FontFamily.Monospace,
                                fontSize = 11.sp,
                                color = if (cond.value.isBlank()) c.textDim else c.textHead
                            )
                            Icon(Icons.Rounded.ArrowDropDown, contentDescription = null, tint = c.textDim, modifier = Modifier.size(16.dp))
                        }
                        DropdownMenu(
                            expanded = showTargetCol,
                            onDismissRequest = { showTargetCol = false },
                            modifier = Modifier.background(c.bgSurface).heightIn(max = 260.dp)
                        ) {
                            columns.forEach { col ->
                                val valStr = if (isMultiTable && col.tablePrefix.isNotBlank()) "${col.tablePrefix}${col.name}" else col.name
                                DropdownMenuItem(
                                    text = { Text("${col.name} (${col.type})", fontFamily = FontFamily.Monospace, fontSize = 11.5.sp, color = c.textHead) },
                                    onClick = { vm.updateCondition(cond.id) { it.copy(value = valStr) }; showTargetCol = false }
                                )
                            }
                        }
                    }
                } else if (cond.operator == "between") {
                    Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        CompactInput(
                            value = cond.value,
                            onValueChange = { v -> vm.updateCondition(cond.id) { it.copy(value = v) } },
                            placeholder = "From…",
                            numeric = cond.category == "number",
                            modifier = Modifier.weight(1f)
                        )
                        CompactInput(
                            value = cond.value2,
                            onValueChange = { v -> vm.updateCondition(cond.id) { it.copy(value2 = v) } },
                            placeholder = "To…",
                            numeric = cond.category == "number",
                            modifier = Modifier.weight(1f)
                        )
                    }
                } else {
                    CompactInput(
                        value = cond.value,
                        onValueChange = { v -> vm.updateCondition(cond.id) { it.copy(value = v) } },
                        placeholder = when (cond.category) {
                            "date" -> "YYYY-MM-DD"
                            "time" -> "HH:MM:SS"
                            "number" -> "Number…"
                            else -> "Value…"
                        },
                        numeric = cond.category == "number",
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }

        Text(
            "✕",
            color = c.danger,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.clickable { vm.removeFilterNode(cond.id) }.padding(4.dp)
        )
    }
}

@Composable
private fun JoinerPill(joiner: String, onClick: () -> Unit) {
    val c = LocalQueriiColors.current
    val isAnd = joiner.equals("AND", ignoreCase = true)
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(if (isAnd) c.accent else c.purple)
            .clickable { onClick() }
            .padding(horizontal = 7.dp, vertical = 3.dp)
    ) {
        Text(
            text = joiner.uppercase(),
            color = if (isAnd) c.textInv else Color.White,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
fun CompactInput(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    numeric: Boolean = false
) {
    val c = LocalQueriiColors.current
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        singleLine = true,
        placeholder = { Text(placeholder, fontSize = 11.sp, color = c.textDim) },
        textStyle = androidx.compose.ui.text.TextStyle(
            fontSize = 12.sp,
            color = c.textHead,
            fontFamily = FontFamily.Monospace
        ),
        keyboardOptions = if (numeric) KeyboardOptions(keyboardType = KeyboardType.Decimal) else KeyboardOptions.Default,
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = c.accent,
            unfocusedBorderColor = c.border,
            focusedContainerColor = c.bgSurface,
            unfocusedContainerColor = c.bgSurface,
            cursorColor = c.accent
        ),
        shape = RoundedCornerShape(6.dp),
        modifier = modifier
    )
}

@Composable
fun TableMultiSelectDialog(
    allTables: List<TableSchema>,
    currentlySelected: List<String>,
    onDismiss: () -> Unit,
    onApply: (List<String>) -> Unit
) {
    val c = LocalQueriiColors.current
    var search by remember { mutableStateOf("") }
    var selected by remember { mutableStateOf(currentlySelected.toSet()) }

    val filtered = remember(allTables, search) {
        if (search.isBlank()) allTables
        else allTables.filter { it.table.contains(search, ignoreCase = true) }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = c.bgSurface,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Select Table(s)", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = c.textHead)
                Text("Pick 1 table for single mode, or 2+ for JOIN mode.", fontSize = 11.sp, color = c.textDim)
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = search,
                    onValueChange = { search = it },
                    singleLine = true,
                    placeholder = { Text("Search tables…", fontSize = 12.sp) },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    modifier = Modifier.fillMaxWidth()
                )
                LazyColumn(modifier = Modifier.heightIn(max = 300.dp)) {
                    items(filtered, key = { it.table }) { tbl ->
                        val checked = tbl.table in selected
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(6.dp))
                                .clickable {
                                    selected = if (checked) selected - tbl.table else selected + tbl.table
                                }
                                .padding(horizontal = 6.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = checked,
                                onCheckedChange = {
                                    selected = if (it) selected + tbl.table else selected - tbl.table
                                }
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(tbl.table, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.SemiBold, fontSize = 12.sp, color = c.textHead)
                                Text("${tbl.rowCount} rows · ${tbl.columns.count { !it.name.startsWith("_") }} cols", fontSize = 10.sp, color = c.textDim)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onApply(selected.toList()) },
                enabled = selected.isNotEmpty(),
                colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = c.textInv)
            ) {
                val lbl = if (selected.size > 1) "Use ${selected.size} (JOIN)" else "Use Selected"
                Text(lbl, fontWeight = FontWeight.SemiBold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel", color = c.textMid) }
        }
    )
}
