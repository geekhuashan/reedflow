package app.huashan.reedflow.ui.reader

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import app.huashan.reedflow.ui.components.FeedFaviconBadge
import app.huashan.reedflow.ui.components.FullWidthRemoteImage
import app.huashan.reedflow.ui.components.MonochromeChevronDownGlyph
import app.huashan.reedflow.ui.components.MonochromeCloseGlyph
import app.huashan.reedflow.ui.components.MonochromeExternalWebGlyph
import app.huashan.reedflow.ui.components.MonochromeLinesGlyph
import app.huashan.reedflow.ui.components.MonochromeRingGlyph
import app.huashan.reedflow.ui.components.MonochromeShareGlyph
import app.huashan.reedflow.ui.components.MonochromeStarGlyph
import app.huashan.reedflow.ui.theme.AppearanceMode
import app.huashan.reedflow.ui.theme.FontDownloadStatus
import app.huashan.reedflow.ui.theme.LocalReedFlowPalette
import app.huashan.reedflow.ui.theme.ReaderFontChoice
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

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
    BackHandler(onBack = onClose)
    val palette = LocalReedFlowPalette.current
    val context = LocalContext.current
    var showTypographyBar by rememberSaveable { mutableStateOf(false) }
    val scrollState = rememberScrollState()

    LaunchedEffect(article.id) {
        scrollState.scrollTo(0)
    }

    val blocks = remember(article.id, article.activeHtml) {
        HtmlArticleParser.parseBlocks(article.activeHtml, article.articleUrl)
    }

    val dateHeader = remember(article.publishedEpochMs, article.fullContentHtml) {
        val fmt = DateTimeFormatter.ofPattern("EEEE, MMMM d, yyyy 'AT' h:mm a", Locale.US)
        val base = Instant.ofEpochMilli(article.publishedEpochMs)
            .atZone(ZoneId.systemDefault())
            .format(fmt)
            .uppercase(Locale.US)
        if (!article.fullContentHtml.isNullOrBlank()) "$base · FULL-TEXT EXTRACTED" else base
    }

    val bodyTextStyle = TextStyle(
        fontFamily = readerFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = preferences.readerFontSizeSp.sp,
        lineHeight = (preferences.readerFontSizeSp * 1.82f).sp,
        letterSpacing = 0.25.sp,
        color = palette.bodyInk
    )

    val headlineTextStyle = TextStyle(
        fontFamily = readerFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = (preferences.readerFontSizeSp + 6.5f).sp,
        lineHeight = ((preferences.readerFontSizeSp + 6.5f) * 1.36f).sp,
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
                // Minimal Top Monochrome Toolbar matching Reeder 5: ×  |  Aa  ○  ☆  BR  ≡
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
                            .size(38.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(onClick = onClose),
                        contentAlignment = Alignment.Center
                    ) {
                        MonochromeCloseGlyph(
                            tint = palette.primaryInk,
                            size = 19.dp
                        )
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        // Aa Typography Strip Toggle
                        Box(
                            modifier = Modifier
                                .height(34.dp)
                                .clip(RoundedCornerShape(7.dp))
                                .background(if (showTypographyBar) palette.elevatedBg else Color.Transparent)
                                .clickable { showTypographyBar = !showTypographyBar }
                                .padding(horizontal = 9.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "Aa",
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = palette.primaryInk
                            )
                        }

                        // 1. ○ Unread Toggle
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(RoundedCornerShape(7.dp))
                                .clickable(onClick = onToggleRead),
                            contentAlignment = Alignment.Center
                        ) {
                            MonochromeRingGlyph(
                                filled = article.isUnread,
                                tint = palette.primaryInk,
                                size = 18.dp
                            )
                        }

                        // 2. ☆ Star Toggle
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(RoundedCornerShape(7.dp))
                                .clickable(onClick = onToggleStar),
                            contentAlignment = Alignment.Center
                        ) {
                            MonochromeStarGlyph(
                                filled = article.isStarred,
                                tint = palette.primaryInk,
                                size = 19.dp
                            )
                        }

                        // 3. BR Bionic Reading Toggle (borderless Reeder-style glyph; subtle pill when active)
                        val brOn = preferences.bionicReadingEnabled
                        Box(
                            modifier = Modifier
                                .height(34.dp)
                                .clip(RoundedCornerShape(7.dp))
                                .background(if (brOn) palette.elevatedBg else Color.Transparent)
                                .clickable(onClick = onToggleBionicReading)
                                .padding(horizontal = 9.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "BR",
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (brOn) palette.primaryInk else palette.secondaryInk,
                                letterSpacing = 0.5.sp
                            )
                        }

                        // 4. ≡ Full-Text Readability / Miniflux fetch-content Toggle
                        val fullTextActive = !article.fullContentHtml.isNullOrBlank()
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(RoundedCornerShape(7.dp))
                                .background(if (fullTextActive) palette.elevatedBg else Color.Transparent)
                                .clickable(onClick = onToggleFullText),
                            contentAlignment = Alignment.Center
                        ) {
                            if (isExtractingFullText) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 1.7.dp,
                                    color = palette.primaryInk
                                )
                            } else {
                                MonochromeLinesGlyph(
                                    tint = palette.primaryInk,
                                    size = 18.dp
                                )
                            }
                        }
                    }
                }

                // Collapsible Flat Monochrome Typography & Open-Source CJK Font Selector Strip
                AnimatedVisibility(visible = showTypographyBar) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(palette.timelineBg)
                    ) {
                        HorizontalDivider(thickness = 0.5.dp, color = palette.hairline)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .padding(horizontal = 16.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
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
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(if (selected) palette.elevatedBg else Color.Transparent)
                                            .clickable { onSelectFont(choice) }
                                            .padding(horizontal = 11.dp, vertical = 6.dp)
                                    ) {
                                        Text(
                                            text = label,
                                            fontSize = 14.sp,
                                            fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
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
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(palette.elevatedBg)
                                        .clickable { onStepFontSize(-1f) }
                                        .padding(horizontal = 10.dp, vertical = 5.dp)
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
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(palette.elevatedBg)
                                        .clickable { onStepFontSize(1f) }
                                        .padding(horizontal = 10.dp, vertical = 5.dp)
                                ) {
                                    Text("A+", fontSize = 14.sp, fontWeight = FontWeight.Medium, color = palette.primaryInk)
                                }
                            }
                        }

                        // Quick Theme Row (Light / Dark / Pure OLED)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 16.dp, end = 16.dp, bottom = 10.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            listOf(
                                AppearanceMode.SYSTEM,
                                AppearanceMode.LIGHT,
                                AppearanceMode.MATTE_DARK,
                                AppearanceMode.PURE_OLED
                            ).forEach { mode ->
                                val active = preferences.appearanceMode == mode
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(if (active) palette.elevatedBg else Color.Transparent)
                                        .clickable { onSelectAppearance(mode) }
                                        .padding(horizontal = 10.dp, vertical = 5.dp)
                                ) {
                                    Text(
                                        text = mode.label,
                                        fontSize = 13.sp,
                                        fontWeight = if (active) FontWeight.Medium else FontWeight.Normal,
                                        color = if (active) palette.primaryInk else palette.mutedInk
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
                        .height(50.dp)
                        .padding(horizontal = 20.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .clip(RoundedCornerShape(7.dp))
                            .clickable(enabled = article.articleUrl.isNotBlank()) {
                                runCatching {
                                    context.startActivity(
                                        Intent(Intent.ACTION_VIEW, Uri.parse(article.articleUrl))
                                    )
                                }
                            }
                            .padding(horizontal = 8.dp, vertical = 6.dp)
                    ) {
                        MonochromeExternalWebGlyph(
                            tint = palette.secondaryInk,
                            size = 18.dp
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Web",
                            style = MaterialTheme.typography.labelMedium,
                            color = palette.secondaryInk
                        )
                    }

                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(enabled = hasNextArticle, onClick = onNextArticle),
                        contentAlignment = Alignment.Center
                    ) {
                        MonochromeChevronDownGlyph(
                            tint = if (hasNextArticle) palette.primaryInk else palette.hairline,
                            size = 20.dp
                        )
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .clip(RoundedCornerShape(7.dp))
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
                            }
                            .padding(horizontal = 8.dp, vertical = 6.dp)
                    ) {
                        MonochromeShareGlyph(
                            tint = palette.secondaryInk,
                            size = 18.dp
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Share",
                            style = MaterialTheme.typography.labelMedium,
                            color = palette.secondaryInk
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        SelectionContainer {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .verticalScroll(scrollState)
                    .padding(horizontal = 22.dp, vertical = 14.dp)
            ) {
                // Uppercase tracked timestamp
                Text(
                    text = dateHeader,
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.mutedInk
                )
                Spacer(modifier = Modifier.height(10.dp))

                // Main Article Headline (default LXGW WenKai)
                Text(
                    text = article.title,
                    style = headlineTextStyle
                )
                Spacer(modifier = Modifier.height(10.dp))

                // Two-line subtle muted byline (Author + Feed Icon & Source)
                if (article.author.isNotBlank()) {
                    Text(
                        text = article.author,
                        style = MaterialTheme.typography.labelMedium.copy(fontSize = 14.5.sp),
                        color = palette.secondaryInk
                    )
                    Spacer(modifier = Modifier.height(3.dp))
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    FeedFaviconBadge(
                        title = article.feedTitle,
                        iconUrl = article.feedIconUrl,
                        loader = bitmapLoader,
                        size = 17.dp
                    )
                    Spacer(modifier = Modifier.width(7.dp))
                    Text(
                        text = "${article.feedTitle} · ${article.readingMinutes} min read",
                        style = MaterialTheme.typography.labelMedium.copy(fontSize = 14.sp),
                        color = palette.mutedInk
                    )
                }

                Spacer(modifier = Modifier.height(18.dp))
                HorizontalDivider(thickness = 0.5.dp, color = palette.hairline)
                Spacer(modifier = Modifier.height(20.dp))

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
                                    fontSize = (preferences.readerFontSizeSp + 2.5f).sp,
                                    lineHeight = ((preferences.readerFontSizeSp + 2.5f) * 1.45f).sp,
                                    color = palette.primaryInk
                                )
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                        }
                        is ArticleBlock.Paragraph -> {
                            Text(
                                text = BionicReadingFormatter.format(
                                    block.text,
                                    preferences.bionicReadingEnabled
                                ),
                                style = bodyTextStyle
                            )
                            Spacer(modifier = Modifier.height(18.dp))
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
                                        block.text,
                                        preferences.bionicReadingEnabled
                                    ),
                                    style = bodyTextStyle.copy(color = palette.secondaryInk)
                                )
                            }
                            Spacer(modifier = Modifier.height(18.dp))
                        }
                        is ArticleBlock.ListItem -> {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(bottom = 10.dp)
                            ) {
                                Text(
                                    text = "${block.bullet} ",
                                    style = bodyTextStyle.copy(color = palette.mutedInk)
                                )
                                Text(
                                    text = BionicReadingFormatter.format(
                                        block.text,
                                        preferences.bionicReadingEnabled
                                    ),
                                    style = bodyTextStyle
                                )
                            }
                        }
                        is ArticleBlock.CodeBlock -> {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(5.dp))
                                    .background(palette.timelineBg)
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
                            Spacer(modifier = Modifier.height(18.dp))
                        }
                        is ArticleBlock.Image -> {
                            FullWidthRemoteImage(
                                imageUrl = block.url,
                                altText = block.alt,
                                loader = bitmapLoader
                            )
                            Spacer(modifier = Modifier.height(18.dp))
                        }
                        ArticleBlock.Divider -> {
                            HorizontalDivider(
                                modifier = Modifier.padding(vertical = 14.dp),
                                thickness = 0.5.dp,
                                color = palette.hairline
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(28.dp))
            }
        }
    }
}
