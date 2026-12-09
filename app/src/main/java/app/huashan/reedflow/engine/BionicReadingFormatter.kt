package app.huashan.reedflow.engine

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.BaselineShift
import androidx.compose.ui.unit.em
import androidx.compose.ui.text.style.TextDecoration
import kotlin.math.ceil

/**
 * Formats article paragraphs with:
 * 1. Underlined tappable inline links (`<a href="...">`) matching iOS Reeder 5,
 * 2. Bold and other inline styles (italic, code, strike, underline, highlight, super/subscript), and
 * 3. Optional English / Latin word-initial fixation bolding (Bionic Reading · BR),
 * while keeping Chinese / CJK characters clean and untouched.
 */
object BionicReadingFormatter {

    private val latinWordRegex = Regex("[A-Za-z][A-Za-z'’-]*")

    fun format(
        text: String,
        enabled: Boolean,
        links: List<InlineLinkRange> = emptyList(),
        linkColor: Color = Color.Unspecified,
        bold: List<InlineBoldRange> = emptyList(),
        styles: List<InlineStyleRange> = emptyList(),
        codeBackground: Color = Color(0x14000000),
        highlightBackground: Color = Color(0x66FFE58A)
    ): AnnotatedString {
        if (text.isEmpty()) return AnnotatedString("")
        if (!enabled && links.isEmpty() && bold.isEmpty() && styles.isEmpty()) return AnnotatedString(text)

        return buildAnnotatedString {
            append(text)
            for (range in bold) {
                val s = range.start.coerceIn(0, text.length)
                val e = range.end.coerceIn(s, text.length)
                if (e > s) addStyle(SpanStyle(fontWeight = FontWeight.Bold), s, e)
            }
            for (range in styles) {
                val s = range.start.coerceIn(0, text.length)
                val e = range.end.coerceIn(s, text.length)
                if (e > s) addStyle(spanFor(range.style, codeBackground, highlightBackground), s, e)
            }
            val codeRanges = styles.filter { it.style == InlineStyle.CODE }
            if (enabled) {
                for (match in latinWordRegex.findAll(text)) {
                    // Bionic Reading leaves inline code alone.
                    if (codeRanges.any { match.range.first < it.end && match.range.last >= it.start }) continue
                    val word = match.value
                    val lettersOnlyLen = word.count { it.isLetter() }
                    val boldCount = fixationLength(lettersOnlyLen).coerceAtMost(word.length)
                    if (boldCount > 0) {
                        addStyle(
                            style = SpanStyle(fontWeight = FontWeight.Bold),
                            start = match.range.first,
                            end = match.range.first + boldCount
                        )
                    }
                }
            }
            val linkSpanStyle = if (linkColor != Color.Unspecified) {
                SpanStyle(color = linkColor, textDecoration = TextDecoration.Underline)
            } else {
                SpanStyle(textDecoration = TextDecoration.Underline)
            }
            for (link in links) {
                val s = link.start.coerceIn(0, text.length)
                val e = link.end.coerceIn(s, text.length)
                if (e > s && link.url.isNotBlank()) {
                    addLink(
                        url = LinkAnnotation.Url(
                            url = link.url,
                            styles = TextLinkStyles(style = linkSpanStyle)
                        ),
                        start = s,
                        end = e
                    )
                }
            }
        }
    }

    private fun spanFor(style: InlineStyle, codeBackground: Color, highlightBackground: Color): SpanStyle =
        when (style) {
            InlineStyle.ITALIC -> SpanStyle(fontStyle = FontStyle.Italic)
            InlineStyle.CODE -> SpanStyle(
                fontFamily = FontFamily.Monospace,
                fontSize = 0.88.em,
                background = codeBackground
            )
            InlineStyle.STRIKE -> SpanStyle(textDecoration = TextDecoration.LineThrough)
            InlineStyle.UNDERLINE -> SpanStyle(textDecoration = TextDecoration.Underline)
            InlineStyle.HIGHLIGHT -> SpanStyle(background = highlightBackground)
            InlineStyle.SUPERSCRIPT -> SpanStyle(baselineShift = BaselineShift.Superscript, fontSize = 0.72.em)
            InlineStyle.SUBSCRIPT -> SpanStyle(baselineShift = BaselineShift.Subscript, fontSize = 0.72.em)
        }

    fun fixationLength(wordLength: Int): Int = when {
        wordLength <= 0 -> 0
        wordLength <= 3 -> 1
        wordLength == 4 -> 2
        else -> ceil(wordLength * 0.45).toInt().coerceAtLeast(2)
    }
}
