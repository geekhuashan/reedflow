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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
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
 * iOS Reeder 5 Screen 3 (Article Reader) with 120Hz Physical Vertical Paper-Sheet Paging:
 * - Tapping `⌄` (or pulling up past the bottom of the article) glides a full-height paper sheet up
 *   from the bottom (`+100% -> 0%`) over a -30% parallax-receding outgoing sheet in GPU `graphicsLayer`.
 * - Pulling down at the top of the article (`scrollState.value == 0`) tracks your thumb 1:1 with
 *   elastic damping, reveals the Previous Article title & haptic threshold indicator, and seamlessly
 *   continues gliding downward into the Previous Article upon release.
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
    BackHandler(enabled = showMorePanel) {
        showMorePanel = false
    }

    val palette = LocalReedFlowPalette.current
    val context = LocalContext.current
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    val coroutineScope = rememberCoroutineScope()

    val hasNextArticle = nextArticle != null
    val hasPreviousArticle = previousArticle != null

    // Pre-warm adjacent articles' parsed blocks off the main thread so `⌄` & pull transitions
    // have 0.0ms HTML parsing latency on frame 1!
    LaunchedEffect(previousArticle?.id, nextArticle?.id) {
        withContext(Dispatchers.Default) {
            previousArticle?.let { HtmlArticleParser.parseBlocks(it.activeHtml, it.articleUrl) }
            nextArticle?.let { HtmlArticleParser.parseBlocks(it.activeHtml, it.articleUrl) }
        }
    }

    // ---- 120Hz GPU Vertical Sheet Transition State ----
    // direction: +1 = Next (incoming sheet rises from bottom +H -> 0 over receding outgoing 0 -> -0.30H)
    //            -1 = Previous (outgoing sheet drops from releaseOffset -> +H revealing incoming -0.28H -> 0)
    var settledArticle by remember { mutableStateOf(article) }
    var outgoingArticle by remember { mutableStateOf<ArticleItem?>(null) }
    var outgoingLastScrollY by remember { mutableIntStateOf(0) }
    var activeScrollRef by remember { mutableStateOf<ScrollState?>(null) }
    var pendingDirection by remember { mutableIntStateOf(1) }
    var pendingReleaseFraction by remember { mutableFloatStateOf(0f) }
    var activeDirection by remember { mutableIntStateOf(1) }

    val sheetProgress = remember { Animatable(1f) }
    val sheetSpring = remember {
        spring<Float>(dampingRatio = 1.0f, stiffness = 360f, visibilityThreshold = 0.0005f)
    }

    // Keep live field updates (star/unread/full-text) synced onto settledArticle when ID hasn't changed
    if (article.id == settledArticle.id) {
        settledArticle = article
    }

    LaunchedEffect(article.id) {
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

    Scaffold(
        containerColor = palette.readerBg,
        topBar = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(palette.readerBg)
                    .statusBarsPadding()
            ) {
                // Quiet 3-button Top Bar: `×`  |  `···`  |  `Share [↑]`
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .padding(horizontal = 12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.CenterStart)
                            .size(40.dp)
                            .clip(CircleShape)
                            .clickable(onClick = onClose),
                        contentAlignment = Alignment.Center
                    ) {
                        MonochromeCloseGlyph(
                            tint = palette.secondaryInk,
                            size = 19.dp
                        )
                    }

                    Box(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .clip(RoundedCornerShape(999.dp))
                            .background(if (showMorePanel) palette.elevatedBg else Color.Transparent)
                            .clickable { showMorePanel = !showMorePanel }
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        MonochromeMoreDotsGlyph(
                            tint = palette.secondaryInk,
                            size = 22.dp
                        )
                    }

                    Box(
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .size(40.dp)
                            .clip(CircleShape)
                            .clickable {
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
                            size = 20.dp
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
                            .background(palette.elevatedBg.copy(alpha = 0.65f))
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
                                    MonochromeExternalWebGlyph(tint = palette.secondaryInk, size = 16.dp)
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
        },
        bottomBar = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(palette.readerBg)
                    .navigationBarsPadding()
            ) {
                HorizontalDivider(thickness = 0.5.dp, color = palette.hairline)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .padding(horizontal = 18.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(CircleShape)
                            .clickable(onClick = onToggleRead),
                        contentAlignment = Alignment.Center
                    ) {
                        MonochromeRingGlyph(
                            filled = article.isUnread,
                            tint = palette.secondaryInk,
                            size = 19.dp
                        )
                    }

                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(CircleShape)
                            .clickable(onClick = onToggleStar),
                        contentAlignment = Alignment.Center
                    ) {
                        MonochromeStarGlyph(
                            filled = article.isStarred,
                            tint = palette.secondaryInk,
                            size = 21.dp
                        )
                    }

                    // 3. `⌄` Next Article full-sheet GPU glide
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(CircleShape)
                            .clickable(
                                enabled = hasNextArticle && outgoingArticle == null,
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
                            size = 20.dp
                        )
                    }

                    val fullTextActive = !article.fullContentHtml.isNullOrBlank()
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(if (fullTextActive) palette.elevatedBg else Color.Transparent)
                            .clickable(onClick = onToggleFullText),
                        contentAlignment = Alignment.Center
                    ) {
                        if (isExtractingFullText) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 1.7.dp,
                                color = palette.secondaryInk
                            )
                        } else {
                            MonochromeLinesGlyph(
                                tint = palette.secondaryInk,
                                size = 19.dp
                            )
                        }
                    }

                    val brOn = preferences.bionicReadingEnabled
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(if (brOn) palette.elevatedBg else Color.Transparent)
                            .clickable(onClick = onToggleBionicReading)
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
    ) { innerPadding ->
        val shadowHeightPx = with(density) { 18.dp.toPx() }
        val pullThresholdPx = with(density) { 72.dp.toPx() }
        val maxPullDampedPx = with(density) { 148.dp.toPx() }

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .clip(RoundedCornerShape(0.dp))
                .background(palette.readerBg)
        ) {
            val containerHeightPx = with(density) { maxHeight.toPx().coerceAtLeast(1f) }
            val outArt = outgoingArticle

            if (outArt != null && activeDirection == 1) {
                // Direction +1 (Next): Outgoing sheet sits underneath, parallax-receding upward (-30%)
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
                        preferences = preferences,
                        readerFontFamily = readerFontFamily,
                        bodyTextStyle = bodyTextStyle,
                        headlineTextStyle = headlineTextStyle,
                        bitmapLoader = bitmapLoader
                    )
                }
            }

            // Active / Incoming Settled Sheet (interactive pull-down for Previous & pull-up for Next!)
            key(settledArticle.id) {
                val scrollState = rememberScrollState()
                LaunchedEffect(scrollState) {
                    activeScrollRef = scrollState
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
                                val nextRaw = (rawPullPx + available.y / 0.52f).coerceAtLeast(0f)
                                val consumedY = available.y
                                rawPullPx = nextRaw
                                val damped = (rawPullPx * 0.52f).coerceAtMost(maxPullDampedPx)
                                if (damped < pullThresholdPx) crossedHapticThreshold = false
                                coroutineScope.launch { pullOffsetAnim.snapTo(damped) }
                                return Offset(0f, consumedY)
                            }
                            if (rawPullPx < 0f && available.y > 0f) {
                                val nextRaw = (rawPullPx + available.y / 0.52f).coerceAtMost(0f)
                                val consumedY = available.y
                                rawPullPx = nextRaw
                                val damped = (rawPullPx * 0.52f).coerceAtLeast(-maxPullDampedPx)
                                if (abs(damped) < pullThresholdPx) crossedHapticThreshold = false
                                coroutineScope.launch { pullOffsetAnim.snapTo(damped) }
                                return Offset(0f, consumedY)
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
                            // Top pull-down -> Previous Article
                            if (available.y > 0f && scrollState.value == 0 && latestPrev != null) {
                                rawPullPx += available.y
                                val damped = (rawPullPx * 0.52f).coerceAtMost(maxPullDampedPx)
                                if (damped >= pullThresholdPx && !crossedHapticThreshold) {
                                    crossedHapticThreshold = true
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                }
                                coroutineScope.launch { pullOffsetAnim.snapTo(damped) }
                                return Offset(0f, available.y)
                            }
                            // Bottom pull-up -> Next Article
                            if (available.y < 0f && !scrollState.canScrollForward && latestNext != null) {
                                rawPullPx += available.y
                                val damped = (rawPullPx * 0.52f).coerceAtLeast(-maxPullDampedPx)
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
                                pendingDirection = -1
                                pendingReleaseFraction = (currentDamped / containerHeightPx).coerceIn(0.04f, 0.45f)
                                pullOffsetAnim.snapTo(0f)
                                latestOnPrev()
                                return available
                            }
                            if (currentDamped <= -pullThresholdPx && latestNext != null) {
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
                                return available
                            }
                            return Velocity.Zero
                        }
                    }
                }

                // Safety net if touch is cancelled by an external gesture without fling dispatch
                LaunchedEffect(scrollState.isScrollInProgress) {
                    if (!scrollState.isScrollInProgress && abs(pullOffsetAnim.value) > 0.5f && rawPullPx == 0f) {
                        pullOffsetAnim.animateTo(0f, spring(dampingRatio = 1f, stiffness = 480f))
                    }
                }

                Box(modifier = Modifier.fillMaxSize()) {
                    // Top Pull-Down Indicator ("↑ 上一篇 · <Previous Title>") revealed behind pulled sheet
                    val curPull = pullOffsetAnim.value
                    if (curPull > 2f && previousArticle != null) {
                        val ready = curPull >= pullThresholdPx
                        val arrowRot by animateFloatAsState(
                            targetValue = if (ready) 0f else 180f,
                            animationSpec = spring(dampingRatio = 1f, stiffness = 500f),
                            label = "prev_pull_arrow"
                        )
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(with(density) { curPull.toDp() })
                                .padding(horizontal = 24.dp),
                            verticalArrangement = Arrangement.Center,
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(modifier = Modifier.rotate(arrowRot)) {
                                    MonochromeChevronDownGlyph(
                                        tint = if (ready) palette.primaryInk else palette.mutedInk,
                                        size = 15.dp
                                    )
                                }
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = if (ready) "松手回到上一篇" else "下拉回到上一篇",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (ready) palette.primaryInk else palette.mutedInk
                                )
                            }
                            Spacer(modifier = Modifier.height(3.dp))
                            Text(
                                text = previousArticle.title,
                                style = MaterialTheme.typography.labelMedium,
                                color = palette.secondaryInk,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    // Bottom Pull-Up Indicator ("↓ 下一篇 · <Next Title>") revealed below pulled sheet
                    if (curPull < -2f && nextArticle != null) {
                        val ready = abs(curPull) >= pullThresholdPx
                        val arrowRot by animateFloatAsState(
                            targetValue = if (ready) 180f else 0f,
                            animationSpec = spring(dampingRatio = 1f, stiffness = 500f),
                            label = "next_pull_arrow"
                        )
                        Column(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .fillMaxWidth()
                                .height(with(density) { abs(curPull).toDp() })
                                .padding(horizontal = 24.dp),
                            verticalArrangement = Arrangement.Center,
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(modifier = Modifier.rotate(arrowRot)) {
                                    MonochromeChevronDownGlyph(
                                        tint = if (ready) palette.primaryInk else palette.mutedInk,
                                        size = 15.dp
                                    )
                                }
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = if (ready) "松手阅读下一篇" else "上拉阅读下一篇",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (ready) palette.primaryInk else palette.mutedInk
                                )
                            }
                            Spacer(modifier = Modifier.height(3.dp))
                            Text(
                                text = nextArticle.title,
                                style = MaterialTheme.typography.labelMedium,
                                color = palette.secondaryInk,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    // Main Active Article Sheet (animated strictly via GPU graphicsLayer!)
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                val p = sheetProgress.value
                                val sheetTransY = if (outArt != null) {
                                    if (activeDirection == 1) {
                                        // Rising from bottom (+H -> 0)
                                        size.height * (1f - p)
                                    } else {
                                        // Parallax rising from underneath (-0.28H -> 0)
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
                            }
                            .background(palette.readerBg)
                            .nestedScroll(pullConnection)
                    ) {
                        ArticleContentColumn(
                            article = settledArticle,
                            scrollState = scrollState,
                            preferences = preferences,
                            readerFontFamily = readerFontFamily,
                            bodyTextStyle = bodyTextStyle,
                            headlineTextStyle = headlineTextStyle,
                            bitmapLoader = bitmapLoader
                        )
                    }
                }
            }

            if (outArt != null && activeDirection == -1) {
                // Direction -1 (Previous): Outgoing sheet sits ON TOP and finishes dropping down (+H)
                // seamlessly from the exact vertical offset where the user released their thumb!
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
}

@Composable
private fun StaticArticleSheetBody(
    article: ArticleItem,
    initialScrollY: Int,
    preferences: ReaderPreferences,
    readerFontFamily: FontFamily,
    bodyTextStyle: TextStyle,
    headlineTextStyle: TextStyle,
    bitmapLoader: RemoteBitmapLoader
) {
    val frozenScroll = remember(article.id) { ScrollState(initialScrollY) }
    ArticleContentColumn(
        article = article,
        scrollState = frozenScroll,
        preferences = preferences,
        readerFontFamily = readerFontFamily,
        bodyTextStyle = bodyTextStyle,
        headlineTextStyle = headlineTextStyle,
        bitmapLoader = bitmapLoader
    )
}

@Composable
private fun ArticleContentColumn(
    article: ArticleItem,
    scrollState: ScrollState,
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
                .padding(horizontal = 22.dp, vertical = 18.dp)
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

            Spacer(modifier = Modifier.height(36.dp))
        }
    }
}
