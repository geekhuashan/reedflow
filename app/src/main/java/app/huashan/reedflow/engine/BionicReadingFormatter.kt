package app.huashan.reedflow.engine

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import kotlin.math.ceil

/**
 * Formats article paragraphs with:
 * 1. Underlined tappable inline links (`<a href="...">`) matching iOS Reeder 5, and
 * 2. Optional English / Latin word-initial fixation bolding (Bionic Reading · BR),
 * while keeping Chinese / CJK characters clean and untouched.
 */
object BionicReadingFormatter {

    private val latinWordRegex = Regex("[A-Za-z][A-Za-z'’-]*")

    fun format(
        text: String,
        enabled: Boolean,
        links: List<InlineLinkRange> = emptyList()
    ): AnnotatedString {
        if (text.isEmpty()) return AnnotatedString("")
        if (!enabled && links.isEmpty()) return AnnotatedString(text)

        return buildAnnotatedString {
            append(text)
            if (enabled) {
                for (match in latinWordRegex.findAll(text)) {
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
            for (link in links) {
                val s = link.start.coerceIn(0, text.length)
                val e = link.end.coerceIn(s, text.length)
                if (e > s && link.url.isNotBlank()) {
                    addLink(
                        url = LinkAnnotation.Url(
                            url = link.url,
                            styles = TextLinkStyles(
                                style = SpanStyle(textDecoration = TextDecoration.Underline)
                            )
                        ),
                        start = s,
                        end = e
                    )
                }
            }
        }
    }

    fun fixationLength(wordLength: Int): Int = when {
        wordLength <= 0 -> 0
        wordLength <= 3 -> 1
        wordLength == 4 -> 2
        else -> ceil(wordLength * 0.45).toInt().coerceAtLeast(2)
    }
}
