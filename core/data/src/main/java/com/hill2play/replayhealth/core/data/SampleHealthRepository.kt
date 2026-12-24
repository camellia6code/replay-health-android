package com.hill2play.replayhealth.core.data

import com.hill2play.replayhealth.core.domain.DayStats
import com.hill2play.replayhealth.core.model.Day
import com.hill2play.replayhealth.core.model.DayTotal
import com.hill2play.replayhealth.core.model.SampleData
import com.hill2play.replayhealth.core.model.Source
import java.time.LocalDate
import java.time.YearMonth

/** 웹앱 샘플 4일을 돌려주는 저장소. 에뮬레이터·데모 모드·테스트용. */
class SampleHealthRepository(private val days: List<Day> = SampleData.days) : HealthRepository {
    override val source = Source.SAMPLE
    override fun today(): LocalDate = SampleData.referenceToday
    override suspend fun getDay(date: LocalDate): Day? = days.firstOrNull { it.date == date }
    override suspend fun getMonth(month: YearMonth): List<DayTotal> =
        days.filter { YearMonth.from(it.date) == month }
            .map { DayTotal(it.date, DayStats.total(it.hours)) }
            .sortedBy { it.date }
}
