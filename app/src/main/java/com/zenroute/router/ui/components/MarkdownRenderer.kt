package com.zenroute.router.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zenroute.router.ui.theme.ZenColors

private sealed class MdBlock {
    data class Heading(val level: Int, val text: String) : MdBlock()
    data class Paragraph(val text: String) : MdBlock()
    data class BulletItem(val indentLevel: Int, val text: String) : MdBlock()
    data class OrderedItem(val indentLevel: Int, val marker: String, val text: String) : MdBlock()
    data class Quote(val text: String) : MdBlock()
    data class Table(val headers: List<String>, val rows: List<List<String>>) : MdBlock()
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
 * Supports H1-H4 headings, bold, italic, bold-italic, strikethrough, inline code, links,
 * nested bullets (• / ○ / ▪), ordered lists, blockquotes, dividers, tables, and inline chemistry/math cleanup.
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
                    MarkdownTableView(headers = block.headers, rows = block.rows)
                }
            }
        }
    }
}

@Composable
private fun MarkdownTableView(
    headers: List<String>,
    rows: List<List<String>>
) {
    val shape = RoundedCornerShape(14.dp)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Color(0xFF0D0F14))
            .border(1.dp, ZenColors.HairlineMid, shape)
            .horizontalScroll(rememberScrollState())
    ) {
        Column {
            // Header row
            Row(
                modifier = Modifier
                    .background(Color(0xFF171B24))
                    .padding(vertical = 9.dp, horizontal = 10.dp)
            ) {
                headers.forEach { cell ->
                    Text(
                        text = renderInline(cell),
                        style = BODY_STYLE.copy(
                            fontSize = 13.5.sp,
                            lineHeight = 19.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = ZenColors.TextPrimary
                        ),
                        modifier = Modifier
                            .widthIn(min = 110.dp, max = 210.dp)
                            .padding(horizontal = 8.dp)
                    )
                }
            }
            rows.forEachIndexed { idx, row ->
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(ZenColors.HairlineMid)
                )
                Row(
                    modifier = Modifier
                        .background(if (idx % 2 == 1) Color(0xFF11141C) else Color.Transparent)
                        .padding(vertical = 8.dp, horizontal = 10.dp)
                ) {
                    val colCount = maxOf(headers.size, row.size)
                    for (c in 0 until colCount) {
                        Text(
                            text = renderInline(row.getOrElse(c) { "" }),
                            style = BODY_STYLE.copy(
                                fontSize = 13.5.sp,
                                lineHeight = 19.sp,
                                color = ZenColors.TextSecondary
                            ),
                            modifier = Modifier
                                .widthIn(min = 110.dp, max = 210.dp)
                                .padding(horizontal = 8.dp)
                        )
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
private val TABLE_SEP_REGEX = Regex("^\\|?[\\s:]*-{2,}[\\s:]*(\\|[\\s:]*-{2,}[\\s:]*)*\\|?$")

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
            val rows = ArrayList<List<String>>()
            i += 2
            while (i < lines.size && lines[i].trim().contains('|') && lines[i].trim().isNotEmpty()) {
                rows.add(splitTableRow(lines[i].trim()))
                i++
            }
            out.add(MdBlock.Table(headers, rows))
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

        // Normal paragraph line (merge adjacent plain lines nicely)
        if (paraBuf.isNotEmpty()) paraBuf.append("\n")
        paraBuf.append(trimmed)
        i++
    }

    flushPara()
    return out
}

private fun splitTableRow(line: String): List<String> {
    return line.trim().trim('|').split('|').map { it.trim() }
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
    // Unwrap display $$...$$ and inline $...$ without touching currency like "$10"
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
                            fontSize = 13.5.sp,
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
                    append(label)
                    pop()
                }
                m.groupValues[5].isNotEmpty() -> {
                    pushStyle(SpanStyle(fontWeight = FontWeight.Bold, fontStyle = FontStyle.Italic, color = ZenColors.TextPrimary))
                    append(m.groupValues[6])
                    pop()
                }
                m.groupValues[7].isNotEmpty() -> {
                    pushStyle(SpanStyle(fontWeight = FontWeight.Bold, color = ZenColors.TextPrimary))
                    append(m.groupValues[8])
                    pop()
                }
                m.groupValues[9].isNotEmpty() -> {
                    pushStyle(SpanStyle(fontWeight = FontWeight.Bold, color = ZenColors.TextPrimary))
                    append(m.groupValues[10])
                    pop()
                }
                m.groupValues[11].isNotEmpty() -> {
                    pushStyle(SpanStyle(textDecoration = TextDecoration.LineThrough, color = ZenColors.TextTertiary))
                    append(m.groupValues[12])
                    pop()
                }
                m.groupValues[13].isNotEmpty() -> {
                    pushStyle(SpanStyle(fontStyle = FontStyle.Italic, color = Color(0xFFE2E6F0)))
                    append(m.groupValues[13])
                    pop()
                }
                m.groupValues[14].isNotEmpty() -> {
                    pushStyle(SpanStyle(fontStyle = FontStyle.Italic, color = Color(0xFFE2E6F0)))
                    append(m.groupValues[14])
                    pop()
                }
            }
            cursor = m.range.last + 1
        }
        if (cursor < text.length) {
            append(text.substring(cursor))
        }
    }
}
