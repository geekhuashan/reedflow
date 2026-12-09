package app.huashan.reedflow.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.ui.semantics.Role
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.drawscope.DrawScope
import kotlinx.coroutines.flow.distinctUntilChanged
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.huashan.reedflow.model.FeedFilter
import app.huashan.reedflow.model.SwipeAction
import app.huashan.reedflow.ui.CachedLoadedImage
import app.huashan.reedflow.ui.RemoteBitmapLoader
import app.huashan.reedflow.ui.theme.LocalReedFlowPalette
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

@Composable
fun FeedFaviconBadge(
    title: String,
    iconUrl: String,
    loader: RemoteBitmapLoader,
    size: Dp = 26.dp,
    circular: Boolean = false
) {
    val palette = LocalReedFlowPalette.current
    val px = with(LocalDensity.current) { (size.roundToPx() * 2).coerceAtLeast(72) }
    var loaded by remember(iconUrl, px) {
        mutableStateOf(if (iconUrl.isNotBlank()) loader.peekImage(iconUrl, px) else null)
    }

    LaunchedEffect(iconUrl, px) {
        if (loaded == null && iconUrl.isNotBlank() && !loader.isKnownFailed(iconUrl)) {
            loaded = loader.loadImage(iconUrl, px, allowRgb565 = false)
        }
    }

    val shape = if (circular) CircleShape else RoundedCornerShape((size.value * 0.23f).dp)
    val entry = loaded
    if (entry != null) {
        Box(
            modifier = Modifier
                .size(size)
                .clip(shape)
                .background(if (palette.isDark) palette.elevatedBg else Color(0xFFFAF9F7))
                .border(0.5.dp, palette.hairline, shape),
            contentAlignment = Alignment.Center
        ) {
            Image(
                bitmap = entry.imageBitmap,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.matchParentSize()
            )
        }
    } else {
        val monogram = remember(title) {
            title.trim().firstOrNull { !it.isWhitespace() }?.uppercaseChar()?.toString() ?: "R"
        }
        Box(
            modifier = Modifier
                .size(size)
                .clip(shape)
                .background(palette.elevatedBg)
                .border(0.5.dp, palette.hairline, shape),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = monogram,
                fontSize = (size.value * 0.50f).sp,
                fontWeight = FontWeight.SemiBold,
                color = palette.secondaryInk,
                lineHeight = (size.value * 0.56f).sp
            )
        }
    }
}

@Composable
fun RemoteThumbnailBox(
    imageUrl: String,
    loader: RemoteBitmapLoader,
    size: Dp = 32.dp,
    cornerRadius: Dp = 7.dp
) {
    val palette = LocalReedFlowPalette.current
    val px = with(LocalDensity.current) { (size.roundToPx() * 2).coerceAtLeast(96) }
    var loaded by remember(imageUrl, px) {
        mutableStateOf(if (imageUrl.isNotBlank()) loader.peekImage(imageUrl, px) else null)
    }

    LaunchedEffect(imageUrl, px) {
        if (loaded == null && imageUrl.isNotBlank() && !loader.isKnownFailed(imageUrl)) {
            loaded = loader.loadImage(imageUrl, px, allowRgb565 = true)
        }
    }

    val entry = loaded ?: return
    Image(
        bitmap = entry.imageBitmap,
        contentDescription = null,
        contentScale = ContentScale.Crop,
        modifier = Modifier
            .size(size)
            .clip(RoundedCornerShape(cornerRadius))
            .background(palette.elevatedBg)
    )
}

@Composable
fun TimelineRightThumbnail(
    imageUrl: String,
    loader: RemoteBitmapLoader,
    size: Dp = 78.dp,
    cornerRadius: Dp = 9.dp,
    leadingGap: Dp = 12.dp,
    contentAlpha: Float = 1f
) {
    if (imageUrl.isBlank()) return
    val palette = LocalReedFlowPalette.current
    val px = with(LocalDensity.current) { (size.roundToPx() * 2).coerceIn(160, 260) }
    val cachedInitial = remember(imageUrl, px) { loader.peekImage(imageUrl, px) }
    var loaded by remember(imageUrl, px) { mutableStateOf(cachedInitial) }
    var loadFailed by remember(imageUrl, px) {
        mutableStateOf(cachedInitial == null && loader.isKnownFailed(imageUrl))
    }

    LaunchedEffect(imageUrl, px) {
        if (loaded == null && !loadFailed) {
            // 36ms settle micro-debounce so rapid scroll flings cancel offscreen rows before opening sockets
            delay(36)
            val fetched = loader.loadImage(imageUrl, px, allowRgb565 = true)
            if (fetched != null) {
                loaded = fetched
            } else {
                loadFailed = true
            }
        }
    }

    if (loadFailed) return

    val shape = RoundedCornerShape(cornerRadius)
    Spacer(modifier = Modifier.width(leadingGap))
    Box(
        modifier = Modifier
            .padding(top = 2.dp)
            .size(size)
            .clip(shape)
            .background(palette.elevatedBg)
            .border(0.5.dp, palette.hairline, shape)
    ) {
        val entry = loaded
        if (entry != null) {
            Image(
                bitmap = entry.imageBitmap,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                alpha = contentAlpha,
                modifier = Modifier.matchParentSize()
            )
        }
    }
}

@Composable
fun FullWidthRemoteImage(
    imageUrl: String,
    altText: String,
    loader: RemoteBitmapLoader
) {
    val palette = LocalReedFlowPalette.current
    val maxDim = 1280
    var loaded by remember(imageUrl) {
        mutableStateOf<CachedLoadedImage?>(loader.peekImage(imageUrl, maxDim))
    }

    LaunchedEffect(imageUrl) {
        if (loaded == null && imageUrl.isNotBlank() && !loader.isKnownFailed(imageUrl)) {
            loaded = loader.loadImage(imageUrl, maxDimPx = maxDim, allowRgb565 = false)
        }
    }

    val entry = loaded ?: return
    val ratio = (entry.width.toFloat() / entry.height.coerceAtLeast(1).toFloat()).coerceIn(0.5f, 3.0f)
    Column(modifier = Modifier.fillMaxWidth()) {
        Image(
            bitmap = entry.imageBitmap,
            contentDescription = altText.ifBlank { null },
            contentScale = ContentScale.FillWidth,
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(6.dp))
                .background(palette.elevatedBg)
        )
        if (altText.isNotBlank() && ratio > 0f) {
            Text(
                text = altText,
                style = MaterialTheme.typography.labelMedium,
                color = palette.mutedInk,
                modifier = Modifier.padding(top = 6.dp)
            )
        }
    }
}

/** Shortest time the pull-to-refresh ring keeps spinning, so a fast sync still reads as a refresh. */
private const val PULL_REFRESH_MIN_SPIN_MS = 600L

/** Arc start and lengths shared by the pull ring and the spinner, so a pull hands over without a jump. */
private const val SPINNER_HANDOFF_START_DEG = 45f
private const val SPINNER_LONG_SWEEP_DEG = 250f
private const val SPINNER_SHORT_SWEEP_DEG = 90f

/**
 * Thin monochrome ring spinner: a faint full track and an ink arc that turns once every 950 ms
 * while its length breathes between 250° and 90°.
 */
@Composable
fun MonochromeSyncSpinner(
    modifier: Modifier = Modifier,
    size: Dp = 18.dp,
    strokeWidth: Dp = 1.6.dp,
    color: Color = LocalReedFlowPalette.current.primaryInk,
    trackColor: Color = LocalReedFlowPalette.current.elevatedBg
) {
    val transition = rememberInfiniteTransition(label = "sync_spinner")
    val rotation = transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 950, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "sync_spinner_rotation"
    )
    val sweep = transition.animateFloat(
        initialValue = SPINNER_LONG_SWEEP_DEG,
        targetValue = SPINNER_SHORT_SWEEP_DEG,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1300, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "sync_spinner_sweep"
    )
    Canvas(modifier = modifier.size(size)) {
        drawSpinnerRing(
            track = trackColor,
            ink = color,
            startDeg = SPINNER_HANDOFF_START_DEG + rotation.value,
            sweepDeg = sweep.value,
            strokePx = strokeWidth.toPx()
        )
    }
}

private fun DrawScope.drawSpinnerRing(track: Color, ink: Color, startDeg: Float, sweepDeg: Float, strokePx: Float) {
    val inset = strokePx / 2f
    val topLeft = Offset(inset, inset)
    val arcSize = Size(size.width - strokePx, size.height - strokePx)
    drawArc(color = track, startAngle = 0f, sweepAngle = 360f, useCenter = false,
        topLeft = topLeft, size = arcSize, style = Stroke(width = strokePx))
    drawArc(color = ink, startAngle = startDeg, sweepAngle = sweepDeg, useCenter = false,
        topLeft = topLeft, size = arcSize, style = Stroke(width = strokePx, cap = StrokeCap.Round))
}

/**
 * Pull-to-refresh for the account, subscription and article lists. A small paper disc slides in;
 * its ring grows and darkens with the pull (a light tick at the threshold), then turns into
 * [MonochromeSyncSpinner] until the sync ends (at least [PULL_REFRESH_MIN_SPIN_MS]).
 * Only pulls show the disc; [onSpinningChange] lets a screen keep its own sync button still meanwhile.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MonochromePullToRefresh(
    isRefreshing: Boolean,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
    onSpinningChange: (Boolean) -> Unit = {},
    content: @Composable BoxScope.() -> Unit
) {
    val palette = LocalReedFlowPalette.current
    val haptics = LocalHapticFeedback.current
    val state = rememberPullToRefreshState()

    var pullActive by remember { mutableStateOf(false) }
    var pulledAtNanos by remember { mutableLongStateOf(0L) }
    var holdingSpin by remember { mutableStateOf(false) }
    LaunchedEffect(pulledAtNanos) {
        if (pulledAtNanos == 0L) return@LaunchedEffect
        holdingSpin = true
        delay(PULL_REFRESH_MIN_SPIN_MS)
        holdingSpin = false
    }
    LaunchedEffect(isRefreshing, holdingSpin) {
        if (!isRefreshing && !holdingSpin) pullActive = false
    }
    val spinning = pullActive && (isRefreshing || holdingSpin)
    val currentOnSpinningChange by rememberUpdatedState(onSpinningChange)
    LaunchedEffect(spinning) { currentOnSpinningChange(spinning) }

    // Keep the spinner (fading out) while the disc slides away after a refresh.
    var finishing by remember { mutableStateOf(false) }
    LaunchedEffect(spinning) { if (!spinning && pulledAtNanos != 0L) finishing = true }
    LaunchedEffect(state) {
        snapshotFlow { state.distanceFraction <= 0.01f }
            .distinctUntilChanged()
            .collect { hidden -> if (hidden) finishing = false }
    }
    val showSpinner = spinning || finishing

    val currentSpinning by rememberUpdatedState(spinning)
    val bump = remember { Animatable(1f) }
    LaunchedEffect(state) {
        snapshotFlow { state.distanceFraction >= 1f }
            .distinctUntilChanged()
            .collect { reached ->
                if (reached && !currentSpinning) {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    bump.animateTo(1.08f, tween(durationMillis = 70))
                    bump.animateTo(1f, tween(durationMillis = 70))
                }
            }
    }

    PullToRefreshBox(
        isRefreshing = spinning,
        onRefresh = {
            pullActive = true
            pulledAtNanos = System.nanoTime()
            onRefresh()
        },
        modifier = modifier,
        state = state,
        indicator = {
            PullToRefreshDefaults.IndicatorBox(
                state = state,
                isRefreshing = spinning,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .size(34.dp),
                shape = CircleShape,
                containerColor = palette.directoryBg,
                elevation = 1.5.dp
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .border(0.5.dp, palette.hairline, CircleShape)
                        .graphicsLayer {
                            val visible = if (spinning) {
                                1f
                            } else {
                                ((state.distanceFraction - 0.15f) / 0.35f).coerceIn(0f, 1f)
                            }
                            alpha = visible
                            val scale = (0.85f + 0.15f * visible) * bump.value
                            scaleX = scale
                            scaleY = scale
                        },
                    contentAlignment = Alignment.Center
                ) {
                    if (showSpinner) {
                        MonochromeSyncSpinner(size = 18.dp, strokeWidth = 1.6.dp)
                    } else {
                        Canvas(modifier = Modifier.size(18.dp)) {
                            val p = state.distanceFraction.coerceIn(0f, 1f)
                            val eased = 1f - (1f - p) * (1f - p) * (1f - p)
                            drawSpinnerRing(
                                track = palette.elevatedBg,
                                ink = lerp(palette.mutedInk, palette.primaryInk, p),
                                startDeg = -90f + (SPINNER_HANDOFF_START_DEG + 90f) * p,
                                sweepDeg = 20f + SPINNER_LONG_SWEEP_DEG * eased,
                                strokePx = 1.6.dp.toPx()
                            )
                        }
                    }
                }
            }
        },
        content = content
    )
}

/**
 * Top-center sync button: a bare `arrow.clockwise` glyph (44 dp touch target, no disc) that
 * cross-fades into [MonochromeSyncSpinner] while a sync runs (at least [PULL_REFRESH_MIN_SPIN_MS] per tap).
 */
@Composable
fun MonochromeCenterSyncPill(
    isSyncing: Boolean,
    onClick: () -> Unit
) {
    val palette = LocalReedFlowPalette.current
    // A tap always shows at least PULL_REFRESH_MIN_SPIN_MS of spinning, even when the sync is instant.
    var tappedAtNanos by remember { mutableLongStateOf(0L) }
    var holdingSpin by remember { mutableStateOf(false) }
    LaunchedEffect(tappedAtNanos) {
        if (tappedAtNanos == 0L) return@LaunchedEffect
        holdingSpin = true
        delay(PULL_REFRESH_MIN_SPIN_MS)
        holdingSpin = false
    }
    Box(
        modifier = Modifier
            .size(44.dp)
            .clip(CircleShape)
            // No grey press ripple: the spinner that appears right away is the feedback.
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Button,
                onClickLabel = "Sync"
            ) {
                tappedAtNanos = System.nanoTime()
                onClick()
            },
        contentAlignment = Alignment.Center
    ) {
        Crossfade(targetState = isSyncing || holdingSpin, animationSpec = tween(durationMillis = 140), label = "sync_button") { syncing ->
            Box(modifier = Modifier.size(24.dp), contentAlignment = Alignment.Center) {
                if (syncing) {
                    MonochromeSyncSpinner(size = 18.dp, strokeWidth = 1.6.dp)
                } else {
                    MonochromeRefreshGlyph(tint = palette.secondaryInk, size = 22.dp)
                }
            }
        }
    }
}

/**
 * Authentic iOS Reeder 5 borderless bottom filter strip with enlarged, crisp SF-Symbols proportions.
 */
@Composable
fun MonochromeBottomFilterStrip(
    activeFilter: FeedFilter,
    backgroundColor: Color,
    onSelectFilter: (FeedFilter) -> Unit,
    onMarkAllRead: (() -> Unit)? = null,
    onToggleSearch: (() -> Unit)? = null,
    isSearchActive: Boolean = false,
    markAllEnabled: Boolean = true
) {
    val palette = LocalReedFlowPalette.current
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(backgroundColor)
            .navigationBarsPadding()
            .height(58.dp)
            .padding(horizontal = 16.dp)
    ) {
        // Optional Far-Left Mark All Read button (Timeline screen)
        if (onMarkAllRead != null) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .size(44.dp)
                    .clip(CircleShape)
                    .clickable(enabled = markAllEnabled, onClick = onMarkAllRead),
                contentAlignment = Alignment.Center
            ) {
                MonochromeFilledCheckCircleGlyph(
                    circleTint = if (markAllEnabled) palette.secondaryInk else palette.mutedInk.copy(alpha = 0.45f),
                    checkTint = backgroundColor,
                    size = 26.dp
                )
            }
        }

        // Centered 3-item Filter Cluster (`★   [ ● UNREAD ]   ≡`)
        val pillSpring = remember {
            spring<Color>(stiffness = Spring.StiffnessMediumLow)
        }
        Row(
            modifier = Modifier
                .align(Alignment.Center)
                .animateContentSize(
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioNoBouncy,
                        stiffness = 440f
                    )
                ),
            horizontalArrangement = Arrangement.spacedBy(18.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // 1. Starred
            val starSelected = activeFilter == FeedFilter.STARRED
            val starBg by animateColorAsState(
                targetValue = if (starSelected) palette.elevatedBg else Color.Transparent,
                animationSpec = pillSpring,
                label = "star_pill_bg"
            )
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(starBg)
                    .clickable { onSelectFilter(FeedFilter.STARRED) }
                    .padding(
                        horizontal = if (starSelected) 18.dp else 11.dp,
                        vertical = 8.dp
                    ),
                contentAlignment = Alignment.Center
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    MonochromeStarGlyph(
                        filled = true,
                        tint = palette.secondaryInk,
                        size = 19.dp
                    )
                    AnimatedVisibility(
                        visible = starSelected,
                        enter = fadeIn(tween(180)) + expandHorizontally(
                            animationSpec = spring(dampingRatio = 1f, stiffness = 460f)
                        ),
                        exit = fadeOut(tween(120)) + shrinkHorizontally(
                            animationSpec = spring(dampingRatio = 1f, stiffness = 480f)
                        )
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Spacer(modifier = Modifier.width(7.dp))
                            Text(
                                text = "STARRED",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 12.5.sp),
                                color = palette.secondaryInk
                            )
                        }
                    }
                }
            }

            // 2. Unread (`[ ● UNREAD ]`)
            val unreadSelected = activeFilter == FeedFilter.UNREAD
            val unreadBg by animateColorAsState(
                targetValue = if (unreadSelected) palette.elevatedBg else Color.Transparent,
                animationSpec = pillSpring,
                label = "unread_pill_bg"
            )
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(unreadBg)
                    .clickable { onSelectFilter(FeedFilter.UNREAD) }
                    .padding(
                        horizontal = if (unreadSelected) 18.dp else 11.dp,
                        vertical = 8.dp
                    ),
                contentAlignment = Alignment.Center
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .clip(CircleShape)
                            .background(palette.secondaryInk)
                    )
                    AnimatedVisibility(
                        visible = unreadSelected,
                        enter = fadeIn(tween(180)) + expandHorizontally(
                            animationSpec = spring(dampingRatio = 1f, stiffness = 460f)
                        ),
                        exit = fadeOut(tween(120)) + shrinkHorizontally(
                            animationSpec = spring(dampingRatio = 1f, stiffness = 480f)
                        )
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "UNREAD",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 12.5.sp),
                                color = palette.secondaryInk
                            )
                        }
                    }
                }
            }

            // 3. All Items (`≡`)
            val allSelected = activeFilter == FeedFilter.ALL
            val allBg by animateColorAsState(
                targetValue = if (allSelected) palette.elevatedBg else Color.Transparent,
                animationSpec = pillSpring,
                label = "all_pill_bg"
            )
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(allBg)
                    .clickable { onSelectFilter(FeedFilter.ALL) }
                    .padding(
                        horizontal = if (allSelected) 18.dp else 11.dp,
                        vertical = 8.dp
                    ),
                contentAlignment = Alignment.Center
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    MonochromeFilterBarsGlyph(
                        tint = palette.secondaryInk,
                        size = 19.dp
                    )
                    AnimatedVisibility(
                        visible = allSelected,
                        enter = fadeIn(tween(180)) + expandHorizontally(
                            animationSpec = spring(dampingRatio = 1f, stiffness = 460f)
                        ),
                        exit = fadeOut(tween(120)) + shrinkHorizontally(
                            animationSpec = spring(dampingRatio = 1f, stiffness = 480f)
                        )
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Spacer(modifier = Modifier.width(7.dp))
                            Text(
                                text = "ALL",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 12.5.sp),
                                color = palette.secondaryInk
                            )
                        }
                    }
                }
            }
        }

        // Optional Far-Right Search button (Timeline screen)
        if (onToggleSearch != null) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(if (isSearchActive) palette.elevatedBg else Color.Transparent)
                    .clickable(onClick = onToggleSearch),
                contentAlignment = Alignment.Center
            ) {
                MonochromeSearchGlyph(
                    tint = palette.secondaryInk,
                    size = 24.dp
                )
            }
        }
    }
}

/**
 * Tactile 120Hz horizontal swipe container with spring snap-back and monochrome action rail reveal.
 */
@Composable
fun SwipeableTimelineRow(
    rightSwipeAction: SwipeAction,
    leftSwipeAction: SwipeAction,
    isUnread: Boolean,
    isStarred: Boolean,
    rowBackground: Color,
    onTriggerAction: (SwipeAction) -> Unit,
    content: @Composable () -> Unit
) {
    val palette = LocalReedFlowPalette.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val offsetX = remember { Animatable(0f) }
    val thresholdPx = with(LocalDensity.current) { 74.dp.toPx() }
    val maxDragPx = with(LocalDensity.current) { 128.dp.toPx() }
    var crossedThreshold by remember { mutableStateOf(false) }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(palette.elevatedBg)
    ) {
        val currentOffset = offsetX.value
        if (abs(currentOffset) > 4f) {
            val isRightSwipe = currentOffset > 0f
            val activeAction = if (isRightSwipe) rightSwipeAction else leftSwipeAction
            Row(
                modifier = Modifier
                    .matchParentSize()
                    .padding(horizontal = 24.dp),
                horizontalArrangement = if (isRightSwipe) Arrangement.Start else Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    when (activeAction) {
                        SwipeAction.TOGGLE_READ -> {
                            MonochromeRingGlyph(
                                filled = !isUnread,
                                tint = palette.secondaryInk,
                                size = 23.dp
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = if (isUnread) "Read" else "Unread",
                                style = MaterialTheme.typography.labelSmall,
                                color = palette.secondaryInk
                            )
                        }
                        SwipeAction.TOGGLE_STAR -> {
                            MonochromeStarGlyph(
                                filled = !isStarred,
                                tint = palette.secondaryInk,
                                size = 24.dp
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = if (isStarred) "Unstar" else "Star",
                                style = MaterialTheme.typography.labelSmall,
                                color = palette.secondaryInk
                            )
                        }
                        SwipeAction.NONE -> Unit
                    }
                }
            }
        }

        Box(
            modifier = Modifier
                .offset { IntOffset(offsetX.value.roundToInt(), 0) }
                .fillMaxWidth()
                .background(rowBackground)
                .draggable(
                    orientation = Orientation.Horizontal,
                    state = rememberDraggableState { delta ->
                        val candidate = (offsetX.value + delta * 0.85f).coerceIn(
                            minimumValue = if (leftSwipeAction == SwipeAction.NONE) 0f else -maxDragPx,
                            maximumValue = if (rightSwipeAction == SwipeAction.NONE) 0f else maxDragPx
                        )
                        val nowCrossed = abs(candidate) >= thresholdPx
                        if (nowCrossed && !crossedThreshold) {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        }
                        crossedThreshold = nowCrossed
                        scope.launch { offsetX.snapTo(candidate) }
                    },
                    onDragStopped = {
                        val finalOffset = offsetX.value
                        crossedThreshold = false
                        if (finalOffset >= thresholdPx && rightSwipeAction != SwipeAction.NONE) {
                            onTriggerAction(rightSwipeAction)
                        } else if (finalOffset <= -thresholdPx && leftSwipeAction != SwipeAction.NONE) {
                            onTriggerAction(leftSwipeAction)
                        }
                        scope.launch {
                            offsetX.animateTo(
                                targetValue = 0f,
                                animationSpec = spring(
                                    dampingRatio = Spring.DampingRatioNoBouncy,
                                    stiffness = Spring.StiffnessMediumLow
                                )
                            )
                        }
                    }
                )
        ) {
            content()
        }
    }
}

/* ============================================================================
 * SF-Symbols / Lucide-Grade Precision Vector Icon Suite (Larger Scale, 2.0dp+ Strokes)
 * ============================================================================ */

@Composable
fun MonochromeRingGlyph(filled: Boolean, tint: Color, size: Dp = 23.dp) {
    Canvas(modifier = Modifier.size(size)) {
        val stroke = 2.05.dp.toPx()
        val outerRadius = (this.size.minDimension - stroke) * 0.42f
        if (filled) {
            drawCircle(color = tint, radius = outerRadius)
        } else {
            drawCircle(
                color = tint,
                radius = outerRadius,
                style = Stroke(width = stroke)
            )
        }
    }
}

/**
 * SF-Symbols proportioned 5-point Star with smooth `cornerPathEffect` rounded tips & fuller waist.
 */
@Composable
fun MonochromeStarGlyph(filled: Boolean, tint: Color, size: Dp = 25.dp) {
    Canvas(modifier = Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val cx = w / 2f
        val cy = h * 0.52f
        val outer = w * 0.46f
        val inner = outer * 0.455f
        val path = Path()
        for (i in 0 until 10) {
            val r = if (i % 2 == 0) outer else inner
            val angle = Math.toRadians((i * 36.0) - 90.0)
            val x = cx + (r * cos(angle)).toFloat()
            val y = cy + (r * sin(angle)).toFloat()
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        path.close()
        val tipRounding = PathEffect.cornerPathEffect((w * 0.055f).coerceAtLeast(1.2.dp.toPx()))
        if (filled) {
            drawPath(path = path, color = tint, style = Fill)
            // Soften tips slightly with thin matching rounded stroke
            drawPath(
                path = path,
                color = tint,
                style = Stroke(
                    width = (w * 0.04f).coerceAtLeast(0.8.dp.toPx()),
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round,
                    pathEffect = tipRounding
                )
            )
        } else {
            drawPath(
                path = path,
                color = tint,
                style = Stroke(
                    width = 1.95.dp.toPx(),
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round,
                    pathEffect = tipRounding
                )
            )
        }
    }
}

/**
 * 3 staggered ragged-right bars matching Reeder's bottom filter strip right-side `ALL` icon.
 */
@Composable
fun MonochromeFilterBarsGlyph(tint: Color, size: Dp = 19.dp) {
    Canvas(modifier = Modifier.size(size)) {
        val sw = 2.05.dp.toPx()
        val left = this.size.width * 0.10f
        val rows = listOf(
            0.22f to this.size.width * 0.80f,
            0.50f to this.size.width * 0.92f,
            0.78f to this.size.width * 0.54f
        )
        for ((fy, rx) in rows) {
            val y = this.size.height * fy
            drawLine(tint, Offset(left, y), Offset(rx, y), strokeWidth = sw, cap = StrokeCap.Round)
        }
    }
}

/**
 * 4 airy ragged-right editorial lines matching Reeder's `doc.plaintext` Reader View icon.
 */
@Composable
fun MonochromeLinesGlyph(tint: Color, size: Dp = 23.dp) {
    Canvas(modifier = Modifier.size(size)) {
        val sw = 2.0.dp.toPx()
        val left = this.size.width * 0.10f
        val fullRight = this.size.width * 0.90f
        val shortRight = this.size.width * 0.58f
        val rows = listOf(
            0.19f to fullRight,
            0.40f to fullRight,
            0.61f to fullRight,
            0.82f to shortRight
        )
        for ((fy, rx) in rows) {
            val y = this.size.height * fy
            drawLine(tint, Offset(left, y), Offset(rx, y), strokeWidth = sw, cap = StrokeCap.Round)
        }
    }
}

/**
 * Two-tone `BR` glyph from iOS Reeder Reader bottom-right: bold `B` + light/regular `R` at crisp 17.5sp.
 */
@Composable
fun MonochromeTwoToneBrGlyph(
    active: Boolean,
    boldTint: Color,
    lightTint: Color
) {
    Text(
        text = buildAnnotatedString {
            withStyle(SpanStyle(fontWeight = FontWeight.Black, color = boldTint)) {
                append("B")
            }
            withStyle(
                SpanStyle(
                    fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                    color = if (active) boldTint else lightTint
                )
            ) {
                append("R")
            }
        },
        fontFamily = FontFamily.SansSerif,
        fontSize = 17.5.sp,
        letterSpacing = (-0.2).sp
    )
}

/**
 * Crisp 3 circular dots (`•••`) with generous radius so they never look like faint pinpricks.
 */
@Composable
fun MonochromeMoreDotsGlyph(tint: Color, size: Dp = 25.dp) {
    Canvas(modifier = Modifier.size(size)) {
        val r = this.size.minDimension * 0.095f
        val cy = this.size.height / 2f
        for (fx in listOf(0.20f, 0.50f, 0.80f)) {
            drawCircle(color = tint, radius = r, center = Offset(this.size.width * fx, cy))
        }
    }
}

@Composable
fun MonochromeFilledCheckCircleGlyph(
    circleTint: Color,
    checkTint: Color,
    size: Dp = 26.dp
) {
    Canvas(modifier = Modifier.size(size)) {
        drawCircle(color = circleTint, radius = this.size.minDimension * 0.46f)
        val w = this.size.width
        val h = this.size.height
        val p = Path().apply {
            moveTo(w * 0.29f, h * 0.52f)
            lineTo(w * 0.44f, h * 0.67f)
            lineTo(w * 0.72f, h * 0.36f)
        }
        drawPath(
            p,
            color = checkTint,
            style = Stroke(width = 2.15.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
    }
}

/**
 * `arrow.clockwise` refresh glyph: a thin 285° arc ending in a small solid arrowhead that points
 * along the clockwise tangent, tilted 8° outward.
 */
@Composable
fun MonochromeRefreshGlyph(tint: Color, size: Dp = 22.dp) {
    Canvas(modifier = Modifier.size(size)) {
        val d = this.size.minDimension
        val sw = 1.6.dp.toPx()
        val r = d * 0.33f
        val cx = this.size.width / 2f
        val cy = this.size.height / 2f
        val startDeg = 35f
        val sweepDeg = 285f
        drawArc(
            color = tint,
            startAngle = startDeg,
            sweepAngle = sweepDeg,
            useCenter = false,
            topLeft = Offset(cx - r, cy - r),
            size = Size(r * 2f, r * 2f),
            style = Stroke(width = sw, cap = StrokeCap.Round)
        )
        val endRad = Math.toRadians((startDeg + sweepDeg).toDouble())
        val baseX = cx + (r * cos(endRad)).toFloat()
        val baseY = cy + (r * sin(endRad)).toFloat()
        val dir = endRad + Math.toRadians(90.0 - 8.0)
        val ux = cos(dir).toFloat()
        val uy = sin(dir).toFloat()
        val length = d * 0.21f
        val halfBase = d * 0.105f
        val head = Path().apply {
            moveTo(baseX + ux * length, baseY + uy * length)
            lineTo(baseX - uy * halfBase, baseY + ux * halfBase)
            lineTo(baseX + uy * halfBase, baseY - ux * halfBase)
            close()
        }
        drawPath(path = head, color = tint, style = Fill)
        drawPath(path = head, color = tint, style = Stroke(width = sw * 0.5f, join = StrokeJoin.Round))
    }
}

@Composable
fun MonochromePlusGlyph(tint: Color, size: Dp = 25.dp) {
    Canvas(modifier = Modifier.size(size)) {
        val sw = 2.05.dp.toPx()
        val w = this.size.width
        val h = this.size.height
        val inset = w * 0.16f
        drawLine(tint, Offset(w / 2f, inset), Offset(w / 2f, h - inset), strokeWidth = sw, cap = StrokeCap.Round)
        drawLine(tint, Offset(inset, h / 2f), Offset(w - inset, h / 2f), strokeWidth = sw, cap = StrokeCap.Round)
    }
}

@Composable
fun MonochromeCloseGlyph(tint: Color, size: Dp = 23.dp) {
    Canvas(modifier = Modifier.size(size)) {
        val sw = 2.05.dp.toPx()
        val w = this.size.width
        val h = this.size.height
        val inset = w * 0.20f
        drawLine(tint, Offset(inset, inset), Offset(w - inset, h - inset), strokeWidth = sw, cap = StrokeCap.Round)
        drawLine(tint, Offset(w - inset, inset), Offset(inset, h - inset), strokeWidth = sw, cap = StrokeCap.Round)
    }
}

@Composable
fun MonochromeChevronDownGlyph(tint: Color, size: Dp = 22.dp) {
    Canvas(modifier = Modifier.size(size)) {
        val sw = 2.1.dp.toPx()
        val w = this.size.width
        val h = this.size.height
        val p = Path().apply {
            moveTo(w * 0.15f, h * 0.33f)
            lineTo(w * 0.50f, h * 0.68f)
            lineTo(w * 0.85f, h * 0.33f)
        }
        drawPath(p, tint, style = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

/**
 * Large minimalist wide V chevron (`40dp × 20dp`, 2.5dp rounded stroke) matching Photo 3's
 * bottom pull-up-for-next-article & top pull-down-for-previous-article indicator.
 */
@Composable
fun MonochromeWidePullChevron(
    pointDown: Boolean,
    tint: Color,
    width: Dp = 40.dp,
    height: Dp = 20.dp
) {
    Canvas(modifier = Modifier.size(width = width, height = height)) {
        val sw = 2.55.dp.toPx()
        val w = this.size.width
        val h = this.size.height
        val p = Path().apply {
            if (pointDown) {
                moveTo(w * 0.08f, h * 0.16f)
                lineTo(w * 0.50f, h * 0.84f)
                lineTo(w * 0.92f, h * 0.16f)
            } else {
                moveTo(w * 0.08f, h * 0.84f)
                lineTo(w * 0.50f, h * 0.16f)
                lineTo(w * 0.92f, h * 0.84f)
            }
        }
        drawPath(
            path = p,
            color = tint,
            style = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
    }
}

@Composable
fun MonochromeChevronRightGlyph(tint: Color, size: Dp = 19.dp) {
    Canvas(modifier = Modifier.size(size)) {
        val sw = 2.05.dp.toPx()
        val w = this.size.width
        val h = this.size.height
        val p = Path().apply {
            moveTo(w * 0.33f, h * 0.16f)
            lineTo(w * 0.68f, h * 0.50f)
            lineTo(w * 0.33f, h * 0.84f)
        }
        drawPath(p, tint, style = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

@Composable
fun MonochromeChevronLeftGlyph(tint: Color, size: Dp = 26.dp) {
    Canvas(modifier = Modifier.size(size)) {
        val sw = 2.15.dp.toPx()
        val w = this.size.width
        val h = this.size.height
        val p = Path().apply {
            moveTo(w * 0.65f, h * 0.17f)
            lineTo(w * 0.31f, h * 0.50f)
            lineTo(w * 0.65f, h * 0.83f)
        }
        drawPath(p, tint, style = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

@Composable
fun MonochromeSearchGlyph(tint: Color, size: Dp = 24.dp) {
    Canvas(modifier = Modifier.size(size)) {
        val sw = 2.05.dp.toPx()
        val r = this.size.minDimension * 0.30f
        val c = Offset(this.size.width * 0.43f, this.size.height * 0.43f)
        drawCircle(tint, radius = r, center = c, style = Stroke(width = sw))
        drawLine(
            tint,
            Offset(c.x + r * 0.72f, c.y + r * 0.72f),
            Offset(this.size.width * 0.87f, this.size.height * 0.87f),
            strokeWidth = sw,
            cap = StrokeCap.Round
        )
    }
}

@Composable
fun MonochromeExternalWebGlyph(tint: Color, size: Dp = 20.dp) {
    Canvas(modifier = Modifier.size(size)) {
        val sw = 1.85.dp.toPx()
        val w = this.size.width
        val h = this.size.height
        val cornerFx = PathEffect.cornerPathEffect(2.5.dp.toPx())
        val box = Path().apply {
            moveTo(w * 0.48f, h * 0.20f)
            lineTo(w * 0.18f, h * 0.20f)
            lineTo(w * 0.18f, h * 0.82f)
            lineTo(w * 0.80f, h * 0.82f)
            lineTo(w * 0.80f, h * 0.52f)
        }
        drawPath(box, tint, style = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round, pathEffect = cornerFx))
        drawLine(tint, Offset(w * 0.45f, h * 0.55f), Offset(w * 0.84f, h * 0.16f), strokeWidth = sw, cap = StrokeCap.Round)
        val head = Path().apply {
            moveTo(w * 0.58f, h * 0.16f)
            lineTo(w * 0.84f, h * 0.16f)
            lineTo(w * 0.84f, h * 0.42f)
        }
        drawPath(head, tint, style = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

/**
 * Apple SF-Symbols `square.and.arrow.up` Share icon with smooth rounded tray corners & confident arrow.
 */
@Composable
fun MonochromeShareGlyph(tint: Color, size: Dp = 24.dp) {
    Canvas(modifier = Modifier.size(size)) {
        val sw = 1.95.dp.toPx()
        val w = this.size.width
        val h = this.size.height
        val cornerFx = PathEffect.cornerPathEffect(3.dp.toPx())
        val tray = Path().apply {
            moveTo(w * 0.34f, h * 0.38f)
            lineTo(w * 0.18f, h * 0.38f)
            lineTo(w * 0.18f, h * 0.88f)
            lineTo(w * 0.82f, h * 0.88f)
            lineTo(w * 0.82f, h * 0.38f)
            lineTo(w * 0.66f, h * 0.38f)
        }
        drawPath(
            path = tray,
            color = tint,
            style = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round, pathEffect = cornerFx)
        )
        drawLine(
            color = tint,
            start = Offset(w * 0.50f, h * 0.64f),
            end = Offset(w * 0.50f, h * 0.10f),
            strokeWidth = sw,
            cap = StrokeCap.Round
        )
        val head = Path().apply {
            moveTo(w * 0.33f, h * 0.27f)
            lineTo(w * 0.50f, h * 0.10f)
            lineTo(w * 0.67f, h * 0.27f)
        }
        drawPath(
            path = head,
            color = tint,
            style = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
    }
}

/* ============================================================================
 * iOS Reeder 5 Settings Modal Icon Badges (30.dp crisp monochrome badges)
 * ============================================================================ */

@Composable
fun ReederSettingsBadgeStar(tint: Color, cutout: Color, size: Dp = 29.dp) {
    Box(
        modifier = Modifier
            .size(size)
            .clip(RoundedCornerShape(7.dp))
            .background(tint),
        contentAlignment = Alignment.Center
    ) {
        MonochromeStarGlyph(filled = true, tint = cutout, size = 18.dp)
    }
}

@Composable
fun ReederSettingsBadgeToggle(tint: Color, size: Dp = 29.dp) {
    Canvas(modifier = Modifier.size(size)) {
        val sw = 1.85.dp.toPx()
        val w = this.size.width
        val h = this.size.height
        val pillH = h * 0.58f
        val top = (h - pillH) / 2f
        drawRoundRect(
            color = tint,
            topLeft = Offset(sw, top),
            size = Size(w - sw * 2, pillH),
            cornerRadius = CornerRadius(pillH / 2f, pillH / 2f),
            style = Stroke(width = sw)
        )
        drawCircle(
            color = tint,
            radius = pillH * 0.33f,
            center = Offset(w - top - pillH * 0.14f, h / 2f)
        )
    }
}

@Composable
fun ReederSettingsBadgeAppearance(tint: Color, size: Dp = 29.dp) {
    Canvas(modifier = Modifier.size(size)) {
        val sw = 1.85.dp.toPx()
        val r = (this.size.minDimension - sw * 2) / 2f
        val c = Offset(this.size.width / 2f, this.size.height / 2f)
        drawCircle(color = tint, radius = r, center = c, style = Stroke(width = sw))
        drawArc(
            color = tint,
            startAngle = -90f,
            sweepAngle = 180f,
            useCenter = true,
            topLeft = Offset(c.x - r * 0.84f, c.y - r * 0.84f),
            size = Size(r * 1.68f, r * 1.68f)
        )
    }
}

@Composable
fun ReederSettingsBadgeReading(tint: Color, size: Dp = 29.dp) {
    Canvas(modifier = Modifier.size(size)) {
        val sw = 1.85.dp.toPx()
        val w = this.size.width
        val h = this.size.height
        val pad = w * 0.10f
        drawRoundRect(
            color = tint,
            topLeft = Offset(pad, pad),
            size = Size(w - pad * 2, h - pad * 2),
            cornerRadius = CornerRadius(5.dp.toPx(), 5.dp.toPx()),
            style = Stroke(width = sw)
        )
        drawLine(tint, Offset(w * 0.25f, h * 0.34f), Offset(w * 0.75f, h * 0.34f), strokeWidth = 2.6.dp.toPx(), cap = StrokeCap.Round)
        drawLine(tint, Offset(w * 0.25f, h * 0.53f), Offset(w * 0.75f, h * 0.53f), strokeWidth = 1.7.dp.toPx(), cap = StrokeCap.Round)
        drawLine(tint, Offset(w * 0.25f, h * 0.69f), Offset(w * 0.56f, h * 0.69f), strokeWidth = 1.7.dp.toPx(), cap = StrokeCap.Round)
    }
}

@Composable
fun ReederSettingsBadgeBionic(tint: Color, cutout: Color, size: Dp = 29.dp) {
    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(tint),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = buildAnnotatedString {
                withStyle(SpanStyle(fontWeight = FontWeight.Black, color = cutout)) { append("B") }
                withStyle(SpanStyle(fontWeight = FontWeight.Normal, color = cutout.copy(alpha = 0.88f))) { append("R") }
            },
            fontSize = 11.5.sp,
            fontFamily = FontFamily.SansSerif
        )
    }
}

@Composable
fun ReederSettingsBadgeGestures(tint: Color, size: Dp = 29.dp) {
    Canvas(modifier = Modifier.size(size)) {
        val sw = 1.85.dp.toPx()
        val w = this.size.width
        val h = this.size.height
        val pad = w * 0.10f
        drawRoundRect(
            color = tint,
            topLeft = Offset(pad, pad),
            size = Size(w - pad * 2, h - pad * 2),
            cornerRadius = CornerRadius(5.dp.toPx(), 5.dp.toPx()),
            style = Stroke(width = sw)
        )
        drawLine(tint, Offset(w * 0.25f, h * 0.38f), Offset(w * 0.56f, h * 0.38f), strokeWidth = 1.7.dp.toPx(), cap = StrokeCap.Round)
        drawCircle(tint, radius = w * 0.088f, center = Offset(w * 0.69f, h * 0.38f))
        drawLine(tint, Offset(w * 0.25f, h * 0.63f), Offset(w * 0.49f, h * 0.63f), strokeWidth = 1.7.dp.toPx(), cap = StrokeCap.Round)
        drawCircle(tint, radius = w * 0.088f, center = Offset(w * 0.62f, h * 0.63f))
    }
}

@Composable
fun ReederSettingsBadgeServices(tint: Color, size: Dp = 29.dp) {
    Canvas(modifier = Modifier.size(size)) {
        val sw = 1.85.dp.toPx()
        val w = this.size.width
        val h = this.size.height
        val pad = w * 0.10f
        drawRoundRect(
            color = tint,
            topLeft = Offset(pad, pad * 1.4f),
            size = Size(w - pad * 2, h - pad * 2.8f),
            cornerRadius = CornerRadius(5.dp.toPx(), 5.dp.toPx()),
            style = Stroke(width = sw)
        )
        for (fx in listOf(0.31f, 0.50f, 0.69f)) {
            drawCircle(tint, radius = w * 0.064f, center = Offset(w * fx, h * 0.50f))
        }
    }
}

@Composable
fun ReederSettingsBadgeRss(tint: Color, size: Dp = 29.dp) {
    Canvas(modifier = Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val ox = w * 0.22f
        val oy = h * 0.78f
        drawCircle(tint, radius = w * 0.115f, center = Offset(ox, oy))
        val sw = 2.6.dp.toPx()
        for (rad in listOf(w * 0.35f, w * 0.60f)) {
            drawArc(
                color = tint,
                startAngle = -90f,
                sweepAngle = 90f,
                useCenter = false,
                topLeft = Offset(ox - rad, oy - rad),
                size = Size(rad * 2, rad * 2),
                style = Stroke(width = sw, cap = StrokeCap.Round)
            )
        }
    }
}

@Composable
fun ReederSettingsBadgePerson(tint: Color, size: Dp = 29.dp) {
    Canvas(modifier = Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        drawCircle(tint, radius = w * 0.20f, center = Offset(w * 0.50f, h * 0.32f))
        val shoulders = Path().apply {
            moveTo(w * 0.12f, h * 0.87f)
            quadraticTo(w * 0.16f, h * 0.57f, w * 0.50f, h * 0.57f)
            quadraticTo(w * 0.84f, h * 0.57f, w * 0.88f, h * 0.87f)
            close()
        }
        drawPath(shoulders, color = tint)
    }
}

/**
 * Authentic iOS Reeder 5 Top-Left Settings Button on the Root Multi-Service Hub:
 * Rounded capsule outline with a solid filled circle on the left (`[●  ]`).
 */
@Composable
fun MonochromeSettingsToggleGlyph(
    tint: Color,
    width: Dp = 26.dp,
    height: Dp = 15.5.dp
) {
    Canvas(modifier = Modifier.size(width = width, height = height)) {
        val sw = 1.85.dp.toPx()
        val half = sw * 0.5f
        val pillW = size.width - sw
        val pillH = size.height - sw
        val radius = pillH * 0.5f
        drawRoundRect(
            color = tint,
            topLeft = Offset(half, half),
            size = Size(pillW, pillH),
            cornerRadius = CornerRadius(radius, radius),
            style = Stroke(width = sw)
        )
        val dotR = pillH * 0.27f
        drawCircle(
            color = tint,
            radius = dotR,
            center = Offset(half + radius, size.height * 0.5f)
        )
    }
}

/**
 * Authentic iOS Reeder 5 Center Isometric 3D Box Emblem with Cutout Star on Front-Left Face.
 */
@Composable
fun ReederIsometricBoxEmblem(
    cutoutColor: Color,
    isDark: Boolean,
    size: Dp = 64.dp
) {
    Canvas(modifier = Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height

        val topColor = if (isDark) Color(0xFF8C8C92) else Color(0xFF6E6E71)
        val leftColor = if (isDark) Color(0xFF79797F) else Color(0xFF616164)
        val rightColor = if (isDark) Color(0xFF606066) else Color(0xFF4F4F52)

        val pTop = Offset(w * 0.50f, h * 0.07f)
        val pLeftTop = Offset(w * 0.11f, h * 0.27f)
        val pRightTop = Offset(w * 0.89f, h * 0.27f)
        val pCenter = Offset(w * 0.50f, h * 0.47f)
        val pLeftBot = Offset(w * 0.13f, h * 0.75f)
        val pRightBot = Offset(w * 0.87f, h * 0.75f)
        val pBottom = Offset(w * 0.50f, h * 0.95f)

        val topFace = Path().apply {
            moveTo(pTop.x, pTop.y)
            lineTo(pRightTop.x, pRightTop.y)
            lineTo(pCenter.x, pCenter.y)
            lineTo(pLeftTop.x, pLeftTop.y)
            close()
        }
        val leftFace = Path().apply {
            moveTo(pLeftTop.x, pLeftTop.y)
            lineTo(pCenter.x, pCenter.y)
            lineTo(pBottom.x, pBottom.y)
            lineTo(pLeftBot.x, pLeftBot.y)
            close()
        }
        val rightFace = Path().apply {
            moveTo(pCenter.x, pCenter.y)
            lineTo(pRightTop.x, pRightTop.y)
            lineTo(pRightBot.x, pRightBot.y)
            lineTo(pBottom.x, pBottom.y)
            close()
        }

        drawPath(topFace, color = topColor)
        drawPath(leftFace, color = leftColor)
        drawPath(rightFace, color = rightColor)

        // Crisp paper seams separating the 3 isometric faces
        val seamW = 1.65.dp.toPx()
        drawLine(cutoutColor, pLeftTop, pCenter, strokeWidth = seamW, cap = StrokeCap.Square)
        drawLine(cutoutColor, pRightTop, pCenter, strokeWidth = seamW, cap = StrokeCap.Square)
        drawLine(cutoutColor, pCenter, pBottom, strokeWidth = seamW, cap = StrokeCap.Square)

        // Perspective-sheared 5-point star centered on the front-left face
        val cx = w * 0.315f
        val cy = h * 0.615f
        val outerR = w * 0.132f
        val innerR = outerR * 0.42f
        val shearYPerX = 0.48f // matches isometric downward slope from left to center
        val star = Path()
        for (i in 0 until 10) {
            val r = if (i % 2 == 0) outerR else innerR
            val angle = Math.toRadians((-90.0 + i * 36.0))
            val dx = (r * cos(angle)).toFloat() * 0.86f
            val dy = (r * sin(angle)).toFloat() + dx * shearYPerX
            val px = cx + dx
            val py = cy + dy
            if (i == 0) star.moveTo(px, py) else star.lineTo(px, py)
        }
        star.close()
        drawPath(star, color = cutoutColor)
    }
}

/**
 * Authentic iOS Reeder 5 Warm Coral-Red Pill Switch (`#DF5A4E` active, `#C6C5C2` inactive).
 */
@Composable
fun ReederCoralPillSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    val palette = LocalReedFlowPalette.current
    val progress by animateFloatAsState(
        targetValue = if (checked) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.88f, stiffness = 520f),
        label = "reeder_pill_switch"
    )
    val coral = Color(0xFFDF5A4E)
    val offTrack = if (palette.isDark) Color(0xFF3A3A3F) else Color(0xFFDAD9D6)
    val offBorder = if (palette.isDark) Color(0xFF525258) else Color(0xFFC2C1BE)

    Canvas(
        modifier = Modifier
            .size(width = 46.dp, height = 26.dp)
            .clip(RoundedCornerShape(999.dp))
            .clickable { onCheckedChange(!checked) }
    ) {
        val sw = 1.5.dp.toPx()
        val half = sw * 0.5f
        val trackW = size.width - sw
        val trackH = size.height - sw
        val rad = trackH * 0.5f

        val activeAlpha = progress.coerceIn(0f, 1f)
        drawRoundRect(
            color = offTrack,
            topLeft = Offset(half, half),
            size = Size(trackW, trackH),
            cornerRadius = CornerRadius(rad, rad)
        )
        if (activeAlpha > 0.01f) {
            drawRoundRect(
                color = coral.copy(alpha = activeAlpha),
                topLeft = Offset(half, half),
                size = Size(trackW, trackH),
                cornerRadius = CornerRadius(rad, rad)
            )
        }
        drawRoundRect(
            color = if (activeAlpha > 0.5f) coral else offBorder,
            topLeft = Offset(half, half),
            size = Size(trackW, trackH),
            cornerRadius = CornerRadius(rad, rad),
            style = Stroke(width = sw)
        )

        val pad = 2.1.dp.toPx()
        val thumbH = size.height - pad * 2
        val thumbW = thumbH * 1.18f
        val minX = pad
        val maxX = size.width - pad - thumbW
        val curX = minX + (maxX - minX) * activeAlpha
        drawRoundRect(
            color = Color.White,
            topLeft = Offset(curX, pad),
            size = Size(thumbW, thumbH),
            cornerRadius = CornerRadius(thumbH * 0.5f, thumbH * 0.5f)
        )
    }
}

/**
 * Authentic iOS Reeder 5 Slim Typography Slider with pill-shaped white thumb.
 */
@Composable
fun ReederSlimSlider(
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalReedFlowPalette.current
    val span = (valueRange.endInclusive - valueRange.start).coerceAtLeast(0.001f)
    val fraction = ((value - valueRange.start) / span).coerceIn(0f, 1f)
    val activeTrack = if (palette.isDark) Color(0xFF9E9EA6) else Color(0xFF7B7A78)
    val inactiveTrack = if (palette.isDark) Color(0xFF3E3E44) else Color(0xFFC8C7C4)
    val thumbBorder = if (palette.isDark) Color(0xFF55555C) else Color(0xFFB6B5B2)

    Box(
        modifier = modifier
            .height(28.dp)
            .pointerInput(valueRange) {
                detectTapGestures { offset ->
                    val w = size.width.toFloat().coerceAtLeast(1f)
                    val f = (offset.x / w).coerceIn(0f, 1f)
                    onValueChange(valueRange.start + f * span)
                }
            }
            .pointerInput(valueRange) {
                detectHorizontalDragGestures { change, _ ->
                    change.consume()
                    val w = size.width.toFloat().coerceAtLeast(1f)
                    val f = (change.position.x / w).coerceIn(0f, 1f)
                    onValueChange(valueRange.start + f * span)
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxWidth().height(28.dp)) {
            val thumbW = 22.dp.toPx()
            val thumbH = 14.5.dp.toPx()
            val trackH = 3.2.dp.toPx()
            val cy = size.height * 0.5f
            val minCx = thumbW * 0.5f
            val maxCx = (size.width - thumbW * 0.5f).coerceAtLeast(minCx)
            val thumbCx = minCx + (maxCx - minCx) * fraction

            // Inactive full track
            drawRoundRect(
                color = inactiveTrack,
                topLeft = Offset(0f, cy - trackH * 0.5f),
                size = Size(size.width, trackH),
                cornerRadius = CornerRadius(trackH * 0.5f, trackH * 0.5f)
            )
            // Active filled track
            drawRoundRect(
                color = activeTrack,
                topLeft = Offset(0f, cy - trackH * 0.5f),
                size = Size(thumbCx, trackH),
                cornerRadius = CornerRadius(trackH * 0.5f, trackH * 0.5f)
            )
            // Crisp white pill thumb
            val tl = Offset(thumbCx - thumbW * 0.5f, cy - thumbH * 0.5f)
            drawRoundRect(
                color = Color.White,
                topLeft = tl,
                size = Size(thumbW, thumbH),
                cornerRadius = CornerRadius(thumbH * 0.5f, thumbH * 0.5f)
            )
            drawRoundRect(
                color = thumbBorder,
                topLeft = tl,
                size = Size(thumbW, thumbH),
                cornerRadius = CornerRadius(thumbH * 0.5f, thumbH * 0.5f),
                style = Stroke(width = 0.8.dp.toPx())
            )
        }
    }
}

@Composable
fun MonochromeTextAlignGlyph(
    centered: Boolean,
    tint: Color,
    size: Dp = 17.dp
) {
    Canvas(modifier = Modifier.size(size)) {
        val sw = 1.65.dp.toPx()
        val w = this.size.width
        val h = this.size.height
        val rows = listOf(
            0.22f to 0.84f,
            0.41f to 0.58f,
            0.60f to 0.84f,
            0.79f to 0.52f
        )
        for ((fy, lenFrac) in rows) {
            val lineW = w * lenFrac
            val sx = if (centered) (w - lineW) * 0.5f else w * 0.08f
            drawLine(
                color = tint,
                start = Offset(sx, h * fy),
                end = Offset(sx + lineW, h * fy),
                strokeWidth = sw,
                cap = StrokeCap.Round
            )
        }
    }
}
