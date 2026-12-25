package com.hill2play.replayhealth.core.data

import kotlinx.coroutines.flow.StateFlow
import java.time.LocalDateTime

/** 앱이 예기치 않게 꺼졌을 때 남긴 기록 하나. 이 기기 안에만 있고 백업·전송하지 않는다. */
data class CrashReport(
    val id: String,
    val time: LocalDateTime,
    /** 예외 이름과 메시지 (스택 트레이스 첫 줄) */
    val headline: String,
    /** 앱 버전·기기·스레드·스택 트레이스 전체 */
    val text: String,
)

/** 크래시 기록. 구현은 `app` 모듈(파일 저장). */
interface CrashReports {
    /** 아직 알리지 않은 크래시 수 (앱 시작 때 센다). */
    val unseen: StateFlow<Int>

    /** 지금까지의 크래시를 알린 것으로 표시한다. */
    fun markSeen()

    /** 최근 것부터. */
    suspend fun list(): List<CrashReport>

    suspend fun clear()
}
