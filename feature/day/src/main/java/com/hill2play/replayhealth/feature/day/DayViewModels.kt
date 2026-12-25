package com.hill2play.replayhealth.feature.day

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hill2play.replayhealth.core.data.HealthSource
import com.hill2play.replayhealth.core.data.dayFlow
import com.hill2play.replayhealth.core.model.Day
import com.hill2play.replayhealth.core.model.FlowMode
import com.hill2play.replayhealth.core.model.Load
import com.hill2play.replayhealth.core.model.Source
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import java.time.LocalDate
import java.time.YearMonth
import javax.inject.Inject

/** 날짜 상세 (B02). 경로 `days/{date}`. */
@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class DayDetailViewModel @Inject constructor(health: HealthSource, saved: SavedStateHandle) : ViewModel() {
    val date: LocalDate = LocalDate.parse(checkNotNull(saved.get<String>("date")))

    val day: StateFlow<Load<Day?>> = health.dayFlow(date)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), Load.Loading)

    /** 오늘(아직 진행 중인 하루)인지. 샘플은 기준일이 고정이라 해당 없음. */
    val isToday: StateFlow<Boolean> = health.repository.map { it.source != Source.SAMPLE && it.today() == date }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    /** 달력에 표시할, 같은 달의 기록이 있는 날짜. */
    val recorded: StateFlow<Set<LocalDate>> = health.repository.flatMapLatest { repo ->
        flow { emit(runCatching { repo.getMonth(YearMonth.from(date)).map { it.date }.toSet() }.getOrDefault(emptySet())) }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptySet())
}

/** 리플레이 (A02 · B03). 경로 `days/{date}/replay?mode=`. */
@HiltViewModel
class ReplayViewModel @Inject constructor(health: HealthSource, saved: SavedStateHandle) : ViewModel() {
    val date: LocalDate = LocalDate.parse(checkNotNull(saved.get<String>("date")))
    val mode: FlowMode = FlowMode.of(saved.get<String>("mode"))

    val day: StateFlow<Load<Day?>> = health.dayFlow(date)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), Load.Loading)
}
