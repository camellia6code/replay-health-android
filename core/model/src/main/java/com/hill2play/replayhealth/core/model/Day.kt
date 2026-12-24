package com.hill2play.replayhealth.core.model

import java.time.LocalDate

/** 데이터 출처. 웹앱 `Day.source` 대응. */
enum class Source { SAMPLE, SAMSUNG_HEALTH }

/**
 * 하루치 기록. 웹앱 `lib/health.ts`의 `Day`와 같은 모양이다.
 *
 * @property hours 항상 24칸. `null` = 그 시간의 기록 없음(0보와 다름).
 * @property distanceKm 일별 거리, 기록이 없으면 `null`.
 */
data class Day(
    val date: LocalDate,
    val hours: List<Int?>,
    val distanceKm: Double?,
    val source: Source,
) {
    init {
        require(hours.size == 24) { "hours must have 24 entries" }
    }
}

/** 탐색 화면의 월별 막대·달력에 쓰는 하루 합계. */
data class DayTotal(val date: LocalDate, val steps: Int)

/** 웹앱 `lib/storage.ts`의 `Card` (version 1). */
data class Postcard(
    val id: String,
    val date: String,
    val memory: String,
    val summary: String,
    val savedAt: String,
    val version: Int = 1,
)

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

/** A안(기억 홈 중심) / B안(탐색 중심). 웹앱 `mode=a|b`. */
enum class FlowMode {
    A, B;

    val key: String get() = name.lowercase()

    companion object {
        fun of(value: String?): FlowMode = if (value == "b") B else A
    }
}
