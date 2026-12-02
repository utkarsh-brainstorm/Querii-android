package com.utkarsh.querii.ui.components

import android.annotation.SuppressLint
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material.icons.rounded.Undo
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.utkarsh.querii.core.PdfExporter
import com.utkarsh.querii.ui.QueriiUiState
import com.utkarsh.querii.ui.QueriiViewModel
import com.utkarsh.querii.ui.theme.LocalQueriiColors
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PdfExportDialog(
    state: QueriiUiState,
    vm: QueriiViewModel
) {
    val c = LocalQueriiColors.current
    val cfg = state.pdfConfig
    var showSaveStyleDialog by remember { mutableStateOf(false) }

    Dialog(
        onDismissRequest = { vm.closePdfExportModal() },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .heightIn(max = 700.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(c.bgSurface)
                .border(1.dp, c.border, RoundedCornerShape(14.dp))
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().background(c.bgBase).padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("📄 Export PDF", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = c.textHead)
                Icon(Icons.Rounded.Close, contentDescription = "Close", tint = c.textMid, modifier = Modifier.clickable { vm.closePdfExportModal() })
            }
            HorizontalDivider(color = c.border)

            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = cfg.title,
                    onValueChange = { v -> vm.updatePdfConfig { it.copy(title = v) } },
                    label = { Text("Report Title") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = cfg.orgName,
                        onValueChange = { v -> vm.updatePdfConfig { it.copy(orgName = v) } },
                        label = { Text("Organisation") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(
                            checked = cfg.includeLogo,
                            onCheckedChange = { v -> vm.updatePdfConfig { it.copy(includeLogo = v) } }
                        )
                        Text("Logo", fontSize = 11.5.sp, color = c.textHead)
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(c.bgMuted)
                        .border(1.dp, c.borderLight, RoundedCornerShape(8.dp))
                        .padding(horizontal = 10.dp, vertical = 8.dp)
                ) {
                    Text("📁 Save Location: Download/Querii/ (Android Downloads)", fontSize = 11.sp, color = c.textMid)
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OptionPickerDropdown(
                        label = "Page Size",
                        current = cfg.pageSize,
                        options = listOf("A4", "A3", "Letter"),
                        onSelect = { v -> vm.updatePdfConfig { it.copy(pageSize = v) } },
                        modifier = Modifier.weight(1f)
                    )
                    OptionPickerDropdown(
                        label = "Orientation",
                        current = cfg.orientation.replaceFirstChar { it.uppercase() },
                        options = listOf("portrait", "landscape"),
                        onSelect = { v -> vm.updatePdfConfig { it.copy(orientation = v) } },
                        modifier = Modifier.weight(1f)
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OptionPickerDropdown(
                        label = "Content Scale",
                        current = "${(cfg.scale * 100).roundToInt()}%",
                        options = listOf("1.0", "0.8", "0.6", "1.2"),
                        displayMap = mapOf("1.0" to "100% (normal)", "0.8" to "80% (compact)", "0.6" to "60% (tiny)", "1.2" to "120% (large)"),
                        onSelect = { v -> vm.updatePdfConfig { it.copy(scale = v.toFloatOrNull() ?: 1f) } },
                        modifier = Modifier.weight(1f)
                    )
                    Row(
                        modifier = Modifier.weight(1f).clickable { vm.updatePdfConfig { it.copy(continuous = !it.continuous) } },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(checked = cfg.continuous, onCheckedChange = { v -> vm.updatePdfConfig { it.copy(continuous = v) } })
                        Text("Continuous (no page breaks)", fontSize = 11.sp, color = c.textHead)
                    }
                }

                HorizontalDivider(color = c.borderLight)

                PdfSwitchRow("Include SQL query at bottom", cfg.includeSql) { v -> vm.updatePdfConfig { it.copy(includeSql = v) } }
                PdfSwitchRow("Include source table name", cfg.includeSource) { v -> vm.updatePdfConfig { it.copy(includeSource = v) } }
                PdfSwitchRow("Bold table text", cfg.boldData) { v -> vm.updatePdfConfig { it.copy(boldData = v) } }
                PdfSwitchRow("Render vertical grid lines", cfg.showGridLines) { v -> vm.updatePdfConfig { it.copy(showGridLines = v) } }
                PdfSwitchRow("Include background watermark", cfg.includeWatermark) { v -> vm.updatePdfConfig { it.copy(includeWatermark = v) } }
                PdfSwitchRow("🎨 Custom CSS Styling", cfg.useCustomHtmlCss || state.pdfDevModeEnabled) { v ->
                    vm.updatePdfConfig { it.copy(useCustomHtmlCss = v) }
                }

                AnimatedVisibility(visible = cfg.useCustomHtmlCss || state.pdfDevModeEnabled) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(c.bgMuted)
                            .border(1.dp, c.border, RoundedCornerShape(10.dp))
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("📝 Custom CSS", fontWeight = FontWeight.Bold, fontSize = 11.5.sp, color = c.textHead)
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("⭐ Save", fontSize = 10.5.sp, color = c.accent, fontWeight = FontWeight.Bold, modifier = Modifier.clickable { showSaveStyleDialog = true })
                                Text("💾 Default", fontSize = 10.5.sp, color = c.textBody, fontWeight = FontWeight.Bold, modifier = Modifier.clickable { vm.setPdfCssAsDefault(cfg.customCss) })
                                Text("↺ Reset", fontSize = 10.5.sp, color = c.textDim, modifier = Modifier.clickable { vm.applyPdfPreset("executive") })
                            }
                        }
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            listOf("executive" to "🏢 Slate", "minimal" to "📰 Minimal", "emerald" to "🌲 Emerald", "tech" to "🟣 Tech", "compact" to "📏 Compact").forEach { (k, lbl) ->
                                PresetChip(lbl) { vm.applyPdfPreset(k) }
                            }
                            state.customPdfStyles.forEach { st ->
                                PresetChip("⭐ ${st.name}") {
                                    vm.updatePdfConfig { it.copy(customCss = st.css) }
                                }
                            }
                        }
                        OutlinedTextField(
                            value = cfg.customCss,
                            onValueChange = { v -> vm.updatePdfConfig { it.copy(customCss = v) } },
                            textStyle = androidx.compose.ui.text.TextStyle(fontFamily = FontFamily.Monospace, fontSize = 10.5.sp),
                            minLines = 4,
                            maxLines = 7,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }

            HorizontalDivider(color = c.border)
            Row(
                modifier = Modifier.fillMaxWidth().background(c.bgBase).padding(12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(onClick = { vm.closePdfExportModal() }) { Text("Cancel", color = c.textMid) }
                Spacer(Modifier.weight(1f))
                OutlinedButton(
                    onClick = { vm.openUltraDevMode() },
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text("🎨 Ultra Dev Mode", fontSize = 11.5.sp, color = c.purple, fontWeight = FontWeight.Bold)
                }
                Button(
                    onClick = { vm.exportPdfNow() },
                    colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = c.textInv),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text("Export PDF", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }
            }
        }
    }

    if (showSaveStyleDialog) {
        SaveStyleNameDialog(
            onDismiss = { showSaveStyleDialog = false },
            onSave = { name ->
                vm.saveCustomPdfStyle(name, cfg.customCss)
                showSaveStyleDialog = false
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun UltraDevModeOverlay(
    state: QueriiUiState,
    vm: QueriiViewModel
) {
    if (!state.showUltraDevMode) return
    val c = LocalQueriiColors.current
    val cfg = state.pdfConfig
    val res = state.tabResults[vm.activeTab().id]
    val allCols = remember(res, cfg.extraCols) {
        ((res?.columns ?: emptyList()) + cfg.extraCols).distinct()
    }
    var activeControlTab by remember { mutableIntStateOf(0) }
    var showAiDesigner by remember { mutableStateOf(false) }
    var showSaveStyleDialog by remember { mutableStateOf(false) }

    Dialog(
        onDismissRequest = { vm.closeUltraDevMode() },
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(c.bgBase)
                .statusBarsPadding()
        ) {
            // Top Studio Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(c.bgSurface)
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text("🎨 Ultra Dev Mode", fontWeight = FontWeight.ExtraBold, fontSize = 14.sp, color = c.textHead)
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .background(c.bgMuted)
                        .padding(horizontal = 5.dp, vertical = 2.dp)
                ) {
                    Text("PDF STUDIO", fontSize = 9.sp, fontWeight = FontWeight.Bold, color = c.textMid)
                }
                Spacer(Modifier.weight(1f))

                Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(7.dp))
                            .background(if (showAiDesigner) c.purple else c.purple.copy(alpha = 0.14f))
                            .clickable { showAiDesigner = !showAiDesigner }
                            .padding(horizontal = 8.dp, vertical = 6.dp)
                    ) {
                        Text("✨ AI", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = if (showAiDesigner) Color.White else c.purple)
                    }
                    IconButton(
                        onClick = {
                            val prompt = PdfExporter.buildCopyAiRequirementPrompt(allCols, cfg)
                            vm.copyTextToClipboard(prompt, "AI PDF Requirement copied!")
                        },
                        modifier = Modifier.size(30.dp)
                    ) {
                        Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy AI Req", tint = c.accent, modifier = Modifier.size(16.dp))
                    }
                    Button(
                        onClick = { vm.exportPdfNow() },
                        colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = c.textInv),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                        shape = RoundedCornerShape(7.dp),
                        modifier = Modifier.height(32.dp)
                    ) {
                        Icon(Icons.Rounded.PictureAsPdf, contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(3.dp))
                        Text("Export", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                    IconButton(onClick = { vm.closeUltraDevMode() }, modifier = Modifier.size(30.dp)) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close", tint = c.danger, modifier = Modifier.size(18.dp))
                    }
                }
            }
            HorizontalDivider(color = c.border)

            BoxWithConstraints(modifier = Modifier.weight(1f).fillMaxWidth()) {
                val isWide = maxWidth >= 800.dp
                if (isWide) {
                    Row(modifier = Modifier.fillMaxSize()) {
                        DevControlsColumn(
                            state = state,
                            allCols = allCols,
                            activeTab = activeControlTab,
                            onSelectTab = { activeControlTab = it },
                            onSaveStyleClick = { showSaveStyleDialog = true },
                            vm = vm,
                            modifier = Modifier.width(360.dp).fillMaxHeight()
                        )
                        VerticalSplitDivider()
                        DevLivePreviewPane(
                            state = state,
                            vm = vm,
                            modifier = Modifier.weight(1f).fillMaxHeight()
                        )
                        AnimatedVisibility(visible = showAiDesigner) {
                            Row {
                                VerticalSplitDivider()
                                PdfDesignAiDrawer(state = state, vm = vm, modifier = Modifier.width(310.dp).fillMaxHeight())
                            }
                        }
                    }
                } else {
                    Column(modifier = Modifier.fillMaxSize()) {
                        if (showAiDesigner) {
                            PdfDesignAiDrawer(
                                state = state,
                                vm = vm,
                                modifier = Modifier.weight(1f).fillMaxWidth()
                            )
                        } else {
                            DevLivePreviewPane(
                                state = state,
                                vm = vm,
                                modifier = Modifier.weight(0.46f).fillMaxWidth()
                            )
                            HorizontalDivider(color = c.border, thickness = 1.5.dp)
                            DevControlsColumn(
                                state = state,
                                allCols = allCols,
                                activeTab = activeControlTab,
                                onSelectTab = { activeControlTab = it },
                                onSaveStyleClick = { showSaveStyleDialog = true },
                                vm = vm,
                                modifier = Modifier.weight(0.54f).fillMaxWidth()
                            )
                        }
                    }
                }
            }
        }
    }

    if (showSaveStyleDialog) {
        SaveStyleNameDialog(
            onDismiss = { showSaveStyleDialog = false },
            onSave = { name ->
                vm.saveCustomPdfStyle(name, cfg.customCss)
                showSaveStyleDialog = false
            }
        )
    }
}

@Composable
private fun VerticalSplitDivider() {
    val c = LocalQueriiColors.current
    Box(modifier = Modifier.width(1.dp).fillMaxHeight().background(c.border))
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun DevLivePreviewPane(
    state: QueriiUiState,
    vm: QueriiViewModel,
    modifier: Modifier = Modifier
) {
    val c = LocalQueriiColors.current
    val cfg = state.pdfConfig
    val dims = when (cfg.pageSize) { "A3" -> "297 × 420 mm"; "Letter" -> "216 × 279 mm"; else -> "210 × 297 mm" }
    val pageLabel = "${cfg.pageSize} ${cfg.orientation.replaceFirstChar { it.uppercase() }}"

    Column(modifier = modifier.background(Color(0xFF334155))) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(c.bgSurface)
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text("Live Preview", fontWeight = FontWeight.Bold, fontSize = 11.5.sp, color = c.textHead)
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(4.dp))
                    .background(c.bgMuted)
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            ) {
                Text("📄 $pageLabel ($dims)", fontSize = 10.sp, color = c.textMid, maxLines = 1)
            }
            Spacer(Modifier.weight(1f))
            Text(
                "Fit",
                fontSize = 10.5.sp,
                fontWeight = FontWeight.Bold,
                color = if (state.devZoomMode == "fit") c.accent else c.textMid,
                modifier = Modifier.clickable { vm.setDevZoom("fit") }.padding(horizontal = 5.dp, vertical = 3.dp)
            )
            Text(
                "−",
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                color = c.textHead,
                modifier = Modifier.clickable { vm.setDevZoom("custom", state.devCustomZoom - 0.15f) }.padding(horizontal = 5.dp, vertical = 2.dp)
            )
            Text(
                if (state.devZoomMode == "fit") "Fit" else "${(state.devCustomZoom * 100).roundToInt()}%",
                fontFamily = FontFamily.Monospace,
                fontSize = 10.sp,
                color = c.textHead
            )
            Text(
                "+",
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                color = c.textHead,
                modifier = Modifier.clickable { vm.setDevZoom("custom", state.devCustomZoom + 0.15f) }.padding(horizontal = 5.dp, vertical = 2.dp)
            )
            Icon(
                Icons.Rounded.Refresh,
                contentDescription = "Refresh",
                tint = c.textMid,
                modifier = Modifier.size(16.dp).clickable { vm.scheduleDevPreviewRefresh() }
            )
        }

        AndroidView(
            factory = { ctx ->
                WebView(ctx).apply {
                    settings.javaScriptEnabled = true
                    settings.builtInZoomControls = true
                    settings.displayZoomControls = false
                    settings.useWideViewPort = true
                    settings.loadWithOverviewMode = true
                    setBackgroundColor(android.graphics.Color.parseColor("#334155"))
                    webViewClient = WebViewClient()
                }
            },
            update = { webView ->
                val zoomScaleJs = when (state.devZoomMode) {
                    "100" -> "1.0"
                    "custom" -> state.devCustomZoom.toString()
                    else -> "fit"
                }
                val htmlWithScale = state.devPreviewHtml.replace(
                    "</body>",
                    """
                    <script>
                    (function(){
                      var s = document.getElementById('pdfPageSheet');
                      if (!s) return;
                      var mode = "$zoomScaleJs";
                      if (mode === "fit") {
                        var av = (window.innerWidth - 32) / (s.offsetWidth || 794);
                        s.style.transform = 'scale(' + Math.max(0.25, Math.min(1.0, av)).toFixed(3) + ')';
                      } else {
                        s.style.transform = 'scale(' + mode + ')';
                      }
                    })();
                    </script></body>
                    """.trimIndent()
                )
                webView.loadDataWithBaseURL("file:///android_asset/", htmlWithScale, "text/html", "UTF-8", null)
            },
            modifier = Modifier.fillMaxSize()
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DevControlsColumn(
    state: QueriiUiState,
    allCols: List<String>,
    activeTab: Int,
    onSelectTab: (Int) -> Unit,
    onSaveStyleClick: () -> Unit,
    vm: QueriiViewModel,
    modifier: Modifier = Modifier
) {
    val c = LocalQueriiColors.current
    val cfg = state.pdfConfig
    var extraColInput by remember { mutableStateOf("") }

    Column(modifier = modifier.background(c.bgSurface)) {
        ScrollableTabRow(
            selectedTabIndex = activeTab,
            containerColor = c.bgMuted,
            contentColor = c.accent,
            edgePadding = 4.dp
        ) {
            listOf("📄 Settings", "📐 Columns", "🎨 CSS", "📁 Files").forEachIndexed { idx, lbl ->
                Tab(
                    selected = activeTab == idx,
                    onClick = { onSelectTab(idx) },
                    text = { Text(lbl, fontSize = 11.sp, fontWeight = FontWeight.SemiBold) }
                )
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            when (activeTab) {
                0 -> {
                    OutlinedTextField(
                        value = cfg.title,
                        onValueChange = { v -> vm.updatePdfConfig { it.copy(title = v) } },
                        label = { Text("Title") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = cfg.orgName,
                        onValueChange = { v -> vm.updatePdfConfig { it.copy(orgName = v) } },
                        label = { Text("Organisation") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OptionPickerDropdown("Page Size", cfg.pageSize, listOf("A4", "A3", "Letter"), { v -> vm.updatePdfConfig { it.copy(pageSize = v) } }, Modifier.weight(1f))
                        OptionPickerDropdown("Orientation", cfg.orientation, listOf("portrait", "landscape"), { v -> vm.updatePdfConfig { it.copy(orientation = v) } }, Modifier.weight(1f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OptionPickerDropdown(
                            label = "Content Scale",
                            current = "${(cfg.scale * 100).roundToInt()}%",
                            options = listOf("1.0", "0.8", "0.6", "1.2"),
                            displayMap = mapOf("1.0" to "100%", "0.8" to "80%", "0.6" to "60%", "1.2" to "120%"),
                            onSelect = { v -> vm.updatePdfConfig { it.copy(scale = v.toFloatOrNull() ?: 1f) } },
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = cfg.extraBlankRows.toString(),
                            onValueChange = { v -> vm.updatePdfConfig { it.copy(extraBlankRows = v.filter { ch -> ch.isDigit() }.toIntOrNull() ?: 0) } },
                            label = { Text("Extra Blank Rows") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    PdfSwitchRow("Include Logo in Masthead & Watermark", cfg.includeLogo) { v -> vm.updatePdfConfig { it.copy(includeLogo = v) } }
                    PdfSwitchRow("Include Background Watermark", cfg.includeWatermark) { v -> vm.updatePdfConfig { it.copy(includeWatermark = v) } }
                    PdfSwitchRow("Bold table text", cfg.boldData) { v -> vm.updatePdfConfig { it.copy(boldData = v) } }
                    PdfSwitchRow("Render vertical lines in PDF", cfg.showGridLines) { v -> vm.updatePdfConfig { it.copy(showGridLines = v) } }
                    PdfSwitchRow("Include SQL Query at bottom", cfg.includeSql) { v -> vm.updatePdfConfig { it.copy(includeSql = v) } }
                    PdfSwitchRow("Continuous (no page breaks)", cfg.continuous) { v -> vm.updatePdfConfig { it.copy(continuous = v) } }
                    PdfSwitchRow("Full Override (Allow CSS @page)", cfg.fullOverride) { v -> vm.updatePdfConfig { it.copy(fullOverride = v) } }
                }

                1 -> {
                    PdfSwitchRow("Auto-shorten column names if exceeding width", cfg.shortenHeaders) { v ->
                        vm.updatePdfConfig { it.copy(shortenHeaders = v) }
                        vm.resetPdfColumns()
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { vm.distributePdfColumnsEvenly() }, modifier = Modifier.weight(1f)) {
                            Text("⚖ Equal Widths", fontSize = 11.sp, color = c.textHead)
                        }
                        OutlinedButton(onClick = { vm.resetPdfColumns() }, modifier = Modifier.weight(1f)) {
                            Text("↺ Reset All", fontSize = 11.sp, color = c.textMid)
                        }
                    }

                    allCols.forEach { col ->
                        val vis = cfg.colVisible == null || col in cfg.colVisible
                        val widthVal = cfg.colWidths[col] ?: (100f / maxOf(1, allCols.size))
                        val hdrVal = cfg.colHeaders[col] ?: col.replace('_', ' ')
                        val isExtra = col in cfg.extraCols

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(c.bgMuted)
                                .border(1.dp, c.border, RoundedCornerShape(8.dp))
                                .padding(8.dp),
                            verticalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Checkbox(
                                    checked = vis,
                                    onCheckedChange = { checked ->
                                        val base = (cfg.colVisible ?: allCols.toSet()).toMutableSet()
                                        if (checked) base.add(col) else base.remove(col)
                                        vm.updatePdfConfig { it.copy(colVisible = base) }
                                    }
                                )
                                Text(col, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = 11.5.sp, color = c.textHead, modifier = Modifier.weight(1f))
                                if (isExtra) {
                                    Text("[extra]", fontSize = 9.5.sp, color = c.accent, fontWeight = FontWeight.Bold, modifier = Modifier.padding(end = 6.dp))
                                    Text("✕", color = c.danger, fontWeight = FontWeight.Bold, modifier = Modifier.clickable { vm.removeExtraPdfColumn(col) }.padding(4.dp))
                                }
                            }
                            CompactInput(
                                value = hdrVal,
                                onValueChange = { v -> vm.updatePdfConfig { it.copy(colHeaders = it.colHeaders + (col to v)) } },
                                placeholder = "Header label…",
                                modifier = Modifier.fillMaxWidth()
                            )
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Slider(
                                    value = widthVal.coerceIn(1f, 100f),
                                    onValueChange = { v -> vm.updatePdfConfig { it.copy(colWidths = it.colWidths + (col to v.roundToInt().toFloat())) } },
                                    valueRange = 1f..100f,
                                    colors = SliderDefaults.colors(thumbColor = c.accent, activeTrackColor = c.accent),
                                    modifier = Modifier.weight(1f)
                                )
                                Text("${widthVal.roundToInt()}%", fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = 11.sp, color = c.textHead)
                            }
                        }
                    }

                    // Add Extra Column (Export Only)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        CompactInput(
                            value = extraColInput,
                            onValueChange = { extraColInput = it },
                            placeholder = "Extra col (e.g. Signature, Remarks)",
                            modifier = Modifier.weight(1f)
                        )
                        Button(
                            onClick = { vm.addExtraPdfColumn(extraColInput); extraColInput = "" },
                            colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = c.textInv)
                        ) { Text("+ Add", fontSize = 11.sp) }
                    }
                }

                2 -> {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        listOf("executive" to "🏢 Slate", "minimal" to "📰 Minimal", "emerald" to "🌲 Emerald", "tech" to "🟣 Tech", "compact" to "📏 Compact").forEach { (k, lbl) ->
                            PresetChip(lbl) { vm.applyPdfPreset(k) }
                        }
                        PresetChip("⭐ Save Style") { onSaveStyleClick() }
                        PresetChip("💾 Default") { vm.setPdfCssAsDefault(cfg.customCss) }
                    }
                    if (state.customPdfStyles.isNotEmpty()) {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            state.customPdfStyles.forEach { st ->
                                Row(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(c.accentBg)
                                        .border(1.dp, c.accent.copy(alpha = 0.4f), RoundedCornerShape(6.dp))
                                        .padding(horizontal = 7.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Text("⭐ ${st.name}", fontSize = 10.5.sp, color = c.accent, fontWeight = FontWeight.Bold, modifier = Modifier.clickable {
                                        vm.updatePdfConfig { it.copy(customCss = st.css) }
                                    })
                                    Text("×", fontSize = 12.sp, color = c.danger, modifier = Modifier.clickable { vm.deleteCustomPdfStyle(st.name) })
                                }
                            }
                        }
                    }
                    OutlinedTextField(
                        value = cfg.customCss,
                        onValueChange = { v -> vm.updatePdfConfig { it.copy(customCss = v) } },
                        textStyle = androidx.compose.ui.text.TextStyle(fontFamily = FontFamily.Monospace, fontSize = 10.5.sp),
                        minLines = 10,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                3 -> {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("style.css", "data.csv", "render.py").forEach { f ->
                            val sel = state.devActiveFileTab == f
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(if (sel) c.accentBg else c.bgMuted)
                                    .border(1.dp, if (sel) c.accent else c.border, RoundedCornerShape(6.dp))
                                    .clickable { vm.setDevFileTab(f) }
                                    .padding(horizontal = 10.dp, vertical = 5.dp)
                            ) {
                                Text(f, fontFamily = FontFamily.Monospace, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = if (sel) c.accent else c.textBody)
                            }
                        }
                        Spacer(Modifier.weight(1f))
                        Button(
                            onClick = { vm.saveDevFileToDisk(state.devActiveFileTab) },
                            colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = c.textInv),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                            modifier = Modifier.height(30.dp)
                        ) { Text("💾 Save", fontSize = 11.sp) }
                    }
                    val content = state.devFileBuffers[state.devActiveFileTab] ?: ""
                    OutlinedTextField(
                        value = content,
                        onValueChange = { vm.updateDevFileContent(state.devActiveFileTab, it) },
                        textStyle = androidx.compose.ui.text.TextStyle(fontFamily = FontFamily.Monospace, fontSize = 10.5.sp),
                        minLines = 10,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }
}

@Composable
private fun PdfDesignAiDrawer(
    state: QueriiUiState,
    vm: QueriiViewModel,
    modifier: Modifier = Modifier
) {
    val c = LocalQueriiColors.current
    var prompt by remember { mutableStateOf("") }

    Column(modifier = modifier.background(c.bgSurface)) {
        Row(
            modifier = Modifier.fillMaxWidth().background(c.purple.copy(alpha = 0.1f)).padding(horizontal = 12.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = c.purple, modifier = Modifier.size(16.dp))
                Text("PDF Design AI Bot", fontWeight = FontWeight.Bold, fontSize = 12.5.sp, color = c.purple)
            }
            if (state.devCanUndoAi) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(c.bgSurface)
                        .border(1.dp, c.purple.copy(alpha = 0.5f), RoundedCornerShape(6.dp))
                        .clickable { vm.undoPdfDesignAi() }
                        .padding(horizontal = 7.dp, vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Icon(Icons.Rounded.Undo, contentDescription = null, tint = c.purple, modifier = Modifier.size(13.dp))
                    Text("Undo", fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = c.purple)
                }
            }
        }
        HorizontalDivider(color = c.border)

        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth().padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (state.devAiHistory.isEmpty()) {
                item {
                    Box(
                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(c.bgMuted).padding(10.dp)
                    ) {
                        Text(
                            "Ask me to resize columns, switch to landscape, change header colors, remove watermark, or filter rows from data.csv!",
                            fontSize = 11.5.sp,
                            color = c.textMid
                        )
                    }
                }
            }
            items(state.devAiHistory, key = { it.id }) { m ->
                val isUser = m.role == "user"
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(9.dp))
                        .background(if (isUser) c.purple else c.bgMuted)
                        .padding(9.dp)
                ) {
                    Text(m.content, fontSize = 11.5.sp, color = if (isUser) Color.White else c.textHead)
                }
            }
            if (state.devAiSending) {
                item {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp, color = c.purple)
                        Text("✨ Designing layout & styles…", fontSize = 11.sp, color = c.textMid)
                    }
                }
            }
        }

        HorizontalDivider(color = c.border)
        Row(
            modifier = Modifier.fillMaxWidth().padding(8.dp),
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            OutlinedTextField(
                value = prompt,
                onValueChange = { prompt = it },
                placeholder = { Text("e.g. Make header black, landscape, scale 80%…", fontSize = 11.sp) },
                maxLines = 3,
                modifier = Modifier.weight(1f)
            )
            Button(
                onClick = {
                    val p = prompt; prompt = ""; vm.sendPdfDesignAiMessage(p)
                },
                enabled = prompt.isNotBlank() && !state.devAiSending,
                colors = ButtonDefaults.buttonColors(containerColor = c.purple, contentColor = Color.White),
                modifier = Modifier.height(48.dp)
            ) { Icon(Icons.Rounded.Send, contentDescription = null, modifier = Modifier.size(16.dp)) }
        }
    }
}

@Composable
private fun OptionPickerDropdown(
    label: String,
    current: String,
    options: List<String>,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
    displayMap: Map<String, String> = emptyMap()
) {
    val c = LocalQueriiColors.current
    var expanded by remember { mutableStateOf(false) }
    Column(modifier = modifier) {
        Text(label, fontSize = 10.sp, color = c.textDim, modifier = Modifier.padding(bottom = 3.dp))
        Box {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(6.dp))
                    .background(c.bgMuted)
                    .border(1.dp, c.border, RoundedCornerShape(6.dp))
                    .clickable { expanded = true }
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(current, fontSize = 12.sp, color = c.textHead, maxLines = 1)
                Text("▾", fontSize = 12.sp, color = c.textDim)
            }
            DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }, modifier = Modifier.background(c.bgSurface)) {
                options.forEach { opt ->
                    DropdownMenuItem(
                        text = { Text(displayMap[opt] ?: opt.replaceFirstChar { it.uppercase() }, color = c.textHead) },
                        onClick = { onSelect(opt); expanded = false }
                    )
                }
            }
        }
    }
}

@Composable
private fun PdfSwitchRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    val c = LocalQueriiColors.current
    Row(
        modifier = Modifier.fillMaxWidth().clickable { onCheckedChange(!checked) }.padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, fontSize = 11.5.sp, color = c.textHead, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
fun PresetChip(label: String, onClick: () -> Unit) {
    val c = LocalQueriiColors.current
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(c.bgSurface)
            .border(1.dp, c.border, RoundedCornerShape(6.dp))
            .clickable { onClick() }
            .padding(horizontal = 8.dp, vertical = 5.dp)
    ) {
        Text(label, fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold, color = c.textHead)
    }
}

@Composable
private fun SaveStyleNameDialog(onDismiss: () -> Unit, onSave: (String) -> Unit) {
    val c = LocalQueriiColors.current
    var name by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = c.bgSurface,
        title = { Text("Save Custom PDF Style", fontWeight = FontWeight.Bold, color = c.textHead) },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Style Name (e.g. Executive Blue)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            Button(
                onClick = { if (name.isNotBlank()) onSave(name) },
                colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = c.textInv)
            ) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel", color = c.textMid) } }
    )
}
