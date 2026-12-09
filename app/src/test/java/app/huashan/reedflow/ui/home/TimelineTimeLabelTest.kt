package app.huashan.reedflow.ui.home

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

class TimelineTimeLabelTest {
    private val zone = ZoneId.of("Asia/Shanghai")
    private val now = ZonedDateTime.of(2026, 12, 10, 7, 20, 0, 0, zone)

    private fun at(year: Int, month: Int, day: Int, hour: Int, minute: Int) =
        ZonedDateTime.of(year, month, day, hour, minute, 0, 0, zone).toInstant().toEpochMilli()

    @Test
    fun todayShowsOnlyTheTime() {
        assertEquals("06:05", timelineTimeLabel(at(2026, 12, 10, 6, 5), now))
    }

    @Test
    fun earlierDaysThisYearShowTheDateAndTime() {
        assertEquals("Dec 9 23:59", timelineTimeLabel(at(2026, 12, 9, 23, 59), now))
        assertEquals("Dec 5 21:00", timelineTimeLabel(at(2026, 12, 5, 21, 0), now))
    }

    @Test
    fun earlierYearsShowTheFullDate() {
        assertEquals("Dec 5, 2025", timelineTimeLabel(at(2025, 12, 5, 21, 0), now))
    }
}
