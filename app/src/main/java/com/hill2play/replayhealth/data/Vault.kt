package com.hill2play.replayhealth.data

import android.content.Context
import com.hill2play.replayhealth.model.Postcard
import org.json.JSONArray
import org.json.JSONObject

/** 웹앱 `lib/storage.ts`의 `Vault` (version 1): 메모 초안 + 저장한 엽서. */
data class Vault(
    val drafts: Map<String, String> = emptyMap(),
    val cards: List<Postcard> = emptyList(),
    val version: Int = 1,
) {
    /** 같은 id는 덮어쓰고 맨 앞에 둔다(웹앱 `upsertCard`). */
    fun upsert(card: Postcard): Vault = copy(cards = listOf(card) + cards.filter { it.id != card.id })
    fun remove(id: String): Vault = copy(cards = cards.filter { it.id != id })
    fun withDraft(date: String, text: String): Vault = copy(drafts = drafts + (date to text))
}

class VaultFormatException(message: String) : Exception(message)

/** 웹앱과 같은 JSON 형식. 손상되었거나 버전이 다르면 덮어쓰지 않도록 예외를 던진다. */
object VaultCodec {
    fun encode(v: Vault): String = JSONObject().apply {
        put("version", v.version)
        put("drafts", JSONObject().apply { v.drafts.forEach { (k, t) -> put(k, t) } })
        put("cards", JSONArray().apply {
            v.cards.forEach { c ->
                put(JSONObject().apply {
                    put("id", c.id); put("date", c.date); put("memory", c.memory)
                    put("summary", c.summary); put("savedAt", c.savedAt); put("version", c.version)
                })
            }
        })
    }.toString()

    fun decode(raw: String?): Vault {
        if (raw.isNullOrEmpty()) return Vault()
        val bad = VaultFormatException("저장된 데이터 형식을 읽지 못했어요.")
        val x = try { JSONObject(raw) } catch (e: Exception) { throw bad }
        if (x.optInt("version", -1) != 1) throw bad
        val draftsObj = x.optJSONObject("drafts") ?: throw bad
        val cardsArr = x.optJSONArray("cards") ?: throw bad
        val drafts = draftsObj.keys().asSequence().associateWith { k ->
            (draftsObj.get(k) as? String) ?: throw bad
        }
        val cards = (0 until cardsArr.length()).map { i ->
            val c = cardsArr.optJSONObject(i) ?: throw bad
            if (c.optInt("version", -1) != 1) throw bad
            fun s(k: String) = (c.opt(k) as? String) ?: throw bad
            Postcard(s("id"), s("date"), s("memory"), s("summary"), s("savedAt"), 1)
        }
        return Vault(drafts, cards, 1)
    }
}

/** SharedPreferences에 저장. 실패하면 화면에만 유지되도록 결과를 돌려준다. */
class VaultStore(context: Context) {
    private val prefs = context.getSharedPreferences("replay_vault", Context.MODE_PRIVATE)

    fun load(): Result<Vault> = runCatching { VaultCodec.decode(prefs.getString(KEY, null)) }

    fun save(vault: Vault): Boolean = prefs.edit().putString(KEY, VaultCodec.encode(vault)).commit()

    fun clear(): Boolean = prefs.edit().remove(KEY).commit()

    companion object { const val KEY = "replay-health-web:v1" }
}
