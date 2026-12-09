package app.huashan.reedflow.ui.theme

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReaderFontChoiceTest {

    @Test
    fun `the main font never resolves to an English-only font`() {
        ReaderFontChoice.latinChoices.forEach { latin ->
            assertEquals(ReaderFontChoice.SOURCE_HAN_SANS, ReaderFontChoice.fromId(latin.id))
        }
        assertEquals(ReaderFontChoice.SOURCE_HAN_SANS, ReaderFontChoice.fromId("smiley"))
        assertEquals(ReaderFontChoice.SOURCE_HAN_SANS, ReaderFontChoice.fromId("neoxihei"))
        assertEquals(ReaderFontChoice.SOURCE_HAN_SANS, ReaderFontChoice.fromId(null))
        assertEquals(ReaderFontChoice.LXGW_WENKAI, ReaderFontChoice.fromId("wenkai"))
        assertTrue(ReaderFontChoice.SOURCE_HAN_SANS.isBuiltIn)
        assertTrue(!ReaderFontChoice.LXGW_WENKAI.isBuiltIn)
    }

    @Test
    fun `the English font is unset for unknown or Chinese ids`() {
        assertNull(ReaderFontChoice.latinFromId(null))
        assertNull(ReaderFontChoice.latinFromId("nope"))
        ReaderFontChoice.chineseChoices.forEach { assertNull(ReaderFontChoice.latinFromId(it.id)) }
        assertEquals(ReaderFontChoice.LITERATA, ReaderFontChoice.latinFromId("literata"))
    }

    @Test
    fun `every downloadable font is pinned and checksummed`() {
        val ids = ReaderFontChoice.entries.map { it.id }
        assertEquals(ids.size, ids.toSet().size)
        ReaderFontChoice.entries.filter { it.downloadUrl != null }.forEach { choice ->
            val url = assertNotNullAndGet(choice.downloadUrl, choice)
            assertTrue("$choice must be https", url.startsWith("https://"))
            assertTrue("$choice must use a fixed revision", !url.contains("/main/") && !url.contains("/latest/"))
            assertTrue("$choice needs a sha256", choice.sha256?.matches(Regex("[0-9a-f]{64}")) == true)
            assertNotNull(choice.fileName)
        }
        ReaderFontChoice.entries.filter { it.githubAsset != null }.forEach { choice ->
            assertTrue(choice.githubAsset!!.sha256.matches(Regex("[0-9a-f]{64}")))
        }
    }

    @Test
    fun `official sites never become selected catalog fonts`() {
        val choice = ReaderFontChoice.MISANS
        assertNotNull(choice.officialDownloadPage)
        assertNull(choice.downloadUrl)
        assertTrue(!choice.isBuiltIn)
        assertEquals(ReaderFontChoice.SOURCE_HAN_SANS, ReaderFontChoice.fromId(choice.id))
        assertTrue(ReaderFontChoice.entries.none { it.id == "smiley" || it.id == "alibabapuhuiti" })
    }

    private fun assertNotNullAndGet(value: String?, choice: ReaderFontChoice): String {
        assertNotNull("$choice has no download URL", value)
        return value!!
    }
}
