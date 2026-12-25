package com.hill2play.replayhealth.health

import android.app.Activity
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
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import kotlin.system.measureTimeMillis

/**
 * 데이터 보유 현황 (개발용). SDK 1.1.0이 제공하는 25종 중 내 Samsung Health에 실제로 있는 종류를 찾는다.
 *
 * 종류마다 SDK가 허용하는 조회 방식이 달라 다섯 갈래로 나눈다.
 * - 원본 읽기(DualTime): 첫·마지막 기록, 최근 30일 건수, 기록한 앱
 * - 일별 집계만(걸음·활동 요약): 기록일 수와 기간
 * - 목표값: 마지막 설정값 유무
 * - 프로필: 채워진 항목 이름만 (값은 보지 않음)
 * - 운동 경로: 운동 기록에 딸려서만 읽을 수 있어 권한만 확인
 */
internal class HealthInventory(private val store: HealthDataStore) {

    enum class Status(val label: String) { HAS("보유"), NONE("없음"), NO_PERMISSION("권한 없음"), ERROR("오류"), N_A("해당 없음") }

    data class Row(val label: String, val status: Status, val detail: String = "", val ms: Long = 0)

    private class Days(val count: Int, val first: LocalDate?, val last: LocalDate?)

    private val zone = ZoneId.systemDefault()
    private val today = LocalDate.now()
    private val fullRange get() = LocalTimeFilter.of(SINCE.atStartOfDay(), today.plusDays(1).atStartOfDay())
    private val recentRange get() = LocalTimeFilter.of(today.minusDays(29).atStartOfDay(), today.plusDays(1).atStartOfDay())

    suspend fun requestAll(activity: Activity): Set<Permission> = store.requestPermissions(permissions, activity)

    suspend fun run(): List<Row> {
        val granted = store.getGrantedPermissions(permissions)
        return TYPES.map { (type, label) ->
            val perm = permissionOf(type)
            if (perm == null || perm !in granted) return@map Row(label, Status.NO_PERMISSION)
            var row: Row
            val ms = measureTimeMillis {
                row = try {
                    probe(type, label)
                } catch (e: HealthDataException) {
                    Row(label, Status.ERROR, "코드 ${e.errorCode} ${e.errorMessage ?: ""}".trim())
                } catch (e: Exception) {
                    Row(label, Status.ERROR, "${e.javaClass.simpleName}: ${e.message}")
                }
            }
            row.copy(ms = ms).also { SdkLog.i("INV ${it.label} | ${it.status.label} | ${it.detail} (${it.ms}ms)") }
        }
    }

    private suspend fun probe(type: DataType, label: String): Row = when (type) {
        DataTypes.STEPS -> fromDays(label, daysByTime(DataType.StepsType.TOTAL))
        DataTypes.ACTIVITY_SUMMARY -> fromDays(label, daysByTime(DataType.ActivitySummaryType.TOTAL_DISTANCE))
        DataTypes.EXERCISE -> records(label, { DataTypes.EXERCISE.readDataRequestBuilder }, daysByDate(DataType.ExerciseType.TOTAL_DURATION))
        DataTypes.FLOORS_CLIMBED -> records(label, { DataTypes.FLOORS_CLIMBED.readDataRequestBuilder }, daysByTime(DataType.FloorsClimbedType.TOTAL))
        DataTypes.SLEEP -> records(label, { DataTypes.SLEEP.readDataRequestBuilder }, daysByDate(DataType.SleepType.TOTAL_DURATION))
        DataTypes.HEART_RATE -> records(label, { DataTypes.HEART_RATE.readDataRequestBuilder }, daysByDate(DataType.HeartRateType.MIN))
        DataTypes.SLEEP_APNEA -> records(label, { DataTypes.SLEEP_APNEA.readDataRequestBuilder })
        DataTypes.IRREGULAR_HEART_RHYTHM_NOTIFICATION -> records(label, { DataTypes.IRREGULAR_HEART_RHYTHM_NOTIFICATION.readDataRequestBuilder })
        DataTypes.BLOOD_OXYGEN -> records(label, { DataTypes.BLOOD_OXYGEN.readDataRequestBuilder })
        DataTypes.BLOOD_PRESSURE -> records(label, { DataTypes.BLOOD_PRESSURE.readDataRequestBuilder })
        DataTypes.BLOOD_GLUCOSE -> records(label, { DataTypes.BLOOD_GLUCOSE.readDataRequestBuilder })
        DataTypes.BODY_COMPOSITION -> records(label, { DataTypes.BODY_COMPOSITION.readDataRequestBuilder })
        DataTypes.BODY_TEMPERATURE -> records(label, { DataTypes.BODY_TEMPERATURE.readDataRequestBuilder })
        DataTypes.SKIN_TEMPERATURE -> records(label, { DataTypes.SKIN_TEMPERATURE.readDataRequestBuilder })
        DataTypes.WATER_INTAKE -> records(label, { DataTypes.WATER_INTAKE.readDataRequestBuilder })
        DataTypes.NUTRITION -> records(label, { DataTypes.NUTRITION.readDataRequestBuilder })
        DataTypes.ENERGY_SCORE -> energyScore(label)
        DataTypes.STEPS_GOAL -> goal(label, DataType.StepsGoalType.LAST)
        DataTypes.ACTIVE_TIME_GOAL -> goal(label, DataType.ActiveTimeGoalType.LAST)
        DataTypes.ACTIVE_CALORIES_BURNED_GOAL -> goal(label, DataType.ActiveCaloriesBurnedGoalType.LAST)
        DataTypes.SLEEP_GOAL -> goal(label, DataType.SleepGoalType.LAST_WAKE_UP_TIME)
        DataTypes.WATER_INTAKE_GOAL -> goal(label, DataType.WaterIntakeGoalType.LAST)
        DataTypes.NUTRITION_GOAL -> goal(label, DataType.NutritionGoalType.LAST_CALORIES)
        DataTypes.USER_PROFILE -> profile(label)
        else -> Row(label, Status.N_A, "운동 기록에 딸려서만 읽을 수 있어 권한만 확인")
    }

    // ---- 원본 기록 읽기

    private suspend fun records(
        label: String,
        builder: () -> ReadDataRequest.DualTimeBuilder<HealthDataPoint>,
        days: Days? = null,
    ): Row {
        val first = store.readData(builder().setLocalTimeFilter(fullRange).setOrdering(Ordering.ASC).setLimit(1).build())
            .dataList.firstOrNull() ?: return Row(label, Status.NONE)
        val last = store.readData(builder().setLocalTimeFilter(fullRange).setOrdering(Ordering.DESC).setLimit(1).build())
            .dataList.firstOrNull()

        var count = 0
        val apps = sortedSetOf<String>()
        var token: String? = null
        var pages = 0
        do {
            val b = builder().setLocalTimeFilter(recentRange).setPageSize(PAGE)
            token?.let { b.setPageToken(it) }
            val res = store.readData(b.build())
            count += res.dataList.size
            res.dataList.forEach { p -> p.dataSource?.appId?.let(apps::add) }
            token = res.pageToken
        } while (!token.isNullOrEmpty() && ++pages < MAX_PAGES)
        val more = if (!token.isNullOrEmpty()) "+" else ""

        return Row(
            label, Status.HAS,
            buildString {
                append("${date(first.startTime)} ~ ${last?.let { date(it.startTime) } ?: "?"}")
                days?.let { append(" · 기록일 ${"%,d".format(it.count)}일") }
                append(" · 최근 30일 ${"%,d".format(count)}$more 건")
                if (apps.isNotEmpty()) append(" · 앱 ${apps.joinToString(",") { it.substringAfterLast('.') }}")
            },
        )
    }

    private suspend fun energyScore(label: String): Row {
        val all = LocalDateFilter.of(SINCE, today.plusDays(1))
        fun b() = DataTypes.ENERGY_SCORE.readDataRequestBuilder.setLocalDateFilter(all)
        val first = store.readData(b().setOrdering(Ordering.ASC).setLimit(1).build()).dataList.firstOrNull()
            ?: return Row(label, Status.NONE)
        val last = store.readData(b().setOrdering(Ordering.DESC).setLimit(1).build()).dataList.firstOrNull()
        val recent = store.readData(
            DataTypes.ENERGY_SCORE.readDataRequestBuilder.setLocalDateFilter(LocalDateFilter.of(today.minusDays(29), today.plusDays(1)))
                .setPageSize(PAGE).build(),
        ).dataList.size
        return Row(label, Status.HAS, "${date(first.startTime)} ~ ${last?.let { date(it.startTime) } ?: "?"} · 최근 30일 ${recent}건")
    }

    // ---- 일별 집계 (기록일 수)

    private suspend fun <T : Any> daysByTime(op: AggregateOperation<T, AggregateRequest.LocalTimeBuilder<T>>): Days {
        val dates = mutableListOf<LocalDate>()
        var token: String? = null
        var pages = 0
        do {
            val b = op.requestBuilder
                .setLocalTimeFilterWithGroup(fullRange, LocalTimeGroup.of(LocalTimeGroupUnit.DAILY, 1))
                .setOrdering(Ordering.ASC)
            token?.let { b.setPageToken(it) }
            val res = store.aggregateData(b.build())
            res.dataList.filter { positive(it.value) }.forEach { dates += it.startTime.atZone(zone).toLocalDate() }
            token = res.pageToken
        } while (!token.isNullOrEmpty() && ++pages < MAX_PAGES)
        return Days(dates.size, dates.minOrNull(), dates.maxOrNull())
    }

    private suspend fun <T : Any> daysByDate(op: AggregateOperation<T, AggregateRequest.LocalDateBuilder<T>>): Days {
        val dates = mutableListOf<LocalDate>()
        var token: String? = null
        var pages = 0
        do {
            val b = op.requestBuilder
                .setLocalDateFilterWithGroup(LocalDateFilter.of(SINCE, today.plusDays(1)), LocalDateGroup.of(LocalDateGroupUnit.DAILY, 1))
                .setOrdering(Ordering.ASC)
            token?.let { b.setPageToken(it) }
            val res = store.aggregateData(b.build())
            res.dataList.filter { positive(it.value) }.forEach { dates += it.startTime.atZone(zone).toLocalDate() }
            token = res.pageToken
        } while (!token.isNullOrEmpty() && ++pages < MAX_PAGES)
        return Days(dates.size, dates.minOrNull(), dates.maxOrNull())
    }

    private fun fromDays(label: String, d: Days): Row =
        if (d.count == 0) Row(label, Status.NONE)
        else Row(label, Status.HAS, "${d.first} ~ ${d.last} · 기록일 ${"%,d".format(d.count)}일")

    // ---- 목표값 · 프로필

    private suspend fun <T : Any> goal(label: String, op: AggregateOperation<T, AggregateRequest.AllSourceLocalDateBuilder<T>>): Row {
        val res = store.aggregateData(op.requestBuilder.setLocalDateFilter(LocalDateFilter.of(SINCE, today.plusDays(1))).build())
        val v = res.dataList.firstOrNull()?.value ?: return Row(label, Status.NONE)
        return Row(label, Status.HAS, "마지막 설정값 $v")
    }

    private suspend fun profile(label: String): Row {
        val p = store.readData(DataTypes.USER_PROFILE.readDataRequestBuilder.build()).dataList.firstOrNull()
            ?: return Row(label, Status.NONE)
        val filled = listOf(
            "생년월일" to p.getValue(DataType.UserProfileDataType.DATE_OF_BIRTH),
            "키" to p.getValue(DataType.UserProfileDataType.HEIGHT),
            "몸무게" to p.getValue(DataType.UserProfileDataType.WEIGHT),
            "성별" to p.getValue(DataType.UserProfileDataType.GENDER),
            "닉네임" to p.getValue(DataType.UserProfileDataType.NICKNAME),
        ).filter { it.second != null }.map { it.first }
        return if (filled.isEmpty()) Row(label, Status.NONE) else Row(label, Status.HAS, "채워진 항목: ${filled.joinToString(", ")} (값은 읽지 않음)")
    }

    private fun positive(v: Any?): Boolean = when (v) {
        null -> false
        is Number -> v.toDouble() > 0
        is Duration -> !v.isZero && !v.isNegative
        else -> true
    }

    private fun date(i: Instant): LocalDate = i.atZone(zone).toLocalDate()

    companion object {
        /** Samsung Health(구 S Health) 이전 기록은 없다고 본다. */
        val SINCE: LocalDate = LocalDate.of(2012, 1, 1)
        private const val PAGE = 500
        private const val MAX_PAGES = 40

        /** SDK 1.1.0 `DataTypes`의 25종 전부. */
        val TYPES: List<Pair<DataType, String>> = listOf(
            DataTypes.STEPS to "걸음",
            DataTypes.ACTIVITY_SUMMARY to "활동 요약",
            DataTypes.EXERCISE to "운동",
            DataTypes.EXERCISE_LOCATION to "운동 경로",
            DataTypes.FLOORS_CLIMBED to "오른 층수",
            DataTypes.SLEEP to "수면",
            DataTypes.SLEEP_APNEA to "수면 무호흡",
            DataTypes.HEART_RATE to "심박",
            DataTypes.IRREGULAR_HEART_RHYTHM_NOTIFICATION to "불규칙 심박 알림",
            DataTypes.BLOOD_OXYGEN to "혈중 산소",
            DataTypes.BLOOD_PRESSURE to "혈압",
            DataTypes.BLOOD_GLUCOSE to "혈당",
            DataTypes.BODY_COMPOSITION to "체성분",
            DataTypes.BODY_TEMPERATURE to "체온",
            DataTypes.SKIN_TEMPERATURE to "피부 온도",
            DataTypes.WATER_INTAKE to "물 섭취",
            DataTypes.NUTRITION to "영양",
            DataTypes.ENERGY_SCORE to "에너지 점수",
            DataTypes.STEPS_GOAL to "걸음 목표",
            DataTypes.ACTIVE_TIME_GOAL to "활동 시간 목표",
            DataTypes.ACTIVE_CALORIES_BURNED_GOAL to "활동 칼로리 목표",
            DataTypes.SLEEP_GOAL to "수면 목표",
            DataTypes.WATER_INTAKE_GOAL to "물 섭취 목표",
            DataTypes.NUTRITION_GOAL to "영양 목표",
            DataTypes.USER_PROFILE to "사용자 프로필",
        )

        private fun permissionOf(type: DataType): Permission? = runCatching { Permission.of(type, AccessType.READ) }.getOrNull()

        val permissions: Set<Permission> = TYPES.mapNotNull { permissionOf(it.first) }.toSet()

        fun report(rows: List<Row>, totalMs: Long): String = buildString {
            val has = rows.count { it.status == Status.HAS }
            val noPerm = rows.count { it.status == Status.NO_PERMISSION }
            appendLine("■ 데이터 보유 현황  ${LocalDateTime.now().withNano(0)}")
            appendLine("SDK 제공 ${rows.size}종 · 보유 ${has}종 · 권한 없음 ${noPerm}종 · ${totalMs}ms")
            Status.entries.forEach { s ->
                val group = rows.filter { it.status == s }
                if (group.isEmpty()) return@forEach
                appendLine()
                appendLine("[${s.label}] ${group.size}종")
                group.forEach { r ->
                    append("  ${r.label}")
                    if (r.detail.isNotEmpty()) append("\n    ${r.detail}")
                    if (r.ms > 0) append("  (${r.ms}ms)")
                    appendLine()
                }
            }
        }
    }
}
