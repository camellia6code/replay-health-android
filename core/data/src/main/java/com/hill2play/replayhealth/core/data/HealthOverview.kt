package com.hill2play.replayhealth.core.data

import android.app.Activity
import java.time.Duration
import java.time.LocalDate
import java.time.YearMonth

/** 편집 화면의 묶음. 순서가 화면 순서다. */
enum class MetricGroup(val label: String) { ACTIVITY("활동"), HEART("심장"), SLEEP("수면"), BODY("신체"), LIFE("식사·생활") }

/**
 * "내 건강 데이터"(설정)에서 보여 줄 수 있는 데이터 종류.
 * [DEFAULT] 5종을 기본으로 보여 주고, 사용자가 편집 화면에서 빼고 더하고 순서를 바꾼다.
 * 혈압·혈당 같은 측정값은 보여 주지 않고 기록 기간과 횟수만 보여 준다(웰니스 앱).
 */
enum class HealthMetric(val label: String, val group: MetricGroup) {
    STEPS("걸음", MetricGroup.ACTIVITY),
    ACTIVITY("활동 요약", MetricGroup.ACTIVITY),
    EXERCISE("운동", MetricGroup.ACTIVITY),
    FLOORS("오른 층수", MetricGroup.ACTIVITY),
    HEART_RATE("심박", MetricGroup.HEART),
    BLOOD_OXYGEN("혈중 산소", MetricGroup.HEART),
    SLEEP("수면", MetricGroup.SLEEP),
    BODY_COMPOSITION("체성분", MetricGroup.BODY),
    BLOOD_PRESSURE("혈압", MetricGroup.BODY),
    BLOOD_GLUCOSE("혈당", MetricGroup.BODY),
    BODY_TEMPERATURE("체온", MetricGroup.BODY),
    SKIN_TEMPERATURE("피부 온도", MetricGroup.BODY),
    WATER_INTAKE("물 섭취", MetricGroup.LIFE),
    NUTRITION("영양", MetricGroup.LIFE),
    ENERGY_SCORE("에너지 점수", MetricGroup.LIFE),
    ;

    companion object {
        /** 처음 보여 주는 5종과 순서. */
        val DEFAULT: List<HealthMetric> = listOf(STEPS, ACTIVITY, EXERCISE, HEART_RATE, FLOORS)

        /** 저장 문자열("STEPS,EXERCISE") → 목록. 모르는 이름은 버리고, 비면 기본값. */
        fun decode(s: String?): List<HealthMetric> {
            val list = s.orEmpty().split(',').mapNotNull { n -> entries.firstOrNull { it.name == n.trim() } }.distinct()
            return list.ifEmpty { DEFAULT }
        }

        fun encode(list: List<HealthMetric>): String = list.distinct().joinToString(",") { it.name }
    }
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
    /** 개요가 완전하지 않을 때 알려 줄 말 (기록이 너무 많아 일부만 센 경우 등). */
    val note: String? = null,
)

sealed interface OverviewResult {
    data class Ok(val overview: Overview) : OverviewResult
    data object NoData : OverviewResult
    data object NoPermission : OverviewResult
    data class Fail(val message: String) : OverviewResult
}

/** 데이터 종류별 개요. 구현(Samsung Health Data SDK)은 `app` 모듈. */
interface HealthOverviewSource {
    /** 읽기 권한이 있는 종류 (전체 중). Samsung Health에 연결되어 있지 않으면 null. */
    suspend fun granted(): Set<HealthMetric>?

    /** [metrics]의 읽기 권한을 요청한다. 허용된 종류(전체 중), 연결 전이면 null. */
    suspend fun request(activity: Activity, metrics: Set<HealthMetric>): Set<HealthMetric>?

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

    /** 목록에서 [m]을 한 칸 위(-1) 또는 아래(+1)로 옮긴다. 끝이면 그대로. */
    fun move(list: List<HealthMetric>, m: HealthMetric, by: Int): List<HealthMetric> {
        val i = list.indexOf(m)
        val j = i + by
        if (i < 0 || j !in list.indices) return list
        return list.toMutableList().apply { add(j, removeAt(i)) }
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
