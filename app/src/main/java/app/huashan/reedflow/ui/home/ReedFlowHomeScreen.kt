package app.huashan.reedflow.ui.home

import androidx.activity.BackEventCompat
import androidx.activity.compose.BackHandler
import androidx.activity.compose.PredictiveBackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.TextButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.huashan.reedflow.model.AccountProvider
import app.huashan.reedflow.model.ArticleItem
import app.huashan.reedflow.model.ArticleSortOrder
import app.huashan.reedflow.model.FeedFilter
import app.huashan.reedflow.model.FeedSubscription
import app.huashan.reedflow.data.TimelineSqlBuilder
import app.huashan.reedflow.model.FolderGroup
import app.huashan.reedflow.model.TimelineScope
import app.huashan.reedflow.ui.AccountHubSummary
import app.huashan.reedflow.ui.ReedFlowRoute
import app.huashan.reedflow.ui.ReedFlowUiState
import app.huashan.reedflow.ui.ReedFlowViewModel
import app.huashan.reedflow.ui.RemoteBitmapLoader
import app.huashan.reedflow.ui.accounts.AddAndAccountsScreen
import app.huashan.reedflow.ui.accounts.ConnectMinifluxScreen
import app.huashan.reedflow.ui.accounts.PrivacyAndLicensesScreen
import app.huashan.reedflow.ui.accounts.SettingsAndSyncScreen
import app.huashan.reedflow.engine.MarkdownBlocks
import app.huashan.reedflow.ui.components.FeedFaviconBadge
import app.huashan.reedflow.ui.components.MonochromeBottomFilterStrip
import app.huashan.reedflow.ui.components.MonochromeCenterSyncPill
import app.huashan.reedflow.ui.components.MonochromeChevronDownGlyph
import app.huashan.reedflow.ui.components.MonochromeChevronLeftGlyph
import app.huashan.reedflow.ui.components.MonochromeChevronRightGlyph
import app.huashan.reedflow.ui.components.MonochromeMoreDotsGlyph
import app.huashan.reedflow.ui.components.MonochromePlusGlyph
import app.huashan.reedflow.ui.components.MonochromePullToRefresh
import app.huashan.reedflow.ui.components.MonochromeSettingsToggleGlyph
import app.huashan.reedflow.ui.components.ReederIsometricBoxEmblem
import app.huashan.reedflow.ui.components.ReederSettingsBadgeRss
import app.huashan.reedflow.ui.components.SwipeableTimelineRow
import app.huashan.reedflow.ui.components.TimelineRightThumbnail
import app.huashan.reedflow.ui.reader.ArticleReaderScreen
import app.huashan.reedflow.ui.theme.LocalReedFlowPalette
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import java.text.NumberFormat
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

private val IosCubicEasing = CubicBezierEasing(0.22f, 1.0f, 0.36f, 1.0f)
private val TIMELINE_TIME_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm", Locale.US)
private val TIMELINE_DAY_TIME_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("MMM d HH:mm", Locale.US)
private val TIMELINE_FULL_DATE_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.US)

/** "21:00" today, "Dec 5 21:00" earlier this year, "Dec 5, 2025" before that. */
internal fun timelineTimeLabel(epochMs: Long, now: ZonedDateTime = ZonedDateTime.now()): String {
    val time = Instant.ofEpochMilli(epochMs).atZone(now.zone)
    return when {
        time.toLocalDate() == now.toLocalDate() -> time.format(TIMELINE_TIME_FORMATTER)
        time.year == now.year -> time.format(TIMELINE_DAY_TIME_FORMATTER)
        else -> time.format(TIMELINE_FULL_DATE_FORMATTER)
    }
}
private val TIMELINE_DATE_HEADER_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("EEEE, MMMM d, yyyy", Locale.US)

private fun ReedFlowRoute.isModalSheet(): Boolean =
    this == ReedFlowRoute.SettingsAndSync ||
        this is ReedFlowRoute.AddAndAccounts ||
        this is ReedFlowRoute.ConnectMiniflux ||
        this == ReedFlowRoute.PrivacyAndLicenses

private fun ReedFlowRoute.modalDepth(): Int = when (this) {
    ReedFlowRoute.SettingsAndSync, is ReedFlowRoute.AddAndAccounts -> 0
    is ReedFlowRoute.ConnectMiniflux, ReedFlowRoute.PrivacyAndLicenses -> 1
    else -> 0
}

/**
 * 120Hz Persistent GPU-Layered Navigation & Sheet Engine modeled after iOS UIKit / Reeder 5:
 * - Reading Stack (`Subscriptions` ⇄ `Timeline` ⇄ `Reader`) stays mounted with preserved scroll
 *   positions and animates exclusively in the GPU `graphicsLayer` phase (0 layout cost per frame)
 *   with -28% parallax, soft edge drop-shadow, and real-time finger-tracking `PredictiveBackHandler`
 *   plus iOS left-edge swipe-back.
 * - Modal Sheet (`Settings`, `Add & Accounts`, `Connect Miniflux`, `Privacy`) glides up from the
 *   bottom while shrinking & rounding the live underlying screen to 0.935x over a black backdrop.
 */
@Composable
fun ReedFlowRootApp(viewModel: ReedFlowViewModel) {
    val state by viewModel.uiState.collectAsState()
    val readLaterSettings by viewModel.readLaterSettings.collectAsState()
    val readLaterPending by viewModel.readLaterPending.collectAsState()
    val fontPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) viewModel.importReaderFont(uri)
    }
    val openFontPicker = { fontPicker.launch(arrayOf("*/*")) }
    val palette = LocalReedFlowPalette.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current

    LaunchedEffect(state.statusMessage) {
        if (state.statusMessage != null) {
            delay(3000)
            viewModel.clearStatusMessage()
        }
    }

    // Track underlying reading route when a modal sheet is presented over it
    var lastReadingRoute by remember { mutableStateOf<ReedFlowRoute>(ReedFlowRoute.Subscriptions) }
    var modalEntryRoot by remember { mutableStateOf<ReedFlowRoute>(ReedFlowRoute.SettingsAndSync) }
    if (!state.route.isModalSheet()) {
        lastReadingRoute = state.route
    } else if (state.route == ReedFlowRoute.SettingsAndSync || state.route is ReedFlowRoute.AddAndAccounts) {
        modalEntryRoot = state.route
    }

    val effectiveReadingRoute = if (state.route.isModalSheet()) lastReadingRoute else state.route
    val wantsDirectory = effectiveReadingRoute != ReedFlowRoute.AccountsHub
    val wantsTimeline = effectiveReadingRoute is ReedFlowRoute.Timeline || effectiveReadingRoute is ReedFlowRoute.Reader
    val wantsReader = effectiveReadingRoute is ReedFlowRoute.Reader
    val wantsModal = state.route.isModalSheet()

    // Retained layer models so outgoing screens remain alive throughout their exit animation
    var retainedTimelineScope by remember { mutableStateOf<TimelineScope?>(null) }
    when (val r = effectiveReadingRoute) {
        is ReedFlowRoute.Timeline -> retainedTimelineScope = r.scope
        is ReedFlowRoute.Reader -> retainedTimelineScope = r.returnScope
        else -> Unit
    }

    var retainedReaderRoute by remember { mutableStateOf<ReedFlowRoute.Reader?>(null) }
    var retainedReaderArticle by remember { mutableStateOf<ArticleItem?>(null) }
    if (effectiveReadingRoute is ReedFlowRoute.Reader) {
        retainedReaderRoute = effectiveReadingRoute
        val hydrated = state.hydratedReaderArticles[effectiveReadingRoute.articleId]
            ?: state.timelineArticles.firstOrNull { it.id == effectiveReadingRoute.articleId }
        if (hydrated != null) {
            retainedReaderArticle = hydrated
        }
    }

    var retainedModalRoute by remember { mutableStateOf<ReedFlowRoute?>(null) }
    if (state.route.isModalSheet()) {
        retainedModalRoute = state.route
    }

    // Critically-damped iOS UIKit spring (dampingRatio = 1.0, zero bounce, instant response)
    val iosPushSpring = remember {
        spring<Float>(dampingRatio = 1.0f, stiffness = 430f, visibilityThreshold = 0.0005f)
    }
    val iosSheetSpring = remember {
        spring<Float>(dampingRatio = 1.0f, stiffness = 400f, visibilityThreshold = 0.0005f)
    }

    val directoryProgress = remember { Animatable(if (wantsDirectory) 1f else 0f) }
    val timelineProgress = remember { Animatable(if (wantsTimeline) 1f else 0f) }
    val readerProgress = remember { Animatable(if (wantsReader) 1f else 0f) }
    val modalProgress = remember { Animatable(if (wantsModal) 1f else 0f) }

    LaunchedEffect(wantsDirectory) {
        if (wantsDirectory) {
            directoryProgress.animateTo(1f, iosPushSpring)
        } else {
            directoryProgress.animateTo(0f, iosPushSpring)
        }
    }

    LaunchedEffect(wantsTimeline) {
        if (wantsTimeline) {
            timelineProgress.animateTo(1f, iosPushSpring)
        } else {
            timelineProgress.animateTo(0f, iosPushSpring)
            retainedTimelineScope = null
        }
    }

    LaunchedEffect(wantsReader) {
        if (wantsReader) {
            readerProgress.animateTo(1f, iosPushSpring)
        } else {
            readerProgress.animateTo(0f, iosPushSpring)
            retainedReaderRoute = null
            retainedReaderArticle = null
        }
    }

    LaunchedEffect(wantsModal) {
        if (wantsModal) {
            modalProgress.animateTo(1f, iosSheetSpring)
        } else {
            modalProgress.animateTo(0f, iosSheetSpring)
            retainedModalRoute = null
        }
    }

    // Real-time 120Hz finger-following Predictive Back handler for 4-Layer Stack & Modal Sheet
    val handleRootPredictiveBack = state.route != ReedFlowRoute.AccountsHub &&
        !(effectiveReadingRoute is ReedFlowRoute.Timeline && !wantsModal && state.isSearchActive) &&
        state.route !is ReedFlowRoute.ConnectMiniflux &&
        state.route != ReedFlowRoute.PrivacyAndLicenses

    PredictiveBackHandler(enabled = handleRootPredictiveBack) { progressFlow: Flow<BackEventCompat> ->
        try {
            progressFlow.collect { backEvent ->
                val p = backEvent.progress.coerceIn(0f, 1f)
                when {
                    wantsModal -> modalProgress.snapTo((1f - p * 0.9f).coerceIn(0.05f, 1f))
                    wantsReader -> readerProgress.snapTo((1f - p).coerceIn(0.02f, 1f))
                    wantsTimeline -> timelineProgress.snapTo((1f - p).coerceIn(0.02f, 1f))
                    wantsDirectory -> directoryProgress.snapTo((1f - p).coerceIn(0.02f, 1f))
                }
            }
            when {
                wantsModal -> viewModel.navigateTo(lastReadingRoute)
                wantsReader -> {
                    val ret = retainedReaderRoute?.returnScope
                        ?: retainedTimelineScope
                        ?: TimelineScope.AllUnread
                    viewModel.closeReader(ret)
                }
                wantsTimeline -> viewModel.navigateTo(ReedFlowRoute.Subscriptions)
                wantsDirectory -> viewModel.navigateTo(ReedFlowRoute.AccountsHub)
            }
        } catch (_: CancellationException) {
            when {
                wantsModal -> modalProgress.animateTo(1f, iosSheetSpring)
                wantsReader -> readerProgress.animateTo(1f, iosPushSpring)
                wantsTimeline -> timelineProgress.animateTo(1f, iosPushSpring)
                wantsDirectory -> directoryProgress.animateTo(1f, iosPushSpring)
            }
        }
    }

    val statusTopInsetDp = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val statusTopPx = with(density) { statusTopInsetDp.toPx() }
    val shadowWidthPx = with(density) { 14.dp.toPx() }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        // ====================================================================
        // Live Reading Stack Container (recedes & rounds in 3D when Modal opens!)
        // ====================================================================
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val mp = modalProgress.value
                    if (mp > 0.001f) {
                        val s = 1f - (0.068f * mp)
                        scaleX = s
                        scaleY = s
                        transformOrigin = TransformOrigin(0.5f, 0.08f)
                        translationY = (statusTopPx * 0.36f) * mp
                        shape = RoundedCornerShape((16f * mp).dp)
                        clip = true
                    }
                }
                .drawWithContent {
                    drawContent()
                    val mp = modalProgress.value
                    if (mp > 0.001f) {
                        drawRect(Color.Black.copy(alpha = 0.24f * mp))
                    }
                }
        ) {
            // ---- Layer -1: Multi-Service Accounts Hub (Root, parallax -28% under Directory) ----
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val dp = directoryProgress.value
                        translationX = -size.width * 0.28f * dp
                    }
                    .drawWithContent {
                        drawContent()
                        val dp = directoryProgress.value
                        if (dp > 0.001f) {
                            drawRect(Color.Black.copy(alpha = 0.08f * dp))
                        }
                    }
            ) {
                AccountsHubScreen(
                    state = state,
                    onRefresh = viewModel::refreshFeeds,
                    onOpenSettings = { viewModel.navigateTo(ReedFlowRoute.SettingsAndSync) },
                    onOpenAddService = { viewModel.navigateTo(ReedFlowRoute.AddAndAccounts(servicesOnlyMode = true)) },
                    onSelectAccount = viewModel::openAccountDirectory,
                    onSelectBottomFilter = viewModel::setBottomFilter
                )
            }

            // ---- Layer 0: Subscriptions Directory (Push +100% -> 0%, parallax -28% under Timeline) ----
            if (directoryProgress.value > 0.001f || wantsDirectory) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            val dp = directoryProgress.value
                            val tp = timelineProgress.value
                            translationX = size.width * (1f - dp) - (size.width * 0.28f * tp)
                        }
                        .drawWithContent {
                            val dp = directoryProgress.value
                            if (dp in 0.005f..0.995f) {
                                drawRect(
                                    brush = Brush.horizontalGradient(
                                        colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.14f * dp)),
                                        startX = -shadowWidthPx,
                                        endX = 0f
                                    ),
                                    topLeft = Offset(-shadowWidthPx, 0f),
                                    size = Size(shadowWidthPx, size.height)
                                )
                            }
                            drawContent()
                            val tp = timelineProgress.value
                            if (tp > 0.001f) {
                                drawRect(Color.Black.copy(alpha = 0.08f * tp))
                            }
                        }
                        .pointerInput(Unit) {}
                ) {
                    SubscriptionsDirectoryScreen(
                        state = state,
                        bitmapLoader = viewModel.bitmapLoader,
                        onBackToAccountsHub = { viewModel.navigateTo(ReedFlowRoute.AccountsHub) },
                        onRefresh = viewModel::refreshFeeds,
                        onOpenAdd = { viewModel.navigateTo(ReedFlowRoute.AddAndAccounts(servicesOnlyMode = false)) },
                        onOpenScope = viewModel::openTimeline,
                        onToggleFolder = viewModel::toggleFolderExpanded,
                        onToggleAllFolders = viewModel::toggleAllFoldersExpanded,
                        onSelectBottomFilter = viewModel::setBottomFilter
                    )

                    if (wantsDirectory && !wantsTimeline && !wantsReader && !wantsModal) {
                        LeftEdgeInteractiveBackStrip(
                            progress = directoryProgress,
                            springSpec = iosPushSpring,
                            onCompletePop = { viewModel.navigateTo(ReedFlowRoute.AccountsHub) }
                        )
                    }
                }
            }

            // ---- Layer 1: Date-Grouped Timeline (Push +100% -> 0%, parallax -28% under Reader) ----
            val activeScope = retainedTimelineScope
            if (activeScope != null) {
                // Rows are scoped, filtered, searched and sorted in SQLite by the ViewModel. Never
                // show another scope's rows for the frame before the new query lands.
                val scopeReady = state.timelineScope == activeScope
                val visibleArticles = if (scopeReady) state.timelineArticles else emptyList()

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            val tp = timelineProgress.value
                            val rp = readerProgress.value
                            translationX = size.width * (1f - tp) - (size.width * 0.28f * rp)
                        }
                        .drawWithContent {
                            val tp = timelineProgress.value
                            if (tp in 0.005f..0.995f) {
                                drawRect(
                                    brush = Brush.horizontalGradient(
                                        colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.14f * tp)),
                                        startX = -shadowWidthPx,
                                        endX = 0f
                                    ),
                                    topLeft = Offset(-shadowWidthPx, 0f),
                                    size = Size(shadowWidthPx, size.height)
                                )
                            }
                            drawContent()
                            val rp = readerProgress.value
                            if (rp > 0.001f) {
                                drawRect(Color.Black.copy(alpha = 0.08f * rp))
                            }
                        }
                        // Block touches from leaking through to Subscriptions
                        .pointerInput(Unit) {}
                ) {
                    DateGroupedTimelineScreen(
                        scope = activeScope,
                        visibleArticles = visibleArticles,
                        authoritativeUnreadCount = if (scopeReady) state.timelineUnreadCount else 0,
                        matchCount = if (scopeReady) state.timelineMatchCount else 0,
                        state = state,
                        bitmapLoader = viewModel.bitmapLoader,
                        isTopActiveLayer = wantsTimeline && !wantsReader && !wantsModal,
                        onBack = { viewModel.navigateTo(ReedFlowRoute.Subscriptions) },
                        onRefresh = viewModel::refreshFeeds,
                        onOpenSettings = { viewModel.navigateTo(ReedFlowRoute.SettingsAndSync) },
                        onMarkAllRead = { viewModel.markScopeRead(activeScope) },
                        onLoadMore = viewModel::loadMoreTimeline,
                        onRetryHydration = viewModel::retryTimelineHydration,
                        onMarkScrolledRead = viewModel::markScrolledArticlesRead,
                        onToggleMarkReadOnScroll = {
                            val next = !state.preferences.markReadOnScroll
                            viewModel.updatePreference { it.copy(markReadOnScroll = next) }
                        },
                        onSelectSortOrder = { order ->
                            viewModel.setArticleSortOrder(order, activeScope)
                        },
                        onToggleSearch = { viewModel.setSearchActive(!state.isSearchActive) },
                        onSearchQueryChange = viewModel::setSearchQuery,
                        onOpenArticle = { art -> viewModel.openArticle(art, activeScope) },
                        onSwipeRight = { art -> viewModel.handleSwipe(art, state.preferences.swipeRightAction) },
                        onSwipeLeft = { art -> viewModel.handleSwipe(art, state.preferences.swipeLeftAction) },
                        onSelectBottomFilter = viewModel::setBottomFilter
                    )

                    // iOS-style left-edge swipe-right back strip
                    if (wantsTimeline && !wantsReader && !wantsModal) {
                        LeftEdgeInteractiveBackStrip(
                            progress = timelineProgress,
                            springSpec = iosPushSpring,
                            onCompletePop = { viewModel.navigateTo(ReedFlowRoute.Subscriptions) }
                        )
                    }
                }
            }

            // ---- Layer 2: Article Reader (Push +100% -> 0%) ----
            val activeReaderRoute = retainedReaderRoute
            val liveOrRetainedArticle = remember(
                state.hydratedReaderArticles,
                state.timelineArticles,
                activeReaderRoute,
                retainedReaderArticle
            ) {
                activeReaderRoute?.let { r ->
                    state.hydratedReaderArticles[r.articleId]
                        ?: retainedReaderArticle?.takeIf { it.id == r.articleId && it.contentHtml.length > 20 }
                        ?: state.timelineArticles.firstOrNull { it.id == r.articleId }
                } ?: retainedReaderArticle
            }
            if (activeReaderRoute != null && liveOrRetainedArticle != null) {
                val scopeArticles = if (state.timelineScope == activeReaderRoute.returnScope) {
                    state.timelineArticles
                } else {
                    emptyList()
                }
                val idx = scopeArticles.indexOfFirst { it.id == liveOrRetainedArticle.id }
                // Paging through the reader past the loaded page pulls in the next page.
                LaunchedEffect(idx, scopeArticles.size, state.timelineMatchCount) {
                    if (idx >= 0 && idx >= scopeArticles.size - 3 && scopeArticles.size < state.timelineMatchCount) {
                        viewModel.loadMoreTimeline()
                    }
                }
                val previousArticle = if (idx > 0) {
                    scopeArticles.getOrNull(idx - 1)?.let { prev ->
                        state.hydratedReaderArticles[prev.id] ?: prev
                    }
                } else {
                    null
                }
                val nextArticle = if (idx >= 0) {
                    scopeArticles.getOrNull(idx + 1)?.let { nxt ->
                        state.hydratedReaderArticles[nxt.id] ?: nxt
                    }
                } else {
                    null
                }

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            val rp = readerProgress.value
                            translationX = size.width * (1f - rp)
                        }
                        .drawWithContent {
                            val rp = readerProgress.value
                            if (rp in 0.005f..0.995f) {
                                drawRect(
                                    brush = Brush.horizontalGradient(
                                        colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.16f * rp)),
                                        startX = -shadowWidthPx,
                                        endX = 0f
                                    ),
                                    topLeft = Offset(-shadowWidthPx, 0f),
                                    size = Size(shadowWidthPx, size.height)
                                )
                            }
                            drawContent()
                        }
                        .pointerInput(Unit) {}
                ) {
                    ArticleReaderScreen(
                        article = liveOrRetainedArticle,
                        preferences = state.preferences,
                        fontStatus = state.fontStatus,
                        readerFontFamily = state.activeReaderFontFamily,
                        isExtractingFullText = state.isExtractingFullText,
                        bitmapLoader = viewModel.bitmapLoader,
                        previousArticle = previousArticle,
                        nextArticle = nextArticle,
                        onClose = { viewModel.closeReader(activeReaderRoute.returnScope) },
                        onToggleRead = { viewModel.toggleArticleRead(liveOrRetainedArticle) },
                        onToggleStar = { viewModel.toggleArticleStar(liveOrRetainedArticle) },
                        onToggleBionicReading = viewModel::toggleBionicReading,
                        onToggleFullText = { viewModel.toggleFullText(liveOrRetainedArticle) },
                        onSelectFont = viewModel::selectReaderFont,
                        onSelectImportedFont = viewModel::selectImportedReaderFont,
                        onImportFont = openFontPicker,
                        onResetAppearance = viewModel::resetReaderAppearance,
                        onStepFontSize = viewModel::stepFontSize,
                        onSelectAppearance = viewModel::setAppearanceMode,
                        onUpdatePreference = viewModel::updatePreference,
                        onPreviousArticle = {
                            if (previousArticle != null) {
                                viewModel.openArticle(previousArticle, activeReaderRoute.returnScope)
                            }
                        },
                        onNextArticle = {
                            if (nextArticle != null) {
                                viewModel.openArticle(nextArticle, activeReaderRoute.returnScope)
                            }
                        }
                    )

                    if (wantsReader && !wantsModal) {
                        LeftEdgeInteractiveBackStrip(
                            progress = readerProgress,
                            springSpec = iosPushSpring,
                            onCompletePop = { viewModel.closeReader(activeReaderRoute.returnScope) }
                        )
                    }
                }
            }
        }

        // ====================================================================
        // Layer 3: iOS Card Modal Sheet Overlay (`Settings`, `Add`, `Miniflux`, `Privacy`)
        // ====================================================================
        val activeModal = retainedModalRoute
        if (activeModal != null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(wantsModal) {
                        // Prevent touch bleed-through while modal is visible
                    }
            ) {
                // Tapping the top recessed peek dismisses the modal sheet smoothly
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .height(16.dp)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) {
                            if (wantsModal) viewModel.navigateTo(lastReadingRoute)
                        }
                )

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .statusBarsPadding()
                        .padding(top = 14.dp)
                        .graphicsLayer {
                            val mp = modalProgress.value
                            translationY = size.height * (1f - mp)
                            shape = RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp)
                            clip = true
                        }
                ) {
                    AnimatedContent(
                        targetState = activeModal,
                        transitionSpec = {
                            val forward = targetState.modalDepth() >= initialState.modalDepth()
                            if (forward) {
                                (slideInHorizontally(
                                    animationSpec = tween(300, easing = IosCubicEasing),
                                    initialOffsetX = { it }
                                ) togetherWith slideOutHorizontally(
                                    animationSpec = tween(300, easing = IosCubicEasing),
                                    targetOffsetX = { -it / 3 }
                                )).using(SizeTransform(clip = false))
                            } else {
                                (slideInHorizontally(
                                    animationSpec = tween(280, easing = IosCubicEasing),
                                    initialOffsetX = { -it / 3 }
                                ) togetherWith slideOutHorizontally(
                                    animationSpec = tween(280, easing = IosCubicEasing),
                                    targetOffsetX = { it }
                                )).using(SizeTransform(clip = false))
                            }
                        },
                        label = "modal_internal_nav"
                    ) { modalRoute ->
                        when (modalRoute) {
                            is ReedFlowRoute.AddAndAccounts -> {
                                val localAcct = state.accounts.firstOrNull { it.provider == AccountProvider.LOCAL }
                                // Articles stored for the local account (the summary has no feed count).
                                val localArticleCount = state.accountSummaries
                                    .firstOrNull { it.account.id == localAcct?.id }?.totalCount ?: 0
                                AddAndAccountsScreen(
                                    accounts = state.accounts,
                                    existingFolders = state.feeds.map { it.folderTitle }.distinct(),
                                    localArticleCount = localArticleCount,
                                    servicesOnlyMode = modalRoute.servicesOnlyMode,
                                    isDiscovering = state.isDiscoveringFeed,
                                    discoveredCandidate = state.discoveredCandidate,
                                    isConnectingAccount = state.isConnectingAccount,
                                    bitmapLoader = viewModel.bitmapLoader,
                                    onBack = { viewModel.navigateTo(lastReadingRoute) },
                                    onDiscoverUrl = viewModel::discoverFeed,
                                    onClearDiscovered = viewModel::clearDiscoveredCandidate,
                                    onSubscribe = viewModel::subscribeDiscoveredFeed,
                                    onOpenConnectMiniflux = { editId ->
                                        viewModel.navigateTo(ReedFlowRoute.ConnectMiniflux(editAccountId = editId))
                                    },
                                    onConnectReadwise = viewModel::connectReadwise,
                                    onConnectFeedbin = viewModel::connectFeedbin,
                                    onConnectInoreader = viewModel::connectInoreader,
                                    onImportOpmlText = viewModel::importOpmlXml,
                                    onProvideExportOpmlText = viewModel::exportOpmlXml
                                )
                            }
                            is ReedFlowRoute.ConnectMiniflux -> {
                                BackHandler(enabled = wantsModal) {
                                    viewModel.navigateTo(modalEntryRoot)
                                }
                                val targetExisting = modalRoute.editAccountId?.let { editId ->
                                    state.accounts.firstOrNull { it.id == editId }
                                }
                                ConnectMinifluxScreen(
                                    existingAccount = targetExisting,
                                    preferences = state.preferences,
                                    isConnecting = state.isConnectingAccount,
                                    onCancel = { viewModel.navigateTo(modalEntryRoot) },
                                    onUpdatePreference = viewModel::updatePreference,
                                    onTestConnection = { url, mode, user, cred ->
                                        viewModel.connectMiniflux(url, mode, user, cred, testOnly = true)
                                    },
                                    onVerifyAndSync = { url, mode, user, cred ->
                                        viewModel.connectMiniflux(url, mode, user, cred, testOnly = false)
                                    }
                                )
                            }
                            ReedFlowRoute.PrivacyAndLicenses -> {
                                BackHandler(enabled = wantsModal) {
                                    viewModel.navigateTo(ReedFlowRoute.SettingsAndSync)
                                }
                                PrivacyAndLicensesScreen(
                                    onBack = { viewModel.navigateTo(ReedFlowRoute.SettingsAndSync) }
                                )
                            }
                            else -> {
                                SettingsAndSyncScreen(
                                    accounts = state.accounts,
                                    preferences = state.preferences,
                                    fontStatus = state.fontStatus,
                                    cacheSizeLabel = state.cacheSizeLabel,
                                    isSyncing = state.isSyncing,
                                    selfUpdateEnabled = state.selfUpdateEnabled,
                                    hasGithubUpdateToken = state.hasGithubUpdateToken,
                                    hasReadwiseToken = state.hasReadwiseToken,
                                    selfUpdateStatus = state.selfUpdateStatus,
                                    onBack = { viewModel.navigateTo(lastReadingRoute) },
                                    onRefreshNow = viewModel::refreshFeeds,
                                    onOpenAddAccounts = {
                                        viewModel.navigateTo(ReedFlowRoute.AddAndAccounts(servicesOnlyMode = true))
                                    },
                                    onOpenConnectMiniflux = { editId ->
                                        viewModel.navigateTo(ReedFlowRoute.ConnectMiniflux(editAccountId = editId))
                                    },
                                    onRemoveAccount = viewModel::removeAccount,
                                    onUpdatePreference = viewModel::updatePreference,
                                    onSelectFont = viewModel::selectReaderFont,
                                    onSelectImportedFont = viewModel::selectImportedReaderFont,
                                    onImportFont = openFontPicker,
                                    onRemoveImportedFont = viewModel::removeImportedReaderFont,
                                    onStepFontSize = viewModel::stepFontSize,
                                    onImportOpmlText = viewModel::importOpmlXml,
                                    onProvideExportOpmlText = viewModel::exportOpmlXml,
                                    onClearCaches = viewModel::clearOfflineCaches,
                                    onOpenPrivacyAndLicenses = { viewModel.navigateTo(ReedFlowRoute.PrivacyAndLicenses) },
                                    onSaveGithubToken = viewModel::saveGithubUpdateToken,
                                    onSaveStandaloneReadwiseToken = viewModel::saveStandaloneReadwiseToken,
                                    readLaterSettings = readLaterSettings,
                                    readLaterPending = readLaterPending,
                                    activeReaderFontFamily = state.activeReaderFontFamily,
                                    onSaveReadLater = viewModel::saveReadLaterService,
                                    onSetReadLaterEnabled = viewModel::setReadLaterServiceEnabled,
                                    onRemoveReadLater = viewModel::removeReadLaterService,
                                    onCheckSelfUpdate = viewModel::checkSelfUpdate,
                                    onDownloadUpdate = viewModel::downloadAndInstallUpdate,
                                    onInstallDownloadedApk = viewModel::installDownloadedUpdate
                                )
                            }
                        }
                    }

                    // Top grabber drag-down-to-dismiss handle (1:1 finger tracking + live 3D un-shrink)
                    if (wantsModal) {
                        ModalTopPullDownDismissStrip(
                            progress = modalProgress,
                            springSpec = iosSheetSpring,
                            onDismiss = { viewModel.navigateTo(lastReadingRoute) }
                        )
                    }
                }
            }
        }

        // Minimalist warm monochrome status capsule
        val msg = state.statusMessage
        AnimatedVisibility(
            visible = !msg.isNullOrBlank(),
            enter = fadeIn(tween(180)),
            exit = fadeOut(tween(180)),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 72.dp, start = 20.dp, end = 20.dp)
        ) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(palette.buttonBg)
                    .clickable { viewModel.clearStatusMessage() }
                    .padding(horizontal = 16.dp, vertical = 9.dp)
            ) {
                Text(
                    text = msg.orEmpty(),
                    style = MaterialTheme.typography.labelMedium,
                    color = palette.buttonFg
                )
            }
        }
    }
}

/**
 * Invisible centered top-grabber drag handle on the modal sheet allowing iOS-style pull-down
 * dismissal with real-time 1:1 finger tracking and live background un-shrinking.
 */
@Composable
private fun ModalTopPullDownDismissStrip(
    progress: Animatable<Float, *>,
    springSpec: androidx.compose.animation.core.AnimationSpec<Float>,
    onDismiss: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val sheetHeightEstimatePx = with(density) { 680.dp.toPx() }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 64.dp)
            .height(34.dp)
            .pointerInput(Unit) {
                var dragAccum = 0f
                var lastDelta = 0f
                detectVerticalDragGestures(
                    onDragStart = {
                        dragAccum = 0f
                        lastDelta = 0f
                    },
                    onVerticalDrag = { change, dragAmount ->
                        change.consume()
                        dragAccum = (dragAccum + dragAmount).coerceAtLeast(0f)
                        lastDelta = dragAmount
                        val p = (1f - (dragAccum / sheetHeightEstimatePx)).coerceIn(0.02f, 1f)
                        scope.launch { progress.snapTo(p) }
                    },
                    onDragEnd = {
                        val shouldClose = dragAccum > sheetHeightEstimatePx * 0.22f ||
                            (dragAccum > sheetHeightEstimatePx * 0.08f && lastDelta > 14f)
                        if (shouldClose) {
                            onDismiss()
                        } else {
                            scope.launch { progress.animateTo(1f, springSpec) }
                        }
                    },
                    onDragCancel = {
                        scope.launch { progress.animateTo(1f, springSpec) }
                    }
                )
            }
    )
}

/**
 * Invisible 22dp left-edge gesture strip enabling iOS-style interactive swipe-right-to-go-back
 * with 1:1 finger tracking and live parallax reveal of the underlying screen.
 */
@Composable
private fun LeftEdgeInteractiveBackStrip(
    progress: Animatable<Float, *>,
    springSpec: androidx.compose.animation.core.AnimationSpec<Float>,
    onCompletePop: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val screenWidthEstimatePx = with(density) { 380.dp.toPx() }

    Box(
        modifier = Modifier
            .width(22.dp)
            .fillMaxHeight()
            .pointerInput(Unit) {
                var dragAccum = 0f
                var lastDelta = 0f
                detectHorizontalDragGestures(
                    onDragStart = {
                        dragAccum = 0f
                        lastDelta = 0f
                    },
                    onHorizontalDrag = { change, dragAmount ->
                        change.consume()
                        dragAccum = (dragAccum + dragAmount).coerceAtLeast(0f)
                        lastDelta = dragAmount
                        val p = (1f - (dragAccum / screenWidthEstimatePx)).coerceIn(0.02f, 1f)
                        scope.launch { progress.snapTo(p) }
                    },
                    onDragEnd = {
                        val shouldPop = dragAccum > screenWidthEstimatePx * 0.30f ||
                            (dragAccum > screenWidthEstimatePx * 0.10f && lastDelta > 12f)
                        if (shouldPop) {
                            onCompletePop()
                        } else {
                            scope.launch { progress.animateTo(1f, springSpec) }
                        }
                    },
                    onDragCancel = {
                        scope.launch { progress.animateTo(1f, springSpec) }
                    }
                )
            }
    )
}

/**
 * Authentic iOS Reeder 5 Root Multi-Service Accounts Hub:
 * - Top-left pill-toggle Settings button (`[●  ]`), top-right `+` Add Service button
 * - Center isometric 3D monochrome box emblem with cutout 5-point star
 * - Connected services list (`Reader` / `Today at 08:29` / `8,803 Unread Items`)
 * - Bottom filter capsule strip (`☆` | `● UNREAD` | `≡`)
 */
@Composable
private fun AccountsHubScreen(
    state: ReedFlowUiState,
    onRefresh: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenAddService: () -> Unit,
    onSelectAccount: (Long) -> Unit,
    onSelectBottomFilter: (FeedFilter) -> Unit
) {
    val palette = LocalReedFlowPalette.current
    val numFmt = remember { NumberFormat.getIntegerInstance(Locale.US) }

    Scaffold(
        containerColor = palette.directoryBg,
        topBar = {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(palette.directoryBg)
                    .statusBarsPadding()
                    .height(54.dp)
                    .padding(horizontal = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .clickable(onClick = onOpenSettings),
                    contentAlignment = Alignment.Center
                ) {
                    MonochromeSettingsToggleGlyph(
                        tint = palette.secondaryInk,
                        width = 26.dp,
                        height = 15.5.dp
                    )
                }

                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .clickable(onClick = onOpenAddService),
                    contentAlignment = Alignment.Center
                ) {
                    MonochromePlusGlyph(tint = palette.secondaryInk, size = 25.dp)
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
        MonochromePullToRefresh(
            isRefreshing = state.isSyncing,
            onRefresh = onRefresh,
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 24.dp, vertical = 12.dp)
            ) {
                item(key = "hub-emblem") {
                    Spacer(modifier = Modifier.height(34.dp))
                    Box(
                        modifier = Modifier.fillMaxWidth(),
                        contentAlignment = Alignment.Center
                    ) {
                        ReederIsometricBoxEmblem(
                            cutoutColor = palette.directoryBg,
                            isDark = palette.isDark,
                            size = 64.dp
                        )
                    }
                    Spacer(modifier = Modifier.height(54.dp))
                }
    
                if (state.accountSummaries.isEmpty()) {
                    item(key = "hub-empty") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable(onClick = onOpenAddService)
                                .padding(horizontal = 6.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            ReederSettingsBadgeRss(tint = palette.secondaryInk, size = 28.dp)
                            Spacer(modifier = Modifier.width(18.dp))
                            Column {
                                Text(
                                    text = "Add Account...",
                                    style = MaterialTheme.typography.titleLarge.copy(
                                        fontSize = 18.sp,
                                        fontWeight = FontWeight.SemiBold
                                    ),
                                    color = palette.primaryInk
                                )
                                Text(
                                    text = "Miniflux, Readwise, Feedbin, Inoreader, or Local RSS",
                                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 15.sp),
                                    color = palette.mutedInk
                                )
                            }
                        }
                    }
                } else {
                    items(state.accountSummaries, key = { "acct-hub-${it.account.id}" }) { summary ->
                        val syncLine = remember(summary.account.lastSyncedEpochMs, state.isSyncing) {
                            formatHubSyncTimestamp(summary.account.lastSyncedEpochMs, state.isSyncing)
                        }
                        val countLine = when (state.bottomFilter) {
                            FeedFilter.STARRED -> "${numFmt.format(summary.starredCount)} Starred Items"
                            FeedFilter.ALL -> "${numFmt.format(summary.totalCount)} Items"
                            FeedFilter.UNREAD -> "${numFmt.format(summary.unreadCount)} Unread Items"
                        }
    
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { onSelectAccount(summary.account.id) }
                                .padding(horizontal = 6.dp, vertical = 13.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            ReederSettingsBadgeRss(
                                tint = if (palette.isDark) palette.secondaryInk else Color(0xFF6B6A68),
                                size = 28.dp
                            )
                            Spacer(modifier = Modifier.width(18.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = summary.displayTitle,
                                    style = MaterialTheme.typography.titleLarge.copy(
                                        fontSize = 17.5.sp,
                                        lineHeight = 22.sp,
                                        fontWeight = FontWeight.SemiBold
                                    ),
                                    color = palette.primaryInk
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = syncLine,
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        fontSize = 15.5.sp,
                                        lineHeight = 20.sp
                                    ),
                                    color = palette.mutedInk
                                )
                                Text(
                                    text = countLine,
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        fontSize = 15.5.sp,
                                        lineHeight = 20.sp
                                    ),
                                    color = palette.mutedInk
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun formatHubSyncTimestamp(lastSyncedEpochMs: Long, isSyncing: Boolean): String {
    if (isSyncing) return "Syncing..."
    if (lastSyncedEpochMs <= 0L) return "Ready"
    val zone = ZoneId.systemDefault()
    val dt = Instant.ofEpochMilli(lastSyncedEpochMs).atZone(zone)
    val today = LocalDate.now(zone)
    val timePart = dt.format(DateTimeFormatter.ofPattern("HH:mm", Locale.US))
    return when (dt.toLocalDate()) {
        today -> "Today at $timePart"
        today.minusDays(1) -> "Yesterday at $timePart"
        else -> dt.format(DateTimeFormatter.ofPattern("MMM d 'at' HH:mm", Locale.US))
    }
}

/**
 * iOS Reeder 5 Screen 1 (`Reader` / Subscriptions Directory) with smooth rotating chevrons &
 * silky vertical folder expand/collapse animations.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SubscriptionsDirectoryScreen(
    state: ReedFlowUiState,
    bitmapLoader: RemoteBitmapLoader,
    onBackToAccountsHub: () -> Unit,
    onRefresh: () -> Unit,
    onOpenAdd: () -> Unit,
    onOpenScope: (TimelineScope) -> Unit,
    onToggleFolder: (String) -> Unit,
    onToggleAllFolders: () -> Unit,
    onSelectBottomFilter: (FeedFilter) -> Unit
) {
    var pullSpinning by remember { mutableStateOf(false) }
    val pullState = rememberPullToRefreshState()
    val palette = LocalReedFlowPalette.current
    val numFmt = remember { NumberFormat.getIntegerInstance(Locale.US) }
    val listState = rememberLazyListState()
    var selectedFeedId by remember { mutableStateOf<Long?>(null) }

    val activeSummary = remember(state.accountSummaries, state.activeAccountId) {
        state.accountSummaries.firstOrNull { it.account.id == state.activeAccountId }
            ?: state.accountSummaries.firstOrNull()
    }
    val headerTitle = activeSummary?.displayTitle ?: "Reader"
    val syncSubtitle = when {
        state.isSyncing -> "Syncing..."
        activeSummary?.account?.username?.isNotBlank() == true -> activeSummary.account.username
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
            smartCount = state.totalItemCount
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
    val allChevronRotation by animateFloatAsState(
        targetValue = if (anyExpanded) 0f else -90f,
        animationSpec = spring(dampingRatio = 1f, stiffness = 500f),
        label = "folders_all_chevron"
    )

    Scaffold(
        containerColor = palette.directoryBg,
        topBar = {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(palette.directoryBg)
                    .statusBarsPadding()
                    .height(54.dp)
                    .padding(horizontal = 12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .size(44.dp)
                        .clip(CircleShape)
                        .clickable(onClick = onBackToAccountsHub),
                    contentAlignment = Alignment.Center
                ) {
                    MonochromeChevronLeftGlyph(tint = palette.secondaryInk, size = 26.dp)
                }

                Box(modifier = Modifier.align(Alignment.Center)) {
                    MonochromeCenterSyncPill(
                        isSyncing = state.isSyncing || pullSpinning,
                        onClick = onRefresh,
                        pullProgress = { pullState.distanceFraction }
                    )
                }

                Box(
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .size(44.dp)
                        .clip(CircleShape)
                        .clickable(onClick = onOpenAdd),
                    contentAlignment = Alignment.Center
                ) {
                    MonochromePlusGlyph(tint = palette.secondaryInk, size = 25.dp)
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
        MonochromePullToRefresh(
            isRefreshing = state.isSyncing,
            onRefresh = onRefresh,
            state = pullState,
            showIndicator = false,
            onSpinningChange = { pullSpinning = it },
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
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
    
                if (state.isReadwiseAccountActive) {
                    item(key = "rw-smart-triage") {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            listOf(
                                Triple("Inbox", state.readwiseInboxCount, TimelineScope.ReadwiseLocation("new", "Inbox")),
                                Triple("Later", state.readwiseLaterCount, TimelineScope.ReadwiseLocation("later", "Later")),
                                Triple("Archive", state.readwiseArchiveCount, TimelineScope.ReadwiseLocation("archive", "Archive"))
                            ).forEach { (label, count, targetScope) ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable { onOpenScope(targetScope) }
                                        .padding(horizontal = 8.dp, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.titleLarge.copy(
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 19.sp
                                        ),
                                        color = palette.primaryInk
                                    )
                                    Text(
                                        text = count?.let { numFmt.format(it) }.orEmpty(),
                                        style = MaterialTheme.typography.titleLarge.copy(fontSize = 18.sp),
                                        color = palette.mutedInk
                                    )
                                }
                            }
                        }
                    }
                } else {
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
                }
    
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
                            text = if (state.isReadwiseAccountActive) "Library & Feed" else "Folders",
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontWeight = FontWeight.Bold,
                                fontSize = 19.sp
                            ),
                            color = palette.primaryInk
                        )
                        Box(modifier = Modifier.rotate(allChevronRotation)) {
                            MonochromeChevronDownGlyph(
                                tint = if (anyExpanded) palette.secondaryInk else palette.mutedInk,
                                size = 17.dp
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                }
    
                items(state.folderGroups, key = { "folder-group-${it.title}" }) { group ->
                    val isExpanded = group.title in state.expandedFolders
                    Column(modifier = Modifier.fillMaxWidth()) {
                        FlatFolderHeaderRow(
                            group = group,
                            isExpanded = isExpanded,
                            formattedCount = group.displayCount?.let { numFmt.format(it) }.orEmpty(),
                            onToggleExpand = { onToggleFolder(group.title) },
                            onOpenFolder = { onOpenScope(TimelineScope.Folder(group.title)) }
                        )
                        AnimatedVisibility(
                            visible = isExpanded,
                            enter = expandVertically(
                                animationSpec = spring(dampingRatio = 1f, stiffness = 460f),
                                expandFrom = Alignment.Top
                            ) + fadeIn(tween(180)),
                            exit = shrinkVertically(
                                animationSpec = spring(dampingRatio = 1f, stiffness = 500f),
                                shrinkTowards = Alignment.Top
                            ) + fadeOut(tween(120))
                        ) {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                group.rows.forEach { row ->
                                    val feed = row.feed
                                    FlatFeedChildRow(
                                        feed = feed,
                                        isSelected = selectedFeedId == feed.id,
                                        formattedCount = row.displayCount?.let { numFmt.format(it) }.orEmpty(),
                                        bitmapLoader = bitmapLoader,
                                        onClick = {
                                            selectedFeedId = feed.id
                                            onOpenScope(TimelineScope.Feed(feed.id, feed.title))
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
    
                item(key = "bottom-spacer") {
                    Spacer(modifier = Modifier.height(24.dp))
                }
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
    val chevronAngle by animateFloatAsState(
        targetValue = if (isExpanded) 90f else 0f,
        animationSpec = spring(dampingRatio = 1f, stiffness = 520f),
        label = "folder_chevron_angle"
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onOpenFolder)
            .padding(vertical = 5.dp, horizontal = 0.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.weight(1f)
        ) {
            // 44dp touch target: expanding a folder must not accidentally open its timeline.
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(onClick = onToggleExpand),
                contentAlignment = Alignment.Center
            ) {
                Box(modifier = Modifier.rotate(chevronAngle)) {
                    MonochromeChevronRightGlyph(tint = palette.secondaryInk, size = 18.dp)
                }
            }
            Spacer(modifier = Modifier.width(2.dp))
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
            modifier = Modifier.padding(end = 8.dp)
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
            .padding(start = 40.dp, end = 8.dp, top = 10.dp, bottom = 10.dp),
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
                size = 26.dp,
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
 * iOS Reeder 5 Screen 2 (`AI · 前沿` / Date-Grouped Timeline) with preserved scroll position.
 */
@Composable
private fun DateGroupedTimelineScreen(
    scope: TimelineScope,
    visibleArticles: List<ArticleItem>,
    authoritativeUnreadCount: Int,
    matchCount: Int,
    state: ReedFlowUiState,
    bitmapLoader: RemoteBitmapLoader,
    isTopActiveLayer: Boolean,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onOpenSettings: () -> Unit,
    onMarkAllRead: () -> Unit,
    onLoadMore: () -> Unit,
    onRetryHydration: () -> Unit,
    onMarkScrolledRead: (List<ArticleItem>) -> Unit,
    onToggleMarkReadOnScroll: () -> Unit,
    onSelectSortOrder: (ArticleSortOrder) -> Unit,
    onToggleSearch: () -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onOpenArticle: (ArticleItem) -> Unit,
    onSwipeRight: (ArticleItem) -> Unit,
    onSwipeLeft: (ArticleItem) -> Unit,
    onSelectBottomFilter: (FeedFilter) -> Unit
) {
    BackHandler(enabled = isTopActiveLayer && state.isSearchActive) {
        onToggleSearch()
    }

    val palette = LocalReedFlowPalette.current
    var showOverflowMenu by remember { mutableStateOf(false) }
    val numFmt = remember { NumberFormat.getIntegerInstance(Locale.US) }
    val listState = rememberLazyListState()
    var lastScrolledScope by remember { mutableStateOf<TimelineScope?>(null) }
    // Changing the sort, the bottom filter or the search starts a new list from its first page, so
    // jump to the top instead of staying at the end of the old (longer) list.
    val listResetKey = Triple(state.preferences.articleSortOrder, state.bottomFilter, state.searchQuery)
    var lastResetKey by remember { mutableStateOf(listResetKey) }

    LaunchedEffect(scope, listResetKey) {
        if ((lastScrolledScope != null && lastScrolledScope != scope) || lastResetKey != listResetKey) {
            listState.scrollToItem(0)
        }
        lastScrolledScope = scope
        lastResetKey = listResetKey
    }

    val isOldestFirst = state.preferences.articleSortOrder == ArticleSortOrder.OLDEST_FIRST
    val groupedByDate = remember(visibleArticles, isOldestFirst) {
        val zone = ZoneId.systemDefault()
        val grouped = visibleArticles.groupBy { item ->
            Instant.ofEpochMilli(item.publishedEpochMs)
                .atZone(zone)
                .toLocalDate()
        }.entries
        val orderedEntries = if (isOldestFirst) {
            grouped.sortedBy { it.key }
        } else {
            grouped.sortedByDescending { it.key }
        }
        orderedEntries.map { (date, list) ->
            date.format(TIMELINE_DATE_HEADER_FORMATTER).uppercase(Locale.US) to list
        }
    }

    // Deterministic LazyColumn index -> ArticleItem mapping for Mark-as-Read on Scroll
    val articleByLazyIndex = remember(groupedByDate) {
        buildMap<Int, ArticleItem> {
            var idx = 1 // 0 = "timeline-title"
            for ((_, itemsInDate) in groupedByDate) {
                idx++ // date header item
                for (art in itemsInDate) {
                    put(idx, art)
                    idx++
                }
            }
        }
    }
    val latestArticleByIndex by rememberUpdatedState(articleByLazyIndex)
    val latestOnMarkScrolledRead by rememberUpdatedState(onMarkScrolledRead)

    LaunchedEffect(scope, state.bottomFilter, state.preferences.markReadOnScroll, isTopActiveLayer, state.isSearchActive) {
        if (!state.preferences.markReadOnScroll || !isTopActiveLayer || state.isSearchActive) {
            return@LaunchedEffect
        }
        var prevIdx = listState.firstVisibleItemIndex
        var prevOff = listState.firstVisibleItemScrollOffset
        var hasScrolledDown = false

        snapshotFlow {
            Triple(
                listState.firstVisibleItemIndex,
                listState.firstVisibleItemScrollOffset,
                listState.layoutInfo.visibleItemsInfo.firstOrNull()?.size ?: 0
            )
        }.collect { (firstIdx, firstOff, firstSize) ->
            val movedDown = firstIdx > prevIdx || (firstIdx == prevIdx && firstOff > prevOff + 16)
            if (movedDown) {
                hasScrolledDown = true
            }
            prevIdx = firstIdx
            prevOff = firstOff

            if (!hasScrolledDown) return@collect

            val topRowMostlyPassed = firstSize > 0 && firstOff > (firstSize * 0.62f)
            val cutoffExclusive = if (topRowMostlyPassed) firstIdx + 1 else firstIdx
            if (cutoffExclusive <= 1) return@collect

            val indexMap = latestArticleByIndex
            val passedUnread = ArrayList<ArticleItem>()
            for ((lazyIdx, art) in indexMap) {
                if (lazyIdx < cutoffExclusive && art.isUnread) {
                    passedUnread += art
                }
            }
            if (passedUnread.isNotEmpty()) {
                latestOnMarkScrolledRead(passedUnread)
            }
        }
    }

    val isDataReady = state.timelineScope == scope
    // Readwise Archive lists archived (read) items whatever the filter, so it never says "Unread".
    val isArchiveView = TimelineSqlBuilder.isArchiveScope(scope)
    val isHydrating = isDataReady && state.isHydratingTimeline
    val unreadToMark = authoritativeUnreadCount
    var showMarkAllConfirm by remember { mutableStateOf(false) }

    val subtitleLabel = run {
        val sortTag = if (isOldestFirst) " · Oldest First" else ""
        val scrollTag = if (state.preferences.markReadOnScroll) " · Mark Read on Scroll" else ""
        val suffix = "$sortTag$scrollTag"
        when {
            state.isSyncing -> "Syncing..."
            !isDataReady -> ""
            isHydrating -> "${numFmt.format(authoritativeUnreadCount)} Unread · Downloading from server…"
            state.bottomFilter == FeedFilter.UNREAD && !isArchiveView -> "${numFmt.format(authoritativeUnreadCount)} Unread Items$suffix"
            state.bottomFilter == FeedFilter.STARRED -> "${numFmt.format(matchCount)} Starred Items$sortTag"
            else -> "${numFmt.format(matchCount)} Items$suffix"
        }
    }

    // Infinite scroll: ask for the next SQLite page when the last loaded rows come into view.
    val latestOnLoadMore by rememberUpdatedState(onLoadMore)
    val latestLoadedSize by rememberUpdatedState(visibleArticles.size)
    val latestMatchCount by rememberUpdatedState(matchCount)
    LaunchedEffect(scope, listState) {
        snapshotFlow {
            val info = listState.layoutInfo
            (info.visibleItemsInfo.lastOrNull()?.index ?: 0) to info.totalItemsCount
        }.collect { (lastVisible, totalItems) ->
            if (totalItems > 0 && lastVisible >= totalItems - 25 && latestLoadedSize < latestMatchCount) {
                latestOnLoadMore()
            }
        }
    }

    if (showMarkAllConfirm) {
        AlertDialog(
            onDismissRequest = { showMarkAllConfirm = false },
            containerColor = palette.elevatedBg,
            title = { Text("Mark All as Read?", color = palette.primaryInk) },
            text = {
                val scopeLabel = when (scope) {
                    TimelineScope.AllUnread, TimelineScope.AllItems -> "this account"
                    else -> "“${scope.title}”"
                }
                val narrowing = when {
                    state.searchQuery.isNotBlank() -> " matching the current search"
                    state.bottomFilter == FeedFilter.STARRED -> " that are starred"
                    else -> ""
                }
                val n = numFmt.format(unreadToMark)
                val noun = if (unreadToMark == 1) "article" else "articles"
                Text(
                    "$n unread $noun in $scopeLabel$narrowing will be marked as read, also on your server.",
                    color = palette.secondaryInk
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    showMarkAllConfirm = false
                    onMarkAllRead()
                }) { Text("Mark as Read", color = palette.primaryInk) }
            },
            dismissButton = {
                TextButton(onClick = { showMarkAllConfirm = false }) {
                    Text("Cancel", color = palette.mutedInk)
                }
            }
        )
    }

    val textAxisStart = 54.dp
    val showCompactTopHeader by remember {
        derivedStateOf {
            listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 76
        }
    }
    val compactHeaderAlpha by animateFloatAsState(
        targetValue = if (showCompactTopHeader) 1f else 0f,
        animationSpec = tween(durationMillis = 180),
        label = "timeline_compact_header_alpha"
    )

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
                        .height(52.dp)
                        .padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .clickable(onClick = onBack),
                        contentAlignment = Alignment.Center
                    ) {
                        MonochromeChevronLeftGlyph(tint = palette.secondaryInk, size = 26.dp)
                    }

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(start = 2.dp, end = 8.dp)
                            .graphicsLayer { alpha = compactHeaderAlpha }
                    ) {
                        Text(
                            text = scope.title,
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontSize = 17.sp,
                                lineHeight = 20.sp,
                                fontWeight = FontWeight.SemiBold
                            ),
                            color = palette.primaryInk,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = subtitleLabel,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 12.sp,
                                lineHeight = 14.sp,
                                fontWeight = FontWeight.Normal,
                                letterSpacing = 0.sp
                            ),
                            color = palette.mutedInk,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Box {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .clickable { showOverflowMenu = true },
                            contentAlignment = Alignment.Center
                        ) {
                            MonochromeMoreDotsGlyph(tint = palette.secondaryInk, size = 25.dp)
                        }
                        DropdownMenu(
                            expanded = showOverflowMenu,
                            onDismissRequest = { showOverflowMenu = false },
                            containerColor = palette.elevatedBg
                        ) {
                            // Every item gets the same fixed check slot, so the labels line up.
                            DropdownMenuItem(
                                text = { Text("Sync Now", color = palette.primaryInk) },
                                leadingIcon = { MenuCheckSlot(checked = false) },
                                onClick = {
                                    showOverflowMenu = false
                                    onRefresh()
                                }
                            )
                            HorizontalDivider(thickness = 0.6.dp, color = palette.hairline)
                            DropdownMenuItem(
                                text = { Text("Newest First", color = palette.primaryInk) },
                                leadingIcon = { MenuCheckSlot(checked = !isOldestFirst) },
                                onClick = {
                                    showOverflowMenu = false
                                    onSelectSortOrder(ArticleSortOrder.NEWEST_FIRST)
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Oldest First", color = palette.primaryInk) },
                                leadingIcon = { MenuCheckSlot(checked = isOldestFirst) },
                                onClick = {
                                    showOverflowMenu = false
                                    onSelectSortOrder(ArticleSortOrder.OLDEST_FIRST)
                                }
                            )
                            HorizontalDivider(thickness = 0.6.dp, color = palette.hairline)
                            DropdownMenuItem(
                                text = { Text("Mark Read on Scroll", color = palette.primaryInk) },
                                leadingIcon = { MenuCheckSlot(checked = state.preferences.markReadOnScroll) },
                                onClick = {
                                    showOverflowMenu = false
                                    onToggleMarkReadOnScroll()
                                }
                            )
                            HorizontalDivider(thickness = 0.6.dp, color = palette.hairline)
                            DropdownMenuItem(
                                text = { Text("Settings", color = palette.primaryInk) },
                                leadingIcon = { MenuCheckSlot(checked = false) },
                                onClick = {
                                    showOverflowMenu = false
                                    onOpenSettings()
                                }
                            )
                        }
                    }
                }

                AnimatedVisibility(
                    visible = state.isSearchActive,
                    enter = expandVertically(spring(dampingRatio = 1f, stiffness = 480f)) + fadeIn(tween(160)),
                    exit = shrinkVertically(spring(dampingRatio = 1f, stiffness = 500f)) + fadeOut(tween(120))
                ) {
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
                // Archive lists read items whatever "Unread" says, so it shows as "All" there.
                activeFilter = if (isArchiveView && state.bottomFilter == FeedFilter.UNREAD) FeedFilter.ALL else state.bottomFilter,
                backgroundColor = palette.timelineBg,
                onSelectFilter = onSelectBottomFilter,
                onMarkAllRead = { showMarkAllConfirm = true },
                onToggleSearch = onToggleSearch,
                isSearchActive = state.isSearchActive,
                markAllEnabled = isDataReady && unreadToMark > 0
            )
        }
    ) { innerPadding ->
        MonochromePullToRefresh(
            isRefreshing = state.isSyncing,
            onRefresh = onRefresh,
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    bottom = if (state.preferences.markReadOnScroll) 360.dp else 24.dp
                )
            ) {
                item(key = "timeline-title", contentType = "timeline-title") {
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
                        TimelineEmptyState(
                            isLoading = !isDataReady || isHydrating,
                            hydrationFailed = isDataReady && state.timelineHydrationFailed,
                            pendingUnread = authoritativeUnreadCount,
                            filter = if (isArchiveView) FeedFilter.ALL else state.bottomFilter,
                            isSearching = state.searchQuery.isNotBlank(),
                            onRetry = onRetryHydration,
                            onShowAll = { onSelectBottomFilter(FeedFilter.ALL) }
                        )
                    }
                } else {
                    groupedByDate.forEachIndexed { groupIdx, (dateHeader, itemsInDate) ->
                        item(key = "date-$dateHeader", contentType = "date-header") {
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
    
                        items(
                            items = itemsInDate,
                            key = { "art-${it.id}" },
                            contentType = { "article-row" }
                        ) { article ->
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
                                    textFontFamily = state.activeReaderFontFamily,
                                    boldTitle = state.preferences.listTitleBold,
                                    titleFontFamily = if (state.preferences.useSystemFontForTitle) {
                                        FontFamily.SansSerif
                                    } else {
                                        state.activeReaderFontFamily
                                    },
                                    onClick = { onOpenArticle(article) }
                                )
                            }
                        }
                    }
                    val hydrationFailed = isDataReady && state.timelineHydrationFailed
                    val footer = when {
                        visibleArticles.size < matchCount -> "Loading more… ${numFmt.format(visibleArticles.size)} / ${numFmt.format(matchCount)}"
                        isHydrating -> "Downloading the remaining unread from the server…"
                        hydrationFailed -> "Some unread articles couldn't be downloaded"
                        else -> null
                    }
                    if (footer != null) {
                        item(key = "timeline-footer", contentType = "timeline-footer") {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 22.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = footer,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = palette.mutedInk
                                )
                                if (hydrationFailed && !isHydrating && visibleArticles.size >= matchCount) {
                                    TextButton(onClick = onRetryHydration) {
                                        Text("Retry", color = palette.primaryInk)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Fixed-width leading slot for overflow menu items: a check mark or nothing. */
@Composable
private fun MenuCheckSlot(checked: Boolean) {
    val palette = LocalReedFlowPalette.current
    Box(modifier = Modifier.width(18.dp), contentAlignment = Alignment.Center) {
        if (checked) Text("✓", color = palette.primaryInk)
    }
}

/**
 * Tells "still downloading", "download failed" and "really nothing here" apart, and offers a way
 * out instead of a bare "No Items" next to a large unread counter.
 */
@Composable
private fun TimelineEmptyState(
    isLoading: Boolean,
    hydrationFailed: Boolean,
    pendingUnread: Int,
    filter: FeedFilter,
    isSearching: Boolean,
    onRetry: () -> Unit,
    onShowAll: () -> Unit
) {
    val palette = LocalReedFlowPalette.current
    val numFmt = remember { NumberFormat.getIntegerInstance(Locale.US) }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 32.dp, vertical = 72.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        when {
            isLoading -> {
                CircularProgressIndicator(
                    modifier = Modifier.size(22.dp),
                    strokeWidth = 2.dp,
                    color = palette.mutedInk
                )
                Spacer(modifier = Modifier.height(14.dp))
                Text(
                    text = if (pendingUnread > 0) {
                        "Downloading ${numFmt.format(pendingUnread)} unread from the server…"
                    } else {
                        "Loading…"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.mutedInk
                )
            }
            filter == FeedFilter.UNREAD && pendingUnread > 0 && !isSearching -> {
                // The server counter still reports unread entries this device does not have.
                val n = numFmt.format(pendingUnread)
                Text(
                    text = if (hydrationFailed) {
                        "Couldn't download $n unread from the server"
                    } else {
                        "$n unread on the server aren't downloaded yet"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.mutedInk
                )
                Spacer(modifier = Modifier.height(8.dp))
                TextButton(onClick = onRetry) { Text("Retry", color = palette.primaryInk) }
            }
            else -> {
                Text(
                    text = when {
                        isSearching -> "No matching articles"
                        filter == FeedFilter.UNREAD -> "No unread articles"
                        filter == FeedFilter.STARRED -> "No starred articles"
                        else -> "No Items"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.mutedInk
                )
                if (filter != FeedFilter.ALL && !isSearching) {
                    Spacer(modifier = Modifier.height(8.dp))
                    TextButton(onClick = onShowAll) { Text("Show All Articles", color = palette.primaryInk) }
                }
            }
        }
    }
}

@Composable
private fun TimelineArticleRowContent(
    article: ArticleItem,
    bitmapLoader: RemoteBitmapLoader,
    textFontFamily: FontFamily,
    titleFontFamily: FontFamily,
    boldTitle: Boolean,
    onClick: () -> Unit
) {
    val palette = LocalReedFlowPalette.current
    val timeLabel = remember(article.publishedEpochMs) { timelineTimeLabel(article.publishedEpochMs) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(start = 16.dp, end = 16.dp, top = 11.dp, bottom = 11.dp),
        verticalAlignment = Alignment.Top
    ) {
        // Left column: Always circular Feed / Publisher Favicon aligned with first line of title
        val displaySiteTitle = article.publisherSite.ifBlank { article.feedTitle }
        Box(
            modifier = Modifier
                .padding(top = 18.dp)
                .alpha(if (article.isUnread) 1f else 0.46f)
        ) {
            FeedFaviconBadge(
                title = displaySiteTitle,
                iconUrl = article.feedIconUrl,
                loader = bitmapLoader,
                size = 26.dp,
                circular = true
            )
        }

        Spacer(modifier = Modifier.width(12.dp))

        Column(modifier = Modifier.weight(1f)) {
            // Full-width metadata line (`appinn.com · 青小蛙` or `虎扑 - 足球` on left, `19:28` flush-right)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = buildString {
                        if (article.publisherSite.isNotBlank()) {
                            append(article.publisherSite)
                            if (article.author.isNotBlank() && !article.author.equals(article.publisherSite, ignoreCase = true)) {
                                append(" · ")
                                append(article.author)
                            }
                        } else {
                            append(article.feedTitle.uppercase(Locale.getDefault()))
                        }
                        if (article.isStarred) append(" · ★")
                    },
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontSize = 13.sp,
                        letterSpacing = 0.25.sp
                    ),
                    color = if (article.isUnread) palette.mutedInk else palette.mutedInk.copy(alpha = 0.62f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(8.dp))
                if (article.isUnread) {
                    Box(
                        modifier = Modifier
                            .size(5.5.dp)
                            .clip(CircleShape)
                            .background(palette.secondaryInk)
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                }
                Text(
                    text = timeLabel,
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontSize = 13.sp,
                        fontWeight = if (article.isUnread) FontWeight.Medium else FontWeight.Normal
                    ),
                    color = if (article.isUnread) palette.secondaryInk else palette.mutedInk.copy(alpha = 0.62f)
                )
            }

            Spacer(modifier = Modifier.height(3.dp))

            // Main body row: Title + Summary on left, Enlarged Rounded Thumbnail on right
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = article.title,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontFamily = titleFontFamily,
                            fontWeight = when {
                                boldTitle -> FontWeight.Bold
                                article.isUnread -> FontWeight.Medium
                                else -> FontWeight.Normal
                            }
                        ),
                        color = if (article.isUnread) palette.primaryInk else palette.mutedInk.copy(alpha = 0.72f),
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis
                    )

                    if (article.summary.isNotBlank()) {
                        val preview = remember(article.summary) { MarkdownBlocks.plainPreview(article.summary) }
                        Spacer(modifier = Modifier.height(3.dp))
                        Text(
                            text = preview,
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = textFontFamily),
                            color = if (article.isUnread) palette.mutedInk else palette.mutedInk.copy(alpha = 0.58f),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                val thumbUrl = article.thumbnailUrl?.takeIf { it.isNotBlank() }
                if (thumbUrl != null) {
                    TimelineRightThumbnail(
                        imageUrl = thumbUrl,
                        loader = bitmapLoader,
                        size = 78.dp,
                        cornerRadius = 9.dp,
                        leadingGap = 12.dp,
                        contentAlpha = if (article.isUnread) 1f else 0.55f
                    )
                }
            }
        }
    }
}
