package com.zenroute.router.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zenroute.router.ui.theme.ZenColors

private sealed class MdBlock {
    data class Heading(val level: Int, val text: String) : MdBlock()
    data class Paragraph(val text: String) : MdBlock()
    data class BulletItem(val indentLevel: Int, val text: String) : MdBlock()
    data class OrderedItem(val indentLevel: Int, val marker: String, val text: String) : MdBlock()
    data class Quote(val text: String) : MdBlock()
    data class Table(
        val headers: List<String>,
        val alignments: List<TextAlign>,
        val rows: List<List<String>>
    ) : MdBlock()
    data object Divider : MdBlock()
}

private val BODY_STYLE = TextStyle(
    fontFamily = FontFamily.SansSerif,
    fontWeight = FontWeight.Normal,
    fontSize = 15.5.sp,
    lineHeight = 24.sp,
    color = Color(0xFFECEFF6)
)

/**
 * Lightweight, zero-dependency Markdown renderer crafted for Gemini-like full-width reading:
 * Supports H1-H6 headings, nested bold/italic/code/strikethrough/links, nested bullets,
 * ordered lists, blockquotes, dividers, mathematically column-aligned scrollable tables,
 * and inline chemistry/math cleanup.
 */
@Composable
fun MarkdownText(
    markdown: String,
    modifier: Modifier = Modifier
) {
    val blocks = remember(markdown) { parseBlocks(markdown) }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        blocks.forEach { block ->
            when (block) {
                is MdBlock.Heading -> {
                    val style = when (block.level) {
                        1 -> BODY_STYLE.copy(
                            fontSize = 23.sp,
                            lineHeight = 30.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = (-0.4).sp,
                            color = ZenColors.TextPrimary
                        )
                        2 -> BODY_STYLE.copy(
                            fontSize = 19.sp,
                            lineHeight = 26.sp,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = (-0.25).sp,
                            color = ZenColors.TextPrimary
                        )
                        3 -> BODY_STYLE.copy(
                            fontSize = 17.sp,
                            lineHeight = 24.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = ZenColors.TextPrimary
                        )
                        else -> BODY_STYLE.copy(
                            fontSize = 15.5.sp,
                            lineHeight = 22.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = ZenColors.TextPrimary
                        )
                    }
                    Text(
                        text = renderInline(block.text),
                        style = style,
                        modifier = Modifier.padding(top = if (block.level <= 2) 6.dp else 3.dp)
                    )
                }

                is MdBlock.Paragraph -> {
                    Text(
                        text = renderInline(block.text),
                        style = BODY_STYLE
                    )
                }

                is MdBlock.BulletItem -> {
                    val level = block.indentLevel.coerceIn(0, 3)
                    val marker = when (level) {
                        0 -> "•"
                        1 -> "○"
                        else -> "▪"
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = (level * 18).dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Text(
                            text = marker,
                            style = BODY_STYLE.copy(
                                color = if (level == 0) ZenColors.TextPrimary else ZenColors.TextSecondary,
                                fontWeight = FontWeight.Bold
                            )
                        )
                        Text(
                            text = renderInline(block.text),
                            style = BODY_STYLE,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                is MdBlock.OrderedItem -> {
                    val level = block.indentLevel.coerceIn(0, 3)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = (level * 18).dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Text(
                            text = block.marker,
                            style = BODY_STYLE.copy(
                                color = ZenColors.TextPrimary,
                                fontWeight = FontWeight.SemiBold
                            )
                        )
                        Text(
                            text = renderInline(block.text),
                            style = BODY_STYLE,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                is MdBlock.Quote -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(IntrinsicSize.Min)
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(0xFF10131A))
                            .padding(end = 12.dp, top = 8.dp, bottom = 8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .width(3.dp)
                                .fillMaxHeight()
                                .background(ZenColors.AccentMint.copy(alpha = 0.75f))
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = renderInline(block.text),
                            style = BODY_STYLE.copy(
                                color = ZenColors.TextSecondary,
                                fontStyle = FontStyle.Italic
                            ),
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                is MdBlock.Divider -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp)
                            .height(1.dp)
                            .background(ZenColors.HairlineMid)
                    )
                }

                is MdBlock.Table -> {
                    MarkdownTableView(
                        headers = block.headers,
                        alignments = block.alignments,
                        rows = block.rows
                    )
                }
            }
        }
    }
}

/**
 * True grid-measured Markdown table:
 * Computes one shared locked pixel width per column across the header and EVERY row,
 * stretches proportionally to fill the viewport when narrow, and scrolls horizontally
 * in perfect lockstep with full-width header/row stripes and crisp column hairlines when wide.
 */
@Composable
private fun MarkdownTableView(
    headers: List<String>,
    alignments: List<TextAlign>,
    rows: List<List<String>>
) {
    val colCount = remember(headers, rows) {
        maxOf(headers.size, rows.maxOfOrNull { it.size } ?: 0)
    }
    if (colCount == 0) return

    val allRows = remember(headers, rows, colCount) {
        val normalizedHeader = List(colCount) { c -> headers.getOrElse(c) { "" } }
        val normalizedBody = rows.map { r -> List(colCount) { c -> r.getOrElse(c) { "" } } }
        listOf(normalizedHeader) + normalizedBody
    }
    val rowCount = allRows.size
    val shape = RoundedCornerShape(14.dp)
    val density = LocalDensity.current

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Color(0xFF0D0F14))
            .border(1.dp, ZenColors.HairlineMid, shape)
    ) {
        val safeViewportDp = if (maxWidth != Dp.Infinity && maxWidth > 0.dp) maxWidth else 320.dp
        val viewportWidthPx = with(density) { safeViewportDp.roundToPx() }
        val minColPx = with(density) { 56.dp.roundToPx() }
        val maxColPx = with(density) { 250.dp.roundToPx() }
        val dividerPx = with(density) { 1.dp.roundToPx().coerceAtLeast(1) }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
        ) {
            Layout(
                content = {
                    // 1. Row background surfaces (0 until rowCount)
                    for (r in 0 until rowCount) {
                        val bg = when {
                            r == 0 -> Color(0xFF171B24)
                            r % 2 == 0 -> Color(0xFF11141C)
                            else -> Color.Transparent
                        }
                        Box(modifier = Modifier.background(bg))
                    }

                    // 2. Horizontal row dividers (rowCount - 1)
                    for (r in 1 until rowCount) {
                        val divColor = if (r == 1) ZenColors.HairlineTop else ZenColors.HairlineMid
                        Box(modifier = Modifier.background(divColor))
                    }

                    // 3. Vertical column hairlines (colCount - 1)
                    for (c in 1 until colCount) {
                        Box(modifier = Modifier.background(Color.White.copy(alpha = 0.06f)))
                    }

                    // 4. All table cells (rowCount * colCount)
                    for (r in 0 until rowCount) {
                        val isHeader = r == 0
                        val rowCells = allRows[r]
                        for (c in 0 until colCount) {
                            val align = alignments.getOrElse(c) { TextAlign.Start }
                            val boxAlign = when (align) {
                                TextAlign.Center -> Alignment.TopCenter
                                TextAlign.End -> Alignment.TopEnd
                                else -> Alignment.TopStart
                            }
                            Box(
                                modifier = Modifier.padding(
                                    horizontal = 12.dp,
                                    vertical = if (isHeader) 10.dp else 9.dp
                                ),
                                contentAlignment = boxAlign
                            ) {
                                Text(
                                    text = renderInline(rowCells[c]),
                                    textAlign = align,
                                    style = if (isHeader) {
                                        BODY_STYLE.copy(
                                            fontSize = 13.5.sp,
                                            lineHeight = 19.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = ZenColors.TextPrimary
                                        )
                                    } else {
                                        BODY_STYLE.copy(
                                            fontSize = 13.5.sp,
                                            lineHeight = 19.5.sp,
                                            color = ZenColors.TextSecondary
                                        )
                                    }
                                )
                            }
                        }
                    }
                }
            ) { measurables, _ ->
                val rowBgStart = 0
                val hDivStart = rowCount
                val vDivStart = hDivStart + (rowCount - 1)
                val cellStart = vDivStart + (colCount - 1)

                // Step 1: Compute one unified column width across header + all body rows
                val colWidths = IntArray(colCount) { c ->
                    var widest = minColPx
                    for (r in 0 until rowCount) {
                        val m = measurables[cellStart + r * colCount + c]
                        val natural = runCatching { m.maxIntrinsicWidth(Int.MAX_VALUE) }.getOrDefault(minColPx)
                        if (natural > widest) widest = natural
                    }
                    widest.coerceIn(minColPx, maxColPx)
                }

                // Step 2: If narrow, stretch proportionally to fill the full card width cleanly
                val naturalTotal = colWidths.sum()
                if (naturalTotal in 1 until viewportWidthPx) {
                    val extra = viewportWidthPx - naturalTotal
                    var distributed = 0
                    for (c in 0 until colCount) {
                        val add = if (c == colCount - 1) {
                            extra - distributed
                        } else {
                            ((extra.toLong() * colWidths[c].toLong()) / naturalTotal.toLong()).toInt()
                        }
                        colWidths[c] += add
                        distributed += add
                    }
                }

                val totalWidth = colWidths.sum().coerceAtLeast(viewportWidthPx)

                // Step 3: Measure every cell once with the exact locked column width
                val cellPlaceables = Array(rowCount) { r ->
                    Array(colCount) { c ->
                        val m = measurables[cellStart + r * colCount + c]
                        m.measure(
                            Constraints(
                                minWidth = colWidths[c],
                                maxWidth = colWidths[c],
                                minHeight = 0,
                                maxHeight = Constraints.Infinity
                            )
                        )
                    }
                }

                // Step 4: Compute exact height of each row
                val rowHeights = IntArray(rowCount) { r ->
                    var maxH = 0
                    for (c in 0 until colCount) {
                        val h = cellPlaceables[r][c].height
                        if (h > maxH) maxH = h
                    }
                    maxH
                }
                val totalHeight = rowHeights.sum()

                // Step 5: Measure full-width row backgrounds & grid dividers
                val rowBgPlaceables = Array(rowCount) { r ->
                    measurables[rowBgStart + r].measure(Constraints.fixed(totalWidth, rowHeights[r]))
                }
                val hDivPlaceables = Array(rowCount - 1) { i ->
                    measurables[hDivStart + i].measure(Constraints.fixed(totalWidth, dividerPx))
                }
                val vDivPlaceables = Array(colCount - 1) { i ->
                    measurables[vDivStart + i].measure(Constraints.fixed(dividerPx, totalHeight))
                }

                // Step 6: Place everything on locked pixel coordinates
                layout(totalWidth, totalHeight) {
                    var y = 0
                    for (r in 0 until rowCount) {
                        rowBgPlaceables[r].placeRelative(0, y)
                        if (r > 0) {
                            hDivPlaceables[r - 1].placeRelative(0, y)
                        }
                        var x = 0
                        for (c in 0 until colCount) {
                            cellPlaceables[r][c].placeRelative(x, y)
                            x += colWidths[c]
                        }
                        y += rowHeights[r]
                    }
                    var vx = 0
                    for (c in 0 until colCount - 1) {
                        vx += colWidths[c]
                        vDivPlaceables[c].placeRelative(vx, 0)
                    }
                }
            }
        }
    }
}

private val HEADING_REGEX = Regex("^(#{1,6})\\s+(.+)$")
private val DIVIDER_REGEX = Regex("^(\\s*[-*_]\\s*){3,}$")
private val BULLET_REGEX = Regex("^(\\s*)[-*+•○]\\s+(.+)$")
private val ORDERED_REGEX = Regex("^(\\s*)(\\d+[.)])\\s+(.+)$")
private val TABLE_SEP_REGEX = Regex("^\\|?[\\s:]*-+[\\s:]*(\\|[\\s:]*-+[\\s:]*)+\\|?$")
private val BR_TAG_REGEX = Regex("<br\\s*/?>", RegexOption.IGNORE_CASE)

private fun parseBlocks(raw: String): List<MdBlock> {
    val lines = raw.replace("\r\n", "\n").lines()
    val out = ArrayList<MdBlock>()
    val paraBuf = StringBuilder()
    var i = 0

    fun flushPara() {
        val text = paraBuf.toString().trim()
        if (text.isNotEmpty()) out.add(MdBlock.Paragraph(text))
        paraBuf.setLength(0)
    }

    while (i < lines.size) {
        val line = lines[i]
        val trimmed = line.trim()

        if (trimmed.isEmpty()) {
            flushPara()
            i++
            continue
        }

        // Horizontal divider
        if (DIVIDER_REGEX.matches(trimmed) && !trimmed.contains("|")) {
            flushPara()
            out.add(MdBlock.Divider)
            i++
            continue
        }

        // Heading (# ... ######)
        val hMatch = HEADING_REGEX.matchEntire(trimmed)
        if (hMatch != null) {
            flushPara()
            out.add(MdBlock.Heading(hMatch.groupValues[1].length, hMatch.groupValues[2].trim()))
            i++
            continue
        }

        // Markdown Table (header line with | followed by separator line ---|---)
        if (trimmed.contains('|') && i + 1 < lines.size && TABLE_SEP_REGEX.matches(lines[i + 1].trim())) {
            flushPara()
            val headers = splitTableRow(trimmed)
            val alignments = parseTableAlignments(lines[i + 1].trim())
            val rows = ArrayList<List<String>>()
            i += 2
            while (i < lines.size && lines[i].trim().contains('|') && lines[i].trim().isNotEmpty()) {
                val rowTrimmed = lines[i].trim()
                if (!TABLE_SEP_REGEX.matches(rowTrimmed)) {
                    rows.add(splitTableRow(rowTrimmed))
                }
                i++
            }
            out.add(MdBlock.Table(headers, alignments, rows))
            continue
        }

        // Blockquote (> ...)
        if (trimmed.startsWith(">")) {
            flushPara()
            val quoteLines = ArrayList<String>()
            while (i < lines.size && lines[i].trim().startsWith(">")) {
                quoteLines.add(lines[i].trim().removePrefix(">").trim())
                i++
            }
            out.add(MdBlock.Quote(quoteLines.joinToString("\n")))
            continue
        }

        // Bullet list item
        val bMatch = BULLET_REGEX.matchEntire(line)
        if (bMatch != null) {
            flushPara()
            val spaces = bMatch.groupValues[1].replace("\t", "  ").length
            val level = (spaces / 2).coerceIn(0, 3)
            out.add(MdBlock.BulletItem(level, bMatch.groupValues[2].trim()))
            i++
            continue
        }

        // Ordered list item
        val oMatch = ORDERED_REGEX.matchEntire(line)
        if (oMatch != null) {
            flushPara()
            val spaces = oMatch.groupValues[1].replace("\t", "  ").length
            val level = (spaces / 2).coerceIn(0, 3)
            out.add(MdBlock.OrderedItem(level, oMatch.groupValues[2], oMatch.groupValues[3].trim()))
            i++
            continue
        }

        // Normal paragraph line
        if (paraBuf.isNotEmpty()) paraBuf.append("\n")
        paraBuf.append(trimmed)
        i++
    }

    flushPara()
    return out
}

/**
 * Splits a Markdown table row while respecting inline backtick spans (`a | b`) and escaped pipes (\|),
 * and converts HTML <br> tags into clean line breaks.
 */
private fun splitTableRow(line: String): List<String> {
    var s = line.trim()
    if (s.startsWith("|")) s = s.substring(1)
    if (s.endsWith("|") && !s.endsWith("\\|")) s = s.substring(0, s.length - 1)

    val cells = ArrayList<String>()
    val cur = StringBuilder()
    var inBacktick = false
    var i = 0
    while (i < s.length) {
        val ch = s[i]
        if (ch == '\\' && i + 1 < s.length && s[i + 1] == '|') {
            cur.append('|')
            i += 2
            continue
        }
        if (ch == '`') {
            inBacktick = !inBacktick
            cur.append(ch)
            i++
            continue
        }
        if (ch == '|' && !inBacktick) {
            cells.add(BR_TAG_REGEX.replace(cur.toString().trim(), "\n"))
            cur.setLength(0)
            i++
            continue
        }
        cur.append(ch)
        i++
    }
    cells.add(BR_TAG_REGEX.replace(cur.toString().trim(), "\n"))
    return cells
}

private fun parseTableAlignments(separatorLine: String): List<TextAlign> {
    return splitTableRow(separatorLine).map { token ->
        val t = token.trim()
        when {
            t.startsWith(":") && t.endsWith(":") -> TextAlign.Center
            t.endsWith(":") -> TextAlign.End
            else -> TextAlign.Start
        }
    }
}

private val SUB_MAP = mapOf(
    '0' to '₀', '1' to '₁', '2' to '₂', '3' to '₃', '4' to '₄',
    '5' to '₅', '6' to '₆', '7' to '₇', '8' to '₈', '9' to '₉',
    '+' to '₊', '-' to '₋', 'n' to 'ₙ', 'x' to 'ₓ'
)

private val SUP_MAP = mapOf(
    '0' to '⁰', '1' to '¹', '2' to '²', '3' to '³', '4' to '⁴',
    '5' to '⁵', '6' to '⁶', '7' to '⁷', '8' to '⁸', '9' to '⁹',
    '+' to '⁺', '-' to '⁻', 'n' to 'ⁿ'
)

private fun toUnicodeSub(s: String): String = s.map { SUB_MAP[it] ?: it }.joinToString("")
private fun toUnicodeSup(s: String): String = s.map { SUP_MAP[it] ?: it }.joinToString("")

private fun cleanInlineLatex(input: String): String {
    if (!input.contains('$') && !input.contains('\\')) return input
    var s = input
    s = s.replace(Regex("\\\$\\\$([\\s\\S]+?)\\\$\\\$")) { formatMathExpr(it.groupValues[1]) }
    s = s.replace(Regex("\\\$([^\$\\n]+?)\\\$")) { m ->
        val inner = m.groupValues[1]
        if (inner.isNotBlank() && !inner.startsWith(" ") && !inner.endsWith(" ")) {
            formatMathExpr(inner)
        } else m.value
    }
    return s
}

private fun formatMathExpr(expr: String): String {
    var s = expr.trim()
    s = s.replace(Regex("\\\\(?:text|mathrm|mathbf|ce)\\{([^{}]+)\\}")) { it.groupValues[1] }
    s = s.replace(Regex("\\\\frac\\{([^{}]+)\\}\\{([^{}]+)\\}")) { "(${it.groupValues[1]})/(${it.groupValues[2]})" }
    s = s.replace("\\rightarrow", "→")
        .replace("\\to", "→")
        .replace("\\leftarrow", "←")
        .replace("\\leftrightarrow", "↔")
        .replace("\\rightleftharpoons", "⇌")
        .replace("\\times", "×")
        .replace("\\cdot", "·")
        .replace("\\pm", "±")
        .replace("\\leq", "≤")
        .replace("\\geq", "≥")
        .replace("\\neq", "≠")
        .replace("\\approx", "≈")
        .replace("\\infty", "∞")
        .replace("\\degree", "°")
        .replace("^\\circ", "°")
        .replace("\\alpha", "α")
        .replace("\\beta", "β")
        .replace("\\gamma", "γ")
        .replace("\\delta", "δ")
        .replace("\\Delta", "Δ")
        .replace("\\pi", "π")
        .replace("\\theta", "θ")
        .replace("\\lambda", "λ")
        .replace("\\mu", "μ")
        .replace("\\omega", "ω")
        .replace("\\Omega", "Ω")
        .replace("\\-", "−")
    s = s.replace(Regex("_\\{([0-9+\\-nx]+)\\}")) { toUnicodeSub(it.groupValues[1]) }
    s = s.replace(Regex("_([0-9])")) { toUnicodeSub(it.groupValues[1]) }
    s = s.replace(Regex("\\^\\{([0-9+\\-n]+)\\}")) { toUnicodeSup(it.groupValues[1]) }
    s = s.replace(Regex("\\^([0-9+\\-])")) { toUnicodeSup(it.groupValues[1]) }
    return s
}

private val INLINE_TOKEN_REGEX = Regex(
    "(`[^`\\n]+`)" +                                      // 1: inline code
        "|(\\[([^\\]\\n]+)]\\((https?://[^\\s)]+)\\))" +   // 2: [label](url), 3: label, 4: url
        "|(\\*\\*\\*(.+?)\\*\\*\\*)" +                     // 5: ***bold italic***, 6: inner
        "|(\\*\\*(.+?)\\*\\*)" +                           // 7: **bold**, 8: inner
        "|(__(.+?)__)" +                                   // 9: __bold__, 10: inner
        "|(~~(.+?)~~)" +                                   // 11: ~~strike~~, 12: inner
        "|(?<![\\w*])\\*([^\\s*](?:[^*]*?[^\\s*])?)\\*(?!\\*)" + // 13: *italic*
        "|(?<![\\w_])_([^\\s_](?:[^_]*?[^\\s_])?)_(?!\\w)"       // 14: _italic_
)

private fun renderInline(raw: String): AnnotatedString {
    val text = cleanInlineLatex(raw)
    return buildAnnotatedString {
        appendInline(text, depth = 0)
    }
}

private fun AnnotatedString.Builder.appendInline(text: String, depth: Int) {
    if (depth > 4) {
        append(text)
        return
    }
    var cursor = 0
    for (m in INLINE_TOKEN_REGEX.findAll(text)) {
        if (m.range.first > cursor) {
            append(text.substring(cursor, m.range.first))
        }
        when {
            m.groupValues[1].isNotEmpty() -> {
                val code = m.groupValues[1].removeSurrounding("`")
                pushStyle(
                    SpanStyle(
                        fontFamily = FontFamily.Monospace,
                        fontSize = 13.sp,
                        color = ZenColors.AccentMint,
                        background = Color(0xFF191D26)
                    )
                )
                append(" $code ")
                pop()
            }
            m.groupValues[2].isNotEmpty() -> {
                val label = m.groupValues[3]
                val url = m.groupValues[4]
                pushLink(
                    LinkAnnotation.Url(
                        url = url,
                        styles = TextLinkStyles(
                            style = SpanStyle(
                                color = ZenColors.AccentBlue,
                                textDecoration = TextDecoration.Underline
                            )
                        )
                    )
                )
                appendInline(label, depth + 1)
                pop()
            }
            m.groupValues[5].isNotEmpty() -> {
                pushStyle(SpanStyle(fontWeight = FontWeight.Bold, fontStyle = FontStyle.Italic, color = ZenColors.TextPrimary))
                appendInline(m.groupValues[6], depth + 1)
                pop()
            }
            m.groupValues[7].isNotEmpty() -> {
                pushStyle(SpanStyle(fontWeight = FontWeight.Bold, color = ZenColors.TextPrimary))
                appendInline(m.groupValues[8], depth + 1)
                pop()
            }
            m.groupValues[9].isNotEmpty() -> {
                pushStyle(SpanStyle(fontWeight = FontWeight.Bold, color = ZenColors.TextPrimary))
                appendInline(m.groupValues[10], depth + 1)
                pop()
            }
            m.groupValues[11].isNotEmpty() -> {
                pushStyle(SpanStyle(textDecoration = TextDecoration.LineThrough, color = ZenColors.TextTertiary))
                appendInline(m.groupValues[12], depth + 1)
                pop()
            }
            m.groupValues[13].isNotEmpty() -> {
                pushStyle(SpanStyle(fontStyle = FontStyle.Italic, color = Color(0xFFE2E6F0)))
                appendInline(m.groupValues[13], depth + 1)
                pop()
            }
            m.groupValues[14].isNotEmpty() -> {
                pushStyle(SpanStyle(fontStyle = FontStyle.Italic, color = Color(0xFFE2E6F0)))
                appendInline(m.groupValues[14], depth + 1)
                pop()
            }
        }
        cursor = m.range.last + 1
    }
    if (cursor < text.length) {
        append(text.substring(cursor))
    }
}
