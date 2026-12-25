package com.hill2play.replayhealth.core.data

import android.app.Activity
import java.time.Duration
import java.time.LocalDate
import java.time.YearMonth

/**
 * "내 건강 데이터"(설정)에서 보여 주는 데이터 종류. 순서가 화면 순서다.
 * v1.1은 이 5종 고정. 사용자가 고르는 편집 화면은 다음 버전에서.
 */
enum class HealthMetric(val label: String) {
    STEPS("걸음"),
    ACTIVITY("활동 요약"),
    EXERCISE("운동"),
    HEART_RATE("심박"),
    FLOORS("오른 층수"),
}

/** 한 달에 기록이 있는 날 수. */
data class MonthCount(val month: YearMonth, val days: Int)

/** 한 종류의 기록 개요. [recent]는 (항목, 값) 줄. */
data class Overview(
    val first: LocalDate,
    val last: LocalDate,
    val days: Int,
    val months: List<MonthCount>,
    val recent: List<Pair<String, String>>,
)

sealed interface OverviewResult {
    data class Ok(val overview: Overview) : OverviewResult
    data object NoData : OverviewResult
    data object NoPermission : OverviewResult
    data class Fail(val message: String) : OverviewResult
}

/** 데이터 종류별 개요. 구현(Samsung Health Data SDK)은 `app` 모듈. */
interface HealthOverviewSource {
    /** 읽기 권한이 있는 종류. Samsung Health에 연결되어 있지 않으면 null. */
    suspend fun granted(): Set<HealthMetric>?

    /** 5종의 읽기 권한을 요청한다. 허용된 종류, 연결 전이면 null. */
    suspend fun request(activity: Activity): Set<HealthMetric>?

    suspend fun overview(metric: HealthMetric): OverviewResult
}

/** 개요 계산 (SDK와 무관한 부분, 단위 테스트 대상). */
object OverviewMath {
    /** 첫 기록 달부터 마지막 기록 달까지, 기록이 없는 달은 0으로 채운다. */
    fun monthlyDays(dates: Collection<LocalDate>): List<MonthCount> {
        if (dates.isEmpty()) return emptyList()
        val counts = dates.toSet().groupingBy { YearMonth.from(it) }.eachCount()
        val first = counts.keys.min()
        val last = counts.keys.max()
        return generateSequence(first) { it.plusMonths(1) }
            .takeWhile { it <= last }
            .map { MonthCount(it, counts[it] ?: 0) }
            .toList()
    }

    /** 오늘을 포함한 최근 [n]일. */
    fun <T> recent(daily: List<Pair<LocalDate, T>>, today: LocalDate, n: Long = 30): List<Pair<LocalDate, T>> {
        val from = today.minusDays(n - 1)
        return daily.filter { it.first in from..today }
    }

    fun overview(dates: List<LocalDate>, recent: List<Pair<String, String>>): Overview? {
        if (dates.isEmpty()) return null
        return Overview(dates.min(), dates.max(), dates.toSet().size, monthlyDays(dates), recent)
    }

    fun duration(d: Duration): String {
        val m = d.toMinutes()
        return when {
            m < 60 -> "${m}분"
            m % 60 == 0L -> "${m / 60}시간"
            else -> "${m / 60}시간 ${m % 60}분"
        }
    }

    fun monthDay(d: LocalDate) = "${d.monthValue}월 ${d.dayOfMonth}일"
    fun date(d: LocalDate) = "%d.%02d.%02d".format(d.year, d.monthValue, d.dayOfMonth)
}
