package com.hill2play.replayhealth.feature.home

import androidx.activity.compose.ReportDrawnWhen
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.hilt.navigation.compose.hiltViewModel
import com.hill2play.replayhealth.core.data.HealthSource
import com.hill2play.replayhealth.core.data.recommend
import com.hill2play.replayhealth.core.designsystem.Failed
import com.hill2play.replayhealth.core.designsystem.Landscape
import com.hill2play.replayhealth.core.designsystem.Loading
import com.hill2play.replayhealth.core.designsystem.LocalReplayColors
import com.hill2play.replayhealth.core.designsystem.MessageCard
import com.hill2play.replayhealth.core.designsystem.ReplayButton
import com.hill2play.replayhealth.core.designsystem.ReplayType
import com.hill2play.replayhealth.core.designsystem.ScreenFrame
import com.hill2play.replayhealth.core.designsystem.Small
import com.hill2play.replayhealth.core.designsystem.TextLink
import com.hill2play.replayhealth.core.designsystem.distanceLabel
import com.hill2play.replayhealth.core.domain.DayStats
import com.hill2play.replayhealth.core.domain.RecommendationEngine.Recommendation
import com.hill2play.replayhealth.core.model.Load
import com.hill2play.replayhealth.core.model.SampleData
import com.hill2play.replayhealth.core.model.Source
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn
import java.time.LocalDate
import java.time.YearMonth
import javax.inject.Inject

data class HomeUiState(val source: Source, val recommendation: Load<Recommendation>)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class HomeViewModel @Inject constructor(health: HealthSource) : ViewModel() {
    /** 앱을 켜 둔 채 자정이 지나면 "1년 전 오늘"이 바뀌어야 하므로, 화면에 돌아올 때 날짜를 다시 본다. */
    private val today = MutableStateFlow(LocalDate.now())

    fun onResume() { today.value = LocalDate.now() }

    val state: StateFlow<HomeUiState> = combine(health.repository, today) { repo, _ -> repo }.flatMapLatest { repo ->
        flow {
            emit(HomeUiState(repo.source, Load.Loading))
            emit(HomeUiState(repo.source, runCatching { Load.Ok(repo.recommend()) }.getOrElse { Load.Fail(it.message ?: "") }))
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HomeUiState(health.repository.value.source, Load.Loading))
}

/** 기억 홈 (A01). */
@Composable
fun HomeScreen(onReplay: (LocalDate) -> Unit, onExplore: (YearMonth?) -> Unit, onStates: () -> Unit) {
    val vm: HomeViewModel = hiltViewModel()
    LifecycleResumeEffect(Unit) {
        vm.onResume()
        onPauseOrDispose {}
    }
    val state by vm.state.collectAsStateWithLifecycle()
    // 추천 카드까지 나오면 "다 그려짐"을 알린다. 시스템이 앱 시작부터 쓸 수 있게 될 때까지의 시간을 기록한다(성능 측정).
    ReportDrawnWhen { state.recommendation !is Load.Loading }
    val c = LocalReplayColors.current
    ScreenFrame("오늘, 꺼내볼 기억", eyebrow = "A MOMENT FROM YOUR PAST") {
        Text("1년 전 오늘의 나를 만나보세요.", style = ReplayType.body, color = c.muted)
        when (val r = state.recommendation) {
            Load.Loading -> Loading()
            is Load.Fail -> Failed(r.message)
            is Load.Ok -> {
                val day = r.value.day
                if (day == null) {
                    MessageCard("아직 꺼내볼 기록이 없어요", source = "Samsung Health 걸음 기록이 필요해요.") {
                        ReplayButton("데이터 연결 안내", onStates, secondary = true)
                    }
                } else {
                    Column(
                        Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 8.dp).clip(RoundedCornerShape(24.dp)).background(c.soft).padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        Landscape()
                        val ref = if (state.source == Source.SAMPLE) " · 예시 기준일 ${DayStats.dotted(SampleData.referenceToday)}" else ""
                        Text("${r.value.reason}$ref", style = ReplayType.label, color = c.ink)
                        Text(DayStats.homeTitle(day), style = ReplayType.h2, color = c.ink)
                        val dist = day.distanceLabel()?.let { " · $it" } ?: ""
                        Text("${DayStats.dotted(day.date)} · ${DayStats.number(DayStats.total(day.hours))}보$dist", style = ReplayType.label, color = c.muted)
                        ReplayButton("그날 다시 보기", { onReplay(day.date) })
                    }
                }
                Small("다른 날이 궁금하다면")
                ReplayButton("날짜로 찾아보기", { onExplore(day?.date?.let(YearMonth::from)) }, secondary = true)
            }
        }
        Column(Modifier.padding(top = 25.dp, bottom = 12.dp)) {
            Text("기록은 숫자로,", style = ReplayType.serifNote, color = c.muted)
            Text("기억은 나의 언어로.", style = ReplayType.serifNote, color = c.muted)
        }
        TextLink("데이터 연결 안내", onStates)
    }
}
