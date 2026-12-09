package app.huashan.reedflow.engine

/**
 * Some sources deliver Markdown as plain text inside one paragraph: Readwise summaries (shown until
 * the full document is downloaded) and AI digests in RSS feeds. Without this the reader showed
 * `### 概述` and `**作者背景**` literally.
 *
 * [expand] turns such a paragraph into headings, list items, quotes, dividers and paragraphs with
 * bold and link ranges. It only runs on paragraphs that clearly look like Markdown (see
 * [looksLikeMarkdown]), so ordinary HTML articles are left alone.
 */
object MarkdownBlocks {

    private val headingLine = Regex("^(#{1,6})\\s+(.+?)(?:\\s+#+)?$")
    private val ruleLine = Regex("^([-*_])(?:\\s*\\1){2,}$")
    private val bulletLine = Regex("^[-*+•]\\s+(.+)$")
    private val orderedLine = Regex("^(\\d{1,3})[.)]\\s+(.+)$")
    private val quoteLine = Regex("^>\\s?(.*)$")
    private val boldSpan = Regex("\\*\\*(?=\\S)(.+?)(?<=\\S)\\*\\*")
    private val linkSpan = Regex("\\[([^\\]\\n]+)]\\((https?://[^)\\s]+)\\)")

    /**
     * Bold, `[text](url)` links, `code`, ~~strike~~, *italic* and _italic_ spans, in one pass. Single
     * `*`/`_` need a non-word character on both sides, so `2*3*4` and snake_case stay as they are.
     */
    private val inlineToken = Regex(
        "\\*\\*(?=\\S)(.+?)(?<=\\S)\\*\\*|\\[([^\\]\\n]+)]\\((https?://[^)\\s]+)\\)|`([^`\\n]+)`" +
            "|~~(?=\\S)(.+?)(?<=\\S)~~" +
            "|(?<![*\\w])\\*(?=[^\\s*])([^*\\n]+?)(?<=[^\\s*])\\*(?![*\\w])" +
            "|(?<![\\w_])_(?=[^\\s_])([^_\\n]+?)(?<=[^\\s_])_(?![\\w_])"
    )

    data class InlineText(
        val text: String,
        val links: List<InlineLinkRange>,
        val bold: List<InlineBoldRange>,
        val styles: List<InlineStyleRange> = emptyList()
    )

    fun looksLikeMarkdown(text: String): Boolean {
        val lines = text.lines().map { it.trim() }
        if (lines.any { headingLine.matches(it) }) return true
        if (boldSpan.containsMatchIn(text) || linkSpan.containsMatchIn(text)) return true
        // Markdown split one line per HTML paragraph: "- item", "1. item", "> quote", "---".
        val nonBlank = lines.filter { it.isNotEmpty() }
        if (nonBlank.isNotEmpty() && nonBlank.all {
                bulletLine.matches(it) || orderedLine.matches(it) || quoteLine.matches(it) || ruleLine.matches(it)
            }
        ) {
            return true
        }
        return lines.count { bulletLine.matches(it) || orderedLine.matches(it) } >= 2
    }

    fun expand(text: String): List<ArticleBlock> {
        val out = mutableListOf<ArticleBlock>()
        val paragraph = StringBuilder()
        val quote = StringBuilder()

        fun flushParagraph() {
            if (paragraph.isNotBlank()) {
                val r = inline(paragraph.toString().trim())
                out += ArticleBlock.Paragraph(r.text, r.links, r.bold, r.styles)
            }
            paragraph.clear()
        }

        fun flushQuote() {
            if (quote.isNotBlank()) {
                val r = inline(quote.toString().trim())
                out += ArticleBlock.PullQuote(r.text, r.links, r.bold, r.styles)
            }
            quote.clear()
        }

        for (raw in text.lines()) {
            val line = raw.trim()
            val heading = headingLine.matchEntire(line)
            val bullet = bulletLine.matchEntire(line)
            val ordered = orderedLine.matchEntire(line)
            val quoted = quoteLine.matchEntire(line)
            if (quoted == null) flushQuote()
            when {
                line.isEmpty() -> flushParagraph()
                heading != null -> {
                    flushParagraph()
                    val r = inline(heading.groupValues[2])
                    if (r.text.isNotBlank()) out += ArticleBlock.Heading(r.text, heading.groupValues[1].length)
                }
                ruleLine.matches(line) -> {
                    flushParagraph()
                    if (out.lastOrNull() != ArticleBlock.Divider) out += ArticleBlock.Divider
                }
                bullet != null -> {
                    flushParagraph()
                    val r = inline(bullet.groupValues[1])
                    out += ArticleBlock.ListItem(r.text, "•", r.links, r.bold, r.styles)
                }
                ordered != null -> {
                    flushParagraph()
                    val r = inline(ordered.groupValues[2])
                    out += ArticleBlock.ListItem(r.text, "${ordered.groupValues[1]}.", r.links, r.bold, r.styles)
                }
                quoted != null -> {
                    flushParagraph()
                    if (quote.isNotEmpty()) quote.append('\n')
                    quote.append(quoted.groupValues[1])
                }
                else -> {
                    if (paragraph.isNotEmpty()) paragraph.append('\n')
                    paragraph.append(line)
                }
            }
        }
        flushQuote()
        flushParagraph()
        return out
    }

    fun inline(raw: String): InlineText {
        val sb = StringBuilder()
        val links = mutableListOf<InlineLinkRange>()
        val bold = mutableListOf<InlineBoldRange>()
        val styles = mutableListOf<InlineStyleRange>()
        var cursor = 0

        /** Appends nested inline text (links/styles inside bold, italic or strike) at the current end. */
        fun appendNested(content: String): Int {
            val start = sb.length
            val inner = inline(content)
            inner.links.forEach { links += InlineLinkRange(start + it.start, start + it.end, it.url) }
            inner.bold.forEach { bold += InlineBoldRange(start + it.start, start + it.end) }
            inner.styles.forEach { styles += InlineStyleRange(start + it.start, start + it.end, it.style) }
            sb.append(inner.text)
            return start
        }

        for (m in inlineToken.findAll(raw)) {
            sb.append(raw, cursor, m.range.first)
            val start = sb.length
            when {
                m.groups[1] != null -> bold += InlineBoldRange(appendNested(m.groupValues[1]), sb.length)
                m.groups[2] != null -> {
                    sb.append(m.groupValues[2])
                    links += InlineLinkRange(start, sb.length, m.groupValues[3])
                }
                m.groups[4] != null -> {
                    sb.append(m.groupValues[4])
                    styles += InlineStyleRange(start, sb.length, InlineStyle.CODE)
                }
                m.groups[5] != null ->
                    styles += InlineStyleRange(appendNested(m.groupValues[5]), sb.length, InlineStyle.STRIKE)
                else -> {
                    val content = m.groups[6]?.value ?: m.groupValues[7]
                    styles += InlineStyleRange(appendNested(content), sb.length, InlineStyle.ITALIC)
                }
            }
            cursor = m.range.last + 1
        }
        sb.append(raw, cursor, raw.length)
        return InlineText(sb.toString(), links, bold, styles.sortedBy { it.start })
    }

    /** One-line list preview without Markdown markers. */
    fun plainPreview(text: String): String {
        if (!text.contains('#') && !text.contains('*') && !text.contains('[') && !text.contains('`') &&
            !text.contains("- ")
        ) {
            return text
        }
        return text.lines()
            .map { raw ->
                val line = raw.trim()
                val body = headingLine.matchEntire(line)?.groupValues?.get(2)
                    ?: bulletLine.matchEntire(line)?.groupValues?.get(1)
                    ?: quoteLine.matchEntire(line)?.groupValues?.get(1)
                    ?: if (ruleLine.matches(line)) "" else line
                inline(body).text
            }
            .filter { it.isNotBlank() }
            .joinToString(" ")
    }
}
