package app.huashan.reedflow.engine

import java.net.URI
import kotlin.math.max

data class InlineLinkRange(
    val start: Int,
    val end: Int,
    val url: String
)

/** Bold span `[start, end)` inside a block's text (from Markdown `**bold**`). */
data class InlineBoldRange(
    val start: Int,
    val end: Int
)

sealed interface ArticleBlock {
    data class Heading(val text: String, val level: Int) : ArticleBlock
    data class Paragraph(
        val text: String,
        val links: List<InlineLinkRange> = emptyList(),
        val bold: List<InlineBoldRange> = emptyList()
    ) : ArticleBlock
    data class PullQuote(
        val text: String,
        val links: List<InlineLinkRange> = emptyList(),
        val bold: List<InlineBoldRange> = emptyList()
    ) : ArticleBlock
    data class CodeBlock(val code: String) : ArticleBlock
    data class ListItem(
        val text: String,
        val bullet: String = "•",
        val links: List<InlineLinkRange> = emptyList(),
        val bold: List<InlineBoldRange> = emptyList()
    ) : ArticleBlock
    data class Image(val url: String, val alt: String) : ArticleBlock
    data class EmbeddedMedia(val providerLabel: String, val url: String) : ArticleBlock
    data object Divider : ArticleBlock
}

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

    private val blockTokenRegex = Regex(
        "(?is)<(h[1-6]|blockquote|pre|li|hr|p|div)\\b[^>]*>(.*?)</\\1>|<(hr)\\b[^>]*/?>|<img\\b[^>]*>|<iframe\\b[^>]*>(?:.*?</iframe>)?"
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

        val blocks = mutableListOf<ArticleBlock>()
        var matchedAny = false

        for (match in blockTokenRegex.findAll(sanitized)) {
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
                    val text = cleanInlineText(innerNoIframe)
                    if (text.isNotBlank()) {
                        blocks += ArticleBlock.Heading(text, level)
                        matchedAny = true
                    }
                }
                "blockquote" -> {
                    val (text, links) = parseInlineTextAndLinks(innerNoIframe, baseUrl)
                    if (text.isNotBlank()) {
                        blocks += ArticleBlock.PullQuote(text, links)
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
                    val (text, links) = parseInlineTextAndLinks(innerNoIframe, baseUrl)
                    if (text.isNotBlank()) {
                        blocks += ArticleBlock.ListItem(text = text, links = links)
                        matchedAny = true
                    }
                }
                "p" -> {
                    val (text, links) = parseInlineTextAndLinks(innerNoIframe, baseUrl)
                    if (text.isNotBlank()) {
                        blocks += ArticleBlock.Paragraph(text, links)
                        matchedAny = true
                    }
                }
                "div" -> {
                    if (!innerNoIframe.contains(Regex("(?i)<(p|div|blockquote|pre|ul|ol|h[1-6])\\b"))) {
                        val (text, links) = parseInlineTextAndLinks(innerNoIframe, baseUrl)
                        if (text.isNotBlank()) {
                            blocks += ArticleBlock.Paragraph(text, links)
                            matchedAny = true
                        }
                    }
                }
            }
        }

        if (!matchedAny) {
            sanitized.split(Regex("(?is)<br\\s*/?>\\s*<br\\s*/?>|\\n\\s*\\n"))
                .map { parseInlineTextAndLinks(it, baseUrl) }
                .filter { it.first.isNotBlank() }
                .forEach { (txt, links) -> blocks += ArticleBlock.Paragraph(txt, links) }
        }

        val result = deduplicateAdjacent(
            blocks.flatMap { block ->
                if (block is ArticleBlock.Paragraph && block.links.isEmpty() &&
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

    private fun parseInlineTextAndLinks(
        fragment: String,
        baseUrl: String
    ): Pair<String, List<InlineLinkRange>> {
        if (!fragment.contains("<a", ignoreCase = true)) {
            return cleanInlineText(fragment) to emptyList()
        }
        val sb = StringBuilder()
        val rawLinks = mutableListOf<InlineLinkRange>()
        var cursor = 0
        for (m in anchorRegex.findAll(fragment)) {
            if (m.range.first > cursor) {
                appendCleanedSegment(sb, fragment.substring(cursor, m.range.first))
            }
            val attrs = m.groupValues[1]
            val innerHtml = m.groupValues[2]
            val hrefRaw = hrefAttrRegex.find(attrs)?.groupValues?.get(1)?.trim().orEmpty()
            val resolvedUrl = resolveUrl(baseUrl, decodeEntities(hrefRaw))
            val startIdx = sb.length
            appendCleanedSegment(sb, innerHtml)
            val endIdx = sb.length
            if (endIdx > startIdx && (resolvedUrl.startsWith("http://") || resolvedUrl.startsWith("https://"))) {
                rawLinks += InlineLinkRange(startIdx, endIdx, resolvedUrl)
            }
            cursor = m.range.last + 1
        }
        if (cursor < fragment.length) {
            appendCleanedSegment(sb, fragment.substring(cursor))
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

    private fun appendCleanedSegment(sb: StringBuilder, htmlPart: String) {
        val withBreaks = htmlPart
            .replace(Regex("(?is)<br\\s*/?>"), "\n")
            .replace(Regex("(?is)</p>"), "\n")
            .replace(Regex("(?is)<[^>]+>"), "")
        val decoded = decodeEntities(withBreaks)
            .replace(Regex("[ \\t\\r\\n]+"), " ")
        if (decoded.isEmpty()) return
        if (sb.isNotEmpty() && sb.last() == ' ' && decoded.first() == ' ') {
            sb.append(decoded.drop(1))
        } else {
            sb.append(decoded)
        }
    }

    private fun cleanInlineText(fragment: String): String {
        val withLineBreaks = fragment
            .replace(Regex("(?is)<br\\s*/?>"), "\n")
            .replace(Regex("(?is)</p>"), "\n")
        val stripped = withLineBreaks.replace(Regex("(?is)<[^>]+>"), "")
        return decodeEntities(stripped)
            .lines()
            .joinToString("\n") { it.replace(Regex("[ \\t]+"), " ").trim() }
            .replace(Regex("\\n{3,}"), "\n\n")
            .trim()
    }

    fun decodeEntities(input: String): String {
        if (!input.contains('&')) return input
        var out = input
            .replace("&nbsp;", " ")
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&apos;", "'")
            .replace("&#39;", "'")
            .replace("&mdash;", "—")
            .replace("&ndash;", "–")
            .replace("&hellip;", "…")
            .replace("&ldquo;", "“")
            .replace("&rdquo;", "”")
            .replace("&lsquo;", "‘")
            .replace("&rsquo;", "’")
            .replace("&middot;", "·")

        out = Regex("&#x([0-9a-fA-F]+);").replace(out) { m ->
            m.groupValues[1].toIntOrNull(16)?.let { code -> String(Character.toChars(code)) } ?: m.value
        }
        out = Regex("&#([0-9]+);").replace(out) { m ->
            m.groupValues[1].toIntOrNull(10)?.let { code -> String(Character.toChars(code)) } ?: m.value
        }
        return out
    }

    private fun deduplicateAdjacent(blocks: List<ArticleBlock>): List<ArticleBlock> {
        val out = mutableListOf<ArticleBlock>()
        for (b in blocks) {
            if (out.lastOrNull() != b) out += b
        }
        return out
    }
}
