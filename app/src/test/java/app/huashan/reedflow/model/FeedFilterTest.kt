package app.huashan.reedflow.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FeedFilterTest {

    @Test
    fun `filterBy returns expected articles for unread starred and all`() {
        val sample = SampleFeeds.initialArticles

        val unread = sample.filterBy(FeedFilter.UNREAD)
        assertEquals(2, unread.size)
        assertTrue(unread.all { it.isUnread })

        val starred = sample.filterBy(FeedFilter.STARRED)
        assertEquals(2, starred.size)
        assertTrue(starred.all { it.isStarred })

        val all = sample.filterBy(FeedFilter.ALL)
        assertEquals(3, all.size)
    }

    @Test
    fun `markRead and toggleStar update target article immutably`() {
        val updated = SampleFeeds.initialArticles
            .markRead("art-1")
            .toggleStar("art-2")

        val first = updated.first { it.id == "art-1" }
        val second = updated.first { it.id == "art-2" }

        assertFalse(first.isUnread)
        assertTrue(second.isStarred)
    }
}
