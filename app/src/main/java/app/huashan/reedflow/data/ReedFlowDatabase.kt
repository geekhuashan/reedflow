package app.huashan.reedflow.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteBlobTooBigException
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import app.huashan.reedflow.engine.HtmlArticleParser
import app.huashan.reedflow.model.AccountProvider
import app.huashan.reedflow.model.ArticleItem
import app.huashan.reedflow.model.FeedSubscription
import app.huashan.reedflow.model.MinifluxAuthMode
import app.huashan.reedflow.model.PendingSyncOperation
import app.huashan.reedflow.model.SyncAccount
import app.huashan.reedflow.sync.ReadwiseSyncClient
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.ConcurrentHashMap

data class PendingSyncRecord(
    val id: Long,
    val accountId: Long,
    val entryRemoteId: String,
    val operation: PendingSyncOperation
)

class ReedFlowDatabase(context: Context) :
    SQLiteOpenHelper(context, "reedflow_articles.sqlite", null, SCHEMA_VERSION) {

    private val _revision = MutableStateFlow(0L)
    val revision: StateFlow<Long> = _revision.asStateFlow()

    // Protects recent local read/star actions against in-flight background sync snapshots
    // started before the user tapped or scrolled past an article (30-second grace window).
    private val recentLocalMutationMs = ConcurrentHashMap<String, Long>()

    private fun recordLocalMutation(accountId: Long, remoteId: String) {
        recentLocalMutationMs["$accountId:$remoteId"] = System.currentTimeMillis()
    }

    private fun isProtectedByRecentLocalMutation(accountId: Long, remoteId: String, nowMs: Long): Boolean {
        val ts = recentLocalMutationMs["$accountId:$remoteId"] ?: return false
        if (nowMs - ts < 30_000L) return true
        recentLocalMutationMs.remove("$accountId:$remoteId", ts)
        return false
    }

    init {
        setWriteAheadLoggingEnabled(true)
    }

    override fun onConfigure(db: SQLiteDatabase) {
        super.onConfigure(db)
        db.setForeignKeyConstraintsEnabled(true)
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE accounts (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                provider TEXT NOT NULL,
                title TEXT NOT NULL,
                server_url TEXT NOT NULL DEFAULT '',
                username TEXT NOT NULL DEFAULT '',
                auth_mode TEXT NOT NULL DEFAULT 'API_TOKEN',
                last_synced_ms INTEGER NOT NULL DEFAULT 0,
                is_enabled INTEGER NOT NULL DEFAULT 1
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE feeds (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                account_id INTEGER NOT NULL REFERENCES accounts(id) ON DELETE CASCADE,
                remote_id TEXT NOT NULL,
                folder_title TEXT NOT NULL DEFAULT 'Subscriptions',
                title TEXT NOT NULL,
                feed_url TEXT NOT NULL,
                site_url TEXT NOT NULL DEFAULT '',
                icon_url TEXT NOT NULL DEFAULT '',
                server_unread_count INTEGER NOT NULL DEFAULT -1,
                UNIQUE(account_id, remote_id)
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE entries (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                account_id INTEGER NOT NULL REFERENCES accounts(id) ON DELETE CASCADE,
                remote_id TEXT NOT NULL,
                feed_id INTEGER NOT NULL REFERENCES feeds(id) ON DELETE CASCADE,
                title TEXT NOT NULL,
                author TEXT NOT NULL DEFAULT '',
                article_url TEXT NOT NULL DEFAULT '',
                summary TEXT NOT NULL DEFAULT '',
                content_html TEXT NOT NULL DEFAULT '',
                full_content_html TEXT,
                thumbnail_url TEXT,
                published_ms INTEGER NOT NULL,
                changed_at TEXT NOT NULL DEFAULT '',
                reading_minutes INTEGER NOT NULL DEFAULT 1,
                is_unread INTEGER NOT NULL DEFAULT 1,
                is_starred INTEGER NOT NULL DEFAULT 0,
                publisher_site TEXT NOT NULL DEFAULT '',
                tags_text TEXT NOT NULL DEFAULT '',
                UNIQUE(account_id, remote_id)
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX idx_entries_published ON entries(published_ms DESC)")
        db.execSQL("CREATE INDEX idx_entries_unread ON entries(is_unread, published_ms DESC)")
        db.execSQL("CREATE INDEX idx_entries_starred ON entries(is_starred, published_ms DESC)")
        TIMELINE_INDEX_SQL.forEach(db::execSQL)

        db.execSQL(
            """
            CREATE TABLE pending_actions (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                account_id INTEGER NOT NULL REFERENCES accounts(id) ON DELETE CASCADE,
                entry_remote_id TEXT NOT NULL,
                operation TEXT NOT NULL,
                created_ms INTEGER NOT NULL
            )
            """.trimIndent()
        )

        seedInitialLocalShowcase(db)
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            runCatching {
                db.execSQL("ALTER TABLE feeds ADD COLUMN server_unread_count INTEGER NOT NULL DEFAULT -1")
            }
        }
        if (oldVersion < 3) {
            runCatching {
                db.execSQL("ALTER TABLE entries ADD COLUMN publisher_site TEXT NOT NULL DEFAULT ''")
            }
            runCatching {
                db.execSQL("ALTER TABLE entries ADD COLUMN tags_text TEXT NOT NULL DEFAULT ''")
            }
        }
        if (oldVersion < 4) {
            TIMELINE_INDEX_SQL.forEach { stmt -> runCatching { db.execSQL(stmt) } }
        }
    }

    private fun bumpRevision() {
        _revision.value = _revision.value + 1L
    }

    fun getAccounts(): List<SyncAccount> {
        val out = mutableListOf<SyncAccount>()
        readableDatabase.rawQuery(
            "SELECT id, provider, title, server_url, username, auth_mode, last_synced_ms, is_enabled FROM accounts ORDER BY id ASC",
            null
        ).use { c ->
            while (c.moveToNext()) {
                out += SyncAccount(
                    id = c.getLong(0),
                    provider = AccountProvider.fromId(c.getString(1)),
                    title = c.getString(2),
                    serverUrl = c.getString(3),
                    username = c.getString(4),
                    authMode = runCatching { MinifluxAuthMode.valueOf(c.getString(5)) }
                        .getOrDefault(MinifluxAuthMode.API_TOKEN),
                    lastSyncedEpochMs = c.getLong(6),
                    isEnabled = c.getInt(7) != 0
                )
            }
        }
        return out
    }

    fun ensureLocalAccount(): Long {
        val existing = getAccounts().firstOrNull { it.provider == AccountProvider.LOCAL }
        if (existing != null) return existing.id
        return upsertAccount(
            provider = AccountProvider.LOCAL,
            title = "On-Device Local RSS",
            serverUrl = "",
            username = "",
            authMode = MinifluxAuthMode.API_TOKEN
        )
    }

    fun upsertAccount(
        provider: AccountProvider,
        title: String,
        serverUrl: String,
        username: String,
        authMode: MinifluxAuthMode
    ): Long {
        val db = writableDatabase
        val existingId = db.rawQuery(
            "SELECT id FROM accounts WHERE provider = ? AND server_url = ? LIMIT 1",
            arrayOf(provider.id, serverUrl)
        ).use { if (it.moveToFirst()) it.getLong(0) else null }

        val cv = ContentValues().apply {
            put("provider", provider.id)
            put("title", title)
            put("server_url", serverUrl)
            put("username", username)
            put("auth_mode", authMode.name)
            put("is_enabled", 1)
        }
        val id = if (existingId != null) {
            db.update("accounts", cv, "id = ?", arrayOf(existingId.toString()))
            existingId
        } else {
            db.insertOrThrow("accounts", null, cv)
        }
        bumpRevision()
        return id
    }

    fun deleteAccount(accountId: Long) {
        writableDatabase.delete("accounts", "id = ?", arrayOf(accountId.toString()))
        bumpRevision()
    }

    fun updateAccountSyncTimestamp(accountId: Long, epochMs: Long = System.currentTimeMillis()) {
        val cv = ContentValues().apply { put("last_synced_ms", epochMs) }
        writableDatabase.update("accounts", cv, "id = ?", arrayOf(accountId.toString()))
        bumpRevision()
    }

    fun upsertFeed(
        accountId: Long,
        remoteId: String,
        folderTitle: String,
        title: String,
        feedUrl: String,
        siteUrl: String,
        iconUrl: String,
        serverUnreadCount: Int = -1
    ): Long {
        val db = writableDatabase
        val existing = db.rawQuery(
            "SELECT id, icon_url, server_unread_count FROM feeds WHERE account_id = ? AND remote_id = ? LIMIT 1",
            arrayOf(accountId.toString(), remoteId)
        ).use { c ->
            if (c.moveToFirst()) Triple(c.getLong(0), c.getString(1), c.getInt(2)) else null
        }

        val cv = ContentValues().apply {
            put("account_id", accountId)
            put("remote_id", remoteId)
            put("folder_title", folderTitle.ifBlank { "Subscriptions" })
            put("title", title.ifBlank { feedUrl })
            put("feed_url", feedUrl)
            put("site_url", siteUrl)
            put("icon_url", iconUrl.ifBlank { existing?.second.orEmpty() })
            put("server_unread_count", if (serverUnreadCount >= 0) serverUnreadCount else (existing?.third ?: -1))
        }
        val id = if (existing != null) {
            db.update("feeds", cv, "id = ?", arrayOf(existing.first.toString()))
            existing.first
        } else {
            db.insertOrThrow("feeds", null, cv)
        }
        bumpRevision()
        return id
    }

    fun getFeedsWithUnreadCounts(): List<FeedSubscription> {
        val out = mutableListOf<FeedSubscription>()
        readableDatabase.rawQuery(
            """
            SELECT f.id, f.account_id, f.remote_id, f.folder_title, f.title, f.feed_url, f.site_url, f.icon_url,
                   COALESCE(SUM(CASE WHEN e.is_unread = 1 THEN 1 ELSE 0 END), 0) AS unread_cnt,
                   f.server_unread_count,
                   COUNT(e.id) AS total_cnt,
                   COALESCE(SUM(CASE WHEN e.is_starred = 1 THEN 1 ELSE 0 END), 0) AS starred_cnt
            FROM feeds f
            LEFT JOIN entries e ON e.feed_id = f.id
            GROUP BY f.id
            ORDER BY f.folder_title COLLATE NOCASE ASC, f.title COLLATE NOCASE ASC
            """.trimIndent(),
            null
        ).use { c ->
            while (c.moveToNext()) {
                val localUnread = c.getInt(8)
                val serverUnread = c.getInt(9)
                out += FeedSubscription(
                    id = c.getLong(0),
                    accountId = c.getLong(1),
                    remoteId = c.getString(2),
                    folderTitle = c.getString(3),
                    title = c.getString(4),
                    feedUrl = c.getString(5),
                    siteUrl = c.getString(6),
                    iconUrl = c.getString(7),
                    unreadCount = if (serverUnread >= 0) maxOf(serverUnread, localUnread) else localUnread,
                    localUnreadCount = localUnread,
                    serverUnreadCount = serverUnread,
                    totalCount = c.getInt(10),
                    starredCount = c.getInt(11)
                )
            }
        }
        return out
    }

    /**
     * One page of a timeline, filtered, searched and sorted inside SQLite. Uses the lightweight
     * projection (no multi-megabyte `content_html`) so large folders never overflow CursorWindow.
     */
    fun getTimelineArticles(query: TimelineQuery, limit: Int): List<ArticleItem> {
        val sql = TimelineSqlBuilder.build(query)
        val out = ArrayList<ArticleItem>(limit.coerceIn(16, 1024))
        readableDatabase.rawQuery(
            """
            SELECT $LIGHT_ARTICLE_COLUMNS
            FROM entries e
            JOIN feeds f ON f.id = e.feed_id
            WHERE ${sql.whereClause}
            ORDER BY ${sql.orderClause}
            LIMIT ${limit.coerceAtLeast(1)}
            """.trimIndent(),
            sql.args.toTypedArray()
        ).use { c ->
            while (c.moveToNext()) out += readLightArticle(c)
        }
        return out
    }

    /**
     * Number of rows the timeline would show without a page LIMIT, or with [onlyUnread] the number
     * of unread rows in that view (what "Mark All as Read" would touch).
     */
    fun countTimelineArticles(query: TimelineQuery, onlyUnread: Boolean = false): Int {
        val sql = TimelineSqlBuilder.build(query, onlyUnread)
        return readableDatabase.rawQuery(
            "SELECT COUNT(*) FROM entries e JOIN feeds f ON f.id = e.feed_id WHERE ${sql.whereClause}",
            sql.args.toTypedArray()
        ).use { c -> if (c.moveToFirst()) c.getInt(0) else 0 }
    }

    /**
     * Marks every unread row of the current view as read (not only the rows loaded on screen) and
     * queues the remote sync. Returns the ids of the accounts that need a pending-queue flush.
     */
    fun markTimelineScopeRead(query: TimelineQuery): Set<Long> {
        val sql = TimelineSqlBuilder.build(query.copy(sessionReadIds = emptySet()), onlyUnread = true)
        data class Row(val id: Long, val accountId: Long, val remoteId: String, val feedId: Long)
        val rows = ArrayList<Row>()
        readableDatabase.rawQuery(
            """
            SELECT e.id, e.account_id, e.remote_id, e.feed_id
            FROM entries e
            JOIN feeds f ON f.id = e.feed_id
            WHERE ${sql.whereClause}
            """.trimIndent(),
            sql.args.toTypedArray()
        ).use { c ->
            while (c.moveToNext()) rows += Row(c.getLong(0), c.getLong(1), c.getString(2), c.getLong(3))
        }
        if (rows.isEmpty()) return emptySet()

        val db = writableDatabase
        val cv = ContentValues().apply { put("is_unread", 0) }
        val touchedAccounts = LinkedHashSet<Long>()
        val decrementsByFeed = HashMap<Long, Int>()
        db.beginTransaction()
        try {
            for (row in rows) {
                recordLocalMutation(row.accountId, row.remoteId)
                if (db.update("entries", cv, "id = ? AND is_unread = 1", arrayOf(row.id.toString())) > 0) {
                    decrementsByFeed.merge(row.feedId, 1, Int::plus)
                    enqueueIfCloudAccountInTx(db, row.accountId, row.remoteId, PendingSyncOperation.MARK_READ)
                    touchedAccounts += row.accountId
                }
            }
            for ((feedId, n) in decrementsByFeed) {
                db.execSQL(
                    "UPDATE feeds SET server_unread_count = MAX(0, server_unread_count - ?) WHERE id = ? AND server_unread_count >= 0",
                    arrayOf<Any>(n, feedId)
                )
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        bumpRevision()
        return touchedAccounts
    }

    /** (tags_text, isUnread, isStarred) for every tagged row of an account — used for tag badges. */
    /**
     * Readwise: document id → its local queue title ("Inbox", "Later", "Shortlist", "Archive"), or
     * "Feed" for documents of the RSS feed stream. Used to decide what "mark read" means on Readwise.
     */
    fun getReadwiseDocQueues(accountId: Long, remoteIds: Collection<String>): Map<String, String> {
        val out = HashMap<String, String>()
        for (chunk in remoteIds.distinct().chunked(400)) {
            val marks = chunk.joinToString(",") { "?" }
            readableDatabase.rawQuery(
                """
                SELECT e.remote_id, f.folder_title, f.title FROM entries e
                JOIN feeds f ON f.id = e.feed_id
                WHERE e.account_id = ? AND e.remote_id IN ($marks)
                """.trimIndent(),
                arrayOf(accountId.toString()) + chunk.toTypedArray()
            ).use { c ->
                while (c.moveToNext()) {
                    out[c.getString(0)] = if (c.getString(1) == "Feed") "Feed" else c.getString(2)
                }
            }
        }
        return out
    }

    /**
     * Readwise: after Readwise confirmed a move (e.g. read → "archive"), move the local Library
     * copies to the matching queue row of the same category right away instead of waiting for the
     * next sync. Feed-stream documents and unknown queues are left for the sync to place.
     */
    fun moveReadwiseEntriesToLocations(accountId: Long, movedTo: Map<String, String>) {
        if (movedTo.isEmpty()) return
        val db = writableDatabase
        var changed = 0
        db.beginTransaction()
        try {
            for ((remoteId, location) in movedTo) {
                if (location == "feed") continue
                val queueTitle = ReadwiseSyncClient.mapLocationToQueueTitle(location)
                // Target: the Library queue row with that title in the document's own category.
                db.compileStatement(
                    """
                    UPDATE entries SET feed_id = (
                        SELECT t.id FROM feeds t, feeds cur
                        WHERE cur.id = entries.feed_id AND t.account_id = entries.account_id
                          AND t.folder_title = cur.folder_title AND t.title = ? COLLATE NOCASE
                          AND t.remote_id LIKE 'rw2:lib:%'
                        ORDER BY t.id LIMIT 1
                    )
                    WHERE account_id = ? AND remote_id = ?
                      AND (SELECT folder_title FROM feeds WHERE id = entries.feed_id) != 'Feed'
                      AND EXISTS (
                        SELECT 1 FROM feeds t, feeds cur
                        WHERE cur.id = entries.feed_id AND t.account_id = entries.account_id
                          AND t.folder_title = cur.folder_title AND t.title = ? COLLATE NOCASE
                          AND t.remote_id LIKE 'rw2:lib:%' AND t.id != entries.feed_id
                      )
                    """.trimIndent()
                ).use { st ->
                    st.bindString(1, queueTitle)
                    st.bindLong(2, accountId)
                    st.bindString(3, remoteId)
                    st.bindString(4, queueTitle)
                    changed += st.executeUpdateDelete()
                }
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        if (changed > 0) bumpRevision()
    }

    fun getTaggedEntryFlags(accountId: Long): List<Triple<String, Boolean, Boolean>> {
        val out = ArrayList<Triple<String, Boolean, Boolean>>()
        readableDatabase.rawQuery(
            "SELECT tags_text, is_unread, is_starred FROM entries WHERE account_id = ? AND tags_text != ''",
            arrayOf(accountId.toString())
        ).use { c ->
            while (c.moveToNext()) out += Triple(c.getString(0), c.getInt(1) != 0, c.getInt(2) != 0)
        }
        return out
    }

    /**
     * After downloading a feed's COMPLETE server-side unread set, rows still unread locally but
     * absent from that set were read elsewhere (Mac/iPhone) — mark them read so counts stop drifting.
     */
    fun reconcileFeedUnreadIds(accountId: Long, feedId: Long, serverUnreadRemoteIds: Set<String>) {
        val db = writableDatabase
        val pendingRemoteIds = db.rawQuery(
            "SELECT DISTINCT entry_remote_id FROM pending_actions WHERE account_id = ?",
            arrayOf(accountId.toString())
        ).use { c -> buildSet { while (c.moveToNext()) add(c.getString(0)) } }
        val staleIds = ArrayList<Long>()
        val nowMs = System.currentTimeMillis()
        db.rawQuery(
            "SELECT id, remote_id FROM entries WHERE account_id = ? AND feed_id = ? AND is_unread = 1",
            arrayOf(accountId.toString(), feedId.toString())
        ).use { c ->
            while (c.moveToNext()) {
                val remoteId = c.getString(1)
                if (remoteId !in serverUnreadRemoteIds &&
                    remoteId !in pendingRemoteIds &&
                    !isProtectedByRecentLocalMutation(accountId, remoteId, nowMs)
                ) {
                    staleIds += c.getLong(0)
                }
            }
        }
        if (staleIds.isEmpty()) return
        db.beginTransaction()
        try {
            val cv = ContentValues().apply { put("is_unread", 0) }
            for (id in staleIds) db.update("entries", cv, "id = ?", arrayOf(id.toString()))
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        bumpRevision()
    }

    /**
     * Removes built-in demo showcase feeds/entries once a real cloud sync account (e.g. Miniflux)
     * is connected, preventing duplicate feeds (e.g. 少数派 / 阮一峰) or demo counts.
     */
    fun purgeShowcaseSeedsIfCloudConnected() {
        val accounts = getAccounts()
        val hasCloud = accounts.any { it.provider != AccountProvider.LOCAL && it.isEnabled }
        if (!hasCloud) return
        val localIds = accounts.filter { it.provider == AccountProvider.LOCAL }.map { it.id }
        if (localIds.isEmpty()) return

        val showcaseUrls = arrayOf(
            "https://sspai.com/feed",
            "https://feeds.appinn.com/appinns/",
            "https://www.ruanyifeng.com/blog/atom.xml",
            "https://daringfireball.net/feeds/json",
            "https://www.dwarkeshpatel.com/feed"
        )
        val db = writableDatabase
        var changed = false
        db.beginTransaction()
        try {
            val seedDeleted = db.delete("entries", "remote_id LIKE 'seed-%'", null)
            if (seedDeleted > 0) changed = true
            for (localId in localIds) {
                for (url in showcaseUrls) {
                    val del = db.delete(
                        "feeds",
                        "account_id = ? AND feed_url = ?",
                        arrayOf(localId.toString(), url)
                    )
                    if (del > 0) changed = true
                }
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        if (changed) bumpRevision()
    }

    fun deleteLegacyReadwiseV1Feeds(accountId: Long) {
        writableDatabase.execSQL(
            "DELETE FROM feeds WHERE account_id = ? AND remote_id NOT LIKE 'rw2:%'",
            arrayOf<Any>(accountId)
        )
        bumpRevision()
    }

    data class IncomingEntryRecord(
        val remoteId: String,
        val feedId: Long,
        val title: String,
        val author: String,
        val articleUrl: String,
        val summary: String,
        val contentHtml: String,
        val thumbnailUrl: String?,
        val publishedEpochMs: Long,
        val changedAt: String,
        val isUnread: Boolean,
        val isStarred: Boolean,
        val authoritativeStatusFromServer: Boolean,
        val publisherSite: String = "",
        val tags: List<String> = emptyList()
    )

    fun upsertEntriesBatch(
        accountId: Long,
        incoming: List<IncomingEntryRecord>,
        syncChangedContent: Boolean
    ) {
        if (incoming.isEmpty()) return
        val db = writableDatabase
        val pendingRemoteIds = db.rawQuery(
            "SELECT DISTINCT entry_remote_id FROM pending_actions WHERE account_id = ?",
            arrayOf(accountId.toString())
        ).use { c ->
            buildSet {
                while (c.moveToNext()) add(c.getString(0))
            }
        }

        val nowMs = System.currentTimeMillis()
        db.beginTransaction()
        try {
            for (item in incoming) {
                val resolvedThumb = item.thumbnailUrl?.takeIf { it.isNotBlank() }
                    ?: HtmlArticleParser.extractFirstImageUrl(item.contentHtml, item.articleUrl)

                val existing = db.rawQuery(
                    "SELECT id, changed_at, length(content_html), is_unread, is_starred FROM entries WHERE account_id = ? AND remote_id = ? LIMIT 1",
                    arrayOf(accountId.toString(), item.remoteId)
                ).use { c ->
                    if (c.moveToFirst()) {
                        ExistingRow(
                            id = c.getLong(0),
                            changedAt = c.getString(1),
                            contentHtmlLength = c.getInt(2),
                            isUnread = c.getInt(3) != 0,
                            isStarred = c.getInt(4) != 0
                        )
                    } else null
                }

                val tagsCsv = item.tags.map { it.trim() }.filter { it.isNotEmpty() }.distinct().joinToString("\t")
                if (existing == null) {
                    val cv = ContentValues().apply {
                        put("account_id", accountId)
                        put("remote_id", item.remoteId)
                        put("feed_id", item.feedId)
                        put("title", item.title)
                        put("author", item.author)
                        put("article_url", item.articleUrl)
                        put("summary", item.summary)
                        put("content_html", item.contentHtml)
                        put("thumbnail_url", resolvedThumb)
                        put("published_ms", item.publishedEpochMs)
                        put("changed_at", item.changedAt)
                        put("reading_minutes", HtmlArticleParser.estimateReadingMinutes(item.contentHtml))
                        put("is_unread", if (item.isUnread) 1 else 0)
                        put("is_starred", if (item.isStarred) 1 else 0)
                        put("publisher_site", item.publisherSite)
                        put("tags_text", tagsCsv)
                    }
                    db.insertWithOnConflict("entries", null, cv, SQLiteDatabase.CONFLICT_IGNORE)
                } else {
                    val cv = ContentValues().apply {
                        put("feed_id", item.feedId)
                        if (item.publisherSite.isNotBlank()) put("publisher_site", item.publisherSite)
                        put("tags_text", tagsCsv)
                        if (!resolvedThumb.isNullOrBlank()) put("thumbnail_url", resolvedThumb)
                    }
                    val locallyProtected = isProtectedByRecentLocalMutation(accountId, item.remoteId, nowMs)
                    if (item.authoritativeStatusFromServer &&
                        item.remoteId !in pendingRemoteIds &&
                        !locallyProtected
                    ) {
                        cv.put("is_unread", if (item.isUnread) 1 else 0)
                        cv.put("is_starred", if (item.isStarred) 1 else 0)
                    }
                    if (shouldRefreshEntryContentByLength(
                            existingChangedAt = existing.changedAt,
                            existingHtmlLength = existing.contentHtmlLength,
                            incomingChangedAt = item.changedAt,
                            incomingHtml = item.contentHtml,
                            syncChangedContent = syncChangedContent
                        )
                    ) {
                        cv.put("title", item.title)
                        cv.put("summary", item.summary)
                        cv.put("content_html", item.contentHtml)
                        cv.put("changed_at", item.changedAt)
                        cv.put("reading_minutes", HtmlArticleParser.estimateReadingMinutes(item.contentHtml))
                    }
                    if (cv.size() > 0) {
                        db.update("entries", cv, "id = ?", arrayOf(existing.id.toString()))
                    }
                }
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        bumpRevision()
    }

    /**
     * Authoritative unread reconciliation for Miniflux / Feedbin / Inoreader so local unread counts
     * never drift upward when articles were read on Mac/iPhone Reeder.
     */
    fun reconcileAuthoritativeUnreadIds(accountId: Long, serverUnreadRemoteIds: Set<String>) {
        val db = writableDatabase
        val pendingRemoteIds = db.rawQuery(
            "SELECT DISTINCT entry_remote_id FROM pending_actions WHERE account_id = ?",
            arrayOf(accountId.toString())
        ).use { c ->
            buildSet { while (c.moveToNext()) add(c.getString(0)) }
        }

        val localUnreadRows = mutableListOf<Pair<Long, String>>()
        db.rawQuery(
            "SELECT id, remote_id FROM entries WHERE account_id = ? AND is_unread = 1",
            arrayOf(accountId.toString())
        ).use { c ->
            while (c.moveToNext()) {
                localUnreadRows += Pair(c.getLong(0), c.getString(1))
            }
        }

        db.beginTransaction()
        try {
            val cv = ContentValues().apply { put("is_unread", 0) }
            for ((localId, remoteId) in localUnreadRows) {
                if (remoteId !in serverUnreadRemoteIds && remoteId !in pendingRemoteIds) {
                    db.update("entries", cv, "id = ?", arrayOf(localId.toString()))
                }
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        bumpRevision()
    }

    private fun readLightArticle(c: android.database.Cursor): ArticleItem {
        val articleUrl = c.getString(9)
        val storedThumb = c.getString(13)?.takeIf { it.isNotBlank() }
        val pubSite = c.getString(19).orEmpty()
        val rawTags = c.getString(20).orEmpty()
        val feedRemoteId = c.getString(21).orEmpty()
        val baseFeedIcon = c.getString(5).orEmpty()
        val effectiveFeedIcon = if (feedRemoteId.startsWith("rw2:lib:") && articleUrl.startsWith("http")) {
            app.huashan.reedflow.sync.MinifluxSyncClient.deriveOriginFaviconUrl(articleUrl)
        } else {
            baseFeedIcon
        }
        val parsedTags = if (rawTags.isBlank()) {
            emptyList()
        } else {
            rawTags.split('\t').filter { it.isNotBlank() }
        }
        return ArticleItem(
            id = c.getLong(0),
            accountId = c.getLong(1),
            remoteId = c.getString(2),
            feedId = c.getLong(3),
            feedTitle = c.getString(4),
            feedIconUrl = effectiveFeedIcon,
            folderTitle = c.getString(6),
            title = c.getString(7),
            author = c.getString(8),
            articleUrl = articleUrl,
            summary = c.getString(10).orEmpty(),
            contentHtml = c.getString(11).orEmpty(),
            fullContentHtml = c.getString(12),
            thumbnailUrl = storedThumb,
            publishedEpochMs = c.getLong(14),
            changedAt = c.getString(15),
            readingMinutes = c.getInt(16),
            isUnread = c.getInt(17) != 0,
            isStarred = c.getInt(18) != 0,
            publisherSite = pubSite,
            tags = parsedTags
        )
    }

    /**
     * Single-row primary-key lookup loading full `content_html` and `full_content_html` on demand
     * (~0.2ms) strictly for the active Reader screen or Readwise full-text export.
     */
    fun getArticleWithBody(articleId: Long): ArticleItem? = try {
        readArticleRow(articleId, inlineBodies = true)
    } catch (e: SQLiteBlobTooBigException) {
        // A row carrying megabytes of HTML does not fit in one CursorWindow (about 2 MB) and used to
        // close the app. Read the row without its bodies, then read each body in pieces.
        readArticleRow(articleId, inlineBodies = false)?.let { base ->
            val content = readTextInChunks(articleId, "content_html").orEmpty()
            base.copy(
                summary = readTextInChunks(articleId, "summary").orEmpty(),
                contentHtml = content,
                fullContentHtml = readTextInChunks(articleId, "full_content_html"),
                thumbnailUrl = base.thumbnailUrl ?: HtmlArticleParser.extractFirstImageUrl(content, base.articleUrl)
            )
        }
    }

    /** Reads one text column of an entry [BODY_CHUNK_CHARS] characters at a time; null when NULL. */
    private fun readTextInChunks(articleId: Long, column: String): String? {
        require(column in BODY_COLUMNS) { "Not a body column: $column" }
        val id = arrayOf(articleId.toString())
        val length = readableDatabase.rawQuery("SELECT length($column) FROM entries WHERE id = ?", id).use { c ->
            if (!c.moveToFirst() || c.isNull(0)) return null
            c.getLong(0)
        }
        val wanted = minOf(length, MAX_BODY_CHARS)
        val text = StringBuilder(wanted.toInt())
        var start = 1L
        while (start <= wanted) {
            val count = minOf(BODY_CHUNK_CHARS, wanted - start + 1)
            readableDatabase.rawQuery("SELECT substr($column, $start, $count) FROM entries WHERE id = ?", id).use { c ->
                if (c.moveToFirst()) text.append(c.getString(0).orEmpty())
            }
            start += count
        }
        return text.toString()
    }

    private fun readArticleRow(articleId: Long, inlineBodies: Boolean): ArticleItem? {
        val bodies = if (inlineBodies) "e.summary, e.content_html, e.full_content_html" else "'', '', NULL"
        return readableDatabase.rawQuery(
            """
            SELECT e.id, e.account_id, e.remote_id, e.feed_id, f.title, f.icon_url, f.folder_title,
                   e.title, e.author, e.article_url, $bodies,
                   e.thumbnail_url, e.published_ms, e.changed_at, e.reading_minutes, e.is_unread, e.is_starred,
                   e.publisher_site, e.tags_text, f.remote_id
            FROM entries e
            JOIN feeds f ON f.id = e.feed_id
            WHERE e.id = ?
            LIMIT 1
            """.trimIndent(),
            arrayOf(articleId.toString())
        ).use { c ->
            if (!c.moveToFirst()) return@use null
            val articleUrl = c.getString(9)
            val contentHtml = c.getString(11).orEmpty()
            val storedThumb = c.getString(13)?.takeIf { it.isNotBlank() }
                ?: HtmlArticleParser.extractFirstImageUrl(contentHtml, articleUrl)
            val pubSite = c.getString(19).orEmpty()
            val rawTags = c.getString(20).orEmpty()
            val feedRemoteId = c.getString(21).orEmpty()
            val baseFeedIcon = c.getString(5).orEmpty()
            val effectiveFeedIcon = if (feedRemoteId.startsWith("rw2:lib:") && articleUrl.startsWith("http")) {
                app.huashan.reedflow.sync.MinifluxSyncClient.deriveOriginFaviconUrl(articleUrl)
            } else {
                baseFeedIcon
            }
            val parsedTags = if (rawTags.isBlank()) {
                emptyList()
            } else {
                rawTags.split('\t').filter { it.isNotBlank() }
            }
            ArticleItem(
                id = c.getLong(0),
                accountId = c.getLong(1),
                remoteId = c.getString(2),
                feedId = c.getLong(3),
                feedTitle = c.getString(4),
                feedIconUrl = effectiveFeedIcon,
                folderTitle = c.getString(6),
                title = c.getString(7),
                author = c.getString(8),
                articleUrl = articleUrl,
                summary = c.getString(10),
                contentHtml = contentHtml,
                fullContentHtml = c.getString(12),
                thumbnailUrl = storedThumb,
                publishedEpochMs = c.getLong(14),
                changedAt = c.getString(15),
                readingMinutes = c.getInt(16),
                isUnread = c.getInt(17) != 0,
                isStarred = c.getInt(18) != 0,
                publisherSite = pubSite,
                tags = parsedTags
            )
        }
    }

    /**
     * One-time safe row-by-row backfill for any legacy rows missing `thumbnail_url` (queries 1 row
     * at a time by primary key so `CursorWindow` never overflows).
     */
    fun backfillMissingThumbnailsSafely(maxRows: Int = 250) {
        val candidateIds = mutableListOf<Long>()
        readableDatabase.rawQuery(
            """
            SELECT id FROM entries
            WHERE (thumbnail_url IS NULL OR thumbnail_url = '')
              AND content_html LIKE '%<img%'
            ORDER BY published_ms DESC
            LIMIT ?
            """.trimIndent(),
            arrayOf(maxRows.toString())
        ).use { c ->
            while (c.moveToNext()) candidateIds += c.getLong(0)
        }
        if (candidateIds.isEmpty()) return

        var updatedAny = false
        val db = writableDatabase
        for (id in candidateIds) {
            val pair = readableDatabase.rawQuery(
                "SELECT article_url, substr(content_html, 1, 16384) FROM entries WHERE id = ? LIMIT 1",
                arrayOf(id.toString())
            ).use { c ->
                if (c.moveToFirst()) c.getString(0).orEmpty() to c.getString(1).orEmpty() else null
            } ?: continue
            val thumb = HtmlArticleParser.extractFirstImageUrl(pair.second, pair.first)
            if (!thumb.isNullOrBlank()) {
                val cv = ContentValues().apply { put("thumbnail_url", thumb) }
                db.update("entries", cv, "id = ?", arrayOf(id.toString()))
                updatedAny = true
            }
        }
        if (updatedAny) bumpRevision()
    }

    fun setArticleUnread(article: ArticleItem, unread: Boolean, enqueueRemoteSync: Boolean = true) {
        recordLocalMutation(article.accountId, article.remoteId)
        val db = writableDatabase
        val cv = ContentValues().apply { put("is_unread", if (unread) 1 else 0) }
        val updated = db.update("entries", cv, "id = ? AND is_unread != ?", arrayOf(article.id.toString(), if (unread) "1" else "0"))
        if (updated > 0) {
            val delta = if (unread) 1 else -1
            db.execSQL(
                "UPDATE feeds SET server_unread_count = MAX(0, server_unread_count + ?) WHERE id = ? AND server_unread_count >= 0",
                arrayOf<Any>(delta, article.feedId)
            )
        }
        if (enqueueRemoteSync) {
            enqueueIfCloudAccount(
                article.accountId,
                article.remoteId,
                if (unread) PendingSyncOperation.MARK_UNREAD else PendingSyncOperation.MARK_READ
            )
        }
        bumpRevision()
    }

    fun setFeedServerUnreadCount(feedId: Long, count: Int) {
        if (count < 0) return
        writableDatabase.execSQL(
            "UPDATE feeds SET server_unread_count = ? WHERE id = ?",
            arrayOf<Any>(count, feedId)
        )
        bumpRevision()
    }

    fun zeroFeedServerUnreadCount(feedId: Long) {
        writableDatabase.execSQL(
            "UPDATE feeds SET server_unread_count = 0 WHERE id = ? AND server_unread_count >= 0",
            arrayOf<Any>(feedId)
        )
        bumpRevision()
    }

    fun markArticlesReadBatch(articles: List<ArticleItem>, notifyMessage: Boolean = true): Int {
        if (articles.isEmpty()) return 0
        val db = writableDatabase
        var markedCount = 0
        db.beginTransaction()
        try {
            val cv = ContentValues().apply { put("is_unread", 0) }
            for (art in articles) {
                if (art.isUnread) {
                    recordLocalMutation(art.accountId, art.remoteId)
                    val updated = db.update("entries", cv, "id = ? AND is_unread = 1", arrayOf(art.id.toString()))
                    if (updated > 0) {
                        markedCount++
                        db.execSQL(
                            "UPDATE feeds SET server_unread_count = MAX(0, server_unread_count - 1) WHERE id = ? AND server_unread_count >= 0",
                            arrayOf<Any>(art.feedId)
                        )
                        enqueueIfCloudAccountInTx(db, art.accountId, art.remoteId, PendingSyncOperation.MARK_READ)
                    }
                }
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        if (markedCount > 0 && notifyMessage) {
            bumpRevision()
        } else if (markedCount > 0) {
            bumpRevision()
        }
        return markedCount
    }

    fun setArticleStarred(article: ArticleItem, starred: Boolean, enqueueRemoteSync: Boolean = true) {
        recordLocalMutation(article.accountId, article.remoteId)
        val cv = ContentValues().apply { put("is_starred", if (starred) 1 else 0) }
        writableDatabase.update("entries", cv, "id = ?", arrayOf(article.id.toString()))
        if (enqueueRemoteSync) {
            enqueueIfCloudAccount(
                article.accountId,
                article.remoteId,
                if (starred) PendingSyncOperation.STAR else PendingSyncOperation.UNSTAR
            )
        }
        bumpRevision()
    }

    fun saveExtractedFullText(articleId: Long, fullHtml: String?) {
        val cv = ContentValues().apply {
            if (fullHtml == null) putNull("full_content_html") else put("full_content_html", fullHtml)
            if (!fullHtml.isNullOrBlank()) {
                put("reading_minutes", HtmlArticleParser.estimateReadingMinutes(fullHtml))
            }
        }
        writableDatabase.update("entries", cv, "id = ?", arrayOf(articleId.toString()))
        bumpRevision()
    }

    fun getPendingActions(accountId: Long): List<PendingSyncRecord> {
        val out = mutableListOf<PendingSyncRecord>()
        readableDatabase.rawQuery(
            "SELECT id, account_id, entry_remote_id, operation FROM pending_actions WHERE account_id = ? ORDER BY id ASC",
            arrayOf(accountId.toString())
        ).use { c ->
            while (c.moveToNext()) {
                val code = c.getString(3)
                val op = PendingSyncOperation.entries.firstOrNull { it.code == code } ?: continue
                out += PendingSyncRecord(
                    id = c.getLong(0),
                    accountId = c.getLong(1),
                    entryRemoteId = c.getString(2),
                    operation = op
                )
            }
        }
        return out
    }

    fun deletePendingActions(ids: List<Long>) {
        if (ids.isEmpty()) return
        val db = writableDatabase
        db.beginTransaction()
        try {
            for (id in ids) {
                db.delete("pending_actions", "id = ?", arrayOf(id.toString()))
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun clearExtractedCache() {
        val cv = ContentValues().apply { putNull("full_content_html") }
        writableDatabase.update("entries", cv, null, null)
        bumpRevision()
    }

    private fun enqueueIfCloudAccount(accountId: Long, remoteId: String, op: PendingSyncOperation) {
        enqueueIfCloudAccountInTx(writableDatabase, accountId, remoteId, op)
    }

    private fun enqueueIfCloudAccountInTx(
        db: SQLiteDatabase,
        accountId: Long,
        remoteId: String,
        op: PendingSyncOperation
    ) {
        val provider = db.rawQuery(
            "SELECT provider FROM accounts WHERE id = ? LIMIT 1",
            arrayOf(accountId.toString())
        ).use { if (it.moveToFirst()) AccountProvider.fromId(it.getString(0)) else AccountProvider.LOCAL }
        if (provider == AccountProvider.LOCAL) return

        val cv = ContentValues().apply {
            put("account_id", accountId)
            put("entry_remote_id", remoteId)
            put("operation", op.code)
            put("created_ms", System.currentTimeMillis())
        }
        db.insert("pending_actions", null, cv)
    }

    private data class ExistingRow(
        val id: Long,
        val changedAt: String,
        val contentHtmlLength: Int,
        val isUnread: Boolean,
        val isStarred: Boolean
    )

    private fun seedInitialLocalShowcase(db: SQLiteDatabase) {
        val accountId = db.insert(
            "accounts",
            null,
            ContentValues().apply {
                put("provider", AccountProvider.LOCAL.id)
                put("title", "On-Device Local RSS")
                put("server_url", "")
                put("username", "")
                put("auth_mode", MinifluxAuthMode.API_TOKEN.name)
                put("last_synced_ms", System.currentTimeMillis())
                put("is_enabled", 1)
            }
        )

        fun insertFeed(folder: String, title: String, feedUrl: String, siteUrl: String): Long =
            db.insert(
                "feeds",
                null,
                ContentValues().apply {
                    put("account_id", accountId)
                    put("remote_id", feedUrl)
                    put("folder_title", folder)
                    put("title", title)
                    put("feed_url", feedUrl)
                    put("site_url", siteUrl)
                    put("icon_url", "")
                }
            )

        val sspaiId = insertFeed("中文资讯", "少数派", "https://sspai.com/feed", "https://sspai.com")
        val appinnId = insertFeed("中文资讯", "小众软件", "https://feeds.appinn.com/appinns/", "https://www.appinn.com")
        val ruanyfId = insertFeed("中文资讯", "阮一峰的网络日志", "https://www.ruanyifeng.com/blog/atom.xml", "https://www.ruanyifeng.com/blog/")
        val dfId = insertFeed("AI · 前沿", "Daring Fireball", "https://daringfireball.net/feeds/json", "https://daringfireball.net")
        val dwarkeshId = insertFeed("AI · 前沿", "dwarkesh.com", "https://www.dwarkeshpatel.com/feed", "https://www.dwarkeshpatel.com")

        val now = System.currentTimeMillis()
        val hour = 3_600_000L

        fun insertEntry(
            feedId: Long,
            remoteId: String,
            title: String,
            author: String,
            url: String,
            summary: String,
            html: String,
            publishedMs: Long,
            unread: Boolean = true,
            starred: Boolean = false
        ) {
            db.insert(
                "entries",
                null,
                ContentValues().apply {
                    put("account_id", accountId)
                    put("remote_id", remoteId)
                    put("feed_id", feedId)
                    put("title", title)
                    put("author", author)
                    put("article_url", url)
                    put("summary", summary)
                    put("content_html", html)
                    put("published_ms", publishedMs)
                    put("changed_at", publishedMs.toString())
                    put("reading_minutes", HtmlArticleParser.estimateReadingMinutes(html))
                    put("is_unread", if (unread) 1 else 0)
                    put("is_starred", if (starred) 1 else 0)
                }
            )
        }

        insertEntry(
            feedId = sspaiId,
            remoteId = "seed-sspai-1",
            title = "在 Android 上重塑安静的阅读流：极简排版与自在阅读",
            author = "少数派编辑部",
            url = "https://sspai.com",
            summary = "去掉信息流里的卡片边框与高饱和度按钮后，文字本身的节奏与留白重新成为阅读体验的核心。",
            html = """
                <p>好的阅读器应当像一张安静的纸，隐退在作者的文字背后。当界面去掉层层套娃的卡片边框与刺眼的高饱和品牌按钮，只保留三阶哑光中性灰底色时，你的注意力才真正回到了内容本身。</p>
                <blockquote>阅读不是清理待办红点的任务，而是一段完全由你自己掌控节奏的思考时间。</blockquote>
                <h2>选一款读得舒服的字体</h2>
                <p>默认的思源黑体笔画清晰，适合中英混排。想换成手写楷书的风格，可以在阅读菜单下载霞鹜文楷屏幕阅读版（LXGW WenKai Screen），也可以导入自己的字体文件。</p>
                <p>如果你连接了自建的 Miniflux Docker 服务，ReedFlow 会直接通过原生 REST API v1（/v1/entries）同步订阅与阅读状态，并基于 changed_at 自动更新后台 crawler 补抓后的完整正文。</p>
            """.trimIndent(),
            publishedMs = now - 25 * 60_000L,
            unread = true,
            starred = true
        )

        insertEntry(
            feedId = dfId,
            remoteId = "seed-df-1",
            title = "Quiet Software and Tactile Reading Flows in an Algorithmic Era",
            author = "John Gruber",
            url = "https://daringfireball.net",
            summary = "Why local-first speed, restrained monochrome surfaces, and predictable single-hand gestures outlast noisy feeds.",
            html = """
                <p>There is a distinct, almost physical relief when you open an application that asks nothing of you. No engagement metrics, no algorithmic nudges, and no infinite scroll engineered to fracture your afternoon.</p>
                <blockquote>Great feed readers disappear behind the writing, leaving only the author's voice and your attention.</blockquote>
                <p>Tactile, single-hand gestures restore a sense of ownership over daily reading. Tap the BR button in the top bar to test Bionic Reading word-stem highlighting on English passages, or swipe horizontally on timeline rows to mark items read and starred.</p>
            """.trimIndent(),
            publishedMs = now - 2 * hour,
            unread = true,
            starred = true
        )

        insertEntry(
            feedId = appinnId,
            remoteId = "seed-appinn-1",
            title = "自托管 RSS 实践：用 Docker 部署轻量级 Miniflux 并开启服务端全文抓取",
            author = "青小蛙",
            url = "https://www.appinn.com",
            summary = "仅需几十 MB 内存即可运行 Go 单二进制与 PostgreSQL，配合原生 API 彻底告别多端未读数漂移。",
            html = """
                <p>对于重度 RSS 用户来说，使用 Docker 自建 Miniflux 是目前最省心且资源占用极低的方案。单容器加上 PostgreSQL 内存占用仅约 60 MB，同时拥有清晰的原生 REST API v1。</p>
                <p>在 ReedFlow 的「Add & Accounts → Connect Miniflux」页面填入你的服务地址与 API Token（密钥通过 Android Keystore 硬件级加密保存），即可一键同步全部分类与未读文章。</p>
            """.trimIndent(),
            publishedMs = now - 5 * hour,
            unread = true,
            starred = false
        )

        insertEntry(
            feedId = dwarkeshId,
            remoteId = "seed-dwarkesh-1",
            title = "Scaling Laws, Reasoning Horizons, and the Next Decade of Compute",
            author = "Dwarkesh Patel",
            url = "https://www.dwarkeshpatel.com",
            summary = "Why inference-time compute budgets are shifting the bottleneck from pre-training cluster scale to algorithmic verification.",
            html = """
                <p>Over the past two years, the shape of frontier model progress has shifted from pure pre-training parameter scaling toward test-time search and verifiable reasoning loops.</p>
                <p>Open syndication protocols like RSS, Atom, and JSON Feed remain the cleanest way to follow long-form technical essays directly from researchers without intermediary platform noise.</p>
            """.trimIndent(),
            publishedMs = now - 26 * hour,
            unread = true,
            starred = false
        )

        insertEntry(
            feedId = ruanyfId,
            remoteId = "seed-ruanyf-1",
            title = "科技爱好者周刊：独立写作与开放协议的回归",
            author = "阮一峰",
            url = "https://www.ruanyifeng.com/blog/",
            summary = "记录每周值得分享的科技内容，探讨个人博客、OPML 自由迁移与纯文本工作流的长期价值。",
            html = """
                <p>开放协议最大的价值在于可迁移性。无论你使用本地离线订阅还是云端聚合服务，一份标准的 OPML 文件都能让你随时带走所有精心挑选的信息源。</p>
            """.trimIndent(),
            publishedMs = now - 30 * hour,
            unread = false,
            starred = false
        )
    }

    companion object {
        private const val SCHEMA_VERSION = 4

        /** At most 1.6 MB even for 4-byte characters, so each piece fits in a 2 MB CursorWindow. */
        private const val BODY_CHUNK_CHARS = 400_000L
        /** Longer bodies are cut here rather than risk running out of memory while rendering. */
        private const val MAX_BODY_CHARS = 6_000_000L
        private val BODY_COLUMNS = setOf("summary", "content_html", "full_content_html")

        /**
         * Timeline row projection. Never selects the multi-megabyte `content_html` /
         * `full_content_html` bodies (only small markers) and caps the summary preview, so paging
         * through thousands of rows stays far below Android's 2 MB CursorWindow.
         */
        internal const val LIGHT_ARTICLE_COLUMNS = """
            e.id, e.account_id, e.remote_id, e.feed_id, f.title, f.icon_url, f.folder_title,
            e.title, e.author, e.article_url, substr(e.summary, 1, 600),
            CASE WHEN e.content_html LIKE '<!--rw-summary-->%' THEN '<!--rw-summary-->' ELSE '' END,
            CASE WHEN e.full_content_html IS NOT NULL AND length(e.full_content_html) > 0 THEN '1' ELSE NULL END,
            e.thumbnail_url, e.published_ms, e.changed_at, e.reading_minutes, e.is_unread, e.is_starred,
            e.publisher_site, e.tags_text, f.remote_id
        """

        /** Indexes for per-account / per-feed timelines and the directory's per-feed counters. */
        internal val TIMELINE_INDEX_SQL = listOf(
            // Covers the directory's per-feed unread / starred / total counters without row reads.
            "CREATE INDEX IF NOT EXISTS idx_entries_feed_counts ON entries(feed_id, is_unread, is_starred)",
            // Feed and account timelines walk these in published order and stop at the page LIMIT.
            "CREATE INDEX IF NOT EXISTS idx_entries_feed_time ON entries(feed_id, published_ms)",
            "CREATE INDEX IF NOT EXISTS idx_entries_account_time ON entries(account_id, published_ms)"
        )

        /**
         * Pure helper for testing Miniflux / server-crawler full-text enrichment refresh behavior.
         * Solves Reeder Classic's stale-summary caching bug when Miniflux updates an entry in-place.
         */
        fun shouldRefreshEntryContent(
            existingChangedAt: String,
            existingHtml: String,
            incomingChangedAt: String,
            incomingHtml: String,
            syncChangedContent: Boolean
        ): Boolean = shouldRefreshEntryContentByLength(
            existingChangedAt = existingChangedAt,
            existingHtmlLength = existingHtml.length,
            incomingChangedAt = incomingChangedAt,
            incomingHtml = incomingHtml,
            syncChangedContent = syncChangedContent
        )

        fun shouldRefreshEntryContentByLength(
            existingChangedAt: String,
            existingHtmlLength: Int,
            incomingChangedAt: String,
            incomingHtml: String,
            syncChangedContent: Boolean
        ): Boolean {
            if (!syncChangedContent) return false
            if (incomingHtml.isBlank()) return false
            val changedTimestampDiffers = incomingChangedAt.isNotBlank() &&
                incomingChangedAt != existingChangedAt
            val significantlyRicherHtml = incomingHtml.length > existingHtmlLength + 64
            return changedTimestampDiffers || significantlyRicherHtml
        }
    }
}
