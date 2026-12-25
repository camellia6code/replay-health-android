package com.hill2play.replayhealth.core.designsystem

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.hill2play.replayhealth.core.designsystem.R
import com.hill2play.replayhealth.core.domain.DayStats
import com.hill2play.replayhealth.core.model.Postcard
import java.time.LocalDate
import java.time.YearMonth

@Composable
fun ReplayButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, secondary: Boolean = false, enabled: Boolean = true) {
    val c = LocalReplayColors.current
    Box(
        modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(if (secondary) c.soft else c.primary)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            style = ReplayType.label,
            color = (if (secondary) c.ink else c.onPrimary).copy(alpha = if (enabled) 1f else 0.5f),
        )
    }
}

@Composable
fun TextLink(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    danger: Boolean = false,
    /** 화면 읽기 프로그램이 읽을 이름. 짧은 글자만으로 뜻이 모자랄 때(예: "이전" → "이전 달"). */
    label: String? = null,
) {
    val c = LocalReplayColors.current
    Text(
        text,
        modifier = modifier.heightIn(min = 48.dp).clickable(onClickLabel = label, onClick = onClick)
            .then(if (label != null) Modifier.semantics { contentDescription = label } else Modifier)
            .padding(vertical = 12.dp, horizontal = 4.dp),
        style = ReplayType.small.copy(fontSize = ReplayType.label.fontSize, textDecoration = TextDecoration.Underline),
        color = if (danger) c.danger else c.muted,
    )
}

@Composable
fun Small(text: String, modifier: Modifier = Modifier, color: Color? = null) {
    Text(text, modifier = modifier, style = ReplayType.small, color = color ?: LocalReplayColors.current.muted)
}

/** 웹앱 `Message` (제목 · 내용 · 출처). */
@Composable
fun MessageCard(title: String, source: String? = "기록에서 찾은 사실", content: @Composable ColumnScope.() -> Unit) {
    val c = LocalReplayColors.current
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(c.soft).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(title, style = ReplayType.label, color = c.primary)
        content()
        if (source != null) Small(source)
    }
}

@Composable
fun BodyText(text: String, color: Color? = null) {
    Text(text, style = ReplayType.body, color = color ?: LocalReplayColors.current.ink)
}

@Composable
fun Landscape(modifier: Modifier = Modifier) {
    Image(
        painter = painterResource(R.drawable.ic_landscape),
        contentDescription = "초록 언덕과 햇빛을 그린 가상 풍경",
        modifier = modifier.fillMaxWidth().aspectRatio(324f / 150f).clip(RoundedCornerShape(16.dp)),
        contentScale = ContentScale.FillBounds,
    )
}

@Composable
fun Metric(steps: Int) {
    val c = LocalReplayColors.current
    Row(verticalAlignment = Alignment.Bottom) {
        Text(DayStats.number(steps), style = ReplayType.metric, color = c.ink)
        Text("보", style = ReplayType.metric.copy(fontSize = ReplayType.h1.fontSize), color = c.ink, modifier = Modifier.padding(start = 3.dp, bottom = 4.dp))
    }
}

/** 웹앱 `Postcard`. */
@Composable
fun PostcardView(card: Postcard) {
    val c = LocalReplayColors.current
    Column(
        // 화면 읽기: 엽서 한 장을 한 번에 읽는다.
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(c.paper).padding(20.dp)
            .semantics(mergeDescendants = true) {},
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("A day worth keeping.", style = ReplayType.editorial, color = c.paperInk)
        Landscape()
        Text(runCatching { DayStats.dateLabel(LocalDate.parse(card.date)) }.getOrDefault(card.date), style = ReplayType.label, color = c.paperInk)
        Text(card.summary, style = ReplayType.body, color = c.paperInk)
        if (card.memory.isNotEmpty()) {
            Column(Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Small("지금의 내가 더한 기억", color = c.paperMuted)
                Text(card.memory, style = ReplayType.body, color = c.paperInk)
            }
        }
        Small("REPLAY HEALTH / 기록에서 꺼낸 하루", color = c.paperMuted)
    }
}

/** 웹앱 `MemoryField` (180자). */
@Composable
fun MemoryField(memory: String, storageError: String?, onEdit: (String) -> Unit) {
    val c = LocalReplayColors.current
    Text("내 기억 더하기 · 선택", style = ReplayType.label, color = c.ink)
    TextField(
        value = memory,
        onValueChange = { onEdit(it.take(MEMORY_LIMIT)) },
        modifier = Modifier.fillMaxWidth().heightIn(min = 120.dp, max = 300.dp),
        placeholder = { Text("누구와, 어디서, 무엇을 했나요?", color = c.muted) },
        textStyle = ReplayType.body.copy(color = c.ink),
        shape = RoundedCornerShape(16.dp),
        colors = TextFieldDefaults.colors(
            focusedContainerColor = c.soft, unfocusedContainerColor = c.soft,
            focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent,
            cursorColor = c.primary,
        ),
    )
    Small("${memory.length}/$MEMORY_LIMIT · " + if (storageError != null) "현재 화면에만 유지돼요." else "이 기기에 초안으로 저장돼요.")
}

const val MEMORY_LIMIT = 180

/** 시간별(24) 또는 일별 막대. 누락은 15% 높이 점선, 선택은 강조, A 모드는 선택 이후를 흐리게. */
@Composable
fun BarChart(
    values: List<Int?>,
    selected: Int?,
    modifier: Modifier = Modifier,
    dimAfterSelected: Boolean = false,
    missingHeightFraction: Float = 0.15f,
    missingAsEmpty: Boolean = false,
    onSelect: ((Int) -> Unit)? = null,
    description: String,
) {
    val c = LocalReplayColors.current
    val max = (values.filterNotNull().maxOrNull() ?: 1).coerceAtLeast(1)
    Canvas(
        modifier
            .fillMaxWidth()
            .height(164.dp)
            .semantics { contentDescription = description }
            .then(
                if (onSelect != null) Modifier.pointerTap(values.size, onSelect) else Modifier,
            ),
    ) {
        val n = values.size
        val gap = if (n > 24) 3.dp.toPx() else 4.dp.toPx()
        val w = (size.width - gap * (n - 1)) / n
        values.forEachIndexed { i, v ->
            val x = i * (w + gap)
            val h = when {
                v == null && missingAsEmpty -> 2.dp.toPx()
                v == null -> size.height * missingHeightFraction
                else -> maxOf(size.height * 0.01f, size.height * v / max)
            }
            val top = size.height - h
            val isSel = i == selected
            val alpha = if (dimAfterSelected && selected != null && i > selected) 0.3f else 1f
            val color = when {
                v == null && missingAsEmpty -> c.bar.copy(alpha = 0.3f)
                isSel -> c.primary
                else -> c.bar
            }
            if (v == null && !missingAsEmpty) {
                drawRoundRect(
                    color = c.muted.copy(alpha = alpha),
                    topLeft = Offset(x, top), size = Size(w, h), cornerRadius = CornerRadius(4.dp.toPx()),
                    style = Stroke(width = 1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 4f))),
                )
            } else {
                drawRoundRect(color = color.copy(alpha = color.alpha * alpha), topLeft = Offset(x, top), size = Size(w, h), cornerRadius = CornerRadius(4.dp.toPx()))
            }
            if (isSel) {
                drawRoundRect(
                    color = c.primary, topLeft = Offset(x - 2.dp.toPx(), top - 2.dp.toPx()),
                    size = Size(w + 4.dp.toPx(), h + 4.dp.toPx()), cornerRadius = CornerRadius(5.dp.toPx()),
                    style = Stroke(width = 2.dp.toPx()),
                )
            }
        }
    }
}

@Composable
fun Axis(labels: List<String>) {
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        labels.forEach { Small(it) }
    }
}

/** 웹앱 `Calendar`: 기록 없는 날은 비활성, 기록 있는 날은 점. */
@Composable
fun MonthCalendar(month: YearMonth, recorded: Set<LocalDate>, selected: LocalDate?, onSelect: (LocalDate) -> Unit) {
    val c = LocalReplayColors.current
    val offset = month.atDay(1).dayOfWeek.value % 7 // 일요일 시작
    val cells: List<LocalDate?> = List(offset) { null } + DayStats.monthDates(month)
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(c.soft).padding(vertical = 12.dp, horizontal = 4.dp),
    ) {
        Row(Modifier.fillMaxWidth()) {
            listOf("일", "월", "화", "수", "목", "금", "토").forEach {
                Text(it, Modifier.weight(1f).padding(bottom = 4.dp), style = ReplayType.small, color = c.muted, textAlign = TextAlign.Center)
            }
        }
        cells.chunked(7).forEach { week ->
            Row(Modifier.fillMaxWidth()) {
                week.forEach { date ->
                    val has = date != null && date in recorded
                    val active = date != null && date == selected
                    Box(
                        Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .padding(1.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (active) c.primary else Color.Transparent)
                            .then(if (has) Modifier.clickable(role = Role.Button) { onSelect(date!!) } else Modifier)
                            // 화면 읽기: "2025년 12월 25일 목요일, 기록 있음, 선택됨". 빈칸은 건너뛴다.
                            .clearAndSetSemantics {
                                if (date != null) {
                                    contentDescription = DayStats.dateLabel(date)
                                    stateDescription = if (has) "기록 있음" else "기록 없음"
                                    this.selected = active // 매개변수 selected(선택한 날짜)와 구분
                                    if (has) {
                                        role = Role.Button
                                        onClick(label = "이날 보기") { onSelect(date); true }
                                    }
                                }
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        if (date != null) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    "${date.dayOfMonth}",
                                    style = ReplayType.label.copy(fontWeight = null),
                                    color = when { active -> c.onPrimary; has -> c.ink; else -> c.ink.copy(alpha = 0.35f) },
                                    textAlign = TextAlign.Center,
                                )
                                if (has) Box(Modifier.size(4.dp).clip(CircleShape).background(if (active) c.onPrimary else c.primary))
                                else Spacer(Modifier.size(4.dp))
                            }
                        }
                    }
                }
                repeat(7 - week.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

/** 막대 영역을 눌렀을 때 몇 번째 막대인지 알려 준다. */
fun Modifier.pointerTap(count: Int, onSelect: (Int) -> Unit): Modifier =
    this.pointerInput(count) {
        detectTapGestures { offset ->
            val i = ((offset.x / size.width) * count).toInt().coerceIn(0, count - 1)
            onSelect(i)
        }
    }
