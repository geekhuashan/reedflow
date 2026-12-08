package app.huashan.reedflow.ui.reader

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.huashan.reedflow.engine.ArticleBlock
import app.huashan.reedflow.engine.BionicReadingFormatter
import app.huashan.reedflow.engine.HtmlArticleParser
import app.huashan.reedflow.model.ArticleItem
import app.huashan.reedflow.model.ReaderPreferences
import app.huashan.reedflow.ui.RemoteBitmapLoader
import app.huashan.reedflow.ui.components.FullWidthRemoteImage
import app.huashan.reedflow.ui.components.MonochromeChevronDownGlyph
import app.huashan.reedflow.ui.components.MonochromeCloseGlyph
import app.huashan.reedflow.ui.components.MonochromeExternalWebGlyph
import app.huashan.reedflow.ui.components.MonochromeLinesGlyph
import app.huashan.reedflow.ui.components.MonochromeMoreDotsGlyph
import app.huashan.reedflow.ui.components.MonochromeRingGlyph
import app.huashan.reedflow.ui.components.MonochromeShareGlyph
import app.huashan.reedflow.ui.components.MonochromeStarGlyph
import app.huashan.reedflow.ui.components.MonochromeTwoToneBrGlyph
import app.huashan.reedflow.ui.components.MonochromeWidePullChevron
import app.huashan.reedflow.ui.theme.AppearanceMode
import app.huashan.reedflow.ui.theme.FontDownloadStatus
import app.huashan.reedflow.ui.theme.LocalReedFlowPalette
import app.huashan.reedflow.ui.theme.ReaderFontChoice
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs

/**
 * Authentic iOS Reeder 5 Immersive Full-Screen Reader:
 * 1. Floating Top & Bottom Bars auto-hide smoothly via 120Hz GPU `graphicsLayer` as soon as you
 *    scroll down to read (zero layout resize / zero text jump), leaving only a clean status-bar
 *    paper cap at the top and edge-to-edge paper at the bottom. Scroll back up, return to top, or
 *    single-tap blank text to summon the bars back.
 * 2. Reaching the bottom and pulling further reveals iOS Reeder's signature minimalist wide `∨`
 *    chevron in the bottom whitespace; pulling past threshold advances seamlessly to Next Article.
 * 3. Pulling down at the top reveals the matching minimalist `∧` chevron to return to Previous Article.
 */
@Composable
fun ArticleReaderScreen(
    article: ArticleItem,
    preferences: ReaderPreferences,
    fontStatus: FontDownloadStatus,
    readerFontFamily: FontFamily,
    isExtractingFullText: Boolean,
    bitmapLoader: RemoteBitmapLoader,
    previousArticle: ArticleItem?,
    nextArticle: ArticleItem?,
    onClose: () -> Unit,
    onToggleRead: () -> Unit,
    onToggleStar: () -> Unit,
    onToggleBionicReading: () -> Unit,
    onToggleFullText: () -> Unit,
    onSelectFont: (ReaderFontChoice) -> Unit,
    onStepFontSize: (Float) -> Unit,
    onSelectAppearance: (AppearanceMode) -> Unit,
    onPreviousArticle: () -> Unit,
    onNextArticle: () -> Unit
) {
    var showMorePanel by rememberSaveable { mutableStateOf(false) }
    var barsHidden by remember { mutableStateOf(false) }

    BackHandler(enabled = showMorePanel) {
        showMorePanel = false
    }

    val palette = LocalReedFlowPalette.current
    val context = LocalContext.current
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    val viewConfig = LocalViewConfiguration.current
    val coroutineScope = rememberCoroutineScope()

    val hasNextArticle = nextArticle != null
    val hasPreviousArticle = previousArticle != null

    // Pre-warm adjacent articles' parsed blocks off-thread for 0.0ms frame-1 paging
    LaunchedEffect(previousArticle?.id, nextArticle?.id) {
        withContext(Dispatchers.Default) {
            previousArticle?.let { HtmlArticleParser.parseBlocks(it.activeHtml, it.articleUrl) }
            nextArticle?.let { HtmlArticleParser.parseBlocks(it.activeHtml, it.articleUrl) }
        }
    }

    // ---- 120Hz GPU Vertical Paper-Sheet Paging State ----
    var settledArticle by remember { mutableStateOf(article) }
    var outgoingArticle by remember { mutableStateOf<ArticleItem?>(null) }
    var outgoingLastScrollY by remember { mutableIntStateOf(0) }
    var activeScrollRef by remember { mutableStateOf<ScrollState?>(null) }
    var pendingDirection by remember { mutableIntStateOf(1) }
    var pendingReleaseFraction by remember { mutableFloatStateOf(0f) }
    var activeDirection by remember { mutableIntStateOf(1) }
    var isPullingBottomForNext by remember { mutableStateOf(false) }

    val sheetProgress = remember { Animatable(1f) }
    val sheetSpring = remember {
        spring<Float>(dampingRatio = 1.0f, stiffness = 360f, visibilityThreshold = 0.0005f)
    }

    if (article.id == settledArticle.id) {
        settledArticle = article
    }

    LaunchedEffect(article.id) {
        // Fresh article always starts with top & bottom bars visible at rest
        barsHidden = false
        showMorePanel = false
        isPullingBottomForNext = false
        if (article.id != settledArticle.id) {
            outgoingLastScrollY = activeScrollRef?.value ?: 0
            outgoingArticle = settledArticle
            settledArticle = article
            activeDirection = pendingDirection
            val startFrac = pendingReleaseFraction.coerceIn(0f, 0.55f)
            pendingDirection = 1
            pendingReleaseFraction = 0f

            sheetProgress.snapTo(startFrac)
            sheetProgress.animateTo(1f, sheetSpring)
            outgoingArticle = null
        }
    }

    // Smooth GPU bar-hide animation (0f = bars shown, 1f = bars hidden offscreen)
    val effectiveBarsHidden = (barsHidden && !showMorePanel) || isPullingBottomForNext
    val barHideProgress by animateFloatAsState(
        targetValue = if (effectiveBarsHidden) 1f else 0f,
        animationSpec = spring(dampingRatio = 1.0f, stiffness = 440f),
        label = "reader_bars_auto_hide"
    )

    val statusTopDp = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navBottomDp = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val topToolbarHeightDp = 52.dp
    val bottomToolbarHeightDp = 56.dp
    val contentTopPaddingDp = statusTopDp + topToolbarHeightDp + 12.dp
    val contentBottomPaddingDp = navBottomDp + bottomToolbarHeightDp + 26.dp

    val topSlideDistancePx = with(density) { (statusTopDp + topToolbarHeightDp + 8.dp).toPx() }
    val bottomSlideDistancePx = with(density) { (navBottomDp + bottomToolbarHeightDp + 12.dp).toPx() }

    val bodyTextStyle = TextStyle(
        fontFamily = readerFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = preferences.readerFontSizeSp.sp,
        lineHeight = (preferences.readerFontSizeSp * 1.65f).sp,
        letterSpacing = 0.15.sp,
        color = palette.bodyInk
    )

    val headlineTextStyle = TextStyle(
        fontFamily = readerFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = (preferences.readerFontSizeSp + 8.5f).sp,
        lineHeight = ((preferences.readerFontSizeSp + 8.5f) * 1.24f).sp,
        letterSpacing = (-0.3).sp,
        color = palette.primaryInk
    )

    val shadowHeightPx = with(density) { 18.dp.toPx() }
    val pullThresholdPx = with(density) { 74.dp.toPx() }
    val maxPullDampedPx = with(density) { 164.dp.toPx() }
    val hideScrollThresholdPx = with(density) { 18.dp.toPx() }
    val showScrollThresholdPx = with(density) { 32.dp.toPx() }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.readerBg)
    ) {
        // ====================================================================
        // Full-Screen Immersive Reading Canvas (Zero layout resize when bars hide!)
        // ====================================================================
        BoxWithConstraints(
            modifier = Modifier.fillMaxSize()
        ) {
            val containerHeightPx = with(density) { maxHeight.toPx().coerceAtLeast(1f) }
            val outArt = outgoingArticle

            if (outArt != null && activeDirection == 1) {
                // Outgoing sheet receding upward with -30% parallax while Next sheet rises over it
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            val p = sheetProgress.value
                            translationY = -size.height * 0.30f * p
                        }
                        .drawWithContent {
                            drawContent()
                            val p = sheetProgress.value
                            drawRect(Color.Black.copy(alpha = 0.09f * p))
                        }
                ) {
                    StaticArticleSheetBody(
                        article = outArt,
                        initialScrollY = outgoingLastScrollY,
                        topContentPadding = contentTopPaddingDp,
                        bottomContentPadding = contentBottomPaddingDp,
                        preferences = preferences,
                        readerFontFamily = readerFontFamily,
                        bodyTextStyle = bodyTextStyle,
                        headlineTextStyle = headlineTextStyle,
                        bitmapLoader = bitmapLoader
                    )
                }
            }

            key(settledArticle.id) {
                val scrollState = rememberScrollState()
                LaunchedEffect(scrollState) {
                    activeScrollRef = scrollState
                }

                // Auto-hide / auto-show bars on scroll direction (exact iOS Reeder behavior!)
                LaunchedEffect(scrollState) {
                    var lastScrollY = scrollState.value
                    var downAccum = 0
                    var upAccum = 0
                    androidx.compose.runtime.snapshotFlow { scrollState.value }.collect { y ->
                        val dy = y - lastScrollY
                        lastScrollY = y
                        if (y <= 10) {
                            downAccum = 0
                            upAccum = 0
                            if (barsHidden) barsHidden = false
                            return@collect
                        }
                        if (dy > 0) {
                            // Scrolling down to read -> auto-hide top & bottom bars!
                            downAccum += dy
                            upAccum = 0
                            if (downAccum >= hideScrollThresholdPx && !barsHidden) {
                                barsHidden = true
                                showMorePanel = false
                            }
                        } else if (dy < 0) {
                            // Scrolling back up -> reveal bars once deliberate upward motion occurs
                            upAccum += -dy
                            downAccum = 0
                            // Avoid flashing bars back on if we're right at maxValue bouncing off bottom pull
                            val nearBottom = scrollState.maxValue > 0 && y >= scrollState.maxValue - 8
                            if (upAccum >= showScrollThresholdPx && barsHidden && !nearBottom) {
                                barsHidden = false
                            }
                        }
                    }
                }

                val pullOffsetAnim = remember { Animatable(0f) }
                var rawPullPx by remember { mutableFloatStateOf(0f) }
                var crossedHapticThreshold by remember { mutableStateOf(false) }

                val latestPrev by rememberUpdatedState(previousArticle)
                val latestNext by rememberUpdatedState(nextArticle)
                val latestOnPrev by rememberUpdatedState(onPreviousArticle)
                val latestOnNext by rememberUpdatedState(onNextArticle)

                val pullConnection = remember(scrollState) {
                    object : NestedScrollConnection {
                        override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                            if (rawPullPx > 0f && available.y < 0f) {
                                val nextRaw = (rawPullPx + available.y / 0.54f).coerceAtLeast(0f)
                                rawPullPx = nextRaw
                                val damped = (rawPullPx * 0.54f).coerceAtMost(maxPullDampedPx)
                                if (damped < pullThresholdPx) crossedHapticThreshold = false
                                coroutineScope.launch { pullOffsetAnim.snapTo(damped) }
                                return Offset(0f, available.y)
                            }
                            if (rawPullPx < 0f && available.y > 0f) {
                                val nextRaw = (rawPullPx + available.y / 0.54f).coerceAtMost(0f)
                                rawPullPx = nextRaw
                                val damped = (rawPullPx * 0.54f).coerceAtLeast(-maxPullDampedPx)
                                if (abs(damped) < pullThresholdPx) crossedHapticThreshold = false
                                if (nextRaw == 0f) isPullingBottomForNext = false
                                coroutineScope.launch { pullOffsetAnim.snapTo(damped) }
                                return Offset(0f, available.y)
                            }
                            return Offset.Zero
                        }

                        override fun onPostScroll(
                            consumed: Offset,
                            available: Offset,
                            source: NestedScrollSource
                        ): Offset {
                            if (source != NestedScrollSource.UserInput || outgoingArticle != null) {
                                return Offset.Zero
                            }
                            // Top pull-down -> Previous Article (`∧`)
                            if (available.y > 0f && scrollState.value == 0 && latestPrev != null) {
                                rawPullPx += available.y
                                val damped = (rawPullPx * 0.54f).coerceAtMost(maxPullDampedPx)
                                if (damped >= pullThresholdPx && !crossedHapticThreshold) {
                                    crossedHapticThreshold = true
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                }
                                coroutineScope.launch { pullOffsetAnim.snapTo(damped) }
                                return Offset(0f, available.y)
                            }
                            // Bottom pull-up -> Next Article (`∨`, auto-hiding bars cleanly)
                            if (available.y < 0f && !scrollState.canScrollForward && latestNext != null) {
                                isPullingBottomForNext = true
                                barsHidden = true
                                showMorePanel = false
                                rawPullPx += available.y
                                val damped = (rawPullPx * 0.54f).coerceAtLeast(-maxPullDampedPx)
                                if (abs(damped) >= pullThresholdPx && !crossedHapticThreshold) {
                                    crossedHapticThreshold = true
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                }
                                coroutineScope.launch { pullOffsetAnim.snapTo(damped) }
                                return Offset(0f, available.y)
                            }
                            return Offset.Zero
                        }

                        override suspend fun onPreFling(available: Velocity): Velocity {
                            val currentDamped = pullOffsetAnim.value
                            rawPullPx = 0f
                            crossedHapticThreshold = false

                            if (currentDamped >= pullThresholdPx && latestPrev != null) {
                                isPullingBottomForNext = false
                                pendingDirection = -1
                                pendingReleaseFraction = (currentDamped / containerHeightPx).coerceIn(0.04f, 0.45f)
                                pullOffsetAnim.snapTo(0f)
                                latestOnPrev()
                                return available
                            }
                            if (currentDamped <= -pullThresholdPx && latestNext != null) {
                                isPullingBottomForNext = false
                                pendingDirection = 1
                                pendingReleaseFraction = (abs(currentDamped) / containerHeightPx).coerceIn(0.04f, 0.42f)
                                pullOffsetAnim.snapTo(0f)
                                latestOnNext()
                                return available
                            }
                            if (abs(currentDamped) > 0.5f) {
                                pullOffsetAnim.animateTo(
                                    targetValue = 0f,
                                    animationSpec = spring(dampingRatio = 1f, stiffness = 480f)
                                )
                                isPullingBottomForNext = false
                                return available
                            }
                            isPullingBottomForNext = false
                            return Velocity.Zero
                        }
                    }
                }

                LaunchedEffect(scrollState.isScrollInProgress) {
                    if (!scrollState.isScrollInProgress && abs(pullOffsetAnim.value) > 0.5f && rawPullPx == 0f) {
                        pullOffsetAnim.animateTo(0f, spring(dampingRatio = 1f, stiffness = 480f))
                        isPullingBottomForNext = false
                    }
                }

                Box(modifier = Modifier.fillMaxSize()) {
                    val curPull = pullOffsetAnim.value

                    // ---- Minimalist iOS Reeder Top `∧` Chevron (Pull Down -> Previous) ----
                    if (curPull > 6f && previousArticle != null) {
                        val progress = (curPull / pullThresholdPx).coerceIn(0f, 1f)
                        val ready = curPull >= pullThresholdPx
                        val scale by animateFloatAsState(
                            targetValue = if (ready) 1.08f else (0.82f + 0.18f * progress),
                            animationSpec = spring(dampingRatio = 0.75f, stiffness = 500f),
                            label = "prev_chevron_scale"
                        )
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .padding(top = statusTopDp + 12.dp)
                                .height(with(density) { curPull.toDp().coerceAtLeast(36.dp) }),
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                modifier = Modifier.graphicsLayer {
                                    alpha = (progress * 1.15f).coerceIn(0f, 1f)
                                    scaleX = scale
                                    scaleY = scale
                                }
                            ) {
                                MonochromeWidePullChevron(
                                    pointDown = false,
                                    tint = if (ready) palette.secondaryInk else palette.mutedInk,
                                    width = 40.dp,
                                    height = 20.dp
                                )
                            }
                        }
                    }

                    // ---- Minimalist iOS Reeder Bottom `∨` Chevron (Photo 3: Pull Up -> Next!) ----
                    if (curPull < -6f && nextArticle != null) {
                        val pullAbs = abs(curPull)
                        val progress = (pullAbs / pullThresholdPx).coerceIn(0f, 1f)
                        val ready = pullAbs >= pullThresholdPx
                        val scale by animateFloatAsState(
                            targetValue = if (ready) 1.08f else (0.82f + 0.18f * progress),
                            animationSpec = spring(dampingRatio = 0.75f, stiffness = 500f),
                            label = "next_chevron_scale"
                        )
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(bottom = navBottomDp + 20.dp)
                                .height(with(density) { pullAbs.toDp().coerceAtLeast(44.dp) }),
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                modifier = Modifier.graphicsLayer {
                                    alpha = (progress * 1.15f).coerceIn(0f, 1f)
                                    scaleX = scale
                                    scaleY = scale
                                }
                            ) {
                                MonochromeWidePullChevron(
                                    pointDown = true,
                                    tint = if (ready) palette.secondaryInk else palette.mutedInk,
                                    width = 40.dp,
                                    height = 20.dp
                                )
                            }
                        }
                    }

                    // ---- Active Article Sheet (GPU graphicsLayer + single-tap bar toggle) ----
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                val p = sheetProgress.value
                                val sheetTransY = if (outArt != null) {
                                    if (activeDirection == 1) {
                                        size.height * (1f - p)
                                    } else {
                                        -size.height * 0.28f * (1f - p)
                                    }
                                } else {
                                    0f
                                }
                                translationY = sheetTransY + pullOffsetAnim.value
                            }
                            .drawWithContent {
                                val p = sheetProgress.value
                                if (outArt != null && activeDirection == 1 && p in 0.005f..0.995f) {
                                    drawRect(
                                        brush = Brush.verticalGradient(
                                            colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.12f * p)),
                                            startY = -shadowHeightPx,
                                            endY = 0f
                                        ),
                                        topLeft = Offset(0f, -shadowHeightPx),
                                        size = Size(size.width, shadowHeightPx)
                                    )
                                }
                                drawContent()
                                if (outArt != null && activeDirection == -1 && p < 0.999f) {
                                    drawRect(Color.Black.copy(alpha = 0.09f * (1f - p)))
                                }

                                // Thin iOS Reeder right-edge scroll position indicator while scrolling
                                if (scrollState.isScrollInProgress && scrollState.maxValue > 40) {
                                    val barW = 2.6.dp.toPx()
                                    val marginEnd = 3.dp.toPx()
                                    val topSafe = with(density) { (statusTopDp + 8.dp).toPx() }
                                    val botSafe = with(density) { (navBottomDp + 12.dp).toPx() }
                                    val trackH = (size.height - topSafe - botSafe).coerceAtLeast(40f)
                                    val totalContentH = size.height + scrollState.maxValue
                                    val thumbH = ((size.height / totalContentH) * trackH).coerceIn(32.dp.toPx(), trackH * 0.6f)
                                    val frac = (scrollState.value.toFloat() / scrollState.maxValue.toFloat()).coerceIn(0f, 1f)
                                    val thumbY = topSafe + (trackH - thumbH) * frac
                                    drawRoundRect(
                                        color = palette.mutedInk.copy(alpha = 0.45f),
                                        topLeft = Offset(size.width - marginEnd - barW, thumbY),
                                        size = Size(barW, thumbH),
                                        cornerRadius = CornerRadius(barW / 2f, barW / 2f)
                                    )
                                }
                            }
                            // Only cover the paper area so pulling past top/bottom reveals `∧` / `∨` underneath!
                            .nestedScroll(pullConnection)
                            // Non-intrusive tap detector on Final pass: tapping blank text toggles bars,
                            // while underlined links, scrolling, and long-press text selection remain untouched!
                            .pointerInput(viewConfig) {
                                val slopSq = viewConfig.touchSlop * viewConfig.touchSlop
                                awaitPointerEventScope {
                                    while (true) {
                                        val downEvt = awaitPointerEvent(PointerEventPass.Initial)
                                        val firstDown = downEvt.changes.firstOrNull { it.pressed } ?: continue
                                        if (downEvt.changes.size > 1) continue
                                        val downPos = firstDown.position
                                        val downTime = firstDown.uptimeMillis
                                        var movedOrMulti = false
                                        var wasConsumedByChild = false
                                        while (true) {
                                            val evt = awaitPointerEvent(PointerEventPass.Final)
                                            if (evt.changes.size > 1) movedOrMulti = true
                                            val ch = evt.changes.firstOrNull { it.id == firstDown.id } ?: break
                                            val dx = ch.position.x - downPos.x
                                            val dy = ch.position.y - downPos.y
                                            if (dx * dx + dy * dy > slopSq) movedOrMulti = true
                                            if (ch.isConsumed) wasConsumedByChild = true
                                            if (!ch.pressed) {
                                                val dt = ch.uptimeMillis - downTime
                                                if (!movedOrMulti && !wasConsumedByChild && dt in 15L..280L) {
                                                    if (showMorePanel) {
                                                        showMorePanel = false
                                                    } else {
                                                        barsHidden = !barsHidden
                                                    }
                                                }
                                                break
                                            }
                                        }
                                    }
                                }
                            }
                    ) {
                        // Clip background strictly to the scrolled sheet bounds so revealed pull gap shows chevron!
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(palette.readerBg)
                        ) {
                            ArticleContentColumn(
                                article = settledArticle,
                                scrollState = scrollState,
                                topContentPadding = contentTopPaddingDp,
                                bottomContentPadding = contentBottomPaddingDp,
                                preferences = preferences,
                                readerFontFamily = readerFontFamily,
                                bodyTextStyle = bodyTextStyle,
                                headlineTextStyle = headlineTextStyle,
                                bitmapLoader = bitmapLoader
                            )
                        }
                    }
                }
            }

            if (outArt != null && activeDirection == -1) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            val p = sheetProgress.value
                            translationY = size.height * p
                        }
                        .drawWithContent {
                            val p = sheetProgress.value
                            if (p in 0.005f..0.995f) {
                                drawRect(
                                    brush = Brush.verticalGradient(
                                        colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.13f * (1f - p))),
                                        startY = -shadowHeightPx,
                                        endY = 0f
                                    ),
                                    topLeft = Offset(0f, -shadowHeightPx),
                                    size = Size(size.width, shadowHeightPx)
                                )
                            }
                            drawContent()
                        }
                        .background(palette.readerBg)
                ) {
                    StaticArticleSheetBody(
                        article = outArt,
                        initialScrollY = outgoingLastScrollY,
                        topContentPadding = contentTopPaddingDp,
                        bottomContentPadding = contentBottomPaddingDp,
                        preferences = preferences,
                        readerFontFamily = readerFontFamily,
                        bodyTextStyle = bodyTextStyle,
                        headlineTextStyle = headlineTextStyle,
                        bitmapLoader = bitmapLoader
                    )
                }
            }
        }

        // ====================================================================
        // Clean Status-Bar Paper Cap (always keeps clock/battery legible like Photo 2!)
        // ====================================================================
        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .height(statusTopDp)
                .background(palette.readerBg)
        )

        // ====================================================================
        // Auto-Hiding Floating Top Toolbar (`×`  |  `···`  |  `Share [↑]`)
        // ====================================================================
        if (barHideProgress < 0.995f) {
            Column(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .graphicsLayer {
                        translationY = -topSlideDistancePx * barHideProgress
                        alpha = (1f - barHideProgress * 1.15f).coerceIn(0f, 1f)
                    }
                    .background(palette.readerBg)
                    .statusBarsPadding()
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(topToolbarHeightDp)
                        .padding(horizontal = 12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.CenterStart)
                            .size(44.dp)
                            .clip(CircleShape)
                            .clickable(enabled = !effectiveBarsHidden, onClick = onClose),
                        contentAlignment = Alignment.Center
                    ) {
                        MonochromeCloseGlyph(
                            tint = palette.secondaryInk,
                            size = 23.dp
                        )
                    }

                    Box(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .clip(RoundedCornerShape(999.dp))
                            .background(if (showMorePanel) palette.elevatedBg else Color.Transparent)
                            .clickable(enabled = !effectiveBarsHidden) { showMorePanel = !showMorePanel }
                            .padding(horizontal = 16.dp, vertical = 9.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        MonochromeMoreDotsGlyph(
                            tint = palette.secondaryInk,
                            size = 25.dp
                        )
                    }

                    Box(
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .size(44.dp)
                            .clip(CircleShape)
                            .clickable(enabled = !effectiveBarsHidden) {
                                val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_SUBJECT, article.title)
                                    putExtra(
                                        Intent.EXTRA_TEXT,
                                        "${article.title}\n${article.articleUrl}".trim()
                                    )
                                }
                                context.startActivity(Intent.createChooser(sendIntent, "Share Article"))
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        MonochromeShareGlyph(
                            tint = palette.secondaryInk,
                            size = 24.dp
                        )
                    }
                }

                AnimatedVisibility(
                    visible = showMorePanel,
                    enter = expandVertically(spring(dampingRatio = 1f, stiffness = 480f)) + fadeIn(tween(170)),
                    exit = shrinkVertically(spring(dampingRatio = 1f, stiffness = 520f)) + fadeOut(tween(120))
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(palette.elevatedBg.copy(alpha = 0.94f))
                    ) {
                        HorizontalDivider(thickness = 0.5.dp, color = palette.hairline)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .padding(horizontal = 16.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                ReaderFontChoice.entries.forEach { choice ->
                                    val selected = preferences.readerFontChoice == choice
                                    val cached = choice in fontStatus.cachedChoices
                                    val downloading = fontStatus.downloadingChoice == choice
                                    val label = buildString {
                                        append(choice.displayName)
                                        if (!cached && !downloading) append(" ↓")
                                        if (downloading) append(" …")
                                    }
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(999.dp))
                                            .background(if (selected) palette.selectedRowBg else Color.Transparent)
                                            .clickable { onSelectFont(choice) }
                                            .padding(horizontal = 12.dp, vertical = 6.dp)
                                    ) {
                                        Text(
                                            text = label,
                                            fontSize = 14.sp,
                                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                            color = if (selected) palette.primaryInk else palette.secondaryInk
                                        )
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.width(12.dp))

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(palette.selectedRowBg)
                                        .clickable { onStepFontSize(-1f) }
                                        .padding(horizontal = 11.dp, vertical = 5.dp)
                                ) {
                                    Text("A-", fontSize = 14.sp, fontWeight = FontWeight.Medium, color = palette.primaryInk)
                                }
                                Text(
                                    text = String.format(Locale.US, "%.1f", preferences.readerFontSizeSp),
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = palette.primaryInk
                                )
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(palette.selectedRowBg)
                                        .clickable { onStepFontSize(1f) }
                                        .padding(horizontal = 11.dp, vertical = 5.dp)
                                ) {
                                    Text("A+", fontSize = 14.sp, fontWeight = FontWeight.Medium, color = palette.primaryInk)
                                }
                            }
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 16.dp, end = 16.dp, bottom = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                AppearanceMode.entries.forEach { mode ->
                                    val active = preferences.appearanceMode == mode
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(999.dp))
                                            .background(if (active) palette.selectedRowBg else Color.Transparent)
                                            .clickable { onSelectAppearance(mode) }
                                            .padding(horizontal = 10.dp, vertical = 5.dp)
                                    ) {
                                        Text(
                                            text = mode.label,
                                            fontSize = 13.sp,
                                            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                                            color = if (active) palette.primaryInk else palette.mutedInk
                                        )
                                    }
                                }
                            }

                            if (article.articleUrl.isNotBlank()) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(999.dp))
                                        .clickable {
                                            showMorePanel = false
                                            runCatching {
                                                context.startActivity(
                                                    Intent(Intent.ACTION_VIEW, Uri.parse(article.articleUrl))
                                                )
                                            }
                                        }
                                        .padding(horizontal = 10.dp, vertical = 5.dp)
                                ) {
                                    MonochromeExternalWebGlyph(tint = palette.secondaryInk, size = 18.dp)
                                    Spacer(modifier = Modifier.width(5.dp))
                                    Text(
                                        text = "Browser",
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = palette.secondaryInk
                                    )
                                }
                            }
                        }
                        HorizontalDivider(thickness = 0.5.dp, color = palette.hairline)
                    }
                }
            }
        }

        // ====================================================================
        // Auto-Hiding Floating Bottom Thumb Bar (`○` | `☆` | `⌄` | `≡` | `BR`)
        // ====================================================================
        if (barHideProgress < 0.995f) {
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .graphicsLayer {
                        translationY = bottomSlideDistancePx * barHideProgress
                        alpha = (1f - barHideProgress * 1.15f).coerceIn(0f, 1f)
                    }
                    .background(palette.readerBg)
                    .navigationBarsPadding()
            ) {
                HorizontalDivider(thickness = 0.5.dp, color = palette.hairline)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(bottomToolbarHeightDp)
                        .padding(horizontal = 18.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(46.dp)
                            .clip(CircleShape)
                            .clickable(enabled = !effectiveBarsHidden, onClick = onToggleRead),
                        contentAlignment = Alignment.Center
                    ) {
                        MonochromeRingGlyph(
                            filled = article.isUnread,
                            tint = palette.secondaryInk,
                            size = 23.dp
                        )
                    }

                    Box(
                        modifier = Modifier
                            .size(46.dp)
                            .clip(CircleShape)
                            .clickable(enabled = !effectiveBarsHidden, onClick = onToggleStar),
                        contentAlignment = Alignment.Center
                    ) {
                        MonochromeStarGlyph(
                            filled = article.isStarred,
                            tint = palette.secondaryInk,
                            size = 25.dp
                        )
                    }

                    Box(
                        modifier = Modifier
                            .size(46.dp)
                            .clip(CircleShape)
                            .clickable(
                                enabled = !effectiveBarsHidden && hasNextArticle && outgoingArticle == null,
                                onClick = {
                                    pendingDirection = 1
                                    pendingReleaseFraction = 0f
                                    onNextArticle()
                                }
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        MonochromeChevronDownGlyph(
                            tint = if (hasNextArticle) palette.secondaryInk else palette.hairline,
                            size = 24.dp
                        )
                    }

                    val fullTextActive = !article.fullContentHtml.isNullOrBlank()
                    Box(
                        modifier = Modifier
                            .size(46.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(if (fullTextActive) palette.elevatedBg else Color.Transparent)
                            .clickable(enabled = !effectiveBarsHidden, onClick = onToggleFullText),
                        contentAlignment = Alignment.Center
                    ) {
                        if (isExtractingFullText) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(19.dp),
                                strokeWidth = 1.9.dp,
                                color = palette.secondaryInk
                            )
                        } else {
                            MonochromeLinesGlyph(
                                tint = palette.secondaryInk,
                                size = 23.dp
                            )
                        }
                    }

                    val brOn = preferences.bionicReadingEnabled
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(if (brOn) palette.elevatedBg else Color.Transparent)
                            .clickable(enabled = !effectiveBarsHidden, onClick = onToggleBionicReading)
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        MonochromeTwoToneBrGlyph(
                            active = brOn,
                            boldTint = palette.secondaryInk,
                            lightTint = palette.mutedInk
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StaticArticleSheetBody(
    article: ArticleItem,
    initialScrollY: Int,
    topContentPadding: Dp,
    bottomContentPadding: Dp,
    preferences: ReaderPreferences,
    readerFontFamily: FontFamily,
    bodyTextStyle: TextStyle,
    headlineTextStyle: TextStyle,
    bitmapLoader: RemoteBitmapLoader
) {
    val frozenScroll = remember(article.id) { ScrollState(initialScrollY) }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(LocalReedFlowPalette.current.readerBg)
    ) {
        ArticleContentColumn(
            article = article,
            scrollState = frozenScroll,
            topContentPadding = topContentPadding,
            bottomContentPadding = bottomContentPadding,
            preferences = preferences,
            readerFontFamily = readerFontFamily,
            bodyTextStyle = bodyTextStyle,
            headlineTextStyle = headlineTextStyle,
            bitmapLoader = bitmapLoader
        )
    }
}

@Composable
private fun ArticleContentColumn(
    article: ArticleItem,
    scrollState: ScrollState,
    topContentPadding: Dp,
    bottomContentPadding: Dp,
    preferences: ReaderPreferences,
    readerFontFamily: FontFamily,
    bodyTextStyle: TextStyle,
    headlineTextStyle: TextStyle,
    bitmapLoader: RemoteBitmapLoader
) {
    val palette = LocalReedFlowPalette.current
    val context = LocalContext.current

    val blocks = remember(article.id, article.activeHtml) {
        HtmlArticleParser.parseBlocks(article.activeHtml, article.articleUrl)
    }
    val dateHeader = remember(article.publishedEpochMs) {
        val fmt = DateTimeFormatter.ofPattern("EEEE, MMMM d, yyyy 'AT' HH:mm", Locale.US)
        Instant.ofEpochMilli(article.publishedEpochMs)
            .atZone(ZoneId.systemDefault())
            .format(fmt)
            .uppercase(Locale.US)
    }

    SelectionContainer {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(scrollState)
                .padding(
                    start = 22.dp,
                    end = 22.dp,
                    top = topContentPadding,
                    bottom = bottomContentPadding
                )
        ) {
            Text(
                text = dateHeader,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    letterSpacing = 0.25.sp
                ),
                color = palette.mutedInk
            )
            Spacer(modifier = Modifier.height(10.dp))

            Text(
                text = article.title,
                style = headlineTextStyle
            )
            Spacer(modifier = Modifier.height(10.dp))

            if (article.author.isNotBlank()) {
                Text(
                    text = article.author.uppercase(Locale.getDefault()),
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        letterSpacing = 0.3.sp
                    ),
                    color = palette.mutedInk
                )
                Spacer(modifier = Modifier.height(2.dp))
            }
            Text(
                text = article.feedTitle.uppercase(Locale.getDefault()),
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    letterSpacing = 0.3.sp
                ),
                color = palette.mutedInk
            )

            Spacer(modifier = Modifier.height(28.dp))

            blocks.forEach { block ->
                when (block) {
                    is ArticleBlock.Heading -> {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = block.text,
                            style = TextStyle(
                                fontFamily = readerFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = (preferences.readerFontSizeSp + 3.5f).sp,
                                lineHeight = ((preferences.readerFontSizeSp + 3.5f) * 1.38f).sp,
                                color = palette.primaryInk
                            )
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                    }
                    is ArticleBlock.Paragraph -> {
                        Text(
                            text = BionicReadingFormatter.format(
                                text = block.text,
                                enabled = preferences.bionicReadingEnabled,
                                links = block.links
                            ),
                            style = bodyTextStyle
                        )
                        Spacer(modifier = Modifier.height(20.dp))
                    }
                    is ArticleBlock.PullQuote -> {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(IntrinsicSize.Min)
                                .padding(vertical = 4.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(2.5.dp)
                                    .fillMaxHeight()
                                    .clip(RoundedCornerShape(2.dp))
                                    .background(palette.mutedInk)
                            )
                            Spacer(modifier = Modifier.width(14.dp))
                            Text(
                                text = BionicReadingFormatter.format(
                                    text = block.text,
                                    enabled = preferences.bionicReadingEnabled,
                                    links = block.links
                                ),
                                style = bodyTextStyle.copy(color = palette.secondaryInk)
                            )
                        }
                        Spacer(modifier = Modifier.height(20.dp))
                    }
                    is ArticleBlock.ListItem -> {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 12.dp)
                        ) {
                            Text(
                                text = "${block.bullet} ",
                                style = bodyTextStyle.copy(color = palette.mutedInk)
                            )
                            Text(
                                text = BionicReadingFormatter.format(
                                    text = block.text,
                                    enabled = preferences.bionicReadingEnabled,
                                    links = block.links
                                ),
                                style = bodyTextStyle
                            )
                        }
                    }
                    is ArticleBlock.CodeBlock -> {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(palette.elevatedBg)
                                .horizontalScroll(rememberScrollState())
                                .padding(14.dp)
                        ) {
                            Text(
                                text = block.code,
                                style = TextStyle(
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 14.5.sp,
                                    lineHeight = 22.sp,
                                    color = palette.bodyInk
                                )
                            )
                        }
                        Spacer(modifier = Modifier.height(20.dp))
                    }
                    is ArticleBlock.Image -> {
                        FullWidthRemoteImage(
                            imageUrl = block.url,
                            altText = block.alt,
                            loader = bitmapLoader
                        )
                        Spacer(modifier = Modifier.height(20.dp))
                    }
                    is ArticleBlock.EmbeddedMedia -> {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(palette.elevatedBg)
                                .clickable {
                                    runCatching {
                                        context.startActivity(
                                            Intent(Intent.ACTION_VIEW, Uri.parse(block.url))
                                        )
                                    }
                                }
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "▶ ${block.providerLabel}",
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = palette.primaryInk
                                )
                                Text(
                                    text = block.url,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = palette.mutedInk,
                                    maxLines = 1
                                )
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            MonochromeExternalWebGlyph(tint = palette.secondaryInk, size = 18.dp)
                        }
                        Spacer(modifier = Modifier.height(20.dp))
                    }
                    ArticleBlock.Divider -> {
                        HorizontalDivider(
                            modifier = Modifier.padding(vertical = 16.dp),
                            thickness = 0.5.dp,
                            color = palette.hairline
                        )
                    }
                }
            }
        }
    }
}
