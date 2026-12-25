package com.hill2play.replayhealth.core.database

import android.content.Context
import android.database.sqlite.SQLiteDatabase

/**
 * 0.1.0 개발판의 단일 DB(`replay.db`, 보관함 + 캐시)에서 보관함만 꺼낸다.
 * 보관함 DB로 옮긴 뒤 [delete]로 파일을 지운다. 캐시는 버리고 다시 읽는다.
 */
object LegacyReplayDb {
    const val NAME = "replay.db"

    class Contents(val drafts: List<DraftEntity>, val cards: List<PostcardEntity>)

    /** 파일이 없으면 null. 표가 없거나 손상되었으면 예외. */
    fun read(context: Context): Contents? {
        val file = context.getDatabasePath(NAME)
        if (!file.exists()) return null
        SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READONLY).use { db ->
            val drafts = db.rawQuery("SELECT date, text FROM drafts", null).use { c ->
                buildList { while (c.moveToNext()) add(DraftEntity(c.getString(0), c.getString(1))) }
            }
            val cards = db.rawQuery("SELECT id, date, memory, summary, savedAt, sortKey FROM postcards", null).use { c ->
                buildList {
                    while (c.moveToNext()) {
                        add(PostcardEntity(c.getString(0), c.getString(1), c.getString(2), c.getString(3), c.getString(4), c.getLong(5)))
                    }
                }
            }
            return Contents(drafts, cards)
        }
    }

    /** 파일과 -wal, -shm 까지 지운다. */
    fun delete(context: Context): Boolean = context.deleteDatabase(NAME)
}
