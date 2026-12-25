package com.hill2play.replayhealth.core.data

import android.app.Activity
import com.hill2play.replayhealth.core.model.ConnectionState
import com.hill2play.replayhealth.core.model.Day
import com.hill2play.replayhealth.core.model.Load
import com.hill2play.replayhealth.core.model.Postcard
import com.hill2play.replayhealth.core.model.SourcePref
import com.hill2play.replayhealth.core.model.Vault
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import java.time.LocalDate

/**
 * 건강 데이터 출처. 연결 상태에 따라 샘플 ↔ Samsung Health 저장소를 바꿔 준다.
 * 구현(Samsung Health Data SDK 사용)은 `app` 모듈에만 있고, Hilt가 싱글턴으로 주입한다.
 */
interface HealthSource {
    val repository: StateFlow<HealthRepository>
    val connection: StateFlow<ConnectionState>
    val sourcePref: StateFlow<SourcePref>

    /** 한 번이라도 Samsung Health 연결에 성공했는지. 쓰던 연결이 끊긴 것과 처음부터 연결하지 않은 것을 구분한다. */
    val everConnected: StateFlow<Boolean>

    fun refresh()
    fun connect(activity: Activity)
    fun resolve(activity: Activity): Boolean
    fun setSourcePref(pref: SourcePref)

    /** P0 스파이크 진단 보고서. Samsung Health에 연결되어 있지 않으면 null. */
    suspend fun diagnose(date: LocalDate): String?

    /** 개발용: SDK가 제공하는 모든 데이터 종류의 읽기 권한을 요청한다. 허용된 종류 수, 연결 전이면 null. */
    suspend fun requestAllReadPermissions(activity: Activity): Int?

    /** 개발용: 데이터 종류별 보유 현황 보고서. Samsung Health에 연결되어 있지 않으면 null. */
    suspend fun inventory(): String?
}

/** 메모 초안과 엽서 보관함 (웹앱 Vault). */
interface VaultRepository {
    val vault: StateFlow<Vault>

    /** 저장소를 읽거나 쓰지 못했을 때의 안내 문구. 이때 변경은 화면에만 유지된다. */
    val storageError: StateFlow<String?>

    /** 저장소를 다시 읽는다. 읽었으면 true (웹앱 "저장소 다시 확인"). */
    suspend fun reload(): Boolean
    fun editDraft(date: String, text: String)
    fun saveCard(card: Postcard): Boolean
    fun deleteCard(id: String): Boolean
    fun clear()
}

/** 저장소가 바뀌면 다시 읽는 하루 기록. */
@OptIn(ExperimentalCoroutinesApi::class)
fun HealthSource.dayFlow(date: LocalDate): Flow<Load<Day?>> = repository.flatMapLatest { repo ->
    flow {
        emit(Load.Loading)
        emit(runCatching { Load.Ok(repo.getDay(date)) }.getOrElse { Load.Fail(it.message ?: "") })
    }
}
