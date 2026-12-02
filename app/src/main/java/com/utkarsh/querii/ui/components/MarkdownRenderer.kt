package com.utkarsh.querii.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.DisableSelection
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.TableChart
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.utkarsh.querii.core.MarkdownParser
import com.utkarsh.querii.core.MarkdownParser.MdBlock
import com.utkarsh.querii.core.MarkdownParser.MdInlineSpan
import com.utkarsh.querii.ui.theme.LocalQueriiColors
import com.utkarsh.querii.ui.theme.QueriiColors

/**
 * Full selectable Jetpack Compose Markdown renderer supporting:
 * Headings, Paragraphs, Bold/Italic/Strikethrough, Inline Code pills, Links,
 * Bullet & Ordered Lists, Blockquotes, Horizontal Rules, GFM Tables (with TSV copy),
 * and Fenced Code Blocks (SQL interactive Run/Workbench/Paste/Copy + non-SQL Copy).
 */
@Composable
fun MarkdownMessageContent(
    markdown: String,
    textColor: Color,
    onCopyText: (text: String, toastMessage: String) -> Unit,
    onRunSqlInline: (String) -> Unit,
    onPasteSqlToWorkbench: (String) -> Unit,
    onRunSqlInWorkbench: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val c = LocalQueriiColors.current
    val blocks = remember(markdown) { MarkdownParser.parseBlocks(markdown) }

    SelectionContainer(modifier = modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            var sqlCounter = 0
            blocks.forEach { block ->
                when (block) {
                    is MdBlock.Heading -> {
                        val sizeSp = when (block.level) {
                            1 -> 16.5.sp
                            2 -> 14.5.sp
                            3 -> 13.5.sp
                            else -> 12.5.sp
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(
                                text = remember(block.text, c) { buildInlineAnnotated(block.text, c) },
                                color = c.textHead,
                                fontSize = sizeSp,
                                fontWeight = FontWeight.Bold,
                                lineHeight = (sizeSp.value + 5f).sp
                            )
                            if (block.level <= 2) {
                                HorizontalDivider(color = c.borderLight, thickness = 1.dp)
                            }
                        }
                    }

                    is MdBlock.Paragraph -> {
                        Text(
                            text = remember(block.text, c) { buildInlineAnnotated(block.text, c) },
                            color = textColor,
                            fontSize = 12.5.sp,
                            lineHeight = 19.sp
                        )
                    }

                    is MdBlock.BulletList -> {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            block.items.forEach { item ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = (item.indentLevel * 12).dp),
                                    verticalAlignment = Alignment.Top
                                ) {
                                    Text(
                                        text = if (item.indentLevel > 0) "◦" else "•",
                                        color = c.accent,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.sp,
                                        modifier = Modifier.width(16.dp)
                                    )
                                    Text(
                                        text = remember(item.text, c) { buildInlineAnnotated(item.text, c) },
                                        color = textColor,
                                        fontSize = 12.5.sp,
                                        lineHeight = 18.5.sp,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }
                    }

                    is MdBlock.OrderedList -> {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            block.items.forEach { item ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = (item.indentLevel * 12).dp),
                                    verticalAlignment = Alignment.Top
                                ) {
                                    Text(
                                        text = item.marker,
                                        color = c.accent,
                                        fontWeight = FontWeight.Bold,
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 11.5.sp,
                                        modifier = Modifier.padding(end = 6.dp, top = 1.dp)
                                    )
                                    Text(
                                        text = remember(item.text, c) { buildInlineAnnotated(item.text, c) },
                                        color = textColor,
                                        fontSize = 12.5.sp,
                                        lineHeight = 18.5.sp,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }
                    }

                    is MdBlock.Blockquote -> {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(IntrinsicSize.Min)
                                .clip(RoundedCornerShape(8.dp))
                                .background(c.bgSurface.copy(alpha = 0.7f))
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(3.5.dp)
                                    .fillMaxHeight()
                                    .background(c.accent)
                            )
                            Text(
                                text = remember(block.text, c) { buildInlineAnnotated(block.text, c) },
                                color = c.textMid,
                                fontSize = 12.sp,
                                lineHeight = 18.sp,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                            )
                        }
                    }

                    is MdBlock.HorizontalRule -> {
                        HorizontalDivider(color = c.border, thickness = 1.dp)
                    }

                    is MdBlock.Table -> {
                        MarkdownTableCard(
                            table = block,
                            c = c,
                            onCopyTable = { tsv -> onCopyText(tsv, "Table copied as TSV!") }
                        )
                    }

                    is MdBlock.CodeBlock -> {
                        if (block.isSql) {
                            sqlCounter++
                            SqlCodeBlockCard(
                                title = if (sqlCounter == 1) "SQL Query" else "SQL Query $sqlCounter",
                                sql = block.code,
                                c = c,
                                onCopy = { onCopyText(block.code, "SQL copied!") },
                                onRunInline = { onRunSqlInline(block.code) },
                                onPasteWorkbench = { onPasteSqlToWorkbench(block.code) },
                                onRunWorkbench = { onRunSqlInWorkbench(block.code) }
                            )
                        } else {
                            GenericCodeBlockCard(
                                language = block.language.ifBlank { "CODE" }.uppercase(),
                                code = block.code,
                                c = c,
                                onCopy = { onCopyText(block.code, "Code copied!") }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SqlCodeBlockCard(
    title: String,
    sql: String,
    c: QueriiColors,
    onCopy: () -> Unit,
    onRunInline: () -> Unit,
    onPasteWorkbench: () -> Unit,
    onRunWorkbench: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(c.bgSurface)
            .border(1.dp, c.border, RoundedCornerShape(10.dp))
    ) {
        DisableSelection {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(c.bgBase)
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = title,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    fontSize = 10.5.sp,
                    color = c.textHead
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(c.okBg)
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text("SQL", fontSize = 9.5.sp, fontWeight = FontWeight.Bold, color = c.ok)
                    }
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(5.dp))
                            .background(c.bgMuted)
                            .clickable { onCopy() }
                            .padding(horizontal = 6.dp, vertical = 3.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                            Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy SQL", tint = c.textBody, modifier = Modifier.size(12.dp))
                            Text("Copy", fontSize = 9.5.sp, fontWeight = FontWeight.SemiBold, color = c.textBody)
                        }
                    }
                }
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(10.dp)
        ) {
            Text(
                text = sql,
                fontFamily = FontFamily.Monospace,
                fontSize = 11.sp,
                lineHeight = 16.sp,
                color = c.textBody
            )
        }

        HorizontalDivider(color = c.borderLight)
        DisableSelection {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 6.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(onClick = onRunInline) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = c.accent, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(2.dp))
                    Text("Run Below", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = c.accent)
                }
                TextButton(onClick = onRunWorkbench) {
                    Icon(Icons.Rounded.TableChart, contentDescription = null, tint = c.textBody, modifier = Modifier.size(13.dp))
                    Spacer(Modifier.width(3.dp))
                    Text("Workbench", fontSize = 11.sp, color = c.textBody)
                }
                TextButton(onClick = onPasteWorkbench) {
                    Text("↗ Edit SQL", fontSize = 11.sp, color = c.textMid)
                }
            }
        }
    }
}

@Composable
private fun GenericCodeBlockCard(
    language: String,
    code: String,
    c: QueriiColors,
    onCopy: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(c.bgSurface)
            .border(1.dp, c.border, RoundedCornerShape(10.dp))
    ) {
        DisableSelection {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(c.bgBase)
                    .padding(horizontal = 10.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = language,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    fontSize = 10.sp,
                    color = c.textDim
                )
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(5.dp))
                        .background(c.bgMuted)
                        .clickable { onCopy() }
                        .padding(horizontal = 7.dp, vertical = 3.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                        Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy Code", tint = c.textBody, modifier = Modifier.size(12.dp))
                        Text("Copy", fontSize = 10.sp, fontWeight = FontWeight.SemiBold, color = c.textBody)
                    }
                }
            }
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(10.dp)
        ) {
            Text(
                text = code,
                fontFamily = FontFamily.Monospace,
                fontSize = 11.sp,
                lineHeight = 16.sp,
                color = c.textBody
            )
        }
    }
}

@Composable
private fun MarkdownTableCard(
    table: MdBlock.Table,
    c: QueriiColors,
    onCopyTable: (String) -> Unit
) {
    val colCount = table.headers.size.coerceAtLeast(1)
    val colWidths = remember(table) {
        List(colCount) { colIdx ->
            val hdrLen = table.headers.getOrElse(colIdx) { "" }.length
            val maxRowLen = table.rows.maxOfOrNull { row -> row.getOrElse(colIdx) { "" }.length } ?: 0
            val chars = maxOf(hdrLen, maxRowLen, 5).coerceAtMost(28)
            (chars * 7 + 22).dp.coerceIn(72.dp, 210.dp)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(c.bgSurface)
            .border(1.dp, c.border, RoundedCornerShape(10.dp))
    ) {
        DisableSelection {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(c.bgBase)
                    .padding(horizontal = 10.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Table (${table.rows.size} rows · ${table.headers.size} cols)",
                    fontFamily = FontFamily.Monospace,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = c.textDim
                )
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(5.dp))
                        .background(c.bgMuted)
                        .clickable {
                            val headerLine = table.headers.joinToString("\t")
                            val bodyLines = table.rows.joinToString("\n") { it.joinToString("\t") }
                            onCopyTable(if (bodyLines.isEmpty()) headerLine else "$headerLine\n$bodyLines")
                        }
                        .padding(horizontal = 7.dp, vertical = 3.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                        Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy Table", tint = c.textBody, modifier = Modifier.size(12.dp))
                        Text("Copy", fontSize = 10.sp, fontWeight = FontWeight.SemiBold, color = c.textBody)
                    }
                }
            }
        }
        HorizontalDivider(color = c.border)

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
        ) {
            // Header Row
            Row(modifier = Modifier.background(c.bgMuted)) {
                table.headers.forEachIndexed { idx, hdr ->
                    val align = table.alignments.getOrElse(idx) { MarkdownParser.TableAlign.LEFT }
                    Text(
                        text = buildInlineAnnotated(hdr, c),
                        color = c.textHead,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp,
                        textAlign = when (align) {
                            MarkdownParser.TableAlign.CENTER -> TextAlign.Center
                            MarkdownParser.TableAlign.RIGHT -> TextAlign.End
                            MarkdownParser.TableAlign.LEFT -> TextAlign.Start
                        },
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .width(colWidths[idx])
                            .padding(horizontal = 8.dp, vertical = 6.dp)
                    )
                }
            }
            HorizontalDivider(color = c.border)

            // Body Rows
            table.rows.forEachIndexed { rIdx, row ->
                val bg = if (rIdx % 2 == 1) c.tableRowAlt else c.bgSurface
                Row(modifier = Modifier.background(bg)) {
                    for (idx in 0 until colCount) {
                        val cell = row.getOrElse(idx) { "" }
                        val align = table.alignments.getOrElse(idx) { MarkdownParser.TableAlign.LEFT }
                        Text(
                            text = buildInlineAnnotated(cell, c),
                            color = c.textBody,
                            fontSize = 11.sp,
                            textAlign = when (align) {
                                MarkdownParser.TableAlign.CENTER -> TextAlign.Center
                                MarkdownParser.TableAlign.RIGHT -> TextAlign.End
                                MarkdownParser.TableAlign.LEFT -> TextAlign.Start
                            },
                            modifier = Modifier
                                .width(colWidths[idx])
                                .padding(horizontal = 8.dp, vertical = 5.dp)
                        )
                    }
                }
                if (rIdx < table.rows.lastIndex) {
                    HorizontalDivider(color = c.borderLight, thickness = 0.5.dp)
                }
            }
        }
    }
}

private fun buildInlineAnnotated(text: String, c: QueriiColors): AnnotatedString {
    val spans = MarkdownParser.parseInline(text)
    return buildAnnotatedString {
        spans.forEach { span ->
            when (span) {
                is MdInlineSpan.Plain -> append(span.text)
                is MdInlineSpan.Bold -> withStyle(SpanStyle(fontWeight = FontWeight.Bold, color = c.textHead)) {
                    append(span.text)
                }
                is MdInlineSpan.Italic -> withStyle(SpanStyle(fontStyle = FontStyle.Italic)) {
                    append(span.text)
                }
                is MdInlineSpan.BoldItalic -> withStyle(
                    SpanStyle(fontWeight = FontWeight.Bold, fontStyle = FontStyle.Italic, color = c.textHead)
                ) {
                    append(span.text)
                }
                is MdInlineSpan.Strike -> withStyle(
                    SpanStyle(textDecoration = TextDecoration.LineThrough, color = c.textDim)
                ) {
                    append(span.text)
                }
                is MdInlineSpan.Code -> withStyle(
                    SpanStyle(
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.5.sp,
                        background = c.bgSurface,
                        color = c.accent,
                        fontWeight = FontWeight.SemiBold
                    )
                ) {
                    append(" ${span.code} ")
                }
                is MdInlineSpan.Link -> withStyle(
                    SpanStyle(
                        color = c.accent,
                        textDecoration = TextDecoration.Underline,
                        fontWeight = FontWeight.Medium
                    )
                ) {
                    append(span.label)
                }
            }
        }
    }
}
