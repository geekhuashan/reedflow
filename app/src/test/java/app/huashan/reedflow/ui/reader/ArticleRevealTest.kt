package app.huashan.reedflow.ui.reader

import app.huashan.reedflow.engine.ArticleBlock
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ArticleRevealTest {

    private fun paragraph(chars: Int) = ArticleBlock.Paragraph("字".repeat(chars))

    @Test
    fun firstSliceStopsAtTheBudget() {
        val blocks = List(40) { paragraph(980) } // 1,000 each with the per-block allowance
        assertEquals(5, revealEnd(blocks, 0, FIRST_REVEAL_CHARS))
    }

    @Test
    fun aBlockLargerThanTheBudgetStillGoesOnScreen() {
        val blocks = listOf(paragraph(50_000), paragraph(10))
        assertEquals(1, revealEnd(blocks, 0, NEXT_REVEAL_CHARS))
        assertEquals(2, revealEnd(blocks, 1, NEXT_REVEAL_CHARS))
    }

    @Test
    fun slicesCoverEveryBlockOnceAndInOrder() {
        val blocks = (0 until 1_100).map { i ->
            when (i % 7) {
                0 -> ArticleBlock.Image("https://example.com/$i.jpg", "")
                1 -> ArticleBlock.Heading("Section $i", 2)
                2 -> ArticleBlock.Divider
                else -> paragraph(300 + i)
            }
        }
        var end = revealEnd(blocks, 0, FIRST_REVEAL_CHARS)
        var slices = 1
        while (end < blocks.size) {
            val next = revealEnd(blocks, end, NEXT_REVEAL_CHARS)
            assertTrue("each slice moves on", next > end)
            end = next
            slices++
        }
        assertEquals(blocks.size, end)
        assertTrue("long article is split into many slices", slices > 50)
    }

    @Test
    fun emptyArticleRevealsNothing() {
        assertEquals(0, revealEnd(emptyList(), 0, FIRST_REVEAL_CHARS))
    }
}
