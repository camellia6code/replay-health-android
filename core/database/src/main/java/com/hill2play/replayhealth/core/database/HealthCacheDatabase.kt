package com.hill2play.replayhealth.core.database

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.Transaction
import androidx.room.Upsert

/**
 * 걸음 캐시 DB. Samsung Health에서 언제든 다시 읽을 수 있는 값이라 백업하지 않는다.
 * 날짜는 "yyyy-MM-dd", 달은 "yyyy-MM" 문자열이다. 사전순 = 날짜순이라 범위 조회가 쉽다.
 */
@Database(
    entities = [DayCacheEntity::class, DailyStepsEntity::class, MonthCacheEntity::class],
    version = 1,
    exportSchema = true,
)
abstract class HealthCacheDatabase : RoomDatabase() {
    abstract fun healthCacheDao(): HealthCacheDao

    companion object {
        const val NAME = "replay_cache.db"
    }
}

/**
 * 하루치 시간별 걸음 캐시.
 * @property hours 24칸을 쉼표로 이은 값. 빈칸 = 그 시간 기록 없음. `null` = 그날 기록 자체가 없음.
 * @property fetchedAt Samsung Health에서 읽은 시각(epoch ms).
 */
@Entity(tableName = "day_cache")
data class DayCacheEntity(
    @PrimaryKey val date: String,
    val hours: String?,
    val distanceKm: Double?,
    val fetchedAt: Long,
)

/** 일별 합계 캐시 (탐색 화면의 월별 막대·달력). */
@Entity(tableName = "daily_steps")
data class DailyStepsEntity(
    @PrimaryKey val date: String,
    val steps: Int,
    val fetchedAt: Long,
)

/** 이 달 전체를 읽어 [DailyStepsEntity]에 넣었다는 표시. 기록 없는 날은 행이 없으므로 따로 남긴다. */
@Entity(tableName = "month_cache")
data class MonthCacheEntity(
    @PrimaryKey val month: String,
    val fetchedAt: Long,
)

@Dao
abstract class HealthCacheDao {
    @Query("SELECT * FROM day_cache WHERE date = :date")
    abstract suspend fun day(date: String): DayCacheEntity?

    @Upsert
    abstract suspend fun putDay(day: DayCacheEntity)

    @Query("SELECT * FROM month_cache WHERE month = :month")
    abstract suspend fun month(month: String): MonthCacheEntity?

    /** [from] 이상 [to] 미만. */
    @Query("SELECT * FROM daily_steps WHERE date >= :from AND date < :to ORDER BY date")
    abstract suspend fun dailyRange(from: String, to: String): List<DailyStepsEntity>

    @Query("DELETE FROM daily_steps WHERE date >= :from AND date < :to")
    abstract suspend fun deleteDailyRange(from: String, to: String)

    @Upsert
    abstract suspend fun putDaily(rows: List<DailyStepsEntity>)

    @Upsert
    abstract suspend fun putMonthMarker(marker: MonthCacheEntity)

    /** 한 달치 일별 합계를 통째로 바꾼다. */
    @Transaction
    open suspend fun replaceMonth(month: String, from: String, to: String, rows: List<DailyStepsEntity>, fetchedAt: Long) {
        deleteDailyRange(from, to)
        putDaily(rows)
        putMonthMarker(MonthCacheEntity(month, fetchedAt))
    }

    @Query("SELECT COUNT(*) FROM day_cache")
    abstract suspend fun dayCount(): Int

    @Query("SELECT COUNT(*) FROM month_cache")
    abstract suspend fun monthCount(): Int

    @Query("DELETE FROM day_cache")
    abstract suspend fun clearDays()

    @Query("DELETE FROM daily_steps")
    abstract suspend fun clearDaily()

    @Query("DELETE FROM month_cache")
    abstract suspend fun clearMonths()

    @Transaction
    open suspend fun clearAll() {
        clearDays()
        clearDaily()
        clearMonths()
    }
}
