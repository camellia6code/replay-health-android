package com.hill2play.replayhealth.core.data

import android.content.Context
import com.hill2play.replayhealth.core.model.Postcard
import com.hill2play.replayhealth.core.model.Vault
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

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

/**
 * SharedPreferences에 웹앱과 같은 JSON(v1)으로 저장하는 보관함.
 * 읽기에 실패하면 덮어쓰지 않고, 이후 변경은 화면에만 유지한다(웹앱 동작).
 */
class SharedPreferencesVaultRepository(context: Context) : VaultRepository {
    private val prefs = context.getSharedPreferences("replay_vault", Context.MODE_PRIVATE)
    private val _vault = MutableStateFlow(Vault())
    override val vault: StateFlow<Vault> = _vault.asStateFlow()
    private val _storageError = MutableStateFlow<String?>(null)
    override val storageError: StateFlow<String?> = _storageError.asStateFlow()

    init { reload() }

    override fun reload() {
        runCatching { VaultCodec.decode(prefs.getString(KEY, null)) }
            .onSuccess { _vault.value = it; _storageError.value = null }
            .onFailure { _storageError.value = "기기에 저장된 기록을 읽지 못했어요. 새 메모는 화면에만 유지됩니다." }
    }

    private fun persist(next: Vault): Boolean {
        _vault.value = next
        if (_storageError.value != null) return false
        val ok = prefs.edit().putString(KEY, VaultCodec.encode(next)).commit()
        if (!ok) _storageError.value = "기기 저장 공간이 부족하거나 저장이 차단되었어요. 메모는 이 화면에 남아 있습니다."
        return ok
    }

    override fun editDraft(date: String, text: String) { persist(_vault.value.withDraft(date, text)) }
    override fun saveCard(card: Postcard): Boolean = persist(_vault.value.upsert(card))
    override fun deleteCard(id: String): Boolean = persist(_vault.value.remove(id))

    override fun clear() {
        prefs.edit().remove(KEY).commit()
        _storageError.value = null
        _vault.value = Vault()
    }

    companion object { const val KEY = "replay-health-web:v1" }
}
