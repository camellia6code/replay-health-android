package com.hill2play.replayhealth.core.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Duration
import java.time.LocalDate
import java.time.YearMonth

class OverviewMathTest {
    private fun d(s: String) = LocalDate.parse(s)

    @Test
    fun monthlyDays_fillsEmptyMonthsAndCountsDistinctDays() {
        val months = OverviewMath.monthlyDays(listOf(d("2025-11-30"), d("2025-11-30"), d("2025-11-01"), d("2026-02-03")))
        assertEquals(
            listOf(
                MonthCount(YearMonth.of(2025, 11), 2),
                MonthCount(YearMonth.of(2025, 12), 0),
                MonthCount(YearMonth.of(2026, 1), 0),
                MonthCount(YearMonth.of(2026, 2), 1),
            ),
            months,
        )
    }

    @Test
    fun overview_emptyIsNull_andRangeIsMinMax() {
        assertNull(OverviewMath.overview(emptyList(), emptyList()))
        val o = OverviewMath.overview(listOf(d("2024-03-05"), d("2022-05-23"), d("2024-03-05")), emptyList())!!
        assertEquals(d("2022-05-23"), o.first)
        assertEquals(d("2024-03-05"), o.last)
        assertEquals(2, o.days)
    }

    @Test
    fun recent_includesTodayAnd29DaysBefore() {
        val today = d("2026-12-25")
        val daily = listOf(d("2026-11-25") to 1, d("2026-11-26") to 2, d("2026-12-25") to 3)
        assertEquals(listOf(2, 3), OverviewMath.recent(daily, today).map { it.second })
    }

    @Test
    fun duration_text() {
        assertEquals("45분", OverviewMath.duration(Duration.ofMinutes(45)))
        assertEquals("2시간", OverviewMath.duration(Duration.ofMinutes(120)))
        assertEquals("1시간 5분", OverviewMath.duration(Duration.ofMinutes(65)))
    }

    @Test
    fun metrics_encodeDecode_dropsUnknownAndFallsBackToDefault() {
        val list = listOf(HealthMetric.SLEEP, HealthMetric.STEPS)
        assertEquals(list, HealthMetric.decode(HealthMetric.encode(list)))
        assertEquals(listOf(HealthMetric.STEPS), HealthMetric.decode("OLD_TYPE,STEPS,STEPS"))
        assertEquals(HealthMetric.DEFAULT, HealthMetric.decode(""))
        assertEquals(HealthMetric.DEFAULT, HealthMetric.decode(null))
    }

    @Test
    fun move_upDownAndEdges() {
        val l = HealthMetric.DEFAULT
        assertEquals(listOf(HealthMetric.ACTIVITY, HealthMetric.STEPS) + l.drop(2), OverviewMath.move(l, HealthMetric.ACTIVITY, -1))
        assertEquals(l, OverviewMath.move(l, HealthMetric.STEPS, -1))
        assertEquals(l, OverviewMath.move(l, l.last(), +1))
        assertEquals(l, OverviewMath.move(l, HealthMetric.SLEEP, +1))
    }
}
