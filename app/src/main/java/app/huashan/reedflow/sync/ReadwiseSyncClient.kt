package app.huashan.reedflow.sync

import app.huashan.reedflow.data.PendingSyncRecord
import app.huashan.reedflow.engine.FeedAndOpmlParser
import app.huashan.reedflow.engine.HtmlArticleParser
import app.huashan.reedflow.model.ArticleItem
import app.huashan.reedflow.model.PendingSyncOperation
import app.huashan.reedflow.model.ReadwiseSaveLocation
import okhttp3.CacheControl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant

data class ReadwiseRemoteDocument(
    val id: String,
    val url: String,
    val sourceUrl: String,
    val title: String,
    val author: String,
    val siteName: String,
    val category: String,
    val location: String,
    val folderTitle: String,
    val feedRemoteKey: String,
    val feedTitle: String,
    val summary: String,
    val htmlContent: String?,
    val imageUrl: String?,
    val publishedEpochMs: Long,
    val updatedAt: String,
    val isUnread: Boolean,
    val isStarred: Boolean
)

/**
 * Official Readwise API v2 + Readwise Reader API v3 Client:
 * - Token verification: `GET https://readwise.io/api/v2/auth/` -> HTTP 204
 * - Save starred articles from any RSS/Miniflux feed: `POST https://readwise.io/api/v3/save/`
 * - Sync Reader documents (Inbox, Later, Shortlist, Feed): `GET https://readwise.io/api/v3/list/`
 *   with `updatedAfter` incremental sync and automatic HTTP 429 `Retry-After` respect
 * - Fetch clean full-article HTML on demand: `GET https://readwise.io/api/v3/list/?id=<id>&withHtmlContent=true`
 * - Sync read/unread & star triage back: `PATCH https://readwise.io/api/v3/update/<id>/`
 */
class ReadwiseSyncClient(
    private val httpClient: OkHttpClient
) {
    fun verifyToken(rawToken: String): Boolean {
        val token = rawToken.trim()
        if (token.isBlank()) error("Readwise Access Token 不能为空")
        val req = Request.Builder()
            .url("$API_BASE/api/v2/auth/")
            .cacheControl(CacheControl.FORCE_NETWORK)
            .header("Authorization", "Token $token")
            .get()
            .build()
        httpClient.newCall(req).execute().use { resp ->
            if (resp.code == 204 || resp.isSuccessful) return true
            if (resp.code == 401 || resp.code == 403) {
                error("Readwise Token 无效或已过期 (HTTP ${resp.code})")
            }
            error("Readwise 鉴权失败 (HTTP ${resp.code})")
        }
    }

    /**
     * Saves an article (from Miniflux, Feedbin, Inoreader, or Local RSS) into Readwise Reader
     * via `POST https://readwise.io/api/v3/save/`.
     */
    fun saveArticleToReader(
        rawToken: String,
        article: ArticleItem,
        targetLocation: ReadwiseSaveLocation
    ): String {
        val token = rawToken.trim()
        if (token.isBlank()) error("未配置 Readwise Token")
        val targetUrl = article.articleUrl.trim()
        if (!targetUrl.startsWith("http://") && !targetUrl.startsWith("https://")) {
            error("文章缺少有效原文 URL，无法保存到 Readwise")
        }

        val payload = JSONObject().apply {
            put("url", targetUrl)
            if (article.title.isNotBlank()) put("title", article.title)
            if (article.author.isNotBlank()) put("author", article.author)
            if (article.summary.isNotBlank()) put("summary", article.summary)
            put("location", targetLocation.apiValue)
            put("saved_using", "ReedFlow")
            if (article.publishedEpochMs > 0L) {
                put("published_date", Instant.ofEpochMilli(article.publishedEpochMs).toString())
            }
            val richHtml = article.activeHtml.trim()
            if (richHtml.length >= 160) {
                put("html", richHtml)
                put("should_clean_html", true)
            }
        }

        val req = Request.Builder()
            .url("$API_BASE/api/v3/save/")
            .header("Authorization", "Token $token")
            .post(payload.toString().toRequestBody(JSON_MEDIA))
            .build()

        executeWithRateLimitRetry(req).use { resp ->
            if (!resp.isSuccessful) {
                error("Readwise 保存失败 (HTTP ${resp.code})")
            }
            val bodyStr = resp.body?.string().orEmpty()
            return runCatching { JSONObject(bodyStr).optString("id") }.getOrDefault("")
        }
    }

    /**
     * Fetches Readwise Reader documents:
     * - Incremental mode (`updatedAfterEpochMs > 0`): fetches all changed documents across all locations
     *   in 1-3 lightweight pages.
     * - Initial sync mode: fetches active reading queues (`new`, `later`, `shortlist`, and latest `feed`).
     */
    fun fetchDocuments(
        rawToken: String,
        updatedAfterEpochMs: Long = 0L
    ): List<ReadwiseRemoteDocument> {
        val token = rawToken.trim()
        val byId = LinkedHashMap<String, ReadwiseRemoteDocument>()

        if (updatedAfterEpochMs > 0L) {
            val iso = Instant.ofEpochMilli((updatedAfterEpochMs - 60_000L).coerceAtLeast(0L)).toString()
            fetchLocationPages(
                token = token,
                location = null,
                updatedAfterIso = iso,
                maxPages = 4,
                into = byId
            )
        } else {
            // Initial bootstrap: pull Inbox, Later, Shortlist (up to 2 pages each) + latest Feed page
            for ((loc, pages) in listOf("new" to 2, "later" to 2, "shortlist" to 1, "feed" to 2)) {
                fetchLocationPages(
                    token = token,
                    location = loc,
                    updatedAfterIso = null,
                    maxPages = pages,
                    into = byId
                )
            }
        }
        return byId.values.toList()
    }

    /**
     * Fetches a single Readwise Reader document with `withHtmlContent=true` on demand when opened.
     */
    fun fetchDocumentHtmlContent(
        rawToken: String,
        documentRemoteId: String
    ): String? {
        val token = rawToken.trim()
        if (token.isBlank() || documentRemoteId.isBlank()) return null
        val url = "$API_BASE/api/v3/list/".toHttpUrl().newBuilder()
            .addQueryParameter("id", documentRemoteId)
            .addQueryParameter("withHtmlContent", "true")
            .build()
        val req = Request.Builder()
            .url(url)
            .cacheControl(CacheControl.FORCE_NETWORK)
            .header("Authorization", "Token $token")
            .get()
            .build()
        executeWithRateLimitRetry(req).use { resp ->
            if (!resp.isSuccessful) return null
            val root = JSONObject(resp.body?.string().orEmpty())
            val results = root.optJSONArray("results") ?: return null
            if (results.length() == 0) return null
            val docObj = results.optJSONObject(0) ?: return null
            return jsonStringOrNull(docObj, "html_content")
                ?: jsonStringOrNull(docObj, "content")
        }
    }

    /**
     * Pushes pending read/unread (`seen`) and star (`location: shortlist / later`) changes back
     * to Readwise Reader via `PATCH https://readwise.io/api/v3/update/<id>/`.
     */
    fun pushPendingActions(
        rawToken: String,
        actions: List<PendingSyncRecord>,
        archiveOnMarkRead: Boolean
    ): List<Long> {
        val token = rawToken.trim()
        if (token.isBlank() || actions.isEmpty()) return emptyList()

        // Collapse multiple operations on the same document ID in chronological order
        val completedIds = mutableListOf<Long>()
        val grouped = actions.groupBy { it.entryRemoteId }

        for ((docId, docActions) in grouped) {
            if (docId.isBlank()) {
                completedIds += docActions.map { it.id }
                continue
            }
            val payload = JSONObject()
            for (act in docActions) {
                when (act.operation) {
                    PendingSyncOperation.MARK_READ -> {
                        payload.put("seen", true)
                        if (archiveOnMarkRead) {
                            payload.put("location", "archive")
                        }
                    }
                    PendingSyncOperation.MARK_UNREAD -> {
                        payload.put("seen", false)
                    }
                    PendingSyncOperation.STAR -> {
                        payload.put("location", "shortlist")
                    }
                    PendingSyncOperation.UNSTAR -> {
                        if (!payload.has("location")) {
                            payload.put("location", "later")
                        }
                    }
                }
            }
            if (payload.length() == 0) {
                completedIds += docActions.map { it.id }
                continue
            }

            val req = Request.Builder()
                .url("$API_BASE/api/v3/update/$docId/")
                .header("Authorization", "Token $token")
                .patch(payload.toString().toRequestBody(JSON_MEDIA))
                .build()
            val ok = runCatching {
                executeWithRateLimitRetry(req).use { resp ->
                    resp.isSuccessful || resp.code == 404
                }
            }.getOrDefault(false)
            if (ok) {
                completedIds += docActions.map { it.id }
            }
        }
        return completedIds
    }

    private fun fetchLocationPages(
        token: String,
        location: String?,
        updatedAfterIso: String?,
        maxPages: Int,
        into: MutableMap<String, ReadwiseRemoteDocument>
    ) {
        var cursor: String? = null
        var page = 0
        while (page < maxPages) {
            val urlBuilder = "$API_BASE/api/v3/list/".toHttpUrl().newBuilder()
            if (!location.isNullOrBlank()) {
                urlBuilder.addQueryParameter("location", location)
            }
            if (!updatedAfterIso.isNullOrBlank()) {
                urlBuilder.addQueryParameter("updatedAfter", updatedAfterIso)
            }
            if (!cursor.isNullOrBlank()) {
                urlBuilder.addQueryParameter("pageCursor", cursor)
            }
            val req = Request.Builder()
                .url(urlBuilder.build())
                .cacheControl(CacheControl.FORCE_NETWORK)
                .header("Authorization", "Token $token")
                .get()
                .build()

            val nextCursor = executeWithRateLimitRetry(req).use { resp ->
                if (!resp.isSuccessful) {
                    if (page == 0 && location == "new") {
                        error("Readwise Reader 同步失败 (HTTP ${resp.code})")
                    }
                    return
                }
                val obj = JSONObject(resp.body?.string().orEmpty())
                val arr = obj.optJSONArray("results") ?: JSONArray()
                for (i in 0 until arr.length()) {
                    val itemObj = arr.optJSONObject(i) ?: continue
                    parseDocumentJson(itemObj)?.let { doc ->
                        into[doc.id] = doc
                    }
                }
                jsonStringOrNull(obj, "nextPageCursor")
            }
            page++
            if (nextCursor.isNullOrBlank()) break
            cursor = nextCursor
        }
    }

    private fun executeWithRateLimitRetry(request: Request): okhttp3.Response {
        val resp = httpClient.newCall(request).execute()
        if (resp.code != 429) return resp
        val retrySec = resp.header("Retry-After")?.toLongOrNull()?.coerceIn(1L, 12L) ?: 3L
        resp.close()
        Thread.sleep(retrySec * 1000L)
        return httpClient.newCall(request).execute()
    }

    companion object {
        const val API_BASE = "https://readwise.io"
        const val STANDALONE_READWISE_VAULT_SLOT = "readwise_service_token"
        private val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()

        fun jsonStringOrNull(obj: JSONObject, key: String): String? {
            if (!obj.has(key) || obj.isNull(key)) return null
            return obj.optString(key).trim().takeIf { it.isNotEmpty() && it != "null" }
        }

        /**
         * Parses a Readwise Reader API v3 document JSON object, filtering out child highlight/note
         * records (`parent_id != null`) and mapping `location` + `site_name` into clean Reeder folders.
         */
        fun parseDocumentJson(obj: JSONObject): ReadwiseRemoteDocument? {
            val id = jsonStringOrNull(obj, "id") ?: return null
            // Skip highlight/note child items attached to a parent document
            val parentId = jsonStringOrNull(obj, "parent_id")
            if (!parentId.isNullOrBlank()) return null

            val category = jsonStringOrNull(obj, "category")?.lowercase().orEmpty()
            if (category == "highlight" || category == "note") return null

            val location = jsonStringOrNull(obj, "location")?.lowercase() ?: "new"
            val sourceUrl = jsonStringOrNull(obj, "source_url")
                ?: jsonStringOrNull(obj, "url")
                ?: ""
            val readerUrl = jsonStringOrNull(obj, "url") ?: sourceUrl
            val effectiveArticleUrl = if (sourceUrl.startsWith("http://") || sourceUrl.startsWith("https://")) {
                sourceUrl
            } else {
                readerUrl
            }

            val rawSite = jsonStringOrNull(obj, "site_name")
                ?: jsonStringOrNull(obj, "source")
                ?: deriveHostLabel(effectiveArticleUrl)
                ?: "Readwise Reader"

            val folderTitle = when (location) {
                "new" -> "Inbox"
                "later" -> "Later"
                "shortlist" -> "Shortlist"
                "feed" -> "Feed"
                "archive" -> "Archive"
                else -> "Reading List"
            }
            val feedTitle = rawSite.ifBlank { folderTitle }
            val feedRemoteKey = "rw:$location:${feedTitle.lowercase()}"

            val title = HtmlArticleParser.decodeEntities(
                jsonStringOrNull(obj, "title") ?: "Untitled"
            ).ifBlank { "Untitled" }
            val author = HtmlArticleParser.decodeEntities(jsonStringOrNull(obj, "author").orEmpty())
            val rawSummary = HtmlArticleParser.decodeEntities(jsonStringOrNull(obj, "summary").orEmpty())
            val htmlContent = jsonStringOrNull(obj, "html_content")
                ?: jsonStringOrNull(obj, "content")

            val summary = when {
                rawSummary.isNotBlank() -> rawSummary
                !htmlContent.isNullOrBlank() -> HtmlArticleParser.plainTextSummary(htmlContent)
                else -> ""
            }

            val imageUrl = jsonStringOrNull(obj, "image_url")?.takeIf {
                it.startsWith("http://") || it.startsWith("https://")
            } ?: htmlContent?.let { HtmlArticleParser.extractFirstImageUrl(it, effectiveArticleUrl) }

            val publishedRaw = jsonStringOrNull(obj, "published_date")
                ?: jsonStringOrNull(obj, "created_at")
                ?: ""
            val updatedAt = jsonStringOrNull(obj, "updated_at")
                ?: jsonStringOrNull(obj, "created_at")
                ?: publishedRaw
            val publishedMs = parseFlexibleDateMs(publishedRaw, fallbackIso = updatedAt)

            val firstOpened = jsonStringOrNull(obj, "first_opened_at")
            val readingProgress = obj.optDouble("reading_progress", 0.0)
            val isArchived = location == "archive"
            val isUnread = !isArchived && firstOpened.isNullOrBlank() && readingProgress < 0.85
            val isStarred = location == "shortlist"

            return ReadwiseRemoteDocument(
                id = id,
                url = effectiveArticleUrl,
                sourceUrl = sourceUrl,
                title = title,
                author = author,
                siteName = rawSite,
                category = category.ifBlank { "article" },
                location = location,
                folderTitle = folderTitle,
                feedRemoteKey = feedRemoteKey,
                feedTitle = feedTitle,
                summary = summary,
                htmlContent = htmlContent,
                imageUrl = imageUrl,
                publishedEpochMs = publishedMs,
                updatedAt = updatedAt,
                isUnread = isUnread,
                isStarred = isStarred
            )
        }

        private fun parseFlexibleDateMs(raw: String, fallbackIso: String): Long {
            val trimmed = raw.trim()
            if (trimmed.isNotEmpty()) {
                // Readwise `published_date` is sometimes epoch milliseconds or YYYY-MM-DD or ISO-8601
                trimmed.toLongOrNull()?.let { numeric ->
                    return if (numeric < 100_000_000_000L) numeric * 1000L else numeric
                }
                if (Regex("^\\d{4}-\\d{2}-\\d{2}$").matches(trimmed)) {
                    return FeedAndOpmlParser.parseTimestampMs("${trimmed}T00:00:00Z")
                }
                val parsed = FeedAndOpmlParser.parseTimestampMs(trimmed)
                if (parsed > 0L) return parsed
            }
            if (fallbackIso.isNotBlank()) {
                return FeedAndOpmlParser.parseTimestampMs(fallbackIso)
            }
            return System.currentTimeMillis()
        }

        private fun deriveHostLabel(url: String): String? {
            if (url.isBlank()) return null
            return runCatching {
                java.net.URI(url).host?.removePrefix("www.")?.takeIf { it.isNotBlank() }
            }.getOrNull()
        }
    }
}
