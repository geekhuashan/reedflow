package app.huashan.reedflow.sync

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import app.huashan.reedflow.data.CredentialVault
import app.huashan.reedflow.data.PreferencesStore
import app.huashan.reedflow.data.PendingSyncRecord
import app.huashan.reedflow.data.ReedFlowDatabase
import app.huashan.reedflow.engine.FeedAndOpmlParser
import app.huashan.reedflow.engine.HtmlArticleParser
import app.huashan.reedflow.model.AccountProvider
import app.huashan.reedflow.model.ArticleItem
import app.huashan.reedflow.model.DiscoveredFeedCandidate
import app.huashan.reedflow.model.MinifluxAuthMode
import app.huashan.reedflow.model.PendingSyncOperation
import app.huashan.reedflow.model.SyncAccount
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap
import okhttp3.Credentials
import okhttp3.FormBody
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.concurrent.TimeUnit

class CloudAndLocalSyncCoordinator(
    private val database: ReedFlowDatabase,
    private val vault: CredentialVault,
    private val preferencesStore: PreferencesStore,
    private val httpClient: OkHttpClient,
    iconCacheDir: File? = null
) {
    val minifluxClient = MinifluxSyncClient(httpClient, iconCacheDir)
    val readwiseClient = ReadwiseSyncClient(httpClient)

    suspend fun syncAllEnabledAccounts(): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            database.purgeShowcaseSeedsIfCloudConnected()
            val prefs = preferencesStore.state.value
            val accounts = database.getAccounts().filter { it.isEnabled }
            var totalSyncedFeeds = 0

            for (account in accounts) {
                // Queued read / star changes go out first, through the same per-account lock as
                // every other flush, so a sync and a tap never push the same rows twice.
                if (account.provider != AccountProvider.LOCAL) {
                    runCatching { flushAccountPendingQueue(account.id) }
                }
                when (account.provider) {
                    AccountProvider.LOCAL -> {
                        totalSyncedFeeds += syncLocalFeeds(account.id, prefs.syncChangedContent)
                        database.updateAccountSyncTimestamp(account.id)
                    }
                    AccountProvider.MINIFLUX -> {
                        val cred = vault.readAccountCredential(account.id).orEmpty()
                        if (cred.isNotBlank()) {
                            totalSyncedFeeds += syncMinifluxAccount(account, cred, prefs.syncChangedContent)
                            database.updateAccountSyncTimestamp(account.id)
                        }
                    }
                    AccountProvider.READWISE -> {
                        val cred = vault.readAccountCredential(account.id).orEmpty()
                        if (cred.isNotBlank()) {
                            totalSyncedFeeds += syncReadwiseAccount(account, cred, prefs.syncChangedContent)
                            database.updateAccountSyncTimestamp(account.id)
                        }
                    }
                    AccountProvider.FEEDBIN -> {
                        val cred = vault.readAccountCredential(account.id).orEmpty()
                        if (cred.isNotBlank()) {
                            totalSyncedFeeds += syncFeedbinAccount(account, cred, prefs.syncChangedContent)
                            database.updateAccountSyncTimestamp(account.id)
                        }
                    }
                    AccountProvider.INOREADER -> {
                        val cred = vault.readAccountCredential(account.id).orEmpty()
                        if (cred.isNotBlank()) {
                            totalSyncedFeeds += syncInoreaderAccount(account, cred, prefs.syncChangedContent)
                            database.updateAccountSyncTimestamp(account.id)
                        }
                    }
                }
            }
            totalSyncedFeeds
        }
    }

    suspend fun discoverFeedCandidate(rawInputUrl: String): Result<DiscoveredFeedCandidate> =
        withContext(Dispatchers.IO) {
            runCatching {
                var url = rawInputUrl.trim()
                if (!url.startsWith("http://") && !url.startsWith("https://")) {
                    url = "https://$url"
                }
                val body = fetchUrlText(url)
                val trimmed = body.trimStart()

                val isDirectFeed = trimmed.startsWith("{") ||
                    trimmed.contains("<rss", ignoreCase = true) ||
                    trimmed.contains("<feed", ignoreCase = true) ||
                    trimmed.contains("<rdf:RDF", ignoreCase = true)

                if (isDirectFeed) {
                    val parsed = FeedAndOpmlParser.parseFeed(body, url)
                    return@runCatching DiscoveredFeedCandidate(
                        title = parsed.title,
                        feedUrl = url,
                        siteUrl = parsed.siteUrl,
                        formatLabel = parsed.formatLabel,
                        iconUrl = parsed.iconUrl.ifBlank {
                            MinifluxSyncClient.deriveOriginFaviconUrl(parsed.siteUrl.ifBlank { url })
                        }
                    )
                }

                // Webpage HTML -> auto-discover <link rel="alternate">
                val links = FeedAndOpmlParser.discoverFeedsFromHtml(body, url)
                val first = links.firstOrNull()
                if (first != null) {
                    return@runCatching first.copy(
                        iconUrl = MinifluxSyncClient.deriveOriginFaviconUrl(url)
                    )
                }

                // Fallback probe common feed paths (/feed, /rss.xml, /atom.xml, /index.xml)
                val base = url.trimEnd('/')
                for (suffix in listOf("/feed", "/rss.xml", "/atom.xml", "/index.xml", "/feed.xml")) {
                    val probeUrl = "$base$suffix"
                    val probeRes = runCatching {
                        val probeBody = fetchUrlText(probeUrl)
                        val parsed = FeedAndOpmlParser.parseFeed(probeBody, probeUrl)
                        if (parsed.entries.isNotEmpty() || parsed.title != probeUrl) {
                            DiscoveredFeedCandidate(
                                title = parsed.title,
                                feedUrl = probeUrl,
                                siteUrl = parsed.siteUrl,
                                formatLabel = parsed.formatLabel,
                                iconUrl = MinifluxSyncClient.deriveOriginFaviconUrl(url)
                            )
                        } else null
                    }.getOrNull()
                    if (probeRes != null) return@runCatching probeRes
                }

                error("未在该网址发现有效的 RSS / Atom / JSON Feed 订阅源")
            }
        }

    suspend fun subscribeFeed(
        candidate: DiscoveredFeedCandidate,
        folderTitle: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val minifluxAccount = database.getAccounts()
                .firstOrNull { it.provider == AccountProvider.MINIFLUX && it.isEnabled }
            if (minifluxAccount != null) {
                val cred = vault.readAccountCredential(minifluxAccount.id).orEmpty()
                if (cred.isNotBlank()) {
                    minifluxClient.createSubscription(
                        serverUrl = minifluxAccount.serverUrl,
                        authMode = minifluxAccount.authMode,
                        username = minifluxAccount.username,
                        credentialValue = cred,
                        feedUrl = candidate.feedUrl,
                        folderTitle = folderTitle
                    )
                    runCatching { flushAccountPendingQueue(minifluxAccount.id) }
                    syncMinifluxAccount(
                        minifluxAccount,
                        cred,
                        preferencesStore.state.value.syncChangedContent
                    )
                    return@runCatching
                }
            }

            val localAccountId = database.ensureLocalAccount()
            val feedId = database.upsertFeed(
                accountId = localAccountId,
                remoteId = candidate.feedUrl,
                folderTitle = folderTitle,
                title = candidate.title,
                feedUrl = candidate.feedUrl,
                siteUrl = candidate.siteUrl,
                iconUrl = candidate.iconUrl.ifBlank {
                    MinifluxSyncClient.deriveOriginFaviconUrl(candidate.siteUrl.ifBlank { candidate.feedUrl })
                }
            )
            fetchSingleLocalFeed(localAccountId, feedId, candidate.feedUrl, true)
        }
    }

    suspend fun fetchFullTextForArticle(article: ArticleItem): Result<String> =
        withContext(Dispatchers.IO) {
            runCatching {
                val prefs = preferencesStore.state.value
                val account = database.getAccounts().firstOrNull { it.id == article.accountId }

                if (account?.provider == AccountProvider.READWISE) {
                    val cred = vault.readAccountCredential(account.id).orEmpty()
                        .ifBlank { resolveReadwiseAccessToken().orEmpty() }
                    if (cred.isNotBlank()) {
                        val rwHtml = readwiseClient.fetchDocumentHtmlContent(cred, article.remoteId)
                        if (!rwHtml.isNullOrBlank()) {
                            database.saveExtractedFullText(article.id, rwHtml)
                            return@runCatching rwHtml
                        }
                    }
                }

                if (account?.provider == AccountProvider.MINIFLUX && prefs.useMinifluxFetchContent) {
                    val cred = vault.readAccountCredential(account.id).orEmpty()
                    if (cred.isNotBlank()) {
                        val serverContent = minifluxClient.fetchOriginalContentFromServer(
                            serverUrl = account.serverUrl,
                            authMode = account.authMode,
                            username = account.username,
                            credentialValue = cred,
                            entryRemoteId = article.remoteId
                        )
                        if (!serverContent.isNullOrBlank()) {
                            database.saveExtractedFullText(article.id, serverContent)
                            return@runCatching serverContent
                        }
                    }
                }

                if (article.articleUrl.isBlank()) {
                    error("文章无原文链接")
                }
                val rawPage = fetchUrlText(article.articleUrl)
                val extracted = HtmlArticleParser.extractReadableHtml(rawPage, article.articleUrl)
                if (extracted.isBlank()) error("未能从原网页提取正文")
                database.saveExtractedFullText(article.id, extracted)
                extracted
            }
        }

    suspend fun verifyAndConnectMiniflux(
        serverUrl: String,
        authMode: MinifluxAuthMode,
        username: String,
        credentialValue: String
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val normalizedUrl = minifluxClient.normalizeBaseUrl(serverUrl)
            val verifiedUser = minifluxClient.verifyMe(normalizedUrl, authMode, username, credentialValue)
            val accountId = database.upsertAccount(
                provider = AccountProvider.MINIFLUX,
                title = "Miniflux ($verifiedUser)",
                serverUrl = normalizedUrl,
                username = verifiedUser,
                authMode = authMode
            )
            vault.saveAccountCredential(accountId, credentialValue)
            val acct = database.getAccounts().first { it.id == accountId }
            runCatching { flushAccountPendingQueue(accountId) }
            syncMinifluxAccount(acct, credentialValue, preferencesStore.state.value.syncChangedContent)
            database.updateAccountSyncTimestamp(accountId)
            verifiedUser
        }
    }

    suspend fun verifyAndConnectFeedbin(
        email: String,
        credentialValue: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val base = "https://api.feedbin.com/v2"
            val req = Request.Builder()
                .url("$base/authentication.json")
                .header("Authorization", Credentials.basic(email.trim(), credentialValue))
                .get()
                .build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) error("Feedbin authentication failed (HTTP ${resp.code})")
            }
            val accountId = database.upsertAccount(
                provider = AccountProvider.FEEDBIN,
                title = "Feedbin (${email.trim()})",
                serverUrl = base,
                username = email.trim(),
                authMode = MinifluxAuthMode.BASIC_CREDENTIAL
            )
            vault.saveAccountCredential(accountId, credentialValue)
            val acct = database.getAccounts().first { it.id == accountId }
            runCatching { flushAccountPendingQueue(accountId) }
            syncFeedbinAccount(acct, credentialValue, preferencesStore.state.value.syncChangedContent)
            database.updateAccountSyncTimestamp(accountId)
        }
    }

    suspend fun verifyAndConnectInoreader(
        oauthAccessToken: String
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val base = "https://www.inoreader.com/reader/api/0"
            val req = Request.Builder()
                .url("$base/user-info")
                .header("Authorization", "Bearer ${oauthAccessToken.trim()}")
                .get()
                .build()
            val userEmail = httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) error("Inoreader OAuth verification failed (HTTP ${resp.code})")
                JSONObject(resp.body?.string().orEmpty()).optString("userEmail").ifBlank { "Inoreader" }
            }
            val accountId = database.upsertAccount(
                provider = AccountProvider.INOREADER,
                title = "Inoreader ($userEmail)",
                serverUrl = base,
                username = userEmail,
                authMode = MinifluxAuthMode.API_TOKEN
            )
            vault.saveAccountCredential(accountId, oauthAccessToken.trim())
            val acct = database.getAccounts().first { it.id == accountId }
            runCatching { flushAccountPendingQueue(accountId) }
            syncInoreaderAccount(acct, oauthAccessToken.trim(), preferencesStore.state.value.syncChangedContent)
            database.updateAccountSyncTimestamp(accountId)
            userEmail
        }
    }

    suspend fun verifyAndConnectReadwise(
        accessToken: String
    ): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanToken = accessToken.trim()
            readwiseClient.verifyToken(cleanToken)
            val accountId = database.upsertAccount(
                provider = AccountProvider.READWISE,
                title = "Readwise Reader",
                serverUrl = ReadwiseSyncClient.API_BASE,
                username = "Reader Queue",
                authMode = MinifluxAuthMode.API_TOKEN
            )
            vault.saveAccountCredential(accountId, cleanToken)
            val acct = database.getAccounts().first { it.id == accountId }
            runCatching { flushAccountPendingQueue(accountId) }
            val count = syncReadwiseAccount(
                account = acct.copy(lastSyncedEpochMs = 0L),
                accessToken = cleanToken,
                syncChangedContent = preferencesStore.state.value.syncChangedContent
            )
            database.updateAccountSyncTimestamp(accountId)
            count
        }
    }

    fun resolveReadwiseAccessToken(): String? {
        val rwAcct = database.getAccounts().firstOrNull {
            it.provider == AccountProvider.READWISE && it.isEnabled
        }
        if (rwAcct != null) {
            val acctToken = vault.readAccountCredential(rwAcct.id)?.trim()
            if (!acctToken.isNullOrEmpty()) return acctToken
        }
        return vault.readNamedSecret(ReadwiseSyncClient.STANDALONE_READWISE_VAULT_SLOT)?.trim()
            ?.takeIf { it.isNotEmpty() }
    }

    /** Whether starring [article] should also save it to Readwise Reader (auto-save on, token set, not a Readwise item). */
    fun wantsReadwiseAutoSave(article: ArticleItem): Boolean {
        if (!preferencesStore.state.value.autoSaveStarToReadwise) return false
        val sourceAccount = database.getAccounts().firstOrNull { it.id == article.accountId }
        if (sourceAccount?.provider == AccountProvider.READWISE) return false
        return resolveReadwiseAccessToken() != null
    }

    /**
     * Saves a starred article (full text when available) to Readwise Reader. Throws on failure;
     * [ReadLaterTargetOff] when auto-save was turned off or the token removed in the meantime.
     */
    suspend fun saveStarredArticleToReadwise(articleId: Long): Unit = withContext(Dispatchers.IO) {
        val prefs = preferencesStore.state.value
        if (!prefs.autoSaveStarToReadwise) throw ReadLaterTargetOff()
        val token = resolveReadwiseAccessToken() ?: throw ReadLaterTargetOff()
        val article = database.getArticleWithBody(articleId) ?: error("the article is no longer on this device")
        readwiseClient.saveArticleToReader(rawToken = token, article = article, targetLocation = prefs.readwiseSaveLocation)
    }

    /** One flush per account at a time, so two callers never push the same pending rows twice. */
    private val pendingFlushLocks = ConcurrentHashMap<Long, Mutex>()

    suspend fun flushAccountPendingQueue(accountId: Long) = withContext(Dispatchers.IO) {
        pendingFlushLocks.computeIfAbsent(accountId) { Mutex() }.withLock {
            flushAccountPendingQueueLocked(accountId)
        }
    }

    private suspend fun flushAccountPendingQueueLocked(accountId: Long) {
        val account = database.getAccounts().firstOrNull { it.id == accountId } ?: return
        val cred = vault.readAccountCredential(accountId).orEmpty()
        if (cred.isBlank()) return
        val pending = database.getPendingActions(accountId)
        if (pending.isEmpty()) return

        when (account.provider) {
            AccountProvider.MINIFLUX -> {
                val done = minifluxClient.pushPendingActions(
                    account.serverUrl,
                    account.authMode,
                    account.username,
                    cred,
                    pending
                )
                database.deletePendingActions(done)
            }
            AccountProvider.FEEDBIN -> {
                val done = pushFeedbinPending(account, cred, pending)
                database.deletePendingActions(done)
            }
            AccountProvider.INOREADER -> {
                val done = pushInoreaderPending(account, cred, pending)
                database.deletePendingActions(done)
            }
            AccountProvider.READWISE -> pushReadwisePending(account.id, cred, pending)
            AccountProvider.LOCAL -> Unit
        }
    }

    private suspend fun syncLocalFeeds(accountId: Long, syncChangedContent: Boolean): Int =
        coroutineScope {
            val feeds = database.getFeedsWithUnreadCounts().filter {
                it.accountId == accountId &&
                    (it.feedUrl.startsWith("http://") || it.feedUrl.startsWith("https://"))
            }
            feeds.chunked(4).forEach { batch ->
                batch.map { feed ->
                    async {
                        runCatching {
                            fetchSingleLocalFeed(accountId, feed.id, feed.feedUrl, syncChangedContent)
                        }
                    }
                }.awaitAll()
            }
            feeds.size
        }

    private fun fetchSingleLocalFeed(
        accountId: Long,
        feedId: Long,
        feedUrl: String,
        syncChangedContent: Boolean
    ) {
        val raw = fetchUrlText(feedUrl)
        val parsed = FeedAndOpmlParser.parseFeed(raw, feedUrl)
        val records = parsed.entries.take(60).map { entry ->
            ReedFlowDatabase.IncomingEntryRecord(
                remoteId = entry.remoteId,
                feedId = feedId,
                title = entry.title,
                author = entry.author,
                articleUrl = entry.url,
                summary = entry.summary,
                contentHtml = entry.contentHtml,
                thumbnailUrl = entry.thumbnailUrl,
                publishedEpochMs = entry.publishedEpochMs,
                changedAt = entry.changedAt,
                isUnread = true,
                isStarred = false,
                authoritativeStatusFromServer = false
            )
        }
        database.upsertEntriesBatch(accountId, records, syncChangedContent)
    }

    private fun syncMinifluxAccount(
        account: SyncAccount,
        credentialValue: String,
        syncChangedContent: Boolean
    ): Int {
        // 1. Pending read/star actions were pushed by syncAllEnabledAccounts (under the account lock).

        // 2. Pull authoritative snapshot from Miniflux REST API v1
        val snapshot = minifluxClient.syncSnapshot(
            serverUrl = account.serverUrl,
            authMode = account.authMode,
            username = account.username,
            credentialValue = credentialValue
        )

        val feedIdByRemoteId = mutableMapOf<String, Long>()
        for (remoteFeed in snapshot.feeds) {
            val localFeedId = database.upsertFeed(
                accountId = account.id,
                remoteId = remoteFeed.remoteId,
                folderTitle = remoteFeed.folderTitle,
                title = remoteFeed.title,
                feedUrl = remoteFeed.feedUrl,
                siteUrl = remoteFeed.siteUrl,
                iconUrl = remoteFeed.iconUrl,
                serverUnreadCount = remoteFeed.serverUnreadCount
            )
            feedIdByRemoteId[remoteFeed.remoteId] = localFeedId
        }

        val incomingRecords = snapshot.entries.mapNotNull { entry ->
            val localFeedId = feedIdByRemoteId[entry.feedRemoteId] ?: return@mapNotNull null
            ReedFlowDatabase.IncomingEntryRecord(
                remoteId = entry.remoteId,
                feedId = localFeedId,
                title = entry.title,
                author = entry.author,
                articleUrl = entry.articleUrl,
                summary = entry.summary,
                contentHtml = entry.contentHtml,
                thumbnailUrl = entry.thumbnailUrl,
                publishedEpochMs = entry.publishedEpochMs,
                changedAt = entry.changedAt,
                isUnread = entry.isUnread,
                isStarred = entry.isStarred,
                authoritativeStatusFromServer = true
            )
        }
        database.upsertEntriesBatch(account.id, incomingRecords, syncChangedContent)

        if (snapshot.completeUnreadSnapshot) {
            database.reconcileAuthoritativeUnreadIds(account.id, snapshot.authoritativeUnreadIds)
        }
        database.purgeShowcaseSeedsIfCloudConnected()
        return snapshot.feeds.size
    }

    data class ScopeHydrationResult(val downloaded: Int, val failedFeeds: Int)

    /**
     * Opening a Folder / Feed whose server-side unread counter is larger than what is stored on the
     * device downloads that feed's whole unread set (paged, written to SQLite page by page so the
     * timeline fills in progressively), then reconciles rows that were read on another device.
     * Feeds whose local rows already cover the server counter are skipped.
     */
    suspend fun hydrateMinifluxFeedsOnDemand(
        targetFeeds: List<app.huashan.reedflow.model.FeedSubscription>,
        maxEntriesPerFeed: Int = 3000
    ): ScopeHydrationResult = withContext(Dispatchers.IO) {
        val needing = targetFeeds.filter { it.hasUndownloadedUnread }
        if (needing.isEmpty()) return@withContext ScopeHydrationResult(0, 0)
        for (acctId in needing.map { it.accountId }.distinct()) {
            runCatching { flushAccountPendingQueue(acctId) }
        }
        val accountsById = database.getAccounts().associateBy { it.id }
        val currentPrefs = preferencesStore.state.value
        val syncChanged = currentPrefs.syncChangedContent
        val oldestFirst = currentPrefs.articleSortOrder == app.huashan.reedflow.model.ArticleSortOrder.OLDEST_FIRST
        var downloaded = 0
        var failed = 0
        // Cancelled when the user leaves for another scope or marks everything read: no page may be
        // written after that, or it would bring back rows that were just marked read.
        val job = coroutineContext
        // Largest gaps first so the folder's busiest feeds appear soonest.
        for (feed in needing.sortedByDescending { it.serverUnreadCount - it.localUnreadCount }) {
            job.ensureActive()
            val acct = accountsById[feed.accountId] ?: continue
            if (acct.provider != AccountProvider.MINIFLUX || !acct.isEnabled) continue
            val cred = vault.readAccountCredential(acct.id).orEmpty()
            if (cred.isBlank()) continue
            val outcome = runCatching {
                minifluxClient.fetchAllFeedUnreadEntries(
                    serverUrl = acct.serverUrl,
                    authMode = acct.authMode,
                    username = acct.username,
                    credentialValue = cred,
                    feedRemoteId = feed.remoteId,
                    maxEntries = maxEntriesPerFeed,
                    oldestFirst = oldestFirst
                ) { page ->
                    job.ensureActive()
                    val records = page.map { entry ->
                        ReedFlowDatabase.IncomingEntryRecord(
                            remoteId = entry.remoteId,
                            feedId = feed.id,
                            title = entry.title,
                            author = entry.author,
                            articleUrl = entry.articleUrl,
                            summary = entry.summary,
                            contentHtml = entry.contentHtml,
                            thumbnailUrl = entry.thumbnailUrl,
                            publishedEpochMs = entry.publishedEpochMs,
                            changedAt = entry.changedAt,
                            isUnread = entry.isUnread,
                            isStarred = entry.isStarred,
                            authoritativeStatusFromServer = true
                        )
                    }
                    database.upsertEntriesBatch(acct.id, records, syncChanged)
                    downloaded += records.size
                }
            }
            outcome.exceptionOrNull()?.let { if (it is CancellationException) throw it }
            outcome.onSuccess { result ->
                if (result.complete) {
                    database.reconcileFeedUnreadIds(acct.id, feed.id, result.remoteIds)
                    // Refresh the feed's counter too, so a stale counter from the last full sync
                    // does not trigger this download again on every visit.
                    database.setFeedServerUnreadCount(feed.id, result.serverTotal)
                }
            }.onFailure { failed++ }
        }
        ScopeHydrationResult(downloaded, failed)
    }

    /** Returns how many Miniflux feeds could NOT be marked read on the server. */
    suspend fun markMinifluxFeedsAllReadOnServer(targetFeeds: List<app.huashan.reedflow.model.FeedSubscription>): Int =
        withContext(Dispatchers.IO) {
            if (targetFeeds.isEmpty()) return@withContext 0
            var failed = 0
            val syncedAccountIds = targetFeeds.map { it.accountId }.distinct()
            for (acctId in syncedAccountIds) {
                runCatching { flushAccountPendingQueue(acctId) }
            }
            val accountsById = database.getAccounts().associateBy { it.id }
            for (feed in targetFeeds) {
                val acct = accountsById[feed.accountId] ?: continue
                if (acct.provider != AccountProvider.MINIFLUX) continue
                val cred = if (acct.isEnabled) vault.readAccountCredential(acct.id).orEmpty() else ""
                val ok = cred.isNotBlank() && minifluxClient.markFeedAllReadOnServer(
                    acct.serverUrl,
                    acct.authMode,
                    acct.username,
                    cred,
                    feed.remoteId
                )
                if (ok) database.zeroFeedServerUnreadCount(feed.id) else failed++
            }
            failed
        }

    private fun syncFeedbinAccount(
        account: SyncAccount,
        credentialValue: String,
        syncChangedContent: Boolean
    ): Int {
        val base = account.serverUrl.ifBlank { "https://api.feedbin.com/v2" }
        val authHeader = Credentials.basic(account.username, credentialValue)


        val tagMap = mutableMapOf<Long, String>()
        val tagReq = Request.Builder().url("$base/taggings.json").header("Authorization", authHeader).build()
        httpClient.newCall(tagReq).execute().use { resp ->
            if (resp.isSuccessful) {
                val arr = JSONArray(resp.body?.string().orEmpty())
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    tagMap[obj.optLong("feed_id")] = obj.optString("name", "Subscriptions")
                }
            }
        }

        val feedIdMap = mutableMapOf<Long, Long>()
        val subsReq = Request.Builder().url("$base/subscriptions.json").header("Authorization", authHeader).build()
        httpClient.newCall(subsReq).execute().use { resp ->
            if (!resp.isSuccessful) error("Feedbin subscriptions HTTP ${resp.code}")
            val arr = JSONArray(resp.body?.string().orEmpty())
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                val remoteFeedId = obj.optLong("feed_id")
                val siteUrl = obj.optString("site_url")
                val feedUrl = obj.optString("feed_url")
                val localId = database.upsertFeed(
                    accountId = account.id,
                    remoteId = remoteFeedId.toString(),
                    folderTitle = tagMap[remoteFeedId] ?: "Subscriptions",
                    title = obj.optString("title").ifBlank { feedUrl },
                    feedUrl = feedUrl,
                    siteUrl = siteUrl,
                    iconUrl = MinifluxSyncClient.deriveOriginFaviconUrl(siteUrl.ifBlank { feedUrl })
                )
                feedIdMap[remoteFeedId] = localId
            }
        }

        fun fetchIdSet(endpoint: String): Set<Long> {
            val r = Request.Builder().url("$base/$endpoint").header("Authorization", authHeader).build()
            return httpClient.newCall(r).execute().use { resp ->
                if (!resp.isSuccessful) emptySet()
                else {
                    val arr = JSONArray(resp.body?.string().orEmpty())
                    buildSet { for (i in 0 until arr.length()) add(arr.getLong(i)) }
                }
            }
        }

        val unreadIds = fetchIdSet("unread_entries.json")
        val starredIds = fetchIdSet("starred_entries.json")
        val targetIds = (unreadIds + starredIds).take(300)

        val incoming = mutableListOf<ReedFlowDatabase.IncomingEntryRecord>()
        for (chunk in targetIds.chunked(100)) {
            val idsParam = chunk.joinToString(",")
            val r = Request.Builder().url("$base/entries.json?ids=$idsParam").header("Authorization", authHeader).build()
            httpClient.newCall(r).execute().use { resp ->
                if (resp.isSuccessful) {
                    val arr = JSONArray(resp.body?.string().orEmpty())
                    for (i in 0 until arr.length()) {
                        val obj = arr.getJSONObject(i)
                        val eid = obj.optLong("id")
                        val fid = feedIdMap[obj.optLong("feed_id")] ?: continue
                        val html = obj.optString("content")
                        val summary = obj.optString("summary").ifBlank { HtmlArticleParser.plainTextSummary(html) }
                        val url = obj.optString("url")
                        val pub = obj.optString("published")
                        incoming += ReedFlowDatabase.IncomingEntryRecord(
                            remoteId = eid.toString(),
                            feedId = fid,
                            title = HtmlArticleParser.decodeEntities(obj.optString("title")).ifBlank { "Untitled" },
                            author = obj.optString("author"),
                            articleUrl = url,
                            summary = HtmlArticleParser.plainTextSummary(summary),
                            contentHtml = html.ifBlank { "<p>$summary</p>" },
                            thumbnailUrl = HtmlArticleParser.extractFirstImageUrl(html, url),
                            publishedEpochMs = FeedAndOpmlParser.parseTimestampMs(pub),
                            changedAt = obj.optString("created_at", pub),
                            isUnread = eid in unreadIds,
                            isStarred = eid in starredIds,
                            authoritativeStatusFromServer = true
                        )
                    }
                }
            }
        }
        database.upsertEntriesBatch(account.id, incoming, syncChangedContent)
        database.reconcileAuthoritativeUnreadIds(account.id, unreadIds.map { it.toString() }.toSet())
        return feedIdMap.size
    }

    private fun pushFeedbinPending(
        account: SyncAccount,
        credentialValue: String,
        actions: List<app.huashan.reedflow.data.PendingSyncRecord>
    ): List<Long> {
        val base = account.serverUrl.ifBlank { "https://api.feedbin.com/v2" }
        val authHeader = Credentials.basic(account.username, credentialValue)
        val jsonMedia = "application/json; charset=utf-8".toMediaType()
        val done = mutableListOf<Long>()

        fun sendIds(path: String, field: String, method: String, records: List<app.huashan.reedflow.data.PendingSyncRecord>) {
            val ids = records.mapNotNull { it.entryRemoteId.toLongOrNull() }
            if (ids.isEmpty()) return
            val body = JSONObject().put(field, JSONArray(ids)).toString().toRequestBody(jsonMedia)
            val b = Request.Builder().url("$base/$path").header("Authorization", authHeader)
            val req = if (method == "DELETE") b.delete(body).build() else b.post(body).build()
            val ok = runCatching { httpClient.newCall(req).execute().use { it.isSuccessful } }.getOrDefault(false)
            if (ok) done += records.map { it.id }
        }

        sendIds("unread_entries.json", "unread_entries", "DELETE", actions.filter { it.operation == PendingSyncOperation.MARK_READ })
        sendIds("unread_entries.json", "unread_entries", "POST", actions.filter { it.operation == PendingSyncOperation.MARK_UNREAD })
        sendIds("starred_entries.json", "starred_entries", "POST", actions.filter { it.operation == PendingSyncOperation.STAR })
        sendIds("starred_entries.json", "starred_entries", "DELETE", actions.filter { it.operation == PendingSyncOperation.UNSTAR })
        return done
    }

    private fun syncInoreaderAccount(
        account: SyncAccount,
        oauthToken: String,
        syncChangedContent: Boolean
    ): Int {
        val base = account.serverUrl.ifBlank { "https://www.inoreader.com/reader/api/0" }
        val authHeader = "Bearer ${oauthToken.trim()}"


        val feedIdMap = mutableMapOf<String, Long>()
        val subReq = Request.Builder().url("$base/subscription/list?output=json").header("Authorization", authHeader).build()
        httpClient.newCall(subReq).execute().use { resp ->
            if (!resp.isSuccessful) error("Inoreader subscriptions HTTP ${resp.code}")
            val arr = JSONObject(resp.body?.string().orEmpty()).optJSONArray("subscriptions") ?: JSONArray()
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                val streamId = obj.optString("id")
                val folder = obj.optJSONArray("categories")?.optJSONObject(0)?.optString("label")
                    .orEmpty().ifBlank { "Subscriptions" }
                val htmlUrl = obj.optString("htmlUrl")
                val feedUrl = streamId.removePrefix("feed/")
                val localId = database.upsertFeed(
                    accountId = account.id,
                    remoteId = streamId,
                    folderTitle = folder,
                    title = obj.optString("title").ifBlank { feedUrl },
                    feedUrl = feedUrl,
                    siteUrl = htmlUrl,
                    iconUrl = obj.optString("iconUrl").ifBlank {
                        MinifluxSyncClient.deriveOriginFaviconUrl(htmlUrl.ifBlank { feedUrl })
                    }
                )
                feedIdMap[streamId] = localId
            }
        }

        val streamReq = Request.Builder()
            .url("$base/stream/contents/user/-/state/com.google/reading-list?n=150&output=json")
            .header("Authorization", authHeader)
            .build()
        httpClient.newCall(streamReq).execute().use { resp ->
            if (resp.isSuccessful) {
                val items = JSONObject(resp.body?.string().orEmpty()).optJSONArray("items") ?: JSONArray()
                val incoming = mutableListOf<ReedFlowDatabase.IncomingEntryRecord>()
                for (i in 0 until items.length()) {
                    val obj = items.getJSONObject(i)
                    val streamId = obj.optJSONObject("origin")?.optString("streamId").orEmpty()
                    val localFeedId = feedIdMap[streamId] ?: continue
                    val html = obj.optJSONObject("summary")?.optString("content").orEmpty()
                    val url = obj.optJSONArray("canonical")?.optJSONObject(0)?.optString("href").orEmpty()
                    val cats = obj.optJSONArray("categories") ?: JSONArray()
                    var isRead = false
                    var isStarred = false
                    for (cIdx in 0 until cats.length()) {
                        val cStr = cats.optString(cIdx)
                        if (cStr.endsWith("/state/com.google/read")) isRead = true
                        if (cStr.endsWith("/state/com.google/starred")) isStarred = true
                    }
                    val publishedMs = obj.optLong("published", System.currentTimeMillis() / 1000L) * 1000L
                    incoming += ReedFlowDatabase.IncomingEntryRecord(
                        remoteId = obj.optString("id"),
                        feedId = localFeedId,
                        title = HtmlArticleParser.decodeEntities(obj.optString("title")).ifBlank { "Untitled" },
                        author = obj.optString("author"),
                        articleUrl = url,
                        summary = HtmlArticleParser.plainTextSummary(html),
                        contentHtml = html,
                        thumbnailUrl = HtmlArticleParser.extractFirstImageUrl(html, url),
                        publishedEpochMs = publishedMs,
                        changedAt = obj.optLong("updated", publishedMs / 1000L).toString(),
                        isUnread = !isRead,
                        isStarred = isStarred,
                        authoritativeStatusFromServer = true
                    )
                }
                database.upsertEntriesBatch(account.id, incoming, syncChangedContent)
            }
        }
        return feedIdMap.size
    }

    private fun pushInoreaderPending(
        account: SyncAccount,
        oauthToken: String,
        actions: List<app.huashan.reedflow.data.PendingSyncRecord>
    ): List<Long> {
        val base = account.serverUrl.ifBlank { "https://www.inoreader.com/reader/api/0" }
        val authHeader = "Bearer ${oauthToken.trim()}"
        val done = mutableListOf<Long>()

        for (act in actions) {
            val formBuilder = FormBody.Builder().add("i", act.entryRemoteId)
            when (act.operation) {
                PendingSyncOperation.MARK_READ -> formBuilder.add("a", "user/-/state/com.google/read")
                PendingSyncOperation.MARK_UNREAD -> formBuilder.add("r", "user/-/state/com.google/read")
                PendingSyncOperation.STAR -> formBuilder.add("a", "user/-/state/com.google/starred")
                PendingSyncOperation.UNSTAR -> formBuilder.add("r", "user/-/state/com.google/starred")
            }
            val req = Request.Builder()
                .url("$base/edit-tag")
                .header("Authorization", authHeader)
                .post(formBuilder.build())
                .build()
            val ok = runCatching { httpClient.newCall(req).execute().use { it.isSuccessful } }.getOrDefault(false)
            if (ok) done += act.id
        }
        return done
    }

    /**
     * Library documents read in ReedFlow are archived on Readwise (see
     * [ReadwiseSyncClient.buildDocumentUpdate]); the local copies follow to the Archive row as
     * soon as Readwise confirms, so they do not wait for the next sync.
     */
    private fun pushReadwisePending(accountId: Long, token: String, pending: List<PendingSyncRecord>) {
        val result = readwiseClient.pushPendingActions(
            rawToken = token,
            actions = pending,
            docQueues = database.getReadwiseDocQueues(accountId, pending.map { it.entryRemoteId }),
            archiveFeedOnMarkRead = preferencesStore.state.value.archiveReadwiseOnMarkRead
        )
        database.deletePendingActions(result.completedIds)
        database.moveReadwiseEntriesToLocations(accountId, result.movedTo)
    }

    private fun syncReadwiseAccount(
        account: SyncAccount,
        accessToken: String,
        syncChangedContent: Boolean
    ): Int {

        // Automatically upgrade v0.1-beta.11 Readwise v1 feed schema (`rw:new:...`) to full Library v2 (`rw2:...`)
        var existingAccountFeeds = database.getFeedsWithUnreadCounts().filter { it.accountId == account.id }
        val hasLegacyV1Feeds = existingAccountFeeds.any { !it.remoteId.startsWith("rw2:") }
        if (hasLegacyV1Feeds) {
            database.deleteLegacyReadwiseV1Feeds(account.id)
            existingAccountFeeds = emptyList()
        }

        val feedIdByKey = existingAccountFeeds.associate { it.remoteId to it.id }.toMutableMap()

        // Ensure canonical Readwise Reader Library sidebar categories (`Articles`, `Books`, `Emails`,
        // `PDFs`, `Tweets`, `Videos`, `Podcasts`) with their `Inbox`, `Later`, `Archive` sub-queues
        for (catFolder in ReadwiseSyncClient.CANONICAL_LIBRARY_CATEGORIES) {
            for (queue in listOf("Inbox", "Later", "Archive")) {
                val key = ReadwiseSyncClient.libraryQueueFeedRemoteKey(catFolder, queue)
                if (!feedIdByKey.containsKey(key)) {
                    feedIdByKey[key] = database.upsertFeed(
                        accountId = account.id,
                        remoteId = key,
                        folderTitle = catFolder,
                        title = queue,
                        feedUrl = ReadwiseSyncClient.API_BASE,
                        siteUrl = ReadwiseSyncClient.API_BASE,
                        iconUrl = ""
                    )
                }
            }
        }

        val effectiveUpdatedAfter = if (existingAccountFeeds.isEmpty()) 0L else account.lastSyncedEpochMs
        val docs = readwiseClient.fetchDocuments(
            rawToken = accessToken,
            updatedAfterEpochMs = effectiveUpdatedAfter
        )
        val discoveredTags = LinkedHashSet<String>()
        if (effectiveUpdatedAfter == 0L || existingAccountFeeds.none { it.remoteId.startsWith("rw2:tag:") }) {
            discoveredTags.addAll(readwiseClient.fetchUserTags(accessToken))
        }

        val incoming = mutableListOf<ReedFlowDatabase.IncomingEntryRecord>()

        for (doc in docs) {
            discoveredTags.addAll(doc.tags)
            val localFeedId = feedIdByKey.getOrPut(doc.feedRemoteKey) {
                val icon = if (doc.folderTitle == "Feed") {
                    MinifluxSyncClient.deriveOriginFaviconUrl(doc.url)
                } else {
                    ""
                }
                database.upsertFeed(
                    accountId = account.id,
                    remoteId = doc.feedRemoteKey,
                    folderTitle = doc.folderTitle,
                    title = doc.feedTitle,
                    feedUrl = doc.url.ifBlank { ReadwiseSyncClient.API_BASE },
                    siteUrl = doc.url.ifBlank { ReadwiseSyncClient.API_BASE },
                    iconUrl = icon
                )
            }
            val bodyHtml = doc.htmlContent?.takeIf { it.isNotBlank() }
                ?: "<!--rw-summary--><p>${escapeHtmlText(doc.summary.ifBlank { doc.title })}</p>"

            incoming += ReedFlowDatabase.IncomingEntryRecord(
                remoteId = doc.id,
                feedId = localFeedId,
                title = doc.title,
                author = doc.author,
                articleUrl = doc.url,
                summary = doc.summary,
                contentHtml = bodyHtml,
                thumbnailUrl = doc.imageUrl,
                publishedEpochMs = doc.publishedEpochMs,
                changedAt = doc.updatedAt,
                isUnread = doc.isUnread,
                isStarred = doc.isStarred,
                authoritativeStatusFromServer = true,
                publisherSite = doc.siteName,
                tags = doc.tags
            )
        }

        for (tagName in discoveredTags) {
            val cleanTag = tagName.trim()
            if (cleanTag.isEmpty()) continue
            val tagKey = "rw2:tag:${cleanTag.lowercase()}"
            if (!feedIdByKey.containsKey(tagKey)) {
                feedIdByKey[tagKey] = database.upsertFeed(
                    accountId = account.id,
                    remoteId = tagKey,
                    folderTitle = "Tags",
                    title = "#$cleanTag",
                    feedUrl = ReadwiseSyncClient.API_BASE,
                    siteUrl = ReadwiseSyncClient.API_BASE,
                    iconUrl = ""
                )
            }
        }

        if (incoming.isNotEmpty()) {
            database.upsertEntriesBatch(account.id, incoming, syncChangedContent)
        }
        return feedIdByKey.size
    }

    private fun fetchUrlText(url: String): String {
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", "ReedFlow/1.0 (+https://github.com/geekhuashan; Android RSS Reader)")
            .header("Accept", "application/rss+xml, application/atom+xml, application/feed+json, application/xml, text/xml, text/html;q=0.9, */*;q=0.8")
            .get()
            .build()
        httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) error("HTTP ${resp.code} fetching $url")
            return resp.body?.string().orEmpty()
        }
    }
}

class PeriodicFeedSyncWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val db = ReedFlowDatabase(applicationContext)
        val vault = CredentialVault(applicationContext)
        val prefs = PreferencesStore(applicationContext)
        val client = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(25, TimeUnit.SECONDS)
            .build()
        val iconDir = File(applicationContext.filesDir, "feed_icons")
        val coordinator = CloudAndLocalSyncCoordinator(db, vault, prefs, client, iconDir)
        return coordinator.syncAllEnabledAccounts().fold(
            onSuccess = { Result.success() },
            onFailure = { Result.retry() }
        )
    }

    companion object {
        private const val WORK_NAME = "reedflow_periodic_feed_sync"

        fun schedule(context: Context, intervalMinutes: Int) {
            if (intervalMinutes <= 0) {
                WorkManager.getInstance(context).cancelUniqueWork(WORK_NAME)
                return
            }
            val safeMinutes = intervalMinutes.coerceAtLeast(15).toLong()
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()
            val req = PeriodicWorkRequestBuilder<PeriodicFeedSyncWorker>(safeMinutes, TimeUnit.MINUTES)
                .setConstraints(constraints)
                .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                WORK_NAME,
                ExistingPeriodicWorkPolicy.UPDATE,
                req
            )
        }
    }
}

/** Escapes plain text (e.g. a Readwise summary) so it can sit inside an HTML element. */
internal fun escapeHtmlText(text: String): String = text
    .replace("&", "&amp;")
    .replace("<", "&lt;")
    .replace(">", "&gt;")
