package app.huashan.reedflow.ui

import android.app.Application
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.font.FontFamily
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.huashan.reedflow.BuildConfig
import app.huashan.reedflow.data.CredentialVault
import app.huashan.reedflow.data.PreferencesStore
import app.huashan.reedflow.data.ReedFlowDatabase
import app.huashan.reedflow.data.TimelineQuery
import app.huashan.reedflow.engine.FeedAndOpmlParser
import app.huashan.reedflow.model.AccountProvider
import app.huashan.reedflow.model.ArticleItem
import app.huashan.reedflow.model.ArticleSortOrder
import app.huashan.reedflow.model.DirectoryFeedRow
import app.huashan.reedflow.model.DiscoveredFeedCandidate
import app.huashan.reedflow.model.FeedFilter
import app.huashan.reedflow.model.FeedSubscription
import app.huashan.reedflow.model.FolderGroup
import app.huashan.reedflow.model.MinifluxAuthMode
import app.huashan.reedflow.model.ReaderPreferences
import app.huashan.reedflow.model.SwipeAction
import app.huashan.reedflow.model.SyncAccount
import app.huashan.reedflow.model.TimelineScope
import app.huashan.reedflow.sync.AppSelfUpdater
import app.huashan.reedflow.sync.CloudAndLocalSyncCoordinator
import app.huashan.reedflow.sync.GithubReleaseUpdate
import app.huashan.reedflow.sync.MinifluxSyncClient
import app.huashan.reedflow.sync.PeriodicFeedSyncWorker
import app.huashan.reedflow.sync.ReadwiseSyncClient
import app.huashan.reedflow.sync.SelfUpdateStatus
import app.huashan.reedflow.ui.theme.AppearanceMode
import app.huashan.reedflow.ui.theme.BuiltInSourceHanSansFontFamily
import app.huashan.reedflow.ui.theme.FontDownloadStatus
import app.huashan.reedflow.ui.theme.ReaderFontChoice
import app.huashan.reedflow.ui.theme.ReaderFontScript
import app.huashan.reedflow.ui.theme.ReaderFontManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.retryWhen
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okhttp3.Cache
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Call
import okhttp3.Callback
import okhttp3.Dispatcher
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.net.URI
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Base64
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import app.huashan.reedflow.sync.ReadLaterClient
import app.huashan.reedflow.sync.ReadLaterService
import app.huashan.reedflow.sync.ReadLaterServiceState
import app.huashan.reedflow.sync.ReadLaterStore
import app.huashan.reedflow.sync.ReadLaterOutbox
import app.huashan.reedflow.sync.ReadLaterOutboxWorker
import app.huashan.reedflow.sync.ReadLaterOutcome
import app.huashan.reedflow.sync.ReadLaterSender
import app.huashan.reedflow.sync.isWebUrl

sealed interface ReedFlowRoute {
    data object AccountsHub : ReedFlowRoute
    data object Subscriptions : ReedFlowRoute
    data class Timeline(val scope: TimelineScope) : ReedFlowRoute
    data class Reader(val articleId: Long, val returnScope: TimelineScope) : ReedFlowRoute
    data class AddAndAccounts(val servicesOnlyMode: Boolean = false) : ReedFlowRoute
    data class ConnectMiniflux(val editAccountId: Long? = null) : ReedFlowRoute
    data object SettingsAndSync : ReedFlowRoute
    data object PrivacyAndLicenses : ReedFlowRoute
}

data class AccountHubSummary(
    val account: SyncAccount,
    val displayTitle: String,
    val unreadCount: Int,
    val starredCount: Int,
    val totalCount: Int
)

data class ReedFlowUiState(
    val route: ReedFlowRoute = ReedFlowRoute.Subscriptions,
    val activeAccountId: Long? = null,
    val isReadwiseAccountActive: Boolean = false,
    val readwiseInboxCount: Int = 0,
    val readwiseLaterCount: Int = 0,
    /** Null in Unread mode: Archive holds read items, so an "unread" number would mislead. */
    val readwiseArchiveCount: Int? = null,
    val accountSummaries: List<AccountHubSummary> = emptyList(),
    val bottomFilter: FeedFilter = FeedFilter.UNREAD,
    val accounts: List<SyncAccount> = emptyList(),
    val feeds: List<FeedSubscription> = emptyList(),
    val folderGroups: List<FolderGroup> = emptyList(),
    val expandedFolders: Set<String> = emptySet(),
    val sessionReadArticleIds: Set<Long> = emptySet(),
    /** Scope whose rows are in [timelineArticles] (kept while the timeline slides away). */
    val timelineScope: TimelineScope? = null,
    /** Current page of the timeline, already scoped, filtered, searched and sorted in SQLite. */
    val timelineArticles: List<ArticleItem> = emptyList(),
    /** Rows matching the timeline without the page limit (drives "load more"). */
    val timelineMatchCount: Int = 0,
    /** Authoritative unread count of the timeline scope (server counters included). */
    val timelineUnreadCount: Int = 0,
    /** True while unread entries the server knows about are being downloaded for this scope. */
    val isHydratingTimeline: Boolean = false,
    val timelineHydrationFailed: Boolean = false,
    val hydratedReaderArticles: Map<Long, ArticleItem> = emptyMap(),
    val totalUnreadCount: Int = 0,
    val totalStarredCount: Int = 0,
    val totalItemCount: Int = 0,
    val preferences: ReaderPreferences = ReaderPreferences(),
    val fontStatus: FontDownloadStatus = FontDownloadStatus(),
    val activeReaderFontFamily: FontFamily = BuiltInSourceHanSansFontFamily,
    val isSyncing: Boolean = false,
    val isDiscoveringFeed: Boolean = false,
    val discoveredCandidate: DiscoveredFeedCandidate? = null,
    val isConnectingAccount: Boolean = false,
    val isExtractingFullText: Boolean = false,
    val searchQuery: String = "",
    val isSearchActive: Boolean = false,
    val statusMessage: String? = null,
    val cacheSizeLabel: String = "0.0 MB",
    val selfUpdateEnabled: Boolean = BuildConfig.ENABLE_SELF_UPDATE,
    val hasGithubUpdateToken: Boolean = false,
    val hasReadwiseToken: Boolean = false,
    val selfUpdateStatus: SelfUpdateStatus = SelfUpdateStatus.Idle
)

data class CachedLoadedImage(
    val imageBitmap: ImageBitmap,
    val width: Int,
    val height: Int,
    val byteSize: Int
)

class RemoteBitmapLoader(private val httpClient: OkHttpClient) {
    private data class RawHttpOutcome(val statusCode: Int, val bytes: ByteArray?)

    private val memoryCache = object : LruCache<String, CachedLoadedImage>(28 * 1024 * 1024) {
        override fun sizeOf(key: String, value: CachedLoadedImage): Int =
            value.byteSize.coerceAtLeast(1024)
    }

    private val failedUrls = ConcurrentHashMap<String, Long>()
    private val decodeSemaphore = Semaphore(4)

    fun peekImage(url: String, maxDimPx: Int): CachedLoadedImage? {
        if (url.isBlank()) return null
        return memoryCache.get("$maxDimPx:$url")
    }

    fun isKnownFailed(url: String): Boolean {
        if (url.isBlank()) return true
        val ts = failedUrls[url] ?: return false
        if (System.currentTimeMillis() - ts < FAILURE_TTL_MS) {
            return true
        }
        failedUrls.remove(url)
        return false
    }

    fun resetTransientFailures() {
        failedUrls.clear()
    }

    fun clearMemoryCache() {
        memoryCache.evictAll()
        failedUrls.clear()
    }

    /**
     * Never throws except for cancellation: a bad image (malformed URL, odd bytes, out of memory)
     * only fails that image. These calls run in composition effects, where an exception would
     * close the whole app.
     */
    suspend fun loadImage(
        url: String,
        maxDimPx: Int,
        allowRgb565: Boolean = false
    ): CachedLoadedImage? = try {
        loadImageUnchecked(url, maxDimPx, allowRgb565)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Throwable) {
        failedUrls[url] = System.currentTimeMillis()
        null
    }

    private suspend fun loadImageUnchecked(
        url: String,
        maxDimPx: Int,
        allowRgb565: Boolean
    ): CachedLoadedImage? {
        if (url.isBlank() || isKnownFailed(url)) return null
        val cacheKey = "$maxDimPx:$url"
        memoryCache.get(cacheKey)?.let { return it }

        val maxBytes = if (maxDimPx <= 360) MAX_THUMBNAIL_BYTES else MAX_FULL_IMAGE_BYTES
        val bytes: ByteArray? = withContext(Dispatchers.IO) {
            when {
                url.startsWith("file:") -> runCatching {
                    val f = File(URI(url))
                    if (f.isFile && f.length() in 1..maxBytes.toLong()) f.readBytes() else null
                }.getOrNull()
                url.startsWith("data:") -> runCatching {
                    val b64 = url.substringAfter("base64,", "").trim()
                    if (b64.isNotEmpty() && b64.length <= maxBytes * 2) {
                        Base64.getMimeDecoder().decode(b64)
                    } else {
                        null
                    }
                }.getOrNull()
                else -> fetchHttpImageBytesCancellable(url, maxBytes)
            }
        }

        if (bytes == null || bytes.isEmpty()) {
            // Only record negative cache if coroutine was NOT cancelled mid-scroll
            failedUrls[url] = System.currentTimeMillis()
            return null
        }

        val decoded = withContext(Dispatchers.Default) {
            decodeSemaphore.withPermit {
                runCatching {
                    decodeBitmapOrEmbeddedIcoFrame(bytes, maxDimPx, allowRgb565)?.let { bmp ->
                        CachedLoadedImage(
                            imageBitmap = bmp.asImageBitmap(),
                            width = bmp.width,
                            height = bmp.height,
                            byteSize = bmp.allocationByteCount
                        )
                    }
                }.getOrNull()
            }
        }

        if (decoded != null) {
            failedUrls.remove(url)
            memoryCache.put(cacheKey, decoded)
        } else {
            failedUrls[url] = System.currentTimeMillis()
        }
        return decoded
    }

    private suspend fun fetchHttpImageBytesCancellable(url: String, maxBytes: Int): ByteArray? {
        // Relative paths, hosts with spaces and other malformed addresses: not loadable, not a crash.
        if (url.toHttpUrlOrNull() == null) return null
        val preferredReferer = resolvePreferredReferer(url)
        val primary = executeImageRequestCancellably(url, preferredReferer, maxBytes)
        if (primary.bytes != null && primary.bytes.isNotEmpty()) {
            return primary.bytes
        }

        // Retry anti-hotlink 401/403 with origin Referer (or bare request if preferred Referer was rejected)
        if (primary.statusCode == 403 || primary.statusCode == 401) {
            val originReferer = deriveOriginReferer(url)
            val fallbackReferer = if (preferredReferer == null) originReferer else null
            val retried = executeImageRequestCancellably(url, fallbackReferer, maxBytes)
            if (retried.bytes != null && retried.bytes.isNotEmpty()) {
                return retried.bytes
            }
        }

        // Legacy http:// RSS image fallback -> https://
        if (url.startsWith("http://", ignoreCase = true)) {
            val httpsUrl = "https://" + url.substring(7)
            val upgraded = executeImageRequestCancellably(
                httpsUrl,
                resolvePreferredReferer(httpsUrl),
                maxBytes
            )
            if (upgraded.bytes != null && upgraded.bytes.isNotEmpty()) {
                return upgraded.bytes
            }
        }
        return null
    }

    private suspend fun executeImageRequestCancellably(
        url: String,
        referer: String?,
        maxBytes: Int
    ): RawHttpOutcome {
        val request = runCatching {
            Request.Builder()
                .url(url)
                .header("User-Agent", IMAGE_USER_AGENT)
                .header("Accept", IMAGE_ACCEPT_HEADER)
                .apply { if (!referer.isNullOrBlank()) header("Referer", referer) }
                .build()
        }.getOrNull() ?: return RawHttpOutcome(-1, null)
        return executeImageRequest(request, maxBytes)
    }

    private suspend fun executeImageRequest(
        request: Request,
        maxBytes: Int
    ): RawHttpOutcome = suspendCancellableCoroutine { cont ->
        val call = runCatching { httpClient.newCall(request) }.getOrElse {
            if (cont.isActive) cont.resume(RawHttpOutcome(-1, null))
            return@suspendCancellableCoroutine
        }
        cont.invokeOnCancellation {
            runCatching { call.cancel() }
        }
        call.enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                if (cont.isActive) {
                    cont.resume(RawHttpOutcome(-1, null))
                }
            }

            override fun onResponse(call: Call, response: Response) {
                response.use { resp ->
                    if (!cont.isActive) return
                    if (!resp.isSuccessful) {
                        cont.resume(RawHttpOutcome(resp.code, null))
                        return
                    }
                    val body = resp.body
                    if (body == null) {
                        cont.resume(RawHttpOutcome(resp.code, null))
                        return
                    }
                    val declaredLen = body.contentLength()
                    if (declaredLen > maxBytes) {
                        cont.resume(RawHttpOutcome(413, null))
                        return
                    }
                    val initialCap = if (declaredLen in 1..65536) declaredLen.toInt() else 16 * 1024
                    val out = ByteArrayOutputStream(initialCap)
                    val buf = ByteArray(8 * 1024)
                    var total = 0
                    val bytes = runCatching {
                        body.byteStream().use { input ->
                            while (cont.isActive) {
                                val read = input.read(buf)
                                if (read == -1) break
                                total += read
                                if (total > maxBytes) {
                                    return@use null
                                }
                                out.write(buf, 0, read)
                            }
                            if (cont.isActive) out.toByteArray() else null
                        }
                    }.getOrNull()
                    if (cont.isActive) {
                        cont.resume(RawHttpOutcome(resp.code, bytes))
                    }
                }
            }
        })
    }

    private fun decodeBitmapOrEmbeddedIcoFrame(
        bytes: ByteArray,
        maxDimPx: Int,
        allowRgb565: Boolean
    ): Bitmap? {
        decodeSampledBitmap(bytes, maxDimPx, allowRgb565)?.let { return it }
        val embeddedPng = extractEmbeddedPngFromIco(bytes) ?: return null
        return decodeSampledBitmap(embeddedPng, maxDimPx, allowRgb565 = false)
    }

    private fun decodeSampledBitmap(
        bytes: ByteArray,
        maxDimPx: Int,
        allowRgb565: Boolean
    ): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= maxDimPx || bounds.outHeight / (sample * 2) >= maxDimPx) {
            sample *= 2
        }
        val opts = BitmapFactory.Options().apply {
            inSampleSize = sample
            if (allowRgb565) {
                inPreferredConfig = Bitmap.Config.RGB_565
            }
        }
        val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts) ?: return null
        val maxSide = maxOf(decoded.width, decoded.height)
        if (maxSide <= (maxDimPx * 1.35f).toInt()) {
            return decoded
        }
        val ratio = maxDimPx.toFloat() / maxSide.toFloat()
        val targetW = (decoded.width * ratio).toInt().coerceAtLeast(1)
        val targetH = (decoded.height * ratio).toInt().coerceAtLeast(1)
        val scaled = runCatching {
            Bitmap.createScaledBitmap(decoded, targetW, targetH, true)
        }.getOrDefault(decoded)
        if (scaled !== decoded) {
            runCatching { decoded.recycle() }
        }
        return scaled
    }

    companion object {
        private const val FAILURE_TTL_MS = 90_000L
        private const val MAX_THUMBNAIL_BYTES = 5 * 1024 * 1024
        private const val MAX_FULL_IMAGE_BYTES = 12 * 1024 * 1024
        private const val IMAGE_ACCEPT_HEADER = "image/avif,image/webp,image/apng,image/*,*/*;q=0.8"
        private const val IMAGE_USER_AGENT =
            "Mozilla/5.0 (Linux; Android 15; Pixel 9) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"

        /**
         * Maps major anti-hotlink sports & Chinese media CDNs to their required site Referer
         * so thumbnails (such as Hupu `i1.hoopchina.com.cn`, Weibo `sinaimg.cn`, Zhihu `zhimg.com`,
         * WeChat `qpic.cn`, Bilibili `hdslb.com`, SSPai, 36Kr, Dongqiudi) load on the first hop.
         */
        fun resolvePreferredReferer(imageUrl: String): String? {
            val host = runCatching { URI(imageUrl.trim()).host?.lowercase(Locale.US) }
                .getOrNull()
                ?.takeIf { it.isNotBlank() }
                ?: return null
            return when {
                host.endsWith("hoopchina.com.cn") || host.endsWith("hupucdn.com") ||
                    host.endsWith("hupu.com") || host.endsWith("shihuo.cn") -> "https://bbs.hupu.com/"
                host.endsWith("sinaimg.cn") || host.endsWith("weibo.com") ||
                    host.endsWith("weibo.cn") -> "https://weibo.com/"
                host.endsWith("zhimg.com") || host.endsWith("zhihu.com") -> "https://www.zhihu.com/"
                host.endsWith("qpic.cn") || host.endsWith("qlogo.cn") -> "https://mp.weixin.qq.com/"
                host.endsWith("hdslb.com") || host.endsWith("bilibili.com") -> "https://www.bilibili.com/"
                host.endsWith("sspai.com") -> "https://sspai.com/"
                host.endsWith("36krcdn.com") || host.endsWith("36kr.com") -> "https://36kr.com/"
                host.endsWith("doubanio.com") || host.endsWith("douban.com") -> "https://www.douban.com/"
                host.endsWith("dongqiudi.com") -> "https://www.dongqiudi.com/"
                host.endsWith("zhibo8.cc") || host.endsWith("qiumibao.com") -> "https://www.zhibo8.cc/"
                host.endsWith("toutiaoimg.com") || host.endsWith("pstatp.com") ||
                    host.endsWith("byteimg.com") -> "https://www.toutiao.com/"
                host.endsWith("126.net") || host.endsWith("163.com") -> "https://www.163.com/"
                host.endsWith("gtimg.cn") || host.endsWith("qq.com") -> "https://news.qq.com/"
                host.endsWith("ifengimg.com") || host.endsWith("ifeng.com") -> "https://www.ifeng.com/"
                else -> null
            }
        }

        private fun deriveOriginReferer(url: String): String? = runCatching {
            val u = URI(url.trim())
            val scheme = u.scheme?.ifBlank { "https" } ?: "https"
            val host = u.host?.takeIf { it.isNotBlank() } ?: return@runCatching null
            "$scheme://$host/"
        }.getOrNull()

        /**
         * Extracts the largest embedded PNG frame inside a multi-entry Windows `.ico` container
         * when Android's native BitmapFactory rejects a multi-directory ICO header.
         */
        fun extractEmbeddedPngFromIco(bytes: ByteArray): ByteArray? {
            if (bytes.size < 22) return null
            if (bytes[0] != 0.toByte() || bytes[1] != 0.toByte() ||
                bytes[2] != 1.toByte() || bytes[3] != 0.toByte()
            ) {
                return null
            }
            val count = (bytes[4].toInt() and 0xFF) or ((bytes[5].toInt() and 0xFF) shl 8)
            if (count <= 0 || count > 32) return null
            var bestPng: ByteArray? = null
            var bestDim = -1
            for (i in 0 until count) {
                val base = 6 + i * 16
                if (base + 16 > bytes.size) break
                val w = (bytes[base].toInt() and 0xFF).let { if (it == 0) 256 else it }
                val h = (bytes[base + 1].toInt() and 0xFF).let { if (it == 0) 256 else it }
                val size = (bytes[base + 8].toInt() and 0xFF) or
                    ((bytes[base + 9].toInt() and 0xFF) shl 8) or
                    ((bytes[base + 10].toInt() and 0xFF) shl 16) or
                    ((bytes[base + 11].toInt() and 0xFF) shl 24)
                val offset = (bytes[base + 12].toInt() and 0xFF) or
                    ((bytes[base + 13].toInt() and 0xFF) shl 8) or
                    ((bytes[base + 14].toInt() and 0xFF) shl 16) or
                    ((bytes[base + 15].toInt() and 0xFF) shl 24)
                if (size <= 8 || offset < 6 || offset + size > bytes.size) continue
                // Check PNG signature: 89 50 4E 47
                val isPng = bytes[offset] == 0x89.toByte() &&
                    bytes[offset + 1] == 0x50.toByte() &&
                    bytes[offset + 2] == 0x4E.toByte() &&
                    bytes[offset + 3] == 0x47.toByte()
                val dim = maxOf(w, h)
                if (isPng && dim > bestDim) {
                    bestDim = dim
                    bestPng = bytes.copyOfRange(offset, offset + size)
                }
            }
            return bestPng
        }
    }
}

class ReedFlowViewModel(application: Application) : AndroidViewModel(application) {

    private val httpCacheDir = File(application.cacheDir, "reedflow_http_cache")
    private val imageCacheDir = File(application.cacheDir, "reedflow_img_cache")
    val httpClient: OkHttpClient = OkHttpClient.Builder()
        .cache(Cache(httpCacheDir, 64L * 1024L * 1024L))
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .build()

    // Dedicated image HTTP pool isolated from background feed sync so visible thumbnails never starve
    private val imageHttpClient: OkHttpClient = OkHttpClient.Builder()
        .dispatcher(
            Dispatcher().apply {
                maxRequests = 18
                maxRequestsPerHost = 6
            }
        )
        .cache(Cache(imageCacheDir, 48L * 1024L * 1024L))
        .connectTimeout(7, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .build()

    val bitmapLoader = RemoteBitmapLoader(imageHttpClient)
    private val database = ReedFlowDatabase(application)
    private val vault = CredentialVault(application)
    private val readLaterStore = ReadLaterStore(application, vault)
    private val readLaterClient = ReadLaterClient(httpClient)

    /** Read-later services (Instapaper, Raindrop.io, Wallabag, custom request) for the Settings page. */
    val readLaterSettings: StateFlow<Map<ReadLaterService, ReadLaterServiceState>> = readLaterStore.state

    /** Starred articles waiting for a connection before they reach Readwise or a read-later service. */
    private val readLaterOutbox = ReadLaterOutbox(application)
    val readLaterPending: StateFlow<Int> = ReadLaterOutbox.pending
    private val iconCacheDir = File(application.filesDir, "feed_icons").apply { mkdirs() }
    private val preferencesStore = PreferencesStore(application)
    private val fontManager = ReaderFontManager(application, httpClient)
    private val fontSelectionJobs = mutableMapOf<ReaderFontScript, Job>()
    private val syncCoordinator = CloudAndLocalSyncCoordinator(database, vault, preferencesStore, httpClient, iconCacheDir)
    private val readLaterSender = ReadLaterSender(readLaterStore, readLaterClient, syncCoordinator)
    private val selfUpdater = AppSelfUpdater(application, httpClient)
    private var debouncedScrollFlushJob: Job? = null

    /** The one running on-demand download of a scope's server-only unread entries (main thread). */
    private var hydrationJob: Job? = null
    /** Account + scope of [hydrationJob]: two accounts can have folders with the same name. */
    private var hydrationJobKey: Pair<Long?, TimelineScope>? = null
    /** feedId → time of the last on-demand download that finished without errors (main thread). */
    private val hydrationFinishedAtMs = HashMap<Long, Long>()

    /** Last queried timeline, reused while the timeline slides out instead of querying again. */
    private data class TimelineSnapshot(
        val scope: TimelineScope,
        val articles: List<ArticleItem>,
        val matchCount: Int,
        val unreadCount: Int
    )
    @Volatile private var lastTimelineSnapshot: TimelineSnapshot? = null

    private data class TransientState(
        val route: ReedFlowRoute = ReedFlowRoute.Subscriptions,
        val activeAccountId: Long? = null,
        val bottomFilter: FeedFilter = FeedFilter.UNREAD,
        val expandedFolders: Set<String> = emptySet(),
        val sessionReadArticleIds: Set<Long> = emptySet(),
        /** Last opened timeline scope; survives popping back so the exit animation keeps its rows. */
        val timelineScope: TimelineScope? = null,
        val timelinePageLimit: Int = TIMELINE_PAGE_SIZE,
        val hydratingScope: TimelineScope? = null,
        val hydrationFailedScope: TimelineScope? = null,
        val isSyncing: Boolean = false,
        val isDiscoveringFeed: Boolean = false,
        val discoveredCandidate: DiscoveredFeedCandidate? = null,
        val isConnectingAccount: Boolean = false,
        val isExtractingFullText: Boolean = false,
        val searchQuery: String = "",
        val isSearchActive: Boolean = false,
        val statusMessage: String? = null,
        val hasGithubToken: Boolean = false,
        val hasStandaloneReadwiseToken: Boolean = false,
        val selfUpdateStatus: SelfUpdateStatus = SelfUpdateStatus.Idle
    )

    private val transient = MutableStateFlow(
        TransientState(
            hasGithubToken = vault.hasNamedSecret(AppSelfUpdater.GITHUB_TOKEN_VAULT_SLOT),
            hasStandaloneReadwiseToken = vault.hasNamedSecret(ReadwiseSyncClient.STANDALONE_READWISE_VAULT_SLOT)
        )
    )

    private val cacheSizeLabelFlow = MutableStateFlow("0.0 MB")

    private fun buildTimelineQuery(
        scope: TimelineScope,
        tr: TransientState,
        accountId: Long?,
        prefs: ReaderPreferences
    ): TimelineQuery {
        val zone = ZoneId.systemDefault()
        val today = LocalDate.now(zone)
        return TimelineQuery(
            accountId = accountId,
            scope = scope,
            filter = tr.bottomFilter,
            searchQuery = tr.searchQuery,
            sessionReadIds = tr.sessionReadArticleIds,
            oldestFirst = prefs.articleSortOrder == ArticleSortOrder.OLDEST_FIRST,
            todayStartMs = today.atStartOfDay(zone).toInstant().toEpochMilli(),
            todayEndMs = today.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        )
    }

    val uiState: StateFlow<ReedFlowUiState> = combine(
        database.revision,
        preferencesStore.state,
        fontManager.status,
        transient,
        cacheSizeLabelFlow
    ) { _, prefs, fontStatus, tr, cacheMb ->
        val accounts = database.getAccounts()
        val allFeeds = database.getFeedsWithUnreadCounts()

        val minifluxCount = accounts.count { it.provider == AccountProvider.MINIFLUX }
        val visibleAccounts = accounts.filter { acct ->
            acct.provider != AccountProvider.LOCAL || allFeeds.any { it.accountId == acct.id }
        }
        val summaries = visibleAccounts.map { acct ->
            val acctFeeds = allFeeds.filter { it.accountId == acct.id }
            val unread = acctFeeds.sumOf { it.unreadCount }
            val label = when (acct.provider) {
                AccountProvider.MINIFLUX -> if (minifluxCount > 1 && acct.username.isNotBlank()) {
                    "Reader (${acct.username})"
                } else {
                    "Reader"
                }
                AccountProvider.READWISE -> "Readwise"
                AccountProvider.FEEDBIN -> "Feedbin"
                AccountProvider.INOREADER -> "Inoreader"
                AccountProvider.LOCAL -> "On My Device"
            }
            AccountHubSummary(
                account = acct,
                displayTitle = label,
                unreadCount = unread,
                starredCount = acctFeeds.sumOf { it.starredCount },
                totalCount = maxOf(unread, acctFeeds.sumOf { it.totalCount })
            )
        }

        val resolvedAccountId = tr.activeAccountId?.takeIf { id -> visibleAccounts.any { it.id == id } }
            ?: visibleAccounts.firstOrNull { it.provider != AccountProvider.LOCAL }?.id
            ?: visibleAccounts.firstOrNull()?.id

        val activeAccount = visibleAccounts.firstOrNull { it.id == resolvedAccountId }
        val isReadwiseActive = activeAccount?.provider == AccountProvider.READWISE

        val rawFeeds = if (resolvedAccountId != null) {
            allFeeds.filter { it.accountId == resolvedAccountId }
        } else {
            allFeeds
        }

        // Readwise virtual tag rows (`rw2:tag:*`) own no entries; give them live per-tag counters.
        val tagged = if (isReadwiseActive && resolvedAccountId != null) {
            database.getTaggedEntryFlags(resolvedAccountId)
        } else {
            emptyList()
        }
        val feeds = if (isReadwiseActive && rawFeeds.any { it.remoteId.startsWith("rw2:tag:") }) {
            // One pass over the tagged items: lowercase tag → [total, unread, starred].
            val tally = HashMap<String, IntArray>()
            for ((tagsText, isUnread, isStarred) in tagged) {
                for (tag in tagsText.split('\t').mapNotNull { t -> t.trim().lowercase().ifBlank { null } }.distinct()) {
                    val c = tally.getOrPut(tag) { IntArray(3) }
                    c[0]++
                    if (isUnread) c[1]++
                    if (isStarred) c[2]++
                }
            }
            rawFeeds.map { f ->
                if (!f.remoteId.startsWith("rw2:tag:")) return@map f
                val c = tally[f.title.removePrefix("#").trim().lowercase()] ?: IntArray(3)
                f.copy(
                    unreadCount = c[1],
                    localUnreadCount = c[1],
                    serverUnreadCount = -1,
                    totalCount = c[0],
                    starredCount = c[2]
                )
            }
        } else {
            rawFeeds
        }

        fun isReadwiseArchiveRow(f: FeedSubscription) =
            isReadwiseActive && f.title.equals("Archive", ignoreCase = true)

        // Every directory number follows the bottom filter: Unread → unread, Starred → starred,
        // All → no numbers. Readwise "Archive" rows hold archived (read) items, so in Unread mode
        // they show no number at all.
        fun rowCount(f: FeedSubscription): Int? = when {
            isReadwiseArchiveRow(f) && tr.bottomFilter == FeedFilter.UNREAD -> null
            else -> f.countFor(tr.bottomFilter)
        }

        val groups = if (isReadwiseActive) {
            // Keep ALL canonical Readwise sidebar sections visible in Readwise Reader sidebar order.
            val queueOrder = mapOf("Inbox" to 0, "Later" to 1, "Shortlist" to 2, "Archive" to 3)
            val groupedMap = feeds.groupBy { it.folderTitle.ifBlank { "Articles" } }
            val orderedTitles = buildList {
                addAll(ReadwiseSyncClient.CANONICAL_SIDEBAR_ORDER)
                groupedMap.keys.filter { it !in ReadwiseSyncClient.CANONICAL_SIDEBAR_ORDER }
                    .sorted()
                    .forEach(::add)
            }
            orderedTitles.mapNotNull { folder ->
                val list = groupedMap[folder].orEmpty()
                if (list.isEmpty() && folder !in ReadwiseSyncClient.CANONICAL_SIDEBAR_ORDER) {
                    null
                } else {
                    val sortedChildren = list.sortedWith(
                        compareBy<FeedSubscription> { queueOrder[it.title] ?: 50 }
                            .thenBy { it.title.lowercase() }
                    )
                    // Folder header sums its active (non-Archive) rows; tag rows overlap, so the
                    // Tags header counts distinct tagged items instead of summing tag badges.
                    val headerCount: Int? = when {
                        tr.bottomFilter == FeedFilter.ALL -> null
                        folder == "Tags" -> tagged.count { (_, isUnread, isStarred) ->
                            if (tr.bottomFilter == FeedFilter.STARRED) isStarred else isUnread
                        }
                        else -> sortedChildren
                            .filter { tr.bottomFilter != FeedFilter.UNREAD || !isReadwiseArchiveRow(it) }
                            .sumOf { it.countFor(tr.bottomFilter) ?: 0 }
                    }
                    FolderGroup(
                        title = folder,
                        rows = sortedChildren.map { DirectoryFeedRow(it, rowCount(it)) },
                        displayCount = headerCount
                    )
                }
            }
        } else {
            val filteredFeedsForDirectory = when (tr.bottomFilter) {
                FeedFilter.UNREAD -> feeds.filter { it.unreadCount > 0 }
                FeedFilter.STARRED -> feeds.filter { it.starredCount > 0 }
                FeedFilter.ALL -> feeds
            }
            filteredFeedsForDirectory
                .groupBy { it.folderTitle.ifBlank { "Subscriptions" } }
                .map { (folder, list) ->
                    FolderGroup(
                        title = folder,
                        rows = list.map { DirectoryFeedRow(it, rowCount(it)) },
                        displayCount = if (tr.bottomFilter == FeedFilter.ALL) {
                            null
                        } else {
                            list.sumOf { it.countFor(tr.bottomFilter) ?: 0 }
                        }
                    )
                }
                .sortedBy { it.title.lowercase(Locale.ROOT) }
        }

        fun readwiseQueueCount(vararg titles: String): Int = feeds
            .filter { f -> f.folderTitle != "Feed" && titles.any { f.title.equals(it, ignoreCase = true) } }
            .sumOf { f ->
                if (f.title.equals("Archive", ignoreCase = true)) {
                    if (tr.bottomFilter == FeedFilter.STARRED) f.starredCount else f.totalCount
                } else {
                    f.countFor(tr.bottomFilter) ?: f.totalCount
                }
            }
        val rwInboxCount = if (isReadwiseActive) readwiseQueueCount("Inbox") else 0
        val rwLaterCount = if (isReadwiseActive) readwiseQueueCount("Later", "Shortlist") else 0
        val rwArchiveCount = if (isReadwiseActive && tr.bottomFilter != FeedFilter.UNREAD) {
            readwiseQueueCount("Archive")
        } else {
            null
        }

        val accountUnread = feeds.filter { !it.remoteId.startsWith("rw2:tag:") }.sumOf { it.unreadCount }
        val accountStarred = feeds.filter { !it.remoteId.startsWith("rw2:tag:") }.sumOf { it.starredCount }
        val accountTotal = maxOf(accountUnread, feeds.filter { !it.remoteId.startsWith("rw2:tag:") }.sumOf { it.totalCount })

        // ---- Timeline: query exactly the active scope from SQLite, one page at a time ----
        val routeScope = when (val r = tr.route) {
            is ReedFlowRoute.Timeline -> r.scope
            is ReedFlowRoute.Reader -> r.returnScope
            else -> null
        }
        val timelineScope = routeScope ?: tr.timelineScope
        var timelineArticles: List<ArticleItem> = emptyList()
        var timelineMatchCount = 0
        var timelineUnreadCount = 0
        val reusable = lastTimelineSnapshot?.takeIf { routeScope == null && it.scope == timelineScope }
        if (reusable != null) {
            // Timeline is closed (only its exit animation may still show): no new queries.
            timelineArticles = reusable.articles
            timelineMatchCount = reusable.matchCount
            timelineUnreadCount = reusable.unreadCount
        } else if (routeScope != null) {
            val q = buildTimelineQuery(routeScope, tr, resolvedAccountId, prefs)
            timelineArticles = database.getTimelineArticles(q, tr.timelinePageLimit)
            timelineMatchCount = if (timelineArticles.size < tr.timelinePageLimit) {
                timelineArticles.size
            } else {
                database.countTimelineArticles(q)
            }
            val scopeFeeds = when (routeScope) {
                TimelineScope.AllUnread, TimelineScope.AllItems -> feeds.filter { !it.remoteId.startsWith("rw2:tag:") }
                is TimelineScope.Folder -> feeds.filter { it.folderTitle.equals(routeScope.folderName, ignoreCase = true) }
                is TimelineScope.Feed -> feeds.filter { it.id == routeScope.feedId && !it.remoteId.startsWith("rw2:tag:") }
                else -> null
            }
            // Feed counters include unread entries still on the server; they only describe the view
            // when it is not narrowed by a search or by the Starred filter.
            timelineUnreadCount = if (scopeFeeds != null && tr.searchQuery.isBlank() && tr.bottomFilter != FeedFilter.STARRED) {
                scopeFeeds.sumOf { it.unreadCount }
            } else {
                database.countTimelineArticles(q.copy(sessionReadIds = emptySet()), onlyUnread = true)
            }
            lastTimelineSnapshot = TimelineSnapshot(routeScope, timelineArticles, timelineMatchCount, timelineUnreadCount)
        }

        // Hydrate ONLY the active Reader article + its immediate Prev/Next neighbors off-thread
        val hydratedReaderMap: Map<Long, ArticleItem> = if (tr.route is ReedFlowRoute.Reader) {
            val readerRoute = tr.route
            val idx = timelineArticles.indexOfFirst { it.id == readerRoute.articleId }
            val targetIds = buildList {
                add(readerRoute.articleId)
                if (idx > 0) timelineArticles.getOrNull(idx - 1)?.id?.let(::add)
                if (idx >= 0) timelineArticles.getOrNull(idx + 1)?.id?.let(::add)
            }.distinct()
            buildMap {
                for (id in targetIds) {
                    // One unreadable article (current or neighbour) must not take the app down;
                    // the reader falls back to the timeline row for it.
                    runCatching { database.getArticleWithBody(id) }.getOrNull()?.let { put(id, it) }
                }
            }
        } else {
            emptyMap()
        }

        ReedFlowUiState(
            route = tr.route,
            activeAccountId = resolvedAccountId,
            isReadwiseAccountActive = isReadwiseActive,
            readwiseInboxCount = rwInboxCount,
            readwiseLaterCount = rwLaterCount,
            readwiseArchiveCount = rwArchiveCount,
            accountSummaries = summaries,
            bottomFilter = tr.bottomFilter,
            accounts = accounts,
            feeds = feeds,
            folderGroups = groups,
            expandedFolders = tr.expandedFolders,
            sessionReadArticleIds = tr.sessionReadArticleIds,
            timelineScope = timelineScope,
            timelineArticles = timelineArticles,
            timelineMatchCount = timelineMatchCount,
            timelineUnreadCount = timelineUnreadCount,
            isHydratingTimeline = timelineScope != null && tr.hydratingScope == timelineScope,
            timelineHydrationFailed = timelineScope != null && tr.hydrationFailedScope == timelineScope,
            hydratedReaderArticles = hydratedReaderMap,
            totalUnreadCount = accountUnread,
            totalStarredCount = accountStarred,
            totalItemCount = accountTotal,
            preferences = prefs,
            fontStatus = fontStatus,
            activeReaderFontFamily = fontManager.resolveFontFamily(
                prefs.readerFontChoice,
                prefs.readerLatinFontChoice,
                prefs.readerImportedCjkFontId,
                prefs.readerImportedLatinFontId
            ),
            isSyncing = tr.isSyncing,
            isDiscoveringFeed = tr.isDiscoveringFeed,
            discoveredCandidate = tr.discoveredCandidate,
            isConnectingAccount = tr.isConnectingAccount,
            isExtractingFullText = tr.isExtractingFullText,
            searchQuery = tr.searchQuery,
            isSearchActive = tr.isSearchActive,
            statusMessage = tr.statusMessage,
            cacheSizeLabel = cacheMb,
            selfUpdateEnabled = BuildConfig.ENABLE_SELF_UPDATE,
            hasGithubUpdateToken = tr.hasGithubToken,
            hasReadwiseToken = tr.hasStandaloneReadwiseToken || accounts.any { it.provider == AccountProvider.READWISE && it.isEnabled },
            selfUpdateStatus = tr.selfUpdateStatus
        )
    }
        .flowOn(Dispatchers.Default)
        // A transient database error (a lock held by a background sync, say) retries instead of
        // ending the state flow, which would otherwise close the app.
        .retryWhen { cause, attempt ->
            (cause is android.database.SQLException && attempt < 3).also { retry ->
                if (retry) delay(200L * (attempt + 1))
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ReedFlowUiState())

    init {
        database.purgeShowcaseSeedsIfCloudConnected()
        PeriodicFeedSyncWorker.schedule(application, preferencesStore.state.value.syncIntervalMinutes)
        viewModelScope.launch(Dispatchers.IO) {
            runCatching { database.backfillMissingThumbnailsSafely() }
            refreshCacheSizeNow()
        }
        // Auto-refresh connected cloud accounts on cold start (populates native Miniflux feed icons & exact counters)
        if (database.getAccounts().any { it.provider != AccountProvider.LOCAL && it.isEnabled }) {
            refreshFeeds()
        }
        viewModelScope.launch {
            ReadLaterOutbox.resent.collect { names ->
                transient.update { it.copy(statusMessage = "★ Sent after reconnecting: ${names.joinToString(", ")}") }
            }
        }
        // Starred articles that could not be sent last time get another try on every start.
        viewModelScope.launch {
            val results = readLaterOutbox.flush(readLaterSender::send)
            if (results.any { it.second is ReadLaterOutcome.Waiting }) ReadLaterOutboxWorker.schedule(getApplication())
        }
    }

    private fun refreshCacheSizeNow() {
        val cacheBytes = runCatching {
            (httpCacheDir.walkTopDown().filter { it.isFile }.sumOf { it.length() }) +
                (imageCacheDir.walkTopDown().filter { it.isFile }.sumOf { it.length() }) +
                (iconCacheDir.walkTopDown().filter { it.isFile }.sumOf { it.length() }) +
                fontManager.cachedFontsSizeBytes()
        }.getOrDefault(0L)
        cacheSizeLabelFlow.value = String.format(Locale.US, "%.1f MB", cacheBytes / (1024.0 * 1024.0))
    }

    fun navigateTo(route: ReedFlowRoute) {
        if (route == ReedFlowRoute.SettingsAndSync) {
            viewModelScope.launch(Dispatchers.IO) { refreshCacheSizeNow() }
        }
        transient.update { cur ->
            val clearSessionRead = route == ReedFlowRoute.Subscriptions || route == ReedFlowRoute.AccountsHub
            cur.copy(
                route = route,
                sessionReadArticleIds = if (clearSessionRead) emptySet() else cur.sessionReadArticleIds,
                isSearchActive = false,
                searchQuery = "",
                statusMessage = null
            )
        }
    }

    fun openAccountDirectory(accountId: Long) {
        // A download for another account's folder must not keep its spinner or its slot.
        if (hydrationJobKey?.first != accountId) hydrationJob?.cancel()
        transient.update { cur ->
            cur.copy(
                activeAccountId = accountId,
                route = ReedFlowRoute.Subscriptions,
                expandedFolders = emptySet(),
                sessionReadArticleIds = emptySet(),
                timelineScope = null,
                isSearchActive = false,
                searchQuery = "",
                statusMessage = null
            )
        }
    }

    fun openTimeline(scope: TimelineScope) {
        // Redirect Readwise virtual tag rows (`rw2:tag:*`) & `Tags` folder into tag timeline scopes
        val effectiveScope = when (scope) {
            is TimelineScope.Feed -> {
                val feedObj = uiState.value.feeds.firstOrNull { it.id == scope.feedId }
                if (feedObj != null && feedObj.remoteId.startsWith("rw2:tag:")) {
                    TimelineScope.ReadwiseTag(feedObj.title.removePrefix("#"))
                } else {
                    scope
                }
            }
            is TimelineScope.Folder -> {
                if (uiState.value.isReadwiseAccountActive && scope.folderName.equals("Tags", ignoreCase = true)) {
                    TimelineScope.ReadwiseTag("")
                } else {
                    scope
                }
            }
            else -> scope
        }

        // The bottom filter is shared by Accounts, Directory and Timeline. Only the smart rows,
        // whose label *is* a filter (Unread / Starred / All Items), pin it; folders, feeds and
        // Readwise queues keep whatever the user selected (Archive ignores it in the query).
        val pinnedFilter = when (effectiveScope) {
            TimelineScope.Starred -> FeedFilter.STARRED
            TimelineScope.AllUnread -> FeedFilter.UNREAD
            TimelineScope.AllItems -> FeedFilter.ALL
            else -> null
        }
        transient.update {
            it.copy(
                route = ReedFlowRoute.Timeline(effectiveScope),
                timelineScope = effectiveScope,
                timelinePageLimit = TIMELINE_PAGE_SIZE,
                bottomFilter = pinnedFilter ?: it.bottomFilter,
                sessionReadArticleIds = emptySet(),
                hydrationFailedScope = null,
                isSearchActive = false,
                searchQuery = ""
            )
        }
        hydrateScopeOnDemand(effectiveScope)
    }

    /** Called when the timeline (or the reader) gets close to the last loaded row. */
    fun loadMoreTimeline() {
        val st = uiState.value
        if (st.timelineArticles.size >= st.timelineMatchCount) return
        transient.update { cur ->
            // Grow only once the current page has actually been delivered, so a burst of scroll
            // callbacks while a page is still loading does not skip ahead several pages.
            if (st.timelineArticles.size >= cur.timelinePageLimit) {
                cur.copy(timelinePageLimit = cur.timelinePageLimit + TIMELINE_PAGE_SIZE)
            } else {
                cur
            }
        }
    }

    fun retryTimelineHydration() {
        val scope = transient.value.timelineScope ?: return
        if (scope is TimelineScope.Feed || scope is TimelineScope.Folder) {
            transient.update { it.copy(hydrationFailedScope = null) }
            hydrateScopeOnDemand(scope, force = true)
        } else {
            // Account-wide views are filled by the regular sync, not by a per-feed download.
            refreshFeeds()
        }
    }

    fun setArticleSortOrder(order: ArticleSortOrder, activeScope: TimelineScope? = null) {
        if (preferencesStore.state.value.articleSortOrder == order) return
        preferencesStore.update { it.copy(articleSortOrder = order) }
        transient.update { it.copy(sessionReadArticleIds = emptySet(), timelinePageLimit = TIMELINE_PAGE_SIZE) }
    }

    /**
     * Folder / Feed timelines of a Miniflux account: if the server counter says there are more
     * unread entries than this device stores, download them now (page by page, so the list fills
     * in while it loads). The global sync only pulls the newest 2,500 unread across all feeds.
     */
    private fun hydrateScopeOnDemand(scope: TimelineScope, force: Boolean = false) {
        if (scope !is TimelineScope.Feed && scope !is TimelineScope.Folder) return
        // Decide synchronously (main thread) so two quick taps never start two downloads.
        val acctFilter = uiState.value.activeAccountId ?: transient.value.activeAccountId
        val key = acctFilter to scope
        val running = hydrationJob
        if (running?.isActive == true) {
            if (hydrationJobKey == key) return
            running.cancel()
        }
        hydrationJobKey = key
        hydrationJob = viewModelScope.launch {
            try {
                val allFeeds = withContext(Dispatchers.IO) { database.getFeedsWithUnreadCounts() }
                val scopedFeeds = if (acctFilter != null) allFeeds.filter { it.accountId == acctFilter } else allFeeds
                val now = System.currentTimeMillis()
                val targetFeeds = when (scope) {
                    is TimelineScope.Feed -> scopedFeeds.filter { it.id == scope.feedId }
                    is TimelineScope.Folder -> scopedFeeds.filter { it.folderTitle.equals(scope.folderName, ignoreCase = true) }
                }.filter { it.hasUndownloadedUnread }
                    // A feed whose last download finished but stayed incomplete (over the cap, or the
                    // server set changed mid-way) is not downloaded again on every visit; Retry forces it.
                    .filter { force || now - (hydrationFinishedAtMs[it.id] ?: 0L) > HYDRATION_COOLDOWN_MS }
                if (targetFeeds.isEmpty()) return@launch

                transient.update { it.copy(hydratingScope = scope) }
                val result = runCatching { syncCoordinator.hydrateMinifluxFeedsOnDemand(targetFeeds) }
                result.exceptionOrNull()?.let { if (it is CancellationException) throw it }
                val failed = result.isFailure || (result.getOrNull()?.failedFeeds ?: 0) > 0
                if (!failed) {
                    val doneAt = System.currentTimeMillis()
                    targetFeeds.forEach { hydrationFinishedAtMs[it.id] = doneAt }
                }
                transient.update {
                    it.copy(
                        hydrationFailedScope = when {
                            failed -> scope
                            it.hydrationFailedScope == scope -> null
                            else -> it.hydrationFailedScope
                        }
                    )
                }
            } finally {
                transient.update { if (it.hydratingScope == scope) it.copy(hydratingScope = null) else it }
            }
        }
    }

    /**
     * Pops Reader back to Timeline without clearing sessionReadArticleIds or re-hydrating stale
     * server unread lists, preserving exact scroll position and immediate read styling.
     */
    fun closeReader(returnScope: TimelineScope) {
        transient.update {
            it.copy(
                route = ReedFlowRoute.Timeline(returnScope),
                statusMessage = null
            )
        }
    }

    fun openArticle(article: ArticleItem, currentScope: TimelineScope) {
        val shouldMarkRead = preferencesStore.state.value.markReadOnOpen
        if (shouldMarkRead && article.isUnread) {
            database.setArticleUnread(article, unread = false)
            flushPendingAsync(article.accountId)
        }
        transient.update { cur ->
            cur.copy(
                route = ReedFlowRoute.Reader(article.id, currentScope),
                sessionReadArticleIds = if (shouldMarkRead) cur.sessionReadArticleIds + article.id else cur.sessionReadArticleIds
            )
        }
        val needsReadwiseBody = article.fullContentHtml.isNullOrBlank() &&
            article.contentHtml.startsWith("<!--rw-summary-->")
        if ((preferencesStore.state.value.autoFullTextEnabled && article.fullContentHtml.isNullOrBlank()) || needsReadwiseBody) {
            toggleFullText(article)
        }
    }

    fun setBottomFilter(filter: FeedFilter) {
        transient.update {
            it.copy(
                bottomFilter = filter,
                sessionReadArticleIds = emptySet(),
                timelinePageLimit = TIMELINE_PAGE_SIZE
            )
        }
    }

    fun toggleFolderExpanded(folderTitle: String) {
        transient.update { cur ->
            val next = if (folderTitle in cur.expandedFolders) {
                cur.expandedFolders - folderTitle
            } else {
                cur.expandedFolders + folderTitle
            }
            cur.copy(expandedFolders = next)
        }
    }

    fun toggleAllFoldersExpanded() {
        val allTitles = uiState.value.folderGroups.map { it.title }.toSet()
        transient.update { cur ->
            val next = if (cur.expandedFolders.isNotEmpty()) emptySet() else allTitles
            cur.copy(expandedFolders = next)
        }
    }

    fun setSearchActive(active: Boolean) {
        transient.update { it.copy(isSearchActive = active, searchQuery = if (active) it.searchQuery else "") }
    }

    fun setSearchQuery(query: String) {
        transient.update { it.copy(searchQuery = query, timelinePageLimit = TIMELINE_PAGE_SIZE) }
    }

    fun clearStatusMessage() {
        transient.update { it.copy(statusMessage = null) }
    }

    fun refreshFeeds() {
        if (transient.value.isSyncing) return
        bitmapLoader.resetTransientFailures()
        viewModelScope.launch {
            transient.update {
                it.copy(
                    isSyncing = true,
                    sessionReadArticleIds = emptySet(),
                    statusMessage = null
                )
            }
            val res = syncCoordinator.syncAllEnabledAccounts()
            withContext(Dispatchers.IO) { refreshCacheSizeNow() }
            transient.update {
                it.copy(
                    isSyncing = false,
                    statusMessage = res.fold(
                        onSuccess = { count -> "Synced $count feeds" },
                        onFailure = { err -> "Sync warning: ${err.message}" }
                    )
                )
            }
        }
    }

    fun toggleArticleRead(article: ArticleItem) {
        val nextUnread = !article.isUnread
        database.setArticleUnread(article, unread = nextUnread)
        transient.update { cur ->
            val nextSessionIds = if (!nextUnread) {
                cur.sessionReadArticleIds + article.id
            } else {
                cur.sessionReadArticleIds - article.id
            }
            cur.copy(sessionReadArticleIds = nextSessionIds)
        }
        flushPendingAsync(article.accountId)
    }

    /**
     * Marks articles scrolled past in All Unread / Folder / Feed timelines as read without
     * removing rows mid-scroll (preventing LazyColumn jump) and debounces cloud sync batching.
     */
    fun markScrolledArticlesRead(passedArticles: List<ArticleItem>) {
        if (!preferencesStore.state.value.markReadOnScroll) return
        val unreadOnly = passedArticles.filter { it.isUnread }
        if (unreadOnly.isEmpty()) return

        val markedIds = unreadOnly.map { it.id }.toSet()
        transient.update { cur ->
            cur.copy(sessionReadArticleIds = cur.sessionReadArticleIds + markedIds)
        }

        val accountIds = unreadOnly.map { it.accountId }.distinct()
        viewModelScope.launch(Dispatchers.IO) {
            val changed = database.markArticlesReadBatch(unreadOnly, notifyMessage = false)
            if (changed > 0) {
                scheduleDebouncedPendingFlush(accountIds)
            }
        }
    }

    private fun scheduleDebouncedPendingFlush(accountIds: List<Long>) {
        debouncedScrollFlushJob?.cancel()
        debouncedScrollFlushJob = viewModelScope.launch {
            delay(650)
            for (acctId in accountIds) {
                runCatching { syncCoordinator.flushAccountPendingQueue(acctId) }
            }
        }
    }

    fun toggleArticleStar(article: ArticleItem) {
        val nextStarred = !article.isStarred
        database.setArticleStarred(article, starred = nextStarred)
        flushPendingAsync(article.accountId)
        if (nextStarred) {
            viewModelScope.launch { sendStarredArticle(article) }
        } else {
            viewModelScope.launch { readLaterOutbox.removeArticle(article.articleUrl) }
        }
    }

    /**
     * Sends a newly starred article to Readwise (auto-save) and every read-later service that is on.
     * It goes through the outbox, so whatever cannot be sent now (offline, server busy) is sent later.
     */
    private suspend fun sendStarredArticle(article: ArticleItem) {
        val targets = readLaterSender.targetsFor(article)
        if (targets.isEmpty()) return
        if (!isWebUrl(article.articleUrl)) {
            transient.update { it.copy(statusMessage = "Not sent to read later — this article has no web link") }
            return
        }
        readLaterOutbox.enqueue(targets)
        val results = readLaterOutbox.flush(readLaterSender::send, onlyUrl = article.articleUrl)
        val saved = results.filter { it.second == ReadLaterOutcome.Sent }.map { it.first.displayName }
        val waiting = results.filter { it.second is ReadLaterOutcome.Waiting }.map { it.first.displayName }
        val failed = results.mapNotNull { (item, outcome) ->
            (outcome as? ReadLaterOutcome.Failed)?.let { "${item.displayName}: ${it.message}" }
        }
        if (waiting.isNotEmpty()) ReadLaterOutboxWorker.schedule(getApplication())
        val message = buildList {
            if (saved.isNotEmpty()) add("★ Saved to ${saved.joinToString(", ")}")
            if (waiting.isNotEmpty()) add("Will send to ${waiting.joinToString(", ")} when back online")
            if (failed.isNotEmpty()) add("Not saved — ${failed.joinToString("; ")}")
        }.joinToString(" · ")
        if (message.isNotEmpty()) transient.update { it.copy(statusMessage = message) }
    }

    fun handleSwipe(article: ArticleItem, action: SwipeAction) {
        when (action) {
            SwipeAction.TOGGLE_READ -> toggleArticleRead(article)
            SwipeAction.TOGGLE_STAR -> toggleArticleStar(article)
            SwipeAction.NONE -> Unit
        }
    }

    fun markVisibleRead(articles: List<ArticleItem>) {
        val unreadList = articles.filter { it.isUnread }
        if (unreadList.isEmpty()) return
        viewModelScope.launch(Dispatchers.IO) {
            database.markArticlesReadBatch(unreadList)
            unreadList.map { it.accountId }.distinct().forEach(::flushPendingAsync)
            transient.update { it.copy(statusMessage = "Marked ${unreadList.size} articles as read") }
        }
    }

    /**
     * "Mark All as Read" for the current timeline: every unread row of the view in SQLite (not only
     * the loaded page), plus — for a whole Miniflux Folder / Feed without a search — the server's
     * own mark-all, which also covers entries this device never downloaded.
     */
    fun markScopeRead(scope: TimelineScope) {
        val st = uiState.value
        val tr = transient.value
        val accountId = st.activeAccountId
        // A download still running would write its next page back as unread after this mark-all.
        val runningHydration = hydrationJob
        viewModelScope.launch(Dispatchers.IO) {
            runningHydration?.cancelAndJoin()
            val q = buildTimelineQuery(scope, tr, accountId, preferencesStore.state.value)
            val touched = database.markTimelineScopeRead(q)
            var serverFailures = 0
            val wholeScope = tr.searchQuery.isBlank() && tr.bottomFilter != FeedFilter.STARRED
            val scopeFeeds = if (wholeScope) {
                val allFeeds = database.getFeedsWithUnreadCounts()
                    .filter { (accountId == null || it.accountId == accountId) && it.unreadCount > 0 }
                when (scope) {
                    TimelineScope.AllUnread, TimelineScope.AllItems -> allFeeds
                    is TimelineScope.Feed -> allFeeds.filter { it.id == scope.feedId }
                    is TimelineScope.Folder -> allFeeds.filter { it.folderTitle.equals(scope.folderName, ignoreCase = true) }
                    else -> emptyList()
                }
            } else {
                emptyList()
            }
            if (scopeFeeds.isNotEmpty()) {
                // Flushes the queued per-entry changes first, then asks the server to mark each feed
                // read, which also covers entries this device never downloaded.
                serverFailures = syncCoordinator.markMinifluxFeedsAllReadOnServer(scopeFeeds)
            }
            touched.forEach(::flushPendingAsync)
            transient.update {
                it.copy(
                    statusMessage = when (serverFailures) {
                        0 -> "Marked all as read"
                        1 -> "Marked read on this device · 1 feed wasn't updated on the server"
                        else -> "Marked read on this device · $serverFailures feeds weren't updated on the server"
                    }
                )
            }
        }
    }

    fun toggleBionicReading() {
        preferencesStore.update { it.copy(bionicReadingEnabled = !it.bionicReadingEnabled) }
    }

    fun toggleFullText(article: ArticleItem) {
        if (!article.fullContentHtml.isNullOrBlank()) {
            database.saveExtractedFullText(article.id, null)
            return
        }
        if (transient.value.isExtractingFullText) return
        viewModelScope.launch {
            transient.update { it.copy(isExtractingFullText = true, statusMessage = null) }
            val res = syncCoordinator.fetchFullTextForArticle(article)
            transient.update {
                it.copy(
                    isExtractingFullText = false,
                    statusMessage = res.exceptionOrNull()?.let { err -> "Full-text: ${err.message}" }
                )
            }
        }
    }

    /** Picks the main (Chinese) font or, for a LATIN choice, the English font; downloads it first if needed. */
    fun previewFontFamily(choice: ReaderFontChoice): FontFamily? = fontManager.previewFontFamily(choice)

    fun previewImportedFontFamily(id: String): FontFamily? = fontManager.previewImportedFontFamily(id)

    fun selectReaderFont(choice: ReaderFontChoice) {
        choice.officialDownloadPage?.let { page ->
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(page)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (runCatching { getApplication<Application>().startActivity(intent) }.isFailure) {
                transient.update { it.copy(statusMessage = "Could not open the official font download page") }
            }
            return
        }
        fontSelectionJobs.remove(choice.script)?.cancel()
        val apply: (ReaderPreferences) -> ReaderPreferences = if (choice.script == ReaderFontScript.LATIN) {
            { it.copy(readerLatinFontChoice = choice, readerImportedLatinFontId = null) }
        } else {
            { it.copy(readerFontChoice = choice, readerImportedCjkFontId = null) }
        }
        if (fontManager.isAvailable(choice)) {
            preferencesStore.update(apply)
            return
        }
        fontSelectionJobs[choice.script] = viewModelScope.launch {
            transient.update { it.copy(statusMessage = "Downloading ${choice.displayName}…") }
            fontManager.ensureDownloaded(choice) {
                vault.readNamedSecret(AppSelfUpdater.GITHUB_TOKEN_VAULT_SLOT)
            }.fold(
                onSuccess = {
                    preferencesStore.update(apply)
                    transient.update { it.copy(statusMessage = "${choice.displayName} cached for offline reading") }
                },
                onFailure = { err ->
                    transient.update { it.copy(statusMessage = "Font download failed: ${err.message}") }
                }
            )
        }
    }

    fun selectImportedReaderFont(script: ReaderFontScript, id: String?) {
        if (id != null && fontManager.status.value.importedFonts.none { it.id == id }) return
        fontSelectionJobs.remove(script)?.cancel()
        preferencesStore.update {
            when (script) {
                ReaderFontScript.CHINESE -> it.copy(readerImportedCjkFontId = id)
                ReaderFontScript.LATIN -> it.copy(readerImportedLatinFontId = id, readerLatinFontChoice = null)
            }
        }
    }

    fun importReaderFont(uri: Uri) {
        viewModelScope.launch {
            fontManager.importFont(uri).fold(
                onSuccess = { font ->
                    selectImportedReaderFont(ReaderFontScript.CHINESE, font.id)
                    transient.update { it.copy(statusMessage = "${font.displayName} imported on this device") }
                },
                onFailure = { error ->
                    transient.update { it.copy(statusMessage = "Font import failed: ${error.message}") }
                }
            )
        }
    }

    fun removeImportedReaderFont(id: String) {
        viewModelScope.launch {
            fontManager.removeImportedFont(id).fold(
                onSuccess = {
                    preferencesStore.update {
                        it.copy(
                            readerImportedCjkFontId = it.readerImportedCjkFontId?.takeUnless { selected -> selected == id },
                            readerImportedLatinFontId = it.readerImportedLatinFontId?.takeUnless { selected -> selected == id }
                        )
                    }
                },
                onFailure = { error ->
                    transient.update { it.copy(statusMessage = "Could not remove font: ${error.message}") }
                }
            )
        }
    }

    fun resetReaderAppearance() {
        fontSelectionJobs.values.forEach(Job::cancel)
        fontSelectionJobs.clear()
        preferencesStore.update(ReaderPreferences::resetReaderAppearanceToDefaults)
    }

    fun stepFontSize(deltaSp: Float) {
        preferencesStore.update {
            val base = it.effectiveReaderFontSizeSp
            it.copy(
                useDefaultFontSize = false,
                readerFontSizeSp = (base + deltaSp).coerceIn(14f, 28f)
            )
        }
    }

    fun setAppearanceMode(mode: AppearanceMode) {
        preferencesStore.update { it.copy(appearanceMode = mode) }
    }

    fun updatePreference(transform: (ReaderPreferences) -> ReaderPreferences) {
        preferencesStore.update(transform)
        PeriodicFeedSyncWorker.schedule(getApplication(), preferencesStore.state.value.syncIntervalMinutes)
    }

    fun discoverFeed(rawUrl: String) {
        if (rawUrl.isBlank() || transient.value.isDiscoveringFeed) return
        viewModelScope.launch {
            transient.update { it.copy(isDiscoveringFeed = true, discoveredCandidate = null, statusMessage = null) }
            val res = syncCoordinator.discoverFeedCandidate(rawUrl)
            transient.update {
                it.copy(
                    isDiscoveringFeed = false,
                    discoveredCandidate = res.getOrNull(),
                    statusMessage = res.exceptionOrNull()?.message
                )
            }
        }
    }

    fun clearDiscoveredCandidate() {
        transient.update { it.copy(discoveredCandidate = null) }
    }

    fun subscribeDiscoveredFeed(candidate: DiscoveredFeedCandidate, folderTitle: String) {
        viewModelScope.launch {
            transient.update { it.copy(isDiscoveringFeed = true, statusMessage = null) }
            val res = syncCoordinator.subscribeFeed(candidate, folderTitle.ifBlank { "Subscriptions" })
            transient.update {
                it.copy(
                    isDiscoveringFeed = false,
                    discoveredCandidate = if (res.isSuccess) null else it.discoveredCandidate,
                    statusMessage = res.fold(
                        onSuccess = { "Subscribed to ${candidate.title}" },
                        onFailure = { err -> "Subscribe failed: ${err.message}" }
                    )
                )
            }
        }
    }

    fun connectMiniflux(
        serverUrl: String,
        authMode: MinifluxAuthMode,
        username: String,
        credentialValue: String,
        testOnly: Boolean = false
    ) {
        if (serverUrl.isBlank() || credentialValue.isBlank()) {
            transient.update { it.copy(statusMessage = "Please enter Server URL and API Key / Password") }
            return
        }
        viewModelScope.launch {
            transient.update { it.copy(isConnectingAccount = true, statusMessage = null) }
            if (testOnly) {
                val res = withContext(Dispatchers.IO) {
                    runCatching {
                        syncCoordinator.minifluxClient.verifyMe(serverUrl, authMode, username, credentialValue)
                    }
                }
                transient.update {
                    it.copy(
                        isConnectingAccount = false,
                        statusMessage = res.fold(
                            onSuccess = { u -> "Connection verified: Miniflux user '$u'" },
                            onFailure = { err -> "Test failed: ${err.message}" }
                        )
                    )
                }
                return@launch
            }

            val res = syncCoordinator.verifyAndConnectMiniflux(serverUrl, authMode, username, credentialValue)
            val matchedAcctId = if (res.isSuccess) {
                database.getAccounts().lastOrNull {
                    it.provider == AccountProvider.MINIFLUX &&
                        it.serverUrl.trimEnd('/').equals(serverUrl.trim().trimEnd('/'), ignoreCase = true)
                }?.id
            } else {
                null
            }
            transient.update {
                it.copy(
                    isConnectingAccount = false,
                    activeAccountId = matchedAcctId ?: it.activeAccountId,
                    route = if (res.isSuccess) ReedFlowRoute.Subscriptions else it.route,
                    statusMessage = res.fold(
                        onSuccess = { u -> "Miniflux ($u) connected & synced" },
                        onFailure = { err -> "Miniflux error: ${err.message}" }
                    )
                )
            }
        }
    }

    fun connectFeedbin(email: String, credentialValue: String, onSuccessClose: () -> Unit) {
        viewModelScope.launch {
            transient.update { it.copy(isConnectingAccount = true, statusMessage = null) }
            val res = syncCoordinator.verifyAndConnectFeedbin(email, credentialValue)
            transient.update {
                it.copy(
                    isConnectingAccount = false,
                    statusMessage = res.fold(
                        onSuccess = {
                            onSuccessClose()
                            "Feedbin account connected & synced"
                        },
                        onFailure = { err -> "Feedbin error: ${err.message}" }
                    )
                )
            }
        }
    }

    fun connectInoreader(oauthToken: String, onSuccessClose: () -> Unit) {
        viewModelScope.launch {
            transient.update { it.copy(isConnectingAccount = true, statusMessage = null) }
            val res = syncCoordinator.verifyAndConnectInoreader(oauthToken)
            transient.update {
                it.copy(
                    isConnectingAccount = false,
                    statusMessage = res.fold(
                        onSuccess = { u ->
                            onSuccessClose()
                            "Inoreader ($u) connected & synced"
                        },
                        onFailure = { err -> "Inoreader error: ${err.message}" }
                    )
                )
            }
        }
    }

    fun connectReadwise(accessToken: String, onSuccessClose: () -> Unit) {
        if (accessToken.isBlank()) {
            transient.update { it.copy(statusMessage = "Please paste your Readwise Access Token") }
            return
        }
        viewModelScope.launch {
            transient.update { it.copy(isConnectingAccount = true, statusMessage = null) }
            val res = syncCoordinator.verifyAndConnectReadwise(accessToken)
            val rwAcctId = if (res.isSuccess) {
                database.getAccounts().lastOrNull { it.provider == AccountProvider.READWISE }?.id
            } else {
                null
            }
            transient.update {
                it.copy(
                    isConnectingAccount = false,
                    activeAccountId = rwAcctId ?: it.activeAccountId,
                    route = if (res.isSuccess) ReedFlowRoute.Subscriptions else it.route,
                    statusMessage = res.fold(
                        onSuccess = { count ->
                            onSuccessClose()
                            "Readwise Reader connected ($count sources synced)"
                        },
                        onFailure = { err -> "Readwise error: ${err.message}" }
                    )
                )
            }
        }
    }

    /** Verifies (where the service allows it) and saves a read-later service, then turns it on. */
    fun saveReadLaterService(service: ReadLaterService, input: Map<String, String>) {
        val values = readLaterStore.merged(service, input)
        val missing = service.fields.firstOrNull { it.required && values[it.key].isNullOrBlank() }
        if (missing != null) {
            transient.update { it.copy(statusMessage = "${service.displayName}: ${missing.label} is required") }
            return
        }
        viewModelScope.launch {
            runCatching { readLaterClient.verify(service, values) }.fold(
                onSuccess = {
                    readLaterStore.save(service, values)
                    transient.update {
                        it.copy(statusMessage = "${service.displayName} is on — starred articles will be sent there")
                    }
                },
                onFailure = { err ->
                    transient.update { it.copy(statusMessage = "${service.displayName}: ${err.message}") }
                }
            )
        }
    }

    fun setReadLaterServiceEnabled(service: ReadLaterService, enabled: Boolean) {
        readLaterStore.setEnabled(service, enabled)
    }

    fun removeReadLaterService(service: ReadLaterService) {
        readLaterStore.remove(service)
        transient.update { it.copy(statusMessage = "Removed ${service.displayName}") }
    }

    fun saveStandaloneReadwiseToken(rawToken: String) {
        val clean = rawToken.trim()
        if (clean.isEmpty()) {
            vault.saveNamedSecret(ReadwiseSyncClient.STANDALONE_READWISE_VAULT_SLOT, "")
            transient.update {
                it.copy(
                    hasStandaloneReadwiseToken = false,
                    statusMessage = "Cleared standalone Readwise token"
                )
            }
            return
        }
        viewModelScope.launch {
            val verified = withContext(Dispatchers.IO) {
                runCatching { syncCoordinator.readwiseClient.verifyToken(clean) }
            }
            verified.fold(
                onSuccess = {
                    vault.saveNamedSecret(ReadwiseSyncClient.STANDALONE_READWISE_VAULT_SLOT, clean)
                    transient.update {
                        it.copy(
                            hasStandaloneReadwiseToken = true,
                            statusMessage = "Readwise token verified & saved"
                        )
                    }
                },
                onFailure = { err ->
                    transient.update { it.copy(statusMessage = "Readwise token error: ${err.message}") }
                }
            )
        }
    }

    fun removeAccount(account: SyncAccount) {
        if (account.provider == AccountProvider.LOCAL) return
        vault.removeAccountCredential(account.id)
        database.deleteAccount(account.id)
        transient.update { it.copy(statusMessage = "Removed ${account.title}") }
    }

    fun importOpmlXml(xmlText: String) {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                val outlines = FeedAndOpmlParser.parseOpml(xmlText)
                if (outlines.isEmpty()) error("No RSS/Atom outlines found in OPML")
                val localAccountId = database.ensureLocalAccount()
                for (item in outlines) {
                    database.upsertFeed(
                        accountId = localAccountId,
                        remoteId = item.xmlUrl,
                        folderTitle = item.folderTitle,
                        title = item.title,
                        feedUrl = item.xmlUrl,
                        siteUrl = item.htmlUrl,
                        iconUrl = MinifluxSyncClient.deriveOriginFaviconUrl(item.htmlUrl.ifBlank { item.xmlUrl })
                    )
                }
                outlines.size
            }.fold(
                onSuccess = { count ->
                    transient.update { it.copy(statusMessage = "Imported $count feeds from OPML — refreshing…") }
                    refreshFeeds()
                },
                onFailure = { err ->
                    transient.update { it.copy(statusMessage = "OPML import error: ${err.message}") }
                }
            )
        }
    }

    fun exportOpmlXml(): String =
        FeedAndOpmlParser.exportOpml(database.getFeedsWithUnreadCounts())

    fun clearOfflineCaches() {
        fontSelectionJobs.values.forEach(Job::cancel)
        fontSelectionJobs.clear()
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                bitmapLoader.clearMemoryCache()
                runCatching { httpClient.cache?.evictAll() }
                runCatching { imageHttpClient.cache?.evictAll() }
                runCatching { iconCacheDir.listFiles()?.forEach { it.delete() } }
                database.clearExtractedCache()
                fontManager.clearDownloadedFonts()
                refreshCacheSizeNow()
            }
            preferencesStore.update {
                it.copy(
                    readerFontChoice = it.readerFontChoice.takeIf(fontManager::isAvailable) ?: ReaderFontChoice.default,
                    readerLatinFontChoice = it.readerLatinFontChoice?.takeIf(fontManager::isAvailable)
                )
            }
            transient.update { it.copy(statusMessage = "Offline image, icon, full-text & downloaded font caches cleared") }
        }
    }

    private fun flushPendingAsync(accountId: Long) {
        viewModelScope.launch {
            runCatching { syncCoordinator.flushAccountPendingQueue(accountId) }
        }
    }

    fun saveGithubUpdateToken(rawToken: String) {
        vault.saveNamedSecret(AppSelfUpdater.GITHUB_TOKEN_VAULT_SLOT, rawToken)
        val has = vault.hasNamedSecret(AppSelfUpdater.GITHUB_TOKEN_VAULT_SLOT)
        transient.update {
            it.copy(
                hasGithubToken = has,
                selfUpdateStatus = SelfUpdateStatus.Idle,
                statusMessage = if (has) "GitHub 只读更新 Token 已通过 Keystore 加密保存" else "已清除 GitHub 更新 Token"
            )
        }
    }

    fun checkSelfUpdate() {
        if (!BuildConfig.ENABLE_SELF_UPDATE) return
        val curStatus = transient.value.selfUpdateStatus
        if (curStatus is SelfUpdateStatus.Checking || curStatus is SelfUpdateStatus.Downloading) return

        viewModelScope.launch {
            transient.update { it.copy(selfUpdateStatus = SelfUpdateStatus.Checking) }
            val token = vault.readNamedSecret(AppSelfUpdater.GITHUB_TOKEN_VAULT_SLOT)
            selfUpdater.checkLatestRelease(token).fold(
                onSuccess = { release ->
                    val nextStatus = if (release.isNewer) {
                        SelfUpdateStatus.UpdateAvailable(release)
                    } else {
                        SelfUpdateStatus.UpToDate(BuildConfig.VERSION_NAME)
                    }
                    transient.update { it.copy(selfUpdateStatus = nextStatus) }
                },
                onFailure = { err ->
                    transient.update {
                        it.copy(selfUpdateStatus = SelfUpdateStatus.Error(err.message ?: "检查更新失败"))
                    }
                }
            )
        }
    }

    fun downloadAndInstallUpdate(release: GithubReleaseUpdate) {
        if (!BuildConfig.ENABLE_SELF_UPDATE) return
        viewModelScope.launch {
            transient.update { it.copy(selfUpdateStatus = SelfUpdateStatus.Downloading(release, 0)) }
            val token = vault.readNamedSecret(AppSelfUpdater.GITHUB_TOKEN_VAULT_SLOT)
            selfUpdater.downloadAndVerifyApk(
                release = release,
                githubReadToken = token,
                onProgress = { pct ->
                    transient.update {
                        it.copy(selfUpdateStatus = SelfUpdateStatus.Downloading(release, pct))
                    }
                }
            ).fold(
                onSuccess = { apkFile ->
                    transient.update { it.copy(selfUpdateStatus = SelfUpdateStatus.ReadyToInstall(release, apkFile)) }
                    val launched = selfUpdater.triggerInstallApk(apkFile)
                    if (!launched) {
                        transient.update {
                            it.copy(statusMessage = "请开启“允许来自此来源的应用”后，再次点击 Install Update")
                        }
                    }
                },
                onFailure = { err ->
                    transient.update {
                        it.copy(selfUpdateStatus = SelfUpdateStatus.Error(err.message ?: "下载更新失败"))
                    }
                }
            )
        }
    }

    fun installDownloadedUpdate(apkFile: File) {
        if (!BuildConfig.ENABLE_SELF_UPDATE) return
        val launched = selfUpdater.triggerInstallApk(apkFile)
        if (!launched) {
            transient.update {
                it.copy(statusMessage = "请开启“允许来自此来源的应用”后重试")
            }
        }
    }

    companion object {
        /** Rows per timeline page; scrolling near the end loads the next page from SQLite. */
        const val TIMELINE_PAGE_SIZE = 300
        private const val HYDRATION_COOLDOWN_MS = 10 * 60 * 1000L
    }
}
