package app.huashan.reedflow.ui.components

import android.graphics.Bitmap
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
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
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.text.font.FontWeight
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
    size: Dp = 20.dp
) {
    val palette = LocalReedFlowPalette.current
    val px = with(LocalDensity.current) { (size.roundToPx() * 2).coerceAtLeast(64) }
    var bitmap by remember(iconUrl) { mutableStateOf<Bitmap?>(null) }

    LaunchedEffect(iconUrl) {
        bitmap = if (iconUrl.isNotBlank()) loader.load(iconUrl, px) else null
    }

    val shape = RoundedCornerShape((size.value * 0.24f).dp)
    val bmp = bitmap
    if (bmp != null) {
        Box(
            modifier = Modifier
                .size(size)
                .clip(shape)
                .background(if (palette.isDark) palette.elevatedBg else Color(0xFFFBFBFC))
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
                fontSize = (size.value * 0.54f).sp,
                fontWeight = FontWeight.SemiBold,
                color = palette.secondaryInk,
                lineHeight = (size.value * 0.62f).sp
            )
        }
    }
}

@Composable
fun RemoteThumbnailBox(
    imageUrl: String,
    loader: RemoteBitmapLoader,
    size: Dp = 64.dp,
    cornerRadius: Dp = 6.dp
) {
    val palette = LocalReedFlowPalette.current
    val px = with(LocalDensity.current) { (size.roundToPx() * 2).coerceAtLeast(144) }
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
 * Signature flat bottom 3-state filter strip matching Reeder 5 monochrome bar:
 * ☆  |  [ ● UNREAD ]  |  ≡
 */
@Composable
fun MonochromeBottomFilterStrip(
    activeFilter: FeedFilter,
    backgroundColor: Color,
    onSelectFilter: (FeedFilter) -> Unit
) {
    val palette = LocalReedFlowPalette.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(backgroundColor)
            .navigationBarsPadding()
    ) {
        HorizontalDivider(thickness = 0.5.dp, color = palette.hairline)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .padding(horizontal = 24.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            // 1. Starred
            val starSelected = activeFilter == FeedFilter.STARRED
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (starSelected) palette.elevatedBg else Color.Transparent)
                    .clickable { onSelectFilter(FeedFilter.STARRED) }
                    .padding(horizontal = 16.dp, vertical = 7.dp),
                contentAlignment = Alignment.Center
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    MonochromeStarGlyph(
                        filled = starSelected,
                        tint = if (starSelected) palette.primaryInk else palette.secondaryInk,
                        size = 18.dp
                    )
                    if (starSelected) {
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "STARRED",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = palette.primaryInk
                        )
                    }
                }
            }

            // 2. Unread
            val unreadSelected = activeFilter == FeedFilter.UNREAD
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (unreadSelected) palette.elevatedBg else Color.Transparent)
                    .clickable { onSelectFilter(FeedFilter.UNREAD) }
                    .padding(horizontal = 16.dp, vertical = 7.dp),
                contentAlignment = Alignment.Center
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(if (unreadSelected) palette.primaryInk else palette.secondaryInk)
                    )
                    if (unreadSelected) {
                        Spacer(modifier = Modifier.width(7.dp))
                        Text(
                            text = "UNREAD",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = palette.primaryInk
                        )
                    }
                }
            }

            // 3. All Items
            val allSelected = activeFilter == FeedFilter.ALL
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (allSelected) palette.elevatedBg else Color.Transparent)
                    .clickable { onSelectFilter(FeedFilter.ALL) }
                    .padding(horizontal = 16.dp, vertical = 7.dp),
                contentAlignment = Alignment.Center
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    MonochromeLinesGlyph(
                        tint = if (allSelected) palette.primaryInk else palette.secondaryInk,
                        size = 18.dp
                    )
                    if (allSelected) {
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "ALL",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = palette.primaryInk
                        )
                    }
                }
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
                                tint = palette.primaryInk,
                                size = 20.dp
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = if (isUnread) "Read" else "Unread",
                                style = MaterialTheme.typography.labelSmall,
                                color = palette.primaryInk
                            )
                        }
                        SwipeAction.TOGGLE_STAR -> {
                            MonochromeStarGlyph(
                                filled = !isStarred,
                                tint = palette.primaryInk,
                                size = 20.dp
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = if (isStarred) "Unstar" else "Star",
                                style = MaterialTheme.typography.labelSmall,
                                color = palette.primaryInk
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
 * Precision Geometric Vector Icon Suite (Uniform 1.7dp Stroke, Optically Centered)
 * Replaces all raw Unicode text symbols (⚙, +, ✕, ⌄, ›, ‹, ↗)
 * ============================================================================ */

@Composable
fun MonochromeRingGlyph(filled: Boolean, tint: Color, size: Dp = 18.dp) {
    Canvas(modifier = Modifier.size(size)) {
        val stroke = 1.65.dp.toPx()
        val outerRadius = (this.size.minDimension - stroke) * 0.40f
        drawCircle(
            color = tint,
            radius = outerRadius,
            style = Stroke(width = stroke)
        )
        if (filled) {
            drawCircle(
                color = tint,
                radius = outerRadius * 0.56f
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
        // Wide inner ratio (0.43) gives Reeder/SF-Symbols plump editorial star instead of sharp spikes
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
 * Editorial ragged-right paragraph lines matching Reeder 5's Reader View / All Items glyph.
 */
@Composable
fun MonochromeLinesGlyph(tint: Color, size: Dp = 18.dp) {
    Canvas(modifier = Modifier.size(size)) {
        val sw = 1.65.dp.toPx()
        val left = this.size.width * 0.14f
        val fullRight = this.size.width * 0.86f
        val shortRight = this.size.width * 0.62f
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

@Composable
fun MonochromeRefreshGlyph(tint: Color, size: Dp = 18.dp) {
    Canvas(modifier = Modifier.size(size)) {
        val sw = 1.65.dp.toPx()
        val inset = this.size.minDimension * 0.16f
        drawArc(
            color = tint,
            startAngle = -50f,
            sweepAngle = 292f,
            useCenter = false,
            topLeft = Offset(inset, inset),
            size = Size(this.size.width - inset * 2, this.size.height - inset * 2),
            style = Stroke(width = sw, cap = StrokeCap.Round)
        )
        val ax = this.size.width * 0.78f
        val ay = this.size.height * 0.25f
        val len = this.size.minDimension * 0.20f
        val arrow = Path().apply {
            moveTo(ax - len, ay)
            lineTo(ax, ay)
            lineTo(ax, ay + len)
        }
        drawPath(arrow, tint, style = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

/**
 * Precision 2-track horizontal tuning sliders (classic editorial Settings glyph — clean at every DPI).
 */
@Composable
fun MonochromeSettingsGlyph(tint: Color, size: Dp = 18.dp, surfaceBg: Color = Color.Transparent) {
    Canvas(modifier = Modifier.size(size)) {
        val sw = 1.65.dp.toPx()
        val w = this.size.width
        val h = this.size.height
        val left = w * 0.13f
        val right = w * 0.87f
        val r = w * 0.125f

        // Top slider track + knob at 66%
        val y1 = h * 0.32f
        val kx1 = w * 0.65f
        drawLine(tint, Offset(left, y1), Offset(kx1 - r, y1), strokeWidth = sw, cap = StrokeCap.Round)
        drawLine(tint, Offset(kx1 + r, y1), Offset(right, y1), strokeWidth = sw, cap = StrokeCap.Round)
        if (surfaceBg != Color.Transparent) {
            drawCircle(surfaceBg, radius = r, center = Offset(kx1, y1))
        }
        drawCircle(tint, radius = r, center = Offset(kx1, y1), style = Stroke(width = sw))

        // Bottom slider track + knob at 35%
        val y2 = h * 0.68f
        val kx2 = w * 0.35f
        drawLine(tint, Offset(left, y2), Offset(kx2 - r, y2), strokeWidth = sw, cap = StrokeCap.Round)
        drawLine(tint, Offset(kx2 + r, y2), Offset(right, y2), strokeWidth = sw, cap = StrokeCap.Round)
        if (surfaceBg != Color.Transparent) {
            drawCircle(surfaceBg, radius = r, center = Offset(kx2, y2))
        }
        drawCircle(tint, radius = r, center = Offset(kx2, y2), style = Stroke(width = sw))
    }
}

@Composable
fun MonochromePlusGlyph(tint: Color, size: Dp = 18.dp) {
    Canvas(modifier = Modifier.size(size)) {
        val sw = 1.75.dp.toPx()
        val w = this.size.width
        val h = this.size.height
        val inset = w * 0.18f
        drawLine(tint, Offset(w / 2f, inset), Offset(w / 2f, h - inset), strokeWidth = sw, cap = StrokeCap.Round)
        drawLine(tint, Offset(inset, h / 2f), Offset(w - inset, h / 2f), strokeWidth = sw, cap = StrokeCap.Round)
    }
}

@Composable
fun MonochromeCloseGlyph(tint: Color, size: Dp = 18.dp) {
    Canvas(modifier = Modifier.size(size)) {
        val sw = 1.75.dp.toPx()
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
        val sw = 1.7.dp.toPx()
        val w = this.size.width
        val h = this.size.height
        val p = Path().apply {
            moveTo(w * 0.22f, h * 0.36f)
            lineTo(w * 0.50f, h * 0.65f)
            lineTo(w * 0.78f, h * 0.36f)
        }
        drawPath(p, tint, style = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

@Composable
fun MonochromeChevronRightGlyph(tint: Color, size: Dp = 16.dp) {
    Canvas(modifier = Modifier.size(size)) {
        val sw = 1.7.dp.toPx()
        val w = this.size.width
        val h = this.size.height
        val p = Path().apply {
            moveTo(w * 0.36f, h * 0.22f)
            lineTo(w * 0.65f, h * 0.50f)
            lineTo(w * 0.36f, h * 0.78f)
        }
        drawPath(p, tint, style = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

@Composable
fun MonochromeChevronLeftGlyph(tint: Color, size: Dp = 18.dp) {
    Canvas(modifier = Modifier.size(size)) {
        val sw = 1.8.dp.toPx()
        val w = this.size.width
        val h = this.size.height
        val p = Path().apply {
            moveTo(w * 0.64f, h * 0.20f)
            lineTo(w * 0.34f, h * 0.50f)
            lineTo(w * 0.64f, h * 0.80f)
        }
        drawPath(p, tint, style = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

@Composable
fun MonochromeCheckCircleGlyph(tint: Color, size: Dp = 18.dp) {
    Canvas(modifier = Modifier.size(size)) {
        val sw = 1.65.dp.toPx()
        drawCircle(tint, radius = (this.size.minDimension - sw) * 0.43f, style = Stroke(width = sw))
        val w = this.size.width
        val h = this.size.height
        val p = Path().apply {
            moveTo(w * 0.31f, h * 0.52f)
            lineTo(w * 0.45f, h * 0.65f)
            lineTo(w * 0.70f, h * 0.37f)
        }
        drawPath(p, tint, style = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

@Composable
fun MonochromeSearchGlyph(tint: Color, size: Dp = 18.dp) {
    Canvas(modifier = Modifier.size(size)) {
        val sw = 1.65.dp.toPx()
        val r = this.size.minDimension * 0.29f
        val c = Offset(this.size.width * 0.43f, this.size.height * 0.43f)
        drawCircle(tint, radius = r, center = c, style = Stroke(width = sw))
        drawLine(
            tint,
            Offset(c.x + r * 0.72f, c.y + r * 0.72f),
            Offset(this.size.width * 0.84f, this.size.height * 0.84f),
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
        // Open box frame
        val box = Path().apply {
            moveTo(w * 0.48f, h * 0.22f)
            lineTo(w * 0.24f, h * 0.22f)
            lineTo(w * 0.24f, h * 0.78f)
            lineTo(w * 0.78f, h * 0.78f)
            lineTo(w * 0.78f, h * 0.54f)
        }
        drawPath(box, tint, style = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round))
        // North-east diagonal arrow
        drawLine(tint, Offset(w * 0.46f, h * 0.54f), Offset(w * 0.82f, h * 0.18f), strokeWidth = sw, cap = StrokeCap.Round)
        val head = Path().apply {
            moveTo(w * 0.60f, h * 0.18f)
            lineTo(w * 0.82f, h * 0.18f)
            lineTo(w * 0.82f, h * 0.40f)
        }
        drawPath(head, tint, style = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

@Composable
fun MonochromeShareGlyph(tint: Color, size: Dp = 18.dp) {
    Canvas(modifier = Modifier.size(size)) {
        val sw = 1.6.dp.toPx()
        val w = this.size.width
        val h = this.size.height
        // Tray
        val tray = Path().apply {
            moveTo(w * 0.22f, h * 0.52f)
            lineTo(w * 0.22f, h * 0.82f)
            lineTo(w * 0.78f, h * 0.82f)
            lineTo(w * 0.78f, h * 0.52f)
        }
        drawPath(tray, tint, style = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round))
        // Upward arrow stem + head
        drawLine(tint, Offset(w * 0.50f, h * 0.60f), Offset(w * 0.50f, h * 0.16f), strokeWidth = sw, cap = StrokeCap.Round)
        val head = Path().apply {
            moveTo(w * 0.34f, h * 0.32f)
            lineTo(w * 0.50f, h * 0.16f)
            lineTo(w * 0.66f, h * 0.32f)
        }
        drawPath(head, tint, style = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}
