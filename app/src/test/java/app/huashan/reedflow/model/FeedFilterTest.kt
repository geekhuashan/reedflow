package app.huashan.reedflow.model

import androidx.compose.ui.text.font.FontWeight
import app.huashan.reedflow.data.ReedFlowDatabase
import app.huashan.reedflow.engine.ArticleBlock
import app.huashan.reedflow.engine.BionicReadingFormatter
import app.huashan.reedflow.engine.FeedAndOpmlParser
import app.huashan.reedflow.engine.HtmlArticleParser
import app.huashan.reedflow.sync.AppSelfUpdater
import app.huashan.reedflow.sync.MinifluxSyncClient
import okhttp3.OkHttpClient
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FeedFilterTest {

    @Test
    fun `miniflux changed_at and enriched full-text overwrite stale short summary`() {
        val shortSummaryHtml = "<p>官方源仅提供的 40 字简短摘要。</p>"
        val enrichedFullHtml = "<p>" + "Miniflux crawler 后台补抓后的完整长正文内容。".repeat(20) + "</p>"

        // Same changed_at & same short HTML -> no redundant DB write
        assertFalse(
            ReedFlowDatabase.shouldRefreshEntryContent(
                existingChangedAt = "2026-10-03T08:00:00Z",
                existingHtml = shortSummaryHtml,
                incomingChangedAt = "2026-10-03T08:00:00Z",
                incomingHtml = shortSummaryHtml,
                syncChangedContent = true
            )
        )

        // Updated changed_at -> refresh
        assertTrue(
            ReedFlowDatabase.shouldRefreshEntryContent(
                existingChangedAt = "2026-10-03T08:00:00Z",
                existingHtml = shortSummaryHtml,
                incomingChangedAt = "2026-10-03T08:05:12Z",
                incomingHtml = enrichedFullHtml,
                syncChangedContent = true
            )
        )

        // Even if changed_at string matches, significantly richer HTML refreshes stale cache
        assertTrue(
            ReedFlowDatabase.shouldRefreshEntryContent(
                existingChangedAt = "2026-10-03T08:00:00Z",
                existingHtml = shortSummaryHtml,
                incomingChangedAt = "2026-10-03T08:00:00Z",
                incomingHtml = enrichedFullHtml,
                syncChangedContent = true
            )
        )
    }

    @Test
    fun `miniflux v1 entry json parser extracts status bookmarkchanged_at and thumbnail`() {
        val raw = JSONObject(
            """
            {
              "id": 9042,
              "feed_id": 18,
              "status": "unread",
              "starred": true,
              "title": "少数派 &amp; 独立阅读流",
              "author": "海琴",
              "url": "https://sspai.com/post/9042",
              "published_at": "2026-10-03T09:15:00Z",
              "changed_at": "2026-10-03T09:20:00Z",
              "content": "<p>正文第一段</p><img src=\"/images/cover.jpg\" />"
            }
            """.trimIndent()
        )
        val entry = MinifluxSyncClient.parseEntryJson(raw)
        assertEquals("9042", entry.remoteId)
        assertEquals("18", entry.feedRemoteId)
        assertEquals("少数派 & 独立阅读流", entry.title)
        assertTrue(entry.isUnread)
        assertTrue(entry.isStarred)
        assertEquals("2026-10-03T09:20:00Z", entry.changedAt)
        assertEquals("https://sspai.com/images/cover.jpg", entry.thumbnailUrl)

        val client = MinifluxSyncClient(OkHttpClient())
        assertEquals("https://rss.example.com", client.normalizeBaseUrl("rss.example.com/v1/"))
    }

    @Test
    fun `parseFeed supports RSS 2_0 Atom and JSON Feed 1_1`() {
        val rssXml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <rss version="2.0">
              <channel>
                <title>小众软件</title>
                <link>https://www.appinn.com</link>
                <item>
                  <guid>post-1</guid>
                  <title>Tailscale 开源 Tailcat</title>
                  <link>https://www.appinn.com/tailcat/</link>
                  <description><![CDATA[<p>即用即走的内网穿透工具。</p>]]></description>
                  <pubDate>Sat, 03 Oct 2026 10:50:00 +0800</pubDate>
                </item>
              </channel>
            </rss>
        """.trimIndent()

        val parsedRss = FeedAndOpmlParser.parseFeed(rssXml, "https://feeds.appinn.com/appinns/")
        assertEquals("RSS 2.0", parsedRss.formatLabel)
        assertEquals("小众软件", parsedRss.title)
        assertEquals(1, parsedRss.entries.size)
        assertEquals("Tailscale 开源 Tailcat", parsedRss.entries[0].title)

        val jsonFeed = """
            {
              "version": "https://jsonfeed.org/version/1.1",
              "title": "Daring Fireball",
              "home_page_url": "https://daringfireball.net/",
              "items": [
                {
                  "id": "df-101",
                  "url": "https://daringfireball.net/2026/10/quiet_software",
                  "title": "Quiet Software",
                  "content_html": "<p>Calm reading interfaces.</p>",
                  "date_published": "2026-10-03T12:00:00Z"
                }
              ]
            }
        """.trimIndent()
        val parsedJson = FeedAndOpmlParser.parseFeed(jsonFeed, "https://daringfireball.net/feeds/json")
        assertEquals("JSON Feed", parsedJson.formatLabel)
        assertEquals("df-101", parsedJson.entries.single().remoteId)
    }

    @Test
    fun `opml round-trip preserves folder grouping and feed urls`() {
        val sampleFeeds = listOf(
            FeedSubscription(
                id = 1L,
                accountId = 1L,
                remoteId = "https://sspai.com/feed",
                folderTitle = "中文资讯",
                title = "少数派",
                feedUrl = "https://sspai.com/feed",
                siteUrl = "https://sspai.com",
                iconUrl = ""
            ),
            FeedSubscription(
                id = 2L,
                accountId = 1L,
                remoteId = "https://daringfireball.net/feeds/main",
                folderTitle = "AI · 前沿",
                title = "Daring Fireball",
                feedUrl = "https://daringfireball.net/feeds/main",
                siteUrl = "https://daringfireball.net",
                iconUrl = ""
            )
        )

        val xml = FeedAndOpmlParser.exportOpml(sampleFeeds)
        val reimported = FeedAndOpmlParser.parseOpml(xml)

        assertEquals(2, reimported.size)
        assertEquals("中文资讯", reimported[0].folderTitle)
        assertEquals("少数派", reimported[0].title)
        assertEquals("AI · 前沿", reimported[1].folderTitle)
    }

    @Test
    fun `bionic reading bolds english prefixes while leaving chinese characters untouched`() {
        val text = "好的阅读器 When paired with Bionic"
        val annotated = BionicReadingFormatter.format(text, enabled = true)

        assertEquals(text, annotated.text)
        // 4 English words -> 4 Bold spans, 0 spans over Chinese prefix "好的阅读器 "
        assertEquals(4, annotated.spanStyles.size)
        assertTrue(annotated.spanStyles.all { it.item.fontWeight == FontWeight.Bold })
        assertTrue(annotated.spanStyles.none { it.start < 5 })
    }

    @Test
    fun `html readability strips scripts and parses editorial blocks`() {
        val rawPage = """
            <html>
              <body>
                <nav>Top Navigation Noise</nav>
                <script>window.track = true;</script>
                <article>
                  <h2>玫瑰痤疮有哪些症状？</h2>
                  <p>过去几年里，我的皮肤好像越来越敏感，尤其是脸颊区域容易阵发性发红发烫，进入温差明显的室内外环境时更加明显。</p>
                  <blockquote>Great feed readers disappear behind the writing, leaving only the author's voice and your attention.</blockquote>
                </article>
                <footer>Copyright Footer</footer>
              </body>
            </html>
        """.trimIndent()

        val readable = HtmlArticleParser.extractReadableHtml(rawPage, "https://sspai.com/post/1")
        assertFalse(readable.contains("Top Navigation Noise"))
        assertFalse(readable.contains("window.track"))

        val blocks = HtmlArticleParser.parseBlocks(readable, "https://sspai.com/post/1")
        assertTrue(blocks.any { it is ArticleBlock.Heading })
        assertTrue(blocks.any { it is ArticleBlock.Paragraph })
        assertTrue(blocks.any { it is ArticleBlock.PullQuote })
    }

    @Test
    fun `self updater compares semantic versions and selects arm64-v8a release asset`() {
        assertTrue(AppSelfUpdater.isRemoteVersionNewer("0.1-beta", "v0.1-beta.2"))
        assertTrue(AppSelfUpdater.isRemoteVersionNewer("0.1-beta.2", "v0.1-beta.3"))
        assertTrue(AppSelfUpdater.isRemoteVersionNewer("0.1-beta.3", "v0.1-beta.4"))
        assertTrue(AppSelfUpdater.isRemoteVersionNewer("0.1-beta.4", "v0.1-beta.5"))
        assertTrue(AppSelfUpdater.isRemoteVersionNewer("0.1-beta.5", "v0.1-beta.6"))
        assertTrue(AppSelfUpdater.isRemoteVersionNewer("0.1-beta.6", "v0.1-beta.7"))
        assertTrue(AppSelfUpdater.isRemoteVersionNewer("0.1-beta.7", "v0.1-beta.8"))
        assertTrue(AppSelfUpdater.isRemoteVersionNewer("0.1-beta.8", "v0.1-beta.9"))
        assertTrue(AppSelfUpdater.isRemoteVersionNewer("0.1-beta.9", "v0.1-beta.10"))
        assertTrue(AppSelfUpdater.isRemoteVersionNewer("0.1-beta.10", "v0.1-beta.11"))
        assertTrue(AppSelfUpdater.isRemoteVersionNewer("0.1-beta.11", "v0.1-beta.12"))
        assertTrue(AppSelfUpdater.isRemoteVersionNewer("0.1-beta.12", "v0.1-beta.13"))
        assertTrue(AppSelfUpdater.isRemoteVersionNewer("0.1-beta", "v0.1.0"))
        assertTrue(AppSelfUpdater.isRemoteVersionNewer("0.1-beta", "v0.2-beta"))
        assertFalse(AppSelfUpdater.isRemoteVersionNewer("0.1-beta", "v0.1-beta"))
        assertTrue(AppSelfUpdater.isRemoteVersionNewer("1.0.0", "v1.0.1"))
        assertTrue(AppSelfUpdater.isRemoteVersionNewer("1.2.0", "1.10.0"))
        assertFalse(AppSelfUpdater.isRemoteVersionNewer("1.0.2", "v1.0.1"))

        val releaseJson = JSONObject(
            """
            {
              "tag_name": "v1.0.1",
              "html_url": "https://github.com/geekhuashan/reedflow/releases/tag/v1.0.1",
              "body": "OTA update test",
              "assets": [
                {
                  "name": "ReedFlow-v1.0.1-android-arm64-v8a.apk",
                  "url": "https://api.github.com/repos/geekhuashan/reedflow/releases/assets/1001",
                  "browser_download_url": "https://github.com/geekhuashan/reedflow/releases/download/v1.0.1/ReedFlow-v1.0.1-android-arm64-v8a.apk",
                  "size": 9850000
                },
                {
                  "name": "ReedFlow-v1.0.1-android-arm64-v8a.apk.sha256",
                  "url": "https://api.github.com/repos/geekhuashan/reedflow/releases/assets/1002",
                  "browser_download_url": "https://github.com/geekhuashan/reedflow/releases/download/v1.0.1/ReedFlow-v1.0.1-android-arm64-v8a.apk.sha256",
                  "size": 106
                }
              ]
            }
            """.trimIndent()
        )
        val parsed = AppSelfUpdater.parseReleaseJson(releaseJson, currentVersionName = "1.0.0")
        assertTrue(parsed.isNewer)
        assertEquals("ReedFlow-v1.0.1-android-arm64-v8a.apk", parsed.apkFileName)
        assertEquals(
            "https://api.github.com/repos/geekhuashan/reedflow/releases/assets/1001",
            parsed.apkApiAssetUrl
        )
        assertEquals(
            "https://api.github.com/repos/geekhuashan/reedflow/releases/assets/1002",
            parsed.sha256ApiAssetUrl
        )
    }

    @Test
    fun `miniflux icon payload decoder accepts raster base64 and skips svg xml`() {
        val fakePngHeader = byteArrayOf(
            0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A,
            0x00, 0x00, 0x00, 0x0D, 0x49, 0x48, 0x44, 0x52,
            0x00, 0x00, 0x00, 0x20
        )
        val encoded = java.util.Base64.getEncoder().encodeToString(fakePngHeader)
        val decoded = MinifluxSyncClient.decodeMinifluxIconPayload("image/png;base64,$encoded", "image/png")
        assertNotNull(decoded)
        assertEquals(fakePngHeader.size, decoded!!.size)

        val svgXml = "<svg xmlns=\"http://www.w3.org/2000/svg\" viewBox=\"0 0 24 24\"></svg>"
        val svgB64 = java.util.Base64.getEncoder().encodeToString(svgXml.toByteArray())
        assertEquals(null, MinifluxSyncClient.decodeMinifluxIconPayload("image/svg+xml;base64,$svgB64", "image/svg+xml"))
        assertEquals(null, MinifluxSyncClient.decodeMinifluxIconPayload("application/octet-stream;base64,$svgB64", ""))
    }

    @Test
    fun `ico container extractor recovers largest embedded png frame`() {
        val png16 = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 1, 2, 3, 4)
        val png64 = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 9, 8, 7, 6, 5, 4)
        val headerSize = 6 + 16 * 2
        val off1 = headerSize
        val off2 = headerSize + png16.size
        val buf = java.nio.ByteBuffer.allocate(off2 + png64.size).order(java.nio.ByteOrder.LITTLE_ENDIAN)
        buf.putShort(0) // reserved
        buf.putShort(1) // ICO type
        buf.putShort(2) // 2 frames
        // Entry 1: 16x16
        buf.put(16).put(16).put(0).put(0).putShort(1).putShort(32).putInt(png16.size).putInt(off1)
        // Entry 2: 64x64
        buf.put(64).put(64).put(0).put(0).putShort(1).putShort(32).putInt(png64.size).putInt(off2)
        buf.put(png16)
        buf.put(png64)

        val extracted = app.huashan.reedflow.ui.RemoteBitmapLoader.extractEmbeddedPngFromIco(buf.array())
        assertNotNull(extracted)
        assertEquals(png64.size, extracted!!.size)
        assertEquals(9.toByte(), extracted[8])
    }

    @Test
    fun `miniflux unread counters and inline html links parse accurately`() {
        val countersJson = JSONObject(
            """
            {
              "reads": {"1": 50, "2": 100},
              "unreads": {"1": 16, "2": 1178, "9": 2369}
            }
            """.trimIndent()
        )
        val unreads = MinifluxSyncClient.parseUnreadCountersJson(countersJson)
        assertEquals(16, unreads["1"])
        assertEquals(1178, unreads["2"])
        assertEquals(2369, unreads["9"])

        val blocks = HtmlArticleParser.parseBlocks(
            """
            <p>New episode with <a href="https://example.com/john">John Schulman</a> and <a href="/beren">Beren Millidge</a>.</p>
            <iframe src="https://www.youtube.com/embed/dQw4w9WgXcQ"></iframe>
            """.trimIndent(),
            "https://www.dwarkeshpatel.com/p/ai"
        )
        val para = blocks.filterIsInstance<ArticleBlock.Paragraph>().first()
        assertEquals("New episode with John Schulman and Beren Millidge.", para.text)
        assertEquals(2, para.links.size)
        assertEquals("John Schulman", para.text.substring(para.links[0].start, para.links[0].end))
        assertEquals("https://example.com/john", para.links[0].url)
        assertEquals("https://www.dwarkeshpatel.com/beren", para.links[1].url)

        val embed = blocks.filterIsInstance<ArticleBlock.EmbeddedMedia>().first()
        assertEquals("https://www.youtube.com/watch?v=dQw4w9WgXcQ", embed.url)
    }

    @Test
    fun `reader preferences default markReadOnOpen to true and markReadOnScroll to optional false`() {
        val defaults = app.huashan.reedflow.model.ReaderPreferences()
        assertTrue(defaults.markReadOnOpen)
        assertFalse(defaults.markReadOnScroll)
    }

    @Test
    fun `extractFirstImageUrl skips 1x1 tracking pixels and resolves lazy data attributes`() {
        val html = """
            <p><img src="https://tracker.example.com/pixel_1x1.gif" width="1" height="1"/></p>
            <p>虎扑11月29日讯 <img data-original="//i1.hoopchina.com.cn/blogfile/202611/29/match.jpg"/></p>
        """.trimIndent()
        val thumb = HtmlArticleParser.extractFirstImageUrl(html, "https://bbs.hupu.com/12345.html")
        assertEquals("https://i1.hoopchina.com.cn/blogfile/202611/29/match.jpg", thumb)
    }

    @Test
    fun `reader appearance preferences reset cleanly while preserving reading workflow settings`() {
        val customized = app.huashan.reedflow.model.ReaderPreferences(
            useDefaultFontSize = false,
            readerFontSizeSp = 25f,
            readerLineSpacing = 2.0f,
            autoHideReaderBars = false,
            coloredLinks = true,
            increaseContrast = false,
            useSystemFontForTitle = true,
            readerTitleScale = 2.0f,
            readerTitleBold = false,
            readerTitleUppercase = true,
            readerTitleCentered = true,
            markReadOnScroll = true
        )
        assertEquals(25f, customized.effectiveReaderFontSizeSp, 0.01f)

        val reset = customized.resetReaderAppearanceToDefaults()
        assertTrue(reset.useDefaultFontSize)
        assertEquals(20.5f, reset.effectiveReaderFontSizeSp, 0.01f)
        assertTrue(reset.autoHideReaderBars)
        assertFalse(reset.coloredLinks)
        assertTrue(reset.increaseContrast)
        assertFalse(reset.useSystemFontForTitle)
        assertTrue(reset.readerTitleBold)
        assertFalse(reset.readerTitleUppercase)
        assertFalse(reset.readerTitleCentered)
        // Non-appearance workflow setting remains preserved
        assertTrue(reset.markReadOnScroll)
    }

    @Test
    fun `timeline articles sort from newest to oldest by default and from oldest to newest when selected`() {
        val defaults = app.huashan.reedflow.model.ReaderPreferences()
        assertEquals(ArticleSortOrder.NEWEST_FIRST, defaults.articleSortOrder)

        val items = listOf(
            ArticleItem(
                id = 2L,
                accountId = 1L,
                remoteId = "2",
                feedId = 10L,
                feedTitle = "虎扑",
                feedIconUrl = "",
                folderTitle = "足球",
                title = "中午的文章",
                author = "",
                articleUrl = "",
                summary = "",
                contentHtml = "",
                fullContentHtml = null,
                thumbnailUrl = null,
                publishedEpochMs = 2_000_000L,
                changedAt = "",
                readingMinutes = 1,
                isUnread = true,
                isStarred = false
            ),
            ArticleItem(
                id = 1L,
                accountId = 1L,
                remoteId = "1",
                feedId = 10L,
                feedTitle = "虎扑",
                feedIconUrl = "",
                folderTitle = "足球",
                title = "最早的文章",
                author = "",
                articleUrl = "",
                summary = "",
                contentHtml = "",
                fullContentHtml = null,
                thumbnailUrl = null,
                publishedEpochMs = 1_000_000L,
                changedAt = "",
                readingMinutes = 1,
                isUnread = true,
                isStarred = false
            ),
            ArticleItem(
                id = 3L,
                accountId = 1L,
                remoteId = "3",
                feedId = 10L,
                feedTitle = "虎扑",
                feedIconUrl = "",
                folderTitle = "足球",
                title = "最新的文章",
                author = "",
                articleUrl = "",
                summary = "",
                contentHtml = "",
                fullContentHtml = null,
                thumbnailUrl = null,
                publishedEpochMs = 3_000_000L,
                changedAt = "",
                readingMinutes = 1,
                isUnread = true,
                isStarred = false
            )
        )

        val newestFirst = app.huashan.reedflow.ui.home.filterTimelineArticles(
            all = items,
            scope = TimelineScope.AllUnread,
            filter = FeedFilter.UNREAD,
            query = "",
            sortOrder = ArticleSortOrder.NEWEST_FIRST
        )
        assertEquals(listOf(3L, 2L, 1L), newestFirst.map { it.id })

        val oldestFirst = app.huashan.reedflow.ui.home.filterTimelineArticles(
            all = items,
            scope = TimelineScope.AllUnread,
            filter = FeedFilter.UNREAD,
            query = "",
            sortOrder = ArticleSortOrder.OLDEST_FIRST
        )
        assertEquals(listOf(1L, 2L, 3L), oldestFirst.map { it.id })
    }

    @Test
    fun `readwise document parser maps library sidebar categories, tags, and unarchived unread state`() {
        val articleJson = JSONObject(
            """
            {
              "id": "01hxyz98765",
              "url": "https://read.readwise.io/read/01hxyz98765",
              "source_url": "https://sspai.com/post/obsidian",
              "title": "3 年、4 个库目录、100 万字：也谈我的 Obsidian 笔记工作流",
              "author": "EL_File4138",
              "site_name": "sspai.com",
              "category": "article",
              "location": "new",
              "summary": "这篇文章介绍了作者在使用 Obsidian 笔记工具三年来的体会和工作流程。",
              "image_url": "https://cdn.sspai.com/cover.jpg",
              "published_date": "2026-11-29",
              "updated_at": "2026-11-30T08:00:00Z",
              "first_opened_at": "2026-11-30T07:55:00Z",
              "parent_id": null,
              "reading_progress": 0.65,
              "tags": {
                "obsidian": {"name": "Obsidian", "type": "user"},
                "pkm": {"name": "PKM", "type": "user"}
              }
            }
            """.trimIndent()
        )
        val parsed = app.huashan.reedflow.sync.ReadwiseSyncClient.parseDocumentJson(articleJson)
        assertNotNull(parsed)
        assertEquals("01hxyz98765", parsed!!.id)
        assertEquals("https://sspai.com/post/obsidian", parsed.url)
        assertEquals("Articles", parsed.folderTitle)
        assertEquals("Inbox", parsed.feedTitle)
        assertEquals("sspai.com", parsed.siteName)
        assertEquals(listOf("Obsidian", "PKM"), parsed.tags)
        // Even though previewed once (`first_opened_at != null`), item is still in `Inbox` (`new`), so it remains active/unread!
        assertTrue(parsed.isUnread)

        // PDF in Later -> `PDFs` folder, `Later` queue
        val pdfJson = JSONObject(
            """
            {
              "id": "pdf_001",
              "url": "https://arxiv.org/pdf/2612.00001.pdf",
              "title": "Attention Scaling Paper",
              "category": "pdf",
              "location": "later",
              "first_opened_at": "2026-12-01T00:00:00Z"
            }
            """.trimIndent()
        )
        val parsedPdf = app.huashan.reedflow.sync.ReadwiseSyncClient.parseDocumentJson(pdfJson)!!
        assertEquals("PDFs", parsedPdf.folderTitle)
        assertEquals("Later", parsedPdf.feedTitle)
        assertTrue(parsedPdf.isUnread)

        // Tweet in Archive -> `Tweets` folder, `Archive` queue, `isUnread == false`
        val archivedTweetJson = JSONObject(
            """
            {
              "id": "tw_001",
              "url": "https://x.com/karpathy/status/1",
              "title": "Thread on LLMs",
              "category": "tweet",
              "location": "archive"
            }
            """.trimIndent()
        )
        val parsedTweet = app.huashan.reedflow.sync.ReadwiseSyncClient.parseDocumentJson(archivedTweetJson)!!
        assertEquals("Tweets", parsedTweet.folderTitle)
        assertEquals("Archive", parsedTweet.feedTitle)
        assertFalse(parsedTweet.isUnread)

        // Highlight child record (`parent_id` non-null) must be skipped
        val highlightChildJson = JSONObject(
            """
            {
              "id": "hl_001",
              "category": "highlight",
              "parent_id": "01hxyz98765",
              "content": "Highlighted quote"
            }
            """.trimIndent()
        )
        assertEquals(null, app.huashan.reedflow.sync.ReadwiseSyncClient.parseDocumentJson(highlightChildJson))
    }

    @Test
    fun `anti-hotlink referer resolver maps hupu weibo zhihu wechat and bilibili cdns accurately`() {
        assertEquals(
            "https://bbs.hupu.com/",
            app.huashan.reedflow.ui.RemoteBitmapLoader.resolvePreferredReferer("https://i1.hoopchina.com.cn/blogfile/202612/01/goal.jpg")
        )
        assertEquals(
            "https://bbs.hupu.com/",
            app.huashan.reedflow.ui.RemoteBitmapLoader.resolvePreferredReferer("http://w1.hoopchina.com.cn/hupuapp/bbs/123.png")
        )
        assertEquals(
            "https://weibo.com/",
            app.huashan.reedflow.ui.RemoteBitmapLoader.resolvePreferredReferer("https://wx2.sinaimg.cn/mw690/abc.jpg")
        )
        assertEquals(
            "https://www.zhihu.com/",
            app.huashan.reedflow.ui.RemoteBitmapLoader.resolvePreferredReferer("https://picx.zhimg.com/v2-1234.jpg")
        )
        assertEquals(
            "https://mp.weixin.qq.com/",
            app.huashan.reedflow.ui.RemoteBitmapLoader.resolvePreferredReferer("https://mmbiz.qpic.cn/mmbiz_png/xyz/640")
        )
        assertEquals(
            "https://www.bilibili.com/",
            app.huashan.reedflow.ui.RemoteBitmapLoader.resolvePreferredReferer("https://i0.hdslb.com/bfs/archive/cover.jpg")
        )
        assertEquals(
            null,
            app.huashan.reedflow.ui.RemoteBitmapLoader.resolvePreferredReferer("https://daringfireball.net/graphics/logos/df.png")
        )
    }
}
