package com.hill2play.replayhealth.feature.explore

import androidx.compose.foundation.background
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import com.hill2play.replayhealth.core.data.HealthSource
import com.hill2play.replayhealth.core.data.nearestMonthWithRecords
import com.hill2play.replayhealth.core.designsystem.Axis
import com.hill2play.replayhealth.core.designsystem.BarChart
import com.hill2play.replayhealth.core.designsystem.BodyText
import com.hill2play.replayhealth.core.designsystem.Failed
import com.hill2play.replayhealth.core.designsystem.Loading
import com.hill2play.replayhealth.core.designsystem.LocalReplayColors
import com.hill2play.replayhealth.core.designsystem.MessageCard
import com.hill2play.replayhealth.core.designsystem.MonthCalendar
import com.hill2play.replayhealth.core.designsystem.ReplayButton
import com.hill2play.replayhealth.core.designsystem.ReplayType
import com.hill2play.replayhealth.core.designsystem.ScreenFrame
import com.hill2play.replayhealth.core.designsystem.Small
import com.hill2play.replayhealth.core.designsystem.TextLink
import com.hill2play.replayhealth.core.designsystem.distanceLabel
import com.hill2play.replayhealth.core.domain.DayStats
import com.hill2play.replayhealth.core.model.Day
import com.hill2play.replayhealth.core.model.DayTotal
import com.hill2play.replayhealth.core.model.Load
import com.hill2play.replayhealth.core.model.Source
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.YearMonth
import javax.inject.Inject

data class ExploreUiState(
    val source: Source = Source.SAMPLE,
    val month: YearMonth = YearMonth.now(),
    val canGoNext: Boolean = true,
    val totals: Load<List<DayTotal>> = Load.Loading,
    val chosen: DayTotal? = null,
    val chosenDay: Day? = null,
)

/** 경로 인자 `explore?month=&date=` 는 Navigation이 SavedStateHandle에 넣어 준다. */
@HiltViewModel
class ExploreViewModel @Inject constructor(
    private val health: HealthSource,
    saved: SavedStateHandle,
) : ViewModel() {
    private val month: YearMonth? = saved.get<String>("month")?.takeIf { it.isNotEmpty() }?.let(YearMonth::parse)
    private val date: LocalDate? = saved.get<String>("date")?.takeIf { it.isNotEmpty() }?.let(LocalDate::parse)
    private val _state = MutableStateFlow(ExploreUiState())
    val state: StateFlow<ExploreUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            health.repository.collectLatest { repo ->
                val today = repo.today()
                val m = month ?: YearMonth.from(if (repo.source == Source.SAMPLE) LocalDate.parse("2025-09-01") else today)
                _state.value = ExploreUiState(
                    source = repo.source, month = m,
                    canGoNext = repo.source == Source.SAMPLE || m.isBefore(YearMonth.from(today)),
                )
                val totals = runCatching { repo.getMonth(m) }
                    .fold({ Load.Ok(it) }, { Load.Fail(it.message ?: "") })
                val list = (totals as? Load.Ok)?.value.orEmpty()
                // 날짜를 고르지 않았으면 그 달의 가장 최근 기록일
                val chosen = list.firstOrNull { it.date == date } ?: list.maxByOrNull { it.date }
                _state.value = _state.value.copy(totals = totals, chosen = chosen)
                if (chosen != null) {
                    _state.value = _state.value.copy(chosenDay = runCatching { repo.getDay(chosen.date) }.getOrNull())
                }
            }
        }
    }

    suspend fun nearestMonth(): YearMonth? = health.repository.value.nearestMonthWithRecords(_state.value.month)
}

/** 탐색 (B01). */
@Composable
fun ExploreScreen(onChange: (YearMonth, LocalDate?) -> Unit, onDetail: (LocalDate) -> Unit) {
    val vm: ExploreViewModel = hiltViewModel()
    val s by vm.state.collectAsStateWithLifecycle()
    val c = LocalReplayColors.current
    var asCalendar by rememberSaveable { mutableStateOf(false) }
    var findNearest by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(findNearest) {
        if (findNearest) { vm.nearestMonth()?.let { onChange(it, null) }; findNearest = false }
    }

    ScreenFrame("어떤 날을 찾아볼까요?", eyebrow = "EXPLORE YOUR DAYS") {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            TextLink("이전", { onChange(s.month.minusMonths(1), null) }, label = "이전 달")
            Text("${s.month.year}년 ${s.month.monthValue}월", style = ReplayType.h2.copy(fontSize = ReplayType.body.fontSize * 1.25f), color = c.ink)
            if (!s.canGoNext) Small("다음", Modifier.padding(8.dp), c.muted.copy(alpha = 0.4f))
            else TextLink("다음", { onChange(s.month.plusMonths(1), null) }, label = "다음 달")
        }
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(c.soft).padding(4.dp).selectableGroup()) {
            listOf("그래프" to false, "달력" to true).forEach { (label, cal) ->
                val on = asCalendar == cal
                Box(
                    Modifier.weight(1f).heightIn(min = 44.dp).clip(RoundedCornerShape(10.dp))
                        .background(if (on) c.raised else c.soft)
                        .selectable(selected = on, role = Role.Tab) { asCalendar = cal },
                    contentAlignment = Alignment.Center,
                ) { Text(label, style = ReplayType.label.copy(fontWeight = null), color = if (on) c.ink else c.muted) }
            }
        }
        Small(if (s.source == Source.SAMPLE) "샘플 날짜만 선택할 수 있어요 · 빈 날짜는 기록 없음" else "빈 날짜는 기록 없음")

        when (val t = s.totals) {
            Load.Loading -> Loading()
            is Load.Fail -> Failed(t.message)
            is Load.Ok -> {
                val byDate = t.value.associateBy { it.date }
                val chosen = s.chosen
                if (asCalendar) {
                    MonthCalendar(s.month, byDate.keys, chosen?.date) { onChange(s.month, it) }
                } else {
                    val dates = DayStats.monthDates(s.month)
                    BarChart(
                        values = dates.map { byDate[it]?.steps },
                        selected = chosen?.let { dates.indexOf(it.date) },
                        missingAsEmpty = true,
                        onSelect = { i -> if (dates[i] in byDate) onChange(s.month, dates[i]) },
                        description = buildString {
                            append("${s.month.monthValue}월 일별 걸음 그래프. 기록 있는 날 ${t.value.size}일")
                            t.value.maxByOrNull { it.steps }?.let { top ->
                                append(", 가장 많이 걸은 날 ${top.date.dayOfMonth}일 ${DayStats.number(top.steps)}보")
                            }
                            append(". 날짜는 달력 보기에서 고를 수 있어요.")
                        },
                    )
                    Axis(listOf("1일", "15일", "${s.month.lengthOfMonth()}일"))
                }
                if (chosen != null) {
                    MessageCard("선택한 날 · ${chosen.date}", source = if (s.source == Source.SAMPLE) "샘플 건강 기록" else "Samsung Health 기록") {
                        val dist = s.chosenDay?.distanceLabel()?.let { " · $it" } ?: ""
                        BodyText("${DayStats.number(chosen.steps)}보$dist")
                        BodyText("이날의 시간별 기록을 살펴보세요.")
                    }
                    ReplayButton("선택한 하루 자세히 보기", { onDetail(chosen.date) })
                } else {
                    MessageCard("이달에는 기록이 없어요", source = "기록이 있는 가장 가까운 달로 이동할 수 있어요.") {
                        BodyText("다른 달을 선택해 주세요.")
                        ReplayButton("기록이 있는 달로 이동", { findNearest = true }, secondary = true)
                    }
                }
            }
        }
    }
}
