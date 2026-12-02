package com.utkarsh.querii.ui.components

import android.content.ClipboardManager
import android.content.Context
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowForward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.utkarsh.querii.model.CsvEditorState
import com.utkarsh.querii.ui.QueriiViewModel
import com.utkarsh.querii.ui.theme.LocalQueriiColors

@Composable
fun CsvEditorModal(
    ed: CsvEditorState,
    vm: QueriiViewModel
) {
    if (!ed.isOpen) return
    val c = LocalQueriiColors.current
    val context = LocalContext.current
    var addRowsStr by remember { mutableStateOf("1") }
    var addColsStr by remember { mutableStateOf("1") }
    var pasteTargetIsHeader by remember { mutableStateOf(false) }

    Dialog(
        onDismissRequest = { vm.closeCsvEditor() },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize(0.96f)
                .clip(RoundedCornerShape(14.dp))
                .background(c.bgSurface)
                .border(1.dp, c.border, RoundedCornerShape(14.dp))
        ) {
            // Top Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(c.bgBase)
                    .padding(horizontal = 12.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (ed.isNew) "📝 New CSV: ${ed.tableName}" else "📝 Editing: ${ed.tableName}",
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        color = c.textHead
                    )
                    Text(
                        text = "${ed.rows.size} rows · ${ed.columns.size} cols · Active cell: R${ed.activeRow + 1} C${ed.activeCol + 1}",
                        fontFamily = FontFamily.Monospace,
                        fontSize = 10.sp,
                        color = c.textDim
                    )
                }

                Button(
                    onClick = { vm.csvSaveToDb() },
                    enabled = !ed.isSaving,
                    colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = c.textInv),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                    shape = RoundedCornerShape(7.dp),
                    modifier = Modifier.height(34.dp)
                ) {
                    if (ed.isSaving) {
                        CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp, color = c.textInv)
                    } else {
                        Icon(Icons.Rounded.Save, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Save DB", fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                    }
                }
                IconButton(onClick = { vm.closeCsvEditor() }, modifier = Modifier.size(30.dp)) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close", tint = c.textMid)
                }
            }
            HorizontalDivider(color = c.border)

            // Toolbar: +N Rows, +N Cols, Del Row, Del Col, Reorder, Paste CSV/TSV
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(c.bgMuted)
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                CountActionChip(
                    countText = addRowsStr,
                    onCountChange = { addRowsStr = it.filter { ch -> ch.isDigit() } },
                    buttonLabel = "+ Row(s)",
                    onAction = { vm.csvAddRows(addRowsStr.toIntOrNull() ?: 1) }
                )
                CountActionChip(
                    countText = addColsStr,
                    onCountChange = { addColsStr = it.filter { ch -> ch.isDigit() } },
                    buttonLabel = "+ Col(s)",
                    onAction = { vm.csvAddCols(addColsStr.toIntOrNull() ?: 1) }
                )

                // Reorder Active Row / Col
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(c.bgSurface)
                        .border(1.dp, c.border, RoundedCornerShape(6.dp))
                        .padding(horizontal = 4.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = { vm.csvMoveRow(ed.activeRow, ed.activeRow - 1) },
                        enabled = ed.activeRow > 0,
                        modifier = Modifier.size(26.dp)
                    ) { Icon(Icons.Rounded.ArrowUpward, contentDescription = "Move Row Up", tint = c.textBody, modifier = Modifier.size(14.dp)) }
                    IconButton(
                        onClick = { vm.csvMoveRow(ed.activeRow, ed.activeRow + 1) },
                        enabled = ed.activeRow < ed.rows.lastIndex,
                        modifier = Modifier.size(26.dp)
                    ) { Icon(Icons.Rounded.ArrowDownward, contentDescription = "Move Row Down", tint = c.textBody, modifier = Modifier.size(14.dp)) }
                    IconButton(
                        onClick = { vm.csvMoveCol(ed.activeCol, ed.activeCol - 1) },
                        enabled = ed.activeCol > 0,
                        modifier = Modifier.size(26.dp)
                    ) { Icon(Icons.Rounded.ArrowBack, contentDescription = "Move Col Left", tint = c.textBody, modifier = Modifier.size(14.dp)) }
                    IconButton(
                        onClick = { vm.csvMoveCol(ed.activeCol, ed.activeCol + 1) },
                        enabled = ed.activeCol < ed.columns.lastIndex,
                        modifier = Modifier.size(26.dp)
                    ) { Icon(Icons.Rounded.ArrowForward, contentDescription = "Move Col Right", tint = c.textBody, modifier = Modifier.size(14.dp)) }
                }

                // Paste CSV/TSV from clipboard
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(c.accentBg)
                        .border(1.dp, c.accent.copy(alpha = 0.5f), RoundedCornerShape(6.dp))
                        .clickable {
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            val clipText = cm.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty()
                            if (clipText.isBlank()) {
                                vm.showToast("Clipboard is empty", com.utkarsh.querii.model.ToastLevel.WARN)
                            } else {
                                vm.csvPasteTabular(
                                    clipText = clipText,
                                    targetRow = if (pasteTargetIsHeader) null else ed.activeRow,
                                    targetCol = ed.activeCol
                                )
                            }
                        }
                        .padding(horizontal = 8.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(Icons.Rounded.ContentPaste, contentDescription = null, tint = c.accent, modifier = Modifier.size(14.dp))
                    Text("Paste CSV/TSV", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = c.accent)
                }

                // Delete Active Row / Col
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(c.dangerBg)
                        .border(1.dp, c.danger.copy(alpha = 0.4f), RoundedCornerShape(6.dp))
                        .clickable { vm.csvDeleteRow(ed.activeRow) }
                        .padding(horizontal = 7.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Icon(Icons.Rounded.DeleteOutline, contentDescription = null, tint = c.danger, modifier = Modifier.size(14.dp))
                    Text("Del Row", fontSize = 10.5.sp, color = c.danger, fontWeight = FontWeight.SemiBold)
                }
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(c.dangerBg)
                        .border(1.dp, c.danger.copy(alpha = 0.4f), RoundedCornerShape(6.dp))
                        .clickable { vm.csvDeleteCol(ed.activeCol) }
                        .padding(horizontal = 7.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Icon(Icons.Rounded.DeleteOutline, contentDescription = null, tint = c.danger, modifier = Modifier.size(14.dp))
                    Text("Del Col", fontSize = 10.5.sp, color = c.danger, fontWeight = FontWeight.SemiBold)
                }
            }
            HorizontalDivider(color = c.border)

            // Spreadsheet Grid
            val hScroll = rememberScrollState()
            Column(modifier = Modifier.weight(1f).fillMaxWidth()) {
                // Header Row (Locked / Sticky)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(hScroll)
                        .background(Color(0xFF0F172A))
                ) {
                    Box(
                        modifier = Modifier
                            .width(46.dp)
                            .height(38.dp)
                            .border(0.5.dp, Color(0xFF334155)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("#", color = Color(0xFF94A3B8), fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                    }

                    ed.columns.forEachIndexed { ci, colName ->
                        val isVanishing = ed.vanishingCol == ci
                        val hdrBg by animateColorAsState(
                            targetValue = if (isVanishing) Color(0xFFEF4444) else Color(0xFF0F172A),
                            animationSpec = tween(150),
                            label = "colVanish"
                        )
                        Row(
                            modifier = Modifier
                                .width(132.dp)
                                .height(38.dp)
                                .background(hdrBg)
                                .border(0.5.dp, Color(0xFF334155))
                                .padding(horizontal = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            BasicTextField(
                                value = colName,
                                onValueChange = { vm.csvRenameColumn(ci, it) },
                                singleLine = true,
                                textStyle = TextStyle(
                                    color = Color(0xFFF8FAFC),
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 11.5.sp,
                                    fontFamily = FontFamily.Monospace
                                ),
                                cursorBrush = SolidColor(Color(0xFF3B82F6)),
                                modifier = Modifier
                                    .weight(1f)
                                    .onFocusChanged {
                                        if (it.isFocused) {
                                            pasteTargetIsHeader = true
                                            vm.csvSetFocus(ed.activeRow, ci)
                                        }
                                    }
                            )
                            Text(
                                text = "×",
                                color = Color(0xFF94A3B8),
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp,
                                modifier = Modifier
                                    .clickable { vm.csvDeleteCol(ci) }
                                    .padding(horizontal = 3.dp)
                            )
                        }
                    }
                }
                HorizontalDivider(color = c.accent, thickness = 2.dp)

                // Data Rows
                LazyColumn(modifier = Modifier.fillMaxSize()) {
                    itemsIndexed(ed.rows) { ri, row ->
                        val isVanishingRow = ed.vanishingRow == ri
                        val rowBg by animateColorAsState(
                            targetValue = when {
                                isVanishingRow -> c.dangerBg
                                ri == ed.activeRow -> c.accentBg.copy(alpha = 0.25f)
                                ri % 2 == 1 -> c.tableRowAlt
                                else -> c.bgSurface
                            },
                            animationSpec = tween(150),
                            label = "rowVanish"
                        )

                        Row(
                            modifier = Modifier
                                .horizontalScroll(hScroll)
                                .background(rowBg)
                        ) {
                            // Row Number Cell + Quick Delete
                            Row(
                                modifier = Modifier
                                    .width(46.dp)
                                    .height(36.dp)
                                    .background(c.bgMuted)
                                    .border(0.5.dp, c.borderLight)
                                    .padding(horizontal = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    "${ri + 1}",
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 10.sp,
                                    color = c.textDim,
                                    textAlign = TextAlign.Center
                                )
                                Text(
                                    "×",
                                    color = c.danger,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.clickable { vm.csvDeleteRow(ri) }.padding(2.dp)
                                )
                            }

                            ed.columns.indices.forEach { ci ->
                                val cellVal = row.getOrElse(ci) { "" }
                                val isVanishingCell = isVanishingRow || ed.vanishingCol == ci
                                val isActiveCell = ri == ed.activeRow && ci == ed.activeCol
                                Box(
                                    modifier = Modifier
                                        .width(132.dp)
                                        .height(36.dp)
                                        .background(if (isVanishingCell) c.dangerBg else Color.Transparent)
                                        .border(
                                            width = if (isActiveCell) 1.5.dp else 0.5.dp,
                                            color = if (isActiveCell) c.accent else c.borderLight
                                        )
                                        .padding(horizontal = 7.dp),
                                    contentAlignment = Alignment.CenterStart
                                ) {
                                    BasicTextField(
                                        value = cellVal,
                                        onValueChange = { vm.csvUpdateCell(ri, ci, it) },
                                        singleLine = true,
                                        textStyle = TextStyle(
                                            fontFamily = FontFamily.Monospace,
                                            fontSize = 11.5.sp,
                                            color = c.textHead
                                        ),
                                        cursorBrush = SolidColor(c.accent),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .onFocusChanged {
                                                if (it.isFocused) {
                                                    pasteTargetIsHeader = false
                                                    vm.csvSetFocus(ri, ci)
                                                }
                                            }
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

@Composable
private fun CountActionChip(
    countText: String,
    onCountChange: (String) -> Unit,
    buttonLabel: String,
    onAction: () -> Unit
) {
    val c = LocalQueriiColors.current
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(c.bgSurface)
            .border(1.dp, c.border, RoundedCornerShape(6.dp))
            .padding(horizontal = 6.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        BasicTextField(
            value = countText,
            onValueChange = onCountChange,
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            textStyle = TextStyle(
                fontFamily = FontFamily.Monospace,
                fontSize = 11.sp,
                color = c.textHead,
                textAlign = TextAlign.Center
            ),
            cursorBrush = SolidColor(c.accent),
            modifier = Modifier
                .width(28.dp)
                .background(c.bgMuted, RoundedCornerShape(4.dp))
                .padding(vertical = 3.dp)
        )
        Text(
            text = buttonLabel,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            color = c.accent,
            modifier = Modifier
                .clip(RoundedCornerShape(4.dp))
                .clickable { onAction() }
                .padding(horizontal = 4.dp, vertical = 2.dp)
        )
    }
}
