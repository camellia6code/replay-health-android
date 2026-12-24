package com.hill2play.replayhealth.core.domain

import com.hill2play.replayhealth.core.model.Day
import java.text.NumberFormat
import java.time.LocalDate
import java.time.YearMonth
import java.util.Locale

/** 웹앱 `lib/health.ts`의 계산 함수들을 그대로 옮긴 것. 테스트도 웹앱과 같은 기대값을 쓴다. */
object DayStats {

    data class Peak(val hour: Int, val steps: Int)

    /** null(기록 없음)은 빼고 더한다. */
    fun total(hours: List<Int?>): Int = hours.sumOf { it ?: 0 }

    /** 가장 많이 걸은 시간. 동점이면 이른 시간, 전부 null이면 null. */
    fun peak(hours: List<Int?>): Peak? {
        var best: Peak? = null
        hours.forEachIndexed { h, v ->
            if (v != null && (best == null || v > best!!.steps)) best = Peak(h, v)
        }
        return best
    }

    fun hasMissing(day: Day): Boolean = day.hours.any { it == null }

    private val numberFormat: NumberFormat = NumberFormat.getIntegerInstance(Locale.KOREA)

    fun number(n: Int): String = numberFormat.format(n)

    fun distance(km: Double): String =
        if (km == Math.floor(km)) "${km.toInt()}km" else "${"%.1f".format(Locale.US, km)}km"

    private val weekdays = listOf("월요일", "화요일", "수요일", "목요일", "금요일", "토요일", "일요일")

    /** "2025년 9월 6일 토요일" */
    fun dateLabel(date: LocalDate): String =
        "${date.year}년 ${date.monthValue}월 ${date.dayOfMonth}일 ${weekdays[date.dayOfWeek.value - 1]}"

    /** "2025.09.06" */
    fun dotted(date: LocalDate): String =
        "%04d.%02d.%02d".format(date.year, date.monthValue, date.dayOfMonth)

    fun summary(day: Day): String {
        val p = peak(day.hours)
        val prefix = if (hasMissing(day)) "확인된 기록으로 " else ""
        val second = if (p != null) "가장 활발했던 시간은 ${p.hour}시부터 ${p.hour + 1}시까지." else "시간별 기록이 없어요."
        return "$prefix${number(total(day.hours))}보를 걸었던 하루.\n$second"
    }

    fun monthDates(month: YearMonth): List<LocalDate> =
        (1..month.lengthOfMonth()).map { month.atDay(it) }

    fun shiftMonth(month: YearMonth, offset: Long): YearMonth = month.plusMonths(offset)

    /** 리플레이 화면에서 선택한 시간의 멘트 (웹앱과 같은 4가지). */
    fun hourMessage(day: Day, hour: Int): String {
        val v = day.hours[hour]
        return when {
            v == null -> "이 시간의 걸음수를 확인할 수 없어요."
            peak(day.hours)?.hour == hour -> "하루 중 가장 많이 걸은 시간이네요. 어디에 갔던 날이었을까요?"
            v == 0 -> "기록된 걸음수가 0보예요."
            else -> "${hour}시에도 걸음이 남아 있네요."
        }
    }

    /**
     * 홈 카드 제목. 웹앱은 "많이 걸었던\n어느 토요일"로 고정되어 있어,
     * 걸음 구간 + 요일 규칙으로 만든다.
     */
    fun homeTitle(day: Day): String {
        val steps = total(day.hours)
        val feel = when {
            steps >= 15000 -> "유난히 많이 걸었던"
            steps >= 10000 -> "많이 걸었던"
            steps >= 5000 -> "부지런히 움직였던"
            steps > 0 -> "느긋하게 보냈던"
            else -> "조용했던"
        }
        return "$feel\n어느 ${weekdays[day.date.dayOfWeek.value - 1]}"
    }
}

/** 웹앱 `recommendation(today)`. */
object RecommendationEngine {
    data class Recommendation(val day: Day?, val reason: String)

    const val ANNIVERSARY = "1년 전 오늘"
    const val FALLBACK = "기록이 남아 있는 하루"

    /**
     * 1년 전 같은 날이 있으면 그날, 없으면 가장 최근 기록일.
     * 웹앱은 문자열로 연도만 빼서 2월 29일의 1년 전이 존재하지 않으면 대체로 넘어간다.
     * 여기서도 같은 동작: 2월 29일 → 1년 전 2월 29일이 없으니 대체.
     */
    fun anniversaryOf(today: LocalDate): LocalDate? =
        if (today.monthValue == 2 && today.dayOfMonth == 29) null else today.minusYears(1)

    fun recommend(today: LocalDate, list: List<Day>): Recommendation {
        val target = anniversaryOf(today)
        val exact = target?.let { t -> list.firstOrNull { it.date == t } }
        return Recommendation(
            day = exact ?: list.maxByOrNull { it.date },
            reason = if (exact != null) ANNIVERSARY else FALLBACK,
        )
    }
}
