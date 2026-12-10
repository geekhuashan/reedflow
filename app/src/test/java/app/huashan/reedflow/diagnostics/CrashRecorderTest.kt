package app.huashan.reedflow.diagnostics

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CrashRecorderTest {
    @Test
    fun appendsEntriesInOrder() {
        val one = CrashRecorder.appendTrimmed("", "first", 1000)
        val two = CrashRecorder.appendTrimmed(one, "second", 1000)
        assertEquals("first${CrashRecorder.ENTRY_SEPARATOR}second", two)
        assertEquals(2, CrashRecorder.countEntries(two))
    }

    @Test
    fun dropsOldestEntriesToFit() {
        var text = ""
        for (i in 1..10) text = CrashRecorder.appendTrimmed(text, "entry-$i-" + "x".repeat(40), 200)
        assertTrue(text.length <= 200)
        assertTrue(text.endsWith("entry-10-" + "x".repeat(40)))
        assertFalse(text.contains("entry-1-"))
    }

    @Test
    fun keepsNewestEntryEvenWhenOversized() {
        val text = CrashRecorder.appendTrimmed("old", "y".repeat(500), 100)
        assertEquals(100, text.length)
        assertFalse(text.contains("old"))
        assertEquals(0, CrashRecorder.countEntries(""))
    }
}
