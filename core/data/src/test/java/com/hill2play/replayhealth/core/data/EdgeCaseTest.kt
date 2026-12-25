package com.hill2play.replayhealth.core.data

import com.hill2play.replayhealth.core.domain.RecommendationEngine
import com.hill2play.replayhealth.core.model.Day
import com.hill2play.replayhealth.core.model.DayTotal
import com.hill2play.replayhealth.core.model.Source
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

/** 실데이터에서 생기는 예외 상황: 진행 중인 오늘, 기록 시작 이전 달, 2월 29일. */
class EdgeCaseTest {
    /** [recorded] 날짜에만 기록(하루 1,000보)이 있는 가짜 저장소. */
    private class FakeRepo(private val today: LocalDate, recorded: List<String>) : HealthRepository {
        private val days = recorded.map(LocalDate::parse).toSet()
        override val source = Source.SAMSUNG_HEALTH
        override fun today() = today
        override suspend fun getDay(date: LocalDate): Day? =
            if (date in days) Day(date, List(24) { if (it == 12) 1000 else 0 }, 1.0, source) else null
        override suspend fun getMonth(month: YearMonth): List<DayTotal> =
            days.filter { YearMonth.from(it) == month }.sorted().map { DayTotal(it, 1000) }
    }

    @Test fun `anniversary wins when it exists`() = runBlocking {
        val r = FakeRepo(LocalDate.parse("2026-12-25"), listOf("2025-12-25", "2026-12-24")).recommend()
        assertEquals(RecommendationEngine.ANNIVERSARY, r.reason)
        assertEquals(LocalDate.parse("2025-12-25"), r.day?.date)
    }

    @Test fun `fallback never recommends today (still in progress)`() = runBlocking {
        val r = FakeRepo(LocalDate.parse("2026-12-25"), listOf("2026-12-20", "2026-12-25")).recommend()
        assertEquals(RecommendationEngine.FALLBACK, r.reason)
        assertEquals(LocalDate.parse("2026-12-20"), r.day?.date)
    }

    @Test fun `fallback looks into earlier month when this month has only today`() = runBlocking {
        val r = FakeRepo(LocalDate.parse("2026-12-01"), listOf("2026-11-28", "2026-12-01")).recommend()
        assertEquals(LocalDate.parse("2026-11-28"), r.day?.date)
    }

    @Test fun `feb 29 falls back like the web app`() = runBlocking {
        val r = FakeRepo(LocalDate.parse("2028-02-29"), listOf("2027-02-28", "2028-02-27")).recommend()
        assertEquals(RecommendationEngine.FALLBACK, r.reason)
        assertEquals(LocalDate.parse("2028-02-27"), r.day?.date)
    }

    @Test fun `no records at all gives no recommendation`() = runBlocking {
        val r = FakeRepo(LocalDate.parse("2026-12-25"), emptyList()).recommend()
        assertNull(r.day)
    }

    @Test fun `nearest month searches forward from before the first record`() = runBlocking {
        val repo = FakeRepo(LocalDate.parse("2026-12-25"), listOf("2022-05-23"))
        assertEquals(YearMonth.parse("2022-05"), repo.nearestMonthWithRecords(YearMonth.parse("2021-12")))
    }

    @Test fun `nearest month prefers the past on a tie and never goes past this month`() = runBlocking {
        val repo = FakeRepo(LocalDate.parse("2026-12-25"), listOf("2026-10-01", "2026-12-01"))
        assertEquals(YearMonth.parse("2026-10"), repo.nearestMonthWithRecords(YearMonth.parse("2026-11")))
        assertNull(FakeRepo(LocalDate.parse("2026-12-25"), listOf("2027-01-05")).nearestMonthWithRecords(YearMonth.parse("2026-12"), maxMonths = 3))
    }
}
