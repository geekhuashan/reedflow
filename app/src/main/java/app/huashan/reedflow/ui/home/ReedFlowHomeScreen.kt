package app.huashan.reedflow.ui.home

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.huashan.reedflow.model.AccountProvider
import app.huashan.reedflow.model.ArticleItem
import app.huashan.reedflow.model.FeedFilter
import app.huashan.reedflow.model.FeedSubscription
import app.huashan.reedflow.model.FolderGroup
import app.huashan.reedflow.model.TimelineScope
import app.huashan.reedflow.ui.ReedFlowRoute
import app.huashan.reedflow.ui.ReedFlowUiState
import app.huashan.reedflow.ui.ReedFlowViewModel
import app.huashan.reedflow.ui.RemoteBitmapLoader
import app.huashan.reedflow.ui.accounts.AddAndAccountsScreen
import app.huashan.reedflow.ui.accounts.ConnectMinifluxScreen
import app.huashan.reedflow.ui.accounts.PrivacyAndLicensesScreen
import app.huashan.reedflow.ui.accounts.SettingsAndSyncScreen
import app.huashan.reedflow.ui.components.FeedFaviconBadge
import app.huashan.reedflow.ui.components.MonochromeBottomFilterStrip
import app.huashan.reedflow.ui.components.MonochromeCenterSyncPill
import app.huashan.reedflow.ui.components.MonochromeChevronDownGlyph
import app.huashan.reedflow.ui.components.MonochromeChevronLeftGlyph
import app.huashan.reedflow.ui.components.MonochromeChevronRightGlyph
import app.huashan.reedflow.ui.components.MonochromeMoreDotsGlyph
import app.huashan.reedflow.ui.components.MonochromePlusGlyph
import app.huashan.reedflow.ui.components.SwipeableTimelineRow
import app.huashan.reedflow.ui.components.TimelineLeftAvatar
import app.huashan.reedflow.ui.reader.ArticleReaderScreen
import app.huashan.reedflow.ui.theme.LocalReedFlowPalette
import kotlinx.coroutines.delay
import java.text.NumberFormat
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun ReedFlowRootApp(viewModel: ReedFlowViewModel) {
    val state by viewModel.uiState.collectAsState()
    val palette = LocalReedFlowPalette.current

    LaunchedEffect(state.statusMessage) {
        if (state.statusMessage != null) {
            delay(3000)
            viewModel.clearStatusMessage()
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        when (val route = state.route) {
            ReedFlowRoute.Subscriptions -> {
                SubscriptionsDirectoryScreen(
                    state = state,
                    bitmapLoader = viewModel.bitmapLoader,
                    onRefresh = viewModel::refreshFeeds,
                    onOpenSettings = { viewModel.navigateTo(ReedFlowRoute.SettingsAndSync) },
                    onOpenAdd = { viewModel.navigateTo(ReedFlowRoute.AddAndAccounts) },
                    onOpenScope = viewModel::openTimeline,
                    onToggleFolder = viewModel::toggleFolderExpanded,
                    onToggleAllFolders = viewModel::toggleAllFoldersExpanded,
                    onSelectBottomFilter = viewModel::setBottomFilter
                )
            }
            is ReedFlowRoute.Timeline -> {
                val visibleArticles = remember(state.articles, route.scope, state.bottomFilter, state.searchQuery) {
                    filterTimelineArticles(state.articles, route.scope, state.bottomFilter, state.searchQuery)
                }
                val authoritativeScopeUnreadCount = remember(
                    route.scope,
                    state.totalUnreadCount,
                    state.folderGroups,
                    state.feeds,
                    visibleArticles
                ) {
                    when (val sc = route.scope) {
                        TimelineScope.AllUnread -> state.totalUnreadCount
                        is TimelineScope.Folder -> state.feeds
                            .filter { it.folderTitle.equals(sc.folderName, ignoreCase = true) }
                            .sumOf { it.unreadCount }
                        is TimelineScope.Feed -> state.feeds
                            .firstOrNull { it.id == sc.feedId }?.unreadCount ?: visibleArticles.count { it.isUnread }
                        else -> visibleArticles.size
                    }
                }
                DateGroupedTimelineScreen(
                    scope = route.scope,
                    visibleArticles = visibleArticles,
                    authoritativeUnreadCount = authoritativeScopeUnreadCount,
                    state = state,
                    bitmapLoader = viewModel.bitmapLoader,
                    onBack = { viewModel.navigateTo(ReedFlowRoute.Subscriptions) },
                    onRefresh = viewModel::refreshFeeds,
                    onOpenSettings = { viewModel.navigateTo(ReedFlowRoute.SettingsAndSync) },
                    onMarkAllRead = { viewModel.markScopeRead(route.scope, visibleArticles) },
                    onToggleSearch = { viewModel.setSearchActive(!state.isSearchActive) },
                    onSearchQueryChange = viewModel::setSearchQuery,
                    onOpenArticle = { art -> viewModel.openArticle(art, route.scope) },
                    onSwipeRight = { art -> viewModel.handleSwipe(art, state.preferences.swipeRightAction) },
                    onSwipeLeft = { art -> viewModel.handleSwipe(art, state.preferences.swipeLeftAction) },
                    onSelectBottomFilter = viewModel::setBottomFilter
                )
            }
            is ReedFlowRoute.Reader -> {
                val scopeArticles = remember(state.articles, route.returnScope, state.bottomFilter) {
                    filterTimelineArticles(state.articles, route.returnScope, FeedFilter.ALL, "")
                }
                val article = state.articles.firstOrNull { it.id == route.articleId }
                if (article == null) {
                    viewModel.openTimeline(route.returnScope)
                } else {
                    val idx = scopeArticles.indexOfFirst { it.id == article.id }
                    val nextArticle = scopeArticles.getOrNull(idx + 1)
                    ArticleReaderScreen(
                        article = article,
                        preferences = state.preferences,
                        fontStatus = state.fontStatus,
                        readerFontFamily = state.activeReaderFontFamily,
                        isExtractingFullText = state.isExtractingFullText,
                        bitmapLoader = viewModel.bitmapLoader,
                        hasNextArticle = nextArticle != null,
                        onClose = { viewModel.openTimeline(route.returnScope) },
                        onToggleRead = { viewModel.toggleArticleRead(article) },
                        onToggleStar = { viewModel.toggleArticleStar(article) },
                        onToggleBionicReading = viewModel::toggleBionicReading,
                        onToggleFullText = { viewModel.toggleFullText(article) },
                        onSelectFont = viewModel::selectReaderFont,
                        onStepFontSize = viewModel::stepFontSize,
                        onSelectAppearance = viewModel::setAppearanceMode,
                        onNextArticle = {
                            if (nextArticle != null) {
                                viewModel.openArticle(nextArticle, route.returnScope)
                            }
                        }
                    )
                }
            }
            ReedFlowRoute.AddAndAccounts -> {
                val localAcct = state.accounts.firstOrNull { it.provider == AccountProvider.LOCAL }
                val localFeedCount = state.feeds.count { it.accountId == localAcct?.id }
                AddAndAccountsScreen(
                    accounts = state.accounts,
                    existingFolders = state.feeds.map { it.folderTitle }.distinct(),
                    localFeedCount = localFeedCount,
                    isDiscovering = state.isDiscoveringFeed,
                    discoveredCandidate = state.discoveredCandidate,
                    isConnectingAccount = state.isConnectingAccount,
                    bitmapLoader = viewModel.bitmapLoader,
                    onBack = { viewModel.navigateTo(ReedFlowRoute.Subscriptions) },
                    onDiscoverUrl = viewModel::discoverFeed,
                    onClearDiscovered = viewModel::clearDiscoveredCandidate,
                    onSubscribe = viewModel::subscribeDiscoveredFeed,
                    onOpenConnectMiniflux = { viewModel.navigateTo(ReedFlowRoute.ConnectMiniflux) },
                    onConnectFeedbin = viewModel::connectFeedbin,
                    onConnectInoreader = viewModel::connectInoreader,
                    onImportOpmlText = viewModel::importOpmlXml,
                    onProvideExportOpmlText = viewModel::exportOpmlXml
                )
            }
            ReedFlowRoute.ConnectMiniflux -> {
                ConnectMinifluxScreen(
                    existingAccount = state.accounts.firstOrNull { it.provider == AccountProvider.MINIFLUX },
                    preferences = state.preferences,
                    isConnecting = state.isConnectingAccount,
                    onCancel = { viewModel.navigateTo(ReedFlowRoute.SettingsAndSync) },
                    onUpdatePreference = viewModel::updatePreference,
                    onTestConnection = { url, mode, user, cred ->
                        viewModel.connectMiniflux(url, mode, user, cred, testOnly = true)
                    },
                    onVerifyAndSync = { url, mode, user, cred ->
                        viewModel.connectMiniflux(url, mode, user, cred, testOnly = false)
                    }
                )
            }
            ReedFlowRoute.SettingsAndSync -> {
                SettingsAndSyncScreen(
                    accounts = state.accounts,
                    preferences = state.preferences,
                    fontStatus = state.fontStatus,
                    cacheSizeLabel = state.cacheSizeLabel,
                    isSyncing = state.isSyncing,
                    selfUpdateEnabled = state.selfUpdateEnabled,
                    hasGithubUpdateToken = state.hasGithubUpdateToken,
                    selfUpdateStatus = state.selfUpdateStatus,
                    onBack = { viewModel.navigateTo(ReedFlowRoute.Subscriptions) },
                    onRefreshNow = viewModel::refreshFeeds,
                    onOpenAddAccounts = { viewModel.navigateTo(ReedFlowRoute.AddAndAccounts) },
                    onOpenConnectMiniflux = { viewModel.navigateTo(ReedFlowRoute.ConnectMiniflux) },
                    onRemoveAccount = viewModel::removeAccount,
                    onUpdatePreference = viewModel::updatePreference,
                    onSelectFont = viewModel::selectReaderFont,
                    onStepFontSize = viewModel::stepFontSize,
                    onImportOpmlText = viewModel::importOpmlXml,
                    onProvideExportOpmlText = viewModel::exportOpmlXml,
                    onClearCaches = viewModel::clearOfflineCaches,
                    onOpenPrivacyAndLicenses = { viewModel.navigateTo(ReedFlowRoute.PrivacyAndLicenses) },
                    onSaveGithubToken = viewModel::saveGithubUpdateToken,
                    onCheckSelfUpdate = viewModel::checkSelfUpdate,
                    onDownloadUpdate = viewModel::downloadAndInstallUpdate,
                    onInstallDownloadedApk = viewModel::installDownloadedUpdate
                )
            }
            ReedFlowRoute.PrivacyAndLicenses -> {
                PrivacyAndLicensesScreen(
                    onBack = { viewModel.navigateTo(ReedFlowRoute.SettingsAndSync) }
                )
            }
        }

        // Minimalist warm monochrome status capsule
        val msg = state.statusMessage
        if (!msg.isNullOrBlank()) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 72.dp, start = 20.dp, end = 20.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(palette.buttonBg)
                    .clickable { viewModel.clearStatusMessage() }
                    .padding(horizontal = 16.dp, vertical = 9.dp)
            ) {
                Text(
                    text = msg,
                    style = MaterialTheme.typography.labelMedium,
                    color = palette.buttonFg
                )
            }
        }
    }
}

/**
 * iOS Reeder 5 Screen 1 (`Reader` / Subscriptions Directory):
 * - Top bar: `<` (Settings)  |  `[ ↻ ]` circular #E9E8E6 pill  |  `+` (Add)
 * - Header: Bold `Reader` + `Syncing...` + centered subtle hairline
 * - Bold `Unread` + right count
 * - Bold `Folders` + right `⌄`, collapsible folder rows (`>` / `⌄`), circular feed favicons & #DEDDDB active highlight
 * - Borderless centered bottom filter strip: `★   [ ● UNREAD ]   ≡`
 */
@Composable
private fun SubscriptionsDirectoryScreen(
    state: ReedFlowUiState,
    bitmapLoader: RemoteBitmapLoader,
    onRefresh: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenAdd: () -> Unit,
    onOpenScope: (TimelineScope) -> Unit,
    onToggleFolder: (String) -> Unit,
    onToggleAllFolders: () -> Unit,
    onSelectBottomFilter: (FeedFilter) -> Unit
) {
    val palette = LocalReedFlowPalette.current
    val numFmt = remember { NumberFormat.getIntegerInstance(Locale.US) }
    var selectedFeedId by remember { mutableStateOf<Long?>(null) }

    val primaryCloud = remember(state.accounts) {
        state.accounts.firstOrNull { it.provider != AccountProvider.LOCAL }
    }
    val headerTitle = if (primaryCloud != null) "Reader" else "ReedFlow"
    val syncSubtitle = when {
        state.isSyncing -> "Syncing..."
        primaryCloud?.username?.isNotBlank() == true -> primaryCloud.username
        else -> ""
    }

    val smartLabel: String
    val smartCount: Int
    val smartScope: TimelineScope
    when (state.bottomFilter) {
        FeedFilter.STARRED -> {
            smartLabel = "Starred"
            smartCount = state.totalStarredCount
            smartScope = TimelineScope.Starred
        }
        FeedFilter.ALL -> {
            smartLabel = "All Items"
            smartCount = maxOf(state.totalUnreadCount, state.articles.size)
            smartScope = TimelineScope.AllItems
        }
        FeedFilter.UNREAD -> {
            smartLabel = "Unread"
            smartCount = state.totalUnreadCount
            smartScope = TimelineScope.AllUnread
        }
    }

    val anyExpanded = remember(state.folderGroups, state.expandedFolders) {
        state.folderGroups.any { it.title in state.expandedFolders }
    }

    Scaffold(
        containerColor = palette.directoryBg,
        topBar = {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(palette.directoryBg)
                    .statusBarsPadding()
                    .height(52.dp)
                    .padding(horizontal = 12.dp)
            ) {
                // Left: `<` opens Reeder Settings modal sheet
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .size(40.dp)
                        .clip(CircleShape)
                        .clickable(onClick = onOpenSettings),
                    contentAlignment = Alignment.Center
                ) {
                    MonochromeChevronLeftGlyph(tint = palette.secondaryInk, size = 22.dp)
                }

                // Center: Circular #E9E8E6 sync pill
                Box(modifier = Modifier.align(Alignment.Center)) {
                    MonochromeCenterSyncPill(
                        isSyncing = state.isSyncing,
                        onClick = onRefresh
                    )
                }

                // Right: `+` opens Add Feed / Account
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .size(40.dp)
                        .clip(CircleShape)
                        .clickable(onClick = onOpenAdd),
                    contentAlignment = Alignment.Center
                ) {
                    MonochromePlusGlyph(tint = palette.secondaryInk, size = 21.dp)
                }
            }
        },
        bottomBar = {
            MonochromeBottomFilterStrip(
                activeFilter = state.bottomFilter,
                backgroundColor = palette.directoryBg,
                onSelectFilter = onSelectBottomFilter
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp)
        ) {
            item(key = "header") {
                Column(modifier = Modifier.padding(horizontal = 8.dp)) {
                    Text(
                        text = headerTitle,
                        style = MaterialTheme.typography.headlineMedium.copy(
                            fontSize = 33.sp,
                            lineHeight = 38.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        color = palette.primaryInk
                    )
                    if (syncSubtitle.isNotBlank()) {
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = syncSubtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.mutedInk
                        )
                    }
                    Spacer(modifier = Modifier.height(14.dp))
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 64.dp),
                        thickness = 0.6.dp,
                        color = palette.hairline
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                }
            }

            // Bold Smart Summary Row ("Unread   9,229")
            item(key = "smart-primary") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { onOpenScope(smartScope) }
                        .padding(horizontal = 8.dp, vertical = 11.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = smartLabel,
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontWeight = FontWeight.Bold,
                            fontSize = 19.sp
                        ),
                        color = palette.primaryInk
                    )
                    Text(
                        text = numFmt.format(smartCount),
                        style = MaterialTheme.typography.titleLarge.copy(fontSize = 18.sp),
                        color = palette.mutedInk
                    )
                }
            }

            // Bold "Folders" Header Row with Collapse/Expand All Chevron
            item(key = "folders-label") {
                Spacer(modifier = Modifier.height(18.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(onClick = onToggleAllFolders)
                        .padding(horizontal = 8.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Folders",
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontWeight = FontWeight.Bold,
                            fontSize = 19.sp
                        ),
                        color = palette.primaryInk
                    )
                    if (anyExpanded) {
                        MonochromeChevronDownGlyph(tint = palette.secondaryInk, size = 14.dp)
                    } else {
                        MonochromeChevronDownGlyph(tint = palette.mutedInk, size = 14.dp)
                    }
                }
                Spacer(modifier = Modifier.height(4.dp))
            }

            state.folderGroups.forEach { group ->
                val isExpanded = group.title in state.expandedFolders
                item(key = "folder-${group.title}") {
                    FlatFolderHeaderRow(
                        group = group,
                        isExpanded = isExpanded,
                        formattedCount = numFmt.format(group.unreadCount),
                        onToggleExpand = { onToggleFolder(group.title) },
                        onOpenFolder = { onOpenScope(TimelineScope.Folder(group.title)) }
                    )
                }
                if (isExpanded) {
                    items(group.feeds, key = { "feed-${it.id}" }) { feed ->
                        FlatFeedChildRow(
                            feed = feed,
                            isSelected = selectedFeedId == feed.id,
                            formattedCount = numFmt.format(feed.unreadCount),
                            bitmapLoader = bitmapLoader,
                            onClick = {
                                selectedFeedId = feed.id
                                onOpenScope(TimelineScope.Feed(feed.id, feed.title))
                            }
                        )
                    }
                }
            }

            item(key = "bottom-spacer") {
                Spacer(modifier = Modifier.height(24.dp))
            }
        }
    }
}

@Composable
private fun FlatFolderHeaderRow(
    group: FolderGroup,
    isExpanded: Boolean,
    formattedCount: String,
    onToggleExpand: () -> Unit,
    onOpenFolder: () -> Unit
) {
    val palette = LocalReedFlowPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onOpenFolder)
            .padding(vertical = 11.dp, horizontal = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.weight(1f)
        ) {
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .clickable(onClick = onToggleExpand),
                contentAlignment = Alignment.Center
            ) {
                if (isExpanded) {
                    MonochromeChevronDownGlyph(tint = palette.secondaryInk, size = 15.dp)
                } else {
                    MonochromeChevronRightGlyph(tint = palette.secondaryInk, size = 15.dp)
                }
            }
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = group.title,
                style = MaterialTheme.typography.titleLarge,
                color = palette.primaryInk,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = formattedCount,
            style = MaterialTheme.typography.titleLarge.copy(fontSize = 17.5.sp),
            color = palette.mutedInk,
            modifier = Modifier.padding(end = 4.dp)
        )
    }
}

@Composable
private fun FlatFeedChildRow(
    feed: FeedSubscription,
    isSelected: Boolean,
    formattedCount: String,
    bitmapLoader: RemoteBitmapLoader,
    onClick: () -> Unit
) {
    val palette = LocalReedFlowPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 1.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(if (isSelected) palette.selectedRowBg else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(start = 34.dp, end = 8.dp, top = 10.dp, bottom = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.weight(1f).padding(end = 10.dp)
        ) {
            FeedFaviconBadge(
                title = feed.title,
                iconUrl = feed.iconUrl,
                loader = bitmapLoader,
                size = 24.dp,
                circular = true
            )
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = feed.title,
                style = MaterialTheme.typography.titleLarge.copy(fontSize = 17.5.sp),
                color = palette.primaryInk,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Text(
            text = formattedCount,
            style = MaterialTheme.typography.titleLarge.copy(fontSize = 17.5.sp),
            color = palette.mutedInk
        )
    }
}

/**
 * iOS Reeder 5 Screen 2 (`AI · 前沿` / Date-Grouped Timeline):
 * - Top bar: `<` on left, `···` menu on right
 * - Indented left text axis (`56.dp` start) shared by scope header, date headers, and article text
 * - Left gutter `28.dp` rounded square thumbnail/favicon aligned beside article title
 * - Uppercase feed source + 24-hour `HH:mm` timestamp + 18sp title + single-line summary
 * - Bottom 5-item thumb bar: `✔` (Mark All Read) | `★  [ ● UNREAD ]  ≡` | `🔍` (Search)
 */
@Composable
private fun DateGroupedTimelineScreen(
    scope: TimelineScope,
    visibleArticles: List<ArticleItem>,
    authoritativeUnreadCount: Int,
    state: ReedFlowUiState,
    bitmapLoader: RemoteBitmapLoader,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onOpenSettings: () -> Unit,
    onMarkAllRead: () -> Unit,
    onToggleSearch: () -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onOpenArticle: (ArticleItem) -> Unit,
    onSwipeRight: (ArticleItem) -> Unit,
    onSwipeLeft: (ArticleItem) -> Unit,
    onSelectBottomFilter: (FeedFilter) -> Unit
) {
    BackHandler(onBack = onBack)
    val palette = LocalReedFlowPalette.current
    var showOverflowMenu by remember { mutableStateOf(false) }
    val numFmt = remember { NumberFormat.getIntegerInstance(Locale.US) }

    val groupedByDate = remember(visibleArticles) {
        val zone = ZoneId.systemDefault()
        val headerFmt = DateTimeFormatter.ofPattern("EEEE, MMMM d, yyyy", Locale.US)
        visibleArticles.groupBy { item ->
            Instant.ofEpochMilli(item.publishedEpochMs)
                .atZone(zone)
                .toLocalDate()
        }.entries.sortedByDescending { it.key }.map { (date, list) ->
            date.format(headerFmt).uppercase(Locale.US) to list
        }
    }

    val subtitleLabel = remember(state.isSyncing, state.bottomFilter, authoritativeUnreadCount, visibleArticles.size) {
        when {
            state.isSyncing -> "Syncing..."
            state.bottomFilter == FeedFilter.UNREAD -> "${numFmt.format(maxOf(authoritativeUnreadCount, visibleArticles.size))} Unread Items"
            state.bottomFilter == FeedFilter.STARRED -> "${numFmt.format(visibleArticles.size)} Starred Items"
            else -> "${numFmt.format(visibleArticles.size)} Items"
        }
    }

    // Shared left text column offset: 16dp outer padding + 28dp left avatar + 12dp gap = 56dp
    val textAxisStart = 56.dp

    Scaffold(
        containerColor = palette.timelineBg,
        topBar = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(palette.timelineBg)
                    .statusBarsPadding()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .padding(horizontal = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .clickable(onClick = onBack),
                        contentAlignment = Alignment.Center
                    ) {
                        MonochromeChevronLeftGlyph(tint = palette.secondaryInk, size = 22.dp)
                    }

                    Box {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .clickable { showOverflowMenu = true },
                            contentAlignment = Alignment.Center
                        ) {
                            MonochromeMoreDotsGlyph(tint = palette.secondaryInk, size = 21.dp)
                        }
                        DropdownMenu(
                            expanded = showOverflowMenu,
                            onDismissRequest = { showOverflowMenu = false },
                            containerColor = palette.elevatedBg
                        ) {
                            DropdownMenuItem(
                                text = { Text("Sync Now", color = palette.primaryInk) },
                                onClick = {
                                    showOverflowMenu = false
                                    onRefresh()
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Mark All as Read", color = palette.primaryInk) },
                                onClick = {
                                    showOverflowMenu = false
                                    onMarkAllRead()
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Settings", color = palette.primaryInk) },
                                onClick = {
                                    showOverflowMenu = false
                                    onOpenSettings()
                                }
                            )
                        }
                    }
                }

                if (state.isSearchActive) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp, vertical = 6.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(palette.inputBg)
                            .padding(horizontal = 14.dp, vertical = 10.dp)
                    ) {
                        BasicTextField(
                            value = state.searchQuery,
                            onValueChange = onSearchQueryChange,
                            singleLine = true,
                            textStyle = TextStyle(color = palette.primaryInk, fontSize = 16.sp),
                            cursorBrush = SolidColor(palette.primaryInk),
                            modifier = Modifier.fillMaxWidth(),
                            decorationBox = { inner ->
                                if (state.searchQuery.isEmpty()) {
                                    Text("Search articles…", fontSize = 16.sp, color = palette.mutedInk)
                                }
                                inner()
                            }
                        )
                    }
                }
            }
        },
        bottomBar = {
            MonochromeBottomFilterStrip(
                activeFilter = state.bottomFilter,
                backgroundColor = palette.timelineBg,
                onSelectFilter = onSelectBottomFilter,
                onMarkAllRead = onMarkAllRead,
                onToggleSearch = onToggleSearch,
                isSearchActive = state.isSearchActive
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(bottom = 24.dp)
        ) {
            item(key = "timeline-title") {
                Column(
                    modifier = Modifier.padding(
                        start = textAxisStart,
                        end = 18.dp,
                        top = 6.dp,
                        bottom = 14.dp
                    )
                ) {
                    Text(
                        text = scope.title,
                        style = MaterialTheme.typography.headlineMedium.copy(
                            fontSize = 25.sp,
                            lineHeight = 31.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        color = palette.primaryInk
                    )
                    Spacer(modifier = Modifier.height(3.dp))
                    Text(
                        text = subtitleLabel,
                        style = MaterialTheme.typography.labelMedium.copy(fontSize = 14.5.sp),
                        color = palette.mutedInk
                    )
                }
            }

            if (visibleArticles.isEmpty()) {
                item(key = "empty") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(260.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "No Items",
                            style = MaterialTheme.typography.bodyMedium,
                            color = palette.mutedInk
                        )
                    }
                }
            } else {
                groupedByDate.forEachIndexed { groupIdx, (dateHeader, itemsInDate) ->
                    item(key = "date-$dateHeader") {
                        Spacer(modifier = Modifier.height(if (groupIdx == 0) 6.dp else 24.dp))
                        Text(
                            text = dateHeader,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                letterSpacing = 0.2.sp
                            ),
                            color = palette.secondaryInk,
                            modifier = Modifier.padding(
                                start = textAxisStart,
                                end = 18.dp,
                                bottom = 8.dp
                            )
                        )
                    }

                    items(itemsInDate, key = { "art-${it.id}" }) { article ->
                        SwipeableTimelineRow(
                            rightSwipeAction = state.preferences.swipeRightAction,
                            leftSwipeAction = state.preferences.swipeLeftAction,
                            isUnread = article.isUnread,
                            isStarred = article.isStarred,
                            rowBackground = palette.timelineBg,
                            onTriggerAction = { action ->
                                if (action == state.preferences.swipeRightAction) {
                                    onSwipeRight(article)
                                } else {
                                    onSwipeLeft(article)
                                }
                            }
                        ) {
                            TimelineArticleRowContent(
                                article = article,
                                bitmapLoader = bitmapLoader,
                                onClick = { onOpenArticle(article) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TimelineArticleRowContent(
    article: ArticleItem,
    bitmapLoader: RemoteBitmapLoader,
    onClick: () -> Unit
) {
    val palette = LocalReedFlowPalette.current
    val timeLabel = remember(article.publishedEpochMs) {
        val fmt = DateTimeFormatter.ofPattern("HH:mm", Locale.US)
        Instant.ofEpochMilli(article.publishedEpochMs)
            .atZone(ZoneId.systemDefault())
            .format(fmt)
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(start = 16.dp, end = 18.dp, top = 11.dp, bottom = 11.dp),
        verticalAlignment = Alignment.Top
    ) {
        // Left gutter 28dp rounded-square thumbnail/favicon aligned beside the title row
        Box(modifier = Modifier.padding(top = 18.dp)) {
            TimelineLeftAvatar(
                feedTitle = article.feedTitle,
                feedIconUrl = article.feedIconUrl,
                thumbnailUrl = article.thumbnailUrl,
                loader = bitmapLoader,
                size = 28.dp
            )
        }

        Spacer(modifier = Modifier.width(12.dp))

        Column(modifier = Modifier.weight(1f)) {
            // Top metadata row: UPPERCASE Feed Title on left, 24h HH:mm on right
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = buildString {
                        append(article.feedTitle.uppercase(Locale.getDefault()))
                        if (article.isStarred) append(" · ★")
                    },
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontSize = 13.sp,
                        letterSpacing = 0.25.sp
                    ),
                    color = palette.mutedInk,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = timeLabel,
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium
                    ),
                    color = if (article.isUnread) palette.secondaryInk else palette.mutedInk
                )
            }

            Spacer(modifier = Modifier.height(2.dp))

            // Clean 18sp Article Title
            Text(
                text = article.title,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontWeight = if (article.isUnread) FontWeight.Medium else FontWeight.Normal
                ),
                color = if (article.isUnread) palette.primaryInk else palette.mutedInk,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis
            )

            // Single-line muted summary excerpt matching iOS Reeder
            if (article.summary.isNotBlank()) {
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = article.summary,
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.mutedInk,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

private fun filterTimelineArticles(
    all: List<ArticleItem>,
    scope: TimelineScope,
    filter: FeedFilter,
    query: String
): List<ArticleItem> {
    val zone = ZoneId.systemDefault()
    val today = LocalDate.now()

    val scoped = when (scope) {
        TimelineScope.AllUnread -> all
        TimelineScope.Starred -> all.filter { it.isStarred }
        TimelineScope.Today -> all.filter {
            Instant.ofEpochMilli(it.publishedEpochMs).atZone(zone).toLocalDate() == today
        }
        TimelineScope.AllItems -> all
        is TimelineScope.Folder -> all.filter { it.folderTitle.equals(scope.folderName, ignoreCase = true) }
        is TimelineScope.Feed -> all.filter { it.feedId == scope.feedId }
    }

    val filtered = when (filter) {
        FeedFilter.STARRED -> scoped.filter { it.isStarred }
        FeedFilter.UNREAD -> scoped.filter { it.isUnread }
        FeedFilter.ALL -> scoped
    }

    val q = query.trim()
    if (q.isEmpty()) return filtered
    return filtered.filter {
        it.title.contains(q, ignoreCase = true) ||
            it.summary.contains(q, ignoreCase = true) ||
            it.feedTitle.contains(q, ignoreCase = true)
    }
}
