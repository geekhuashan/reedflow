package app.huashan.reedflow.model

enum class FeedFilter(val label: String) {
    STARRED("Starred"),
    UNREAD("Unread"),
    ALL("All")
}

data class ArticleItem(
    val id: String,
    val feedTitle: String,
    val title: String,
    val summary: String,
    val body: String,
    val publishedLabel: String,
    val readingMinutes: Int,
    val isUnread: Boolean = true,
    val isStarred: Boolean = false
)

fun List<ArticleItem>.filterBy(filter: FeedFilter): List<ArticleItem> = when (filter) {
    FeedFilter.STARRED -> filter { it.isStarred }
    FeedFilter.UNREAD -> filter { it.isUnread }
    FeedFilter.ALL -> this
}

fun List<ArticleItem>.toggleRead(articleId: String): List<ArticleItem> = map { item ->
    if (item.id == articleId) item.copy(isUnread = !item.isUnread) else item
}

fun List<ArticleItem>.markRead(articleId: String): List<ArticleItem> = map { item ->
    if (item.id == articleId) item.copy(isUnread = false) else item
}

fun List<ArticleItem>.toggleStar(articleId: String): List<ArticleItem> = map { item ->
    if (item.id == articleId) item.copy(isStarred = !item.isStarred) else item
}

object SampleFeeds {
    val initialArticles: List<ArticleItem> = listOf(
        ArticleItem(
            id = "art-1",
            feedTitle = "Daring Fireball",
            title = "Quiet Software and Tactile Reading Flows",
            summary = "Why restrained typography, predictable gestures, and local-first speed outlast noisy algorithmic feeds.",
            body = "Great feed readers disappear behind the writing. When list transitions run at full refresh rate and every article is cached locally before you open it, reading becomes calm, deliberate, and completely yours.",
            publishedLabel = "12m",
            readingMinutes = 4,
            isUnread = true,
            isStarred = true
        ),
        ArticleItem(
            id = "art-2",
            feedTitle = "Android Developers Blog",
            title = "Designing Edge-to-Edge Editorial Interfaces in Jetpack Compose",
            summary = "Balancing system bar insets, warm paper contrast, and crisp serif/sans hierarchy across phones and foldables.",
            body = "Modern Android layouts embrace edge-to-edge rendering from top status bar to navigation gesture bar. Pairing thoughtful padding with high-contrast ink tones keeps long-form articles effortless to scan.",
            publishedLabel = "1h",
            readingMinutes = 6,
            isUnread = true,
            isStarred = false
        ),
        ArticleItem(
            id = "art-3",
            feedTitle = "Stratechery",
            title = "The Enduring Value of Open Syndication Protocols",
            summary = "RSS, Atom, and JSON Feed remain the cleanest contract between independent writers and readers.",
            body = "Open syndication asks for no lock-in and no tracking script. With OPML portability and optional self-hosted sync, readers retain full ownership of their subscriptions.",
            publishedLabel = "4h",
            readingMinutes = 8,
            isUnread = false,
            isStarred = true
        )
    )
}
