package com.hill2play.replayhealth.core.designsystem

import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.hill2play.replayhealth.core.domain.DayStats
import com.hill2play.replayhealth.core.model.Day

/** 화면에서 알림(웹앱 `notice`)을 띄우는 통로. */
val LocalNotify = staticCompositionLocalOf<(String) -> Unit> { {} }

/**
 * 웹앱 화면 틀: eyebrow · 이전 · 제목(h1, 진입 시 접근성 포커스) · 본문.
 */
@Composable
fun ScreenFrame(
    title: String,
    eyebrow: String = "REPLAY / HEALTH",
    onBack: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val c = LocalReplayColors.current
    val focus = remember { FocusRequester() }
    LaunchedEffect(title) { runCatching { focus.requestFocus() } }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(Modifier.fillMaxWidth().heightIn(min = 24.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            Text(eyebrow, style = ReplayType.eyebrow, color = c.muted)
            if (onBack != null) TextLink("이전", onBack)
        }
        Text(
            title,
            style = ReplayType.h1,
            color = c.ink,
            modifier = Modifier.semantics { heading() }.focusRequester(focus).focusable(),
        )
        content()
    }
}

@Composable
fun Loading() = BodyText("기록을 준비하고 있어요.", LocalReplayColors.current.muted)

@Composable
fun Failed(message: String) = MessageCard("기록을 읽지 못했어요", source = message) {
    BodyText("잠시 후 다시 시도하거나 연결 안내 화면을 확인해 주세요.")
}

@Composable
fun NoRecord(onExplore: () -> Unit) {
    MessageCard("이 날짜는 아직 기록이 없어요") {
        ReplayButton("기록이 있는 날짜 찾기", onExplore)
    }
}

fun Day.distanceLabel(): String? = distanceKm?.let { DayStats.distance(it) }
