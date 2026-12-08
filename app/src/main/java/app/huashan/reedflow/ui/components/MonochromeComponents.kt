package app.huashan.reedflow.ui.components

import android.graphics.Bitmap
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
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
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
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
import app.huashan.reedflow.ui.RemoteBitmapLoader
import app.huashan.reedflow.ui.theme.LocalReedFlowPalette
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
    size: Dp = 24.dp,
    circular: Boolean = false
) {
    val palette = LocalReedFlowPalette.current
    val px = with(LocalDensity.current) { (size.roundToPx() * 2).coerceAtLeast(64) }
    var bitmap by remember(iconUrl) { mutableStateOf<Bitmap?>(null) }

    LaunchedEffect(iconUrl) {
        bitmap = if (iconUrl.isNotBlank()) loader.load(iconUrl, px) else null
    }

    val shape = if (circular) CircleShape else RoundedCornerShape((size.value * 0.22f).dp)
    val bmp = bitmap
    if (bmp != null) {
        Box(
            modifier = Modifier
                .size(size)
                .clip(shape)
                .background(if (palette.isDark) palette.elevatedBg else Color(0xFFFAF9F7))
                .border(0.5.dp, palette.hairline, shape),
            contentAlignment = Alignment.Center
        ) {
            Image(
                bitmap = bmp.asImageBitmap(),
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
    size: Dp = 30.dp,
    cornerRadius: Dp = 6.dp
) {
    val palette = LocalReedFlowPalette.current
    val px = with(LocalDensity.current) { (size.roundToPx() * 2).coerceAtLeast(96) }
    var bitmap by remember(imageUrl) { mutableStateOf<Bitmap?>(null) }

    LaunchedEffect(imageUrl) {
        bitmap = loader.load(imageUrl, px)
    }

    val bmp = bitmap ?: return
    Image(
        bitmap = bmp.asImageBitmap(),
        contentDescription = null,
        contentScale = ContentScale.Crop,
        modifier = Modifier
            .size(size)
            .clip(RoundedCornerShape(cornerRadius))
            .background(palette.elevatedBg)
    )
}

/**
 * Left-gutter 28dp rounded square avatar for iOS Reeder Timeline rows:
 * uses article thumbnail when present, otherwise falls back seamlessly to the feed favicon.
 */
@Composable
fun TimelineLeftAvatar(
    feedTitle: String,
    feedIconUrl: String,
    thumbnailUrl: String?,
    loader: RemoteBitmapLoader,
    size: Dp = 28.dp
) {
    val palette = LocalReedFlowPalette.current
    val px = with(LocalDensity.current) { (size.roundToPx() * 2).coerceAtLeast(96) }
    var thumbBmp by remember(thumbnailUrl) { mutableStateOf<Bitmap?>(null) }

    LaunchedEffect(thumbnailUrl) {
        thumbBmp = if (!thumbnailUrl.isNullOrBlank()) loader.load(thumbnailUrl, px) else null
    }

    val bmp = thumbBmp
    if (bmp != null) {
        Image(
            bitmap = bmp.asImageBitmap(),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(size)
                .clip(RoundedCornerShape(6.dp))
                .background(palette.elevatedBg)
        )
    } else {
        FeedFaviconBadge(
            title = feedTitle,
            iconUrl = feedIconUrl,
            loader = loader,
            size = size,
            circular = false
        )
    }
}

@Composable
fun FullWidthRemoteImage(
    imageUrl: String,
    altText: String,
    loader: RemoteBitmapLoader
) {
    val palette = LocalReedFlowPalette.current
    var bitmap by remember(imageUrl) { mutableStateOf<Bitmap?>(null) }

    LaunchedEffect(imageUrl) {
        bitmap = loader.load(imageUrl, maxDimPx = 1280)
    }

    val bmp = bitmap ?: return
    val ratio = (bmp.width.toFloat() / bmp.height.coerceAtLeast(1).toFloat()).coerceIn(0.5f, 3.0f)
    Column(modifier = Modifier.fillMaxWidth()) {
        Image(
            bitmap = bmp.asImageBitmap(),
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

/**
 * Top-center circular #E9E8E6 sync button matching iOS Reeder 5 Screen 1 (`Reader`).
 */
@Composable
fun MonochromeCenterSyncPill(
    isSyncing: Boolean,
    onClick: () -> Unit
) {
    val palette = LocalReedFlowPalette.current
    val rotation = if (isSyncing) {
        val transition = rememberInfiniteTransition(label = "sync_spin")
        val angle by transition.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1050, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "sync_angle"
        )
        angle
    } else {
        0f
    }

    Box(
        modifier = Modifier
            .size(32.dp)
            .clip(CircleShape)
            .background(palette.elevatedBg)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Box(modifier = Modifier.rotate(rotation)) {
            MonochromeRefreshGlyph(
                tint = palette.secondaryInk,
                size = 16.dp
            )
        }
    }
}

/**
 * Authentic iOS Reeder 5 borderless bottom filter strip:
 * - On Subscriptions: centered 3-item cluster `★   [ ● UNREAD ]   ≡` (no top border!)
 * - On Timeline: 5-item thumb bar `✔ (left)  |  ★  [ ● UNREAD ]  ≡  |  🔍 (right)` (no top border!)
 */
@Composable
fun MonochromeBottomFilterStrip(
    activeFilter: FeedFilter,
    backgroundColor: Color,
    onSelectFilter: (FeedFilter) -> Unit,
    onMarkAllRead: (() -> Unit)? = null,
    onToggleSearch: (() -> Unit)? = null,
    isSearchActive: Boolean = false
) {
    val palette = LocalReedFlowPalette.current
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(backgroundColor)
            .navigationBarsPadding()
            .height(54.dp)
            .padding(horizontal = 18.dp)
    ) {
        // Optional Far-Left Mark All Read button (Timeline screen)
        if (onMarkAllRead != null) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .size(38.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onMarkAllRead),
                contentAlignment = Alignment.Center
            ) {
                MonochromeFilledCheckCircleGlyph(
                    circleTint = palette.secondaryInk,
                    checkTint = backgroundColor,
                    size = 22.dp
                )
            }
        }

        // Centered 3-item Filter Cluster (`★   [ ● UNREAD ]   ≡`) with silky spring capsule morph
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
            horizontalArrangement = Arrangement.spacedBy(16.dp),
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
                        horizontal = if (starSelected) 16.dp else 10.dp,
                        vertical = 7.dp
                    ),
                contentAlignment = Alignment.Center
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    MonochromeStarGlyph(
                        filled = true,
                        tint = palette.secondaryInk,
                        size = 15.dp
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
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "STARRED",
                                style = MaterialTheme.typography.labelSmall,
                                color = palette.secondaryInk
                            )
                        }
                    }
                }
            }

            // 2. Unread (full stadium capsule `[ ● UNREAD ]`)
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
                        horizontal = if (unreadSelected) 16.dp else 10.dp,
                        vertical = 7.dp
                    ),
                contentAlignment = Alignment.Center
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(9.dp)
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
                            Spacer(modifier = Modifier.width(7.dp))
                            Text(
                                text = "UNREAD",
                                style = MaterialTheme.typography.labelSmall,
                                color = palette.secondaryInk
                            )
                        }
                    }
                }
            }

            // 3. All Items (3 staggered ragged-right bars `≡`)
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
                        horizontal = if (allSelected) 16.dp else 10.dp,
                        vertical = 7.dp
                    ),
                contentAlignment = Alignment.Center
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    MonochromeFilterBarsGlyph(
                        tint = palette.secondaryInk,
                        size = 15.dp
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
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "ALL",
                                style = MaterialTheme.typography.labelSmall,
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
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(if (isSearchActive) palette.elevatedBg else Color.Transparent)
                    .clickable(onClick = onToggleSearch),
                contentAlignment = Alignment.Center
            ) {
                MonochromeSearchGlyph(
                    tint = palette.secondaryInk,
                    size = 20.dp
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
                    .padding(horizontal = 22.dp),
                horizontalArrangement = if (isRightSwipe) Arrangement.Start else Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    when (activeAction) {
                        SwipeAction.TOGGLE_READ -> {
                            MonochromeRingGlyph(
                                filled = !isUnread,
                                tint = palette.secondaryInk,
                                size = 20.dp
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
                                size = 20.dp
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
 * Authentic iOS Reeder 5 Vector Icon Suite
 * ============================================================================ */

@Composable
fun MonochromeRingGlyph(filled: Boolean, tint: Color, size: Dp = 18.dp) {
    Canvas(modifier = Modifier.size(size)) {
        val stroke = 1.65.dp.toPx()
        val outerRadius = (this.size.minDimension - stroke) * 0.39f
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

@Composable
fun MonochromeStarGlyph(filled: Boolean, tint: Color, size: Dp = 18.dp) {
    Canvas(modifier = Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val cx = w / 2f
        val cy = h * 0.515f
        val outer = w * 0.44f
        val inner = outer * 0.43f
        val path = Path()
        for (i in 0 until 10) {
            val r = if (i % 2 == 0) outer else inner
            val angle = Math.toRadians((i * 36.0) - 90.0)
            val x = cx + (r * cos(angle)).toFloat()
            val y = cy + (r * sin(angle)).toFloat()
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        path.close()
        if (filled) {
            drawPath(path = path, color = tint)
        } else {
            drawPath(
                path = path,
                color = tint,
                style = Stroke(width = 1.55.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
        }
    }
}

/**
 * 3 staggered ragged-right bars matching Reeder's bottom filter strip right-side `ALL` icon.
 */
@Composable
fun MonochromeFilterBarsGlyph(tint: Color, size: Dp = 15.dp) {
    Canvas(modifier = Modifier.size(size)) {
        val sw = 1.8.dp.toPx()
        val left = this.size.width * 0.14f
        val rows = listOf(
            0.24f to this.size.width * 0.78f,
            0.50f to this.size.width * 0.90f,
            0.76f to this.size.width * 0.54f
        )
        for ((fy, rx) in rows) {
            val y = this.size.height * fy
            drawLine(tint, Offset(left, y), Offset(rx, y), strokeWidth = sw, cap = StrokeCap.Round)
        }
    }
}

/**
 * 4 ragged-right editorial lines matching Reeder's Reader View icon in the article bottom bar.
 */
@Composable
fun MonochromeLinesGlyph(tint: Color, size: Dp = 19.dp) {
    Canvas(modifier = Modifier.size(size)) {
        val sw = 1.65.dp.toPx()
        val left = this.size.width * 0.12f
        val fullRight = this.size.width * 0.88f
        val shortRight = this.size.width * 0.58f
        val rows = listOf(
            0.22f to fullRight,
            0.41f to fullRight,
            0.60f to fullRight,
            0.79f to shortRight
        )
        for ((fy, rx) in rows) {
            val y = this.size.height * fy
            drawLine(tint, Offset(left, y), Offset(rx, y), strokeWidth = sw, cap = StrokeCap.Round)
        }
    }
}

/**
 * Two-tone `BR` glyph from iOS Reeder Reader bottom-right: bold `B` + light/regular `R`.
 */
@Composable
fun MonochromeTwoToneBrGlyph(
    active: Boolean,
    boldTint: Color,
    lightTint: Color
) {
    Text(
        text = buildAnnotatedString {
            withStyle(SpanStyle(fontWeight = FontWeight.ExtraBold, color = boldTint)) {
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
        fontSize = 15.sp,
        letterSpacing = 0.2.sp
    )
}

@Composable
fun MonochromeMoreDotsGlyph(tint: Color, size: Dp = 20.dp) {
    Canvas(modifier = Modifier.size(size)) {
        val r = this.size.minDimension * 0.085f
        val cy = this.size.height / 2f
        for (fx in listOf(0.24f, 0.50f, 0.76f)) {
            drawCircle(color = tint, radius = r, center = Offset(this.size.width * fx, cy))
        }
    }
}

@Composable
fun MonochromeFilledCheckCircleGlyph(
    circleTint: Color,
    checkTint: Color,
    size: Dp = 22.dp
) {
    Canvas(modifier = Modifier.size(size)) {
        drawCircle(color = circleTint, radius = this.size.minDimension * 0.46f)
        val w = this.size.width
        val h = this.size.height
        val p = Path().apply {
            moveTo(w * 0.30f, h * 0.52f)
            lineTo(w * 0.44f, h * 0.66f)
            lineTo(w * 0.71f, h * 0.36f)
        }
        drawPath(
            p,
            color = checkTint,
            style = Stroke(width = 1.9.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
    }
}

@Composable
fun MonochromeRefreshGlyph(tint: Color, size: Dp = 16.dp) {
    Canvas(modifier = Modifier.size(size)) {
        val sw = 1.65.dp.toPx()
        val inset = this.size.minDimension * 0.17f
        drawArc(
            color = tint,
            startAngle = -55f,
            sweepAngle = 290f,
            useCenter = false,
            topLeft = Offset(inset, inset),
            size = Size(this.size.width - inset * 2, this.size.height - inset * 2),
            style = Stroke(width = sw, cap = StrokeCap.Round)
        )
        val ax = this.size.width * 0.78f
        val ay = this.size.height * 0.25f
        val len = this.size.minDimension * 0.21f
        val arrow = Path().apply {
            moveTo(ax - len, ay)
            lineTo(ax, ay)
            lineTo(ax, ay + len)
        }
        drawPath(arrow, tint, style = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

@Composable
fun MonochromePlusGlyph(tint: Color, size: Dp = 20.dp) {
    Canvas(modifier = Modifier.size(size)) {
        val sw = 1.7.dp.toPx()
        val w = this.size.width
        val h = this.size.height
        val inset = w * 0.16f
        drawLine(tint, Offset(w / 2f, inset), Offset(w / 2f, h - inset), strokeWidth = sw, cap = StrokeCap.Round)
        drawLine(tint, Offset(inset, h / 2f), Offset(w - inset, h / 2f), strokeWidth = sw, cap = StrokeCap.Round)
    }
}

@Composable
fun MonochromeCloseGlyph(tint: Color, size: Dp = 18.dp) {
    Canvas(modifier = Modifier.size(size)) {
        val sw = 1.7.dp.toPx()
        val w = this.size.width
        val h = this.size.height
        val inset = w * 0.22f
        drawLine(tint, Offset(inset, inset), Offset(w - inset, h - inset), strokeWidth = sw, cap = StrokeCap.Round)
        drawLine(tint, Offset(w - inset, inset), Offset(inset, h - inset), strokeWidth = sw, cap = StrokeCap.Round)
    }
}

@Composable
fun MonochromeChevronDownGlyph(tint: Color, size: Dp = 16.dp) {
    Canvas(modifier = Modifier.size(size)) {
        val sw = 1.8.dp.toPx()
        val w = this.size.width
        val h = this.size.height
        val p = Path().apply {
            moveTo(w * 0.20f, h * 0.35f)
            lineTo(w * 0.50f, h * 0.65f)
            lineTo(w * 0.80f, h * 0.35f)
        }
        drawPath(p, tint, style = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

@Composable
fun MonochromeChevronRightGlyph(tint: Color, size: Dp = 16.dp) {
    Canvas(modifier = Modifier.size(size)) {
        val sw = 1.8.dp.toPx()
        val w = this.size.width
        val h = this.size.height
        val p = Path().apply {
            moveTo(w * 0.35f, h * 0.20f)
            lineTo(w * 0.65f, h * 0.50f)
            lineTo(w * 0.35f, h * 0.80f)
        }
        drawPath(p, tint, style = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

@Composable
fun MonochromeChevronLeftGlyph(tint: Color, size: Dp = 22.dp) {
    Canvas(modifier = Modifier.size(size)) {
        val sw = 2.0.dp.toPx()
        val w = this.size.width
        val h = this.size.height
        val p = Path().apply {
            moveTo(w * 0.64f, h * 0.18f)
            lineTo(w * 0.32f, h * 0.50f)
            lineTo(w * 0.64f, h * 0.82f)
        }
        drawPath(p, tint, style = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

@Composable
fun MonochromeSearchGlyph(tint: Color, size: Dp = 20.dp) {
    Canvas(modifier = Modifier.size(size)) {
        val sw = 1.75.dp.toPx()
        val r = this.size.minDimension * 0.29f
        val c = Offset(this.size.width * 0.43f, this.size.height * 0.43f)
        drawCircle(tint, radius = r, center = c, style = Stroke(width = sw))
        drawLine(
            tint,
            Offset(c.x + r * 0.72f, c.y + r * 0.72f),
            Offset(this.size.width * 0.85f, this.size.height * 0.85f),
            strokeWidth = sw,
            cap = StrokeCap.Round
        )
    }
}

@Composable
fun MonochromeExternalWebGlyph(tint: Color, size: Dp = 18.dp) {
    Canvas(modifier = Modifier.size(size)) {
        val sw = 1.6.dp.toPx()
        val w = this.size.width
        val h = this.size.height
        val box = Path().apply {
            moveTo(w * 0.48f, h * 0.22f)
            lineTo(w * 0.22f, h * 0.22f)
            lineTo(w * 0.22f, h * 0.78f)
            lineTo(w * 0.78f, h * 0.78f)
            lineTo(w * 0.78f, h * 0.52f)
        }
        drawPath(box, tint, style = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round))
        drawLine(tint, Offset(w * 0.46f, h * 0.54f), Offset(w * 0.82f, h * 0.18f), strokeWidth = sw, cap = StrokeCap.Round)
        val head = Path().apply {
            moveTo(w * 0.60f, h * 0.18f)
            lineTo(w * 0.82f, h * 0.18f)
            lineTo(w * 0.82f, h * 0.40f)
        }
        drawPath(head, tint, style = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

/**
 * iOS Reeder top-right Share icon (rounded square tray with top gap + upward arrow).
 */
@Composable
fun MonochromeShareGlyph(tint: Color, size: Dp = 20.dp) {
    Canvas(modifier = Modifier.size(size)) {
        val sw = 1.65.dp.toPx()
        val w = this.size.width
        val h = this.size.height
        val tray = Path().apply {
            moveTo(w * 0.34f, h * 0.36f)
            lineTo(w * 0.22f, h * 0.36f)
            lineTo(w * 0.22f, h * 0.84f)
            lineTo(w * 0.78f, h * 0.84f)
            lineTo(w * 0.78f, h * 0.36f)
            lineTo(w * 0.66f, h * 0.36f)
        }
        drawPath(tray, tint, style = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round))
        drawLine(tint, Offset(w * 0.50f, h * 0.62f), Offset(w * 0.50f, h * 0.13f), strokeWidth = sw, cap = StrokeCap.Round)
        val head = Path().apply {
            moveTo(w * 0.35f, h * 0.28f)
            lineTo(w * 0.50f, h * 0.13f)
            lineTo(w * 0.65f, h * 0.28f)
        }
        drawPath(head, tint, style = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

/* ============================================================================
 * iOS Reeder 5 Settings Modal Icon Badges (Screen 4: Settings)
 * ============================================================================ */

@Composable
fun ReederSettingsBadgeStar(tint: Color, cutout: Color, size: Dp = 26.dp) {
    Box(
        modifier = Modifier
            .size(size)
            .clip(RoundedCornerShape(6.dp))
            .background(tint),
        contentAlignment = Alignment.Center
    ) {
        MonochromeStarGlyph(filled = true, tint = cutout, size = 16.dp)
    }
}

@Composable
fun ReederSettingsBadgeToggle(tint: Color, size: Dp = 26.dp) {
    Canvas(modifier = Modifier.size(size)) {
        val sw = 1.65.dp.toPx()
        val w = this.size.width
        val h = this.size.height
        val pillH = h * 0.56f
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
            center = Offset(w - top - pillH * 0.15f, h / 2f)
        )
    }
}

@Composable
fun ReederSettingsBadgeAppearance(tint: Color, size: Dp = 26.dp) {
    Canvas(modifier = Modifier.size(size)) {
        val sw = 1.65.dp.toPx()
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
fun ReederSettingsBadgeReading(tint: Color, size: Dp = 26.dp) {
    Canvas(modifier = Modifier.size(size)) {
        val sw = 1.65.dp.toPx()
        val w = this.size.width
        val h = this.size.height
        val pad = w * 0.12f
        drawRoundRect(
            color = tint,
            topLeft = Offset(pad, pad),
            size = Size(w - pad * 2, h - pad * 2),
            cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx()),
            style = Stroke(width = sw)
        )
        drawLine(tint, Offset(w * 0.27f, h * 0.34f), Offset(w * 0.73f, h * 0.34f), strokeWidth = 2.4.dp.toPx(), cap = StrokeCap.Round)
        drawLine(tint, Offset(w * 0.27f, h * 0.53f), Offset(w * 0.73f, h * 0.53f), strokeWidth = 1.5.dp.toPx(), cap = StrokeCap.Round)
        drawLine(tint, Offset(w * 0.27f, h * 0.68f), Offset(w * 0.56f, h * 0.68f), strokeWidth = 1.5.dp.toPx(), cap = StrokeCap.Round)
    }
}

@Composable
fun ReederSettingsBadgeBionic(tint: Color, cutout: Color, size: Dp = 26.dp) {
    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(tint),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = buildAnnotatedString {
                withStyle(SpanStyle(fontWeight = FontWeight.ExtraBold, color = cutout)) { append("B") }
                withStyle(SpanStyle(fontWeight = FontWeight.Normal, color = cutout.copy(alpha = 0.85f))) { append("R") }
            },
            fontSize = 10.5.sp,
            fontFamily = FontFamily.SansSerif
        )
    }
}

@Composable
fun ReederSettingsBadgeGestures(tint: Color, size: Dp = 26.dp) {
    Canvas(modifier = Modifier.size(size)) {
        val sw = 1.65.dp.toPx()
        val w = this.size.width
        val h = this.size.height
        val pad = w * 0.12f
        drawRoundRect(
            color = tint,
            topLeft = Offset(pad, pad),
            size = Size(w - pad * 2, h - pad * 2),
            cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx()),
            style = Stroke(width = sw)
        )
        drawLine(tint, Offset(w * 0.26f, h * 0.38f), Offset(w * 0.56f, h * 0.38f), strokeWidth = 1.5.dp.toPx(), cap = StrokeCap.Round)
        drawCircle(tint, radius = w * 0.085f, center = Offset(w * 0.68f, h * 0.38f))
        drawLine(tint, Offset(w * 0.26f, h * 0.62f), Offset(w * 0.50f, h * 0.62f), strokeWidth = 1.5.dp.toPx(), cap = StrokeCap.Round)
        drawCircle(tint, radius = w * 0.085f, center = Offset(w * 0.63f, h * 0.62f))
    }
}

@Composable
fun ReederSettingsBadgeServices(tint: Color, size: Dp = 26.dp) {
    Canvas(modifier = Modifier.size(size)) {
        val sw = 1.65.dp.toPx()
        val w = this.size.width
        val h = this.size.height
        val pad = w * 0.12f
        drawRoundRect(
            color = tint,
            topLeft = Offset(pad, pad * 1.3f),
            size = Size(w - pad * 2, h - pad * 2.6f),
            cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx()),
            style = Stroke(width = sw)
        )
        for (fx in listOf(0.32f, 0.50f, 0.68f)) {
            drawCircle(tint, radius = w * 0.06f, center = Offset(w * fx, h * 0.50f))
        }
    }
}

@Composable
fun ReederSettingsBadgeRss(tint: Color, size: Dp = 26.dp) {
    Canvas(modifier = Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val ox = w * 0.22f
        val oy = h * 0.78f
        drawCircle(tint, radius = w * 0.11f, center = Offset(ox, oy))
        val sw = 2.4.dp.toPx()
        for (rad in listOf(w * 0.34f, w * 0.58f)) {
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
fun ReederSettingsBadgePerson(tint: Color, size: Dp = 26.dp) {
    Canvas(modifier = Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        drawCircle(tint, radius = w * 0.19f, center = Offset(w * 0.50f, h * 0.33f))
        val shoulders = Path().apply {
            moveTo(w * 0.14f, h * 0.86f)
            quadraticTo(w * 0.18f, h * 0.58f, w * 0.50f, h * 0.58f)
            quadraticTo(w * 0.82f, h * 0.58f, w * 0.86f, h * 0.86f)
            close()
        }
        drawPath(shoulders, color = tint)
    }
}
