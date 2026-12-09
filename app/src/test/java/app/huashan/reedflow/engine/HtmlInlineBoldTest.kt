package app.huashan.reedflow.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HtmlInlineBoldTest {

    private fun ArticleBlock.Paragraph.boldTexts() = bold.map { text.substring(it.start, it.end).trim() }

    @Test
    fun `strong and b in a paragraph become bold ranges`() {
        val block = HtmlArticleParser.parseBlocks(
            "<p>Plain <strong>bold words</strong> and <b class=\"x\">中文加粗</b>.</p>"
        ).single() as ArticleBlock.Paragraph
        assertEquals("Plain bold words and 中文加粗.", block.text)
        assertEquals(listOf("bold words", "中文加粗"), block.boldTexts())
    }

    @Test
    fun `bold around a link keeps both ranges on the same words`() {
        val block = HtmlArticleParser.parseBlocks(
            "<p>See <strong><a href=\"https://example.com/docs\">the docs</a></strong> now.</p>"
        ).single() as ArticleBlock.Paragraph
        assertEquals("See the docs now.", block.text)
        assertEquals(listOf("the docs"), block.boldTexts())
        val link = block.links.single()
        assertEquals("the docs", block.text.substring(link.start, link.end))
        assertEquals("https://example.com/docs", link.url)
    }

    @Test
    fun `list items and quotes get bold too, and removed tags leave no double spaces`() {
        val blocks = HtmlArticleParser.parseBlocks(
            "<ul><li><strong>作者背景</strong>：黄叔</li></ul><blockquote>a <b> b </b> c</blockquote>"
        )
        val item = blocks[0] as ArticleBlock.ListItem
        assertEquals("作者背景：黄叔", item.text)
        assertEquals("作者背景", item.text.substring(item.bold.single().start, item.bold.single().end))
        val quote = blocks[1] as ArticleBlock.PullQuote
        assertEquals("a b c", quote.text)
        assertEquals("b", quote.text.substring(quote.bold.single().start, quote.bold.single().end).trim())
    }

    @Test
    fun `br blockquote and unclosed b are handled`() {
        val plain = HtmlArticleParser.parseBlocks("<p>line one<br>line two</p>").single() as ArticleBlock.Paragraph
        assertTrue(plain.bold.isEmpty())
        assertEquals("line one\nline two", plain.text)

        val open = HtmlArticleParser.parseBlocks("<p>start <b>never closed</p>").single() as ArticleBlock.Paragraph
        assertEquals("start never closed", open.text)
        assertEquals(listOf("never closed"), open.boldTexts())
    }
}
