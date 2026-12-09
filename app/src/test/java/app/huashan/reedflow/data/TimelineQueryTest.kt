package app.huashan.reedflow.data

import app.huashan.reedflow.model.FeedFilter
import app.huashan.reedflow.model.TimelineScope
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.sql.Connection
import java.sql.DriverManager

/**
 * Runs the timeline SQL against a real SQLite engine (sqlite-jdbc) with the app's entries/feeds
 * columns. Arguments are bound as strings exactly like Android's `rawQuery(sql, String[])`.
 */
class TimelineQueryTest {

    private lateinit var conn: Connection

    @Before
    fun setUp() {
        conn = DriverManager.getConnection("jdbc:sqlite::memory:")
        conn.createStatement().use { st ->
            st.executeUpdate(
                """
                CREATE TABLE feeds (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    account_id INTEGER NOT NULL,
                    remote_id TEXT NOT NULL,
                    folder_title TEXT NOT NULL DEFAULT 'Subscriptions',
                    title TEXT NOT NULL,
                    feed_url TEXT NOT NULL DEFAULT '',
                    site_url TEXT NOT NULL DEFAULT '',
                    icon_url TEXT NOT NULL DEFAULT '',
                    server_unread_count INTEGER NOT NULL DEFAULT -1
                )
                """.trimIndent()
            )
            st.executeUpdate(
                """
                CREATE TABLE entries (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    account_id INTEGER NOT NULL,
                    remote_id TEXT NOT NULL,
                    feed_id INTEGER NOT NULL,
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
                    tags_text TEXT NOT NULL DEFAULT ''
                )
                """.trimIndent()
            )
            ReedFlowDatabase.TIMELINE_INDEX_SQL.forEach { st.executeUpdate(it) }
        }

        // Account 1 = Miniflux: 足球 (feed 1) + 科技 (feed 2)
        feed(1, account = 1, folder = "足球", title = "虎扑")
        feed(2, account = 1, folder = "科技", title = "少数派")
        // Account 2 = Readwise queues + a busy Feed section
        feed(3, account = 2, folder = "Articles", title = "Inbox")
        feed(4, account = 2, folder = "Articles", title = "Shortlist")
        feed(5, account = 2, folder = "Articles", title = "Archive")
        feed(6, account = 2, folder = "Feed", title = "Inbox")

        entry(1, account = 1, feed = 1, title = "老比赛", published = 1_000, unread = true)
        entry(2, account = 1, feed = 1, title = "中场 100% 控球", published = 2_000, unread = true)
        entry(3, account = 1, feed = 1, title = "最新战报", published = 3_000, unread = true, starred = true)
        entry(4, account = 1, feed = 1, title = "已读旧闻", published = 2_500, unread = false)
        entry(5, account = 1, feed = 2, title = "科技新闻", published = 2_600, unread = true)
        entry(6, account = 2, feed = 3, title = "RW inbox", published = 5_000, unread = true, tags = "AI\tfootball")
        entry(7, account = 2, feed = 4, title = "RW shortlist", published = 5_100, unread = true, tags = "fair")
        entry(8, account = 2, feed = 5, title = "RW archived", published = 5_200, unread = false, tags = "ai")
        entry(9, account = 2, feed = 6, title = "RW feed inbox", published = 5_300, unread = true)
        // 3,000 much newer Readwise rows: the old global "newest 2,500" window lost every 足球 row.
        conn.prepareStatement(
            "INSERT INTO entries(account_id, remote_id, feed_id, title, published_ms, is_unread) VALUES (2, ?, 6, ?, ?, 1)"
        ).use { ps ->
            for (i in 0 until 3000) {
                ps.setString(1, "bulk-$i")
                ps.setString(2, "bulk $i")
                ps.setLong(3, 10_000L + i)
                ps.addBatch()
            }
            ps.executeBatch()
        }
    }

    @After
    fun tearDown() {
        conn.close()
    }

    private fun feed(id: Long, account: Long, folder: String, title: String) {
        conn.prepareStatement(
            "INSERT INTO feeds(id, account_id, remote_id, folder_title, title) VALUES (?, ?, ?, ?, ?)"
        ).use { ps ->
            ps.setLong(1, id); ps.setLong(2, account); ps.setString(3, "f$id")
            ps.setString(4, folder); ps.setString(5, title)
            ps.executeUpdate()
        }
    }

    private fun entry(
        id: Long,
        account: Long,
        feed: Long,
        title: String,
        published: Long,
        unread: Boolean,
        starred: Boolean = false,
        tags: String = ""
    ) {
        conn.prepareStatement(
            """
            INSERT INTO entries(id, account_id, remote_id, feed_id, title, summary, published_ms, is_unread, is_starred, tags_text)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
            """.trimIndent()
        ).use { ps ->
            ps.setLong(1, id); ps.setLong(2, account); ps.setString(3, "r$id"); ps.setLong(4, feed)
            ps.setString(5, title); ps.setString(6, "summary of $title"); ps.setLong(7, published)
            ps.setInt(8, if (unread) 1 else 0); ps.setInt(9, if (starred) 1 else 0); ps.setString(10, tags)
            ps.executeUpdate()
        }
    }

    private fun ids(q: TimelineQuery, limit: Int = 300, onlyUnread: Boolean = false): List<Long> {
        val sql = TimelineSqlBuilder.build(q, onlyUnread)
        val text = """
            SELECT ${ReedFlowDatabase.LIGHT_ARTICLE_COLUMNS}
            FROM entries e JOIN feeds f ON f.id = e.feed_id
            WHERE ${sql.whereClause}
            ORDER BY ${sql.orderClause}
            LIMIT $limit
        """.trimIndent()
        return conn.prepareStatement(text).use { ps ->
            sql.args.forEachIndexed { i, a -> ps.setString(i + 1, a) }
            ps.executeQuery().use { rs -> buildList { while (rs.next()) add(rs.getLong(1)) } }
        }
    }

    private fun count(q: TimelineQuery): Int {
        val sql = TimelineSqlBuilder.build(q)
        return conn.prepareStatement(
            "SELECT COUNT(*) FROM entries e JOIN feeds f ON f.id = e.feed_id WHERE ${sql.whereClause}"
        ).use { ps ->
            sql.args.forEachIndexed { i, a -> ps.setString(i + 1, a) }
            ps.executeQuery().use { rs -> rs.next(); rs.getInt(1) }
        }
    }

    private fun q(
        scope: TimelineScope,
        filter: FeedFilter = FeedFilter.UNREAD,
        account: Long? = 1L,
        search: String = "",
        session: Set<Long> = emptySet(),
        oldestFirst: Boolean = false
    ) = TimelineQuery(
        accountId = account,
        scope = scope,
        filter = filter,
        searchQuery = search,
        sessionReadIds = session,
        oldestFirst = oldestFirst
    )

    @Test
    fun `folder unread rows are found even when another account has thousands of newer rows`() {
        val football = TimelineScope.Folder("足球")
        assertEquals(listOf(3L, 2L, 1L), ids(q(football)))
        assertEquals(3, count(q(football)))
        assertEquals(listOf(1L, 2L, 3L), ids(q(football, oldestFirst = true)))
    }

    @Test
    fun `unread filter keeps rows read during this visit and all filter shows read rows`() {
        val football = TimelineScope.Folder("足球")
        assertEquals(listOf(3L, 4L, 2L, 1L), ids(q(football, session = setOf(4L))))
        assertEquals(listOf(3L, 4L, 2L, 1L), ids(q(football, filter = FeedFilter.ALL)))
        assertEquals(listOf(3L), ids(q(football, filter = FeedFilter.STARRED)))
    }

    @Test
    fun `a readwise document read in the inbox stays in the inbox view until the visit ends`() {
        val rw = 2L
        val inbox = TimelineScope.Feed(3, "Inbox")
        // Reading it archives the document: it moves to the Archive row (feed 5) and is read.
        conn.createStatement().use { it.executeUpdate("UPDATE entries SET feed_id = 5, is_unread = 0 WHERE id = 6") }
        assertEquals(emptyList<Long>(), ids(q(inbox, account = rw)))
        // While the user is still in the Inbox it keeps its place, so the reader has a next/previous.
        assertEquals(listOf(6L), ids(q(inbox, account = rw, session = setOf(6L))))
        assertEquals(listOf(6L), ids(q(TimelineScope.ReadwiseLocation("new", "Inbox"), account = rw, session = setOf(6L))))
        // Session ids never pull rows of another account in, and Mark All as Read ignores them.
        assertEquals(emptyList<Long>(), ids(q(inbox, account = rw, session = setOf(1L))))
        assertEquals(emptyList<Long>(), ids(q(inbox, account = rw, session = setOf(6L)), onlyUnread = true))
    }

    @Test
    fun `feed scope paging and account isolation`() {
        assertEquals(listOf(3L, 2L), ids(q(TimelineScope.Feed(1, "虎扑")), limit = 2))
        assertEquals(listOf(5L), ids(q(TimelineScope.Folder("科技"))))
        // All Unread of account 1 must not include Readwise rows.
        assertEquals(listOf(3L, 5L, 2L, 1L), ids(q(TimelineScope.AllUnread)))
        assertEquals(3003, count(q(TimelineScope.AllUnread, account = 2)))
    }

    @Test
    fun `search treats percent and underscore literally`() {
        val football = TimelineScope.Folder("足球")
        assertEquals(listOf(2L), ids(q(football, search = "100%")))
        assertEquals(emptyList<Long>(), ids(q(football, search = "_")))
        assertEquals(listOf(3L), ids(q(football, search = "战报")))
    }

    @Test
    fun `readwise locations and exact tag matching`() {
        val rw = 2L
        assertEquals(listOf(6L), ids(q(TimelineScope.ReadwiseLocation("new", "Inbox"), account = rw)))
        assertEquals(listOf(7L), ids(q(TimelineScope.ReadwiseLocation("later", "Later"), account = rw)))
        // Archive ignores the Unread filter.
        assertEquals(listOf(8L), ids(q(TimelineScope.ReadwiseLocation("archive", "Archive"), account = rw)))
        // "ai" matches the tags "AI" and "ai" exactly, never the substring inside "fair".
        assertEquals(listOf(8L, 6L), ids(q(TimelineScope.ReadwiseTag("ai"), filter = FeedFilter.ALL, account = rw)))
        assertEquals(listOf(8L, 7L, 6L), ids(q(TimelineScope.ReadwiseTag(""), filter = FeedFilter.ALL, account = rw)))
    }

    @Test
    fun `mark all read selects exactly the unread rows of the view`() {
        val football = TimelineScope.Folder("足球")
        assertEquals(
            listOf(3L, 2L, 1L),
            ids(q(football, session = setOf(4L)), onlyUnread = true)
        )
        assertEquals(listOf(3L), ids(q(football, filter = FeedFilter.STARRED), onlyUnread = true))
        assertEquals(
            emptyList<Long>(),
            ids(q(TimelineScope.ReadwiseLocation("archive", "Archive"), account = 2L), onlyUnread = true)
        )
    }

    @Test
    fun `today scope uses the half-open day range`() {
        val today = TimelineQuery(
            accountId = 1L,
            scope = TimelineScope.Today,
            filter = FeedFilter.ALL,
            todayStartMs = 2_000,
            todayEndMs = 3_000
        )
        assertEquals(listOf(5L, 4L, 2L), ids(today))
    }

    @Test
    fun `like escaping and ascii folding helpers`() {
        assertEquals("100\\%\\_a\\\\b", TimelineSqlBuilder.escapeLike("100%_a\\b"))
        assertEquals("ai·Éx", TimelineSqlBuilder.asciiLower("AI·Éx"))
        assertTrue(TimelineSqlBuilder.isArchiveScope(TimelineScope.Feed(5, "Archive")))
    }
}
