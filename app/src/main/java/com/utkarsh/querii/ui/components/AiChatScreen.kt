package com.utkarsh.querii.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.TableChart
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.utkarsh.querii.model.AiAgentStep
import com.utkarsh.querii.model.AiChatMessage
import com.utkarsh.querii.model.AiChatSession
import com.utkarsh.querii.model.AiProvider
import com.utkarsh.querii.model.AiSettings
import com.utkarsh.querii.model.TableSchema
import com.utkarsh.querii.model.WorkspaceTabState
import com.utkarsh.querii.ui.QueriiUiState
import com.utkarsh.querii.ui.QueriiViewModel
import com.utkarsh.querii.ui.theme.LocalQueriiColors

@Composable
fun AiChatScreen(
    tab: WorkspaceTabState,
    state: QueriiUiState,
    vm: QueriiViewModel,
    modifier: Modifier = Modifier
) {
    val c = LocalQueriiColors.current
    val clipboard = LocalClipboardManager.current
    val density = LocalDensity.current

    var inputPrompt by rememberSaveable(tab.id) { mutableStateOf("") }
    var showContextPicker by remember { mutableStateOf(false) }
    var resultsExpanded by rememberSaveable { mutableStateOf(false) }
    var resultsFraction by rememberSaveable { mutableFloatStateOf(0.42f) }
    val listState = rememberLazyListState()

    val tabResult = state.tabResults[tab.id]
    val hasResultsData = tabResult != null && (tabResult.columns.isNotEmpty() || tabResult.message.isNotBlank())

    // Auto-open bottom results table whenever agent or inline Run produces a new query result on this tab
    var baselineHandled by remember(tab.id) { mutableStateOf(false) }
    LaunchedEffect(tabResult) {
        if (!baselineHandled) {
            baselineHandled = true
        } else if (tabResult != null && (tabResult.columns.isNotEmpty() || tabResult.isMutation)) {
            resultsExpanded = true
        }
    }

    LaunchedEffect(tab.aiChatHistory.size, state.aiLiveSteps.size) {
        val total = tab.aiChatHistory.size + (if (state.aiIsSending) 1 else 0)
        if (total > 0) listState.animateScrollToItem(total - 1)
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(c.bgSurface)
    ) {
        // AI Top Toolbar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(c.bgMuted)
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Text("Ctx:", fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold, color = c.textDim)
            val ctxLabel = when (tab.aiContextMode) {
                "__ACTIVE__" -> tab.activeTable.ifBlank { "Active (none)" }
                "__ALL__" -> "All (${state.schema.size})"
                "__NONE__" -> "No Tables"
                else -> "${tab.aiContextSelection.size} tbls"
            }
            Row(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(6.dp))
                    .background(c.bgSurface)
                    .border(1.dp, c.border, RoundedCornerShape(6.dp))
                    .clickable { showContextPicker = true }
                    .padding(horizontal = 7.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(ctxLabel, fontSize = 11.sp, color = c.textHead, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Icon(Icons.Rounded.ArrowDropDown, contentDescription = null, tint = c.textDim, modifier = Modifier.size(16.dp))
            }

            // Toggle Bottom Output Table Pill
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(if (resultsExpanded) c.accentBg else c.bgSurface)
                    .border(1.dp, if (resultsExpanded || hasResultsData) c.accent else c.border, RoundedCornerShape(6.dp))
                    .clickable { resultsExpanded = !resultsExpanded }
                    .padding(horizontal = 7.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(
                    Icons.Rounded.TableChart,
                    contentDescription = "Toggle Output Table",
                    tint = if (resultsExpanded || hasResultsData) c.accent else c.textMid,
                    modifier = Modifier.size(14.dp)
                )
                Text(
                    text = if (tabResult != null && tabResult.columns.isNotEmpty()) "${tabResult.totalCount}" else "Table",
                    fontFamily = FontFamily.Monospace,
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (resultsExpanded || hasResultsData) c.accent else c.textMid
                )
            }

            IconButton(onClick = { vm.openAiHistoryModal(true) }, modifier = Modifier.size(28.dp)) {
                Icon(Icons.Rounded.History, contentDescription = "AI Sessions History", tint = c.textBody, modifier = Modifier.size(17.dp))
            }
            IconButton(onClick = { vm.clearActiveTabAiChat() }, modifier = Modifier.size(28.dp)) {
                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Clear chat", tint = c.danger, modifier = Modifier.size(17.dp))
            }
            IconButton(onClick = { vm.openAiSettingsModal(true) }, modifier = Modifier.size(28.dp)) {
                Icon(Icons.Rounded.Settings, contentDescription = "AI Settings", tint = c.accent, modifier = Modifier.size(17.dp))
            }
        }
        HorizontalDivider(color = c.border)

        // Split Body: Chat Stream (top) + Draggable/Collapsible Interactive Output Table (bottom)
        BoxWithConstraints(modifier = Modifier.weight(1f).fillMaxWidth()) {
            val totalHeightPx = with(density) { maxHeight.toPx().coerceAtLeast(320f) }
            // Keep input + latest response comfortable while soft keyboard is open on small screens
            val showGridBody = resultsExpanded && maxHeight >= 310.dp

            Column(modifier = Modifier.fillMaxSize()) {
                // Messages Stream
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .weight(if (showGridBody) (1f - resultsFraction) else 1f)
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (tab.aiChatHistory.isEmpty() && !state.aiIsSending) {
                        item {
                            AiWelcomeCard(onSuggestionClick = { suggestion ->
                                inputPrompt = suggestion
                            })
                        }
                    }

                    items(tab.aiChatHistory, key = { it.id }) { msg ->
                        if (msg.role == "user") {
                            AiUserBubble(
                                text = msg.content,
                                onCopy = { vm.copyTextToClipboard(msg.content, "Prompt copied!") }
                            )
                        } else {
                            AiAssistantBubble(
                                msg = msg,
                                vm = vm,
                                onSqlExecutedInline = { resultsExpanded = true }
                            )
                        }
                    }

                    if (state.aiIsSending) {
                        item {
                            AiLiveStepperCard(steps = state.aiLiveSteps)
                        }
                    }
                }

                // Bottom Embedded Output Table Drawer
                Column(
                    modifier = Modifier
                        .then(
                            if (showGridBody) Modifier.weight(resultsFraction).fillMaxWidth()
                            else Modifier.fillMaxWidth()
                        )
                        .background(c.bgMuted)
                ) {
                    HorizontalDivider(color = c.border, thickness = 1.dp)

                    // Draggable Grip + Collapse/Expand Status Strip
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(c.bgBase)
                            .pointerInput(totalHeightPx) {
                                detectVerticalDragGestures { change, dragAmount ->
                                    change.consume()
                                    val delta = dragAmount / totalHeightPx
                                    if (!resultsExpanded && dragAmount < -10f) {
                                        resultsExpanded = true
                                    } else if (resultsExpanded) {
                                        resultsFraction = (resultsFraction - delta).coerceIn(0.24f, 0.72f)
                                    }
                                }
                            }
                            .clickable { resultsExpanded = !resultsExpanded }
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.CenterHorizontally)
                                .padding(bottom = 3.dp)
                                .width(38.dp)
                                .height(3.5.dp)
                                .clip(CircleShape)
                                .background(c.border)
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(Icons.Rounded.TableChart, contentDescription = null, tint = c.accent, modifier = Modifier.size(14.dp))
                                Text("Output Table", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = c.textHead)
                                if (tabResult != null && tabResult.columns.isNotEmpty()) {
                                    Text(
                                        "${tabResult.totalCount} rows · ${tabResult.columns.size} cols",
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 10.sp,
                                        color = c.accent
                                    )
                                } else {
                                    Text(
                                        "Live query results",
                                        fontSize = 10.sp,
                                        color = c.textDim
                                    )
                                }
                            }
                            Icon(
                                imageVector = if (resultsExpanded) Icons.Rounded.ExpandMore else Icons.Rounded.ExpandLess,
                                contentDescription = if (resultsExpanded) "Collapse table" else "Expand table",
                                tint = c.textMid,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }

                    AnimatedVisibility(
                        visible = showGridBody,
                        enter = expandVertically() + fadeIn(),
                        exit = shrinkVertically() + fadeOut(),
                        modifier = Modifier.weight(1f).fillMaxWidth()
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 6.dp, vertical = 4.dp)
                        ) {
                            ResultsGridPanel(
                                tab = tab,
                                state = state,
                                vm = vm,
                                pane = "primary",
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    }
                }
            }
        }

        // Input Footer (with native selection + quick Paste/Copy/Clear actions)
        HorizontalDivider(color = c.border)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(c.bgSurface)
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            val activeModel = when (state.aiSettings.provider) {
                "openrouter" -> state.aiSettings.openrouterModel
                "nvidia" -> state.aiSettings.nvidiaModel
                else -> state.aiSettings.geminiModel
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    "${state.aiSettings.provider.replaceFirstChar { it.uppercase() }} · $activeModel",
                    fontFamily = FontFamily.Monospace,
                    fontSize = 10.sp,
                    color = c.textDim,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    InputToolMiniChip(
                        icon = Icons.Rounded.ContentPaste,
                        label = "Paste"
                    ) {
                        val clip = clipboard.getText()?.text
                        if (!clip.isNullOrEmpty()) {
                            inputPrompt = if (inputPrompt.isEmpty()) clip else "$inputPrompt $clip"
                        }
                    }
                    if (inputPrompt.isNotEmpty()) {
                        InputToolMiniChip(
                            icon = Icons.Rounded.ContentCopy,
                            label = "Copy"
                        ) {
                            vm.copyTextToClipboard(inputPrompt, "Input copied!")
                        }
                        InputToolMiniChip(
                            icon = Icons.Rounded.Close,
                            label = "Clear"
                        ) {
                            inputPrompt = ""
                        }
                    }
                }
            }
            Row(
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = inputPrompt,
                    onValueChange = { inputPrompt = it },
                    placeholder = { Text("Ask AI anything about your data…", fontSize = 12.sp, color = c.textDim) },
                    maxLines = 4,
                    modifier = Modifier.weight(1f)
                )
                Button(
                    onClick = {
                        val txt = inputPrompt
                        inputPrompt = ""
                        vm.sendAiChatMessage(txt)
                    },
                    enabled = inputPrompt.isNotBlank() && !state.aiIsSending,
                    colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = c.textInv),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.height(48.dp)
                ) {
                    Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = "Send", modifier = Modifier.size(18.dp))
                }
            }
        }
    }

    if (showContextPicker) {
        AiContextPickerDialog(
            schema = state.schema,
            currentMode = tab.aiContextMode,
            currentCustom = tab.aiContextSelection,
            onDismiss = { showContextPicker = false },
            onSelect = { mode, custom ->
                vm.setAiContextMode(mode, custom)
                showContextPicker = false
            }
        )
    }

    if (state.showAiSettingsModal) {
        AiSettingsModal(
            settings = state.aiSettings,
            onDismiss = { vm.openAiSettingsModal(false) },
            onSave = { vm.saveAiSettings(it) }
        )
    }

    if (state.showAiHistoryModal) {
        AiSessionsHistoryModal(
            sessions = state.aiSessions,
            onDismiss = { vm.openAiHistoryModal(false) },
            onRestore = { vm.restoreAiSession(it) },
            onDelete = { vm.deleteAiSession(it.id) }
        )
    }
}

@Composable
private fun InputToolMiniChip(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onClick: () -> Unit
) {
    val c = LocalQueriiColors.current
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(5.dp))
            .background(c.bgMuted)
            .border(1.dp, c.borderLight, RoundedCornerShape(5.dp))
            .clickable { onClick() }
            .padding(horizontal = 6.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Icon(icon, contentDescription = label, tint = c.textMid, modifier = Modifier.size(11.dp))
        Text(label, fontSize = 9.5.sp, fontWeight = FontWeight.SemiBold, color = c.textMid)
    }
}

@Composable
private fun AiUserBubble(
    text: String,
    onCopy: () -> Unit
) {
    val c = LocalQueriiColors.current
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.End,
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(0.86f)
                .clip(RoundedCornerShape(14.dp, 14.dp, 2.dp, 14.dp))
                .background(c.accent)
                .padding(horizontal = 12.dp, vertical = 9.dp)
        ) {
            SelectionContainer {
                Text(text, color = c.textInv, fontSize = 12.5.sp, lineHeight = 18.sp)
            }
        }
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(5.dp))
                .clickable { onCopy() }
                .padding(horizontal = 6.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy prompt", tint = c.textDim, modifier = Modifier.size(11.dp))
            Text("Copy", fontSize = 9.5.sp, color = c.textDim)
        }
    }
}

@Composable
private fun AiWelcomeCard(onSuggestionClick: (String) -> Unit) {
    val c = LocalQueriiColors.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(c.bgMuted)
            .border(1.dp, c.border, RoundedCornerShape(12.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text("✨ Querii Autonomous AI Agent", fontWeight = FontWeight.Bold, fontSize = 13.5.sp, color = c.textHead)
        Text(
            "Ask analytical questions, find join keys across tables, create sample tables, or generate complex CTE/window SQL. Queries execute live in your SQL Editor!",
            fontSize = 11.5.sp,
            color = c.textMid,
            lineHeight = 17.sp
        )
        listOf(
            "Summarize all tables, row counts, and potential JOIN relationships",
            "Find top 10 records and detect any anomalies or duplicates",
            "Create a summary breakdown grouped by category with totals and averages"
        ).forEach { chip ->
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(c.bgSurface)
                    .border(1.dp, c.border, RoundedCornerShape(8.dp))
                    .clickable { onSuggestionClick(chip) }
                    .padding(horizontal = 10.dp, vertical = 7.dp)
            ) {
                Text("💡 $chip", fontSize = 11.sp, color = c.accent)
            }
        }
    }
}

@Composable
private fun AiLiveStepperCard(steps: List<AiAgentStep>) {
    val c = LocalQueriiColors.current
    val infinite = rememberInfiniteTransition(label = "aiPulse")
    val pulse by infinite.animateFloat(
        initialValue = 0.6f,
        targetValue = 1.15f,
        animationSpec = infiniteRepeatable(tween(900, easing = LinearEasing), RepeatMode.Reverse),
        label = "pulseScale"
    )
    val dotAlpha by infinite.animateFloat(
        initialValue = 0.4f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(tween(900), RepeatMode.Reverse),
        label = "pulseAlpha"
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(c.bgMuted)
            .border(1.dp, c.accent.copy(alpha = 0.5f), RoundedCornerShape(12.dp))
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                Box(
                    modifier = Modifier
                        .size(9.dp)
                        .scale(pulse)
                        .alpha(dotAlpha)
                        .clip(CircleShape)
                        .background(c.accent)
                )
                Text("AI Agent Running", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = c.textHead)
            }
            val latest = steps.lastOrNull()
            val badgeText = when (latest?.status) {
                "executing" -> "Step ${latest.stepIndex}: ${latest.action}"
                "error" -> "Step ${latest.stepIndex}: Self-Correcting"
                "done" -> "Step ${latest.stepIndex}: Verified"
                else -> "Planning…"
            }
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(c.accentBg)
                    .border(1.dp, c.border, RoundedCornerShape(999.dp))
                    .padding(horizontal = 8.dp, vertical = 2.dp)
            ) {
                Text(badgeText, fontFamily = FontFamily.Monospace, fontSize = 10.sp, color = c.accent, fontWeight = FontWeight.Bold)
            }
        }

        steps.forEach { s ->
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(c.bgSurface)
                    .border(1.dp, c.borderLight, RoundedCornerShape(8.dp))
                    .padding(8.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    when (s.status) {
                        "executing" -> CircularProgressIndicator(modifier = Modifier.size(12.dp), strokeWidth = 2.dp, color = c.accent)
                        "done" -> Icon(Icons.Rounded.Check, contentDescription = null, tint = c.ok, modifier = Modifier.size(14.dp))
                        "error" -> Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = c.warn, modifier = Modifier.size(14.dp))
                        else -> Text("🧠", fontSize = 12.sp)
                    }
                    Text(
                        text = if (s.action.isNotBlank()) "⚡ ${s.action}" else "Thinking",
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        fontSize = 10.5.sp,
                        color = if (s.status == "error") c.danger else c.accent
                    )
                }
                if (s.thought.isNotBlank()) {
                    Text(s.thought, fontSize = 10.5.sp, color = c.textMid, maxLines = 3, overflow = TextOverflow.Ellipsis)
                }
                if (s.observation.isNotBlank()) {
                    Text(
                        s.observation.take(180),
                        fontFamily = FontFamily.Monospace,
                        fontSize = 9.5.sp,
                        color = c.textDim,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun AiAssistantBubble(
    msg: AiChatMessage,
    vm: QueriiViewModel,
    onSqlExecutedInline: () -> Unit = {}
) {
    val c = LocalQueriiColors.current
    var showReasoning by remember { mutableStateOf(false) }
    var showSteps by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxWidth(0.96f)
            .clip(RoundedCornerShape(14.dp, 14.dp, 14.dp, 2.dp))
            .background(c.bgMuted)
            .border(1.dp, c.border, RoundedCornerShape(14.dp, 14.dp, 14.dp, 2.dp))
            .padding(11.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Assistant Header with 1-tap Full Copy button
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("✨ Querii AI", fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = c.accent)
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(c.bgSurface)
                    .border(1.dp, c.borderLight, RoundedCornerShape(6.dp))
                    .clickable {
                        vm.copyTextToClipboard(msg.content.trim(), "Response copied!")
                    }
                    .padding(horizontal = 7.dp, vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy response", tint = c.textBody, modifier = Modifier.size(12.dp))
                Text("Copy", fontSize = 10.sp, fontWeight = FontWeight.SemiBold, color = c.textBody)
            }
        }

        if (msg.reasoning.isNotBlank()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(c.bgSurface)
                    .border(1.dp, c.borderLight, RoundedCornerShape(8.dp))
                    .clickable { showReasoning = !showReasoning }
                    .padding(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        if (showReasoning) "🧠 Hide Reasoning Process" else "🧠 Show Reasoning Process",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = c.textMid
                    )
                    if (showReasoning) {
                        Icon(
                            Icons.Rounded.ContentCopy,
                            contentDescription = "Copy reasoning",
                            tint = c.textDim,
                            modifier = Modifier.size(13.dp).clickable {
                                vm.copyTextToClipboard(msg.reasoning, "Reasoning copied!")
                            }
                        )
                    }
                }
                AnimatedVisibility(visible = showReasoning) {
                    SelectionContainer {
                        Text(msg.reasoning, fontSize = 10.5.sp, color = c.textDim, modifier = Modifier.padding(top = 6.dp))
                    }
                }
            }
        }

        if (msg.agentSteps.isNotEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(c.bgSurface)
                    .border(1.dp, c.borderLight, RoundedCornerShape(8.dp))
                    .clickable { showSteps = !showSteps }
                    .padding(8.dp)
            ) {
                Text(
                    "⚡ Dynamic Inspection (${msg.agentSteps.size} step${if (msg.agentSteps.size > 1) "s" else ""})",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = c.accent
                )
                AnimatedVisibility(visible = showSteps) {
                    SelectionContainer {
                        Column(modifier = Modifier.padding(top = 6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            msg.agentSteps.forEach { step ->
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(c.bgMuted)
                                        .padding(6.dp)
                                ) {
                                    Text("🔍 ${step.action} ${step.inputJson}", fontFamily = FontFamily.Monospace, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = c.accent)
                                    if (step.observation.isNotBlank()) {
                                        Text(step.observation.take(260), fontFamily = FontFamily.Monospace, fontSize = 9.5.sp, color = c.textDim)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        if (msg.content.isNotBlank()) {
            MarkdownMessageContent(
                markdown = msg.content,
                textColor = c.textHead,
                onCopyText = { text, toastMsg -> vm.copyTextToClipboard(text, toastMsg) },
                onRunSqlInline = { sql ->
                    vm.runAiSqlInline(sql)
                    onSqlExecutedInline()
                },
                onPasteSqlToWorkbench = { sql -> vm.loadAiSqlToEditor(sql, runImmediately = false) },
                onRunSqlInWorkbench = { sql -> vm.loadAiSqlToEditor(sql, runImmediately = true) }
            )
        }
    }
}

@Composable
private fun AiContextPickerDialog(
    schema: List<TableSchema>,
    currentMode: String,
    currentCustom: List<String>,
    onDismiss: () -> Unit,
    onSelect: (mode: String, custom: List<String>) -> Unit
) {
    val c = LocalQueriiColors.current
    var mode by remember { mutableStateOf(currentMode) }
    var chosen by remember { mutableStateOf(currentCustom.toSet()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = c.bgSurface,
        title = { Text("AI Context Tables", fontWeight = FontWeight.Bold, color = c.textHead) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState())) {
                listOf(
                    "__ALL__" to "All Tables in DB",
                    "__ACTIVE__" to "Active Table Only",
                    "__NONE__" to "No Tables (Inspect on demand)"
                ).forEach { (id, lbl) ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(7.dp))
                            .background(if (mode == id) c.accentBg else c.bgMuted)
                            .clickable { mode = id }
                            .padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(lbl, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = if (mode == id) c.accent else c.textHead)
                    }
                }
                HorizontalDivider(color = c.border, modifier = Modifier.padding(vertical = 4.dp))
                Text("Or pick specific tables:", fontSize = 10.5.sp, color = c.textDim)
                schema.forEach { tbl ->
                    val checked = mode == "__CUSTOM__" && tbl.table in chosen
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                mode = "__CUSTOM__"
                                chosen = if (tbl.table in chosen) chosen - tbl.table else chosen + tbl.table
                            },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(checked = checked, onCheckedChange = {
                            mode = "__CUSTOM__"
                            chosen = if (it) chosen + tbl.table else chosen - tbl.table
                        })
                        Text(tbl.table, fontFamily = FontFamily.Monospace, fontSize = 12.sp, color = c.textHead)
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSelect(mode, chosen.toList()) },
                colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = c.textInv)
            ) { Text("Apply") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel", color = c.textMid) } }
    )
}

@Composable
fun AiSettingsModal(
    settings: AiSettings,
    onDismiss: () -> Unit,
    onSave: (AiSettings) -> Unit
) {
    val c = LocalQueriiColors.current
    var draft by remember(settings) { mutableStateOf(settings) }
    var showOpenRouterModelMenu by remember { mutableStateOf(false) }
    var showGeminiModelMenu by remember { mutableStateOf(false) }
    var showNvidiaModelMenu by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = c.bgSurface,
        title = { Text("✨ AI Assistant Settings", fontWeight = FontWeight.Bold, color = c.textHead) },
        text = {
            Column(
                modifier = Modifier.heightIn(max = 460.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("ACTIVE PROVIDER", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = c.textDim)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    AiProvider.entries.forEach { p ->
                        val active = draft.provider == p.id
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(7.dp))
                                .background(if (active) c.accentBg else c.bgMuted)
                                .border(1.dp, if (active) c.accent else c.border, RoundedCornerShape(7.dp))
                                .clickable { draft = draft.copy(provider = p.id) }
                                .padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(p.displayName, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = if (active) c.accent else c.textBody, maxLines = 1)
                        }
                    }
                }

                // OpenRouter
                ProviderKeyCard(
                    title = "OpenRouter API",
                    apiKey = draft.openrouterKey,
                    onKeyChange = { draft = draft.copy(openrouterKey = it) },
                    placeholder = "sk-or-v1-...",
                    model = draft.openrouterModel,
                    modelOptions = listOf(
                        "openrouter/free",
                        "nvidia/nemotron-3-ultra-550b-a55b:free",
                        "google/gemma-4-31b-it:free",
                        "google/gemma-4-26b-a4b-it:free"
                    ),
                    expanded = showOpenRouterModelMenu,
                    onToggleExpand = { showOpenRouterModelMenu = !showOpenRouterModelMenu },
                    onModelSelected = { draft = draft.copy(openrouterModel = it); showOpenRouterModelMenu = false }
                )

                // Gemini
                ProviderKeyCard(
                    title = "Google Gemini API",
                    apiKey = draft.geminiKey,
                    onKeyChange = { draft = draft.copy(geminiKey = it) },
                    placeholder = "AIzaSy...",
                    model = draft.geminiModel,
                    modelOptions = listOf("gemini-2.5-flash", "gemini-2.0-flash", "gemini-1.5-flash", "gemini-1.5-pro"),
                    expanded = showGeminiModelMenu,
                    onToggleExpand = { showGeminiModelMenu = !showGeminiModelMenu },
                    onModelSelected = { draft = draft.copy(geminiModel = it); showGeminiModelMenu = false }
                )

                // NVIDIA
                ProviderKeyCard(
                    title = "NVIDIA NIM API",
                    apiKey = draft.nvidiaKey,
                    onKeyChange = { draft = draft.copy(nvidiaKey = it) },
                    placeholder = "nvapi-...",
                    model = draft.nvidiaModel,
                    modelOptions = listOf(
                        "nvidia/nemotron-3-ultra-550b-a55b",
                        "meta/llama-3.3-70b-instruct",
                        "meta/llama-3.1-70b-instruct"
                    ),
                    expanded = showNvidiaModelMenu,
                    onToggleExpand = { showNvidiaModelMenu = !showNvidiaModelMenu },
                    onModelSelected = { draft = draft.copy(nvidiaModel = it); showNvidiaModelMenu = false }
                )

                // Fallback Priority Queue
                Text("⚡ FALLBACK PRIORITY QUEUE", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = c.textDim)
                draft.fallbackChain.forEachIndexed { idx, pId ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(7.dp))
                            .background(c.bgMuted)
                            .border(1.dp, c.border, RoundedCornerShape(7.dp))
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("${idx + 1}. ${AiProvider.fromId(pId).displayName}", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = c.textHead)
                        Row {
                            IconButton(
                                onClick = {
                                    if (idx > 0) {
                                        val m = draft.fallbackChain.toMutableList()
                                        val tmp = m[idx - 1]; m[idx - 1] = m[idx]; m[idx] = tmp
                                        draft = draft.copy(fallbackChain = m)
                                    }
                                },
                                enabled = idx > 0,
                                modifier = Modifier.size(28.dp)
                            ) { Icon(Icons.Rounded.ArrowUpward, contentDescription = null, modifier = Modifier.size(16.dp)) }
                            IconButton(
                                onClick = {
                                    if (idx < draft.fallbackChain.lastIndex) {
                                        val m = draft.fallbackChain.toMutableList()
                                        val tmp = m[idx + 1]; m[idx + 1] = m[idx]; m[idx] = tmp
                                        draft = draft.copy(fallbackChain = m)
                                    }
                                },
                                enabled = idx < draft.fallbackChain.lastIndex,
                                modifier = Modifier.size(28.dp)
                            ) { Icon(Icons.Rounded.ArrowDownward, contentDescription = null, modifier = Modifier.size(16.dp)) }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(draft) },
                colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = c.textInv)
            ) { Text("Save AI Settings", fontWeight = FontWeight.Bold) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel", color = c.textMid) } }
    )
}

@Composable
private fun ProviderKeyCard(
    title: String,
    apiKey: String,
    onKeyChange: (String) -> Unit,
    placeholder: String,
    model: String,
    modelOptions: List<String>,
    expanded: Boolean,
    onToggleExpand: () -> Unit,
    onModelSelected: (String) -> Unit
) {
    val c = LocalQueriiColors.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(c.bgMuted)
            .border(1.dp, c.border, RoundedCornerShape(8.dp))
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(title, fontWeight = FontWeight.Bold, fontSize = 12.sp, color = c.textHead)
        OutlinedTextField(
            value = apiKey,
            onValueChange = onKeyChange,
            placeholder = { Text(placeholder, fontSize = 11.sp) },
            visualTransformation = PasswordVisualTransformation(),
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        Box {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(6.dp))
                    .background(c.bgSurface)
                    .border(1.dp, c.border, RoundedCornerShape(6.dp))
                    .clickable { onToggleExpand() }
                    .padding(horizontal = 8.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(model, fontFamily = FontFamily.Monospace, fontSize = 11.sp, color = c.textHead, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                Icon(Icons.Rounded.ArrowDropDown, contentDescription = null, tint = c.textDim, modifier = Modifier.size(16.dp))
            }
            DropdownMenu(expanded = expanded, onDismissRequest = onToggleExpand, modifier = Modifier.background(c.bgSurface)) {
                modelOptions.forEach { m ->
                    DropdownMenuItem(text = { Text(m, fontFamily = FontFamily.Monospace, fontSize = 11.sp, color = c.textHead) }, onClick = { onModelSelected(m) })
                }
            }
        }
    }
}

@Composable
fun AiSessionsHistoryModal(
    sessions: List<AiChatSession>,
    onDismiss: () -> Unit,
    onRestore: (AiChatSession) -> Unit,
    onDelete: (AiChatSession) -> Unit
) {
    val c = LocalQueriiColors.current
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = c.bgSurface,
        title = { Text("📜 AI Conversation History", fontWeight = FontWeight.Bold, color = c.textHead) },
        text = {
            if (sessions.isEmpty()) {
                Text("No saved AI sessions yet.", fontSize = 12.sp, color = c.textDim)
            } else {
                LazyColumn(modifier = Modifier.heightIn(max = 360.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(sessions, key = { it.id }) { sess ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(c.bgMuted)
                                .border(1.dp, c.border, RoundedCornerShape(8.dp))
                                .clickable { onRestore(sess) }
                                .padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(sess.title, fontWeight = FontWeight.Bold, fontSize = 12.sp, color = c.textHead, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("${sess.provider} · ${sess.messages.size} msgs · ${sess.updatedAt}", fontSize = 10.sp, color = c.textDim)
                            }
                            IconButton(onClick = { onDelete(sess) }, modifier = Modifier.size(28.dp)) {
                                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete", tint = c.danger, modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close", color = c.textMid) }
        }
    )
}
