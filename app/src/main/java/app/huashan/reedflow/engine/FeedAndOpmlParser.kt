package app.huashan.reedflow.engine

import app.huashan.reedflow.model.DiscoveredFeedCandidate
import app.huashan.reedflow.model.FeedSubscription
import org.json.JSONObject
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.StringReader
import java.time.Instant
import java.time.OffsetDateTime
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

data class ParsedFeedDocument(
    val title: String,
    val siteUrl: String,
    val iconUrl: String,
    val formatLabel: String,
    val entries: List<ParsedFeedEntry>
)

data class ParsedFeedEntry(
    val remoteId: String,
    val title: String,
    val author: String,
    val url: String,
    val summary: String,
    val contentHtml: String,
    val thumbnailUrl: String?,
    val publishedEpochMs: Long,
    val changedAt: String
)

data class OpmlOutlineFeed(
    val folderTitle: String,
    val title: String,
    val xmlUrl: String,
    val htmlUrl: String
)

object FeedAndOpmlParser {

    private val linkTagRegex = Regex("(?is)<link\\b([^>]*)/?>")
    private val attrRegex = Regex("""(?i)([a-zA-Z_:][-a-zA-Z0-9_:.]*)\s*=\s*["']([^"']*)["']""")
    private val titleTagRegex = Regex("(?is)<title\\b[^>]*>(.*?)</title>")

    fun parseFeed(rawContent: String, feedUrl: String): ParsedFeedDocument {
        val trimmed = rawContent.trimStart('\uFEFF', ' ', '\t', '\r', '\n')
        if (trimmed.startsWith("{")) {
            return parseJsonFeed(trimmed, feedUrl)
        }
        return parseXmlFeed(trimmed, feedUrl)
    }

    fun discoverFeedsFromHtml(html: String, pageUrl: String): List<DiscoveredFeedCandidate> {
        val pageTitle = HtmlArticleParser.decodeEntities(
            titleTagRegex.find(html)?.groupValues?.get(1)?.trim().orEmpty()
        ).ifBlank { pageUrl }

        val discovered = mutableListOf<DiscoveredFeedCandidate>()
        for (match in linkTagRegex.findAll(html)) {
            val attrs = attrRegex.findAll(match.groupValues[1])
                .associate { it.groupValues[1].lowercase() to it.groupValues[2].trim() }
            val rel = attrs["rel"]?.lowercase().orEmpty()
            val type = attrs["type"]?.lowercase().orEmpty()
            val href = attrs["href"].orEmpty()
            if (!rel.contains("alternate") || href.isBlank()) continue

            val format = when {
                type.contains("rss") -> "RSS 2.0"
                type.contains("atom") -> "Atom"
                type.contains("feed+json") || type.contains("json") -> "JSON Feed"
                else -> null
            } ?: continue

            val resolvedUrl = HtmlArticleParser.resolveUrl(pageUrl, HtmlArticleParser.decodeEntities(href))
            val title = HtmlArticleParser.decodeEntities(attrs["title"].orEmpty()).ifBlank { pageTitle }
            discovered += DiscoveredFeedCandidate(
                title = title,
                feedUrl = resolvedUrl,
                siteUrl = pageUrl,
                formatLabel = format
            )
        }
        return discovered.distinctBy { it.feedUrl }
    }

    private fun parseJsonFeed(jsonText: String, feedUrl: String): ParsedFeedDocument {
        val root = JSONObject(jsonText)
        val feedTitle = root.optString("title").ifBlank { feedUrl }
        val homePage = root.optString("home_page_url").ifBlank { feedUrl }
        val icon = root.optString("favicon").ifBlank { root.optString("icon") }
        val itemsArray = root.optJSONArray("items")
        val entries = mutableListOf<ParsedFeedEntry>()

        if (itemsArray != null) {
            for (i in 0 until itemsArray.length()) {
                val obj = itemsArray.optJSONObject(i) ?: continue
                val url = obj.optString("url").ifBlank { obj.optString("external_url") }
                val id = obj.optString("id").ifBlank { url.ifBlank { "$feedUrl#$i" } }
                val html = obj.optString("content_html")
                    .ifBlank { obj.optString("content_text").replace("\n", "<br/>") }
                val summary = obj.optString("summary")
                    .ifBlank { HtmlArticleParser.plainTextSummary(html) }
                val title = obj.optString("title").ifBlank { summary.take(60).ifBlank { "Untitled" } }
                val author = obj.optJSONObject("author")?.optString("name")
                    ?: obj.optJSONArray("authors")?.optJSONObject(0)?.optString("name")
                    ?: ""
                val publishedStr = obj.optString("date_published")
                val modifiedStr = obj.optString("date_modified").ifBlank { publishedStr }
                val publishedMs = parseTimestampMs(publishedStr)
                val thumb = obj.optString("image").takeIf { it.isNotBlank() }
                    ?: obj.optString("banner_image").takeIf { it.isNotBlank() }
                    ?: HtmlArticleParser.extractFirstImageUrl(html, url.ifBlank { homePage })

                entries += ParsedFeedEntry(
                    remoteId = id,
                    title = HtmlArticleParser.decodeEntities(title),
                    author = author,
                    url = url,
                    summary = HtmlArticleParser.plainTextSummary(summary),
                    contentHtml = html.ifBlank { "<p>$summary</p>" },
                    thumbnailUrl = thumb,
                    publishedEpochMs = publishedMs,
                    changedAt = modifiedStr
                )
            }
        }

        return ParsedFeedDocument(
            title = feedTitle,
            siteUrl = homePage,
            iconUrl = icon,
            formatLabel = "JSON Feed",
            entries = entries
        )
    }

    private fun parseXmlFeed(xmlText: String, feedUrl: String): ParsedFeedDocument {
        val factory = XmlPullParserFactory.newInstance().apply { isNamespaceAware = false }
        val parser = factory.newPullParser()
        parser.setInput(StringReader(xmlText))

        var formatLabel = "RSS 2.0"
        var feedTitle = ""
        var siteUrl = ""
        var iconUrl = ""

        var inItem = false
        var itemTagName = ""
        var itemId = ""
        var itemTitle = ""
        var itemAuthor = ""
        var itemLink = ""
        var itemDescription = ""
        var itemContentEncoded = ""
        var itemPubDate = ""
        var itemUpdated = ""
        var itemMediaThumb = ""

        val entries = mutableListOf<ParsedFeedEntry>()

        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> {
                    val rawName = parser.name ?: ""
                    val name = rawName.lowercase()
                    if (name == "feed") {
                        formatLabel = "Atom"
                    } else if (name == "item" || name == "entry") {
                        inItem = true
                        itemTagName = name
                        itemId = ""
                        itemTitle = ""
                        itemAuthor = ""
                        itemLink = ""
                        itemDescription = ""
                        itemContentEncoded = ""
                        itemPubDate = ""
                        itemUpdated = ""
                        itemMediaThumb = ""
                    } else if (inItem) {
                        when (name) {
                            "guid", "id" -> itemId = parser.nextText().trim()
                            "title" -> itemTitle = parser.nextText().trim()
                            "author", "dc:creator", "creator" -> {
                                // Atom <author><name>...</name></author> vs RSS <author>text</author>
                                val text = readTextOrChildTag(parser, rawName, "name")
                                if (text.isNotBlank()) itemAuthor = text
                            }
                            "link" -> {
                                val href = parser.getAttributeValue(null, "href")
                                val rel = parser.getAttributeValue(null, "rel")?.lowercase()
                                if (!href.isNullOrBlank()) {
                                    if (itemLink.isBlank() || rel == null || rel == "alternate") {
                                        itemLink = HtmlArticleParser.resolveUrl(feedUrl, href.trim())
                                    }
                                } else {
                                    val linkText = parser.nextText().trim()
                                    if (linkText.isNotBlank()) itemLink = linkText
                                }
                            }
                            "description", "summary" -> itemDescription = parser.nextText().trim()
                            "content:encoded", "content" -> itemContentEncoded = parser.nextText().trim()
                            "pubdate", "published", "dc:date" -> itemPubDate = parser.nextText().trim()
                            "updated", "atom:updated" -> itemUpdated = parser.nextText().trim()
                            "media:thumbnail", "media:content", "enclosure" -> {
                                val urlAttr = parser.getAttributeValue(null, "url").orEmpty()
                                val typeAttr = parser.getAttributeValue(null, "type").orEmpty()
                                if (itemMediaThumb.isBlank() && urlAttr.isNotBlank() &&
                                    (name != "enclosure" || typeAttr.startsWith("image/"))
                                ) {
                                    itemMediaThumb = HtmlArticleParser.resolveUrl(feedUrl, urlAttr)
                                }
                            }
                        }
                    } else {
                        when (name) {
                            "title" -> if (feedTitle.isBlank()) feedTitle = parser.nextText().trim()
                            "link" -> {
                                val href = parser.getAttributeValue(null, "href")
                                val rel = parser.getAttributeValue(null, "rel")?.lowercase()
                                if (!href.isNullOrBlank()) {
                                    if (siteUrl.isBlank() && (rel == null || rel == "alternate")) {
                                        siteUrl = HtmlArticleParser.resolveUrl(feedUrl, href.trim())
                                    }
                                } else {
                                    val txt = parser.nextText().trim()
                                    if (siteUrl.isBlank() && txt.isNotBlank()) siteUrl = txt
                                }
                            }
                            "icon", "logo" -> if (iconUrl.isBlank()) {
                                iconUrl = HtmlArticleParser.resolveUrl(feedUrl, parser.nextText().trim())
                            }
                        }
                    }
                }
                XmlPullParser.END_TAG -> {
                    val name = (parser.name ?: "").lowercase()
                    if (inItem && name == itemTagName) {
                        inItem = false
                        val fullHtml = itemContentEncoded.ifBlank { itemDescription }
                        val summary = HtmlArticleParser.plainTextSummary(
                            itemDescription.ifBlank { fullHtml }
                        )
                        val resolvedLink = itemLink.ifBlank { siteUrl.ifBlank { feedUrl } }
                        val finalId = itemId.ifBlank { resolvedLink.ifBlank { "$feedUrl#${entries.size}" } }
                        val thumb = itemMediaThumb.takeIf { it.isNotBlank() }
                            ?: HtmlArticleParser.extractFirstImageUrl(fullHtml, resolvedLink)
                        val pubMs = parseTimestampMs(itemPubDate.ifBlank { itemUpdated })

                        entries += ParsedFeedEntry(
                            remoteId = finalId,
                            title = HtmlArticleParser.decodeEntities(itemTitle).ifBlank { "Untitled" },
                            author = HtmlArticleParser.decodeEntities(itemAuthor),
                            url = resolvedLink,
                            summary = summary,
                            contentHtml = fullHtml.ifBlank { "<p>${summary}</p>" },
                            thumbnailUrl = thumb,
                            publishedEpochMs = pubMs,
                            changedAt = itemUpdated.ifBlank { itemPubDate }
                        )
                    }
                }
            }
            event = parser.next()
        }

        return ParsedFeedDocument(
            title = HtmlArticleParser.decodeEntities(feedTitle).ifBlank { feedUrl },
            siteUrl = siteUrl.ifBlank { feedUrl },
            iconUrl = iconUrl,
            formatLabel = formatLabel,
            entries = entries
        )
    }

    private fun readTextOrChildTag(parser: XmlPullParser, parentTag: String, targetChild: String): String {
        val sb = StringBuilder()
        var childMatch = ""
        var depth = 1
        while (depth > 0) {
            when (parser.next()) {
                XmlPullParser.START_TAG -> {
                    depth++
                    if (parser.name.equals(targetChild, ignoreCase = true)) {
                        childMatch = parser.nextText().trim()
                        depth--
                    }
                }
                XmlPullParser.TEXT -> sb.append(parser.text)
                XmlPullParser.END_TAG -> {
                    depth--
                    if (depth == 0 && parser.name.equals(parentTag, ignoreCase = true)) break
                }
                XmlPullParser.END_DOCUMENT -> break
            }
        }
        return childMatch.ifBlank { sb.toString().trim() }
    }

    fun parseOpml(opmlXml: String): List<OpmlOutlineFeed> {
        val factory = XmlPullParserFactory.newInstance().apply { isNamespaceAware = false }
        val parser = factory.newPullParser()
        parser.setInput(StringReader(opmlXml))

        val folderStack = ArrayDeque<String>()
        val outlineIsFolderStack = ArrayDeque<Boolean>()
        val results = mutableListOf<OpmlOutlineFeed>()

        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> {
                    if (parser.name.equals("outline", ignoreCase = true)) {
                        val text = (parser.getAttributeValue(null, "title")
                            ?: parser.getAttributeValue(null, "text")).orEmpty().trim()
                        val xmlUrl = parser.getAttributeValue(null, "xmlUrl").orEmpty().trim()
                        val htmlUrl = parser.getAttributeValue(null, "htmlUrl").orEmpty().trim()

                        if (xmlUrl.isNotBlank()) {
                            val folder = folderStack.lastOrNull().orEmpty().ifBlank { "Subscriptions" }
                            results += OpmlOutlineFeed(
                                folderTitle = HtmlArticleParser.decodeEntities(folder),
                                title = HtmlArticleParser.decodeEntities(text.ifBlank { xmlUrl }),
                                xmlUrl = xmlUrl,
                                htmlUrl = htmlUrl.ifBlank { xmlUrl }
                            )
                            outlineIsFolderStack.addLast(false)
                        } else {
                            val folderName = text.ifBlank { "Subscriptions" }
                            folderStack.addLast(folderName)
                            outlineIsFolderStack.addLast(true)
                        }
                    }
                }
                XmlPullParser.END_TAG -> {
                    if (parser.name.equals("outline", ignoreCase = true) && outlineIsFolderStack.isNotEmpty()) {
                        val wasFolder = outlineIsFolderStack.removeLast()
                        if (wasFolder && folderStack.isNotEmpty()) {
                            folderStack.removeLast()
                        }
                    }
                }
            }
            event = parser.next()
        }
        return results.distinctBy { it.xmlUrl }
    }

    fun exportOpml(feeds: List<FeedSubscription>): String {
        val grouped = feeds.groupBy { it.folderTitle.ifBlank { "Subscriptions" } }
        val sb = StringBuilder()
        sb.appendLine("""<?xml version="1.0" encoding="UTF-8"?>""")
        sb.appendLine("""<opml version="2.0">""")
        sb.appendLine("""  <head><title>ReedFlow Subscriptions</title></head>""")
        sb.appendLine("""  <body>""")
        for ((folder, items) in grouped) {
            val escapedFolder = escapeXml(folder)
            sb.appendLine("""    <outline text="$escapedFolder" title="$escapedFolder">""")
            for (feed in items) {
                val t = escapeXml(feed.title)
                val x = escapeXml(feed.feedUrl)
                val h = escapeXml(feed.siteUrl)
                sb.appendLine("""      <outline type="rss" text="$t" title="$t" xmlUrl="$x" htmlUrl="$h" />""")
            }
            sb.appendLine("""    </outline>""")
        }
        sb.appendLine("""  </body>""")
        sb.appendLine("""</opml>""")
        return sb.toString()
    }

    fun parseTimestampMs(raw: String?): Long {
        val value = raw?.trim().orEmpty()
        if (value.isBlank()) return System.currentTimeMillis()

        runCatching { return Instant.parse(value).toEpochMilli() }
        runCatching { return OffsetDateTime.parse(value).toInstant().toEpochMilli() }
        runCatching {
            return ZonedDateTime.parse(value, DateTimeFormatter.RFC_1123_DATE_TIME)
                .toInstant().toEpochMilli()
        }
        val patterns = listOf(
            "EEE, dd MMM yyyy HH:mm:ss Z",
            "EEE, d MMM yyyy HH:mm:ss Z",
            "EEE, dd MMM yyyy HH:mm:ss zzz",
            "yyyy-MM-dd HH:mm:ss"
        )
        for (pattern in patterns) {
            runCatching {
                val fmt = DateTimeFormatter.ofPattern(pattern, Locale.US)
                return ZonedDateTime.parse(value, fmt).toInstant().toEpochMilli()
            }
        }
        return System.currentTimeMillis()
    }

    private fun escapeXml(s: String): String = s
        .replace("&", "&amp;")
        .replace("\"", "&quot;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
}
