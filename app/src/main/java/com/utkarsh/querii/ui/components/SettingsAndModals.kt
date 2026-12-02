package com.utkarsh.querii.ui.components

import android.graphics.BitmapFactory
import android.util.Base64
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.utkarsh.querii.R
import com.utkarsh.querii.core.PdfExporter
import com.utkarsh.querii.model.DestructiveActionInfo
import com.utkarsh.querii.model.ToastLevel
import com.utkarsh.querii.ui.QueriiUiState
import com.utkarsh.querii.ui.QueriiViewModel
import com.utkarsh.querii.ui.theme.LocalQueriiColors
import com.utkarsh.querii.ui.theme.QueriiThemes
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsModal(
    state: QueriiUiState,
    vm: QueriiViewModel,
    onPickBannerLogo: () -> Unit,
    onPickSquareLogo: () -> Unit
) {
    if (!state.showSettingsModal) return
    val c = LocalQueriiColors.current
    var activeTab by remember(state.settingsInitialTab) { mutableIntStateOf(state.settingsInitialTab) }
    var draftOrgName by remember(state.orgName) { mutableStateOf(state.orgName) }
    var draftPdfDev by remember(state.pdfDevModeEnabled) { mutableStateOf(state.pdfDevModeEnabled) }
    var draftDefaultCss by remember(state.pdfDefaultCss) { mutableStateOf(state.pdfDefaultCss) }
    var rawSql by remember { mutableStateOf("") }
    var confirmDangerAction by remember { mutableStateOf<String?>(null) }

    Dialog(
        onDismissRequest = { vm.closeSettings() },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .heightIn(max = 720.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(c.bgSurface)
                .border(1.dp, c.border, RoundedCornerShape(14.dp))
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().background(c.bgBase).padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Settings", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = c.textHead)
                Icon(Icons.Rounded.Close, contentDescription = "Close", tint = c.textMid, modifier = Modifier.clickable { vm.closeSettings() })
            }
            HorizontalDivider(color = c.border)

            ScrollableTabRow(
                selectedTabIndex = activeTab,
                containerColor = c.bgMuted,
                contentColor = c.accent,
                edgePadding = 4.dp
            ) {
                listOf("Organisation", "PDF Style", "Theme", "Query Log", "⚠️ Advanced", "About").forEachIndexed { idx, lbl ->
                    Tab(
                        selected = activeTab == idx,
                        onClick = { activeTab = idx },
                        text = {
                            Text(
                                lbl,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (idx == 4) c.danger else if (activeTab == idx) c.accent else c.textMid
                            )
                        }
                    )
                }
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(14.dp)
            ) {
                when (activeTab) {
                    // 0. Organisation
                    0 -> Column(
                        modifier = Modifier.verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text("Organisation name appears in the top bar. Logos appear at top of exported PDFs.", fontSize = 11.5.sp, color = c.textDim)
                        OutlinedTextField(
                            value = draftOrgName,
                            onValueChange = { draftOrgName = it },
                            label = { Text("Organisation name") },
                            placeholder = { Text("e.g. Acme Corp") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        LogoPickerRow(
                            title = "Banner logo",
                            subtitle = "Wide / rectangular header",
                            b64 = state.orgLogoBannerB64,
                            isCircle = false,
                            onUpload = onPickBannerLogo,
                            onRemove = { vm.clearLogo(isSquare = false) }
                        )
                        LogoPickerRow(
                            title = "Square logo",
                            subtitle = "1:1 ratio (PDF circle watermark)",
                            b64 = state.orgLogoSquareB64,
                            isCircle = true,
                            onUpload = onPickSquareLogo,
                            onRemove = { vm.clearLogo(isSquare = true) }
                        )
                    }

                    // 1. PDF Style
                    1 -> Column(
                        modifier = Modifier.verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Developer mode", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = c.textHead)
                                Text("Show CSS editor in PDF export dialog", fontSize = 10.5.sp, color = c.textDim)
                            }
                            Switch(checked = draftPdfDev, onCheckedChange = { draftPdfDev = it })
                        }
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            listOf("executive" to "🏢 Slate", "minimal" to "📰 Minimal", "emerald" to "🌲 Emerald", "tech" to "🟣 Tech", "compact" to "📏 Compact").forEach { (k, lbl) ->
                                PresetChip(lbl) { draftDefaultCss = PdfExporter.PDF_PRESETS[k].orEmpty() }
                            }
                        }
                        OutlinedTextField(
                            value = draftDefaultCss,
                            onValueChange = { draftDefaultCss = it },
                            label = { Text("Default Custom CSS") },
                            textStyle = androidx.compose.ui.text.TextStyle(fontFamily = FontFamily.Monospace, fontSize = 10.5.sp),
                            minLines = 6,
                            maxLines = 10,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    // 2. Theme (7 Themes + UI Scale)
                    2 -> Column(
                        modifier = Modifier.verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text("Tap a theme to apply instantly.", fontSize = 11.5.sp, color = c.textDim)
                        QueriiThemes.ALL.forEach { theme ->
                            val isActive = state.themeId == theme.id
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (isActive) c.accentBg else c.bgMuted)
                                    .border(if (isActive) 2.dp else 1.dp, if (isActive) c.accent else c.border, RoundedCornerShape(10.dp))
                                    .clickable { vm.applyTheme(theme.id) }
                                    .padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                // Mini swatch preview
                                Column(
                                    modifier = Modifier
                                        .size(46.dp, 36.dp)
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(theme.bgBase)
                                        .border(1.dp, theme.border, RoundedCornerShape(6.dp))
                                ) {
                                    Box(modifier = Modifier.fillMaxWidth().height(7.dp).background(theme.accent))
                                    Box(modifier = Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                                        Text("Aa", fontSize = 10.sp, fontFamily = FontFamily.Monospace, color = theme.textHead, fontWeight = FontWeight.Bold)
                                    }
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(theme.label, fontWeight = FontWeight.Bold, fontSize = 13.sp, color = c.textHead)
                                    Text(theme.desc, fontSize = 10.5.sp, color = c.textMid)
                                }
                                if (isActive) {
                                    Text("✓", fontWeight = FontWeight.ExtraBold, fontSize = 15.sp, color = c.accent)
                                }
                            }
                        }

                        HorizontalDivider(color = c.border)
                        Text("UI Scale: ${(state.uiScale * 100).roundToInt()}%", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = c.textHead)
                        Slider(
                            value = state.uiScale,
                            onValueChange = { vm.setUiScale((it * 10).roundToInt() / 10f) },
                            valueRange = 0.7f..1.4f,
                            colors = SliderDefaults.colors(thumbColor = c.accent, activeTrackColor = c.accent)
                        )
                    }

                    // 3. Query Log (up to 500)
                    3 -> Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            CompactInput(
                                value = state.queryLogSearch,
                                onValueChange = { vm.setQueryLogSearch(it) },
                                placeholder = "🔍 Search query history…",
                                modifier = Modifier.weight(1f)
                            )
                            Text("Clear Log", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = c.danger, modifier = Modifier.clickable { vm.clearQueryLog() })
                        }
                        val filteredLogs = remember(state.queryLogs, state.queryLogSearch) {
                            if (state.queryLogSearch.isBlank()) state.queryLogs
                            else state.queryLogs.filter { it.sqlText.contains(state.queryLogSearch, true) }
                        }
                        if (filteredLogs.isEmpty()) {
                            Box(modifier = Modifier.fillMaxWidth().height(200.dp), contentAlignment = Alignment.Center) {
                                Text("No logged queries yet.", fontSize = 12.sp, color = c.textDim)
                            }
                        } else {
                            LazyColumn(modifier = Modifier.heightIn(max = 380.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                items(filteredLogs, key = { it.id }) { entry ->
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(c.bgMuted)
                                            .border(1.dp, c.border, RoundedCornerShape(8.dp))
                                            .clickable { vm.useQueryLogEntry(entry) }
                                            .padding(9.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                            Text("${entry.source.uppercase()} · ${entry.rowCount} rows", fontSize = 9.5.sp, fontWeight = FontWeight.Bold, color = c.accent)
                                            Text(entry.ranAt, fontSize = 9.5.sp, color = c.textDim)
                                        }
                                        Text(entry.sqlText, fontFamily = FontFamily.Monospace, fontSize = 10.5.sp, color = c.textHead, maxLines = 3, overflow = TextOverflow.Ellipsis)
                                    }
                                }
                            }
                        }
                    }

                    // 4. Advanced / Database Admin
                    4 -> Column(
                        modifier = Modifier.verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(c.dangerBg)
                                .border(1.dp, c.danger.copy(alpha = 0.4f), RoundedCornerShape(8.dp))
                                .padding(10.dp)
                        ) {
                            Text("⚠️ Developer Database Access — All SQL runs directly on querii.db (${state.dbSizeLabel}). No undo.", fontSize = 11.sp, color = c.danger)
                        }
                        OutlinedTextField(
                            value = rawSql,
                            onValueChange = { rawSql = it },
                            label = { Text("Raw SQL Console") },
                            textStyle = androidx.compose.ui.text.TextStyle(fontFamily = FontFamily.Monospace, fontSize = 11.5.sp),
                            minLines = 3,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = { vm.runAdvancedRawSql(rawSql) },
                                colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = c.textInv)
                            ) {
                                Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Run SQL", fontSize = 12.sp)
                            }
                            OutlinedButton(onClick = { rawSql = "" }) { Text("Clear", color = c.textMid) }
                        }
                        if (state.advancedSqlResult.isNotBlank()) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = 150.dp)
                                    .verticalScroll(rememberScrollState())
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(c.bgMuted)
                                    .border(1.dp, c.border, RoundedCornerShape(6.dp))
                                    .padding(8.dp)
                            ) {
                                Text(state.advancedSqlResult, fontFamily = FontFamily.Monospace, fontSize = 10.5.sp, color = c.textHead)
                            }
                        }

                        HorizontalDivider(color = c.border)
                        Text("DANGER ZONE", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = c.danger)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = { confirmDangerAction = "drop_all" }) {
                                Text("🗑 Drop All Tables", fontSize = 11.sp, color = c.danger)
                            }
                            OutlinedButton(onClick = { vm.vacuumDatabase() }) {
                                Text("🔧 VACUUM DB", fontSize = 11.sp, color = c.textHead)
                            }
                            Button(
                                onClick = { confirmDangerAction = "delete_db" },
                                colors = ButtonDefaults.buttonColors(containerColor = c.danger, contentColor = Color.White)
                            ) {
                                Text("💣 Delete Database", fontSize = 11.sp)
                            }
                        }
                    }

                    // 5. About
                    5 -> Column(
                        modifier = Modifier.verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Image(
                                painter = painterResource(id = R.drawable.querii_logo),
                                contentDescription = "Querii Icon",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.size(54.dp).clip(RoundedCornerShape(12.dp)).border(1.dp, c.border, RoundedCornerShape(12.dp))
                            )
                            Column {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text("Querii", fontWeight = FontWeight.ExtraBold, fontSize = 19.sp, color = c.textHead)
                                    Box(modifier = Modifier.clip(RoundedCornerShape(999.dp)).background(c.accentBg).padding(horizontal = 7.dp, vertical = 2.dp)) {
                                        Text("v5.0-beta", fontSize = 10.sp, fontFamily = FontFamily.Monospace, color = c.accent, fontWeight = FontWeight.Bold)
                                    }
                                }
                                Text("Local-First SQL Analytics Workstation & Vector PDF Studio", fontSize = 11.sp, color = c.textDim)
                            }
                        }

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(c.accentBg)
                                .border(1.dp, c.accent.copy(alpha = 0.4f), RoundedCornerShape(10.dp))
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text("⚡ Crafted with Passion by Heisenberg", fontWeight = FontWeight.Bold, fontSize = 12.5.sp, color = c.textHead)
                            Text(
                                "\"I started building this to learn SQL myself — it's funny building a tool where people explore databases when I didn't even know how to write a simple SELECT query at the beginning! Don't be afraid to experiment, write queries, inspect schemas, and break things.\"",
                                fontSize = 11.sp,
                                color = c.textBody,
                                lineHeight = 16.sp
                            )
                        }

                        Text("Core Capabilities", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = c.textHead)
                        listOf(
                            "1. Multi-Format Ingestion" to "CSV, TSV, XLS (BIFF8, XML 2003, HTML table), XLSX, XLSM, ODS, JSON, and SQLite files with instant type inference.",
                            "2. Visual Filter & JOIN Builder" to "Nested (A AND B) OR (C AND D) boolean trees, column-to-column comparisons, multi-table LEFT JOINs, GROUP BY & HAVING.",
                            "3. Full Embedded SQLite 3.49" to "WAL mode, 256MB memory-mapped I/O, CTEs, Window functions, atomic multi-statement execution, and toddler-proof destructive query guard.",
                            "4. Autonomous ReAct AI Agent" to "Multi-provider failover (OpenRouter, Gemini, NVIDIA NIM), 13 sandboxed tools, live stepper, and sequential in-editor execution.",
                            "5. Vector PDF Studio & Ultra Dev Mode" to "Libron typography, A4/A3/Letter Portrait/Landscape, continuous mode, live WebView preview, CSS presets, and PDF Design AI Bot."
                        ).forEach { (title, desc) ->
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(c.bgMuted)
                                    .padding(9.dp)
                            ) {
                                Text(title, fontWeight = FontWeight.Bold, fontSize = 11.5.sp, color = c.accent)
                                Text(desc, fontSize = 10.5.sp, color = c.textBody, lineHeight = 15.sp)
                            }
                        }
                    }
                }
            }

            HorizontalDivider(color = c.border)
            Row(
                modifier = Modifier.fillMaxWidth().background(c.bgBase).padding(12.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                TextButton(onClick = { vm.closeSettings() }) { Text("Close", color = c.textMid) }
                if (activeTab == 0 || activeTab == 1) {
                    Button(
                        onClick = { vm.saveOrgAndPdfSettings(draftOrgName, draftPdfDev, draftDefaultCss) },
                        colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = c.textInv)
                    ) { Text("Save Settings", fontWeight = FontWeight.Bold) }
                }
            }
        }
    }

    confirmDangerAction?.let { action ->
        AlertDialog(
            onDismissRequest = { confirmDangerAction = null },
            containerColor = c.bgSurface,
            title = { Text("⚠️ Confirm Action", fontWeight = FontWeight.Bold, color = c.danger) },
            text = {
                Text(
                    if (action == "drop_all") "Drop ALL user-imported tables? Settings and query logs will remain."
                    else "DELETE THE ENTIRE DATABASE? All tables, logs, settings, and AI sessions will be permanently erased!",
                    color = c.textBody
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (action == "drop_all") vm.dropAllImportedTables() else vm.deleteEntireDatabase()
                        confirmDangerAction = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = c.danger, contentColor = Color.White)
                ) { Text("Confirm") }
            },
            dismissButton = { TextButton(onClick = { confirmDangerAction = null }) { Text("Cancel", color = c.textMid) } }
        )
    }
}

@Composable
private fun LogoPickerRow(
    title: String,
    subtitle: String,
    b64: String,
    isCircle: Boolean,
    onUpload: () -> Unit,
    onRemove: () -> Unit
) {
    val c = LocalQueriiColors.current
    val bmp = remember(b64) {
        if (b64.isBlank()) null
        else runCatching {
            val bytes = Base64.decode(b64, Base64.DEFAULT)
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        }.getOrNull()
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(c.bgMuted)
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, fontWeight = FontWeight.SemiBold, fontSize = 12.sp, color = c.textHead)
            Text(subtitle, fontSize = 10.sp, color = c.textDim)
        }
        if (bmp != null) {
            Image(
                bitmap = bmp.asImageBitmap(),
                contentDescription = title,
                contentScale = if (isCircle) ContentScale.Crop else ContentScale.Fit,
                modifier = Modifier
                    .size(if (isCircle) 36.dp else 64.dp, 36.dp)
                    .clip(if (isCircle) CircleShape else RoundedCornerShape(4.dp))
                    .border(1.dp, c.border, if (isCircle) CircleShape else RoundedCornerShape(4.dp))
            )
        }
        OutlinedButton(onClick = onUpload, contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 10.dp, vertical = 4.dp)) {
            Text("Upload", fontSize = 11.sp, color = c.accent)
        }
        if (bmp != null) {
            TextButton(onClick = onRemove) { Text("Remove", fontSize = 11.sp, color = c.danger) }
        }
    }
}

@Composable
fun DestructiveSafetyModal(
    info: DestructiveActionInfo,
    countdownSeconds: Int,
    onCancel: () -> Unit,
    onConfirm: () -> Unit
) {
    val c = LocalQueriiColors.current
    AlertDialog(
        onDismissRequest = onCancel,
        containerColor = c.bgSurface,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = c.danger)
                Text("High-Risk Action Warning", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = c.danger)
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(c.dangerBg)
                        .border(1.dp, c.danger, RoundedCornerShape(8.dp))
                        .padding(10.dp)
                ) {
                    Text(info.badge, fontWeight = FontWeight.Bold, fontSize = 12.sp, color = c.danger)
                }
                if (info.rowCount >= 0) {
                    Text(
                        "⚠️ IMPACT WARNING: Table \"${info.table}\" currently contains ${info.rowCount} rows.",
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp,
                        color = c.warn
                    )
                }
                Text(info.detail, fontSize = 12.sp, color = c.textBody, lineHeight = 17.sp)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(6.dp))
                        .background(c.bgMuted)
                        .border(1.dp, c.border, RoundedCornerShape(6.dp))
                        .padding(8.dp)
                ) {
                    Text(info.sql, fontFamily = FontFamily.Monospace, fontSize = 11.sp, color = c.textHead)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                enabled = countdownSeconds == 0,
                colors = ButtonDefaults.buttonColors(containerColor = c.danger, contentColor = Color.White)
            ) {
                Text(
                    if (countdownSeconds > 0) "Wait (${countdownSeconds}s)…" else "⚠️ Execute Destructive Query",
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp
                )
            }
        },
        dismissButton = {
            OutlinedButton(onClick = onCancel) { Text("Cancel (Keep Safe)", color = c.textHead) }
        }
    )
}

@Composable
fun FloatingToastOverlay(
    state: QueriiUiState,
    vm: QueriiViewModel,
    modifier: Modifier = Modifier
) {
    val c = LocalQueriiColors.current
    AnimatedVisibility(
        visible = state.toast != null,
        enter = slideInVertically { it } + fadeIn(),
        exit = slideOutVertically { it } + fadeOut(),
        modifier = modifier
    ) {
        state.toast?.let { t ->
            val bg = when (t.level) {
                ToastLevel.SUCCESS -> c.ok
                ToastLevel.ERROR -> c.danger
                ToastLevel.WARN -> c.warn
                ToastLevel.INFO -> c.textHead
            }
            val fg = if (t.level == ToastLevel.WARN) Color.Black else Color.White
            val showFileActions = (t.text.startsWith("PDF exported:") || t.text.startsWith("Saved CSV:")) && state.lastExportedFile != null

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(bg)
                    .clickable { vm.dismissToast() }
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = t.text,
                    color = fg,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f)
                )
                if (showFileActions && state.lastExportedFile != null) {
                    Icon(
                        Icons.Rounded.OpenInNew,
                        contentDescription = "Open File",
                        tint = fg,
                        modifier = Modifier.size(20.dp).clickable { vm.openSavedFile(state.lastExportedFile) }
                    )
                    Icon(
                        Icons.Rounded.Share,
                        contentDescription = "Share File",
                        tint = fg,
                        modifier = Modifier.size(20.dp).clickable { vm.shareSavedFile(state.lastExportedFile) }
                    )
                }
            }
        }
    }
}
