package app.huashan.reedflow.data

import app.huashan.reedflow.model.FeedFilter
import app.huashan.reedflow.model.TimelineScope

/**
 * Everything that decides which rows a timeline shows. The timeline is queried straight from
 * SQLite with these conditions (plus a page LIMIT), so a folder with 1,800 unread entries is never
 * hidden by a global "newest N rows" window shared across accounts and feeds.
 */
data class TimelineQuery(
    val accountId: Long?,
    val scope: TimelineScope,
    val filter: FeedFilter,
    val searchQuery: String = "",
    val sessionReadIds: Set<Long> = emptySet(),
    val oldestFirst: Boolean = false,
    val todayStartMs: Long = 0L,
    val todayEndMs: Long = Long.MAX_VALUE
)

data class TimelineSql(
    /** Conditions over `entries e JOIN feeds f ON f.id = e.feed_id`, without the `WHERE` keyword. */
    val whereClause: String,
    val args: List<String>,
    val orderClause: String
)

object TimelineSqlBuilder {

    fun isArchiveScope(scope: TimelineScope): Boolean =
        (scope is TimelineScope.ReadwiseLocation && scope.locationKey == "archive") ||
            (scope is TimelineScope.Feed && scope.feedTitle.equals("Archive", ignoreCase = true))

    /**
     * @param onlyUnread adds `e.is_unread = 1` on top of the view's own conditions (used by
     *   "Mark All as Read", which must touch exactly the unread rows of the current view).
     */
    fun build(q: TimelineQuery, onlyUnread: Boolean = false): TimelineSql {
        val conds = ArrayList<String>()
        val args = ArrayList<String>()

        q.accountId?.let {
            conds += "e.account_id = ?"
            args += it.toString()
        }

        val scopeConds = ArrayList<String>()
        val scopeArgs = ArrayList<String>()
        when (val scope = q.scope) {
            TimelineScope.AllUnread, TimelineScope.AllItems -> Unit
            TimelineScope.Starred -> scopeConds += "e.is_starred = 1"
            TimelineScope.Today -> {
                scopeConds += "e.published_ms >= ? AND e.published_ms < ?"
                scopeArgs += q.todayStartMs.toString()
                scopeArgs += q.todayEndMs.toString()
            }
            is TimelineScope.Folder -> {
                scopeConds += "f.folder_title = ? COLLATE NOCASE"
                scopeArgs += scope.folderName
            }
            is TimelineScope.Feed -> {
                scopeConds += "e.feed_id = ?"
                scopeArgs += scope.feedId.toString()
            }
            is TimelineScope.ReadwiseLocation -> {
                scopeConds += "f.folder_title != 'Feed'"
                when (scope.locationKey) {
                    "new" -> scopeConds += "lower(f.title) = 'inbox'"
                    "later" -> scopeConds += "lower(f.title) IN ('later', 'shortlist')"
                    "archive" -> scopeConds += "lower(f.title) = 'archive'"
                    else -> Unit
                }
            }
            is TimelineScope.ReadwiseTag -> if (scope.tagName.isBlank()) {
                scopeConds += "e.tags_text != ''"
            } else {
                // tags_text is TAB-separated; wrap both sides in TABs for an exact tag match.
                scopeConds += "instr(char(9) || lower(e.tags_text) || char(9), ?) > 0"
                scopeArgs += "\t" + asciiLower(scope.tagName.trim()) + "\t"
            }
        }

        if (scopeConds.isNotEmpty()) {
            val scopeSql = scopeConds.joinToString(" AND ")
            val keepIds = q.sessionReadIds
            conds += if (keepIds.isEmpty() || onlyUnread) {
                scopeSql
            } else {
                // Rows read during this visit stay in the view even after they left its scope, e.g. a
                // Readwise Inbox document that moved to Archive when it was read; otherwise the reader
                // loses its previous/next article. Long ids, so inlining is injection-safe.
                "(($scopeSql) OR e.id IN (${keepIds.joinToString(",")}))"
            }
            args += scopeArgs
        }

        val archive = isArchiveScope(q.scope)
        when {
            q.filter == FeedFilter.STARRED -> conds += "e.is_starred = 1"
            archive -> Unit
            q.filter == FeedFilter.UNREAD -> {
                val keepIds = q.sessionReadIds
                conds += if (keepIds.isEmpty() || onlyUnread) {
                    "e.is_unread = 1"
                } else {
                    // Rows read during this visit stay visible (dimmed) until the user leaves.
                    // Ids are Longs, so inlining them is injection-safe and avoids the 999-arg cap.
                    "(e.is_unread = 1 OR e.id IN (${keepIds.joinToString(",")}))"
                }
            }
            else -> Unit
        }
        if (onlyUnread && !(q.filter == FeedFilter.UNREAD && !archive)) {
            conds += "e.is_unread = 1"
        }

        val needle = q.searchQuery.trim()
        if (needle.isNotEmpty()) {
            val pattern = "%" + escapeLike(needle) + "%"
            conds += "(e.title LIKE ? ESCAPE '\\' OR e.summary LIKE ? ESCAPE '\\' OR f.title LIKE ? ESCAPE '\\')"
            args += pattern
            args += pattern
            args += pattern
        }

        val order = if (q.oldestFirst) {
            "e.published_ms ASC, e.id ASC"
        } else {
            "e.published_ms DESC, e.id DESC"
        }
        return TimelineSql(
            whereClause = if (conds.isEmpty()) "1" else conds.joinToString(" AND "),
            args = args,
            orderClause = order
        )
    }

    internal fun escapeLike(raw: String): String = buildString(raw.length + 4) {
        for (ch in raw) {
            if (ch == '\\' || ch == '%' || ch == '_') append('\\')
            append(ch)
        }
    }

    /** SQLite's lower() only folds ASCII, so fold only ASCII here too to keep both sides equal. */
    internal fun asciiLower(raw: String): String = buildString(raw.length) {
        for (ch in raw) append(if (ch in 'A'..'Z') ch + 32 else ch)
    }
}
