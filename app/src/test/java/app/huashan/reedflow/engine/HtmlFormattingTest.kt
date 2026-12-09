package app.huashan.reedflow.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HtmlFormattingTest {

    private fun paragraph(html: String) = HtmlArticleParser.parseBlocks(html).single() as ArticleBlock.Paragraph

    private fun ArticleBlock.Paragraph.styled(style: InlineStyle) =
        styles.filter { it.style == style }.map { text.substring(it.start, it.end) }

    @Test
    fun `inline style tags become style ranges`() {
        val p = paragraph(
            "<p><em>Italic</em>, <i>i</i>, <cite>Book</cite>, <code>val x</code>, <kbd>Ctrl</kbd>, " +
                "<del>old</del>, <s>gone</s>, <u>under</u>, <mark>hot</mark>, E=mc<sup>2</sup>, H<sub>2</sub>O</p>"
        )
        assertEquals("Italic, i, Book, val x, Ctrl, old, gone, under, hot, E=mc2, H2O", p.text)
        assertEquals(listOf("Italic", "i", "Book"), p.styled(InlineStyle.ITALIC))
        assertEquals(listOf("val x", "Ctrl"), p.styled(InlineStyle.CODE))
        assertEquals(listOf("old", "gone"), p.styled(InlineStyle.STRIKE))
        assertEquals(listOf("under"), p.styled(InlineStyle.UNDERLINE))
        assertEquals(listOf("hot"), p.styled(InlineStyle.HIGHLIGHT))
        assertEquals(listOf("2"), p.styled(InlineStyle.SUPERSCRIPT))
        assertEquals(listOf("2"), p.styled(InlineStyle.SUBSCRIPT))
    }

    @Test
    fun `look-alike tags are not mistaken for styles`() {
        val p = paragraph(
            "<p><span>span</span> <small>small</small> <section>sec</section> <i class=\"icon\"></i>" +
                "<strong>strong</strong> <sup><a href=\"https://example.com/n1\">1</a></sup></p>"
        )
        assertEquals("span small sec strong 1", p.text)
        assertEquals(listOf("1"), p.styled(InlineStyle.SUPERSCRIPT))
        assertEquals("strong", p.text.substring(p.bold.single().start, p.bold.single().end))
        assertEquals("1", p.text.substring(p.links.single().start, p.links.single().end))
    }

    @Test
    fun `ordered lists are numbered and nested lists keep their items`() {
        val blocks = HtmlArticleParser.parseBlocks(
            "<ol start=\"3\"><li>three</li><li>four<ul><li>inner a</li><li>inner b</li></ul></li><li value=\"9\">nine</li></ol>" +
                "<ul><li>dot<li>no close tag</ul>"
        ).map { it as ArticleBlock.ListItem }
        assertEquals(
            listOf("3." to "three", "4." to "four", "◦" to "inner a", "◦" to "inner b", "9." to "nine", "•" to "dot", "•" to "no close tag"),
            blocks.map { it.bullet to it.text }
        )
        assertEquals(listOf(0, 0, 1, 1, 0, 0, 0), blocks.map { it.level })
    }

    @Test
    fun `data tables become table blocks and layout tables keep their paragraphs`() {
        val table = HtmlArticleParser.parseBlocks(
            "<table><thead><tr><th>型号</th><th>Price</th></tr></thead>" +
                "<tbody><tr><td>A1</td><td><b>\$9</b></td></tr><tr><td>B2</td><td>\$12</td></tr></tbody></table>"
        ).single() as ArticleBlock.Table
        assertEquals(listOf(listOf("型号", "Price"), listOf("A1", "\$9"), listOf("B2", "\$12")), table.rows)
        assertEquals(1, table.headerRows)

        val layout = HtmlArticleParser.parseBlocks(
            "<table><tr><td><p>First paragraph.</p></td><td><p>Second paragraph.</p></td></tr></table>"
        )
        assertEquals(listOf("First paragraph.", "Second paragraph."), layout.map { (it as ArticleBlock.Paragraph).text })

        val oneColumn = HtmlArticleParser.parseBlocks("<table><tr><td>Only cell text</td></tr></table>")
        assertEquals("Only cell text", (oneColumn.single() as ArticleBlock.Paragraph).text)
    }

    @Test
    fun `figure captions and definition lists are kept`() {
        val blocks = HtmlArticleParser.parseBlocks(
            "<figure><img src=\"https://example.com/a.png\" alt=\"a\"><figcaption>A caption</figcaption></figure>" +
                "<dl><dt>Term</dt><dd>Definition</dd></dl>"
        )
        assertTrue(blocks[0] is ArticleBlock.Image)
        val caption = blocks[1] as ArticleBlock.Paragraph
        assertEquals(listOf("A caption"), caption.styled(InlineStyle.ITALIC))
        val term = blocks[2] as ArticleBlock.Paragraph
        assertEquals("Term", term.text.substring(term.bold.single().start, term.bold.single().end))
        assertEquals("Definition", (blocks[3] as ArticleBlock.Paragraph).text)
    }

    @Test
    fun `named and numeric entities decode once`() {
        assertEquals(
            "© café → ½ 😀 &lt; “q” — a b",
            HtmlArticleParser.decodeEntities("&copy; caf&eacute; &rarr; &frac12; &#x1F600; &amp;lt; &ldquo;q&rdquo; &mdash; a&nbsp;b")
        )
        assertEquals("&unknown; & alone", HtmlArticleParser.decodeEntities("&unknown; & alone"))
    }

    @Test
    fun `source line wraps are spaces but br stays a line break`() {
        assertEquals(
            "This is a long sentence that wraps in the source.",
            paragraph("<p>This is a long\nsentence that wraps\n  in the source.</p>").text
        )
        assertEquals("第一行接着第二行", paragraph("<p>第一行接着\n第二行</p>").text)
        val withLink = paragraph("<p>See <a href=\"https://example.com\">this</a><br>next line</p>")
        assertEquals("See this\nnext line", withLink.text)
        assertEquals("this", withLink.text.substring(withLink.links.single().start, withLink.links.single().end))
    }

    @Test
    fun `plain-text summaries and Markdown paragraphs keep their newlines`() {
        val summary = HtmlArticleParser.parseBlocks("<!--rw-summary--><p>第一段。\n\n第二段。</p>")
        assertEquals("第一段。\n\n第二段。", (summary.single() as ArticleBlock.Paragraph).text)

        val markdown = HtmlArticleParser.parseBlocks("<p>## 标题\n- 第一条\n- 第二条</p>")
        assertEquals(
            listOf(ArticleBlock.Heading("标题", 2), ArticleBlock.ListItem("第一条"), ArticleBlock.ListItem("第二条")),
            markdown
        )
    }

    @Test
    fun `Markdown italic, strike and code become styles`() {
        val r = MarkdownBlocks.inline("*斜体* and _italic_, ~~删除~~, `code`, snake_case_name, 2*3*4")
        assertEquals("斜体 and italic, 删除, code, snake_case_name, 2*3*4", r.text)
        fun styled(style: InlineStyle) = r.styles.filter { it.style == style }.map { r.text.substring(it.start, it.end) }
        assertEquals(listOf("斜体", "italic"), styled(InlineStyle.ITALIC))
        assertEquals(listOf("删除"), styled(InlineStyle.STRIKE))
        assertEquals(listOf("code"), styled(InlineStyle.CODE))
    }
}
