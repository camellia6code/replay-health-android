package com.hill2play.replayhealth.health

import android.app.Activity
import android.content.Context
import com.hill2play.replayhealth.core.data.HealthRepository
import com.hill2play.replayhealth.core.model.ConnectionState
import com.hill2play.replayhealth.core.model.Day
import com.hill2play.replayhealth.core.model.DayTotal
import com.hill2play.replayhealth.core.model.Source
import com.samsung.android.sdk.health.data.HealthDataService
import com.samsung.android.sdk.health.data.HealthDataStore
import com.samsung.android.sdk.health.data.error.HealthDataException
import com.samsung.android.sdk.health.data.error.ResolvablePlatformException
import com.samsung.android.sdk.health.data.permission.AccessType
import com.samsung.android.sdk.health.data.permission.Permission
import com.samsung.android.sdk.health.data.request.DataType
import com.samsung.android.sdk.health.data.request.DataTypes
import com.samsung.android.sdk.health.data.request.LocalTimeFilter
import com.samsung.android.sdk.health.data.request.LocalTimeGroup
import com.samsung.android.sdk.health.data.request.LocalTimeGroupUnit
import com.samsung.android.sdk.health.data.request.Ordering
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.ZoneId
import kotlin.system.measureTimeMillis

/**
 * HealthDataStore 획득, 권한 확인·요청, 오류 매핑을 맡는다.
 * 권한은 웹앱 화면에 필요한 두 가지(걸음, 활동 요약=거리) READ만 요청한다.
 */
class SamsungHealthConnection(context: Context) {
    private val appContext = context.applicationContext
    private var lastResolvable: ResolvablePlatformException? = null

    val permissions: Set<Permission> = setOf(
        Permission.of(DataTypes.STEPS, AccessType.READ),
        Permission.of(DataTypes.ACTIVITY_SUMMARY, AccessType.READ),
    )

    val store: HealthDataStore by lazy {
        HealthDataService.getStore(appContext).also { SdkLog.i("HealthDataService.getStore() → ${it.javaClass.name}") }
    }

    suspend fun check(): ConnectionState = try {
        val granted = SdkLog.call("HealthDataStore.getGrantedPermissions(STEPS, ACTIVITY_SUMMARY)", { "허용 ${it.size}/${permissions.size}" }) {
            store.getGrantedPermissions(permissions)
        }
        if (granted.containsAll(permissions)) ConnectionState.Connected else ConnectionState.NeedPermission
    } catch (e: Throwable) {
        map(e)
    }

    suspend fun request(activity: Activity): ConnectionState = try {
        val granted = SdkLog.call("HealthDataStore.requestPermissions(STEPS, ACTIVITY_SUMMARY)", { "허용 ${it.size}/${permissions.size}" }) {
            store.requestPermissions(permissions, activity)
        }
        if (granted.containsAll(permissions)) ConnectionState.Connected else ConnectionState.NeedPermission
    } catch (e: Throwable) {
        map(e)
    }

    /** 설치·업데이트·활성화가 필요할 때 Samsung Health가 제공하는 해결 화면을 띄운다. */
    fun resolve(activity: Activity): Boolean {
        val e = lastResolvable ?: return false
        if (!e.hasResolution) return false
        e.resolve(activity)
        return true
    }

    private fun map(e: Throwable): ConnectionState {
        if (e is ResolvablePlatformException) lastResolvable = e
        return when (e) {
            is HealthDataException -> {
                val code = e.errorCode
                ConnectionState.PlatformIssue(
                    code = code,
                    message = HealthErrorText.of(code, e.errorMessage ?: e.message),
                    resolvable = e is ResolvablePlatformException && e.hasResolution,
                )
            }
            else -> ConnectionState.Failed(e.message ?: e.javaClass.simpleName)
        }
    }
}

/** SDK 오류 코드 → 사용자 문구. 코드 값은 SDK 1.1.0 `ErrorCode`에서 확인. */
object HealthErrorText {
    fun of(code: Int?, fallback: String?): String = when (code) {
        2000 -> "Samsung Health 읽기 권한이 없어요."
        2004 -> "이 앱의 서명이 Samsung Health에 등록되어 있지 않아요. 개발자 모드가 켜져 있는지 확인해 주세요."
        2005 -> "자녀 계정에서는 데이터를 읽을 수 없어요."
        3000 -> "Samsung Health가 설치되어 있지 않아요."
        3001 -> "Samsung Health를 최신 버전(6.30.2 이상)으로 업데이트해 주세요."
        3002 -> "Samsung Health가 비활성화되어 있어요."
        3003 -> "Samsung Health를 한 번 실행해 초기 설정을 마쳐 주세요."
        9004, 9006, 9007 -> "Samsung Health와 연결하지 못했어요. 잠시 후 다시 시도해 주세요."
        else -> fallback ?: "알 수 없는 오류 ($code)"
    }
}

/**
 * 실데이터 저장소. 걸음은 SDK에서 aggregate만 가능(readData 불가)하므로 TOTAL 집계를 쓴다.
 *
 * S1 정책(확정, docs/sdk-spike.md): SDK는 걸음 0인 시간을 버킷째 생략한다. 그래서 하루에 버킷이
 * 하나라도 있으면 빠진 시간은 0보, 버킷이 하나도 없으면 그날은 기록 없음(null)으로 본다.
 * 거리(TOTAL_DISTANCE)는 미터 단위로 확인됨(S3).
 */
class SamsungHealthRepository(
    private val store: HealthDataStore,
    private val missingHourAsZero: Boolean = true,
) : HealthRepository {
    override val source = Source.SAMSUNG_HEALTH
    override fun today(): LocalDate = LocalDate.now()

    override suspend fun getDay(date: LocalDate): Day? {
        val buckets = hourlyBuckets(date)
        if (buckets.isEmpty()) return null
        val hours = MutableList<Int?>(24) { if (missingHourAsZero) 0 else null }
        buckets.forEach { (hour, steps) -> hours[hour] = steps }
        return Day(date, hours, dailyDistanceKm(date), Source.SAMSUNG_HEALTH)
    }

    override suspend fun getMonth(month: YearMonth): List<DayTotal> {
        val from = month.atDay(1).atStartOfDay()
        val to = month.plusMonths(1).atDay(1).atStartOfDay()
        return dailyTotals(from, to)
    }

    /** 시간 → 걸음. 버킷이 없는 시간은 맵에 없다. */
    suspend fun hourlyBuckets(date: LocalDate): Map<Int, Int> {
        val request = DataType.StepsType.TOTAL.requestBuilder
            .setLocalTimeFilterWithGroup(
                LocalTimeFilter.of(date.atStartOfDay(), date.plusDays(1).atStartOfDay()),
                LocalTimeGroup.of(LocalTimeGroupUnit.HOURLY, 1),
            )
            .setOrdering(Ordering.ASC)
            .build()
        val result = linkedMapOf<Int, Int>()
        val list = SdkLog.call("aggregateData(StepsType.TOTAL, HOURLY, $date)", { "버킷 ${it.size}개" }) {
            store.aggregateData(request).dataList
        }
        list.forEach { data ->
            val value = (data.value as Long?) ?: return@forEach
            result[data.startTime.atZone(ZoneId.systemDefault()).hour] = value.toInt()
        }
        return result
    }

    suspend fun dailyTotals(from: LocalDateTime, to: LocalDateTime): List<DayTotal> {
        val request = DataType.StepsType.TOTAL.requestBuilder
            .setLocalTimeFilterWithGroup(LocalTimeFilter.of(from, to), LocalTimeGroup.of(LocalTimeGroupUnit.DAILY, 1))
            .setOrdering(Ordering.ASC)
            .build()
        val list = SdkLog.call("aggregateData(StepsType.TOTAL, DAILY, $from ~ $to)", { "일 ${it.size}개" }) {
            store.aggregateData(request).dataList
        }
        return list.mapNotNull { data ->
            val value = (data.value as Long?) ?: return@mapNotNull null
            DayTotal(data.startTime.atZone(ZoneId.systemDefault()).toLocalDate(), value.toInt())
        }
    }

    /** ActivitySummary TOTAL_DISTANCE의 원본 값(단위는 S3에서 확인, 미터로 가정). */
    suspend fun rawDailyDistance(date: LocalDate): Float? {
        val request = DataType.ActivitySummaryType.TOTAL_DISTANCE.requestBuilder
            .setLocalTimeFilterWithGroup(
                LocalTimeFilter.of(date.atStartOfDay(), date.plusDays(1).atStartOfDay()),
                LocalTimeGroup.of(LocalTimeGroupUnit.DAILY, 1),
            )
            .build()
        return SdkLog.call("aggregateData(ActivitySummaryType.TOTAL_DISTANCE, DAILY, $date)", { if (it == null) "값 없음" else "값 있음" }) {
            store.aggregateData(request).dataList.firstOrNull()?.value as Float?
        }
    }

    private suspend fun dailyDistanceKm(date: LocalDate): Double? = try {
        rawDailyDistance(date)?.takeIf { it > 0f }?.let { Math.round(it / 100.0) / 10.0 }
    } catch (e: HealthDataException) {
        null
    }

    /** P0 스파이크(S1~S3)용 진단 보고서. */
    suspend fun diagnose(date: LocalDate): String = buildString {
        appendLine("■ 날짜 $date")
        var buckets: Map<Int, Int> = emptyMap()
        val tHourly = measureTimeMillis { buckets = hourlyBuckets(date) }
        appendLine("[S1] HOURLY 버킷 ${buckets.size}개 (${tHourly}ms)")
        val missing = (0..23).filter { it !in buckets }
        appendLine("  버킷 없는 시간: ${if (missing.isEmpty()) "없음" else missing.joinToString(",")}")
        val zero = buckets.filterValues { it == 0 }.keys
        appendLine("  값이 0인 버킷: ${if (zero.isEmpty()) "없음" else zero.joinToString(",")}")
        buckets.forEach { (h, v) -> appendLine("  %02d시  %,d보".format(h, v)) }
        appendLine("  시간별 합계: %,d보".format(buckets.values.sum()))

        val daily = dailyTotals(date.atStartOfDay(), date.plusDays(1).atStartOfDay()).firstOrNull()
        appendLine("  DAILY 합계: ${daily?.let { "%,d보".format(it.steps) } ?: "없음"}  ← Samsung Health 앱 화면과 비교(S4)")

        val distance = try { rawDailyDistance(date)?.toString() ?: "없음" } catch (e: HealthDataException) { "오류 ${e.errorCode}" }
        appendLine("[S3] TOTAL_DISTANCE 원본 값: $distance  ← DataViewer와 단위 비교")

        val from = date.minusYears(3).withDayOfMonth(1).atStartOfDay()
        var count = 0
        val tRange = measureTimeMillis { count = dailyTotals(from, date.plusDays(1).atStartOfDay()).size }
        appendLine("[S2] 3년치 DAILY 한 번에 조회: ${count}일, ${tRange}ms")
    }
}
