package com.hill2play.replayhealth.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hill2play.replayhealth.AppViewModel
import com.hill2play.replayhealth.data.SampleData
import com.hill2play.replayhealth.data.nearestMonthWithRecords
import com.hill2play.replayhealth.data.recommend
import com.hill2play.replayhealth.domain.DayStats
import com.hill2play.replayhealth.domain.RecommendationEngine
import com.hill2play.replayhealth.model.Day
import com.hill2play.replayhealth.model.DayTotal
import com.hill2play.replayhealth.model.FlowMode
import com.hill2play.replayhealth.model.Source
import com.hill2play.replayhealth.ui.ScreenFrame
import com.hill2play.replayhealth.ui.components.Axis
import com.hill2play.replayhealth.ui.components.BarChart
import com.hill2play.replayhealth.ui.components.BodyText
import com.hill2play.replayhealth.ui.components.Landscape
import com.hill2play.replayhealth.ui.components.MessageCard
import com.hill2play.replayhealth.ui.components.Metric
import com.hill2play.replayhealth.ui.components.MonthCalendar
import com.hill2play.replayhealth.ui.components.ReplayButton
import com.hill2play.replayhealth.ui.components.Small
import com.hill2play.replayhealth.ui.components.TextLink
import com.hill2play.replayhealth.ui.theme.LocalReplayColors
import com.hill2play.replayhealth.ui.theme.ReplayType
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.YearMonth

/** 데이터를 읽는 동안·실패했을 때의 공통 표시. */
sealed interface Load<out T> {
    data object Loading : Load<Nothing>
    data class Ok<T>(val value: T) : Load<T>
    data class Fail(val message: String) : Load<Nothing>
}

@Composable
fun Loading() = BodyText("기록을 준비하고 있어요.", LocalReplayColors.current.muted)

@Composable
fun Failed(message: String) = MessageCard("기록을 읽지 못했어요", source = message) {
    BodyText("잠시 후 다시 시도하거나 연결 안내 화면을 확인해 주세요.")
}

fun Day.distanceLabel(): String? = distanceKm?.let { DayStats.distance(it) }

// ---------------------------------------------------------------- 기억 홈 (A01)

@Composable
fun HomeScreen(vm: AppViewModel, onReplay: (LocalDate) -> Unit, onExplore: (YearMonth?) -> Unit, onStates: () -> Unit) {
    val repo by vm.repository.collectAsStateWithLifecycle()
    val c = LocalReplayColors.current
    val rec by produceState<Load<RecommendationEngine.Recommendation>>(Load.Loading, repo) {
        value = runCatching { Load.Ok(repo.recommend()) }.getOrElse { Load.Fail(it.message ?: "") }
    }
    ScreenFrame("오늘, 꺼내볼 기억", eyebrow = "A MOMENT FROM YOUR PAST") {
        Text("1년 전 오늘의 나를 만나보세요.", style = ReplayType.body, color = c.muted)
        when (val r = rec) {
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
                        val ref = if (repo.source == Source.SAMPLE) " · 예시 기준일 ${DayStats.dotted(SampleData.referenceToday)}" else ""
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

// ---------------------------------------------------------------- 탐색 (B01)

@Composable
fun ExploreScreen(
    vm: AppViewModel,
    month: YearMonth?,
    date: LocalDate?,
    onChange: (YearMonth, LocalDate?) -> Unit,
    onDetail: (LocalDate) -> Unit,
) {
    val repo by vm.repository.collectAsStateWithLifecycle()
    val c = LocalReplayColors.current
    val scope = rememberCoroutineScope()
    val shownMonth = month ?: YearMonth.from(if (repo.source == Source.SAMPLE) LocalDate.parse("2025-09-01") else repo.today())
    var asCalendar by rememberSaveable { mutableStateOf(false) }
    val totals by produceState<Load<List<DayTotal>>>(Load.Loading, repo, shownMonth) {
        value = runCatching { Load.Ok(repo.getMonth(shownMonth)) }.getOrElse { Load.Fail(it.message ?: "") }
    }
    val isFutureNext = repo.source != Source.SAMPLE && !shownMonth.isBefore(YearMonth.from(repo.today()))

    ScreenFrame("어떤 날을 찾아볼까요?", eyebrow = "EXPLORE YOUR DAYS") {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            TextLink("이전", { onChange(shownMonth.minusMonths(1), null) })
            Text("${shownMonth.year}년 ${shownMonth.monthValue}월", style = ReplayType.h2.copy(fontSize = ReplayType.body.fontSize * 1.25f), color = c.ink)
            if (isFutureNext) Small("다음", Modifier.padding(8.dp), c.muted.copy(alpha = 0.4f))
            else TextLink("다음", { onChange(shownMonth.plusMonths(1), null) })
        }
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(c.soft).padding(4.dp)) {
            listOf("그래프" to false, "달력" to true).forEach { (label, cal) ->
                val on = asCalendar == cal
                Box(
                    Modifier.weight(1f).heightIn(min = 44.dp).clip(RoundedCornerShape(10.dp))
                        .background(if (on) c.bg else c.soft).clickable { asCalendar = cal },
                    contentAlignment = Alignment.Center,
                ) { Text(label, style = ReplayType.label.copy(fontWeight = null), color = if (on) c.ink else c.muted) }
            }
        }
        Small(if (repo.source == Source.SAMPLE) "샘플 날짜만 선택할 수 있어요 · 빈 날짜는 기록 없음" else "빈 날짜는 기록 없음")

        when (val t = totals) {
            Load.Loading -> Loading()
            is Load.Fail -> Failed(t.message)
            is Load.Ok -> {
                val byDate = t.value.associateBy { it.date }
                val chosen = (date?.let { byDate[it] }) ?: t.value.maxByOrNull { it.date }
                if (asCalendar) {
                    MonthCalendar(shownMonth, byDate.keys, chosen?.date) { onChange(shownMonth, it) }
                } else {
                    val dates = DayStats.monthDates(shownMonth)
                    BarChart(
                        values = dates.map { byDate[it]?.steps },
                        selected = chosen?.let { dates.indexOf(it.date) },
                        missingAsEmpty = true,
                        onSelect = { i -> if (dates[i] in byDate) onChange(shownMonth, dates[i]) },
                        description = "${shownMonth.monthValue}월 일별 걸음수",
                    )
                    Axis(listOf("1일", "15일", "${shownMonth.lengthOfMonth()}일"))
                }
                if (chosen != null) {
                    val day by produceState<Day?>(null, repo, chosen.date) { value = runCatching { repo.getDay(chosen.date) }.getOrNull() }
                    MessageCard("선택한 날 · ${chosen.date}", source = if (repo.source == Source.SAMPLE) "샘플 건강 기록" else "Samsung Health 기록") {
                        val dist = day?.distanceLabel()?.let { " · $it" } ?: ""
                        BodyText("${DayStats.number(chosen.steps)}보$dist")
                        BodyText("이날의 시간별 기록을 살펴보세요.")
                    }
                    ReplayButton("선택한 하루 자세히 보기", { onDetail(chosen.date) })
                } else {
                    MessageCard("이달에는 기록이 없어요", source = "기록이 있는 가장 가까운 달로 이동할 수 있어요.") {
                        BodyText("다른 달을 선택해 주세요.")
                        ReplayButton("기록이 있는 달로 이동", {
                            scope.launch { repo.nearestMonthWithRecords(shownMonth)?.let { onChange(it, null) } }
                        }, secondary = true)
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------- 날짜 상세 (B02)

@Composable
fun DayDetailScreen(
    vm: AppViewModel,
    date: LocalDate,
    onBack: () -> Unit,
    onSelect: (LocalDate) -> Unit,
    onReplay: () -> Unit,
    onExplore: () -> Unit,
) {
    val repo by vm.repository.collectAsStateWithLifecycle()
    val c = LocalReplayColors.current
    val day by produceState<Load<Day?>>(Load.Loading, repo, date) {
        value = runCatching { Load.Ok(repo.getDay(date)) }.getOrElse { Load.Fail(it.message ?: "") }
    }
    val recorded by produceState(emptySet<LocalDate>(), repo, date) {
        value = runCatching { repo.getMonth(YearMonth.from(date)).map { it.date }.toSet() }.getOrDefault(emptySet())
    }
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

@Composable
fun NoRecord(onExplore: () -> Unit) {
    MessageCard("이 날짜는 아직 기록이 없어요") {
        ReplayButton("기록이 있는 날짜 찾기", onExplore)
    }
}

// ---------------------------------------------------------------- 리플레이 (A02 · B03)

@Composable
fun ReplayScreen(
    vm: AppViewModel,
    date: LocalDate,
    mode: FlowMode,
    onBack: () -> Unit,
    onNext: () -> Unit,
    onPostcard: () -> Unit,
    onExplore: () -> Unit,
) {
    val repo by vm.repository.collectAsStateWithLifecycle()
    val c = LocalReplayColors.current
    val day by produceState<Load<Day?>>(Load.Loading, repo, date) {
        value = runCatching { Load.Ok(repo.getDay(date)) }.getOrElse { Load.Fail(it.message ?: "") }
    }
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
                    description = "시간별 걸음수",
                )
                Axis(listOf("00시", "06시", "12시", "18시", "24시"))
                Small("시간 선택 · ${hour}시", Modifier.padding(top = 12.dp))
                Slider(
                    value = hour.toFloat(),
                    onValueChange = { playing = false; hour = it.toInt() },
                    valueRange = 0f..23f,
                    steps = 22,
                    modifier = Modifier.semantics { contentDescription = "시간 선택" },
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
