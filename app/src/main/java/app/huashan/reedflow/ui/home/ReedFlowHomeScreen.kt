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
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import app.huashan.reedflow.ui.components.MonochromeCheckCircleGlyph
import app.huashan.reedflow.ui.components.MonochromeChevronDownGlyph
import app.huashan.reedflow.ui.components.MonochromeChevronLeftGlyph
import app.huashan.reedflow.ui.components.MonochromeChevronRightGlyph
import app.huashan.reedflow.ui.components.MonochromePlusGlyph
import app.huashan.reedflow.ui.components.MonochromeRefreshGlyph
import app.huashan.reedflow.ui.components.MonochromeSearchGlyph
import app.huashan.reedflow.ui.components.MonochromeSettingsGlyph
import app.huashan.reedflow.ui.components.RemoteThumbnailBox
import app.huashan.reedflow.ui.components.SwipeableTimelineRow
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
            delay(3200)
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
                    onToggleFolder = viewModel::toggleFolderCollapsed,
                    onSelectBottomFilter = viewModel::setBottomFilter
                )
            }
            is ReedFlowRoute.Timeline -> {
                val visibleArticles = remember(state.articles, route.scope, state.bottomFilter, state.searchQuery) {
                    filterTimelineArticles(state.articles, route.scope, state.bottomFilter, state.searchQuery)
                }
                DateGroupedTimelineScreen(
                    scope = route.scope,
                    visibleArticles = visibleArticles,
                    state = state,
                    bitmapLoader = viewModel.bitmapLoader,
                    onBack = { viewModel.navigateTo(ReedFlowRoute.Subscriptions) },
                    onRefresh = viewModel::refreshFeeds,
                    onMarkAllRead = { viewModel.markVisibleRead(visibleArticles) },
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
                    onCancel = { viewModel.navigateTo(ReedFlowRoute.AddAndAccounts) },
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

        // Minimalist monochrome status pill banner
        val msg = state.statusMessage
        if (!msg.isNullOrBlank()) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 68.dp, start = 20.dp, end = 20.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(palette.buttonBg)
                    .clickable { viewModel.clearStatusMessage() }
                    .padding(horizontal = 14.dp, vertical = 8.dp)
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
 * Stitch Screen 1: Flat matte-gray Subscriptions Directory (zero inset card wrappers).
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
    onSelectBottomFilter: (FeedFilter) -> Unit
) {
    val palette = LocalReedFlowPalette.current
    val numFmt = remember { NumberFormat.getIntegerInstance(Locale.US) }

    val syncCaption = remember(state.isSyncing, state.accounts) {
        if (state.isSyncing) {
            "Syncing…"
        } else {
            val cloud = state.accounts.firstOrNull { it.provider != AccountProvider.LOCAL }
            if (cloud != null) "${cloud.provider.displayName} · Ready" else "Updated just now"
        }
    }

    Scaffold(
        containerColor = palette.directoryBg,
        topBar = {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(palette.directoryBg)
                    .statusBarsPadding()
                    .height(48.dp)
                    .padding(horizontal = 14.dp),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(onClick = onRefresh),
                    contentAlignment = Alignment.Center
                ) {
                    MonochromeRefreshGlyph(tint = palette.primaryInk, size = 19.dp)
                }
                Spacer(modifier = Modifier.width(4.dp))
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(onClick = onOpenSettings),
                    contentAlignment = Alignment.Center
                ) {
                    MonochromeSettingsGlyph(
                        tint = palette.primaryInk,
                        size = 19.dp,
                        surfaceBg = palette.directoryBg
                    )
                }
                Spacer(modifier = Modifier.width(4.dp))
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(onClick = onOpenAdd),
                    contentAlignment = Alignment.Center
                ) {
                    MonochromePlusGlyph(tint = palette.primaryInk, size = 19.dp)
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
            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 4.dp)
        ) {
            item(key = "header") {
                Text(
                    text = "ReedFlow",
                    style = MaterialTheme.typography.headlineMedium.copy(fontSize = 30.sp, lineHeight = 36.sp),
                    color = palette.primaryInk
                )
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = syncCaption,
                    style = MaterialTheme.typography.labelMedium,
                    color = palette.mutedInk
                )
                Spacer(modifier = Modifier.height(20.dp))
            }

            // Flat Smart Views (No Card Box)
            item(key = "smart-unread") {
                FlatDirectoryRow(
                    label = "Unread",
                    count = numFmt.format(state.totalUnreadCount),
                    isBold = true,
                    onClick = { onOpenScope(TimelineScope.AllUnread) }
                )
            }
            if (state.totalStarredCount > 0 || state.bottomFilter == FeedFilter.STARRED) {
                item(key = "smart-starred") {
                    FlatDirectoryRow(
                        label = "Starred",
                        count = numFmt.format(state.totalStarredCount),
                        isBold = false,
                        onClick = { onOpenScope(TimelineScope.Starred) }
                    )
                }
            }
            item(key = "smart-today") {
                FlatDirectoryRow(
                    label = "Today",
                    count = numFmt.format(state.todayCount),
                    isBold = false,
                    onClick = { onOpenScope(TimelineScope.Today) }
                )
            }

            item(key = "folders-label") {
                Spacer(modifier = Modifier.height(18.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Folders",
                        style = MaterialTheme.typography.labelMedium,
                        color = palette.mutedInk
                    )
                    MonochromeChevronDownGlyph(
                        tint = palette.mutedInk,
                        size = 14.dp
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
            }

            state.folderGroups.forEach { group ->
                val isCollapsed = group.title in state.collapsedFolders
                item(key = "folder-${group.title}") {
                    FlatFolderHeaderRow(
                        group = group,
                        isCollapsed = isCollapsed,
                        formattedCount = numFmt.format(group.unreadCount),
                        onToggleExpand = { onToggleFolder(group.title) },
                        onOpenFolder = { onOpenScope(TimelineScope.Folder(group.title)) }
                    )
                }
                if (!isCollapsed) {
                    items(group.feeds, key = { "feed-${it.id}" }) { feed ->
                        FlatFeedChildRow(
                            feed = feed,
                            formattedCount = numFmt.format(feed.unreadCount),
                            bitmapLoader = bitmapLoader,
                            onClick = { onOpenScope(TimelineScope.Feed(feed.id, feed.title)) }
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
private fun FlatDirectoryRow(
    label: String,
    count: String,
    isBold: Boolean,
    onClick: () -> Unit
) {
    val palette = LocalReedFlowPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(6.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = if (isBold) FontWeight.SemiBold else FontWeight.Normal,
            color = palette.primaryInk
        )
        Text(
            text = count,
            style = MaterialTheme.typography.labelMedium,
            color = palette.mutedInk
        )
    }
}

@Composable
private fun FlatFolderHeaderRow(
    group: FolderGroup,
    isCollapsed: Boolean,
    formattedCount: String,
    onToggleExpand: () -> Unit,
    onOpenFolder: () -> Unit
) {
    val palette = LocalReedFlowPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(6.dp))
            .clickable(onClick = onOpenFolder)
            .padding(vertical = 10.dp, horizontal = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.weight(1f)
        ) {
            Box(
                modifier = Modifier
                    .size(26.dp)
                    .clip(RoundedCornerShape(5.dp))
                    .clickable(onClick = onToggleExpand),
                contentAlignment = Alignment.Center
            ) {
                if (isCollapsed) {
                    MonochromeChevronRightGlyph(tint = palette.secondaryInk, size = 15.dp)
                } else {
                    MonochromeChevronDownGlyph(tint = palette.secondaryInk, size = 15.dp)
                }
            }
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = group.title,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Medium,
                color = palette.primaryInk,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Text(
            text = formattedCount,
            style = MaterialTheme.typography.labelMedium,
            color = palette.mutedInk
        )
    }
}

@Composable
private fun FlatFeedChildRow(
    feed: FeedSubscription,
    formattedCount: String,
    bitmapLoader: RemoteBitmapLoader,
    onClick: () -> Unit
) {
    val palette = LocalReedFlowPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(6.dp))
            .clickable(onClick = onClick)
            .padding(start = 30.dp, end = 2.dp, top = 8.5.dp, bottom = 8.5.dp),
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
                size = 20.dp
            )
            Spacer(modifier = Modifier.width(11.dp))
            Text(
                text = feed.title,
                style = MaterialTheme.typography.bodyMedium,
                color = palette.primaryInk,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Text(
            text = formattedCount,
            style = MaterialTheme.typography.labelMedium,
            color = palette.mutedInk
        )
    }
}

/**
 * Stitch Screens 2 & 7: Flat Date-Grouped Article Timeline with 120Hz Horizontal Swipe Gesture.
 */
@Composable
private fun DateGroupedTimelineScreen(
    scope: TimelineScope,
    visibleArticles: List<ArticleItem>,
    state: ReedFlowUiState,
    bitmapLoader: RemoteBitmapLoader,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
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
                        .height(48.dp)
                        .padding(horizontal = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(onClick = onBack),
                        contentAlignment = Alignment.Center
                    ) {
                        MonochromeChevronLeftGlyph(tint = palette.primaryInk, size = 20.dp)
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .clickable(onClick = onRefresh),
                            contentAlignment = Alignment.Center
                        ) {
                            MonochromeRefreshGlyph(tint = palette.primaryInk, size = 19.dp)
                        }
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .clickable(onClick = onMarkAllRead),
                            contentAlignment = Alignment.Center
                        ) {
                            MonochromeCheckCircleGlyph(tint = palette.primaryInk, size = 20.dp)
                        }
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .clickable(onClick = onToggleSearch),
                            contentAlignment = Alignment.Center
                        ) {
                            MonochromeSearchGlyph(tint = palette.primaryInk, size = 19.dp)
                        }
                    }
                }

                if (state.isSearchActive) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp, vertical = 6.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(palette.inputBg)
                            .padding(horizontal = 14.dp, vertical = 10.dp)
                    ) {
                        BasicTextField(
                            value = state.searchQuery,
                            onValueChange = onSearchQueryChange,
                            singleLine = true,
                            textStyle = TextStyle(color = palette.primaryInk, fontSize = 15.5.sp),
                            cursorBrush = SolidColor(palette.primaryInk),
                            modifier = Modifier.fillMaxWidth(),
                            decorationBox = { inner ->
                                if (state.searchQuery.isEmpty()) {
                                    Text("Search articles…", fontSize = 15.5.sp, color = palette.mutedInk)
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
                onSelectFilter = onSelectBottomFilter
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(bottom = 20.dp)
        ) {
            item(key = "timeline-title") {
                Column(modifier = Modifier.padding(horizontal = 18.dp, vertical = 6.dp)) {
                    Text(
                        text = scope.title,
                        style = MaterialTheme.typography.headlineMedium,
                        color = palette.primaryInk
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = if (state.isSyncing) "Syncing…" else "${visibleArticles.size} articles",
                        style = MaterialTheme.typography.labelMedium,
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
                            text = "All caught up",
                            style = MaterialTheme.typography.bodyMedium,
                            color = palette.mutedInk
                        )
                    }
                }
            } else {
                groupedByDate.forEachIndexed { groupIdx, (dateHeader, itemsInDate) ->
                    item(key = "date-$dateHeader") {
                        if (groupIdx > 0) {
                            HorizontalDivider(
                                modifier = Modifier.padding(horizontal = 18.dp, vertical = 8.dp),
                                thickness = 0.5.dp,
                                color = palette.hairline
                            )
                        } else {
                            Spacer(modifier = Modifier.height(8.dp))
                        }
                        Text(
                            text = dateHeader,
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.mutedInk,
                            modifier = Modifier.padding(horizontal = 18.dp, vertical = 6.dp)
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
        val fmt = DateTimeFormatter.ofPattern("h:mm a", Locale.US)
        Instant.ofEpochMilli(article.publishedEpochMs)
            .atZone(ZoneId.systemDefault())
            .format(fmt)
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 14.dp),
        verticalAlignment = Alignment.Top
    ) {
        Column(modifier = Modifier.weight(1f)) {
            // Top metadata row: 18dp Favicon + Feed Title + Star/Unread + Timestamp
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FeedFaviconBadge(
                    title = article.feedTitle,
                    iconUrl = article.feedIconUrl,
                    loader = bitmapLoader,
                    size = 18.dp
                )
                Spacer(modifier = Modifier.width(8.dp))
                if (article.isUnread) {
                    Box(
                        modifier = Modifier
                            .size(6.5.dp)
                            .clip(CircleShape)
                            .background(palette.primaryInk)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                }
                Text(
                    text = buildString {
                        append(article.feedTitle)
                        if (article.isStarred) append(" · ★")
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = palette.mutedInk,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = timeLabel,
                    style = MaterialTheme.typography.labelMedium,
                    color = palette.mutedInk
                )
            }

            Spacer(modifier = Modifier.height(7.dp))

            // Slender Medium 500 Title (Unread = primaryInk Medium, Read = secondaryInk Normal)
            Text(
                text = article.title,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontWeight = if (article.isUnread) FontWeight.Medium else FontWeight.Normal
                ),
                color = if (article.isUnread) palette.primaryInk else palette.secondaryInk,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis
            )

            if (article.summary.isNotBlank()) {
                Spacer(modifier = Modifier.height(5.dp))
                Text(
                    text = article.summary,
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.mutedInk,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        if (!article.thumbnailUrl.isNullOrBlank()) {
            Spacer(modifier = Modifier.width(14.dp))
            Box(modifier = Modifier.padding(top = 4.dp)) {
                RemoteThumbnailBox(
                    imageUrl = article.thumbnailUrl,
                    loader = bitmapLoader,
                    size = 66.dp,
                    cornerRadius = 6.dp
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
