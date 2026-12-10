package app.huashan.reedflow.engine

import java.net.URI
import kotlin.math.max

data class InlineLinkRange(
    val start: Int,
    val end: Int,
    val url: String
)

/** Bold span `[start, end)` inside a block's text (from HTML `<strong>`/`<b>` or Markdown `**bold**`). */
data class InlineBoldRange(
    val start: Int,
    val end: Int
)

/** Inline styles besides bold: HTML `<em>`, `<code>`, `<del>`, `<u>`, `<mark>`, `<sup>`, `<sub>`… or Markdown. */
enum class InlineStyle { ITALIC, CODE, STRIKE, UNDERLINE, HIGHLIGHT, SUPERSCRIPT, SUBSCRIPT }

/** Style span `[start, end)` inside a block's text. */
data class InlineStyleRange(
    val start: Int,
    val end: Int,
    val style: InlineStyle
)

sealed interface ArticleBlock {
    data class Heading(val text: String, val level: Int) : ArticleBlock
    data class Paragraph(
        val text: String,
        val links: List<InlineLinkRange> = emptyList(),
        val bold: List<InlineBoldRange> = emptyList(),
        val styles: List<InlineStyleRange> = emptyList()
    ) : ArticleBlock
    data class PullQuote(
        val text: String,
        val links: List<InlineLinkRange> = emptyList(),
        val bold: List<InlineBoldRange> = emptyList(),
        val styles: List<InlineStyleRange> = emptyList()
    ) : ArticleBlock
    data class CodeBlock(val code: String) : ArticleBlock
    /** [level] is the nesting depth (0 = top-level list); [bullet] is "•"/"◦"/"▪" or "N." for ordered lists. */
    data class ListItem(
        val text: String,
        val bullet: String = "•",
        val links: List<InlineLinkRange> = emptyList(),
        val bold: List<InlineBoldRange> = emptyList(),
        val styles: List<InlineStyleRange> = emptyList(),
        val level: Int = 0
    ) : ArticleBlock
    /** A data table as plain-text cells; the first [headerRows] rows are header rows. */
    data class Table(val rows: List<List<String>>, val headerRows: Int = 0) : ArticleBlock
    data class Image(val url: String, val alt: String) : ArticleBlock
    data class EmbeddedMedia(val providerLabel: String, val url: String) : ArticleBlock
    data object Divider : ArticleBlock
}

/**
 * Private-use characters that stand in for inline style tags while a block's inline text is
 * parsed: kind 0 is bold, kind k > 0 is `InlineStyle.entries[k - 1]`; open = U+E000 + 2k, close = open + 1.
 */
private const val MARKER_BASE = 0xE000
private val INLINE_KINDS = 1 + InlineStyle.entries.size
private fun isInlineMarker(c: Char) = c.code >= MARKER_BASE && c.code < MARKER_BASE + 2 * INLINE_KINDS
private fun openMarker(kind: Int) = (MARKER_BASE + 2 * kind).toChar()
private fun closeMarker(kind: Int) = (MARKER_BASE + 2 * kind + 1).toChar()

/** Stands in for `<br>`/`</p>` line breaks while whitespace from the HTML source is collapsed. */
private const val LINE_BREAK_MARK = '\u2029'

object HtmlArticleParser {

    private val parsedBlocksCache = object : java.util.LinkedHashMap<Int, List<ArticleBlock>>(24, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Int, List<ArticleBlock>>?): Boolean = size > 20
    }

    private val stripBlockRegex = Regex(
        "(?is)<(script|style|noscript|svg|nav|footer|aside|form)\\b[^>]*>.*?</\\1>"
    )
    private val iframeStripRegex = Regex("(?is)<iframe\\b[^>]*>.*?</iframe>|<iframe\\b[^>]*/?>")
    private val commentRegex = Regex("(?s)<!--.*?-->")
    private val articleTagRegex = Regex("(?is)<article\\b[^>]*>(.*?)</article>")
    private val mainTagRegex = Regex("(?is)<main\\b[^>]*>(.*?)</main>")
    private val bodyTagRegex = Regex("(?is)<body\\b[^>]*>(.*?)</body>")
    private val imgTagRegex = Regex("(?is)<img\\b([^>]*)>")
    private val iframeTagRegex = Regex("(?is)<iframe\\b([^>]*)>(?:.*?</iframe>)?")
    private val srcAttrRegex = Regex("""(?i)\b(?:src|data-src|data-original|data-actualsrc|data-lazy-src)\s*=\s*["']([^"']+)["']""")
    private val altAttrRegex = Regex("""(?i)\balt\s*=\s*["']([^"']*)["']""")
    private val anchorRegex = Regex("""(?is)<a\b([^>]*)>(.*?)</a>""")
    private val hrefAttrRegex = Regex("""(?i)\bhref\s*=\s*["']([^"']+)["']""")
    private val inlineStyleTagRegex = Regex(
        """(?i)<(/?)(strong|b|em|i|cite|dfn|var|code|kbd|samp|tt|del|s|strike|u|ins|mark|sup|sub)(?=[\s/>])[^>]*>"""
    )
    private val inlineTagKinds: Map<String, Int> = buildMap {
        listOf("strong", "b").forEach { put(it, 0) }
        fun style(style: InlineStyle, vararg tags: String) = tags.forEach { put(it, style.ordinal + 1) }
        style(InlineStyle.ITALIC, "em", "i", "cite", "dfn", "var")
        style(InlineStyle.CODE, "code", "kbd", "samp", "tt")
        style(InlineStyle.STRIKE, "del", "s", "strike")
        style(InlineStyle.UNDERLINE, "u", "ins")
        style(InlineStyle.HIGHLIGHT, "mark")
        style(InlineStyle.SUPERSCRIPT, "sup")
        style(InlineStyle.SUBSCRIPT, "sub")
    }

    private val listTagRegex = Regex("""(?i)<(/?)(ol|ul|li)\b([^>]*)>""")
    private val startAttrRegex = Regex("""(?i)\bstart\s*=\s*["']?(-?\d+)""")
    private val valueAttrRegex = Regex("""(?i)\bvalue\s*=\s*["']?(-?\d+)""")
    private val itemNumberAttrRegex = Regex("""data-rf-n="(-?\d+)"""")
    private val itemLevelAttrRegex = Regex("""data-rf-level="(\d+)"""")

    private val tableRegex = Regex("(?is)<table\\b[^>]*>(.*?)</table>")
    private val tableRowRegex = Regex("(?is)<tr\\b[^>]*>(.*?)</tr>")
    private val tableCellRegex = Regex("(?is)<(t[dh])\\b[^>]*>(.*?)</\\1>")
    private val tableHeadRegex = Regex("(?is)<thead\\b[^>]*>.*?</thead>")
    /** Block content inside a table means it is used for page layout, not data. */
    private val layoutInTableRegex = Regex("(?i)<(p|div|h[1-6]|ul|ol|li|blockquote|pre|table)\\b")

    private val anyTagRegex = Regex("<[A-Za-z/!][^>]*>")
    private val brTagRegex = Regex("(?is)<br\\s*/?>")
    private val closingParagraphRegex = Regex("(?is)</p>")
    private val tagStripRegex = Regex("(?is)<[^>]+>")
    private val whitespaceRunRegex = Regex("[ \\t\\r\\n\\u000C]+")
    private val entityRegex = Regex("&(#[xX][0-9a-fA-F]{1,6}|#[0-9]{1,7}|[A-Za-z][A-Za-z0-9]{1,31});")

    private val blockTokenRegex = Regex(
        "(?is)<(h[1-6]|blockquote|pre|li|hr|p|div|figcaption|dt|dd|rftable)\\b[^>]*>(.*?)</\\1>|<(hr)\\b[^>]*/?>|<img\\b[^>]*>|<iframe\\b[^>]*>(?:.*?</iframe>)?"
    )

    fun extractReadableHtml(rawDocumentHtml: String, baseUrl: String): String {
        val noComments = commentRegex.replace(rawDocumentHtml, "")
        val cleaned = stripBlockRegex.replace(noComments, "")

        val candidate = articleTagRegex.findAll(cleaned)
            .map { it.groupValues[1] }
            .maxByOrNull { plainTextLength(it) }
            ?.takeIf { plainTextLength(it) >= 120 }
            ?: mainTagRegex.find(cleaned)?.groupValues?.get(1)
                ?.takeIf { plainTextLength(it) >= 120 }
            ?: bodyTagRegex.find(cleaned)?.groupValues?.get(1)
            ?: cleaned

        return absolutizeImgUrls(candidate.trim(), baseUrl)
    }

    /** The blocks [parseBlocks] already produced for this HTML, or null when it has not been parsed. */
    fun cachedBlocks(html: String, baseUrl: String = ""): List<ArticleBlock>? {
        if (html.isBlank()) return emptyList()
        val cacheKey = 31 * html.hashCode() + baseUrl.hashCode()
        synchronized(parsedBlocksCache) {
            return parsedBlocksCache[cacheKey]
        }
    }

    fun parseBlocks(html: String, baseUrl: String = ""): List<ArticleBlock> {
        if (html.isBlank()) return emptyList()
        val cacheKey = 31 * html.hashCode() + baseUrl.hashCode()
        synchronized(parsedBlocksCache) {
            parsedBlocksCache[cacheKey]?.let { return it }
        }
        val sanitized = absolutizeImgUrls(
            stripBlockRegex.replace(commentRegex.replace(html, ""), ""),
            baseUrl
        )
        // Readwise summaries and tag-free feed text are plain text: their newlines are line breaks.
        val plainText = html.trimStart().startsWith("<!--rw-summary-->") || !anyTagRegex.containsMatchIn(sanitized)
        val prepared = markDataTables(numberListItems(sanitized))

        val blocks = mutableListOf<ArticleBlock>()
        var matchedAny = false

        for (match in blockTokenRegex.findAll(prepared)) {
            val full = match.value
            val tag = match.groupValues[1].lowercase()
            val inner = match.groupValues[2]

            if (full.startsWith("<img", ignoreCase = true)) {
                extractImageFromTag(full, baseUrl)?.let {
                    blocks += it
                    matchedAny = true
                }
                continue
            }

            if (full.startsWith("<iframe", ignoreCase = true)) {
                extractEmbeddedMediaFromIframe(full, baseUrl)?.let {
                    blocks += it
                    matchedAny = true
                }
                continue
            }

            if (tag == "hr" || match.groupValues[3].equals("hr", ignoreCase = true)) {
                if (blocks.lastOrNull() != ArticleBlock.Divider) {
                    blocks += ArticleBlock.Divider
                }
                matchedAny = true
                continue
            }

            imgTagRegex.findAll(inner).forEach { imgMatch ->
                extractImageFromTag(imgMatch.value, baseUrl)?.let { blocks += it }
            }
            iframeTagRegex.findAll(inner).forEach { iframeMatch ->
                extractEmbeddedMediaFromIframe(iframeMatch.value, baseUrl)?.let {
                    blocks += it
                    matchedAny = true
                }
            }

            val innerNoIframe = iframeStripRegex.replace(inner, "")

            when (tag) {
                "h1", "h2", "h3", "h4", "h5", "h6" -> {
                    val level = tag.drop(1).toIntOrNull() ?: 2
                    val text = cleanInlineText(innerNoIframe, keepNewlines = false)
                    if (text.isNotBlank()) {
                        blocks += ArticleBlock.Heading(text, level)
                        matchedAny = true
                    }
                }
                "blockquote" -> {
                    val (text, links, bold, styles) = parseInline(innerNoIframe, baseUrl, plainText)
                    if (text.isNotBlank()) {
                        blocks += ArticleBlock.PullQuote(text, links, bold, styles)
                        matchedAny = true
                    }
                }
                "pre" -> {
                    val code = decodeEntities(
                        innerNoIframe.replace(Regex("(?is)<br\\s*/?>"), "\n")
                            .replace(Regex("(?is)<[^>]+>"), "")
                    ).trim('\n', '\r')
                    if (code.isNotBlank()) {
                        blocks += ArticleBlock.CodeBlock(code)
                        matchedAny = true
                    }
                }
                "li" -> {
                    val (text, links, bold, styles) = parseInline(innerNoIframe, baseUrl, plainText)
                    if (text.isNotBlank()) {
                        val openTag = full.substring(0, full.indexOf('>') + 1)
                        val level = itemLevelAttrRegex.find(openTag)?.groupValues?.get(1)?.toIntOrNull() ?: 0
                        val number = itemNumberAttrRegex.find(openTag)?.groupValues?.get(1)
                        val bullet = when {
                            number != null -> "$number."
                            level == 0 -> "•"
                            level == 1 -> "◦"
                            else -> "▪"
                        }
                        blocks += ArticleBlock.ListItem(text, bullet, links, bold, styles, level)
                        matchedAny = true
                    }
                }
                "figcaption" -> {
                    val (text, links, bold, styles) = parseInline(innerNoIframe, baseUrl, plainText)
                    if (text.isNotBlank()) {
                        val caption = InlineStyleRange(0, text.length, InlineStyle.ITALIC)
                        blocks += ArticleBlock.Paragraph(text, links, bold, styles + caption)
                        matchedAny = true
                    }
                }
                "dt", "dd" -> {
                    val (text, links, bold, styles) = parseInline(innerNoIframe, baseUrl, plainText)
                    if (text.isNotBlank()) {
                        val termBold = if (tag == "dt") bold + InlineBoldRange(0, text.length) else bold
                        blocks += ArticleBlock.Paragraph(text, links, termBold, styles)
                        matchedAny = true
                    }
                }
                "rftable" -> {
                    parseTable(innerNoIframe, baseUrl)?.let {
                        blocks += it
                        matchedAny = true
                    }
                }
                "p" -> {
                    val (text, links, bold, styles) = parseInline(innerNoIframe, baseUrl, plainText)
                    if (text.isNotBlank()) {
                        blocks += ArticleBlock.Paragraph(text, links, bold, styles)
                        matchedAny = true
                    }
                }
                "div" -> {
                    if (!innerNoIframe.contains(Regex("(?i)<(p|div|blockquote|pre|ul|ol|h[1-6])\\b"))) {
                        val (text, links, bold, styles) = parseInline(innerNoIframe, baseUrl, plainText)
                        if (text.isNotBlank()) {
                            blocks += ArticleBlock.Paragraph(text, links, bold, styles)
                            matchedAny = true
                        }
                    }
                }
            }
        }

        if (!matchedAny) {
            sanitized.split(Regex("(?is)<br\\s*/?>\\s*<br\\s*/?>|\\n\\s*\\n"))
                .map { parseInline(it, baseUrl, plainText) }
                .filter { it.text.isNotBlank() }
                .forEach { (txt, links, bold, styles) -> blocks += ArticleBlock.Paragraph(txt, links, bold, styles) }
        }

        val result = deduplicateAdjacent(
            blocks.flatMap { block ->
                if (block is ArticleBlock.Paragraph && block.links.isEmpty() && block.bold.isEmpty() &&
                    block.styles.isEmpty() &&
                    MarkdownBlocks.looksLikeMarkdown(block.text)
                ) {
                    MarkdownBlocks.expand(block.text)
                } else {
                    listOf(block)
                }
            }
        )
        synchronized(parsedBlocksCache) {
            parsedBlocksCache[cacheKey] = result
        }
        return result
    }

    fun extractFirstImageUrl(html: String, baseUrl: String = ""): String? {
        if (html.isBlank()) return null
        return imgTagRegex.findAll(html).firstNotNullOfOrNull { m ->
            extractImageFromTag(m.value, baseUrl)?.url
        }
    }

    fun plainTextSummary(html: String, maxChars: Int = 140): String {
        val cleaned = iframeStripRegex.replace(
            stripBlockRegex.replace(commentRegex.replace(html, ""), " "),
            " "
        )
        val text = cleanInlineText(cleaned).replace(Regex("\\s+"), " ").trim()
        return if (text.length <= maxChars) text else text.take(maxChars).trimEnd() + "…"
    }

    fun estimateReadingMinutes(htmlOrText: String): Int {
        val text = plainTextSummary(htmlOrText, maxChars = 100_000)
        val cjkChars = text.count { it.code in 0x4E00..0x9FFF }
        val latinWords = Regex("[A-Za-z0-9]+").findAll(text).count()
        val minutes = (cjkChars / 420.0) + (latinWords / 220.0)
        return max(1, kotlin.math.ceil(minutes).toInt())
    }

    private fun plainTextLength(html: String): Int =
        cleanInlineText(html).length

    private fun extractImageFromTag(imgTag: String, baseUrl: String): ArticleBlock.Image? {
        val attrs = imgTagRegex.find(imgTag)?.groupValues?.get(1) ?: imgTag
        val rawSrc = srcAttrRegex.find(attrs)?.groupValues?.get(1)?.trim().orEmpty()
        if (rawSrc.isBlank() || rawSrc.startsWith("data:image/gif") || rawSrc.contains("1x1")) {
            return null
        }
        val resolved = resolveUrl(baseUrl, decodeEntities(rawSrc))
        if (!resolved.startsWith("http://") && !resolved.startsWith("https://")) return null
        val alt = decodeEntities(altAttrRegex.find(attrs)?.groupValues?.get(1).orEmpty()).trim()
        return ArticleBlock.Image(url = resolved, alt = alt)
    }

    private fun extractEmbeddedMediaFromIframe(iframeTag: String, baseUrl: String): ArticleBlock.EmbeddedMedia? {
        val attrs = iframeTagRegex.find(iframeTag)?.groupValues?.get(1) ?: iframeTag
        val rawSrc = srcAttrRegex.find(attrs)?.groupValues?.get(1)?.trim().orEmpty()
        if (rawSrc.isBlank()) return null
        val resolved = resolveUrl(baseUrl, decodeEntities(rawSrc))
        if (!resolved.startsWith("http://") && !resolved.startsWith("https://")) return null

        val ytMatch = Regex("""youtube(?:-nocookie)?\.com/embed/([A-Za-z0-9_-]{6,})""").find(resolved)
        if (ytMatch != null) {
            val videoId = ytMatch.groupValues[1]
            return ArticleBlock.EmbeddedMedia(
                providerLabel = "YouTube Video",
                url = "https://www.youtube.com/watch?v=$videoId"
            )
        }
        val host = runCatching { URI(resolved).host.orEmpty().removePrefix("www.") }.getOrDefault("")
        if (host.contains("bilibili") || host.contains("vimeo") || host.contains("youtube") || host.contains("spotify")) {
            return ArticleBlock.EmbeddedMedia(
                providerLabel = host.replaceFirstChar { it.uppercase() },
                url = resolved
            )
        }
        return null
    }

    private fun absolutizeImgUrls(html: String, baseUrl: String): String {
        if (baseUrl.isBlank()) return html
        return imgTagRegex.replace(html) { match ->
            val tag = match.value
            srcAttrRegex.replace(tag) { srcMatch ->
                val raw = srcMatch.groupValues[1]
                val abs = resolveUrl(baseUrl, raw)
                """src="$abs""""
            }
        }
    }

    fun resolveUrl(baseUrl: String, target: String): String {
        if (target.isBlank()) return ""
        if (target.startsWith("http://") || target.startsWith("https://")) return target
        if (target.startsWith("//")) return "https:$target"
        if (baseUrl.isBlank()) return target
        return runCatching {
            URI(baseUrl).resolve(target).toString()
        }.getOrDefault(target)
    }

    private data class ParsedInline(
        val text: String,
        val links: List<InlineLinkRange>,
        val bold: List<InlineBoldRange>,
        val styles: List<InlineStyleRange>
    )

    /**
     * Inline text of a block with its links, bold and other inline style ranges. Style tags become
     * private-use marker characters before the usual text/link pass; the markers are then removed
     * and turned into ranges (link ranges are remapped to the marker-free text).
     */
    private fun parseInline(fragment: String, baseUrl: String, keepNewlines: Boolean): ParsedInline {
        val unmarked = fragment.filterNot(::isInlineMarker)
        // Markdown written straight into an HTML paragraph keeps its line structure.
        val keep = keepNewlines || (unmarked.contains('\n') &&
            MarkdownBlocks.looksLikeMarkdown(cleanInlineText(unmarked, keepNewlines = true)))
        val marked = inlineStyleTagRegex.replace(unmarked) { m ->
            val kind = inlineTagKinds.getValue(m.groupValues[2].lowercase())
            when {
                m.value.endsWith("/>") -> ""
                m.groupValues[1] == "/" -> closeMarker(kind).toString()
                else -> openMarker(kind).toString()
            }
        }
        val (text, links) = parseInlineTextAndLinks(marked, baseUrl, keep)
        if (text.none(::isInlineMarker)) return ParsedInline(text, links, emptyList(), emptyList())

        val out = StringBuilder(text.length)
        val newIndex = IntArray(text.length + 1)
        val depth = IntArray(INLINE_KINDS)
        val openAt = IntArray(INLINE_KINDS)
        val spans = mutableListOf<Triple<Int, Int, Int>>() // kind, start, end
        for (i in text.indices) {
            newIndex[i] = out.length
            val c = text[i]
            when {
                isInlineMarker(c) -> {
                    val kind = (c.code - MARKER_BASE) / 2
                    if ((c.code - MARKER_BASE) % 2 == 0) {
                        if (depth[kind]++ == 0) openAt[kind] = out.length
                    } else if (depth[kind] > 0 && --depth[kind] == 0 && out.length > openAt[kind]) {
                        spans += Triple(kind, openAt[kind], out.length)
                    }
                }
                // Removing a tag can leave two spaces (or a space at a line start) behind.
                c == ' ' && (out.isEmpty() || out.last() == ' ' || out.last() == '\n') -> Unit
                else -> out.append(c)
            }
        }
        newIndex[text.length] = out.length
        for (kind in 0 until INLINE_KINDS) {
            if (depth[kind] > 0 && out.length > openAt[kind]) spans += Triple(kind, openAt[kind], out.length)
        }

        val raw = out.toString()
        val lead = raw.indexOfFirst { !it.isWhitespace() }.let { if (it < 0) raw.length else it }
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return ParsedInline("", emptyList(), emptyList(), emptyList())
        fun shift(index: Int) = (index - lead).coerceIn(0, trimmed.length)
        val shiftedSpans = spans.mapNotNull { (kind, start, end) ->
            val s = shift(start)
            val e = shift(end)
            if (e > s) Triple(kind, s, e) else null
        }
        return ParsedInline(
            text = trimmed,
            links = links.mapNotNull { r ->
                val start = shift(newIndex[r.start.coerceIn(0, text.length)])
                val end = shift(newIndex[r.end.coerceIn(0, text.length)])
                if (end > start) InlineLinkRange(start, end, r.url) else null
            },
            bold = shiftedSpans.filter { it.first == 0 }.map { InlineBoldRange(it.second, it.third) },
            styles = shiftedSpans.filter { it.first > 0 }
                .map { InlineStyleRange(it.second, it.third, InlineStyle.entries[it.first - 1]) }
                .sortedBy { it.start }
        )
    }

    /**
     * Numbers the items of ordered lists and records every item's nesting level as `data-rf-*`
     * attributes. A nested list closes the item that contains it (so both items are kept), and
     * omitted `</li>` tags are added.
     */
    private fun numberListItems(html: String): String {
        if (!html.contains("<li", ignoreCase = true)) return html
        class ListContext(val ordered: Boolean, var counter: Int, var itemOpen: Boolean = false)
        val stack = ArrayDeque<ListContext>()
        val out = StringBuilder(html.length + 64)
        var cursor = 0
        for (m in listTagRegex.findAll(html)) {
            out.append(html, cursor, m.range.first)
            cursor = m.range.last + 1
            val closing = m.groupValues[1] == "/"
            val name = m.groupValues[2].lowercase()
            val attrs = m.groupValues[3]
            val list = stack.lastOrNull()
            when {
                name != "li" && !closing -> {
                    if (list != null && list.itemOpen) {
                        out.append("</li>")
                        list.itemOpen = false
                    }
                    val start = startAttrRegex.find(attrs)?.groupValues?.get(1)?.toIntOrNull() ?: 1
                    stack.addLast(ListContext(ordered = name == "ol", counter = start - 1))
                    out.append(m.value)
                }
                name != "li" -> {
                    if (stack.removeLastOrNull()?.itemOpen == true) out.append("</li>")
                    out.append(m.value)
                }
                !closing -> {
                    if (list == null) {
                        out.append(m.value)
                    } else {
                        if (list.itemOpen) out.append("</li>")
                        list.counter = valueAttrRegex.find(attrs)?.groupValues?.get(1)?.toIntOrNull() ?: (list.counter + 1)
                        out.append("<li data-rf-level=\"").append(stack.size - 1).append('"')
                        if (list.ordered) out.append(" data-rf-n=\"").append(list.counter).append('"')
                        out.append(attrs.removeSuffix("/")).append('>')
                        list.itemOpen = true
                    }
                }
                else -> when {
                    list == null -> out.append(m.value)
                    list.itemOpen -> {
                        out.append(m.value)
                        list.itemOpen = false
                    }
                    // Otherwise it closes an item already ended before its nested list: drop it.
                }
            }
        }
        out.append(html, cursor, html.length)
        return out.toString()
    }

    /**
     * Data tables (cells with inline content only) become `<rftable>` for [parseTable]; one-column
     * tables become plain paragraphs. Tables holding paragraphs, lists or other tables are layout
     * tables and are left for the normal block pass.
     */
    private fun markDataTables(html: String): String {
        if (!html.contains("<table", ignoreCase = true)) return html
        return tableRegex.replace(html) { m ->
            val inner = m.groupValues[1]
            if (layoutInTableRegex.containsMatchIn(inner)) return@replace m.value
            val rows = tableRowRegex.findAll(inner).map { row ->
                tableCellRegex.findAll(row.groupValues[1]).map { it.groupValues[2] }.toList()
            }.toList()
            when {
                rows.isEmpty() -> m.value
                rows.maxOf { it.size } >= 2 -> "<rftable>$inner</rftable>"
                else -> rows.flatten().filter { it.isNotBlank() }.joinToString("") { "<p>$it</p>" }
            }
        }
    }

    private fun parseTable(inner: String, baseUrl: String): ArticleBlock.Table? {
        val head = tableHeadRegex.find(inner)?.range
        val rows = mutableListOf<List<String>>()
        var headerRows = 0
        var stillHeader = true
        for (row in tableRowRegex.findAll(inner)) {
            val cells = tableCellRegex.findAll(row.groupValues[1]).toList()
            val texts = cells.map { cell ->
                parseInline(cell.groupValues[2], baseUrl, keepNewlines = false).text.replace('\n', ' ')
            }
            if (texts.all { it.isBlank() }) continue
            val isHeader = (head != null && row.range.first in head) ||
                cells.all { it.groupValues[1].equals("th", ignoreCase = true) }
            if (stillHeader && isHeader) headerRows++ else stillHeader = false
            rows += texts
        }
        return if (rows.isEmpty()) null else ArticleBlock.Table(rows, headerRows)
    }

    private fun parseInlineTextAndLinks(
        fragment: String,
        baseUrl: String,
        keepNewlines: Boolean
    ): Pair<String, List<InlineLinkRange>> {
        if (!fragment.contains("<a", ignoreCase = true)) {
            return cleanInlineText(fragment, keepNewlines) to emptyList()
        }
        val sb = StringBuilder()
        val rawLinks = mutableListOf<InlineLinkRange>()
        var cursor = 0
        for (m in anchorRegex.findAll(fragment)) {
            if (m.range.first > cursor) {
                appendCleanedSegment(sb, fragment.substring(cursor, m.range.first), keepNewlines)
            }
            val attrs = m.groupValues[1]
            val innerHtml = m.groupValues[2]
            val hrefRaw = hrefAttrRegex.find(attrs)?.groupValues?.get(1)?.trim().orEmpty()
            val resolvedUrl = resolveUrl(baseUrl, decodeEntities(hrefRaw))
            val startIdx = sb.length
            appendCleanedSegment(sb, innerHtml, keepNewlines)
            val endIdx = sb.length
            if (endIdx > startIdx && (resolvedUrl.startsWith("http://") || resolvedUrl.startsWith("https://"))) {
                rawLinks += InlineLinkRange(startIdx, endIdx, resolvedUrl)
            }
            cursor = m.range.last + 1
        }
        if (cursor < fragment.length) {
            appendCleanedSegment(sb, fragment.substring(cursor), keepNewlines)
        }

        val rawStr = sb.toString()
        val leadTrim = rawStr.indexOfFirst { !it.isWhitespace() }.let { if (it < 0) rawStr.length else it }
        val trimmed = rawStr.trim()
        if (trimmed.isEmpty()) return "" to emptyList()
        val shifted = rawLinks.mapNotNull { r ->
            val ns = (r.start - leadTrim).coerceIn(0, trimmed.length)
            val ne = (r.end - leadTrim).coerceIn(ns, trimmed.length)
            if (ne > ns) InlineLinkRange(ns, ne, r.url) else null
        }
        return trimmed to shifted
    }

    private fun appendCleanedSegment(sb: StringBuilder, htmlPart: String, keepNewlines: Boolean) {
        val decoded = htmlTextWithBreaks(htmlPart, keepNewlines).replace(spaceAroundBreakRegex, "\n")
        if (decoded.isEmpty()) return
        if (sb.isNotEmpty() && (sb.last() == ' ' || sb.last() == '\n') && decoded.first() == ' ') {
            sb.append(decoded, 1, decoded.length)
        } else {
            sb.append(decoded)
        }
    }

    private val spaceAroundBreakRegex = Regex(" *\n *")

    private fun cleanInlineText(fragment: String, keepNewlines: Boolean = false): String {
        return htmlTextWithBreaks(fragment, keepNewlines)
            .lines()
            .joinToString("\n") { it.trim() }
            .replace(Regex("\\n{3,}"), "\n\n")
            .trim()
    }

    /**
     * Tags dropped, entities decoded, `<br>` and `</p>` turned into line breaks. Other whitespace,
     * including newlines that only wrap the HTML source, becomes one space, or nothing between two
     * CJK characters (as browsers do). With [keepNewlines] source newlines stay line breaks, for
     * plain-text documents and Markdown written into a paragraph.
     */
    private fun htmlTextWithBreaks(fragment: String, keepNewlines: Boolean): String {
        var text = brTagRegex.replace(fragment, LINE_BREAK_MARK.toString())
        text = closingParagraphRegex.replace(text, LINE_BREAK_MARK.toString())
        text = decodeEntities(tagStripRegex.replace(text, ""))
        if (keepNewlines) text = text.replace("\r\n", "\n").replace('\n', LINE_BREAK_MARK)
        val source = text
        return whitespaceRunRegex.replace(source) { m ->
            val joinsCjk = m.value.contains('\n') &&
                isCjk(source.neighbour(m.range.first - 1, -1)) &&
                isCjk(source.neighbour(m.range.last + 1, 1))
            if (joinsCjk) "" else " "
        }.replace(LINE_BREAK_MARK, '\n')
    }

    /** The nearest character from [index] in direction [step] that is not an inline-style marker. */
    private fun String.neighbour(index: Int, step: Int): Char? {
        var i = index
        while (i in indices) {
            if (!isInlineMarker(this[i])) return this[i]
            i += step
        }
        return null
    }

    private fun isCjk(c: Char?): Boolean {
        if (c == null) return false
        val code = c.code
        if (code in 0x3000..0x303F || code in 0xFF00..0xFFEF) return true
        return when (Character.UnicodeScript.of(code)) {
            Character.UnicodeScript.HAN,
            Character.UnicodeScript.HIRAGANA,
            Character.UnicodeScript.KATAKANA,
            Character.UnicodeScript.HANGUL,
            Character.UnicodeScript.BOPOMOFO -> true
            else -> false
        }
    }

    /** Decodes numeric and named HTML entities in one pass (so `&amp;lt;` stays `&lt;`). */
    fun decodeEntities(input: String): String {
        if (!input.contains('&')) return input
        return entityRegex.replace(input) { m ->
            val body = m.groupValues[1]
            val decoded = when {
                body.startsWith("#x") || body.startsWith("#X") -> codePointText(body.substring(2).toIntOrNull(16))
                body.startsWith("#") -> codePointText(body.substring(1).toIntOrNull())
                else -> namedEntities[body]
            }
            decoded ?: m.value
        }
    }

    private fun codePointText(code: Int?): String? = when {
        code == null || code <= 0 || code > 0x10FFFF || code in 0xD800..0xDFFF -> null
        code == 0xA0 -> " "
        else -> String(Character.toChars(code))
    }

    /** Named entities that show up in feeds; `&nbsp;` becomes a normal space so it collapses like one. */
    private val namedEntities: Map<String, String> = buildMap {
        put("nbsp", " ")
        put("amp", "&"); put("lt", "<"); put("gt", ">"); put("quot", "\""); put("apos", "'")
        val table = """
            ensp 2002 emsp 2003 thinsp 2009 zwnj 200C zwj 200D lrm 200E rlm 200F shy AD
            ndash 2013 mdash 2014 lsquo 2018 rsquo 2019 sbquo 201A ldquo 201C rdquo 201D bdquo 201E
            dagger 2020 Dagger 2021 bull 2022 hellip 2026 permil 2030 prime 2032 Prime 2033
            lsaquo 2039 rsaquo 203A oline 203E frasl 2044 euro 20AC trade 2122 larr 2190 uarr 2191
            rarr 2192 darr 2193 harr 2194 lArr 21D0 uArr 21D1 rArr 21D2 dArr 21D3 hArr 21D4
            minus 2212 radic 221A infin 221E ne 2260 le 2264 ge 2265 asymp 2248 sum 2211 prod 220F
            part 2202 nabla 2207 isin 2208 forall 2200 exist 2203 empty 2205 and 2227 or 2228
            cap 2229 cup 222A int 222B there4 2234 sim 223C equiv 2261 sub 2282 sup 2283 sdot 22C5
            loz 25CA spades 2660 clubs 2663 hearts 2665 diams 2666
            iexcl A1 cent A2 pound A3 curren A4 yen A5 brvbar A6 sect A7 uml A8 copy A9 ordf AA
            laquo AB not AC reg AE macr AF deg B0 plusmn B1 sup2 B2 sup3 B3 acute B4 micro B5
            para B6 middot B7 cedil B8 sup1 B9 ordm BA raquo BB frac14 BC frac12 BD frac34 BE
            iquest BF times D7 divide F7
            Agrave C0 Aacute C1 Acirc C2 Atilde C3 Auml C4 Aring C5 AElig C6 Ccedil C7 Egrave C8
            Eacute C9 Ecirc CA Euml CB Igrave CC Iacute CD Icirc CE Iuml CF ETH D0 Ntilde D1
            Ograve D2 Oacute D3 Ocirc D4 Otilde D5 Ouml D6 Oslash D8 Ugrave D9 Uacute DA Ucirc DB
            Uuml DC Yacute DD THORN DE szlig DF agrave E0 aacute E1 acirc E2 atilde E3 auml E4
            aring E5 aelig E6 ccedil E7 egrave E8 eacute E9 ecirc EA euml EB igrave EC iacute ED
            icirc EE iuml EF eth F0 ntilde F1 ograve F2 oacute F3 ocirc F4 otilde F5 ouml F6
            oslash F8 ugrave F9 uacute FA ucirc FB uuml FC yacute FD thorn FE yuml FF
            OElig 152 oelig 153 Scaron 160 scaron 161 Yuml 178 fnof 192 circ 2C6 tilde 2DC
            Alpha 391 Beta 392 Gamma 393 Delta 394 Epsilon 395 Theta 398 Lambda 39B Pi 3A0
            Sigma 3A3 Phi 3A6 Psi 3A8 Omega 3A9 alpha 3B1 beta 3B2 gamma 3B3 delta 3B4
            epsilon 3B5 zeta 3B6 eta 3B7 theta 3B8 iota 3B9 kappa 3BA lambda 3BB mu 3BC nu 3BD
            xi 3BE omicron 3BF pi 3C0 rho 3C1 sigma 3C3 tau 3C4 upsilon 3C5 phi 3C6 chi 3C7
            psi 3C8 omega 3C9
        """.trim().split(Regex("\\s+"))
        for (i in table.indices step 2) put(table[i], String(Character.toChars(table[i + 1].toInt(16))))
    }

    private fun deduplicateAdjacent(blocks: List<ArticleBlock>): List<ArticleBlock> {
        val out = mutableListOf<ArticleBlock>()
        for (b in blocks) {
            if (out.lastOrNull() != b) out += b
        }
        return out
    }
}
