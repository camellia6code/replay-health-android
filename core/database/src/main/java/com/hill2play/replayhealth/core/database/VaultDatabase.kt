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
 * 보관함 DB (메모 초안, 엽서). 사용자가 쓴 기록이라 기기 백업 대상이다.
 *
 * 걸음 캐시([HealthCacheDatabase])와 파일을 나눈 이유: 백업 규칙은 파일 단위라,
 * 사용자 기록만 백업하고 Samsung Health에서 다시 읽을 수 있는 건강 데이터는 백업에서 빼기 위해서다.
 * 백업이 파일 하나로 끝나도록 WAL 대신 TRUNCATE 저널을 쓴다(AppModule).
 */
@Database(entities = [DraftEntity::class, PostcardEntity::class], version = 1, exportSchema = true)
abstract class VaultDatabase : RoomDatabase() {
    abstract fun vaultDao(): VaultDao

    companion object {
        const val NAME = "replay_vault.db"
    }
}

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

    /** 이전 저장소의 보관함을 한 번에 옮긴다. 중간에 실패하면 아무것도 들어가지 않는다. */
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

