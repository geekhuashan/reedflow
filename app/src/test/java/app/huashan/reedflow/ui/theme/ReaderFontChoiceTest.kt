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
            assertEquals(ReaderFontChoice.LXGW_WENKAI, ReaderFontChoice.fromId(latin.id))
        }
        assertEquals(ReaderFontChoice.SMILEY_SANS, ReaderFontChoice.fromId("smiley"))
        assertEquals(ReaderFontChoice.LXGW_WENKAI, ReaderFontChoice.fromId("neoxihei"))
        assertEquals(ReaderFontChoice.LXGW_WENKAI, ReaderFontChoice.fromId(null))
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
        ReaderFontChoice.latinChoices.forEach { choice ->
            val url = assertNotNullAndGet(choice.downloadUrl, choice)
            assertTrue("$choice must be https", url.startsWith("https://"))
            assertTrue("$choice must be pinned to a commit", Regex("/[0-9a-f]{40}/").containsMatchIn(url))
            assertTrue("$choice needs a sha256", choice.sha256?.matches(Regex("[0-9a-f]{64}")) == true)
            assertTrue(choice.variableWeight)
            assertNotNull(choice.fileName)
        }
        ReaderFontChoice.entries.filter { it.githubAsset != null }.forEach { choice ->
            assertTrue(choice.githubAsset!!.sha256.matches(Regex("[0-9a-f]{64}")))
        }
    }

    private fun assertNotNullAndGet(value: String?, choice: ReaderFontChoice): String {
        assertNotNull("$choice has no download URL", value)
        return value!!
    }
}
