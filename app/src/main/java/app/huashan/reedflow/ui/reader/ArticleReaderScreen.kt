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
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.referentialEqualityPolicy
import androidx.compose.runtime.SideEffect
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
import androidx.compose.ui.draw.alpha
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
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontSynthesis
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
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
import app.huashan.reedflow.ui.components.MonochromeTextAlignGlyph
import app.huashan.reedflow.ui.components.MonochromeTwoToneBrGlyph
import app.huashan.reedflow.ui.components.MonochromeWidePullChevron
import app.huashan.reedflow.ui.components.ReederCoralPillSwitch
import app.huashan.reedflow.ui.components.ReederSlimSlider
import app.huashan.reedflow.ui.theme.AppearanceMode
import app.huashan.reedflow.ui.theme.FontDownloadStatus
import app.huashan.reedflow.ui.theme.LocalReedFlowPalette
import app.huashan.reedflow.ui.theme.ReaderFontChoice
import app.huashan.reedflow.ui.theme.ReaderFontScript
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.first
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
    onSelectImportedFont: (ReaderFontScript, String?) -> Unit,
    onImportFont: () -> Unit,
    onResetAppearance: () -> Unit,
    onStepFontSize: (Float) -> Unit,
    onSelectAppearance: (AppearanceMode) -> Unit,
    onUpdatePreference: ((ReaderPreferences) -> ReaderPreferences) -> Unit,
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

    // How many blocks the live sheet has laid out, per article. The frozen copy that slides away when
    // paging lays out only those, not the rest of a long article the reader never reached.
    val revealedBlockCounts = remember { HashMap<Long, Int>() }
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

    LaunchedEffect(preferences.autoHideReaderBars) {
        if (!preferences.autoHideReaderBars) {
            barsHidden = false
        }
    }

    // Smooth GPU bar-hide animation (0f = bars shown, 1f = bars hidden offscreen)
    val effectiveBarsHidden = ((barsHidden && preferences.autoHideReaderBars) && !showMorePanel) || isPullingBottomForNext
    // Read from long-lived scroll/pointer coroutines, which would otherwise see stale values.
    val latestBarsHidden by rememberUpdatedState(effectiveBarsHidden)
    val latestAutoHide by rememberUpdatedState(preferences.autoHideReaderBars)
    val barHideProgress by animateFloatAsState(
        targetValue = if (effectiveBarsHidden) 1f else 0f,
        animationSpec = spring(dampingRatio = 1.0f, stiffness = 440f),
        label = "reader_bars_auto_hide"
    )
    // Buttons keep working while a bar is still mostly on screen, so a tap that lands just as it starts
    // sliding away still counts instead of doing nothing.
    val barsTappable = barHideProgress < 0.5f
    val moreSheetProgress by animateFloatAsState(
        targetValue = if (showMorePanel) 1f else 0f,
        animationSpec = spring(dampingRatio = 1.0f, stiffness = 430f),
        label = "reader_more_sheet_progress"
    )

    val statusTopDp = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navBottomDp = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val topToolbarHeightDp = 52.dp
    val bottomToolbarHeightDp = 56.dp
    val contentTopPaddingDp = statusTopDp + topToolbarHeightDp + 12.dp
    val contentBottomPaddingDp = navBottomDp + bottomToolbarHeightDp + 26.dp

    val topSlideDistancePx = with(density) { (statusTopDp + topToolbarHeightDp + 8.dp).toPx() }
    val bottomSlideDistancePx = with(density) { (navBottomDp + bottomToolbarHeightDp + 12.dp).toPx() }

    val effectiveFontSizeSp = preferences.effectiveReaderFontSizeSp
    val effectivePrimaryInk = if (preferences.increaseContrast) {
        if (palette.isDark) Color(0xFFF6F6FA) else Color(0xFF222221)
    } else {
        if (palette.isDark) Color(0xFFD8D8DE) else Color(0xFF50504E)
    }
    val effectiveBodyInk = if (preferences.increaseContrast) {
        if (palette.isDark) Color(0xFFEAEAEF) else Color(0xFF2B2B2A)
    } else {
        if (palette.isDark) Color(0xFFC8C8D0) else Color(0xFF555553)
    }

    val bodyTextStyle = TextStyle(
        fontFamily = readerFontFamily,
        fontWeight = if (preferences.readerBodyBold) FontWeight.Bold else FontWeight.Normal,
        fontStyle = if (preferences.readerBodyItalic) FontStyle.Italic else FontStyle.Normal,
        fontSynthesis = FontSynthesis.All,
        fontSize = effectiveFontSizeSp.sp,
        lineHeight = (effectiveFontSizeSp * preferences.readerLineSpacing).sp,
        letterSpacing = 0.15.sp,
        color = effectiveBodyInk
    )

    val headlineSizeSp = (effectiveFontSizeSp * preferences.readerTitleScale).coerceIn(19f, 46f)
    val headlineTextStyle = TextStyle(
        fontFamily = if (preferences.useSystemFontForTitle) FontFamily.SansSerif else readerFontFamily,
        fontWeight = if (preferences.readerTitleBold) FontWeight.Bold else FontWeight.Normal,
        fontSize = headlineSizeSp.sp,
        lineHeight = (headlineSizeSp * 1.24f).sp,
        letterSpacing = (-0.3).sp,
        color = effectivePrimaryInk,
        textAlign = if (preferences.readerTitleCentered) TextAlign.Center else TextAlign.Start
    )

    val shadowHeightPx = with(density) { 18.dp.toPx() }
    val pullThresholdPx = with(density) { 74.dp.toPx() }
    val maxPullDampedPx = with(density) { 164.dp.toPx() }
    // Bars hide only after a deliberate read-scroll, so a nudge while reaching for a button keeps them.
    val hideScrollThresholdPx = with(density) { 80.dp.toPx() }
    val showScrollThresholdPx = with(density) { 32.dp.toPx() }
    // Within this distance of the end of an article the bars come back, with the next-article button.
    val endRevealPx = with(density) { 16.dp.toPx() }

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
                        revealedBlocks = revealedBlockCounts[outArt.id] ?: Int.MAX_VALUE,
                        initialScrollY = outgoingLastScrollY,
                        topContentPadding = contentTopPaddingDp,
                        bottomContentPadding = contentBottomPaddingDp,
                        preferences = preferences,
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

                // Bars hide when you scroll down to read and come back when you scroll up, at the top,
                // and at the end of the article (so "next article" is in reach when you finish).
                LaunchedEffect(scrollState) {
                    var lastScrollY = scrollState.value
                    var downAccum = 0
                    var upAccum = 0
                    androidx.compose.runtime.snapshotFlow { scrollState.value }.collect { y ->
                        val dy = y - lastScrollY
                        lastScrollY = y
                        val atEnd = scrollState.maxValue > 0 && y >= scrollState.maxValue - endRevealPx
                        if (y <= 10 || atEnd) {
                            downAccum = 0
                            upAccum = 0
                            if (barsHidden) barsHidden = false
                            return@collect
                        }
                        if (dy > 0) {
                            upAccum = 0
                            if (barsHidden) {
                                // Count only scrolling done while the bars are up: after a tap brings them
                                // back, a small slip of the thumb must not hide them again at once.
                                downAccum = 0
                            } else {
                                downAccum += dy
                                if (latestAutoHide && downAccum >= hideScrollThresholdPx) {
                                    barsHidden = true
                                    showMorePanel = false
                                }
                            }
                        } else if (dy < 0) {
                            upAccum += -dy
                            downAccum = 0
                            if (upAccum >= showScrollThresholdPx && barsHidden) {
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
                            // Bottom pull-up -> Next Article (`∨`); bars step aside only while pulling
                            if (available.y < 0f && !scrollState.canScrollForward && latestNext != null) {
                                isPullingBottomForNext = true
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
                                        val inHiddenBarStrip = latestBarsHidden && (
                                            downPos.y >= size.height - bottomSlideDistancePx ||
                                                downPos.y <= topSlideDistancePx
                                            )
                                        if (inHiddenBarStrip) {
                                            // A tap where a hidden bar sits only brings the bars back; it must not
                                            // open a link or image underneath. Scrolls and long presses pass through.
                                            var moved = false
                                            while (true) {
                                                val evt = awaitPointerEvent(PointerEventPass.Initial)
                                                if (evt.changes.size > 1) moved = true
                                                val ch = evt.changes.firstOrNull { it.id == firstDown.id } ?: break
                                                val dx = ch.position.x - downPos.x
                                                val dy = ch.position.y - downPos.y
                                                if (dx * dx + dy * dy > slopSq) moved = true
                                                if (!ch.pressed) {
                                                    if (!moved && ch.uptimeMillis - downTime <= 400L) {
                                                        ch.consume()
                                                        barsHidden = false
                                                    }
                                                    break
                                                }
                                            }
                                            continue
                                        }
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
                                                    } else if (latestAutoHide) {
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
                                bodyTextStyle = bodyTextStyle,
                                headlineTextStyle = headlineTextStyle,
                                bitmapLoader = bitmapLoader,
                                active = true,
                                onRevealed = { count ->
                                    revealedBlockCounts.keys.retainAll(setOfNotNull(settledArticle.id, outgoingArticle?.id))
                                    revealedBlockCounts[settledArticle.id] = count
                                }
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
                        revealedBlocks = revealedBlockCounts[outArt.id] ?: Int.MAX_VALUE,
                        initialScrollY = outgoingLastScrollY,
                        topContentPadding = contentTopPaddingDp,
                        bottomContentPadding = contentBottomPaddingDp,
                        preferences = preferences,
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
                            .clickable(enabled = barsTappable, onClick = onClose),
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
                            .clickable(enabled = barsTappable) { showMorePanel = !showMorePanel }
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
                            .clickable(enabled = barsTappable) {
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
                            .clickable(enabled = barsTappable, onClick = onToggleRead),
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
                            .clickable(enabled = barsTappable, onClick = onToggleStar),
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
                                enabled = barsTappable && hasNextArticle && outgoingArticle == null,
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
                            .clickable(enabled = barsTappable, onClick = onToggleFullText),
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
                            .clickable(enabled = barsTappable, onClick = onToggleBionicReading)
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

        // ====================================================================
        // Authentic iOS Reeder 5 `•••` Appearance & Typography Bottom Sheet
        // ====================================================================
        if (moreSheetProgress > 0.005f) {
            Box(modifier = Modifier.fillMaxSize()) {
                // Dimmed scrim over live article; tapping outside dismisses sheet
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.14f * moreSheetProgress))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) {
                            showMorePanel = false
                        }
                )

                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .graphicsLayer {
                            translationY = size.height * (1f - moreSheetProgress)
                        }
                        // Consume touches inside sheet so they don't trigger backdrop dismiss
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) {}
                ) {
                    ReederReaderAppearanceSheet(
                        preferences = preferences,
                        fontStatus = fontStatus,
                        onSelectAppearance = onSelectAppearance,
                        onSelectFont = onSelectFont,
                        onSelectImportedFont = onSelectImportedFont,
                        onImportFont = onImportFont,
                        onResetAppearance = onResetAppearance,
                        onUpdatePreference = onUpdatePreference
                    )
                }
            }
        }
    }
}

@Composable
private fun ReederReaderAppearanceSheet(
    preferences: ReaderPreferences,
    fontStatus: FontDownloadStatus,
    onSelectAppearance: (AppearanceMode) -> Unit,
    onSelectFont: (ReaderFontChoice) -> Unit,
    onSelectImportedFont: (ReaderFontScript, String?) -> Unit,
    onImportFont: () -> Unit,
    onResetAppearance: () -> Unit,
    onUpdatePreference: ((ReaderPreferences) -> ReaderPreferences) -> Unit
) {
    val palette = LocalReedFlowPalette.current
    val sheetBg = if (palette.isDark) Color(0xFF1C1C20) else Color(0xFFE5E4E1)
    val cardBg = if (palette.isDark) Color(0xFF28282D) else Color(0xFFF0EFEC)
    val badgeBg = if (palette.isDark) Color(0xFF56565E) else Color(0xFF6E6D6B)
    val segActiveBg = if (palette.isDark) Color(0xFFE6E6EA) else Color(0xFF5B5A58)
    val segActiveFg = if (palette.isDark) Color(0xFF18181B) else Color.White
    val segInactiveBg = if (palette.isDark) Color(0xFF38383F) else Color(0xFFD6D5D2)
    val segInactiveFg = if (palette.isDark) Color(0xFFC8C8D0) else Color(0xFF595856)

    var showThemeMenu by remember { mutableStateOf(false) }

    val themeLabel = when (preferences.appearanceMode) {
        AppearanceMode.SYSTEM -> "Automatic Light/Dark"
        AppearanceMode.LIGHT -> "Light"
        AppearanceMode.MATTE_DARK -> "Dark"
        AppearanceMode.PURE_OLED -> "Pure Black"
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 580.dp)
            .clip(RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp))
            .background(sheetBg)
            .verticalScroll(rememberScrollState())
            .navigationBarsPadding()
            .padding(horizontal = 14.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Card 1: Theme
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(11.dp))
                .background(cardBg)
                .clickable { showThemeMenu = true }
                .padding(horizontal = 15.dp, vertical = 12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Theme", fontSize = 16.sp, color = palette.primaryInk)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(themeLabel, fontSize = 15.5.sp, color = palette.mutedInk)
                    Spacer(modifier = Modifier.width(6.dp))
                    MonochromeChevronDownGlyph(tint = palette.mutedInk, size = 13.dp)
                }
            }
            DropdownMenu(
                expanded = showThemeMenu,
                onDismissRequest = { showThemeMenu = false },
                containerColor = cardBg
            ) {
                listOf(
                    AppearanceMode.SYSTEM to "Automatic Light/Dark",
                    AppearanceMode.LIGHT to "Light",
                    AppearanceMode.MATTE_DARK to "Dark",
                    AppearanceMode.PURE_OLED to "Pure Black (OLED)"
                ).forEach { (mode, label) ->
                    DropdownMenuItem(
                        text = {
                            Text(
                                text = if (preferences.appearanceMode == mode) "✓ $label" else label,
                                color = palette.primaryInk
                            )
                        },
                        onClick = {
                            showThemeMenu = false
                            onSelectAppearance(mode)
                        }
                    )
                }
            }
        }

        // Card 2: Auto hide/show bars
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(11.dp))
                .background(cardBg)
                .padding(horizontal = 15.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Auto hide/show bars", fontSize = 16.sp, color = palette.primaryInk)
            ReederCoralPillSwitch(
                checked = preferences.autoHideReaderBars,
                onCheckedChange = { on -> onUpdatePreference { it.copy(autoHideReaderBars = on) } }
            )
        }

        // Card 3: Colored links & Increase contrast
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(11.dp))
                .background(cardBg)
                .padding(horizontal = 15.dp, vertical = 4.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 7.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Colored links", fontSize = 16.sp, color = palette.primaryInk)
                ReederCoralPillSwitch(
                    checked = preferences.coloredLinks,
                    onCheckedChange = { on -> onUpdatePreference { it.copy(coloredLinks = on) } }
                )
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 7.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Increase contrast", fontSize = 16.sp, color = palette.primaryInk)
                ReederCoralPillSwitch(
                    checked = preferences.increaseContrast,
                    onCheckedChange = { on -> onUpdatePreference { it.copy(increaseContrast = on) } }
                )
            }
        }

        // Card 4: Font, Use default font size, Text size, Spacing
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(11.dp))
                .background(cardBg)
                .padding(horizontal = 15.dp, vertical = 6.dp)
        ) {
            ReaderFontPicker(
                script = ReaderFontScript.CHINESE,
                label = "Font",
                preferences = preferences,
                fontStatus = fontStatus,
                onSelectFont = onSelectFont,
                onSelectImportedFont = onSelectImportedFont,
                onImportFont = onImportFont,
                menuColor = cardBg
            )

            if (ReaderFontChoice.supportsLatinPairing) {
                // English letters and digits can use their own font; Chinese text keeps the font above.
                ReaderFontPicker(
                    script = ReaderFontScript.LATIN,
                    label = "English font",
                    preferences = preferences,
                    fontStatus = fontStatus,
                    onSelectFont = onSelectFont,
                    onSelectImportedFont = onSelectImportedFont,
                    onImportFont = onImportFont,
                    menuColor = cardBg
                )
            }

            ReaderBodyStyleControls(preferences, onUpdatePreference)

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 7.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Use default font size", fontSize = 16.sp, color = palette.primaryInk)
                ReederCoralPillSwitch(
                    checked = preferences.useDefaultFontSize,
                    onCheckedChange = { on -> onUpdatePreference { it.copy(useDefaultFontSize = on) } }
                )
            }

            // Text size slider (dimmed when Use default font size is ON; dragging auto-enables custom size)
            val displaySize = preferences.effectiveReaderFontSizeSp
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 5.dp)
                    .alpha(if (preferences.useDefaultFontSize) 0.48f else 1f),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Text size",
                    fontSize = 15.5.sp,
                    color = palette.primaryInk,
                    modifier = Modifier.width(96.dp)
                )
                ReederSlimSlider(
                    value = displaySize,
                    valueRange = 14f..28f,
                    onValueChange = { raw ->
                        val rounded = (kotlin.math.round(raw * 2f) / 2f).coerceIn(14f, 28f)
                        onUpdatePreference {
                            it.copy(useDefaultFontSize = false, readerFontSizeSp = rounded)
                        }
                    },
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(12.dp))
                ReederNumericValueBadge(
                    text = if (displaySize % 1f == 0f) {
                        displaySize.toInt().toString()
                    } else {
                        String.format(Locale.US, "%.1f", displaySize)
                    },
                    bg = badgeBg
                )
            }

            // Line Spacing slider
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Spacing",
                    fontSize = 15.5.sp,
                    color = palette.primaryInk,
                    modifier = Modifier.width(96.dp)
                )
                ReederSlimSlider(
                    value = preferences.readerLineSpacing,
                    valueRange = 1.2f..2.2f,
                    onValueChange = { raw ->
                        val rounded = (kotlin.math.round(raw * 10f) / 10f).coerceIn(1.2f, 2.2f)
                        onUpdatePreference { it.copy(readerLineSpacing = rounded) }
                    },
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(12.dp))
                ReederNumericValueBadge(
                    text = String.format(Locale.US, "%.1f", preferences.readerLineSpacing),
                    bg = badgeBg
                )
            }
        }

        // Card 5: Title font, Title size, and [ B ]  [ Abc | ABC ]  [ Left | Center ] controls
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(11.dp))
                .background(cardBg)
                .padding(horizontal = 15.dp, vertical = 6.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 7.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Use system font for title", fontSize = 16.sp, color = palette.primaryInk)
                ReederCoralPillSwitch(
                    checked = preferences.useSystemFontForTitle,
                    onCheckedChange = { on -> onUpdatePreference { it.copy(useSystemFontForTitle = on) } }
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Title size",
                    fontSize = 15.5.sp,
                    color = palette.primaryInk,
                    modifier = Modifier.width(96.dp)
                )
                ReederSlimSlider(
                    value = preferences.readerTitleScale,
                    valueRange = 1.1f..2.3f,
                    onValueChange = { raw ->
                        val rounded = (kotlin.math.round(raw * 10f) / 10f).coerceIn(1.1f, 2.3f)
                        onUpdatePreference { it.copy(readerTitleScale = rounded) }
                    },
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(12.dp))
                ReederNumericValueBadge(
                    text = String.format(Locale.US, "%.1f", preferences.readerTitleScale),
                    bg = badgeBg
                )
            }

            Spacer(modifier = Modifier.height(6.dp))

            // Centered segmented buttons: [ B ]   [ Abc | ABC ]   [ Left-Align | Center-Align ]
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // [ B ] Bold toggle pill
                Box(
                    modifier = Modifier
                        .size(width = 46.dp, height = 30.dp)
                        .clip(RoundedCornerShape(7.dp))
                        .background(if (preferences.readerTitleBold) segActiveBg else segInactiveBg)
                        .clickable {
                            onUpdatePreference { it.copy(readerTitleBold = !it.readerTitleBold) }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "B",
                        fontSize = 14.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (preferences.readerTitleBold) segActiveFg else segInactiveFg
                    )
                }

                // [ Abc | ABC ] Case segmented pill
                Row(
                    modifier = Modifier
                        .height(30.dp)
                        .clip(RoundedCornerShape(7.dp))
                        .background(segInactiveBg)
                ) {
                    Box(
                        modifier = Modifier
                            .width(48.dp)
                            .fillMaxHeight()
                            .background(if (!preferences.readerTitleUppercase) segActiveBg else Color.Transparent)
                            .clickable { onUpdatePreference { it.copy(readerTitleUppercase = false) } },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Abc",
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Medium,
                            color = if (!preferences.readerTitleUppercase) segActiveFg else segInactiveFg
                        )
                    }
                    Box(
                        modifier = Modifier
                            .width(48.dp)
                            .fillMaxHeight()
                            .background(if (preferences.readerTitleUppercase) segActiveBg else Color.Transparent)
                            .clickable { onUpdatePreference { it.copy(readerTitleUppercase = true) } },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "ABC",
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Medium,
                            color = if (preferences.readerTitleUppercase) segActiveFg else segInactiveFg
                        )
                    }
                }

                // [ Left-Align | Center-Align ] Alignment segmented pill
                Row(
                    modifier = Modifier
                        .height(30.dp)
                        .clip(RoundedCornerShape(7.dp))
                        .background(segInactiveBg)
                ) {
                    Box(
                        modifier = Modifier
                            .width(44.dp)
                            .fillMaxHeight()
                            .background(if (!preferences.readerTitleCentered) segActiveBg else Color.Transparent)
                            .clickable { onUpdatePreference { it.copy(readerTitleCentered = false) } },
                        contentAlignment = Alignment.Center
                    ) {
                        MonochromeTextAlignGlyph(
                            centered = false,
                            tint = if (!preferences.readerTitleCentered) segActiveFg else segInactiveFg,
                            size = 16.dp
                        )
                    }
                    Box(
                        modifier = Modifier
                            .width(44.dp)
                            .fillMaxHeight()
                            .background(if (preferences.readerTitleCentered) segActiveBg else Color.Transparent)
                            .clickable { onUpdatePreference { it.copy(readerTitleCentered = true) } },
                        contentAlignment = Alignment.Center
                    ) {
                        MonochromeTextAlignGlyph(
                            centered = true,
                            tint = if (preferences.readerTitleCentered) segActiveFg else segInactiveFg,
                            size = 16.dp
                        )
                    }
                }
            }
        }

        // Card 6: Reset to Defaults...
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(11.dp))
                .background(cardBg)
                .clickable(onClick = onResetAppearance)
                .padding(vertical = 12.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "Reset to Defaults...",
                fontSize = 16.sp,
                color = palette.primaryInk
            )
        }
    }
}

@Composable
private fun ReederNumericValueBadge(
    text: String,
    bg: Color
) {
    Box(
        modifier = Modifier
            .defaultMinSize(minWidth = 38.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(bg)
            .padding(horizontal = 7.dp, vertical = 3.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            fontSize = 12.5.sp,
            fontWeight = FontWeight.SemiBold,
            color = Color.White
        )
    }
}

@Composable
private fun StaticArticleSheetBody(
    article: ArticleItem,
    revealedBlocks: Int,
    initialScrollY: Int,
    topContentPadding: Dp,
    bottomContentPadding: Dp,
    preferences: ReaderPreferences,
    bodyTextStyle: TextStyle,
    headlineTextStyle: TextStyle,
    bitmapLoader: RemoteBitmapLoader
) {
    val frozenScroll = remember(article.id) { ScrollState(initialScrollY) }
    val frozenBlockLimit = remember(article.id) { revealedBlocks }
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
            bodyTextStyle = bodyTextStyle,
            headlineTextStyle = headlineTextStyle,
            bitmapLoader = bitmapLoader,
            active = false,
            frozenBlockLimit = frozenBlockLimit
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
    bodyTextStyle: TextStyle,
    headlineTextStyle: TextStyle,
    bitmapLoader: RemoteBitmapLoader,
    /** The live sheet keeps laying out more as you read; a frozen one never changes. */
    active: Boolean,
    /** For a frozen sheet: lay out only the blocks the live sheet had reached. */
    frozenBlockLimit: Int = Int.MAX_VALUE,
    onRevealed: (Int) -> Unit = {}
) {
    val palette = LocalReedFlowPalette.current
    val context = LocalContext.current

    val blocks = rememberArticleBlocks(article)
    val dateHeader = remember(article.publishedEpochMs) {
        val fmt = DateTimeFormatter.ofPattern("EEEE, MMMM d, yyyy 'AT' HH:mm", Locale.US)
        Instant.ofEpochMilli(article.publishedEpochMs)
            .atZone(ZoneId.systemDefault())
            .format(fmt)
            .uppercase(Locale.US)
    }

    val linkTint = if (preferences.coloredLinks) {
        if (palette.isDark) Color(0xFF6AAAF8) else Color(0xFF2B6CB0)
    } else {
        Color.Unspecified
    }
    val highlightTint = if (palette.isDark) Color(0x99806418) else Color(0x80FFE58A)
    val headerHorizontalAlign = if (preferences.readerTitleCentered) {
        Alignment.CenterHorizontally
    } else {
        Alignment.Start
    }
    val displayTitle = remember(article.title, preferences.readerTitleUppercase) {
        if (preferences.readerTitleUppercase) article.title.uppercase(Locale.getDefault()) else article.title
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
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = headerHorizontalAlign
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
                    text = displayTitle,
                    style = headlineTextStyle,
                    modifier = if (article.articleUrl.isNotBlank()) {
                        Modifier.clickable {
                            runCatching {
                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(article.articleUrl)))
                            }
                        }
                    } else {
                        Modifier
                    }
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
            }

            Spacer(modifier = Modifier.height(28.dp))

            if (blocks == null) {
                Text(
                    text = "Preparing this long article…",
                    style = MaterialTheme.typography.labelMedium,
                    color = palette.mutedInk
                )
            } else {
                val revealed = if (active) {
                    rememberRevealedBlockCount(blocks, scrollState).also { count -> SideEffect { onRevealed(count) } }
                } else {
                    minOf(frozenBlockLimit, blocks.size)
                }
                for (index in 0 until revealed) {
                    ArticleBlockView(
                        block = blocks[index],
                        preferences = preferences,
                        bodyTextStyle = bodyTextStyle,
                        headlineTextStyle = headlineTextStyle,
                        linkTint = linkTint,
                        highlightTint = highlightTint,
                        bitmapLoader = bitmapLoader
                    )
                }
            }
        }
    }
}

/**
 * The article's blocks, or null while a long article is still parsing in the background. A short
 * article parses right here (a few milliseconds); parsing a long one on the main thread froze the
 * reader for a second or more. While a longer version of the same article parses (the full text
 * replacing the summary), the previous blocks stay on screen.
 */
@Composable
private fun rememberArticleBlocks(article: ArticleItem): List<ArticleBlock>? {
    val html = article.activeHtml
    val baseUrl = article.articleUrl
    val ready = remember(html, baseUrl) {
        HtmlArticleParser.cachedBlocks(html, baseUrl)
            ?: if (html.length <= SYNC_PARSE_MAX_CHARS) parseBlocksSafely(html, baseUrl) else null
    }
    var lastParsed by remember(article.id) {
        mutableStateOf<List<ArticleBlock>?>(null, referentialEqualityPolicy())
    }
    if (ready == null) {
        LaunchedEffect(html, baseUrl) {
            lastParsed = withContext(Dispatchers.Default) { parseBlocksSafely(html, baseUrl) }
        }
    } else {
        SideEffect { lastParsed = ready }
    }
    return ready ?: lastParsed
}

/**
 * How many of [blocks] are composed so far. About ten screens appear at once; more is laid out, a
 * slice per frame, only as the reader gets within a few screens of the end of what is there, so a
 * very long article never holds up a frame and text nobody scrolls to is never laid out.
 */
@Composable
private fun rememberRevealedBlockCount(blocks: List<ArticleBlock>, scrollState: ScrollState): Int {
    var revealed by remember(blocks) { mutableIntStateOf(revealEnd(blocks, 0, FIRST_REVEAL_CHARS)) }
    val lookaheadPx = with(LocalDensity.current) { REVEAL_LOOKAHEAD.toPx() }
    LaunchedEffect(blocks, scrollState) {
        while (revealed < blocks.size) {
            snapshotFlow { scrollState.maxValue - scrollState.value < lookaheadPx }.first { it }
            withFrameNanos { }
            revealed = revealEnd(blocks, revealed, NEXT_REVEAL_CHARS)
        }
    }
    return revealed
}

/** An article whose HTML cannot be parsed shows a note instead of closing the app. */
private fun parseBlocksSafely(html: String, baseUrl: String): List<ArticleBlock> = try {
    HtmlArticleParser.parseBlocks(html, baseUrl)
} catch (e: Throwable) {
    listOf(
        ArticleBlock.Paragraph(
            "This article could not be shown here. Tap the title to open it in the browser."
        )
    )
}

/** Articles up to this length parse during composition; longer ones parse in the background. */
private const val SYNC_PARSE_MAX_CHARS = 50_000
/** Text laid out when an article opens (about ten screens), and per frame after that. */
internal const val FIRST_REVEAL_CHARS = 5_000
internal const val NEXT_REVEAL_CHARS = 2_500
/** More is laid out once the bottom of the screen is this close to the end of what is there. */
private val REVEAL_LOOKAHEAD = 2400.dp

/** Index just past the blocks from [start] that fit in [budgetChars]; always moves on by at least one. */
internal fun revealEnd(blocks: List<ArticleBlock>, start: Int, budgetChars: Int): Int {
    var end = start
    var used = 0
    while (end < blocks.size) {
        val cost = revealCost(blocks[end])
        if (end > start && used + cost > budgetChars) break
        used += cost
        end++
    }
    return end
}

/** Rough layout cost of a block in characters of text. */
private fun revealCost(block: ArticleBlock): Int = when (block) {
    is ArticleBlock.Heading -> block.text.length + 40
    is ArticleBlock.Paragraph -> block.text.length + 20
    is ArticleBlock.PullQuote -> block.text.length + 40
    is ArticleBlock.ListItem -> block.text.length + 20
    is ArticleBlock.CodeBlock -> block.code.length + 40
    is ArticleBlock.Table -> block.rows.sumOf { row -> row.sumOf { it.length } + 40 }
    is ArticleBlock.Image -> 600
    is ArticleBlock.EmbeddedMedia -> 200
    ArticleBlock.Divider -> 20
}

@Composable
private fun ArticleBlockView(
    block: ArticleBlock,
    preferences: ReaderPreferences,
    bodyTextStyle: TextStyle,
    headlineTextStyle: TextStyle,
    linkTint: Color,
    highlightTint: Color,
    bitmapLoader: RemoteBitmapLoader
) {
    val palette = LocalReedFlowPalette.current
    val context = LocalContext.current
    when (block) {
        is ArticleBlock.Heading -> {
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = block.text,
                style = bodyTextStyle.copy(
                    fontWeight = FontWeight.Bold,
                    fontSize = (preferences.effectiveReaderFontSizeSp + 3.5f).sp,
                    lineHeight = ((preferences.effectiveReaderFontSizeSp + 3.5f) * 1.38f).sp,
                    color = headlineTextStyle.color
                )
            )
            Spacer(modifier = Modifier.height(14.dp))
        }
        is ArticleBlock.Paragraph -> {
            Text(
                text = BionicReadingFormatter.format(
                    text = block.text,
                    enabled = preferences.bionicReadingEnabled,
                    links = block.links,
                    linkColor = linkTint,
                    bold = block.bold,
                    styles = block.styles,
                    codeBackground = palette.elevatedBg,
                    highlightBackground = highlightTint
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
                        links = block.links,
                        linkColor = linkTint,
                        bold = block.bold,
                        styles = block.styles,
                        codeBackground = palette.elevatedBg,
                        highlightBackground = highlightTint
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
                    .padding(start = (block.level * 20).dp, bottom = 12.dp)
            ) {
                Text(
                    text = "${block.bullet} ",
                    style = bodyTextStyle.copy(color = palette.mutedInk)
                )
                Text(
                    text = BionicReadingFormatter.format(
                        text = block.text,
                        enabled = preferences.bionicReadingEnabled,
                        links = block.links,
                        linkColor = linkTint,
                        bold = block.bold,
                        styles = block.styles,
                        codeBackground = palette.elevatedBg,
                        highlightBackground = highlightTint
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
        is ArticleBlock.Table -> {
            ReaderTableBlock(table = block, bodyTextStyle = bodyTextStyle)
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

/**
 * A data table: columns sized from their longest cell (CJK counts double), capped so long cells
 * wrap; wide tables scroll sideways. Header rows are semibold on a tinted band.
 */
@Composable
private fun ReaderTableBlock(table: ArticleBlock.Table, bodyTextStyle: TextStyle) {
    val palette = LocalReedFlowPalette.current
    val cellStyle = bodyTextStyle.copy(
        fontSize = bodyTextStyle.fontSize * 0.82f,
        lineHeight = bodyTextStyle.fontSize * 0.82f * 1.45f
    )
    val columns = table.rows.maxOf { it.size }
    val fontSize = cellStyle.fontSize.value
    val widths = remember(table, fontSize) {
        (0 until columns).map { column ->
            val units = table.rows.maxOf { row -> row.getOrNull(column)?.let(::tableTextUnits) ?: 0 }
            (units * fontSize * 0.56f + 20f).coerceIn(64f, 260f).dp
        }
    }
    val totalWidth = widths.fold(0.dp) { acc, width -> acc + width }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
    ) {
        table.rows.forEachIndexed { index, row ->
            val header = index < table.headerRows
            Row(
                modifier = Modifier
                    .width(totalWidth)
                    .background(if (header) palette.elevatedBg else Color.Transparent)
            ) {
                for (column in 0 until columns) {
                    Text(
                        text = row.getOrElse(column) { "" },
                        style = if (header) cellStyle.copy(fontWeight = FontWeight.SemiBold) else cellStyle,
                        modifier = Modifier
                            .width(widths[column])
                            .padding(horizontal = 8.dp, vertical = 7.dp)
                    )
                }
            }
            HorizontalDivider(modifier = Modifier.width(totalWidth), thickness = 0.5.dp, color = palette.hairline)
        }
    }
}

private fun tableTextUnits(text: String): Int = text.sumOf { if (it.code >= 0x2E80) 2 else 1 }
