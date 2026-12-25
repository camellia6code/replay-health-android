package com.hill2play.replayhealth.core.data

import android.content.Context
import com.hill2play.replayhealth.core.database.DraftEntity
import com.hill2play.replayhealth.core.database.LegacyReplayDb
import com.hill2play.replayhealth.core.database.PostcardEntity
import com.hill2play.replayhealth.core.database.VaultDao
import com.hill2play.replayhealth.core.database.VaultDatabase
import com.hill2play.replayhealth.core.model.Postcard
import com.hill2play.replayhealth.core.model.Vault
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Room에 저장하는 보관함.
 *
 * 화면은 지금처럼 [vault]를 바로 보고, 변경은 먼저 화면 상태에 반영한 뒤 같은 순서로 DB에 쓴다.
 * 처음 열 때 이전 버전(SharedPreferences, 웹앱 JSON v1)이 있으면 한 번 옮기고 지운다.
 * 이전 데이터가 손상되어 읽을 수 없으면 지우지 않고 남겨 둔다(웹앱과 같은 원칙).
 */
class RoomVaultRepository(
    context: Context,
    private val dao: VaultDao,
    private val scope: CoroutineScope,
    private val log: (String) -> Unit = {},
) : VaultRepository {
    private val appContext = context.applicationContext
    private val legacy = appContext.getSharedPreferences(LEGACY_PREFS, Context.MODE_PRIVATE)
    private val writeLock = Mutex()
    private var order = System.currentTimeMillis()

    private val _vault = MutableStateFlow(Vault())
    override val vault: StateFlow<Vault> = _vault.asStateFlow()
    private val _storageError = MutableStateFlow<String?>(null)
    override val storageError: StateFlow<String?> = _storageError.asStateFlow()

    init {
        write {
            migrateLegacyRoom()
            migrateLegacy()
            load()
        }
    }

    override suspend fun reload(): Boolean = withContext(Dispatchers.IO) {
        writeLock.withLock {
            _storageError.value = null
            runCatching {
                migrateLegacyRoom()
                migrateLegacy()
                load()
            }.onFailure {
                _storageError.value = READ_FAILED
                log("보관함 다시 읽기 실패: ${it.message}")
            }
            _storageError.value == null
        }
    }

    override fun editDraft(date: String, text: String) {
        _vault.value = _vault.value.withDraft(date, text)
        write { dao.upsertDraft(DraftEntity(date, text)) }
    }

    override fun saveCard(card: Postcard): Boolean {
        _vault.value = _vault.value.upsert(card)
        val key = nextOrder()
        write { dao.upsertCard(card.toEntity(key)) }
        return _storageError.value == null
    }

    override fun deleteCard(id: String): Boolean {
        _vault.value = _vault.value.remove(id)
        write { dao.deleteCard(id) }
        return _storageError.value == null
    }

    override fun clear() {
        _vault.value = Vault()
        _storageError.value = null
        write {
            dao.clearAll()
            legacy.edit().remove(LEGACY_KEY).apply()
        }
    }

    private suspend fun load() {
        val drafts = dao.drafts().associate { it.date to it.text }
        val cards = dao.cards().map { Postcard(it.id, it.date, it.memory, it.summary, it.savedAt) }
        _vault.value = Vault(drafts, cards)
        log("보관함: Room에서 메모 ${drafts.size}개, 엽서 ${cards.size}장 읽음")
    }

    /** 0.1.0 개발판의 단일 DB(replay.db) → 보관함 DB. 옮긴 뒤에만 지운다. 캐시는 버린다. */
    private suspend fun migrateLegacyRoom() {
        val old = try {
            LegacyReplayDb.read(appContext) ?: return
        } catch (e: Exception) {
            _storageError.value = "이전 버전에 저장한 기록을 읽지 못했어요. 그 기록은 지우지 않고 남겨 두었어요."
            log("보관함 이전 실패(replay.db): ${e.message}")
            return
        }
        dao.importAll(old.drafts, old.cards)
        LegacyReplayDb.delete(appContext)
        log("보관함 이전: replay.db → ${VaultDatabase.NAME} (메모 ${old.drafts.size}개, 엽서 ${old.cards.size}장)")
    }

    /** 이전 버전 JSON(SharedPreferences) → 보관함 DB. 옮긴 뒤에만 지운다. */
    private suspend fun migrateLegacy() {
        val raw = legacy.getString(LEGACY_KEY, null) ?: return
        val old = try {
            VaultCodec.decode(raw)
        } catch (e: VaultFormatException) {
            _storageError.value = "이전 버전에 저장한 기록을 읽지 못했어요. 그 기록은 지우지 않고 남겨 두었어요."
            log("보관함 이전 실패: ${e.message}")
            return
        }
        // 목록 순서(앞 = 최근)를 sortKey로 보존한다.
        val base = nextOrder()
        val cards = old.cards.mapIndexed { i, c -> c.toEntity(base - i) }
        dao.importAll(old.drafts.map { DraftEntity(it.key, it.value) }, cards)
        legacy.edit().remove(LEGACY_KEY).apply()
        log("보관함 이전: SharedPreferences → ${VaultDatabase.NAME} (메모 ${old.drafts.size}개, 엽서 ${old.cards.size}장)")
    }

    private fun nextOrder(): Long = synchronized(this) { order = maxOf(order + 1, System.currentTimeMillis()); order }

    private fun write(block: suspend () -> Unit) {
        scope.launch {
            writeLock.withLock {
                runCatching { block() }.onFailure {
                    _storageError.value = WRITE_FAILED
                    log("보관함 저장 실패: ${it.message}")
                }
            }
        }
    }

    private fun Postcard.toEntity(sortKey: Long) = PostcardEntity(id, date, memory, summary, savedAt, sortKey)

    private companion object {
        // 웹앱과 같은 문구
        const val WRITE_FAILED = "기기 저장 공간이 부족하거나 저장이 차단되었어요. 메모는 이 화면에 남아 있습니다."
        const val READ_FAILED = "기기에 저장된 기록을 읽지 못했어요. 새 메모는 화면에만 유지됩니다."
        const val LEGACY_PREFS = "replay_vault"
        const val LEGACY_KEY = "replay-health-web:v1"
    }
}
