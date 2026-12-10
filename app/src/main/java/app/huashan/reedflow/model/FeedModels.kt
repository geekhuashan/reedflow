package app.huashan.reedflow.model

import app.huashan.reedflow.ui.theme.AppearanceMode
import app.huashan.reedflow.ui.theme.ReaderFontChoice

enum class AccountProvider(val id: String, val displayName: String) {
    LOCAL("local", "On-Device Local RSS"),
    MINIFLUX("miniflux", "Miniflux (Self-Hosted)"),
    READWISE("readwise", "Readwise Reader"),
    FEEDBIN("feedbin", "Feedbin"),
    INOREADER("inoreader", "Inoreader");

    companion object {
        fun fromId(id: String?): AccountProvider =
            entries.firstOrNull { it.id == id } ?: LOCAL
    }
}

enum class ReadwiseSaveLocation(val apiValue: String, val label: String) {
    LATER("later", "Later (稍后读)"),
    NEW("new", "Inbox (收件箱)"),
    SHORTLIST("shortlist", "Shortlist (精选)"),
    ARCHIVE("archive", "Archive (归档)");

    companion object {
        fun fromApiValue(v: String?): ReadwiseSaveLocation =
            entries.firstOrNull { it.apiValue == v } ?: LATER
    }
}

enum class MinifluxAuthMode {
    API_TOKEN,
    BASIC_CREDENTIAL
}

enum class FeedFilter(val label: String) {
    STARRED("STARRED"),
    UNREAD("UNREAD"),
    ALL("ALL")
}

enum class ArticleSortOrder(val id: String, val label: String) {
    NEWEST_FIRST("newest_first", "从新到旧 (Newest First)"),
    OLDEST_FIRST("oldest_first", "从旧到新 (Oldest First)");

    companion object {
        fun fromId(id: String?): ArticleSortOrder =
            entries.firstOrNull { it.id == id } ?: NEWEST_FIRST
    }
}

enum class SwipeAction(val id: String, val label: String) {
    TOGGLE_READ("toggle_read", "○ Toggle Read"),
    TOGGLE_STAR("toggle_star", "☆ Toggle Star"),
    NONE("none", "Disabled");

    companion object {
        fun fromId(id: String?): SwipeAction =
            entries.firstOrNull { it.id == id } ?: TOGGLE_READ
    }
}

sealed interface TimelineScope {
    val title: String

    data object AllUnread : TimelineScope {
        override val title: String = "All Unread"
    }

    data object Starred : TimelineScope {
        override val title: String = "Starred"
    }

    data object Today : TimelineScope {
        override val title: String = "Today"
    }

    data object AllItems : TimelineScope {
        override val title: String = "All Items"
    }

    data class Folder(val folderName: String) : TimelineScope {
        override val title: String get() = folderName
    }

    data class Feed(val feedId: Long, val feedTitle: String) : TimelineScope {
        override val title: String get() = feedTitle
    }

    data class ReadwiseLocation(val locationKey: String, val displayTitle: String) : TimelineScope {
        override val title: String get() = displayTitle
    }

    data class ReadwiseTag(val tagName: String) : TimelineScope {
        override val title: String get() = if (tagName.isBlank()) "Tagged" else "#$tagName"
    }
}

data class SyncAccount(
    val id: Long,
    val provider: AccountProvider,
    val title: String,
    val serverUrl: String,
    val username: String,
    val authMode: MinifluxAuthMode = MinifluxAuthMode.API_TOKEN,
    val lastSyncedEpochMs: Long = 0L,
    val isEnabled: Boolean = true
)

data class FeedSubscription(
    val id: Long,
    val accountId: Long,
    val remoteId: String,
    val folderTitle: String,
    val title: String,
    val feedUrl: String,
    val siteUrl: String,
    val iconUrl: String,
    /** Authoritative unread count shown to the user: max(server counter, local unread rows). */
    val unreadCount: Int = 0,
    /** Unread rows actually stored on this device. */
    val localUnreadCount: Int = unreadCount,
    /** Server-side counter (e.g. Miniflux `/v1/feeds/counters`), or -1 when the source has none. */
    val serverUnreadCount: Int = -1,
    /** All rows stored on this device for this feed. */
    val totalCount: Int = 0,
    val starredCount: Int = 0
) {
    /** True when the server knows about unread entries that have not been downloaded yet. */
    val hasUndownloadedUnread: Boolean
        get() = serverUnreadCount > localUnreadCount

    /** The number a directory row shows for the active bottom filter (null = show no number). */
    fun countFor(filter: FeedFilter): Int? = when (filter) {
        FeedFilter.UNREAD -> unreadCount
        FeedFilter.STARRED -> starredCount
        FeedFilter.ALL -> null
    }
}

/** One feed row in the directory together with the number it shows for the active filter. */
data class DirectoryFeedRow(
    val feed: FeedSubscription,
    /** Null = show no number (All filter). */
    val displayCount: Int?
)

data class FolderGroup(
    val title: String,
    val rows: List<DirectoryFeedRow>,
    /** Count for the active bottom filter; null when the filter shows no numbers (All). */
    val displayCount: Int?
)

data class ArticleItem(
    val id: Long,
    val accountId: Long,
    val remoteId: String,
    val feedId: Long,
    val feedTitle: String,
    val feedIconUrl: String,
    val folderTitle: String,
    val title: String,
    val author: String,
    val articleUrl: String,
    val summary: String,
    val contentHtml: String,
    val fullContentHtml: String?,
    val thumbnailUrl: String?,
    val publishedEpochMs: Long,
    val changedAt: String,
    val readingMinutes: Int,
    val isUnread: Boolean,
    val isStarred: Boolean,
    val publisherSite: String = "",
    val tags: List<String> = emptyList()
) {
    val activeHtml: String
        get() = fullContentHtml?.takeIf { it.isNotBlank() } ?: contentHtml
}

data class ReaderPreferences(
    val appearanceMode: AppearanceMode = AppearanceMode.SYSTEM,
    val readerFontChoice: ReaderFontChoice = ReaderFontChoice.default,
    /** Optional English font for Latin letters and digits; null = same as [readerFontChoice]. */
    val readerLatinFontChoice: ReaderFontChoice? = null,
    val readerImportedCjkFontId: String? = null,
    val readerImportedLatinFontId: String? = null,
    val readerBodyBold: Boolean = false,
    val readerBodyItalic: Boolean = false,
    val readerFontSizeSp: Float = DEFAULT_FONT_SIZE_SP,
    val useDefaultFontSize: Boolean = true,
    val readerLineSpacing: Float = DEFAULT_LINE_SPACING,
    val autoHideReaderBars: Boolean = true,
    val coloredLinks: Boolean = false,
    val increaseContrast: Boolean = true,
    val useSystemFontForTitle: Boolean = false,
    val readerTitleScale: Float = DEFAULT_TITLE_SCALE,
    val readerTitleBold: Boolean = true,
    val readerTitleUppercase: Boolean = false,
    val readerTitleCentered: Boolean = false,
    /** Article titles in the list are bold (synthesized for fonts with a single weight). */
    val listTitleBold: Boolean = true,
    val bionicReadingEnabled: Boolean = false,
    val autoFullTextEnabled: Boolean = false,
    val articleSortOrder: ArticleSortOrder = ArticleSortOrder.NEWEST_FIRST,
    val markReadOnOpen: Boolean = true,
    val markReadOnScroll: Boolean = false,
    val syncChangedContent: Boolean = true,
    val useMinifluxFetchContent: Boolean = true,
    val autoSaveStarToReadwise: Boolean = true,
    val readwiseSaveLocation: ReadwiseSaveLocation = ReadwiseSaveLocation.LATER,
    val archiveReadwiseOnMarkRead: Boolean = false,
    val swipeRightAction: SwipeAction = SwipeAction.TOGGLE_READ,
    val swipeLeftAction: SwipeAction = SwipeAction.TOGGLE_STAR,
    val syncIntervalMinutes: Int = 30
) {
    val effectiveReaderFontSizeSp: Float
        get() = if (useDefaultFontSize) DEFAULT_FONT_SIZE_SP else readerFontSizeSp

    fun resetReaderAppearanceToDefaults(): ReaderPreferences = copy(
        appearanceMode = AppearanceMode.SYSTEM,
        readerFontChoice = ReaderFontChoice.default,
        readerLatinFontChoice = null,
        readerImportedCjkFontId = null,
        readerImportedLatinFontId = null,
        readerBodyBold = false,
        readerBodyItalic = false,
        readerFontSizeSp = DEFAULT_FONT_SIZE_SP,
        useDefaultFontSize = true,
        readerLineSpacing = DEFAULT_LINE_SPACING,
        autoHideReaderBars = true,
        coloredLinks = false,
        increaseContrast = true,
        useSystemFontForTitle = false,
        readerTitleScale = DEFAULT_TITLE_SCALE,
        readerTitleBold = true,
        readerTitleUppercase = false,
        readerTitleCentered = false
    )

    companion object {
        const val DEFAULT_FONT_SIZE_SP = 20.5f
        const val DEFAULT_LINE_SPACING = 1.6f
        const val DEFAULT_TITLE_SCALE = 1.45f
    }
}

enum class PendingSyncOperation(val code: String) {
    MARK_READ("mark_read"),
    MARK_UNREAD("mark_unread"),
    STAR("star"),
    UNSTAR("unstar")
}

data class DiscoveredFeedCandidate(
    val title: String,
    val feedUrl: String,
    val siteUrl: String,
    val formatLabel: String,
    val iconUrl: String = ""
)
