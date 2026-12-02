package com.utkarsh.querii.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.PostAdd
import androidx.compose.material.icons.rounded.Schema
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.VerticalSplit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.utkarsh.querii.R
import com.utkarsh.querii.model.WorkspaceTabState
import com.utkarsh.querii.ui.MainNavDestination
import com.utkarsh.querii.ui.QueriiUiState
import com.utkarsh.querii.ui.theme.LocalQueriiColors

@Composable
fun QueriiTopBar(
    state: QueriiUiState,
    activeTab: WorkspaceTabState,
    onNewCsv: (String) -> Unit,
    onAdjustScale: (Float) -> Unit,
    onToggleSplit: () -> Unit,
    onOpenSettings: () -> Unit,
    onTapActiveTableBadge: () -> Unit
) {
    val c = LocalQueriiColors.current
    var showNewCsvPrompt by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(c.navbarBg)
            .statusBarsPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Image(
                painter = painterResource(id = R.drawable.querii_logo),
                contentDescription = "Querii Logo",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(28.dp)
                    .clip(RoundedCornerShape(7.dp))
                    .border(1.dp, c.border, RoundedCornerShape(7.dp))
            )

            Column {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Text(
                        text = "Querii",
                        color = c.navbarText,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        maxLines = 1,
                        softWrap = false
                    )
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .border(1.dp, c.border, RoundedCornerShape(4.dp))
                            .padding(horizontal = 5.dp, vertical = 1.dp)
                    ) {
                        Text(
                            text = "v5.0-beta",
                            color = c.navbarTextDim,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 9.sp,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
                if (state.orgName.isNotBlank()) {
                    Text(
                        text = state.orgName,
                        color = c.textMid,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.widthIn(max = 150.dp)
                    )
                }
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 4.dp),
                contentAlignment = Alignment.CenterEnd
            ) {
                if (activeTab.activeTable.isNotBlank()) {
                    val badgeText = if (activeTab.selectedTables.size > 1) {
                        activeTab.selectedTables.joinToString(" ⋈ ")
                    } else {
                        activeTab.activeTable
                    }
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(c.accentBg)
                            .border(1.dp, c.accent.copy(alpha = 0.4f), RoundedCornerShape(6.dp))
                            .clickable { onTapActiveTableBadge() }
                            .padding(horizontal = 7.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text("📋", fontSize = 10.sp)
                        Text(
                            text = badgeText,
                            color = c.accent,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 10.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            IconButton(
                onClick = { showNewCsvPrompt = true },
                modifier = Modifier.size(34.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.PostAdd,
                    contentDescription = "New CSV Table",
                    tint = c.navbarText,
                    modifier = Modifier.size(19.dp)
                )
            }

            IconButton(
                onClick = onToggleSplit,
                modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (state.splitActive) c.accentBg else Color.Transparent)
            ) {
                Icon(
                    imageVector = Icons.Rounded.VerticalSplit,
                    contentDescription = "Toggle Split View",
                    tint = if (state.splitActive) c.accent else c.navbarText,
                    modifier = Modifier.size(19.dp)
                )
            }

            IconButton(
                onClick = onOpenSettings,
                modifier = Modifier.size(34.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Settings,
                    contentDescription = "Settings",
                    tint = c.navbarText,
                    modifier = Modifier.size(19.dp)
                )
            }
        }
        HorizontalDivider(color = c.border, thickness = 1.dp)
    }

    if (showNewCsvPrompt) {
        NewCsvNameDialog(
            onDismiss = { showNewCsvPrompt = false },
            onConfirm = { name ->
                showNewCsvPrompt = false
                onNewCsv(name)
            }
        )
    }
}

@Composable
fun NewCsvNameDialog(
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    val c = LocalQueriiColors.current
    val defaultName = remember { "new_table_${(System.currentTimeMillis() / 1000).toString().takeLast(4)}" }
    var name by remember { mutableStateOf(defaultName) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = c.bgSurface,
        titleContentColor = c.textHead,
        textContentColor = c.textBody,
        title = { Text("📝 New CSV Table", fontWeight = FontWeight.Bold, fontSize = 16.sp) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Enter a table name to open the interactive spreadsheet editor:", fontSize = 12.sp, color = c.textMid)
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    singleLine = true,
                    label = { Text("Table name") },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(name.ifBlank { defaultName }) },
                colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = c.textInv)
            ) {
                Text("Create Sheet", fontWeight = FontWeight.SemiBold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel", color = c.textMid) }
        }
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun WorkspaceTabStrip(
    tabs: List<WorkspaceTabState>,
    activeTabId: String,
    secondaryTabId: String?,
    splitActive: Boolean,
    focusedPane: String,
    onSelectTab: (String) -> Unit,
    onCreateTab: () -> Unit,
    onCloseTab: (String) -> Unit,
    onRenameTab: (String, String) -> Unit
) {
    val c = LocalQueriiColors.current
    var renamingTab by remember { mutableStateOf<WorkspaceTabState?>(null) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(c.bgMuted)
            .padding(horizontal = 8.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = Modifier
                .weight(1f)
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            tabs.forEach { tab ->
                val isPrimary = tab.id == activeTabId
                val isSecondary = splitActive && tab.id == secondaryTabId
                val isSelected = isPrimary || isSecondary

                val bgColor by animateColorAsState(
                    targetValue = when {
                        isPrimary -> c.bgSurface
                        isSecondary -> c.accentBg
                        else -> Color.Transparent
                    },
                    label = "tabBg"
                )
                val borderColor by animateColorAsState(
                    targetValue = when {
                        isPrimary -> c.accent
                        isSecondary -> c.purple
                        else -> c.border
                    },
                    label = "tabBorder"
                )

                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(bgColor)
                        .border(if (isSelected) 1.3.dp else 1.dp, borderColor, RoundedCornerShape(8.dp))
                        .combinedClickable(
                            onClick = { onSelectTab(tab.id) },
                            onLongClick = { renamingTab = tab }
                        )
                        .padding(horizontal = 9.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    if (isPrimary) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(c.accent)
                        )
                    } else if (isSecondary) {
                        Text("◫", fontSize = 10.sp, color = c.purple)
                    }
                    Text(
                        text = tab.title,
                        color = if (isSelected) c.textHead else c.textMid,
                        fontSize = 11.5.sp,
                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                        maxLines = 1
                    )
                    if (tabs.size > 1) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Close tab",
                            tint = c.textDim,
                            modifier = Modifier
                                .size(14.dp)
                                .clip(CircleShape)
                                .clickable { onCloseTab(tab.id) }
                        )
                    }
                }
            }
        }

        Spacer(Modifier.width(6.dp))
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .background(c.bgSurface)
                .border(1.dp, c.border, RoundedCornerShape(8.dp))
                .clickable { onCreateTab() }
                .padding(horizontal = 8.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Icon(Icons.Rounded.Add, contentDescription = "New Tab", tint = c.accent, modifier = Modifier.size(14.dp))
            Text("Tab", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = c.accent)
        }
    }

    renamingTab?.let { target ->
        var editedTitle by remember(target.id) { mutableStateOf(target.title) }
        AlertDialog(
            onDismissRequest = { renamingTab = null },
            containerColor = c.bgSurface,
            title = { Text("Rename Tab", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = c.textHead) },
            text = {
                OutlinedTextField(
                    value = editedTitle,
                    onValueChange = { editedTitle = it },
                    singleLine = true,
                    label = { Text("Tab title") },
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onRenameTab(target.id, editedTitle)
                        renamingTab = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = c.textInv)
                ) { Text("Rename") }
            },
            dismissButton = {
                TextButton(onClick = { renamingTab = null }) { Text("Cancel", color = c.textMid) }
            }
        )
    }
}

@Composable
fun QueriiBottomNav(
    current: MainNavDestination,
    tableCount: Int,
    onSelect: (MainNavDestination) -> Unit
) {
    val c = LocalQueriiColors.current
    Column {
        HorizontalDivider(color = c.border, thickness = 1.dp)
        NavigationBar(
            containerColor = c.navbarBg,
            tonalElevation = 0.dp,
            modifier = Modifier.height(64.dp)
        ) {
            val items = listOf(
                Triple(MainNavDestination.QUERY, "Query", Icons.Rounded.Code),
                Triple(MainNavDestination.DATA, "Files ($tableCount)", Icons.Rounded.FolderOpen),
                Triple(MainNavDestination.SCHEMA, "Schema", Icons.Rounded.Schema),
                Triple(MainNavDestination.AI, "AI Agent", Icons.Rounded.AutoAwesome)
            )
            items.forEach { (dest, label, icon) ->
                val selected = current == dest
                NavigationBarItem(
                    selected = selected,
                    onClick = { onSelect(dest) },
                    icon = {
                        Icon(
                            imageVector = icon,
                            contentDescription = label,
                            modifier = Modifier.size(21.dp)
                        )
                    },
                    label = {
                        Text(
                            text = label,
                            fontSize = 10.5.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            maxLines = 1
                        )
                    },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = c.accent,
                        selectedTextColor = c.accent,
                        indicatorColor = c.accentBg,
                        unselectedIconColor = c.textMid,
                        unselectedTextColor = c.textMid
                    )
                )
            }
        }
    }
}
