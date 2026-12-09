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
    val tags: List<String>,
    val publishedEpochMs: Long,
    val updatedAt: String,
    val isUnread: Boolean,
    val isStarred: Boolean
)

/**
 * Official Readwise API v2 + Readwise Reader API v3 Client:
 * - Maps Readwise Reader's exact sidebar hierarchy:
 *   `Library`: `Articles`, `Books`, `Emails`, `PDFs`, `Tweets`, `Videos`, `Podcasts`, `Tags`
 *   (each category divided into `Inbox`, `Later`, `Archive`, plus `Shortlist` when used)
 *   + `Feed` (RSS & Newsletters grouped by publisher `site_name`).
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
            if (richHtml.length >= 160 && !richHtml.startsWith("<!--rw-summary-->")) {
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
                throw ReadLaterHttpException(resp.code, "Readwise 保存失败 (HTTP ${resp.code})")
            }
            val bodyStr = resp.body?.string().orEmpty()
            return runCatching { JSONObject(bodyStr).optString("id") }.getOrDefault("")
        }
    }

    /**
     * Fetches Readwise Reader documents across all Library queues (`new`, `later`, `shortlist`,
     * `archive`) and `feed`, or incrementally via `updatedAfter`.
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
                maxPages = 5,
                into = byId
            )
        } else {
            // Full bootstrap across all Readwise queues (`Inbox`, `Later`, `Shortlist`, `Archive`, `Feed`)
            val plan = listOf(
                "new" to 3,
                "later" to 3,
                "shortlist" to 1,
                "archive" to 2,
                "feed" to 2
            )
            for ((loc, pages) in plan) {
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
     * Fetches standalone user tags from `GET https://readwise.io/api/v3/tags/` so all tags appear
     * under the `Tags` sidebar section.
     */
    fun fetchUserTags(rawToken: String): List<String> {
        val token = rawToken.trim()
        if (token.isBlank()) return emptyList()
        val tags = LinkedHashSet<String>()
        var cursor: String? = null
        var page = 0
        while (page < 2) {
            val urlBuilder = "$API_BASE/api/v3/tags/".toHttpUrl().newBuilder()
            if (!cursor.isNullOrBlank()) {
                urlBuilder.addQueryParameter("pageCursor", cursor)
            }
            val req = Request.Builder()
                .url(urlBuilder.build())
                .cacheControl(CacheControl.FORCE_NETWORK)
                .header("Authorization", "Token $token")
                .get()
                .build()
            val next = runCatching {
                executeWithRateLimitRetry(req).use { resp ->
                    if (!resp.isSuccessful) return@runCatching null
                    val obj = JSONObject(resp.body?.string().orEmpty())
                    val arr = obj.optJSONArray("results") ?: JSONArray()
                    for (i in 0 until arr.length()) {
                        val tObj = arr.optJSONObject(i) ?: continue
                        val name = jsonStringOrNull(tObj, "name") ?: jsonStringOrNull(tObj, "key")
                        if (!name.isNullOrBlank()) tags += name
                    }
                    jsonStringOrNull(obj, "nextPageCursor")
                }
            }.getOrNull()
            page++
            if (next.isNullOrBlank()) break
            cursor = next
        }
        return tags.toList()
    }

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

    /** Outcome of pushing queued read / star changes to Readwise Reader. */
    data class PendingPushResult(
        /** Pending-action row ids that reached Readwise (or no longer apply) and can be deleted. */
        val completedIds: List<Long>,
        /** Document id → Reader location it was moved to, so the local copy can follow at once. */
        val movedTo: Map<String, String>
    )

    /**
     * Pushes queued changes. [docQueues] maps each document id to its local queue title
     * ("Inbox", "Later", "Shortlist", "Archive", or "Feed" for the RSS feed stream); see
     * [buildDocumentUpdate] for what each change means on Readwise. Uses the bulk endpoint
     * (50 documents per request) and falls back to one request per document when it fails.
     */
    fun pushPendingActions(
        rawToken: String,
        actions: List<PendingSyncRecord>,
        docQueues: Map<String, String>,
        archiveFeedOnMarkRead: Boolean
    ): PendingPushResult {
        val token = rawToken.trim()
        if (token.isBlank() || actions.isEmpty()) return PendingPushResult(emptyList(), emptyMap())

        val completedIds = mutableListOf<Long>()
        val movedTo = LinkedHashMap<String, String>()
        val updates = ArrayList<Triple<String, JSONObject, List<Long>>>()
        for ((docId, docActions) in actions.groupBy { it.entryRemoteId }) {
            val payload = if (docId.isBlank()) {
                null
            } else {
                buildDocumentUpdate(
                    operations = docActions.map { it.operation },
                    localQueue = docQueues[docId] ?: "Inbox",
                    archiveFeedOnMarkRead = archiveFeedOnMarkRead
                )
            }
            if (payload == null) {
                completedIds += docActions.map { it.id }
            } else {
                updates += Triple(docId, payload, docActions.map { it.id })
            }
        }

        fun recordDone(docId: String, payload: JSONObject, ids: List<Long>) {
            completedIds += ids
            payload.optString("location").takeIf { it.isNotBlank() }?.let { movedTo[docId] = it }
        }

        for (chunk in updates.chunked(BULK_UPDATE_MAX)) {
            val okIds = bulkUpdate(token, chunk.map { (docId, payload, _) -> docId to payload })
            for ((docId, payload, ids) in chunk) {
                if (docId in okIds || updateSingleDocument(token, docId, payload)) {
                    recordDone(docId, payload, ids)
                }
            }
        }
        return PendingPushResult(completedIds, movedTo)
    }

    /** Returns the document ids Readwise confirmed; an empty set when the whole request failed. */
    private fun bulkUpdate(token: String, items: List<Pair<String, JSONObject>>): Set<String> {
        if (items.isEmpty()) return emptySet()
        val arr = JSONArray()
        for ((docId, payload) in items) {
            arr.put(JSONObject(payload.toString()).put("id", docId))
        }
        val req = Request.Builder()
            .url("$API_BASE/api/v3/bulk_update/")
            .header("Authorization", "Token $token")
            .patch(JSONObject().put("updates", arr).toString().toRequestBody(JSON_MEDIA))
            .build()
        return runCatching {
            executeWithRateLimitRetry(req).use { resp ->
                if (!resp.isSuccessful) return@use emptySet()
                val results = JSONObject(resp.body?.string().orEmpty()).optJSONArray("results")
                    ?: return@use emptySet()
                buildSet {
                    for (i in 0 until results.length()) {
                        val r = results.optJSONObject(i) ?: continue
                        if (r.optBoolean("success", false)) add(r.optString("id"))
                    }
                }
            }
        }.getOrDefault(emptySet())
    }

    private fun updateSingleDocument(token: String, docId: String, payload: JSONObject): Boolean {
        val req = Request.Builder()
            .url("$API_BASE/api/v3/update/$docId/")
            .header("Authorization", "Token $token")
            .patch(payload.toString().toRequestBody(JSON_MEDIA))
            .build()
        return runCatching {
            executeWithRateLimitRetry(req).use { resp ->
                // 404: the document is gone from Readwise, nothing left to update.
                resp.isSuccessful || resp.code == 404
            }
        }.getOrDefault(false)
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
        private const val BULK_UPDATE_MAX = 50

        /**
         * The Readwise update for one document's queued changes, applied in order.
         *
         * ReedFlow treats a Library document (Inbox / Later / Shortlist) as unread until it is
         * archived, so in the Library "read" means "done": MARK_READ moves it to Archive and
         * MARK_UNREAD moves it back to its queue (Later stays Later, otherwise Inbox). A document
         * in the RSS Feed stream is only marked seen / unseen, unless [archiveFeedOnMarkRead].
         * Returns null when nothing needs to be sent.
         */
        fun buildDocumentUpdate(
            operations: List<PendingSyncOperation>,
            localQueue: String,
            archiveFeedOnMarkRead: Boolean
        ): JSONObject? {
            val isFeedStream = localQueue.equals("Feed", ignoreCase = true)
            val restoreLocation = when {
                isFeedStream -> "feed"
                localQueue.equals("Later", ignoreCase = true) ||
                    localQueue.equals("Shortlist", ignoreCase = true) -> "later"
                else -> "new"
            }
            val archivesOnRead = !isFeedStream || archiveFeedOnMarkRead
            var seen: Boolean? = null
            var location: String? = null
            // Location before a MARK_READ of this same batch: undoing that read restores it, since
            // the archive never reached Readwise.
            var locationBeforeRead: String? = null
            var readInBatch = false
            for (op in operations) {
                when (op) {
                    PendingSyncOperation.MARK_READ -> {
                        seen = true
                        if (archivesOnRead) {
                            if (!readInBatch) locationBeforeRead = location
                            location = "archive"
                        }
                        readInBatch = true
                    }
                    PendingSyncOperation.MARK_UNREAD -> {
                        seen = false
                        if (archivesOnRead) {
                            location = if (readInBatch) locationBeforeRead else restoreLocation
                        }
                        readInBatch = false
                    }
                    PendingSyncOperation.STAR -> location = "shortlist"
                    PendingSyncOperation.UNSTAR -> if (location == null) location = "later"
                }
            }
            val payload = JSONObject()
            seen?.let { payload.put("seen", it) }
            location?.let { payload.put("location", it) }
            return payload.takeIf { it.length() > 0 }
        }
        const val STANDALONE_READWISE_VAULT_SLOT = "readwise_service_token"
        private val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()

        /**
         * Canonical Readwise Reader left-sidebar folders in exact visual order.
         */
        val CANONICAL_LIBRARY_CATEGORIES = listOf(
            "Articles",
            "Books",
            "Emails",
            "PDFs",
            "Tweets",
            "Videos",
            "Podcasts"
        )

        val CANONICAL_SIDEBAR_ORDER = CANONICAL_LIBRARY_CATEGORIES + listOf("Tags", "Feed")

        fun sidebarOrderIndex(folderTitle: String): Int {
            val idx = CANONICAL_SIDEBAR_ORDER.indexOf(folderTitle)
            return if (idx >= 0) idx else 999
        }

        fun mapCategoryToLibraryFolder(rawCategory: String): String = when (rawCategory.lowercase()) {
            "epub", "book", "books" -> "Books"
            "email", "emails", "newsletter" -> "Emails"
            "pdf", "pdfs" -> "PDFs"
            "tweet", "tweets" -> "Tweets"
            "video", "videos" -> "Videos"
            "podcast", "podcasts", "audio" -> "Podcasts"
            else -> "Articles"
        }

        fun mapLocationToQueueTitle(rawLocation: String): String = when (rawLocation.lowercase()) {
            "new" -> "Inbox"
            "later" -> "Later"
            "shortlist" -> "Shortlist"
            "archive" -> "Archive"
            "feed" -> "Feed"
            else -> "Inbox"
        }

        fun libraryQueueFeedRemoteKey(categoryFolder: String, queueTitle: String): String =
            "rw2:lib:${categoryFolder.lowercase()}:${queueTitle.lowercase()}"

        fun jsonStringOrNull(obj: JSONObject, key: String): String? {
            if (!obj.has(key) || obj.isNull(key)) return null
            return obj.optString(key).trim().takeIf { it.isNotEmpty() && it != "null" }
        }

        fun extractTagNames(obj: JSONObject): List<String> {
            if (!obj.has("tags") || obj.isNull("tags")) return emptyList()
            val out = LinkedHashSet<String>()
            obj.optJSONObject("tags")?.let { tagsObj ->
                val keys = tagsObj.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    val entryObj = tagsObj.optJSONObject(k)
                    val tagName = if (entryObj != null) {
                        jsonStringOrNull(entryObj, "name") ?: k
                    } else {
                        jsonStringOrNull(tagsObj, k) ?: k
                    }
                    if (tagName.isNotBlank() && tagName != "null") out += tagName
                }
            }
            obj.optJSONArray("tags")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val elemObj = arr.optJSONObject(i)
                    val tagName = if (elemObj != null) {
                        jsonStringOrNull(elemObj, "name")
                    } else {
                        arr.optString(i).takeIf { it.isNotBlank() && it != "null" }
                    }
                    if (!tagName.isNullOrBlank()) out += tagName
                }
            }
            return out.toList()
        }

        /**
         * Parses a Readwise Reader API v3 document JSON object:
         * - `Feed` documents (`location == "feed"` or `category == "rss"` when in feed) go into
         *   the `Feed` folder grouped by `site_name`.
         * - All `Library` documents go into their exact sidebar category folder (`Articles`,
         *   `Books`, `Emails`, `PDFs`, `Tweets`, `Videos`, `Podcasts`) with sub-queues
         *   `Inbox`, `Later`, `Archive` (and `Shortlist`).
         * - In Readwise `Library`, items in `Inbox` / `Later` / `Shortlist` are active to-read items
         *   (`isUnread = true`, even if previewed once before), while `Archive` items are `isUnread = false`.
         *   In Readwise `Feed`, unseen items (`first_opened_at == null`) are `isUnread = true`.
         */
        fun parseDocumentJson(obj: JSONObject): ReadwiseRemoteDocument? {
            val id = jsonStringOrNull(obj, "id") ?: return null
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

            val isFeedStream = location == "feed"
            val folderTitle: String
            val feedTitle: String
            val feedRemoteKey: String

            if (isFeedStream) {
                folderTitle = "Feed"
                feedTitle = rawSite.ifBlank { "RSS Feed" }
                feedRemoteKey = "rw2:feed:${feedTitle.lowercase()}"
            } else {
                folderTitle = mapCategoryToLibraryFolder(category)
                feedTitle = mapLocationToQueueTitle(location)
                feedRemoteKey = libraryQueueFeedRemoteKey(folderTitle, feedTitle)
            }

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

            val tags = extractTagNames(obj)

            val publishedRaw = jsonStringOrNull(obj, "published_date")
                ?: jsonStringOrNull(obj, "created_at")
                ?: ""
            val updatedAt = jsonStringOrNull(obj, "updated_at")
                ?: jsonStringOrNull(obj, "created_at")
                ?: publishedRaw
            val publishedMs = parseFlexibleDateMs(publishedRaw, fallbackIso = updatedAt)

            val firstOpened = jsonStringOrNull(obj, "first_opened_at")
            val isUnread = if (isFeedStream) {
                firstOpened.isNullOrBlank()
            } else {
                // In Readwise Library, Inbox (`new`), Later (`later`), and Shortlist (`shortlist`)
                // are active unarchived reading-queue items; `archive` is completed/read.
                location != "archive"
            }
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
                tags = tags,
                publishedEpochMs = publishedMs,
                updatedAt = updatedAt,
                isUnread = isUnread,
                isStarred = isStarred
            )
        }

        private fun parseFlexibleDateMs(raw: String, fallbackIso: String): Long {
            val trimmed = raw.trim()
            if (trimmed.isNotEmpty()) {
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
