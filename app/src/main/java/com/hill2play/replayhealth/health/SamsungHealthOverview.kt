package com.hill2play.replayhealth.health

import android.app.Activity
import com.hill2play.replayhealth.core.data.HealthMetric
import com.hill2play.replayhealth.core.data.HealthOverviewSource
import com.hill2play.replayhealth.core.data.OverviewMath
import com.hill2play.replayhealth.core.data.OverviewResult
import com.samsung.android.sdk.health.data.HealthDataStore
import com.samsung.android.sdk.health.data.data.AggregateOperation
import com.samsung.android.sdk.health.data.data.HealthDataPoint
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
import com.samsung.android.sdk.health.data.request.ReadDataRequest
import java.time.Duration
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.roundToInt

/**
 * "내 건강 데이터" 화면의 데이터. 결과는 화면에만 쓰고 저장하지 않는다.
 * - 일별 집계가 있는 종류(걸음·활동·운동·심박·오른 층수·수면): 일별 합계로 읽는다.
 * - 나머지: 원본 기록의 날짜만 센다. 측정값(혈압, 혈당 등)은 보여 주지 않는다.
 */
@Singleton
class SamsungHealthOverview @Inject constructor(private val source: SamsungHealthSource) : HealthOverviewSource {
    private val zone = ZoneId.systemDefault()

    override suspend fun granted(): Set<HealthMetric>? {
        val store = source.connectedStore() ?: return null
        val granted = SdkLog.call("내 건강 데이터: getGrantedPermissions(${PERMISSIONS.size}종)", { s: Set<*> -> "허용 ${s.size}" }) {
            store.getGrantedPermissions(PERMISSIONS.values.toSet())
        }
        return PERMISSIONS.filterValues { it in granted }.keys
    }

    override suspend fun request(activity: Activity, metrics: Set<HealthMetric>): Set<HealthMetric>? {
        val store = source.connectedStore() ?: return null
        val wanted = metrics.mapNotNull { PERMISSIONS[it] }.toSet()
        if (wanted.isNotEmpty()) {
            SdkLog.call("내 건강 데이터: requestPermissions(${metrics.joinToString(",") { it.label }})", { s: Set<*> -> "허용 ${s.size}" }) {
                store.requestPermissions(wanted, activity)
            }
        }
        source.refresh()
        return granted()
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
                HealthMetric.SLEEP -> sleep()
                HealthMetric.BLOOD_OXYGEN -> return counted(records(dual { DataTypes.BLOOD_OXYGEN.readDataRequestBuilder }))
                HealthMetric.BODY_COMPOSITION -> return counted(records(dual { DataTypes.BODY_COMPOSITION.readDataRequestBuilder }))
                HealthMetric.BLOOD_PRESSURE -> return counted(records(dual { DataTypes.BLOOD_PRESSURE.readDataRequestBuilder }))
                HealthMetric.BLOOD_GLUCOSE -> return counted(records(dual { DataTypes.BLOOD_GLUCOSE.readDataRequestBuilder }))
                HealthMetric.BODY_TEMPERATURE -> return counted(records(dual { DataTypes.BODY_TEMPERATURE.readDataRequestBuilder }))
                HealthMetric.SKIN_TEMPERATURE -> return counted(records(dual { DataTypes.SKIN_TEMPERATURE.readDataRequestBuilder }))
                HealthMetric.WATER_INTAKE -> return counted(records(dual { DataTypes.WATER_INTAKE.readDataRequestBuilder }))
                HealthMetric.NUTRITION -> return counted(records(dual { DataTypes.NUTRITION.readDataRequestBuilder }))
                HealthMetric.ENERGY_SCORE -> return counted(records(byLocalDate { DataTypes.ENERGY_SCORE.readDataRequestBuilder }))
            }
            return OverviewMath.overview(dates, recent)?.let { OverviewResult.Ok(it) } ?: OverviewResult.NoData
        }

        private suspend fun sleep(): Pair<List<LocalDate>, List<Pair<String, String>>> {
            val all = byDate(DataType.SleepType.TOTAL_DURATION).filter { !it.second.isZero && !it.second.isNegative }
            val r = OverviewMath.recent(all, today)
            val lines = noRecent(r) ?: listOf(
                "최근 30일 기록일" to "${r.size}일",
                "하루 평균 수면" to OverviewMath.duration(Duration.ofSeconds(r.map { it.second.seconds }.average().toLong())),
            )
            return all.map { it.first } to lines
        }

        // ---- 원본 기록의 날짜만 세는 종류

        private inner class Records(val first: LocalDate?, val dates: List<LocalDate>, val truncated: Boolean)

        private fun counted(r: Records): OverviewResult {
            val first = r.first ?: return OverviewResult.NoData
            val recentDates = r.dates.filter { it in today.minusDays(29)..today }
            val lines = if (recentDates.isEmpty()) listOf("최근 30일" to "기록 없음") else listOf(
                "최근 30일 기록일" to "${recentDates.toSet().size}일",
                "최근 30일 기록" to "%,d건".format(recentDates.size),
            )
            val note = if (r.truncated) "기록이 많아 최근 %,d건으로 셌어요. 기록일은 실제보다 적을 수 있어요.".format(r.dates.size) else null
            return OverviewMath.overview(r.dates + first, lines)?.copy(note = note)?.let { OverviewResult.Ok(it) } ?: OverviewResult.NoData
        }

        /** 첫 기록 하나(오래된 순)와 최근부터의 기록 날짜(최대 [MAX_PAGES] × [PAGE]건). */
        private suspend fun records(build: (Ordering, Int?, String?) -> ReadDataRequest<HealthDataPoint>): Records {
            val first = store.readData(build(Ordering.ASC, 1, null)).dataList.firstOrNull()
                ?: return Records(null, emptyList(), false)
            val dates = mutableListOf<LocalDate>()
            var token: String? = null
            var pages = 0
            do {
                val res = store.readData(build(Ordering.DESC, null, token))
                res.dataList.forEach { dates += it.startTime.atZone(zone).toLocalDate() }
                token = res.pageToken
            } while (!token.isNullOrEmpty() && ++pages < MAX_PAGES)
            return Records(first.startTime.atZone(zone).toLocalDate(), dates, !token.isNullOrEmpty())
        }

        private fun dual(builder: () -> ReadDataRequest.DualTimeBuilder<HealthDataPoint>): (Ordering, Int?, String?) -> ReadDataRequest<HealthDataPoint> =
            { ordering, limit, token ->
                val b = builder().setLocalTimeFilter(timeRange).setOrdering(ordering)
                if (limit != null) b.setLimit(limit) else b.setPageSize(PAGE)
                token?.let { b.setPageToken(it) }
                b.build()
            }

        private fun byLocalDate(builder: () -> ReadDataRequest.LocalDateBuilder<HealthDataPoint>): (Ordering, Int?, String?) -> ReadDataRequest<HealthDataPoint> =
            { ordering, limit, token ->
                val b = builder().setLocalDateFilter(dateRange).setOrdering(ordering)
                if (limit != null) b.setLimit(limit) else b.setPageSize(PAGE)
                token?.let { b.setPageToken(it) }
                b.build()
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
        const val PAGE = 500

        private fun read(type: DataType) = Permission.of(type, AccessType.READ)

        val PERMISSIONS: Map<HealthMetric, Permission> = HealthMetric.entries.associateWith {
            read(
                when (it) {
                    HealthMetric.STEPS -> DataTypes.STEPS
                    HealthMetric.ACTIVITY -> DataTypes.ACTIVITY_SUMMARY
                    HealthMetric.EXERCISE -> DataTypes.EXERCISE
                    HealthMetric.FLOORS -> DataTypes.FLOORS_CLIMBED
                    HealthMetric.HEART_RATE -> DataTypes.HEART_RATE
                    HealthMetric.BLOOD_OXYGEN -> DataTypes.BLOOD_OXYGEN
                    HealthMetric.SLEEP -> DataTypes.SLEEP
                    HealthMetric.BODY_COMPOSITION -> DataTypes.BODY_COMPOSITION
                    HealthMetric.BLOOD_PRESSURE -> DataTypes.BLOOD_PRESSURE
                    HealthMetric.BLOOD_GLUCOSE -> DataTypes.BLOOD_GLUCOSE
                    HealthMetric.BODY_TEMPERATURE -> DataTypes.BODY_TEMPERATURE
                    HealthMetric.SKIN_TEMPERATURE -> DataTypes.SKIN_TEMPERATURE
                    HealthMetric.WATER_INTAKE -> DataTypes.WATER_INTAKE
                    HealthMetric.NUTRITION -> DataTypes.NUTRITION
                    HealthMetric.ENERGY_SCORE -> DataTypes.ENERGY_SCORE
                },
            )
        }
    }
}
