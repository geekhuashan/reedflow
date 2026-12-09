package app.huashan.reedflow.sync

import app.huashan.reedflow.model.PendingSyncOperation.MARK_READ
import app.huashan.reedflow.model.PendingSyncOperation.MARK_UNREAD
import app.huashan.reedflow.model.PendingSyncOperation.STAR
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class ReadwiseDocumentUpdateTest {

    private fun update(vararg ops: app.huashan.reedflow.model.PendingSyncOperation, queue: String, archiveFeed: Boolean = false) =
        ReadwiseSyncClient.buildDocumentUpdate(ops.toList(), queue, archiveFeed)

    @Test
    fun `reading a library document archives it`() {
        for (queue in listOf("Inbox", "Later", "Shortlist")) {
            val p = update(MARK_READ, queue = queue)!!
            assertEquals("archive", p.getString("location"))
            assertEquals(true, p.getBoolean("seen"))
        }
    }

    @Test
    fun `marking an archived library document unread puts it back in a queue`() {
        assertEquals("new", update(MARK_UNREAD, queue = "Archive")!!.getString("location"))
        assertEquals("later", update(MARK_UNREAD, queue = "Later")!!.getString("location"))
        assertEquals(false, update(MARK_UNREAD, queue = "Archive")!!.getBoolean("seen"))
    }

    @Test
    fun `read then unread before the push leaves the document where it was`() {
        val p = update(MARK_READ, MARK_UNREAD, queue = "Later")!!
        assertFalse(p.has("location"))
        assertEquals(false, p.getBoolean("seen"))
    }

    @Test
    fun `feed stream documents are only marked seen unless archiving is enabled`() {
        val seenOnly = update(MARK_READ, queue = "Feed")!!
        assertFalse(seenOnly.has("location"))
        assertEquals(true, seenOnly.getBoolean("seen"))

        assertEquals("archive", update(MARK_READ, queue = "Feed", archiveFeed = true)!!.getString("location"))
        assertEquals("feed", update(MARK_UNREAD, queue = "Feed", archiveFeed = true)!!.getString("location"))
        assertFalse(update(MARK_UNREAD, queue = "Feed")!!.has("location"))
    }

    @Test
    fun `later actions win and empty batches send nothing`() {
        assertEquals("shortlist", update(MARK_READ, STAR, queue = "Inbox")!!.getString("location"))
        assertEquals("archive", update(STAR, MARK_READ, queue = "Inbox")!!.getString("location"))
        assertNull(update(queue = "Inbox"))
    }
}
