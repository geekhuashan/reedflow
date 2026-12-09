package app.huashan.reedflow.ui

import android.app.Application
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.ui.text.font.FontFamily
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.huashan.reedflow.BuildConfig
import app.huashan.reedflow.data.CredentialVault
import app.huashan.reedflow.data.PreferencesStore
import app.huashan.reedflow.data.ReedFlowDatabase
import app.huashan.reedflow.engine.FeedAndOpmlParser
import app.huashan.reedflow.model.AccountProvider
import app.huashan.reedflow.model.ArticleItem
import app.huashan.reedflow.model.ArticleSortOrder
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
import app.huashan.reedflow.ui.theme.BuiltInWenKaiFontFamily
import app.huashan.reedflow.ui.theme.FontDownloadStatus
import app.huashan.reedflow.ui.theme.ReaderFontChoice
import app.huashan.reedflow.ui.theme.ReaderFontManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.Cache
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.net.URI
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Base64
import java.util.concurrent.TimeUnit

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
    val readwiseArchiveCount: Int = 0,
    val accountSummaries: List<AccountHubSummary> = emptyList(),
    val bottomFilter: FeedFilter = FeedFilter.UNREAD,
    val accounts: List<SyncAccount> = emptyList(),
    val feeds: List<FeedSubscription> = emptyList(),
    val folderGroups: List<FolderGroup> = emptyList(),
    val expandedFolders: Set<String> = emptySet(),
    val sessionReadArticleIds: Set<Long> = emptySet(),
    val articles: List<ArticleItem> = emptyList(),
    val totalUnreadCount: Int = 0,
    val totalStarredCount: Int = 0,
    val todayCount: Int = 0,
    val preferences: ReaderPreferences = ReaderPreferences(),
    val fontStatus: FontDownloadStatus = FontDownloadStatus(),
    val activeReaderFontFamily: FontFamily = BuiltInWenKaiFontFamily,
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

class RemoteBitmapLoader(private val httpClient: OkHttpClient) {
    private val memoryCache = object : LruCache<String, Bitmap>(32 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount
    }

    fun peek(url: String, maxDimPx: Int): Bitmap? {
        if (url.isBlank()) return null
        return memoryCache.get("$maxDimPx:$url")
    }

    suspend fun load(url: String, maxDimPx: Int): Bitmap? {
        if (url.isBlank()) return null
        val cacheKey = "$maxDimPx:$url"
        memoryCache.get(cacheKey)?.let { return it }
        return withContext(Dispatchers.IO) {
            runCatching {
                val bytes: ByteArray? = when {
                    url.startsWith("file:") -> {
                        val f = File(URI(url))
                        if (f.isFile) f.readBytes() else null
                    }
                    url.startsWith("data:") -> {
                        val b64 = url.substringAfter("base64,", "").trim()
                        if (b64.isNotEmpty()) Base64.getMimeDecoder().decode(b64) else null
                    }
                    else -> {
                        fetchHttpImageBytes(url)
                    }
                }
                if (bytes == null || bytes.isEmpty()) return@runCatching null
                decodeBitmapOrEmbeddedIcoFrame(bytes, maxDimPx)?.also { bmp ->
                    memoryCache.put(cacheKey, bmp)
                }
            }.getOrNull()
        }
    }

    private fun fetchHttpImageBytes(url: String): ByteArray? {
        val acceptHeader = "image/avif,image/webp,image/apng,image/*,*/*;q=0.8"
        val primaryReq = Request.Builder()
            .url(url)
            .header("User-Agent", "Mozilla/5.0 (Linux; Android 15) AppleWebKit/537.36 ReedFlow/1.0")
            .header("Accept", acceptHeader)
            .build()
        httpClient.newCall(primaryReq).execute().use { resp ->
            if (resp.isSuccessful) {
                return resp.body?.bytes()
            }
            if (resp.code != 403 && resp.code != 401) {
                return null
            }
        }
        // Retry with origin Referer for anti-hotlink sports/news CDNs
        val originReferer = runCatching {
            val u = URI(url)
            "${u.scheme}://${u.host}/"
        }.getOrNull() ?: return null
        val retryReq = Request.Builder()
            .url(url)
            .header("User-Agent", "Mozilla/5.0 (Linux; Android 15) AppleWebKit/537.36 ReedFlow/1.0")
            .header("Accept", acceptHeader)
            .header("Referer", originReferer)
            .build()
        return httpClient.newCall(retryReq).execute().use { resp ->
            if (resp.isSuccessful) resp.body?.bytes() else null
        }
    }

    private fun decodeBitmapOrEmbeddedIcoFrame(bytes: ByteArray, maxDimPx: Int): Bitmap? {
        decodeSampledBitmap(bytes, maxDimPx)?.let { return it }
        val embeddedPng = extractEmbeddedPngFromIco(bytes) ?: return null
        return decodeSampledBitmap(embeddedPng, maxDimPx)
    }

    private fun decodeSampledBitmap(bytes: ByteArray, maxDimPx: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        while (bounds.outWidth / sample > maxDimPx * 2 || bounds.outHeight / sample > maxDimPx * 2) {
            sample *= 2
        }
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
    }

    companion object {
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
    val httpClient: OkHttpClient = OkHttpClient.Builder()
        .cache(Cache(httpCacheDir, 64L * 1024L * 1024L))
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .build()

    val bitmapLoader = RemoteBitmapLoader(httpClient)
    private val database = ReedFlowDatabase(application)
    private val vault = CredentialVault(application)
    private val iconCacheDir = File(application.filesDir, "feed_icons").apply { mkdirs() }
    private val preferencesStore = PreferencesStore(application)
    private val fontManager = ReaderFontManager(application, httpClient)
    private val syncCoordinator = CloudAndLocalSyncCoordinator(database, vault, preferencesStore, httpClient, iconCacheDir)
    private val selfUpdater = AppSelfUpdater(application, httpClient)
    private var debouncedScrollFlushJob: Job? = null

    private data class TransientState(
        val route: ReedFlowRoute = ReedFlowRoute.Subscriptions,
        val activeAccountId: Long? = null,
        val bottomFilter: FeedFilter = FeedFilter.UNREAD,
        val expandedFolders: Set<String> = emptySet(),
        val sessionReadArticleIds: Set<Long> = emptySet(),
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

    val uiState: StateFlow<ReedFlowUiState> = combine(
        database.revision,
        preferencesStore.state,
        fontManager.status,
        transient
    ) { _, prefs, fontStatus, tr ->
        val accounts = database.getAccounts()
        val allFeeds = database.getFeedsWithUnreadCounts()
        val allArticles = database.getArticles(
            limit = 2500,
            oldestFirst = prefs.articleSortOrder == ArticleSortOrder.OLDEST_FIRST
        )

        val minifluxCount = accounts.count { it.provider == AccountProvider.MINIFLUX }
        val visibleAccounts = accounts.filter { acct ->
            acct.provider != AccountProvider.LOCAL || allFeeds.any { it.accountId == acct.id }
        }
        val summaries = visibleAccounts.map { acct ->
            val acctFeeds = allFeeds.filter { it.accountId == acct.id }
            val acctArticles = allArticles.filter { it.accountId == acct.id }
            val unread = acctFeeds.sumOf { it.unreadCount }
            val starred = acctArticles.count { it.isStarred }
            val total = maxOf(unread, acctArticles.size)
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
                starredCount = starred,
                totalCount = total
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
        val articles = if (resolvedAccountId != null) {
            allArticles.filter { it.accountId == resolvedAccountId }
        } else {
            allArticles
        }

        // Enrich Readwise virtual tag rows (`rw2:tag:*`) & Archive sub-rows with live item counts
        val feeds = if (isReadwiseActive) {
            rawFeeds.map { f ->
                when {
                    f.remoteId.startsWith("rw2:tag:") -> {
                        val tagLabel = f.title.removePrefix("#")
                        val count = when (tr.bottomFilter) {
                            FeedFilter.STARRED -> articles.count { a ->
                                a.isStarred && a.tags.any { it.equals(tagLabel, ignoreCase = true) }
                            }
                            FeedFilter.UNREAD -> articles.count { a ->
                                a.isUnread && a.tags.any { it.equals(tagLabel, ignoreCase = true) }
                            }
                            FeedFilter.ALL -> articles.count { a ->
                                a.tags.any { it.equals(tagLabel, ignoreCase = true) }
                            }
                        }
                        f.copy(unreadCount = count)
                    }
                    f.title.equals("Archive", ignoreCase = true) -> {
                        val archivedTotal = articles.count { it.feedId == f.id }
                        f.copy(unreadCount = archivedTotal)
                    }
                    tr.bottomFilter == FeedFilter.ALL -> {
                        val totalInFeed = maxOf(f.unreadCount, articles.count { it.feedId == f.id })
                        f.copy(unreadCount = totalInFeed)
                    }
                    else -> f
                }
            }
        } else {
            rawFeeds
        }

        val groups = if (isReadwiseActive) {
            // Keep ALL canonical Readwise sidebar sections visible in exact Readwise Reader sidebar order!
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
                    // Folder header badge counts unarchived active items (excluding Archive rows in UNREAD mode)
                    val headerCount = if (tr.bottomFilter == FeedFilter.UNREAD && folder != "Tags") {
                        sortedChildren.filter { !it.title.equals("Archive", ignoreCase = true) }
                            .sumOf { it.unreadCount }
                    } else {
                        sortedChildren.sumOf { it.unreadCount }
                    }
                    FolderGroup(
                        title = folder,
                        feeds = sortedChildren,
                        unreadCount = headerCount
                    )
                }
            }
        } else {
            val filteredFeedsForDirectory = when (tr.bottomFilter) {
                FeedFilter.UNREAD -> feeds.filter { it.unreadCount > 0 }
                FeedFilter.STARRED -> {
                    val starredFeedIds = articles.filter { it.isStarred }.map { it.feedId }.toSet()
                    feeds.filter { it.id in starredFeedIds }
                }
                FeedFilter.ALL -> feeds
            }
            filteredFeedsForDirectory
                .groupBy { it.folderTitle.ifBlank { "Subscriptions" } }
                .map { (folder, list) ->
                    FolderGroup(
                        title = folder,
                        feeds = list,
                        unreadCount = list.sumOf { it.unreadCount }
                    )
                }
                .sortedBy { it.title }
        }

        val rwInboxCount = if (isReadwiseActive) {
            articles.count { it.folderTitle != "Feed" && it.feedTitle.equals("Inbox", ignoreCase = true) }
        } else 0
        val rwLaterCount = if (isReadwiseActive) {
            articles.count {
                it.folderTitle != "Feed" &&
                    (it.feedTitle.equals("Later", ignoreCase = true) || it.feedTitle.equals("Shortlist", ignoreCase = true))
            }
        } else 0
        val rwArchiveCount = if (isReadwiseActive) {
            articles.count { it.folderTitle != "Feed" && it.feedTitle.equals("Archive", ignoreCase = true) }
        } else 0

        val todayLocal = LocalDate.now()
        val zone = ZoneId.systemDefault()
        val todayCount = articles.count { item ->
            Instant.ofEpochMilli(item.publishedEpochMs).atZone(zone).toLocalDate() == todayLocal
        }

        val cacheBytes = (httpCacheDir.walkTopDown().filter { it.isFile }.sumOf { it.length() }) +
            (iconCacheDir.walkTopDown().filter { it.isFile }.sumOf { it.length() }) +
            fontManager.cachedFontsSizeBytes()
        val cacheMb = String.format(java.util.Locale.US, "%.1f MB", cacheBytes / (1024.0 * 1024.0))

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
            articles = articles,
            totalUnreadCount = feeds.sumOf { it.unreadCount },
            totalStarredCount = articles.count { it.isStarred },
            todayCount = todayCount,
            preferences = prefs,
            fontStatus = fontStatus,
            activeReaderFontFamily = fontManager.resolveFontFamily(prefs.readerFontChoice),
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
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ReedFlowUiState())

    init {
        database.purgeShowcaseSeedsIfCloudConnected()
        PeriodicFeedSyncWorker.schedule(application, preferencesStore.state.value.syncIntervalMinutes)
        // Auto-refresh connected cloud accounts on cold start (populates native Miniflux feed icons & exact counters)
        if (database.getAccounts().any { it.provider != AccountProvider.LOCAL && it.isEnabled }) {
            refreshFeeds()
        }
    }

    fun navigateTo(route: ReedFlowRoute) {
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
        transient.update { cur ->
            cur.copy(
                activeAccountId = accountId,
                route = ReedFlowRoute.Subscriptions,
                expandedFolders = emptySet(),
                sessionReadArticleIds = emptySet(),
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

        val isArchiveView = (effectiveScope is TimelineScope.ReadwiseLocation && effectiveScope.locationKey == "archive") ||
            (effectiveScope is TimelineScope.Feed && effectiveScope.feedTitle.equals("Archive", ignoreCase = true))

        val matchingFilter = when {
            isArchiveView -> FeedFilter.ALL
            effectiveScope == TimelineScope.Starred -> FeedFilter.STARRED
            effectiveScope == TimelineScope.AllUnread -> FeedFilter.UNREAD
            effectiveScope == TimelineScope.AllItems || effectiveScope == TimelineScope.Today -> FeedFilter.ALL
            effectiveScope is TimelineScope.ReadwiseLocation -> FeedFilter.UNREAD
            else -> transient.value.bottomFilter
        }
        transient.update {
            it.copy(
                route = ReedFlowRoute.Timeline(effectiveScope),
                bottomFilter = matchingFilter,
                sessionReadArticleIds = emptySet(),
                isSearchActive = false,
                searchQuery = ""
            )
        }
        // Hydrate unread entries on demand (respecting active sort direction asc/desc)
        hydrateScopeOnDemand(effectiveScope)
    }

    fun setArticleSortOrder(order: ArticleSortOrder, activeScope: TimelineScope? = null) {
        if (preferencesStore.state.value.articleSortOrder == order) return
        preferencesStore.update { it.copy(articleSortOrder = order) }
        transient.update { it.copy(sessionReadArticleIds = emptySet()) }
        if (activeScope != null) {
            hydrateScopeOnDemand(activeScope)
        }
    }

    private fun hydrateScopeOnDemand(scope: TimelineScope) {
        viewModelScope.launch {
            val allFeeds = database.getFeedsWithUnreadCounts()
            val acctFilter = transient.value.activeAccountId
            val scopedFeeds = if (acctFilter != null) allFeeds.filter { it.accountId == acctFilter } else allFeeds
            val targetFeeds = when (scope) {
                is TimelineScope.Feed -> scopedFeeds.filter { it.id == scope.feedId && it.unreadCount > 0 }
                is TimelineScope.Folder -> scopedFeeds.filter {
                    it.folderTitle.equals(scope.folderName, ignoreCase = true) && it.unreadCount > 0
                }
                else -> emptyList()
            }
            if (targetFeeds.isNotEmpty()) {
                syncCoordinator.hydrateMinifluxFeedsOnDemand(targetFeeds)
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
                sessionReadArticleIds = emptySet()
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
        transient.update { it.copy(searchQuery = query) }
    }

    fun clearStatusMessage() {
        transient.update { it.copy(statusMessage = null) }
    }

    fun refreshFeeds() {
        if (transient.value.isSyncing) return
        viewModelScope.launch {
            transient.update {
                it.copy(
                    isSyncing = true,
                    sessionReadArticleIds = emptySet(),
                    statusMessage = null
                )
            }
            val res = syncCoordinator.syncAllEnabledAccounts()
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
            viewModelScope.launch {
                val res = syncCoordinator.autoSaveStarredArticleToReadwise(article)
                res.fold(
                    onSuccess = { saved ->
                        if (saved) {
                            transient.update { it.copy(statusMessage = "★ Saved to Readwise Reader") }
                        }
                    },
                    onFailure = { err ->
                        transient.update { it.copy(statusMessage = "Readwise save error: ${err.message}") }
                    }
                )
            }
        }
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
        database.markArticlesReadBatch(unreadList)
        unreadList.map { it.accountId }.distinct().forEach(::flushPendingAsync)
        transient.update { it.copy(statusMessage = "Marked ${unreadList.size} articles as read") }
    }

    fun markScopeRead(scope: TimelineScope, visibleArticles: List<ArticleItem>) {
        val unreadList = visibleArticles.filter { it.isUnread }
        if (unreadList.isNotEmpty()) {
            database.markArticlesReadBatch(unreadList)
            unreadList.map { it.accountId }.distinct().forEach(::flushPendingAsync)
        }
        val allFeeds = database.getFeedsWithUnreadCounts()
        val scopeFeeds = when (scope) {
            is TimelineScope.Feed -> allFeeds.filter { it.id == scope.feedId && it.unreadCount > 0 }
            is TimelineScope.Folder -> allFeeds.filter {
                it.folderTitle.equals(scope.folderName, ignoreCase = true) && it.unreadCount > 0
            }
            else -> emptyList()
        }
        if (scopeFeeds.isNotEmpty()) {
            viewModelScope.launch {
                syncCoordinator.markMinifluxFeedsAllReadOnServer(scopeFeeds)
            }
        }
        transient.update { it.copy(statusMessage = "Marked as read") }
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

    fun selectReaderFont(choice: ReaderFontChoice) {
        if (fontManager.isAvailable(choice)) {
            preferencesStore.update { it.copy(readerFontChoice = choice) }
            return
        }
        viewModelScope.launch {
            transient.update { it.copy(statusMessage = "Downloading ${choice.displayName}…") }
            fontManager.ensureDownloaded(choice).fold(
                onSuccess = {
                    preferencesStore.update { it.copy(readerFontChoice = choice) }
                    transient.update { it.copy(statusMessage = "${choice.displayName} cached for offline reading") }
                },
                onFailure = { err ->
                    transient.update { it.copy(statusMessage = "Font download failed: ${err.message}") }
                }
            )
        }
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
        viewModelScope.launch(Dispatchers.IO) {
            runCatching { httpClient.cache?.evictAll() }
            runCatching { iconCacheDir.listFiles()?.forEach { it.delete() } }
            database.clearExtractedCache()
            fontManager.clearDownloadedFonts()
            if (!preferencesStore.state.value.readerFontChoice.isBuiltIn) {
                preferencesStore.update { it.copy(readerFontChoice = ReaderFontChoice.LXGW_WENKAI) }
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
}
