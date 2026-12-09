package app.huashan.reedflow.sync

import app.huashan.reedflow.data.PendingSyncRecord
import app.huashan.reedflow.engine.FeedAndOpmlParser
import app.huashan.reedflow.engine.HtmlArticleParser
import app.huashan.reedflow.model.MinifluxAuthMode
import app.huashan.reedflow.model.PendingSyncOperation
import okhttp3.CacheControl
import okhttp3.Credentials
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.URI
import java.util.Base64
import java.util.concurrent.Callable
import java.util.concurrent.Executors

data class MinifluxRemoteFeed(
    val remoteId: String,
    val folderTitle: String,
    val title: String,
    val feedUrl: String,
    val siteUrl: String,
    val iconUrl: String,
    val serverUnreadCount: Int = -1
)

data class MinifluxRemoteEntry(
    val remoteId: String,
    val feedRemoteId: String,
    val title: String,
    val author: String,
    val articleUrl: String,
    val summary: String,
    val contentHtml: String,
    val thumbnailUrl: String?,
    val publishedEpochMs: Long,
    val changedAt: String,
    val isUnread: Boolean,
    val isStarred: Boolean
)

data class MinifluxSyncSnapshot(
    val feeds: List<MinifluxRemoteFeed>,
    val entries: List<MinifluxRemoteEntry>,
    val authoritativeUnreadIds: Set<String>,
    val completeUnreadSnapshot: Boolean
)

class MinifluxSyncClient(
    private val httpClient: OkHttpClient,
    private val iconCacheDir: File? = null
) {

    fun normalizeBaseUrl(rawUrl: String): String {
        var clean = rawUrl.trim().trimEnd('/')
        if (!clean.startsWith("http://") && !clean.startsWith("https://")) {
            clean = "https://$clean"
        }
        if (clean.endsWith("/v1")) {
            clean = clean.removeSuffix("/v1")
        }
        return clean
    }

    fun verifyMe(
        serverUrl: String,
        authMode: MinifluxAuthMode,
        username: String,
        credentialValue: String
    ): String {
        val base = normalizeBaseUrl(serverUrl)
        val req = authorizedBuilder("$base/v1/me", authMode, username, credentialValue)
            .get()
            .build()
        httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) {
                error("Miniflux HTTP ${resp.code}: check Server URL or API Key")
            }
            val body = resp.body?.string().orEmpty()
            val obj = JSONObject(body)
            return obj.optString("username").ifBlank { "miniflux" }
        }
    }

    fun syncSnapshot(
        serverUrl: String,
        authMode: MinifluxAuthMode,
        username: String,
        credentialValue: String
    ): MinifluxSyncSnapshot {
        val base = normalizeBaseUrl(serverUrl)
        val unreadCounters = fetchFeedUnreadCounters(base, authMode, username, credentialValue)
        val feeds = fetchFeeds(base, authMode, username, credentialValue, unreadCounters)

        val entriesById = linkedMapOf<String, MinifluxRemoteEntry>()
        val unreadIds = mutableSetOf<String>()
        var offset = 0
        val pageSize = 250
        var totalUnread = 0
        var fetchedAllUnread = true

        while (offset < 2500) {
            val pageObj = getJsonObject(
                url = "$base/v1/entries?status=unread&order=published_at&direction=desc&limit=$pageSize&offset=$offset",
                authMode = authMode,
                username = username,
                credentialValue = credentialValue
            )
            totalUnread = pageObj.optInt("total", 0)
            val arr = pageObj.optJSONArray("entries") ?: JSONArray()
            if (arr.length() == 0) break
            for (i in 0 until arr.length()) {
                val parsed = parseEntryJson(arr.getJSONObject(i))
                entriesById[parsed.remoteId] = parsed
                unreadIds += parsed.remoteId
            }
            offset += arr.length()
            if (offset >= totalUnread) break
        }
        if (totalUnread > 2500) {
            fetchedAllUnread = false
        }

        // Fetch starred entries
        val starredObj = getJsonObject(
            url = "$base/v1/entries?starred=true&order=published_at&direction=desc&limit=200",
            authMode = authMode,
            username = username,
            credentialValue = credentialValue
        )
        val starredArr = starredObj.optJSONArray("entries") ?: JSONArray()
        for (i in 0 until starredArr.length()) {
            val parsed = parseEntryJson(starredArr.getJSONObject(i))
            entriesById[parsed.remoteId] = parsed
            if (parsed.isUnread) unreadIds += parsed.remoteId
        }

        // Fetch recently updated read entries (ordered by changed_at so crawler full-text updates refresh!)
        val recentReadObj = getJsonObject(
            url = "$base/v1/entries?status=read&order=changed_at&direction=desc&limit=100",
            authMode = authMode,
            username = username,
            credentialValue = credentialValue
        )
        val recentReadArr = recentReadObj.optJSONArray("entries") ?: JSONArray()
        for (i in 0 until recentReadArr.length()) {
            val parsed = parseEntryJson(recentReadArr.getJSONObject(i))
            if (!entriesById.containsKey(parsed.remoteId)) {
                entriesById[parsed.remoteId] = parsed
            }
        }

        return MinifluxSyncSnapshot(
            feeds = feeds,
            entries = entriesById.values.toList(),
            authoritativeUnreadIds = unreadIds,
            completeUnreadSnapshot = fetchedAllUnread
        )
    }

    fun pushPendingActions(
        serverUrl: String,
        authMode: MinifluxAuthMode,
        username: String,
        credentialValue: String,
        actions: List<PendingSyncRecord>
    ): List<Long> {
        if (actions.isEmpty()) return emptyList()
        val base = normalizeBaseUrl(serverUrl)
        val completedRecordIds = mutableListOf<Long>()

        val markReadPairs = actions.filter { it.operation == PendingSyncOperation.MARK_READ }
        val markUnreadPairs = actions.filter { it.operation == PendingSyncOperation.MARK_UNREAD }

        if (markReadPairs.isNotEmpty()) {
            if (updateEntryStatuses(base, authMode, username, credentialValue, markReadPairs.mapNotNull { it.entryRemoteId.toLongOrNull() }, "read")) {
                completedRecordIds += markReadPairs.map { it.id }
            }
        }
        if (markUnreadPairs.isNotEmpty()) {
            if (updateEntryStatuses(base, authMode, username, credentialValue, markUnreadPairs.mapNotNull { it.entryRemoteId.toLongOrNull() }, "unread")) {
                completedRecordIds += markUnreadPairs.map { it.id }
            }
        }

        // Star / Unstar: Miniflux uses PUT /v1/entries/{id}/bookmark (toggle), so verify current bookmark state first
        val starActions = actions.filter {
            it.operation == PendingSyncOperation.STAR || it.operation == PendingSyncOperation.UNSTAR
        }
        for (act in starActions) {
            val numericId = act.entryRemoteId.toLongOrNull()
            if (numericId == null) {
                completedRecordIds += act.id
                continue
            }
            val ok = runCatching {
                val entryJson = getJsonObject(
                    url = "$base/v1/entries/$numericId",
                    authMode = authMode,
                    username = username,
                    credentialValue = credentialValue
                )
                val currentlyStarred = entryJson.optBoolean("starred", false)
                val desiredStarred = act.operation == PendingSyncOperation.STAR
                if (currentlyStarred != desiredStarred) {
                    val req = authorizedBuilder("$base/v1/entries/$numericId/bookmark", authMode, username, credentialValue)
                        .put("".toRequestBody(JSON_MEDIA))
                        .build()
                    httpClient.newCall(req).execute().use { it.isSuccessful }
                } else {
                    true
                }
            }.getOrDefault(false)

            if (ok) completedRecordIds += act.id
        }

        return completedRecordIds
    }

    /**
     * Triggers Miniflux server-side Readability crawler via PUT /v1/entries/{id}/fetch-content.
     */
    fun fetchOriginalContentFromServer(
        serverUrl: String,
        authMode: MinifluxAuthMode,
        username: String,
        credentialValue: String,
        entryRemoteId: String
    ): String? {
        val base = normalizeBaseUrl(serverUrl)
        val numericId = entryRemoteId.toLongOrNull() ?: return null
        val req = authorizedBuilder("$base/v1/entries/$numericId/fetch-content", authMode, username, credentialValue)
            .put("".toRequestBody(JSON_MEDIA))
            .build()
        httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return null
            val body = resp.body?.string().orEmpty()
            return JSONObject(body).optString("content").takeIf { it.isNotBlank() }
        }
    }

    fun createSubscription(
        serverUrl: String,
        authMode: MinifluxAuthMode,
        username: String,
        credentialValue: String,
        feedUrl: String,
        folderTitle: String
    ): Long? {
        val base = normalizeBaseUrl(serverUrl)
        val categoryId = resolveOrCreateCategoryId(base, authMode, username, credentialValue, folderTitle)
        val payload = JSONObject().apply {
            put("feed_url", feedUrl)
            if (categoryId != null) put("category_id", categoryId)
        }
        val req = authorizedBuilder("$base/v1/feeds", authMode, username, credentialValue)
            .post(payload.toString().toRequestBody(JSON_MEDIA))
            .build()
        httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) error("Miniflux subscribe failed (HTTP ${resp.code})")
            val body = resp.body?.string().orEmpty()
            return JSONObject(body).optLong("feed_id").takeIf { it > 0L }
        }
    }

    private fun resolveOrCreateCategoryId(
        base: String,
        authMode: MinifluxAuthMode,
        username: String,
        credentialValue: String,
        folderTitle: String
    ): Long? {
        val cleanTitle = folderTitle.trim().ifBlank { return null }
        val catsReq = authorizedBuilder("$base/v1/categories", authMode, username, credentialValue).get().build()
        httpClient.newCall(catsReq).execute().use { resp ->
            if (resp.isSuccessful) {
                val arr = JSONArray(resp.body?.string().orEmpty())
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    if (obj.optString("title").equals(cleanTitle, ignoreCase = true)) {
                        return obj.optLong("id")
                    }
                }
            }
        }
        val createReq = authorizedBuilder("$base/v1/categories", authMode, username, credentialValue)
            .post(JSONObject().put("title", cleanTitle).toString().toRequestBody(JSON_MEDIA))
            .build()
        return httpClient.newCall(createReq).execute().use { resp ->
            if (resp.isSuccessful) JSONObject(resp.body?.string().orEmpty()).optLong("id") else null
        }
    }

    private fun updateEntryStatuses(
        base: String,
        authMode: MinifluxAuthMode,
        username: String,
        credentialValue: String,
        ids: List<Long>,
        status: String
    ): Boolean {
        if (ids.isEmpty()) return true
        val payload = JSONObject().apply {
            put("entry_ids", JSONArray(ids))
            put("status", status)
        }
        val req = authorizedBuilder("$base/v1/entries", authMode, username, credentialValue)
            .put(payload.toString().toRequestBody(JSON_MEDIA))
            .build()
        return runCatching {
            httpClient.newCall(req).execute().use { it.isSuccessful }
        }.getOrDefault(false)
    }

    fun fetchFeedUnreadEntries(
        serverUrl: String,
        authMode: MinifluxAuthMode,
        username: String,
        credentialValue: String,
        feedRemoteId: String,
        limit: Int = 200,
        oldestFirst: Boolean = false
    ): List<MinifluxRemoteEntry> {
        val base = normalizeBaseUrl(serverUrl)
        val numericId = feedRemoteId.toLongOrNull() ?: return emptyList()
        val dir = if (oldestFirst) "asc" else "desc"
        val pageObj = getJsonObject(
            url = "$base/v1/feeds/$numericId/entries?status=unread&order=published_at&direction=$dir&limit=$limit",
            authMode = authMode,
            username = username,
            credentialValue = credentialValue
        )
        val arr = pageObj.optJSONArray("entries") ?: JSONArray()
        val out = ArrayList<MinifluxRemoteEntry>(arr.length())
        for (i in 0 until arr.length()) {
            out += parseEntryJson(arr.getJSONObject(i))
        }
        return out
    }

    data class FeedUnreadDownload(
        /** Remote ids of every unread entry received. Bodies are handed to `onPage` and not kept. */
        val remoteIds: Set<String>,
        /** True when every unread entry the server reported for the feed was downloaded. */
        val complete: Boolean,
        /** Server-reported unread total for the feed at the end of the download. */
        val serverTotal: Int = -1
    )

    /**
     * Pages through `/v1/feeds/{id}/entries?status=unread` until the feed's whole unread set (up to
     * [maxEntries]) is local. [onPage] is called after each page so the UI can fill in progressively.
     */
    fun fetchAllFeedUnreadEntries(
        serverUrl: String,
        authMode: MinifluxAuthMode,
        username: String,
        credentialValue: String,
        feedRemoteId: String,
        maxEntries: Int,
        oldestFirst: Boolean = false,
        pageSize: Int = 250,
        onPage: (List<MinifluxRemoteEntry>) -> Unit = {}
    ): FeedUnreadDownload {
        val base = normalizeBaseUrl(serverUrl)
        val numericId = feedRemoteId.toLongOrNull() ?: return FeedUnreadDownload(emptySet(), false)
        val dir = if (oldestFirst) "asc" else "desc"
        // Only ids are kept across pages: up to 3,000 full HTML bodies would be a real memory risk.
        val seenIds = HashSet<String>()
        var offset = 0
        var firstTotal = -1
        var lastTotal = -1
        while (offset < maxEntries) {
            val pageObj = getJsonObject(
                url = "$base/v1/feeds/$numericId/entries?status=unread&order=published_at&direction=$dir&limit=$pageSize&offset=$offset",
                authMode = authMode,
                username = username,
                credentialValue = credentialValue
            )
            lastTotal = pageObj.optInt("total", 0)
            if (firstTotal < 0) firstTotal = lastTotal
            val arr = pageObj.optJSONArray("entries") ?: JSONArray()
            if (arr.length() == 0) break
            val page = ArrayList<MinifluxRemoteEntry>(arr.length())
            for (i in 0 until arr.length()) {
                val parsed = parseEntryJson(arr.getJSONObject(i))
                page += parsed
                seenIds += parsed.remoteId
            }
            onPage(page)
            offset += arr.length()
            if (offset >= lastTotal) break
        }
        // If the unread set changed while paging (read on another device), offsets may have shifted;
        // only call the download complete when the totals stayed stable and every entry arrived.
        val complete = firstTotal >= 0 && firstTotal == lastTotal && seenIds.size >= lastTotal
        return FeedUnreadDownload(seenIds, complete, lastTotal)
    }

    fun markFeedAllReadOnServer(
        serverUrl: String,
        authMode: MinifluxAuthMode,
        username: String,
        credentialValue: String,
        feedRemoteId: String
    ): Boolean {
        val base = normalizeBaseUrl(serverUrl)
        val numericId = feedRemoteId.toLongOrNull() ?: return false
        val req = authorizedBuilder("$base/v1/feeds/$numericId/mark-all-as-read", authMode, username, credentialValue)
            .put("".toRequestBody(JSON_MEDIA))
            .build()
        return runCatching {
            httpClient.newCall(req).execute().use { it.isSuccessful }
        }.getOrDefault(false)
    }

    private fun fetchFeedUnreadCounters(
        base: String,
        authMode: MinifluxAuthMode,
        username: String,
        credentialValue: String
    ): Map<String, Int> {
        return runCatching {
            val obj = getJsonObject("$base/v1/feeds/counters", authMode, username, credentialValue)
            parseUnreadCountersJson(obj)
        }.getOrDefault(emptyMap())
    }

    private fun fetchFeeds(
        base: String,
        authMode: MinifluxAuthMode,
        username: String,
        credentialValue: String,
        unreadCounters: Map<String, Int> = emptyMap()
    ): List<MinifluxRemoteFeed> {
        val req = authorizedBuilder("$base/v1/feeds", authMode, username, credentialValue).get().build()
        val rawEntries = mutableListOf<Pair<MinifluxRemoteFeed, Long>>()
        httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) error("Miniflux feeds HTTP ${resp.code}")
            val arr = JSONArray(resp.body?.string().orEmpty())
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                val id = obj.optLong("id").toString()
                val siteUrl = obj.optString("site_url")
                val feedUrl = obj.optString("feed_url")
                val catTitle = obj.optJSONObject("category")?.optString("title").orEmpty()
                    .ifBlank { "Subscriptions" }
                val iconId = obj.optJSONObject("icon")?.optLong("icon_id", 0L) ?: 0L
                val originFavicon = deriveOriginFaviconUrl(siteUrl.ifBlank { feedUrl })
                val exactUnread = unreadCounters[id] ?: 0
                val feed = MinifluxRemoteFeed(
                    remoteId = id,
                    folderTitle = catTitle,
                    title = obj.optString("title").ifBlank { feedUrl },
                    feedUrl = feedUrl,
                    siteUrl = siteUrl,
                    iconUrl = originFavicon,
                    serverUnreadCount = exactUnread
                )
                rawEntries += feed to iconId
            }
        }

        val dir = iconCacheDir?.apply { mkdirs() } ?: return rawEntries.map { it.first }
        val pool = Executors.newFixedThreadPool(4)
        return try {
            val tasks = rawEntries.map { (feed, iconId) ->
                Callable {
                    if (iconId > 0L) {
                        val cachedUri = resolveOrFetchMinifluxIcon(
                            dir = dir,
                            base = base,
                            feedId = feed.remoteId,
                            iconId = iconId,
                            authMode = authMode,
                            username = username,
                            credentialValue = credentialValue
                        )
                        if (!cachedUri.isNullOrBlank()) feed.copy(iconUrl = cachedUri) else feed
                    } else {
                        feed
                    }
                }
            }
            pool.invokeAll(tasks).map { it.get() }
        } finally {
            pool.shutdown()
        }
    }

    private fun resolveOrFetchMinifluxIcon(
        dir: File,
        base: String,
        feedId: String,
        iconId: Long,
        authMode: MinifluxAuthMode,
        username: String,
        credentialValue: String
    ): String? {
        val target = File(dir, "mf_icon_$iconId.bin")
        if (target.isFile && target.length() > 16L) {
            return target.toURI().toString()
        }
        val svgMarker = File(dir, "mf_icon_${iconId}.svg_skip")
        if (svgMarker.isFile) return null

        return runCatching {
            val req = authorizedBuilder("$base/v1/feeds/$feedId/icon", authMode, username, credentialValue)
                .get()
                .build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val obj = JSONObject(resp.body?.string().orEmpty())
                val rawData = obj.optString("data")
                val mimeType = obj.optString("mime_type")
                val bytes = decodeMinifluxIconPayload(rawData, mimeType)
                if (bytes == null) {
                    if (mimeType.contains("svg", ignoreCase = true) || rawData.contains("image/svg", ignoreCase = true)) {
                        runCatching { svgMarker.writeText("svg") }
                    }
                    return@use null
                }
                val tmp = File(dir, "mf_icon_${iconId}.tmp")
                tmp.writeBytes(bytes)
                if (!tmp.renameTo(target)) {
                    tmp.copyTo(target, overwrite = true)
                    tmp.delete()
                }
                target.toURI().toString()
            }
        }.getOrNull()
    }

    private fun getJsonObject(
        url: String,
        authMode: MinifluxAuthMode,
        username: String,
        credentialValue: String
    ): JSONObject {
        val req = authorizedBuilder(url, authMode, username, credentialValue).get().build()
        httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) error("Miniflux entries HTTP ${resp.code}")
            return JSONObject(resp.body?.string().orEmpty())
        }
    }

    private fun authorizedBuilder(
        url: String,
        authMode: MinifluxAuthMode,
        username: String,
        credentialValue: String
    ): Request.Builder {
        val b = Request.Builder()
            .url(url)
            .cacheControl(CacheControl.FORCE_NETWORK)
            .header("Cache-Control", "no-cache")
            .header("User-Agent", "ReedFlow/1.0 (Android)")
            .header("Accept", "application/json")
        return when (authMode) {
            MinifluxAuthMode.API_TOKEN -> b.header("X-Auth-Token", credentialValue.trim())
            MinifluxAuthMode.BASIC_CREDENTIAL -> b.header(
                "Authorization",
                Credentials.basic(username.trim(), credentialValue)
            )
        }
    }

    companion object {
        private val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()

        fun parseEntryJson(obj: JSONObject): MinifluxRemoteEntry {
            val id = obj.optLong("id").toString()
            val feedId = obj.optLong("feed_id").toString()
            val url = obj.optString("url")
            val html = obj.optString("content")
            val summary = HtmlArticleParser.plainTextSummary(html)
            val publishedRaw = obj.optString("published_at")
            val changedRaw = obj.optString("changed_at").ifBlank { publishedRaw }

            var enclosureImage: String? = null
            val enclosures = obj.optJSONArray("enclosures")
            if (enclosures != null) {
                for (i in 0 until enclosures.length()) {
                    val enc = enclosures.optJSONObject(i) ?: continue
                    val mime = enc.optString("mime_type")
                    val encUrl = enc.optString("url")
                    if (mime.startsWith("image/") && encUrl.isNotBlank()) {
                        enclosureImage = encUrl
                        break
                    }
                }
            }
            val thumb = enclosureImage ?: HtmlArticleParser.extractFirstImageUrl(html, url)

            return MinifluxRemoteEntry(
                remoteId = id,
                feedRemoteId = feedId,
                title = HtmlArticleParser.decodeEntities(obj.optString("title")).ifBlank { "Untitled" },
                author = obj.optString("author"),
                articleUrl = url,
                summary = summary,
                contentHtml = html.ifBlank { "<p>$summary</p>" },
                thumbnailUrl = thumb,
                publishedEpochMs = FeedAndOpmlParser.parseTimestampMs(publishedRaw),
                changedAt = changedRaw,
                isUnread = obj.optString("status", "unread") == "unread",
                isStarred = obj.optBoolean("starred", false)
            )
        }

        fun parseUnreadCountersJson(countersObj: JSONObject): Map<String, Int> {
            val unreads = countersObj.optJSONObject("unreads") ?: return emptyMap()
            val out = mutableMapOf<String, Int>()
            val keys = unreads.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                out[k] = unreads.optInt(k, 0).coerceAtLeast(0)
            }
            return out
        }

        fun deriveOriginFaviconUrl(siteOrFeedUrl: String): String {
            if (siteOrFeedUrl.isBlank()) return ""
            return runCatching {
                val uri = URI(siteOrFeedUrl)
                val host = uri.host ?: return ""
                val scheme = uri.scheme ?: "https"
                "$scheme://$host/favicon.ico"
            }.getOrDefault("")
        }

        /**
         * Decodes Miniflux `/v1/feeds/{id}/icon` `data` string (`image/png;base64,iVBOR...`).
         * Returns null for SVG XML payloads since Android BitmapFactory only decodes raster formats.
         */
        fun decodeMinifluxIconPayload(rawData: String, mimeType: String = ""): ByteArray? {
            if (rawData.isBlank()) return null
            if (mimeType.contains("svg", ignoreCase = true) || rawData.startsWith("image/svg", ignoreCase = true)) {
                return null
            }
            val b64 = rawData.substringAfter("base64,", rawData).trim()
            if (b64.isEmpty()) return null
            val bytes = runCatching { Base64.getMimeDecoder().decode(b64) }.getOrNull() ?: return null
            if (bytes.size < 16) return null
            // Reject raw XML/SVG text disguised under generic mime types
            val headAscii = String(bytes, 0, minOf(bytes.size, 32), Charsets.ISO_8859_1).trimStart()
            if (headAscii.startsWith("<svg", ignoreCase = true) || headAscii.startsWith("<?xml", ignoreCase = true)) {
                return null
            }
            return bytes
        }
    }
}
