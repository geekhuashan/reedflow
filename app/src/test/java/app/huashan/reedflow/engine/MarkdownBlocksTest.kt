package app.huashan.reedflow.engine

import org.junit.Assert.assertEquals
import org.junit.Test

class MarkdownBlocksTest {

    // The Readwise summary from the 2026-12-09 screenshot, as the app stores it before the full
    // document is downloaded.
    private val summary = """
        ### 概述
        《AI 编程蓝皮书》由AI产品黄叔发布，旨在帮助零基础的学习者入门AI编程，并且完全免费。

        ### 摘要
        《AI 编程蓝皮书》是一部专为想要学习AI编程的初学者而编写的书籍，内容包括：

        - **作者背景**：黄叔在过去两个月里，专注于AI编程的学习和开发。
        - **内容结构**：整本书约5万字，采用循序渐进的方式。

        书籍的发布旨在推广 [AI 编程](https://example.com/ai) 的知识。
    """.trimIndent()

    @Test
    fun `readwise markdown summary becomes headings, bold list items and links`() {
        val blocks = HtmlArticleParser.parseBlocks("<!--rw-summary--><p>$summary</p>")
        assertEquals(
            listOf(
                ArticleBlock.Heading("概述", 3),
                ArticleBlock.Paragraph("《AI 编程蓝皮书》由AI产品黄叔发布，旨在帮助零基础的学习者入门AI编程，并且完全免费。"),
                ArticleBlock.Heading("摘要", 3),
                ArticleBlock.Paragraph("《AI 编程蓝皮书》是一部专为想要学习AI编程的初学者而编写的书籍，内容包括："),
                ArticleBlock.ListItem(
                    "作者背景：黄叔在过去两个月里，专注于AI编程的学习和开发。",
                    bold = listOf(InlineBoldRange(0, 4))
                ),
                ArticleBlock.ListItem(
                    "内容结构：整本书约5万字，采用循序渐进的方式。",
                    bold = listOf(InlineBoldRange(0, 4))
                ),
                ArticleBlock.Paragraph(
                    "书籍的发布旨在推广 AI 编程 的知识。",
                    links = listOf(InlineLinkRange(10, 15, "https://example.com/ai"))
                )
            ),
            blocks
        )
    }

    @Test
    fun `one markdown line per html paragraph, ordered lists, quotes and rules`() {
        val blocks = HtmlArticleParser.parseBlocks(
            "<p>## 要点</p><p>1. 第一条</p><p>2) **第二条**加粗</p><p>&gt; 引用一\n&gt; 引用二</p><p>---</p>"
        )
        assertEquals(
            listOf(
                ArticleBlock.Heading("要点", 2),
                ArticleBlock.ListItem("第一条", bullet = "1."),
                ArticleBlock.ListItem("第二条加粗", bullet = "2.", bold = listOf(InlineBoldRange(0, 3))),
                ArticleBlock.PullQuote("引用一\n引用二"),
                ArticleBlock.Divider
            ),
            blocks
        )
    }

    @Test
    fun `ordinary html paragraphs are left alone`() {
        val html = "<p>Python's __init__ runs first; 2*3 = 6 and a - b is fine.</p><p>#hashtag is not a heading</p>"
        assertEquals(
            listOf(
                ArticleBlock.Paragraph("Python's __init__ runs first; 2*3 = 6 and a - b is fine."),
                ArticleBlock.Paragraph("#hashtag is not a heading")
            ),
            HtmlArticleParser.parseBlocks(html)
        )
    }

    @Test
    fun `list preview drops markdown markers`() {
        val preview = MarkdownBlocks.plainPreview(summary)
        assertEquals(true, preview.startsWith("概述 《AI 编程蓝皮书》由AI产品黄叔发布"))
        assertEquals(true, preview.contains("摘要 《AI 编程蓝皮书》是一部"))
        assertEquals(true, preview.contains("作者背景：黄叔"))
        assertEquals(false, preview.contains("#") || preview.contains("**") || preview.contains("]("))
        assertEquals("plain summary - stays", MarkdownBlocks.plainPreview("plain summary - stays"))
    }
}
