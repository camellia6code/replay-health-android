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
 * 앱 안의 작은 데이터베이스 (Room).
 * - 보관함: 메모 초안, 엽서 (이전 버전은 SharedPreferences JSON → 처음 실행 때 옮김)
 * - 걸음 캐시: 지난 날짜의 시간별 기록, 지난 달의 일별 합계 (Samsung Health를 매번 다시 묻지 않도록)
 *
 * 날짜는 "yyyy-MM-dd", 달은 "yyyy-MM" 문자열로 둔다. 사전순 = 날짜순이라 범위 조회가 쉽다.
 */
@Database(
    entities = [
        DraftEntity::class,
        PostcardEntity::class,
        DayCacheEntity::class,
        DailyStepsEntity::class,
        MonthCacheEntity::class,
    ],
    version = 1,
    exportSchema = true,
)
abstract class ReplayDatabase : RoomDatabase() {
    abstract fun vaultDao(): VaultDao
    abstract fun healthCacheDao(): HealthCacheDao

    companion object {
        const val NAME = "replay.db"
    }
}

// ---------------------------------------------------------------- 보관함

@Entity(tableName = "drafts")
data class DraftEntity(
    @PrimaryKey val date: String,
    val text: String,
)

/** [sortKey]가 클수록 앞(최근에 저장·수정한 엽서). 웹앱 `upsertCard`의 "맨 앞에 둔다"와 같은 순서. */
@Entity(tableName = "postcards")
data class PostcardEntity(
    @PrimaryKey val id: String,
    val date: String,
    val memory: String,
    val summary: String,
    val savedAt: String,
    val sortKey: Long,
)

@Dao
abstract class VaultDao {
    @Query("SELECT * FROM drafts")
    abstract suspend fun drafts(): List<DraftEntity>

    @Query("SELECT * FROM postcards ORDER BY sortKey DESC")
    abstract suspend fun cards(): List<PostcardEntity>

    @Query("SELECT COUNT(*) FROM drafts")
    abstract suspend fun draftCount(): Int

    @Query("SELECT COUNT(*) FROM postcards")
    abstract suspend fun cardCount(): Int

    @Upsert
    abstract suspend fun upsertDraft(draft: DraftEntity)

    @Upsert
    abstract suspend fun upsertCard(card: PostcardEntity)

    @Upsert
    abstract suspend fun upsertDrafts(drafts: List<DraftEntity>)

    @Upsert
    abstract suspend fun upsertCards(cards: List<PostcardEntity>)

    @Query("DELETE FROM postcards WHERE id = :id")
    abstract suspend fun deleteCard(id: String)

    @Query("DELETE FROM drafts")
    abstract suspend fun clearDrafts()

    @Query("DELETE FROM postcards")
    abstract suspend fun clearCards()

    /** 이전 버전 보관함을 한 번에 옮긴다. 중간에 실패하면 아무것도 들어가지 않는다. */
    @Transaction
    open suspend fun importAll(drafts: List<DraftEntity>, cards: List<PostcardEntity>) {
        upsertDrafts(drafts)
        upsertCards(cards)
    }

    @Transaction
    open suspend fun clearAll() {
        clearDrafts()
        clearCards()
    }
}

// ---------------------------------------------------------------- 걸음 캐시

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
