package com.hill2play.replayhealth.feature.day

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hill2play.replayhealth.core.designsystem.Axis
import com.hill2play.replayhealth.core.designsystem.BarChart
import com.hill2play.replayhealth.core.designsystem.BodyText
import com.hill2play.replayhealth.core.designsystem.Failed
import com.hill2play.replayhealth.core.designsystem.Loading
import com.hill2play.replayhealth.core.designsystem.LocalReplayColors
import com.hill2play.replayhealth.core.designsystem.MessageCard
import com.hill2play.replayhealth.core.designsystem.Metric
import com.hill2play.replayhealth.core.designsystem.MonthCalendar
import com.hill2play.replayhealth.core.designsystem.NoRecord
import com.hill2play.replayhealth.core.designsystem.ReplayButton
import com.hill2play.replayhealth.core.designsystem.ReplayType
import com.hill2play.replayhealth.core.designsystem.ScreenFrame
import com.hill2play.replayhealth.core.designsystem.Small
import com.hill2play.replayhealth.core.designsystem.distanceLabel
import com.hill2play.replayhealth.core.domain.DayStats
import com.hill2play.replayhealth.core.model.FlowMode
import com.hill2play.replayhealth.core.model.Load
import kotlinx.coroutines.delay
import java.time.LocalDate
import java.time.YearMonth

// ---------------------------------------------------------------- 날짜 상세 (B02)

@Composable
fun DayDetailScreen(
    onBack: () -> Unit,
    onSelect: (LocalDate) -> Unit,
    onReplay: () -> Unit,
    onExplore: () -> Unit,
) {
    val vm: DayDetailViewModel = hiltViewModel()
    val date = vm.date
    val day by vm.day.collectAsStateWithLifecycle()
    val recorded by vm.recorded.collectAsStateWithLifecycle()
    val isToday by vm.isToday.collectAsStateWithLifecycle()
    val c = LocalReplayColors.current
    val loaded = (day as? Load.Ok)?.value
    ScreenFrame(if (loaded != null) DayStats.dateLabel(date) else "기록이 없는 날짜예요", onBack = onBack) {
        when (val d = day) {
            Load.Loading -> Loading()
            is Load.Fail -> Failed(d.message)
            is Load.Ok -> {
                val v = d.value
                if (v == null) {
                    NoRecord(onExplore)
                } else {
                    MonthCalendar(YearMonth.from(date), recorded, date, onSelect)
                    if (isToday) Small("오늘 기록은 아직 쌓이는 중이에요. 하루가 끝나면 숫자가 달라질 수 있어요.")
                    Metric(DayStats.total(v.hours))
                    val missing = DayStats.hasMissing(v)
                    Small("${if (missing) "확인된 기록 합계" else "하루 총 걸음"} · ${v.distanceLabel() ?: "거리 기록 없음"}")
                    val p = DayStats.peak(v.hours)
                    MessageCard("가장 활발했던 시간") {
                        BodyText(if (p != null) "${p.hour}시부터 ${p.hour + 1}시까지 ${DayStats.number(p.steps)}보를 걸었어요." else "시간별 기록이 없어요.")
                    }
                    if (missing) Text("일부 시간의 기록이 없어요. 누락은 0보와 구분합니다.", style = ReplayType.body, color = c.muted)
                    ReplayButton("시간별로 다시 보기", onReplay)
                }
            }
        }
    }
}

// ---------------------------------------------------------------- 리플레이 (A02 · B03)

@Composable
fun ReplayScreen(
    onBack: () -> Unit,
    onNext: () -> Unit,
    onPostcard: () -> Unit,
    onExplore: () -> Unit,
) {
    val vm: ReplayViewModel = hiltViewModel()
    val mode = vm.mode
    val day by vm.day.collectAsStateWithLifecycle()
    val c = LocalReplayColors.current
    var hour by rememberSaveable { mutableIntStateOf(0) }
    var playing by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(playing) {
        while (playing) {
            delay(700)
            if (hour >= 23) playing = false else hour += 1
        }
    }

    ScreenFrame(if (mode == FlowMode.A) "그날의 걸음을 따라" else "하루를 자세히 들여다보기", onBack = onBack) {
        when (val d = day) {
            Load.Loading -> Loading()
            is Load.Fail -> Failed(d.message)
            is Load.Ok -> {
                val v = d.value ?: return@ScreenFrame NoRecord(onExplore)
                Text(DayStats.dateLabel(v.date), style = ReplayType.label, color = c.muted)
                Metric(DayStats.total(v.hours))
                Small((if (DayStats.hasMissing(v)) "확인된 기록 합계" else "하루 총 걸음") + (v.distanceLabel()?.let { " · $it" } ?: ""))

                val max = DayStats.peak(v.hours)?.steps ?: 1
                Small("시간별 걸음수 · 최대 ${DayStats.number(max)}보", Modifier.padding(top = 12.dp))
                BarChart(
                    values = v.hours,
                    selected = hour,
                    dimAfterSelected = mode == FlowMode.A,
                    onSelect = { playing = false; hour = it },
                    description = DayStats.peak(v.hours)?.let { "시간별 걸음 그래프. 가장 활발했던 시간 ${it.hour}시 ${DayStats.number(it.steps)}보. 아래 시간 선택으로 한 시간씩 들을 수 있어요." }
                        ?: "시간별 걸음 그래프. 기록이 없어요.",
                )
                Axis(listOf("00시", "06시", "12시", "18시", "24시"))
                Small("시간 선택 · ${hour}시", Modifier.padding(top = 12.dp))
                Slider(
                    value = hour.toFloat(),
                    onValueChange = { playing = false; hour = it.toInt() },
                    valueRange = 0f..23f,
                    steps = 22,
                    modifier = Modifier.semantics {
                        contentDescription = "시간 선택"
                        // 움직일 때마다 "14시, 2,060보"처럼 읽는다.
                        stateDescription = "${hour}시, " + (v.hours[hour]?.let { "${DayStats.number(it)}보" } ?: "기록 없음")
                    },
                    colors = SliderDefaults.colors(thumbColor = c.primary, activeTrackColor = c.primary, inactiveTrackColor = c.soft),
                )
                val value = v.hours[hour]
                MessageCard(
                    "$hour~${hour + 1}시 · " + (if (value == null) "기록 없음" else "${DayStats.number(value)}보"),
                    source = if (value == null) "이 구간은 합산에서 제외합니다." else "선택한 1시간의 기록",
                ) { BodyText(DayStats.hourMessage(v, hour)) }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ReplayButton(
                        if (playing) "일시정지" else if (hour == 23) "다시 재생" else "자동 재생",
                        { if (hour == 23) hour = 0; playing = !playing },
                        Modifier.weight(1f), secondary = true,
                    )
                    ReplayButton("최고 구간", { playing = false; hour = DayStats.peak(v.hours)?.hour ?: 0 }, Modifier.weight(1f), secondary = true)
                }
                ReplayButton(if (mode == FlowMode.A) "이날의 기억 남기기" else "이날을 엽서로 남기기", { playing = false; onNext() })
                ReplayButton("바로 엽서 보기", { playing = false; onPostcard() }, secondary = true)
                Small("전체 재생 약 17초 · 슬라이더로 직접 이동할 수 있어요.")
            }
        }
    }
}
