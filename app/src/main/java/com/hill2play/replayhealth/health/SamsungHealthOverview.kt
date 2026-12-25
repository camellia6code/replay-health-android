package com.hill2play.replayhealth.health

import android.app.Activity
import com.hill2play.replayhealth.core.data.HealthMetric
import com.hill2play.replayhealth.core.data.HealthOverviewSource
import com.hill2play.replayhealth.core.data.OverviewMath
import com.hill2play.replayhealth.core.data.OverviewResult
import com.samsung.android.sdk.health.data.HealthDataStore
import com.samsung.android.sdk.health.data.data.AggregateOperation
import com.samsung.android.sdk.health.data.error.HealthDataException
import com.samsung.android.sdk.health.data.permission.AccessType
import com.samsung.android.sdk.health.data.permission.Permission
import com.samsung.android.sdk.health.data.request.AggregateRequest
import com.samsung.android.sdk.health.data.request.DataType
import com.samsung.android.sdk.health.data.request.DataTypes
import com.samsung.android.sdk.health.data.request.LocalDateFilter
import com.samsung.android.sdk.health.data.request.LocalDateGroup
import com.samsung.android.sdk.health.data.request.LocalDateGroupUnit
import com.samsung.android.sdk.health.data.request.LocalTimeFilter
import com.samsung.android.sdk.health.data.request.LocalTimeGroup
import com.samsung.android.sdk.health.data.request.LocalTimeGroupUnit
import com.samsung.android.sdk.health.data.request.Ordering
import java.time.Duration
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.roundToInt

/**
 * "내 건강 데이터" 화면의 데이터. 5종 모두 일별 집계로만 읽는다(원본 기록은 읽지 않는다).
 * 결과는 화면에만 쓰고 저장하지 않는다.
 */
@Singleton
class SamsungHealthOverview @Inject constructor(private val source: SamsungHealthSource) : HealthOverviewSource {
    private val zone = ZoneId.systemDefault()

    override suspend fun granted(): Set<HealthMetric>? {
        val store = source.connectedStore() ?: return null
        val granted = SdkLog.call("내 건강 데이터: getGrantedPermissions(5종)", { s: Set<*> -> "허용 ${s.size}" }) {
            store.getGrantedPermissions(PERMISSIONS.values.toSet())
        }
        return PERMISSIONS.filterValues { it in granted }.keys
    }

    override suspend fun request(activity: Activity): Set<HealthMetric>? {
        val store = source.connectedStore() ?: return null
        val granted = SdkLog.call("내 건강 데이터: requestPermissions(5종)", { s: Set<*> -> "허용 ${s.size}" }) {
            store.requestPermissions(PERMISSIONS.values.toSet(), activity)
        }
        source.refresh()
        return PERMISSIONS.filterValues { it in granted }.keys
    }

    override suspend fun overview(metric: HealthMetric): OverviewResult {
        val store = source.connectedStore() ?: return OverviewResult.Fail("Samsung Health에 연결되어 있지 않아요.")
        return try {
            SdkLog.call("내 건강 데이터: ${metric.label}", { r: OverviewResult -> r::class.simpleName ?: "" }) {
                Reader(store, LocalDate.now()).read(metric)
            }
        } catch (e: HealthDataException) {
            OverviewResult.Fail("코드 ${e.errorCode} ${e.errorMessage ?: ""}".trim())
        } catch (e: Exception) {
            OverviewResult.Fail(e.message ?: e.javaClass.simpleName)
        }
    }

    private inner class Reader(private val store: HealthDataStore, private val today: LocalDate) {
        private val timeRange = LocalTimeFilter.of(HealthInventory.SINCE.atStartOfDay(), today.plusDays(1).atStartOfDay())
        private val dateRange = LocalDateFilter.of(HealthInventory.SINCE, today.plusDays(1))

        suspend fun read(metric: HealthMetric): OverviewResult {
            val (dates, recent) = when (metric) {
                HealthMetric.STEPS -> steps()
                HealthMetric.ACTIVITY -> activity()
                HealthMetric.EXERCISE -> exercise()
                HealthMetric.HEART_RATE -> heartRate()
                HealthMetric.FLOORS -> floors()
            }
            return OverviewMath.overview(dates, recent)?.let { OverviewResult.Ok(it) } ?: OverviewResult.NoData
        }

        private fun noRecent(r: List<*>) = if (r.isEmpty()) listOf("최근 30일" to "기록 없음") else null

        private suspend fun steps(): Pair<List<LocalDate>, List<Pair<String, String>>> {
            val all = byTime(DataType.StepsType.TOTAL).filter { it.second > 0 }
            val r = OverviewMath.recent(all, today)
            val best = all.maxByOrNull { it.second }
            val lines = noRecent(r) ?: listOf(
                "최근 30일 기록일" to "${r.size}일",
                "하루 평균" to "%,d보".format(r.map { it.second }.average().roundToInt()),
            )
            return all.map { it.first } to (lines + listOfNotNull(best?.let { "가장 많이 걸은 날" to "${OverviewMath.date(it.first)} · %,d보".format(it.second) }))
        }

        private suspend fun activity(): Pair<List<LocalDate>, List<Pair<String, String>>> {
            val time = byTime(DataType.ActivitySummaryType.TOTAL_ACTIVE_TIME).filter { !it.second.isZero && !it.second.isNegative }
            val dist = byTime(DataType.ActivitySummaryType.TOTAL_DISTANCE).filter { it.second > 0f }
            val rt = OverviewMath.recent(time, today)
            val rd = OverviewMath.recent(dist, today)
            val dates = (time.map { it.first } + dist.map { it.first }).distinct()
            val lines = noRecent(rt + rd) ?: listOfNotNull(
                rt.takeIf { it.isNotEmpty() }?.let { "하루 평균 활동 시간" to OverviewMath.duration(Duration.ofSeconds(it.map { p -> p.second.seconds }.average().toLong())) },
                rd.takeIf { it.isNotEmpty() }?.let { "하루 평균 이동 거리" to "%.1f km".format(it.map { p -> p.second }.average() / 1000) },
            )
            return dates to lines
        }

        private suspend fun exercise(): Pair<List<LocalDate>, List<Pair<String, String>>> {
            val all = byDate(DataType.ExerciseType.TOTAL_DURATION).filter { !it.second.isZero && !it.second.isNegative }
            val r = OverviewMath.recent(all, today)
            val total = r.fold(Duration.ZERO) { acc, p -> acc.plus(p.second) }
            val lines = noRecent(r) ?: listOf(
                "최근 30일 운동한 날" to "${r.size}일",
                "최근 30일 운동 시간" to OverviewMath.duration(total),
            )
            return all.map { it.first } to lines
        }

        private suspend fun heartRate(): Pair<List<LocalDate>, List<Pair<String, String>>> {
            val min = byDate(DataType.HeartRateType.MIN).filter { it.second > 0f }
            val max = byDate(DataType.HeartRateType.MAX).filter { it.second > 0f }
            val rMin = OverviewMath.recent(min, today)
            val rMax = OverviewMath.recent(max, today)
            val lines = noRecent(rMin) ?: listOfNotNull(
                "최근 30일 측정한 날" to "${rMin.size}일",
                rMax.maxOfOrNull { it.second }?.let { hi ->
                    "최근 30일 범위" to "${rMin.minOf { it.second }.roundToInt()} ~ ${hi.roundToInt()} bpm"
                },
            )
            return min.map { it.first } to lines
        }

        private suspend fun floors(): Pair<List<LocalDate>, List<Pair<String, String>>> {
            val all = byTime(DataType.FloorsClimbedType.TOTAL).filter { it.second > 0f }
            val r = OverviewMath.recent(all, today)
            val best = all.maxByOrNull { it.second }
            val lines = noRecent(r) ?: listOf(
                "최근 30일 기록일" to "${r.size}일",
                "하루 평균" to "%.0f층".format(r.map { it.second }.average()),
            )
            return all.map { it.first } to (lines + listOfNotNull(best?.let { "가장 많이 오른 날" to "${OverviewMath.date(it.first)} · %.0f층".format(it.second) }))
        }

        /** 시각 기준 일별 집계 (걸음·활동 요약·오른 층수). 값이 없는 날은 빠진다. */
        private suspend fun <T : Any> byTime(op: AggregateOperation<T, AggregateRequest.LocalTimeBuilder<T>>): List<Pair<LocalDate, T>> {
            val out = mutableListOf<Pair<LocalDate, T>>()
            var token: String? = null
            var pages = 0
            do {
                val b = op.requestBuilder
                    .setLocalTimeFilterWithGroup(timeRange, LocalTimeGroup.of(LocalTimeGroupUnit.DAILY, 1))
                    .setOrdering(Ordering.ASC)
                token?.let { b.setPageToken(it) }
                val res = store.aggregateData(b.build())
                res.dataList.forEach { p -> p.value?.let { out += p.startTime.atZone(zone).toLocalDate() to it } }
                token = res.pageToken
            } while (!token.isNullOrEmpty() && ++pages < MAX_PAGES)
            return out
        }

        /** 날짜 기준 일별 집계 (운동·심박). */
        private suspend fun <T : Any> byDate(op: AggregateOperation<T, AggregateRequest.LocalDateBuilder<T>>): List<Pair<LocalDate, T>> {
            val out = mutableListOf<Pair<LocalDate, T>>()
            var token: String? = null
            var pages = 0
            do {
                val b = op.requestBuilder
                    .setLocalDateFilterWithGroup(dateRange, LocalDateGroup.of(LocalDateGroupUnit.DAILY, 1))
                    .setOrdering(Ordering.ASC)
                token?.let { b.setPageToken(it) }
                val res = store.aggregateData(b.build())
                res.dataList.forEach { p -> p.value?.let { out += p.startTime.atZone(zone).toLocalDate() to it } }
                token = res.pageToken
            } while (!token.isNullOrEmpty() && ++pages < MAX_PAGES)
            return out
        }
    }

    private companion object {
        const val MAX_PAGES = 40
        val PERMISSIONS: Map<HealthMetric, Permission> = mapOf(
            HealthMetric.STEPS to Permission.of(DataTypes.STEPS, AccessType.READ),
            HealthMetric.ACTIVITY to Permission.of(DataTypes.ACTIVITY_SUMMARY, AccessType.READ),
            HealthMetric.EXERCISE to Permission.of(DataTypes.EXERCISE, AccessType.READ),
            HealthMetric.HEART_RATE to Permission.of(DataTypes.HEART_RATE, AccessType.READ),
            HealthMetric.FLOORS to Permission.of(DataTypes.FLOORS_CLIMBED, AccessType.READ),
        )
    }
}
