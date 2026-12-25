package com.hill2play.replayhealth.feature.settings

import android.app.Activity
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.TextButton
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import com.hill2play.replayhealth.core.data.AppSettings
import com.hill2play.replayhealth.core.data.MetricGroup
import com.hill2play.replayhealth.core.designsystem.TextLink
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.hill2play.replayhealth.core.data.HealthMetric
import com.hill2play.replayhealth.core.data.HealthOverviewSource
import com.hill2play.replayhealth.core.data.HealthSource
import com.hill2play.replayhealth.core.data.MonthCount
import com.hill2play.replayhealth.core.data.Overview
import com.hill2play.replayhealth.core.data.OverviewMath
import com.hill2play.replayhealth.core.data.OverviewResult
import com.hill2play.replayhealth.core.designsystem.BodyText
import com.hill2play.replayhealth.core.designsystem.LocalReplayColors
import com.hill2play.replayhealth.core.designsystem.MessageCard
import com.hill2play.replayhealth.core.designsystem.ReplayButton
import com.hill2play.replayhealth.core.designsystem.ReplayType
import com.hill2play.replayhealth.core.designsystem.ScreenFrame
import com.hill2play.replayhealth.core.designsystem.Small
import com.hill2play.replayhealth.core.model.ConnectionState
import com.hill2play.replayhealth.core.model.SourcePref
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.YearMonth
import javax.inject.Inject

/** 카드 하나의 상태. 값이 없으면(키 없음) 아직 읽지 않음, null이면 읽는 중. */
typealias Cards = Map<HealthMetric, OverviewResult?>

@HiltViewModel
class HealthDataViewModel @Inject constructor(
    private val overview: HealthOverviewSource,
    private val settings: AppSettings,
    health: HealthSource,
) : ViewModel() {
    val connection = health.connection
    val sourcePref = health.sourcePref
    val selected: StateFlow<List<HealthMetric>> = settings.dashboardMetrics

    /** 권한이 있는 종류(전체 중). null이면 아직 모르거나 연결 전. */
    private val _granted = MutableStateFlow<Set<HealthMetric>?>(null)
    val granted: StateFlow<Set<HealthMetric>?> = _granted.asStateFlow()

    private val _cards = MutableStateFlow<Cards>(emptyMap())
    val cards: StateFlow<Cards> = _cards.asStateFlow()

    private var checked = false

    /** 권한을 확인하고 [metrics] 중 아직 읽지 않은 종류를 읽는다. 종류마다 따로 읽어 먼저 끝난 것부터 보여 준다. */
    fun load(metrics: Collection<HealthMetric>) {
        viewModelScope.launch {
            if (!checked) {
                val g = runCatching { overview.granted() }.getOrNull() ?: return@launch
                _granted.value = g
                checked = true
            }
            readMissing(metrics)
        }
    }

    private fun readMissing(metrics: Collection<HealthMetric>) {
        val g = _granted.value ?: return
        metrics.filter { it !in _cards.value }.forEach { m ->
            if (m !in g) { _cards.update { it + (m to OverviewResult.NoPermission) }; return@forEach }
            _cards.update { it + (m to null) }
            viewModelScope.launch { val r = overview.overview(m); _cards.update { it + (m to r) } }
        }
    }

    /** 권한을 요청하고, 새로 허용된 종류를 다시 읽는다. */
    fun request(activity: Activity, metrics: Set<HealthMetric>) {
        viewModelScope.launch {
            val g = runCatching { overview.request(activity, metrics) }.getOrNull() ?: return@launch
            _granted.value = g
            _cards.update { c -> c.filterKeys { !(it in g && c[it] == OverviewResult.NoPermission) } }
            readMissing(metrics)
        }
    }

    fun add(activity: Activity?, m: HealthMetric) {
        settings.setDashboardMetrics(selected.value + m)
        val g = _granted.value
        if (activity != null && g != null && m !in g) request(activity, setOf(m)) else readMissing(listOf(m))
    }

    fun remove(m: HealthMetric) {
        if (selected.value.size > 1) settings.setDashboardMetrics(selected.value - m)
    }

    fun move(m: HealthMetric, by: Int) = settings.setDashboardMetrics(OverviewMath.move(selected.value, m, by))

    /** 목록만 기본으로 되돌린다. 받은 권한은 그대로 둔다. */
    fun reset() = settings.setDashboardMetrics(HealthMetric.DEFAULT)
}

/**
 * 설정 > 내 건강 데이터. Samsung Health에 어떤 기록이 얼마나 있는지 한눈에 본다.
 * 기본 5종(걸음·활동 요약·운동·심박·오른 층수). 오른쪽 위 "편집"에서 빼고 더하고 순서를 바꾼다.
 */
@Composable
fun HealthDataScreen(onBack: () -> Unit, onConnection: () -> Unit) {
    val vm: HealthDataViewModel = hiltViewModel()
    val connection by vm.connection.collectAsStateWithLifecycle()
    val pref by vm.sourcePref.collectAsStateWithLifecycle()
    val granted by vm.granted.collectAsStateWithLifecycle()
    val cards by vm.cards.collectAsStateWithLifecycle()
    val selected by vm.selected.collectAsStateWithLifecycle()
    val activity = LocalContext.current as? Activity
    val connected = connection == ConnectionState.Connected
    var editing by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(connected, selected, editing) {
        // 편집 중에는 추가할 수 있는 종류의 기록 유무도 보여 주려고 전체를 읽는다.
        if (connected) vm.load(if (editing) HealthMetric.entries else selected)
    }
    // 편집 중 뒤로 가기 → 편집만 끝낸다.
    BackHandler(enabled = editing) { editing = false }

    if (editing) {
        EditMetrics(
            selected = selected, granted = granted, cards = cards,
            onDone = { editing = false },
            onMove = vm::move, onRemove = vm::remove,
            onAdd = { vm.add(activity, it) }, onReset = vm::reset,
        )
        return
    }

    ScreenFrame("내 건강 데이터", eyebrow = "MY HEALTH DATA", onBack = onBack) {
        Small("Samsung Health에 있는 내 기록의 종류와 양을 한눈에 봐요. 이 기기에서 읽기만 하고 저장하거나 보내지 않아요.")
        if (!connected) {
            MessageCard("Samsung Health 연결이 필요해요", source = null) {
                BodyText("연결하면 내 기록의 기간과 양을 볼 수 있어요.")
            }
            ReplayButton("연결과 기록 안내", onConnection, secondary = true)
            return@ScreenFrame
        }
        if (pref == SourcePref.SAMPLE) Small("데이터 출처가 샘플이어도 이 화면은 Samsung Health의 내 기록을 보여 드려요.")
        TextLink("편집 · 보여 줄 데이터 고르기", { editing = true }, Modifier.align(Alignment.End))

        val missing = granted?.let { g -> selected.filter { it !in g } }.orEmpty()
        if (missing.isNotEmpty()) {
            MessageCard("읽기 권한이 필요해요", source = null) {
                BodyText("${missing.joinToString(", ") { it.label }} 기록을 보려면 Samsung Health의 읽기 권한이 필요해요. 기간과 양을 보여 주는 데만 써요.")
            }
            ReplayButton("권한 허용하기", { activity?.let { vm.request(it, missing.toSet()) } })
        }

        selected.forEach { m -> MetricCard(m, if (granted == null) null else cards[m]) }
        Small("웰니스 목적의 정보이며 의료 판단에 쓰지 않아요.", Modifier.padding(horizontal = 4.dp))
    }
}

/** 편집: 보여 주는 중(순서 바꾸기·빼기) + 추가할 수 있어요(묶음별) + 기본으로 되돌리기. 바꾸면 바로 저장된다. */
@Composable
private fun EditMetrics(
    selected: List<HealthMetric>,
    granted: Set<HealthMetric>?,
    cards: Cards,
    onDone: () -> Unit,
    onMove: (HealthMetric, Int) -> Unit,
    onRemove: (HealthMetric) -> Unit,
    onAdd: (HealthMetric) -> Unit,
    onReset: () -> Unit,
) {
    val c = LocalReplayColors.current
    ScreenFrame("보여 줄 데이터", eyebrow = "MY HEALTH DATA", onBack = onDone) {
        Small("바꾸면 바로 저장돼요. 다른 종류를 추가할 때는 그 종류의 읽기 권한만 물어봐요.")

        Text("보여 주는 중", style = ReplayType.eyebrow, color = c.muted, modifier = Modifier.padding(top = 8.dp, start = 4.dp).semantics { heading() })
        selected.forEachIndexed { i, m ->
            EditRow(m, status(m, granted, cards)) {
                SmallAction("위로", enabled = i > 0) { onMove(m, -1) }
                SmallAction("아래로", enabled = i < selected.lastIndex) { onMove(m, +1) }
                SmallAction("빼기", enabled = selected.size > 1) { onRemove(m) }
            }
        }

        val others = HealthMetric.entries.filter { it !in selected }
        if (others.isNotEmpty()) {
            Text("추가할 수 있어요", style = ReplayType.eyebrow, color = c.muted, modifier = Modifier.padding(top = 12.dp, start = 4.dp).semantics { heading() })
            MetricGroup.entries.forEach { g ->
                val inGroup = others.filter { it.group == g }
                if (inGroup.isEmpty()) return@forEach
                Small(g.label, Modifier.padding(start = 4.dp, top = 4.dp))
                inGroup.forEach { m -> EditRow(m, status(m, granted, cards)) { SmallAction("추가") { onAdd(m) } } }
            }
        }

        TextLink("기본으로 되돌리기", onReset)
        ReplayButton("완료", onDone)
    }
}

@Composable
private fun EditRow(metric: HealthMetric, status: String, actions: @Composable () -> Unit) {
    val c = LocalReplayColors.current
    // 기록이 없는 종류는 흐리게
    val dim = status == "기록 없음"
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp).clip(RoundedCornerShape(14.dp)).background(c.soft)
            .padding(start = 16.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).semantics(mergeDescendants = true) {}) {
            Text(metric.label, style = ReplayType.body, color = if (dim) c.muted else c.ink)
            Text(status, style = ReplayType.small, color = c.muted)
        }
        actions()
    }
}

@Composable
private fun SmallAction(label: String, enabled: Boolean = true, onClick: () -> Unit) {
    TextButton(onClick = onClick, enabled = enabled, modifier = Modifier.heightIn(min = 48.dp)) {
        Text(label, style = ReplayType.label)
    }
}

/** 편집 화면 각 줄의 상태 문구. */
private fun status(m: HealthMetric, granted: Set<HealthMetric>?, cards: Cards): String = when {
    granted == null -> "확인 중…"
    m !in granted -> "권한 필요"
    else -> when (val r = cards[m]) {
        null -> "확인 중…"
        is OverviewResult.Ok -> "${OverviewMath.date(r.overview.first)}부터 · 기록일 ${"%,d".format(r.overview.days)}일"
        OverviewResult.NoData -> "기록 없음"
        OverviewResult.NoPermission -> "권한 필요"
        is OverviewResult.Fail -> "읽지 못했어요"
    }
}

@Composable
private fun MetricCard(metric: HealthMetric, result: OverviewResult?) {
    val c = LocalReplayColors.current
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(c.soft).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(metric.label, style = ReplayType.label, color = c.primary, modifier = Modifier.semantics { heading() })
        when (result) {
            null -> Small("불러오는 중…")
            OverviewResult.NoPermission -> Small("권한 필요")
            OverviewResult.NoData -> Small("기록 없음")
            is OverviewResult.Fail -> Small("읽지 못했어요: ${result.message}")
            is OverviewResult.Ok -> OverviewBody(result.overview)
        }
    }
}

@Composable
private fun OverviewBody(o: Overview) {
    val c = LocalReplayColors.current
    Text(
        "${OverviewMath.date(o.first)} ~ ${OverviewMath.date(o.last)} · 기록일 ${"%,d".format(o.days)}일",
        style = ReplayType.body, color = c.ink,
    )
    MonthStrip(o.months)
    o.note?.let { Small(it) }
    o.recent.forEach { (label, value) ->
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, style = ReplayType.small, color = c.muted)
            Text(value, style = ReplayType.small, color = c.ink)
        }
    }
}

/** 월별 기록일 막대 (첫 기록 달 ~ 마지막 기록 달). 막대 높이 = 그달 기록일 / 그달 일수. */
@Composable
private fun MonthStrip(months: List<MonthCount>) {
    if (months.isEmpty()) return
    val c = LocalReplayColors.current
    val described = months.count { it.days > 0 }
    val busiest = months.maxBy { it.days }
    val description = "월별 기록일 막대. ${months.size}개월 중 ${described}개월에 기록. " +
        "가장 많은 달 ${busiest.month.year}년 ${busiest.month.monthValue}월 ${busiest.days}일."
    Column(Modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = description }) {
        Canvas(Modifier.fillMaxWidth().height(40.dp)) {
            val gap = if (months.size > 60) 1f else 2f
            val w = ((size.width - gap * (months.size - 1)) / months.size).coerceAtLeast(1f)
            months.forEachIndexed { i, m ->
                val x = i * (w + gap)
                val frac = m.days.toFloat() / m.month.lengthOfMonth()
                // 기록이 없는 달은 바닥선만
                val h = if (m.days == 0) 1.5f else (size.height * frac).coerceAtLeast(3f)
                drawRect(if (m.days == 0) c.muted.copy(alpha = 0.35f) else c.bar, Offset(x, size.height - h), Size(w, h))
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 2.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            Small(label(months.first().month))
            if (months.size > 1) Small(label(months.last().month))
        }
    }
}

private fun label(m: YearMonth) = "${m.year}.${"%02d".format(m.monthValue)}"
