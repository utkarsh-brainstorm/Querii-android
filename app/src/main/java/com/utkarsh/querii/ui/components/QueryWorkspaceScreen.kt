package com.utkarsh.querii.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.FilterList
import androidx.compose.material.icons.rounded.Schema
import androidx.compose.material.icons.rounded.TableChart
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.utkarsh.querii.model.FilterNode
import com.utkarsh.querii.model.WorkspaceTabState
import com.utkarsh.querii.ui.QueriiUiState
import com.utkarsh.querii.ui.QueriiViewModel
import com.utkarsh.querii.ui.QuerySubPane
import com.utkarsh.querii.ui.theme.LocalQueriiColors

/**
 * Main Query Workbench screen.
 * - On tablets / landscape wide screens (>= 880dp): mirrors the desktop 3-column workbench
 *   (Filter Builder | SQL + Results or Split Comparison | Schema/Reports + AI Assistant).
 * - On portrait phones (< 880dp): provides buttery-smooth animated sub-pane switching
 *   (Filter | SQL | Results) plus an interactive vertical draggable Split Comparison view!
 */
@Composable
fun QueryWorkspaceScreen(
    state: QueriiUiState,
    vm: QueriiViewModel,
    onBrowseSheetFile: () -> Unit,
    modifier: Modifier = Modifier
) {
    val activeTab = remember(state.tabs, state.activeTabId) { vm.activeTab() }
    val secondaryTab = remember(state.tabs, state.secondaryTabId, state.splitActive) { vm.secondaryTab() }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val isWideTablet = maxWidth >= 880.dp
        if (isWideTablet) {
            WideDesktopWorkbench(
                state = state,
                activeTab = activeTab,
                secondaryTab = secondaryTab,
                vm = vm,
                onBrowseSheetFile = onBrowseSheetFile
            )
        } else {
            CompactPhoneWorkbench(
                state = state,
                activeTab = activeTab,
                secondaryTab = secondaryTab,
                vm = vm,
                onBrowseSheetFile = onBrowseSheetFile
            )
        }
    }
}

@Composable
private fun WideDesktopWorkbench(
    state: QueriiUiState,
    activeTab: WorkspaceTabState,
    secondaryTab: WorkspaceTabState?,
    vm: QueriiViewModel,
    onBrowseSheetFile: () -> Unit
) {
    val c = LocalQueriiColors.current
    var showLeftSidebar by remember { mutableStateOf(true) }
    var showRightSidebar by remember { mutableStateOf(true) }
    var rightRailTab by remember { mutableIntStateOf(0) } // 0 = Schema/Reports, 1 = AI

    Row(modifier = Modifier.fillMaxSize()) {
        // Left Sidebar: Filter Builder
        AnimatedVisibility(visible = showLeftSidebar) {
            Row(modifier = Modifier.fillMaxHeight()) {
                FilterBuilderPanel(
                    tab = activeTab,
                    allSchemas = state.schema,
                    vm = vm,
                    modifier = Modifier.width(295.dp).fillMaxHeight()
                )
                VerticalDivider(color = c.border, thickness = 1.dp)
            }
        }

        // Center Workbench
        Column(modifier = Modifier.weight(1f).fillMaxHeight()) {
            // Subtle workbench toolbar for wide screens
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(c.bgMuted)
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                WorkbenchMiniChip(
                    label = if (showLeftSidebar) "◀ Hide Filters" else "▶ Show Filters",
                    active = showLeftSidebar,
                    onClick = { showLeftSidebar = !showLeftSidebar }
                )
                WorkbenchMiniChip(
                    label = if (state.showSqlAboveResults) "SQL Editor ▾" else "SQL Editor ▸",
                    active = state.showSqlAboveResults,
                    onClick = { vm.toggleSqlAboveResults() }
                )
                if (state.schema.isEmpty()) {
                    WorkbenchMiniChip(
                        label = "📂 Import Sheet",
                        active = false,
                        onClick = onBrowseSheetFile
                    )
                }
                Spacer(Modifier.weight(1f))
                WorkbenchMiniChip(
                    label = if (showRightSidebar) "Tools ▶" else "◀ Schema & AI",
                    active = showRightSidebar,
                    onClick = { showRightSidebar = !showRightSidebar }
                )
            }
            HorizontalDivider(color = c.border, thickness = 1.dp)

            if (state.splitActive && secondaryTab != null) {
                // Side-by-side Split View on tablets!
                Row(modifier = Modifier.weight(1f).fillMaxWidth().padding(8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SplitQueryPane(
                        pane = "primary",
                        tab = activeTab,
                        allTabs = state.tabs,
                        state = state,
                        vm = vm,
                        isFocused = state.focusedPane == "primary",
                        compactSql = state.showSqlAboveResults,
                        modifier = Modifier.weight(1f).fillMaxHeight()
                    )
                    SplitQueryPane(
                        pane = "secondary",
                        tab = secondaryTab,
                        allTabs = state.tabs,
                        state = state,
                        vm = vm,
                        isFocused = state.focusedPane == "secondary",
                        compactSql = state.showSqlAboveResults,
                        modifier = Modifier.weight(1f).fillMaxHeight()
                    )
                }
            } else {
                Column(
                    modifier = Modifier.weight(1f).fillMaxWidth().padding(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (state.schema.isEmpty() && state.tabResults[activeTab.id] == null) {
                        EmptySchemaQuickStartBanner(
                            onBrowseSheetFile = onBrowseSheetFile,
                            onNewCsv = { vm.openNewCsvEditor("new_table_1") }
                        )
                    }
                    AnimatedVisibility(
                        visible = state.showSqlAboveResults,
                        enter = expandVertically() + fadeIn(),
                        exit = shrinkVertically() + fadeOut()
                    ) {
                        SqlEditorPanel(
                            tab = activeTab,
                            state = state,
                            vm = vm,
                            pane = "primary",
                            compactMode = true
                        )
                    }
                    ResultsGridPanel(
                        tab = activeTab,
                        state = state,
                        vm = vm,
                        pane = "primary",
                        modifier = Modifier.weight(1f).fillMaxWidth()
                    )
                }
            }
        }

        // Right Sidebar: Schema/Reports OR AI Assistant
        AnimatedVisibility(visible = showRightSidebar) {
            Row(modifier = Modifier.fillMaxHeight()) {
                VerticalDivider(color = c.border, thickness = 1.dp)
                Column(modifier = Modifier.width(305.dp).fillMaxHeight().background(c.bgBase)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(c.bgSurface)
                            .padding(6.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        WorkbenchMiniChip(
                            label = "Schema & Reports",
                            active = rightRailTab == 0,
                            modifier = Modifier.weight(1f),
                            onClick = { rightRailTab = 0 }
                        )
                        WorkbenchMiniChip(
                            label = "✨ AI Agent",
                            active = rightRailTab == 1,
                            modifier = Modifier.weight(1f),
                            onClick = { rightRailTab = 1 }
                        )
                    }
                    HorizontalDivider(color = c.border)
                    if (rightRailTab == 0) {
                        SchemaReportsScreen(state = state, vm = vm, modifier = Modifier.weight(1f).fillMaxWidth())
                    } else {
                        AiChatScreen(tab = activeTab, state = state, vm = vm, modifier = Modifier.weight(1f).fillMaxWidth())
                    }
                }
            }
        }
    }
}

@Composable
private fun CompactPhoneWorkbench(
    state: QueriiUiState,
    activeTab: WorkspaceTabState,
    secondaryTab: WorkspaceTabState?,
    vm: QueriiViewModel,
    onBrowseSheetFile: () -> Unit
) {
    val c = LocalQueriiColors.current

    if (state.splitActive && secondaryTab != null) {
        VerticalDraggableSplitView(
            state = state,
            primaryTab = activeTab,
            secondaryTab = secondaryTab,
            vm = vm
        )
        return
    }

    val activeCondCount = remember(activeTab.filterGroups, activeTab.selectPills, activeTab.groupByPills) {
        countConditions(activeTab.filterGroups) + activeTab.selectPills.size + activeTab.groupByPills.size
    }
    val activeResult = state.tabResults[activeTab.id]

    Column(modifier = Modifier.fillMaxSize()) {
        // Sub-pane switcher bar: Filter | SQL | Results + SQL toggle
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(c.bgSurface)
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            SubPanePill(
                label = if (activeCondCount > 0) "Filter ($activeCondCount)" else "Filter",
                icon = Icons.Rounded.FilterList,
                selected = state.querySubPane == QuerySubPane.FILTER,
                modifier = Modifier.weight(1f),
                onClick = { vm.setQuerySubPane(QuerySubPane.FILTER) }
            )
            SubPanePill(
                label = "SQL",
                icon = Icons.Rounded.Code,
                selected = state.querySubPane == QuerySubPane.SQL,
                modifier = Modifier.weight(1f),
                onClick = { vm.setQuerySubPane(QuerySubPane.SQL) }
            )
            val rowsLabel = if (activeResult != null && !activeResult.isMutation) {
                "Results (${activeResult.totalCount})"
            } else {
                "Results"
            }
            SubPanePill(
                label = rowsLabel,
                icon = Icons.Rounded.TableChart,
                selected = state.querySubPane == QuerySubPane.RESULTS,
                modifier = Modifier.weight(1.25f),
                onClick = { vm.setQuerySubPane(QuerySubPane.RESULTS) }
            )
        }
        HorizontalDivider(color = c.border, thickness = 1.dp)

        // Active Sub-pane Content
        AnimatedContent(
            targetState = state.querySubPane,
            transitionSpec = { fadeIn() togetherWith fadeOut() },
            label = "querySubPane",
            modifier = Modifier.weight(1f).fillMaxWidth()
        ) { subPane ->
            when (subPane) {
                QuerySubPane.FILTER -> {
                    Column(modifier = Modifier.fillMaxSize()) {
                        if (state.schema.isEmpty()) {
                            Box(modifier = Modifier.padding(8.dp)) {
                                EmptySchemaQuickStartBanner(
                                    onBrowseSheetFile = onBrowseSheetFile,
                                    onNewCsv = { vm.openNewCsvEditor("new_table_1") }
                                )
                            }
                        }
                        FilterBuilderPanel(
                            tab = activeTab,
                            allSchemas = state.schema,
                            vm = vm,
                            onAfterSearch = { vm.setQuerySubPane(QuerySubPane.RESULTS) },
                            modifier = Modifier.weight(1f).fillMaxWidth()
                        )
                    }
                }

                QuerySubPane.SQL -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(8.dp)
                    ) {
                        SqlEditorPanel(
                            tab = activeTab,
                            state = state,
                            vm = vm,
                            pane = "primary",
                            compactMode = false,
                            onRunClicked = { vm.setQuerySubPane(QuerySubPane.RESULTS) },
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }

                QuerySubPane.RESULTS -> {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        // Collapsible quick SQL strip bar above results
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            WorkbenchMiniChip(
                                label = if (state.showSqlAboveResults) "Hide SQL ▴" else "Show SQL ▾",
                                active = state.showSqlAboveResults,
                                onClick = { vm.toggleSqlAboveResults() }
                            )
                            if (activeTab.activeTable.isNotBlank()) {
                                Text(
                                    text = "Table: ${activeTab.activeTable}",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = c.textDim,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            } else if (state.schema.isEmpty()) {
                                WorkbenchMiniChip(
                                    label = "📂 Import Sheet",
                                    active = false,
                                    onClick = onBrowseSheetFile
                                )
                            }
                        }

                        if (state.schema.isEmpty() && activeResult == null) {
                            EmptySchemaQuickStartBanner(
                                onBrowseSheetFile = onBrowseSheetFile,
                                onNewCsv = { vm.openNewCsvEditor("new_table_1") }
                            )
                        }

                        AnimatedVisibility(
                            visible = state.showSqlAboveResults,
                            enter = expandVertically() + fadeIn(),
                            exit = shrinkVertically() + fadeOut()
                        ) {
                            SqlEditorPanel(
                                tab = activeTab,
                                state = state,
                                vm = vm,
                                pane = "primary",
                                compactMode = true
                            )
                        }

                        ResultsGridPanel(
                            tab = activeTab,
                            state = state,
                            vm = vm,
                            pane = "primary",
                            modifier = Modifier.weight(1f).fillMaxWidth()
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun VerticalDraggableSplitView(
    state: QueriiUiState,
    primaryTab: WorkspaceTabState,
    secondaryTab: WorkspaceTabState,
    vm: QueriiViewModel
) {
    val c = LocalQueriiColors.current
    val density = LocalDensity.current
    var topFraction by remember { mutableFloatStateOf(0.5f) }
    var showSqlInSplit by remember { mutableStateOf(true) }

    BoxWithConstraints(modifier = Modifier.fillMaxSize().padding(6.dp)) {
        val totalPx = with(density) { maxHeight.toPx().coerceAtLeast(300f) }

        Column(modifier = Modifier.fillMaxSize()) {
            // Split top control strip
            Row(
                modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    "Split View — Tap a pane to focus",
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = c.textDim
                )
                WorkbenchMiniChip(
                    label = if (showSqlInSplit) "SQL Bars On" else "SQL Bars Off",
                    active = showSqlInSplit,
                    onClick = { showSqlInSplit = !showSqlInSplit }
                )
            }

            SplitQueryPane(
                pane = "primary",
                tab = primaryTab,
                allTabs = state.tabs,
                state = state,
                vm = vm,
                isFocused = state.focusedPane == "primary",
                compactSql = showSqlInSplit,
                modifier = Modifier.weight(topFraction).fillMaxWidth()
            )

            // Interactive draggable divider
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(16.dp)
                    .pointerInput(totalPx) {
                        detectVerticalDragGestures { change, dragAmount ->
                            change.consume()
                            val deltaFraction = dragAmount / totalPx
                            topFraction = (topFraction + deltaFraction).coerceIn(0.25f, 0.75f)
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .width(48.dp)
                        .height(4.dp)
                        .clip(CircleShape)
                        .background(c.border)
                )
            }

            SplitQueryPane(
                pane = "secondary",
                tab = secondaryTab,
                allTabs = state.tabs,
                state = state,
                vm = vm,
                isFocused = state.focusedPane == "secondary",
                compactSql = showSqlInSplit,
                modifier = Modifier.weight(1f - topFraction).fillMaxWidth()
            )
        }
    }
}

@Composable
private fun SplitQueryPane(
    pane: String,
    tab: WorkspaceTabState,
    allTabs: List<WorkspaceTabState>,
    state: QueriiUiState,
    vm: QueriiViewModel,
    isFocused: Boolean,
    compactSql: Boolean,
    modifier: Modifier = Modifier
) {
    val c = LocalQueriiColors.current
    var showTabDropdown by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .border(if (isFocused) 1.5.dp else 1.dp, if (isFocused) c.accent else c.border, RoundedCornerShape(10.dp))
            .background(c.bgBase)
            .clickable { vm.setFocusedPane(pane) }
            .padding(6.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .background(if (isFocused) c.accent else c.bgMuted)
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Text(
                        if (pane == "primary") "PANE A" else "PANE B",
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (isFocused) c.textInv else c.textDim
                    )
                }

                if (pane == "secondary") {
                    Box {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(c.bgSurface)
                                .border(1.dp, c.border, RoundedCornerShape(6.dp))
                                .clickable { showTabDropdown = true }
                                .padding(horizontal = 8.dp, vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(tab.title, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = c.textHead)
                            Icon(Icons.Rounded.ArrowDropDown, contentDescription = null, modifier = Modifier.size(16.dp), tint = c.textMid)
                        }
                        DropdownMenu(
                            expanded = showTabDropdown,
                            onDismissRequest = { showTabDropdown = false },
                            modifier = Modifier.background(c.bgSurface)
                        ) {
                            allTabs.forEach { t ->
                                DropdownMenuItem(
                                    text = { Text("${t.title}${if (t.activeTable.isNotBlank()) " (${t.activeTable})" else ""}", color = c.textHead, fontSize = 12.sp) },
                                    onClick = {
                                        showTabDropdown = false
                                        vm.selectSecondaryTab(t.id)
                                    }
                                )
                            }
                        }
                    }
                } else {
                    Text(tab.title, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = c.textHead)
                }
            }

            if (tab.activeTable.isNotBlank()) {
                Text(tab.activeTable, fontSize = 10.sp, color = c.textDim, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }

        if (compactSql) {
            SqlEditorPanel(
                tab = tab,
                state = state,
                vm = vm,
                pane = pane,
                compactMode = true
            )
        }

        ResultsGridPanel(
            tab = tab,
            state = state,
            vm = vm,
            pane = pane,
            modifier = Modifier.weight(1f).fillMaxWidth()
        )
    }
}

@Composable
private fun EmptySchemaQuickStartBanner(
    onBrowseSheetFile: () -> Unit,
    onNewCsv: () -> Unit
) {
    val c = LocalQueriiColors.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(c.accentBg.copy(alpha = 0.45f))
            .border(1.dp, c.accent.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text("Welcome to Querii Analytics", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = c.textHead)
        Text(
            "Import CSV, Excel (.xlsx/.xlsm/.xls), ODS, JSON or SQLite databases — or create a spreadsheet from scratch.",
            fontSize = 11.5.sp,
            color = c.textMid,
            lineHeight = 16.sp
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = onBrowseSheetFile,
                colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = c.textInv),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.height(34.dp)
            ) {
                Icon(Icons.Rounded.UploadFile, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(5.dp))
                Text("Import Sheet", fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
            }
            OutlinedButton(
                onClick = onNewCsv,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.height(34.dp)
            ) {
                Text("+ New CSV Table", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = c.textHead)
            }
        }
    }
}

@Composable
private fun SubPanePill(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val c = LocalQueriiColors.current
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(if (selected) c.accent else c.bgMuted)
            .border(1.dp, if (selected) c.accent else c.border, RoundedCornerShape(8.dp))
            .clickable { onClick() }
            .padding(horizontal = 8.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(14.dp), tint = if (selected) c.textInv else c.textMid)
        Spacer(Modifier.width(4.dp))
        Text(
            text = label,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            color = if (selected) c.textInv else c.textHead,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun WorkbenchMiniChip(
    label: String,
    active: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val c = LocalQueriiColors.current
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .background(if (active) c.accentBg else c.bgSurface)
            .border(1.dp, if (active) c.accent else c.border, RoundedCornerShape(6.dp))
            .clickable { onClick() }
            .padding(horizontal = 9.dp, vertical = 5.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            color = if (active) c.accent else c.textMid,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

private fun countConditions(nodes: List<FilterNode>): Int {
    var count = 0
    for (n in nodes) {
        when (n) {
            is FilterNode.Condition -> count++
            is FilterNode.Group -> count += countConditions(n.items)
        }
    }
    return count
}
