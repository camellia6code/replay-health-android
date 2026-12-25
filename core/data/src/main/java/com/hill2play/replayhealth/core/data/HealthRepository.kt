package com.hill2play.replayhealth.core.data

import com.hill2play.replayhealth.core.domain.RecommendationEngine
import com.hill2play.replayhealth.core.domain.RecommendationEngine.Recommendation
import com.hill2play.replayhealth.core.model.Day
import com.hill2play.replayhealth.core.model.DayTotal
import com.hill2play.replayhealth.core.model.Source
import java.time.LocalDate
import java.time.YearMonth

/**
 * 화면이 보는 유일한 데이터 창구. 웹앱의 `sampleProvider`를 실제 수집 모듈로 바꿀 수 있게 한 설계를 이어받는다.
 */
interface HealthRepository {
    val source: Source

    /** 홈 추천의 기준일. 샘플은 웹앱처럼 2026-09-06에 고정, 실데이터는 오늘. */
    fun today(): LocalDate

    /** 하루치 시간별 걸음과 거리. 기록이 전혀 없으면 null. */
    suspend fun getDay(date: LocalDate): Day?

    /** 한 달 중 기록이 있는 날의 일별 합계. */
    suspend fun getMonth(month: YearMonth): List<DayTotal>
}

/** 기록이 있는 가장 가까운 달 (기준 달부터 과거로 최대 [maxMonths]개월). */
/**
 * [from]에서 가장 가까운 기록 있는 달. 앞뒤를 번갈아 찾되(같은 거리면 과거 먼저) 이번 달 이후로는 가지 않는다.
 * 기록 시작 이전 달에서 찾아도 기록이 있는 첫 달로 돌아올 수 있다.
 */
suspend fun HealthRepository.nearestMonthWithRecords(from: YearMonth, maxMonths: Int = 36): YearMonth? {
    val latest = YearMonth.from(today())
    for (i in 0..maxMonths) {
        val back = from.minusMonths(i.toLong())
        if (!back.isAfter(latest) && getMonth(back).isNotEmpty()) return back
        if (i == 0) continue
        val forward = from.plusMonths(i.toLong())
        if (!forward.isAfter(latest) && getMonth(forward).isNotEmpty()) return forward
    }
    return null
}

suspend fun HealthRepository.recommend(): Recommendation {
    val today = today()
    RecommendationEngine.anniversaryOf(today)?.let { target ->
        getDay(target)?.let { return Recommendation(it, RecommendationEngine.ANNIVERSARY) }
    }
    val month = nearestMonthWithRecords(YearMonth.from(today)) ?: return Recommendation(null, RecommendationEngine.FALLBACK)
    // 오늘은 아직 진행 중인 하루라 추천하지 않는다. 이번 달에 오늘만 있으면 그 이전 달에서 찾는다.
    val latest = getMonth(month).filter { it.date.isBefore(today) }.maxByOrNull { it.date }
        ?: nearestMonthWithRecords(month.minusMonths(1))?.let { m -> getMonth(m).filter { it.date.isBefore(today) }.maxByOrNull { it.date } }
        ?: return Recommendation(null, RecommendationEngine.FALLBACK)
    return Recommendation(getDay(latest.date), RecommendationEngine.FALLBACK)
}
