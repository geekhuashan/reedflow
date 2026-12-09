package app.huashan.reedflow.sync

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

class ReadLaterOutboxTest {
    private val day = 24L * 60 * 60 * 1000
    private val now = 100 * day

    private fun send(target: String, url: String, queuedAt: Long = now, attempts: Int = 0) =
        ReadLaterSend(target, url, "Title of $url", articleId = 7, queuedAtMs = queuedAt, attempts = attempts)

    @Test
    fun encodeDecodeRoundTripKeepsEveryField() {
        val items = listOf(
            ReadLaterSend("instapaper", "https://example.com/a?x=1&y=2", "He said \"hi\" & left · 中文", 42, 123L, 3),
            send(READWISE_TARGET, "https://example.com/b")
        )
        assertEquals(items, ReadLaterQueue.decode(ReadLaterQueue.encode(items)))
    }

    @Test
    fun decodeSkipsBrokenEntriesAndGarbage() {
        val text = """[{"target":"raindrop","url":"https://ok.example/1","title":"t","articleId":1,"queuedAt":5,"attempts":0},
            {"target":"","url":"https://no-target.example"},{"target":"raindrop","url":"javascript:alert(1)"},"x"]"""
        assertEquals(listOf("https://ok.example/1"), ReadLaterQueue.decode(text).map { it.url })
        assertTrue(ReadLaterQueue.decode("not json").isEmpty())
        assertTrue(ReadLaterQueue.decode(null).isEmpty())
    }

    @Test
    fun upsertKeepsOneEntryPerDestinationAndArticle() {
        val old = send("instapaper", "https://e.com/1", queuedAt = now - day, attempts = 2)
        val other = send("raindrop", "https://e.com/1")
        val again = send("instapaper", "https://e.com/1").copy(title = "New title")
        val result = ReadLaterQueue.upsert(listOf(old), listOf(again, other))
        assertEquals(2, result.size)
        val instapaper = result.first { it.target == "instapaper" }
        assertEquals(now - day, instapaper.queuedAtMs)
        assertEquals(2, instapaper.attempts)
        assertEquals("New title", instapaper.title)
    }

    @Test
    fun onlyNetworkErrorsAndBusyServersAreRetried() {
        assertTrue(ReadLaterQueue.isRetryable(UnknownHostException("no network")))
        assertTrue(ReadLaterQueue.isRetryable(SocketTimeoutException()))
        assertTrue(ReadLaterQueue.isRetryable(ReadLaterHttpException(503, "HTTP 503")))
        assertTrue(ReadLaterQueue.isRetryable(ReadLaterHttpException(429, "HTTP 429")))
        assertFalse(ReadLaterQueue.isRetryable(ReadLaterHttpException(401, "the token is not valid")))
        assertFalse(ReadLaterQueue.isRetryable(ReadLaterHttpException(400, "rejected")))
        assertFalse(ReadLaterQueue.isRetryable(IllegalStateException("token is not set")))
    }

    @Test
    fun processSortsEachSendIntoTheRightOutcome() = runTest {
        val tried = mutableListOf<String>()
        val items = listOf(
            send("instapaper", "https://e.com/ok"),
            send("raindrop", "https://e.com/offline-1"),
            send("raindrop", "https://e.com/offline-2"),
            send("wallabag", "https://e.com/bad-login"),
            send("custom", "https://e.com/turned-off"),
            send("readwise", "https://e.com/old", queuedAt = now - 15 * day)
        )
        val results = ReadLaterQueue.process(items, now) { item ->
            tried += item.url
            when (item.target) {
                "raindrop", "readwise" -> throw UnknownHostException("Unable to resolve host")
                "wallabag" -> throw ReadLaterHttpException(401, "wrong client ID, secret, username or password")
                "custom" -> throw ReadLaterTargetOff()
            }
        }.associate { it.first.url to it.second }

        assertEquals(ReadLaterOutcome.Sent, results["https://e.com/ok"])
        assertTrue(results["https://e.com/offline-1"] is ReadLaterOutcome.Waiting)
        assertTrue(results["https://e.com/offline-2"] is ReadLaterOutcome.Waiting)
        assertFalse("after a network error the rest of that service waits untried", "https://e.com/offline-2" in tried)
        assertEquals(
            ReadLaterOutcome.Failed("wrong client ID, secret, username or password"),
            results["https://e.com/bad-login"]
        )
        assertEquals(ReadLaterOutcome.Dropped, results["https://e.com/turned-off"])
        assertTrue((results["https://e.com/old"] as ReadLaterOutcome.Failed).message.startsWith("gave up after 14 days"))
    }

    @Test
    fun remainingKeepsWaitingAndUntriedSendsOnly() {
        val sent = send("instapaper", "https://e.com/1")
        val waiting = send("raindrop", "https://e.com/2", attempts = 1)
        val failed = send("wallabag", "https://e.com/3")
        val untried = send("custom", "https://e.com/other-article")
        val left = ReadLaterQueue.remaining(
            listOf(sent, waiting, failed, untried),
            listOf(
                sent to ReadLaterOutcome.Sent,
                waiting to ReadLaterOutcome.Waiting("offline"),
                failed to ReadLaterOutcome.Failed("HTTP 400")
            )
        )
        assertEquals(listOf(waiting.copy(attempts = 2), untried), left)
    }

    @Test
    fun webUrlCheck() {
        assertTrue(isWebUrl(" https://e.com "))
        assertFalse(isWebUrl(""))
        assertFalse(isWebUrl("ftp://e.com"))
        assertFalse(IOException::class.java.isAssignableFrom(ReadLaterHttpException::class.java))
    }
}
