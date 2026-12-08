package app.huashan.reedflow.engine

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import kotlin.math.ceil

/**
 * Formats English / Latin words with word-initial fixation bolding (Bionic Reading · BR)
 * while keeping Chinese / CJK characters clean and untouched.
 */
object BionicReadingFormatter {

    private val latinWordRegex = Regex("[A-Za-z][A-Za-z'’-]*")

    fun format(text: String, enabled: Boolean): AnnotatedString {
        if (!enabled || text.isEmpty()) return AnnotatedString(text)

        return buildAnnotatedString {
            append(text)
            for (match in latinWordRegex.findAll(text)) {
                val word = match.value
                val lettersOnlyLen = word.count { it.isLetter() }
                val boldCount = fixationLength(lettersOnlyLen).coerceAtMost(word.length)
                if (boldCount > 0) {
                    addStyle(
                        style = SpanStyle(fontWeight = FontWeight.SemiBold),
                        start = match.range.first,
                        end = match.range.first + boldCount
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
