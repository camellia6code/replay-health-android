package com.hill2play.replayhealth.core.model

/** 화면이 데이터를 읽는 동안·실패했을 때의 공통 상태. */
sealed interface Load<out T> {
    data object Loading : Load<Nothing>
    data class Ok<T>(val value: T) : Load<T>
    data class Fail(val message: String) : Load<Nothing>
}

/** Samsung Health 연결 상태. 웹앱 `/states` 화면의 실제 버전. */
sealed interface ConnectionState {
    data object Checking : ConnectionState
    data object Connected : ConnectionState
    data object NeedPermission : ConnectionState
    data class PlatformIssue(val code: Int?, val message: String, val resolvable: Boolean) : ConnectionState
    data class Failed(val message: String) : ConnectionState
}

/** 데이터 출처 선택. AUTO: 연결되면 Samsung Health, 아니면 샘플. */
enum class SourcePref { AUTO, SAMPLE }
