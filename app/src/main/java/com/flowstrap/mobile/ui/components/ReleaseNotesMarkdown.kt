package com.flowstrap.mobile.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.flowstrap.mobile.R
import com.flowstrap.mobile.i18n.AppStrings

sealed interface MarkdownBlock {
    data class Heading(val level: Int, val inlines: List<MarkdownInline>) : MarkdownBlock
    data class Paragraph(val inlines: List<MarkdownInline>) : MarkdownBlock
    data class BulletItem(val indent: Int, val inlines: List<MarkdownInline>) : MarkdownBlock
    data class OrderedItem(val number: String, val indent: Int, val inlines: List<MarkdownInline>) : MarkdownBlock
    data class Quote(val alertKind: String?, val lines: List<List<MarkdownInline>>) : MarkdownBlock
    data class CodeBlock(val language: String?, val code: String) : MarkdownBlock
    data object Divider : MarkdownBlock
}

sealed interface MarkdownInline {
    data class Text(val value: String) : MarkdownInline
    data class Bold(val children: List<MarkdownInline>) : MarkdownInline
    data class Italic(val children: List<MarkdownInline>) : MarkdownInline
    data class Strike(val children: List<MarkdownInline>) : MarkdownInline
    data class Code(val value: String) : MarkdownInline
    data class Link(val label: List<MarkdownInline>, val url: String) : MarkdownInline
}

private val htmlCommentRegex = Regex("<!--.*?-->", setOf(RegexOption.DOT_MATCHES_ALL))
private val htmlTagRegex = Regex("</?(?:details|div|span|p|br\\s*/?|sub|sup|picture|source\\b[^>]*|a\\b[^>]*|img\\b[^>]*)>", RegexOption.IGNORE_CASE)
private val summaryTagRegex = Regex("<summary>(.*?)</summary>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
private val headingRegex = Regex("^(#{1,6})\\s+(.+?)\\s*#*\\s*$")
private val dividerRegex = Regex("^\\s*(?:([-*_])\\s*){3,}$")
private val bulletRegex = Regex("^(\\s*)[-*+]\\s+(.+)$")
private val orderedRegex = Regex("^(\\s*)(\\d+)\\.\\s+(.+)$")
private val fenceRegex = Regex("^\\s*```\\s*([A-Za-z0-9_+.-]*)\\s*$")
private val alertRegex = Regex("^\\[!([A-Z]+)\\]\\s*$")
private val bareUrlRegex = Regex("https?://[^\\s<>()]+")
private val versionHeadingOnlyRegex = Regex("^v?\\d+\\.\\d+\\.\\d+(?:[-+][0-9A-Za-z.-]+)?(?:\\s*\\(\\d{4}-\\d{2}-\\d{2}\\))?$")

private fun isSafeUrl(url: String): Boolean {
    val trimmed = url.trim()
    return trimmed.startsWith("https://", ignoreCase = true) ||
        trimmed.startsWith("http://", ignoreCase = true)
}

fun parseReleaseNotesMarkdown(raw: String): List<MarkdownBlock> {
    val cleaned = raw
        .replace("\r\n", "\n")
        .replace('\r', '\n')
        .replace(htmlCommentRegex, "")
        .replace(summaryTagRegex) { "\n**${it.groupValues[1].trim()}**\n" }
        .replace(htmlTagRegex, "")
        .trim()
    if (cleaned.isEmpty()) return emptyList()

    val lines = cleaned.split('\n')
    val blocks = mutableListOf<MarkdownBlock>()
    var i = 0
    while (i < lines.size) {
        val line = lines[i]
        val trimmed = line.trim()
        if (trimmed.isEmpty()) {
            i++
            continue
        }

        val fenceMatch = fenceRegex.matchEntire(line)
        if (fenceMatch != null) {
            val lang = fenceMatch.groupValues[1].ifBlank { null }
            val codeLines = mutableListOf<String>()
            i++
            while (i < lines.size && !lines[i].trim().startsWith("```")) {
                codeLines += lines[i]
                i++
            }
            if (i < lines.size) i++
            blocks += MarkdownBlock.CodeBlock(lang, codeLines.joinToString("\n").trimEnd())
            continue
        }

        if (dividerRegex.matches(trimmed)) {
            blocks += MarkdownBlock.Divider
            i++
            continue
        }

        val headingMatch = headingRegex.matchEntire(trimmed)
        if (headingMatch != null) {
            blocks += MarkdownBlock.Heading(
                level = headingMatch.groupValues[1].length,
                inlines = parseMarkdownInline(headingMatch.groupValues[2])
            )
            i++
            continue
        }

        if (trimmed.startsWith(">")) {
            val quoteRaw = mutableListOf<String>()
            while (i < lines.size && lines[i].trim().startsWith(">")) {
                quoteRaw += lines[i].trim().removePrefix(">").trimStart()
                i++
            }
            var alertKind: String? = null
            if (quoteRaw.isNotEmpty()) {
                val alert = alertRegex.matchEntire(quoteRaw.first().trim())
                if (alert != null) {
                    alertKind = alert.groupValues[1]
                    quoteRaw.removeAt(0)
                }
            }
            val parsedLines = quoteRaw.filter { it.isNotBlank() }.map { parseMarkdownInline(it) }
            if (parsedLines.isNotEmpty() || alertKind != null) {
                blocks += MarkdownBlock.Quote(alertKind, parsedLines)
            }
            continue
        }

        val bulletMatch = bulletRegex.matchEntire(line)
        if (bulletMatch != null) {
            val indent = (bulletMatch.groupValues[1].length / 2).coerceAtMost(3)
            blocks += MarkdownBlock.BulletItem(indent, parseMarkdownInline(bulletMatch.groupValues[2].trim()))
            i++
            continue
        }

        val orderedMatch = orderedRegex.matchEntire(line)
        if (orderedMatch != null) {
            val indent = (orderedMatch.groupValues[1].length / 2).coerceAtMost(3)
            blocks += MarkdownBlock.OrderedItem(
                number = orderedMatch.groupValues[2],
                indent = indent,
                inlines = parseMarkdownInline(orderedMatch.groupValues[3].trim())
            )
            i++
            continue
        }

        val paraLines = mutableListOf<String>()
        while (i < lines.size) {
            val current = lines[i]
            val t = current.trim()
            if (t.isEmpty() ||
                fenceRegex.matches(current) ||
                dividerRegex.matches(t) ||
                headingRegex.matches(t) ||
                t.startsWith(">") ||
                bulletRegex.matches(current) ||
                orderedRegex.matches(current)
            ) {
                break
            }
            paraLines += t
            i++
        }
        if (paraLines.isNotEmpty()) {
            blocks += MarkdownBlock.Paragraph(parseMarkdownInline(paraLines.joinToString(" ")))
        }
    }
    return blocks
}

fun parseMarkdownInline(text: String, depth: Int = 0): List<MarkdownInline> {
    if (text.isEmpty()) return emptyList()
    if (depth > 4) return listOf(MarkdownInline.Text(text))

    val out = mutableListOf<MarkdownInline>()
    val plain = StringBuilder()
    fun flush() {
        if (plain.isNotEmpty()) {
            out += MarkdownInline.Text(plain.toString())
            plain.clear()
        }
    }

    var i = 0
    val n = text.length
    while (i < n) {
        val ch = text[i]

        // Backslash escape
        if (ch == '\\' && i + 1 < n && text[i + 1] in "\\`*_{}[]()#+-.!~") {
            plain.append(text[i + 1])
            i += 2
            continue
        }

        // Inline code: `code`
        if (ch == '`') {
            val end = text.indexOf('`', i + 1)
            if (end > i + 1) {
                flush()
                out += MarkdownInline.Code(text.substring(i + 1, end))
                i = end + 1
                continue
            }
        }

        // Image: ![alt](url) -> show alt cleanly without raw markdown
        if (ch == '!' && i + 1 < n && text[i + 1] == '[') {
            val parsed = parseBracketLink(text, i + 1)
            if (parsed != null) {
                flush()
                val alt = parsed.first.trim()
                if (alt.isNotEmpty()) out += MarkdownInline.Text("[$alt]")
                i = parsed.third
                continue
            }
        }

        // Link: [label](url)
        if (ch == '[') {
            val parsed = parseBracketLink(text, i)
            if (parsed != null) {
                flush()
                val (labelRaw, urlRaw, nextIdx) = parsed
                val labelNodes = parseMarkdownInline(labelRaw, depth + 1)
                if (isSafeUrl(urlRaw)) {
                    out += MarkdownInline.Link(labelNodes, urlRaw.trim())
                } else {
                    out += labelNodes
                }
                i = nextIdx
                continue
            }
        }

        // Bold + Italic: ***text*** or ___text___
        if ((text.startsWith("***", i) || text.startsWith("___", i))) {
            val delim = text.substring(i, i + 3)
            val end = text.indexOf(delim, i + 3)
            if (end > i + 3) {
                flush()
                out += MarkdownInline.Bold(listOf(MarkdownInline.Italic(parseMarkdownInline(text.substring(i + 3, end), depth + 1))))
                i = end + 3
                continue
            }
        }

        // Bold: **text** or __text__
        if (text.startsWith("**", i) || text.startsWith("__", i)) {
            val delim = text.substring(i, i + 2)
            val end = text.indexOf(delim, i + 2)
            if (end > i + 2) {
                flush()
                out += MarkdownInline.Bold(parseMarkdownInline(text.substring(i + 2, end), depth + 1))
                i = end + 2
                continue
            }
        }

        // Strikethrough: ~~text~~
        if (text.startsWith("~~", i)) {
            val end = text.indexOf("~~", i + 2)
            if (end > i + 2) {
                flush()
                out += MarkdownInline.Strike(parseMarkdownInline(text.substring(i + 2, end), depth + 1))
                i = end + 2
                continue
            }
        }

        // Italic: *text* or _text_ (avoid splitting snake_case identifiers)
        if (ch == '*' || (ch == '_' && (i == 0 || !text[i - 1].isLetterOrDigit()))) {
            val end = findClosingSingle(text, ch, i + 1)
            if (end > i + 1) {
                flush()
                out += MarkdownInline.Italic(parseMarkdownInline(text.substring(i + 1, end), depth + 1))
                i = end + 1
                continue
            }
        }

        // Auto-link bare http(s):// URLs
        if (text.startsWith("https://", i, ignoreCase = true) || text.startsWith("http://", i, ignoreCase = true)) {
            val match = bareUrlRegex.matchAt(text, i)
            if (match != null) {
                val url = match.value.trimEnd('.', ',', ';', '!', '?', ')', ']')
                if (isSafeUrl(url)) {
                    flush()
                    out += MarkdownInline.Link(listOf(MarkdownInline.Text(url)), url)
                    i += url.length
                    continue
                }
            }
        }

        plain.append(ch)
        i++
    }
    flush()
    return out
}

private fun parseBracketLink(text: String, openBracket: Int): Triple<String, String, Int>? {
    var depth = 0
    var closeBracket = -1
    for (idx in openBracket until text.length) {
        when (text[idx]) {
            '[' -> depth++
            ']' -> {
                depth--
                if (depth == 0) {
                    closeBracket = idx
                    break
                }
            }
        }
    }
    if (closeBracket < 0 || closeBracket + 1 >= text.length || text[closeBracket + 1] != '(') return null
    var parenDepth = 0
    var closeParen = -1
    for (idx in closeBracket + 1 until text.length) {
        when (text[idx]) {
            '(' -> parenDepth++
            ')' -> {
                parenDepth--
                if (parenDepth == 0) {
                    closeParen = idx
                    break
                }
            }
        }
    }
    if (closeParen < 0) return null
    val label = text.substring(openBracket + 1, closeBracket)
    val url = text.substring(closeBracket + 2, closeParen).trim()
    return Triple(label, url, closeParen + 1)
}

private fun findClosingSingle(text: String, delim: Char, from: Int): Int {
    var idx = from
    while (idx < text.length) {
        if (text[idx] == delim) {
            val isDouble = idx + 1 < text.length && text[idx + 1] == delim
            val afterWord = delim == '_' && idx + 1 < text.length && text[idx + 1].isLetterOrDigit()
            if (!isDouble && !afterWord && text[idx - 1] != ' ') {
                return idx
            }
        }
        idx++
    }
    return -1
}

private fun List<MarkdownInline>.toPlainText(): String = buildString {
    for (node in this@toPlainText) {
        when (node) {
            is MarkdownInline.Text -> append(node.value)
            is MarkdownInline.Code -> append(node.value)
            is MarkdownInline.Bold -> append(node.children.toPlainText())
            is MarkdownInline.Italic -> append(node.children.toPlainText())
            is MarkdownInline.Strike -> append(node.children.toPlainText())
            is MarkdownInline.Link -> append(node.label.toPlainText())
        }
    }
}

/**
 * Produces a concise plain-text summary suitable for compact 1–2 line cards
 * (e.g. HomeScreen's update banner) without raw Markdown tokens or URLs.
 */
fun summarizeReleaseNotes(raw: String): String {
    val blocks = parseReleaseNotesMarkdown(raw)
    if (blocks.isEmpty()) return raw.trim()
    val parts = mutableListOf<String>()
    for (block in blocks) {
        val text = when (block) {
            is MarkdownBlock.Heading -> {
                val plain = block.inlines.toPlainText().trim()
                if (versionHeadingOnlyRegex.matches(plain)) "" else plain
            }
            is MarkdownBlock.Paragraph -> block.inlines.toPlainText().trim()
            is MarkdownBlock.BulletItem -> block.inlines.toPlainText().trim()
            is MarkdownBlock.OrderedItem -> "${block.number}. ${block.inlines.toPlainText().trim()}"
            is MarkdownBlock.Quote -> block.lines.joinToString(" ") { it.toPlainText().trim() }.trim()
            is MarkdownBlock.CodeBlock -> ""
            MarkdownBlock.Divider -> ""
        }
        if (text.isNotEmpty()) {
            // Strip trailing commit hash references like "(37e7de8)" for cleaner summary
            val compact = text.replace(Regex("\\s*\\([0-9a-f]{7,10}\\)\\s*$"), "").trim()
            if (compact.isNotEmpty()) parts += compact
        }
        if (parts.size >= 4) break
    }
    return parts.joinToString("；").ifBlank { raw.trim() }
}

private fun AnnotatedString.Builder.appendInlines(
    nodes: List<MarkdownInline>,
    linkColor: Color,
    codeBg: Color,
    codeFg: Color
) {
    val linkStyles = TextLinkStyles(
        style = SpanStyle(
            color = linkColor,
            fontWeight = FontWeight.Medium,
            textDecoration = TextDecoration.Underline
        )
    )
    for (node in nodes) {
        when (node) {
            is MarkdownInline.Text -> append(node.value)
            is MarkdownInline.Bold -> withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) {
                appendInlines(node.children, linkColor, codeBg, codeFg)
            }
            is MarkdownInline.Italic -> withStyle(SpanStyle(fontStyle = FontStyle.Italic)) {
                appendInlines(node.children, linkColor, codeBg, codeFg)
            }
            is MarkdownInline.Strike -> withStyle(SpanStyle(textDecoration = TextDecoration.LineThrough)) {
                appendInlines(node.children, linkColor, codeBg, codeFg)
            }
            is MarkdownInline.Code -> withStyle(
                SpanStyle(
                    fontFamily = FontFamily.Monospace,
                    background = codeBg,
                    color = codeFg
                )
            ) {
                append(" ${node.value} ")
            }
            is MarkdownInline.Link -> {
                val plainLabel = node.label.toPlainText().trim()
                val isShortHash = plainLabel.length in 7..10 && plainLabel.all { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' }
                withLink(LinkAnnotation.Url(url = node.url, styles = linkStyles)) {
                    if (isShortHash) {
                        withStyle(SpanStyle(fontFamily = FontFamily.Monospace)) {
                            append(plainLabel)
                        }
                    } else {
                        appendInlines(node.label, linkColor, codeBg, codeFg)
                    }
                }
            }
        }
    }
}

@Composable
fun ReleaseNotesMarkdown(
    markdown: String,
    modifier: Modifier = Modifier,
    collapsedMaxBlocks: Int = 10
) {
    val blocks = remember(markdown) { parseReleaseNotesMarkdown(markdown) }
    var expanded by rememberSaveable(markdown) { mutableStateOf(false) }

    if (blocks.isEmpty()) {
        Text(
            text = markdown.ifBlank { AppStrings.get(R.string.cmp_releasenotesmarkdown_a03787, "暂无更新说明") },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = modifier
        )
        return
    }

    val linkColor = MaterialTheme.colorScheme.primary
    val codeBg = MaterialTheme.colorScheme.surfaceContainerHighest
    val codeFg = MaterialTheme.colorScheme.onSurface
    val canCollapse = blocks.size > collapsedMaxBlocks
    val visibleBlocks = if (canCollapse && !expanded) blocks.take(collapsedMaxBlocks) else blocks

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        visibleBlocks.forEach { block ->
            when (block) {
                is MarkdownBlock.Heading -> {
                    val annotated = remember(block, linkColor, codeBg, codeFg) {
                        buildAnnotatedString { appendInlines(block.inlines, linkColor, codeBg, codeFg) }
                    }
                    val style = when {
                        block.level <= 2 -> MaterialTheme.typography.titleSmall
                        else -> MaterialTheme.typography.labelLarge
                    }
                    val color = if (block.level <= 2) {
                        MaterialTheme.colorScheme.onSurface
                    } else {
                        MaterialTheme.colorScheme.primary
                    }
                    Text(
                        text = annotated,
                        style = style,
                        fontWeight = FontWeight.SemiBold,
                        color = color,
                        modifier = Modifier.padding(top = if (block.level <= 2) 2.dp else 4.dp)
                    )
                }

                is MarkdownBlock.Paragraph -> {
                    val annotated = remember(block, linkColor, codeBg, codeFg) {
                        buildAnnotatedString { appendInlines(block.inlines, linkColor, codeBg, codeFg) }
                    }
                    Text(
                        text = annotated,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }

                is MarkdownBlock.BulletItem -> {
                    val annotated = remember(block, linkColor, codeBg, codeFg) {
                        buildAnnotatedString { appendInlines(block.inlines, linkColor, codeBg, codeFg) }
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = (block.indent * 14).dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Box(
                            modifier = Modifier
                                .padding(top = 8.dp)
                                .size(if (block.indent == 0) 5.dp else 4.dp)
                                .clip(CircleShape)
                                .background(
                                    if (block.indent == 0) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                        )
                        Text(
                            text = annotated,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                is MarkdownBlock.OrderedItem -> {
                    val annotated = remember(block, linkColor, codeBg, codeFg) {
                        buildAnnotatedString { appendInlines(block.inlines, linkColor, codeBg, codeFg) }
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = (block.indent * 14).dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Text(
                            text = "${block.number}.",
                            style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = annotated,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                is MarkdownBlock.Quote -> {
                    val isWarning = block.alertKind in setOf("WARNING", "CAUTION")
                    val bg = if (isWarning) MaterialTheme.colorScheme.tertiaryContainer
                    else MaterialTheme.colorScheme.surfaceContainerHigh
                    val bar = if (isWarning) MaterialTheme.colorScheme.tertiary
                    else MaterialTheme.colorScheme.primary
                    val fg = if (isWarning) MaterialTheme.colorScheme.onTertiaryContainer
                    else MaterialTheme.colorScheme.onSurfaceVariant

                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = bg,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(IntrinsicSize.Min)
                                .padding(10.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(3.dp)
                                    .fillMaxHeight()
                                    .clip(CircleShape)
                                    .background(bar)
                            )
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                if (!block.alertKind.isNullOrBlank()) {
                                    Text(
                                        text = when (block.alertKind) {
                                            "NOTE" -> AppStrings.get(R.string.cmp_releasenotesmarkdown_26670d, "说明")
                                            "TIP" -> AppStrings.get(R.string.ovl_gameservice_ab3656, "提示")
                                            "IMPORTANT" -> AppStrings.get(R.string.cmp_releasenotesmarkdown_b7f467, "重要")
                                            "WARNING", "CAUTION" -> AppStrings.get(R.string.cmp_releasenotesmarkdown_f08b55, "注意")
                                            else -> block.alertKind
                                        },
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = bar
                                    )
                                }
                                block.lines.forEach { lineInlines ->
                                    val annotated = remember(lineInlines, linkColor, codeBg, codeFg) {
                                        buildAnnotatedString { appendInlines(lineInlines, linkColor, codeBg, codeFg) }
                                    }
                                    Text(
                                        text = annotated,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = fg
                                    )
                                }
                            }
                        }
                    }
                }

                is MarkdownBlock.CodeBlock -> {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHighest,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = block.code,
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier
                                .horizontalScroll(rememberScrollState())
                                .padding(horizontal = 12.dp, vertical = 10.dp)
                        )
                    }
                }

                MarkdownBlock.Divider -> {
                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                        modifier = Modifier.padding(vertical = 2.dp)
                    )
                }
            }
        }

        if (canCollapse) {
            TextButton(
                onClick = { expanded = !expanded },
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                modifier = Modifier.align(Alignment.End)
            ) {
                Text(
                    text = if (expanded) AppStrings.get(R.string.cmp_releasenotesmarkdown_f1f1a3, "收起说明") else AppStrings.get(R.string.cmp_releasenotesmarkdown_5145bc, "展开全部更新说明（共 ${blocks.size} 条）", blocks.size),
                    style = MaterialTheme.typography.labelMedium
                )
            }
        }
    }
}
