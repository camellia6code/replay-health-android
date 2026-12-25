package com.hill2play.replayhealth.feature.settings

import android.app.Activity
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

/** 카드 하나의 상태. null이면 불러오는 중. */
typealias Cards = Map<HealthMetric, OverviewResult?>

@HiltViewModel
class HealthDataViewModel @Inject constructor(
    private val overview: HealthOverviewSource,
    health: HealthSource,
) : ViewModel() {
    val connection = health.connection
    val sourcePref = health.sourcePref

    /** 권한이 있는 종류. null이면 아직 모르거나 연결 전. */
    private val _granted = MutableStateFlow<Set<HealthMetric>?>(null)
    val granted: StateFlow<Set<HealthMetric>?> = _granted.asStateFlow()

    private val _cards = MutableStateFlow<Cards>(emptyMap())
    val cards: StateFlow<Cards> = _cards.asStateFlow()

    private var loaded = false

    fun load(force: Boolean = false) {
        if (loaded && !force) return
        loaded = true
        viewModelScope.launch {
            val g = runCatching { overview.granted() }.getOrNull()
            _granted.value = g
            if (g == null) { loaded = false; return@launch }
            _cards.value = HealthMetric.entries.associateWith { if (it in g) null else OverviewResult.NoPermission }
            // 종류마다 따로 읽어, 먼저 끝난 카드부터 보여 준다.
            g.forEach { m -> launch { val r = overview.overview(m); _cards.update { it + (m to r) } } }
        }
    }

    fun request(activity: Activity) {
        viewModelScope.launch {
            runCatching { overview.request(activity) }
            load(force = true)
        }
    }
}

/**
 * 설정 > 내 건강 데이터. Samsung Health에 어떤 기록이 얼마나 있는지 한눈에 본다.
 * v1.1: 걸음·활동 요약·운동·심박·오른 층수 5종 고정.
 */
@Composable
fun HealthDataScreen(onBack: () -> Unit, onConnection: () -> Unit) {
    val vm: HealthDataViewModel = hiltViewModel()
    val connection by vm.connection.collectAsStateWithLifecycle()
    val pref by vm.sourcePref.collectAsStateWithLifecycle()
    val granted by vm.granted.collectAsStateWithLifecycle()
    val cards by vm.cards.collectAsStateWithLifecycle()
    val activity = LocalContext.current as? Activity
    val connected = connection == ConnectionState.Connected
    LaunchedEffect(connected) { if (connected) vm.load() }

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

        val missing = granted?.let { g -> HealthMetric.entries.filter { it !in g } }.orEmpty()
        if (missing.isNotEmpty()) {
            MessageCard("읽기 권한이 필요해요", source = null) {
                BodyText("${missing.joinToString(", ") { it.label }} 기록을 보려면 Samsung Health의 읽기 권한이 필요해요. 기간과 양을 보여 주는 데만 써요.")
            }
            ReplayButton("권한 허용하기", { activity?.let(vm::request) })
        }

        HealthMetric.entries.forEach { m ->
            if (granted == null) MetricCard(m, null)
            else MetricCard(m, cards[m])
        }
        Small("웰니스 목적의 정보이며 의료 판단에 쓰지 않아요.", Modifier.padding(horizontal = 4.dp))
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
