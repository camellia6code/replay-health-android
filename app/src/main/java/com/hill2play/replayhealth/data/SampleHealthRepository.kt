package com.hill2play.replayhealth.data

import com.hill2play.replayhealth.domain.DayStats
import com.hill2play.replayhealth.model.Day
import com.hill2play.replayhealth.model.DayTotal
import com.hill2play.replayhealth.model.Source
import java.time.LocalDate
import java.time.YearMonth

/** 웹앱 `lib/health.ts`의 샘플 4일을 그대로 옮긴 저장소. 에뮬레이터·데모 모드·테스트용. */
object SampleData {
    val referenceHours: List<Int?> = listOf(
        82, 20, 5, 0, 12, 32, 118, 320, 490, 380, 210, 348, 850, 1260, 2060, 1640,
        620, 430, 980, 1430, 580, 360, 180, 75,
    )

    private fun jsRound(x: Double): Int = Math.floor(x + 0.5).toInt()

    val days: List<Day> = listOf(
        Day(LocalDate.parse("2025-09-06"), referenceHours, 9.1, Source.SAMPLE),
        Day(
            LocalDate.parse("2025-09-12"),
            referenceHours.mapIndexed { i, v -> if (i == 10 || i == 11) null else jsRound(v!! * 0.63) },
            null, Source.SAMPLE,
        ),
        Day(
            LocalDate.parse("2025-09-21"),
            referenceHours.mapIndexed { i, v -> jsRound(v!! * (if (i < 12) 1.8 else 0.52)) },
            5.2, Source.SAMPLE,
        ),
        Day(LocalDate.parse("2025-08-28"), referenceHours.map { jsRound(it!! * 0.4) }, 3.6, Source.SAMPLE),
    )

    /** 웹앱의 Figma 검토용 고정 기준일. */
    val referenceToday: LocalDate = LocalDate.parse("2026-09-06")
}

class SampleHealthRepository(private val days: List<Day> = SampleData.days) : HealthRepository {
    override val source = Source.SAMPLE
    override fun today(): LocalDate = SampleData.referenceToday
    override suspend fun getDay(date: LocalDate): Day? = days.firstOrNull { it.date == date }
    override suspend fun getMonth(month: YearMonth): List<DayTotal> =
        days.filter { YearMonth.from(it.date) == month }
            .map { DayTotal(it.date, DayStats.total(it.hours)) }
            .sortedBy { it.date }
}
