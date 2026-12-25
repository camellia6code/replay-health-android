package com.hill2play.replayhealth.core.data

import com.hill2play.replayhealth.core.database.DailyStepsEntity
import com.hill2play.replayhealth.core.database.DayCacheEntity
import com.hill2play.replayhealth.core.database.HealthCacheDao
import com.hill2play.replayhealth.core.model.Day
import com.hill2play.replayhealth.core.model.DayTotal
import com.hill2play.replayhealth.core.model.Source
import java.time.LocalDate
import java.time.YearMonth

/**
 * 걸음 캐시 규칙.
 * - 오늘과 어제는 아직 걸음이 늘어나는 중이라 캐시를 쓰지 않는다(항상 새로 읽음).
 * - 그보다 지난 날짜는 읽은 지 [MAX_AGE_DAYS]일이 지나기 전까지 캐시를 쓴다.
 *   Samsung Health에서 지난 기록을 고쳐도 늦어도 이 기간 뒤에는 반영된다.
 */
object CachePolicy {
    const val RECENT_DAYS = 2L
    const val MAX_AGE_DAYS = 30L
    private const val DAY_MS = 24L * 60 * 60 * 1000

    /** 캐시에 넣고 꺼내도 되는 날짜인가. */
    fun cacheable(date: LocalDate, today: LocalDate): Boolean = date.isBefore(today.minusDays(RECENT_DAYS - 1))

    /** 캐시가 아직 믿을 만한가. */
    fun fresh(fetchedAt: Long, now: Long): Boolean = now - fetchedAt in 0 until MAX_AGE_DAYS * DAY_MS

    fun encodeHours(hours: List<Int?>): String = hours.joinToString(",") { it?.toString() ?: "" }

    fun decodeHours(raw: String): List<Int?>? =
        raw.split(",").map { it.toIntOrNull() }.takeIf { it.size == 24 }
}

/**
 * [origin](Samsung Health)을 감싸 지난 날짜를 Room에 보관한다. 화면 쪽에서는 그냥 [HealthRepository].
 * 캐시를 읽거나 쓰다 실패해도 원본 조회 결과는 그대로 돌려준다.
 */
class CachedHealthRepository(
    private val origin: HealthRepository,
    private val dao: HealthCacheDao,
    private val log: (String) -> Unit = {},
    private val now: () -> Long = System::currentTimeMillis,
) : HealthRepository {
    override val source: Source get() = origin.source
    override fun today(): LocalDate = origin.today()

    override suspend fun getDay(date: LocalDate): Day? {
        val start = System.nanoTime()
        val key = date.toString()
        val cacheable = CachePolicy.cacheable(date, today())
        if (cacheable) {
            val hit = runCatching { dao.day(key) }.getOrNull()
            if (hit != null && CachePolicy.fresh(hit.fetchedAt, now())) {
                val hours = hit.hours?.let(CachePolicy::decodeHours)
                if (hit.hours == null || hours != null) {
                    log("캐시 사용: 하루 $key (${if (hours == null) "기록 없음" else "24시간"}) ${ms(start)}ms")
                    return hours?.let { Day(date, it, hit.distanceKm, source) }
                }
            }
        }
        val day = origin.getDay(date)
        log("Samsung Health 조회: 하루 $key ${ms(start)}ms${if (cacheable) "" else " (오늘·어제라 캐시 안 함)"}")
        if (cacheable) {
            runCatching { dao.putDay(DayCacheEntity(key, day?.hours?.let(CachePolicy::encodeHours), day?.distanceKm, now())) }
                .onFailure { log("캐시 저장 실패: 하루 $key ${it.message}") }
        }
        return day
    }

    override suspend fun getMonth(month: YearMonth): List<DayTotal> {
        val start = System.nanoTime()
        val key = month.toString()
        val from = month.atDay(1).toString()
        val to = month.plusMonths(1).atDay(1).toString()
        val cacheable = CachePolicy.cacheable(month.atEndOfMonth(), today())
        if (cacheable) {
            val marker = runCatching { dao.month(key) }.getOrNull()
            if (marker != null && CachePolicy.fresh(marker.fetchedAt, now())) {
                val rows = runCatching { dao.dailyRange(from, to) }.getOrNull()
                if (rows != null) {
                    log("캐시 사용: 한 달 $key (${rows.size}일) ${ms(start)}ms")
                    return rows.map { DayTotal(LocalDate.parse(it.date), it.steps) }
                }
            }
        }
        val totals = origin.getMonth(month)
        log("Samsung Health 조회: 한 달 $key ${ms(start)}ms${if (cacheable) "" else " (이번 달이라 캐시 안 함)"}")
        if (cacheable) {
            val t = now()
            runCatching { dao.replaceMonth(key, from, to, totals.map { DailyStepsEntity(it.date.toString(), it.steps, t) }, t) }
                .onFailure { log("캐시 저장 실패: 한 달 $key ${it.message}") }
        }
        return totals
    }
}

private fun ms(startNanos: Long): Long = (System.nanoTime() - startNanos) / 1_000_000

/** 개발자 옵션의 캐시 확인·비우기. */
interface CacheMaintenance {
    suspend fun summary(): String
    suspend fun clear()
}

class RoomCacheMaintenance(private val dao: HealthCacheDao) : CacheMaintenance {
    override suspend fun summary(): String = "하루 ${dao.dayCount()}일 · 한 달 ${dao.monthCount()}개월"
    override suspend fun clear() = dao.clearAll()
}
