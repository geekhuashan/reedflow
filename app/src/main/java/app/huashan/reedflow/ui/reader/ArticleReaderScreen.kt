package app.huashan.reedflow.ui.reader

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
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
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * iOS Reeder 5 Screen 3 (Article Reader):
 * - Quiet 3-icon top bar: `×` (Close)  |  `···` (Typography & Web Actions)  |  `[↑]` (Share)
 * - Warm #F7F6F4 editorial paper surface, 24h uppercase timestamp, bold title, two-line uppercase byline (no divider rule)
 * - Underlined clickable inline links + Bionic Reading bold stems
 * - 5-icon one-handed thumb bottom bar: `○`  |  `☆`  |  `⌄`  |  `≡`  |  `BR`
 */
@Composable
fun ArticleReaderScreen(
    article: ArticleItem,
    preferences: ReaderPreferences,
    fontStatus: FontDownloadStatus,
    readerFontFamily: FontFamily,
    isExtractingFullText: Boolean,
    bitmapLoader: RemoteBitmapLoader,
    hasNextArticle: Boolean,
    onClose: () -> Unit,
    onToggleRead: () -> Unit,
    onToggleStar: () -> Unit,
    onToggleBionicReading: () -> Unit,
    onToggleFullText: () -> Unit,
    onSelectFont: (ReaderFontChoice) -> Unit,
    onStepFontSize: (Float) -> Unit,
    onSelectAppearance: (AppearanceMode) -> Unit,
    onNextArticle: () -> Unit
) {
    // Only intercept back when the `···` typography panel is open; otherwise Root's
    // PredictiveBackHandler drives 120Hz finger-following parallax pop back to Timeline!
    var showMorePanel by rememberSaveable { mutableStateOf(false) }
    BackHandler(enabled = showMorePanel) {
        showMorePanel = false
    }
    val palette = LocalReedFlowPalette.current
    val context = LocalContext.current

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

                // Collapsible Typography, Open-Source Font & Open-in-Browser Sheet (toggled via `···`)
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
            // Authentic iOS Reeder 5 5-Icon Thumb Toolbar: `○`  |  `☆`  |  `⌄`  |  `≡`  |  `BR`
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
                    // 1. `○` Unread / Read toggle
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

                    // 2. `☆` Star / Bookmark toggle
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

                    // 3. `⌄` Next Article chevron
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(CircleShape)
                            .clickable(enabled = hasNextArticle, onClick = onNextArticle),
                        contentAlignment = Alignment.Center
                    ) {
                        MonochromeChevronDownGlyph(
                            tint = if (hasNextArticle) palette.secondaryInk else palette.hairline,
                            size = 20.dp
                        )
                    }

                    // 4. `≡` Full-Text Reader View / Miniflux fetch-content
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

                    // 5. `BR` Two-Tone Bionic Reading toggle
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
        val pageEasing = remember { CubicBezierEasing(0.22f, 1.0f, 0.36f, 1.0f) }
        AnimatedContent(
            targetState = article,
            contentKey = { it.id },
            transitionSpec = {
                (slideInVertically(
                    animationSpec = tween(260, easing = pageEasing),
                    initialOffsetY = { it / 7 }
                ) + fadeIn(tween(220)) togetherWith slideOutVertically(
                    animationSpec = tween(200, easing = pageEasing),
                    targetOffsetY = { -it / 8 }
                ) + fadeOut(tween(150))).using(SizeTransform(clip = true))
            },
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            label = "reader_article_page_glide"
        ) { currentArticle ->
            val articleScroll = rememberScrollState()
            val blocks = remember(currentArticle.id, currentArticle.activeHtml) {
                HtmlArticleParser.parseBlocks(currentArticle.activeHtml, currentArticle.articleUrl)
            }
            val dateHeader = remember(currentArticle.publishedEpochMs) {
                val fmt = DateTimeFormatter.ofPattern("EEEE, MMMM d, yyyy 'AT' HH:mm", Locale.US)
                Instant.ofEpochMilli(currentArticle.publishedEpochMs)
                    .atZone(ZoneId.systemDefault())
                    .format(fmt)
                    .uppercase(Locale.US)
            }

            SelectionContainer {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(articleScroll)
                        .padding(horizontal = 22.dp, vertical = 18.dp)
                ) {
                    // Uppercase tracked timestamp ("SATURDAY, SEPTEMBER 12, 2026 AT 00:28")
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

                    // Bold Editorial Headline
                    Text(
                        text = currentArticle.title,
                        style = headlineTextStyle
                    )
                    Spacer(modifier = Modifier.height(10.dp))

                    // Two-line uppercase muted byline (NO horizontal divider rule — pure Reeder airy gap)
                    if (currentArticle.author.isNotBlank()) {
                        Text(
                            text = currentArticle.author.uppercase(Locale.getDefault()),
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
                        text = currentArticle.feedTitle.uppercase(Locale.getDefault()),
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            letterSpacing = 0.3.sp
                        ),
                        color = palette.mutedInk
                    )

                Spacer(modifier = Modifier.height(28.dp))

                // Editorial Body Blocks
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

                Spacer(modifier = Modifier.height(32.dp))
                }
            }
        }
    }
}
