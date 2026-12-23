package com.hill2play.replayhealth.ui.screens

import android.app.Activity
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hill2play.replayhealth.AppViewModel
import com.hill2play.replayhealth.SourcePref
import com.hill2play.replayhealth.domain.DayStats
import com.hill2play.replayhealth.health.ConnectionState
import com.hill2play.replayhealth.model.Day
import com.hill2play.replayhealth.model.Postcard
import com.hill2play.replayhealth.model.Source
import com.hill2play.replayhealth.postcard.PostcardExporter
import com.hill2play.replayhealth.ui.LocalNotify
import com.hill2play.replayhealth.ui.ScreenFrame
import com.hill2play.replayhealth.ui.components.BodyText
import com.hill2play.replayhealth.ui.components.MemoryField
import com.hill2play.replayhealth.ui.components.MessageCard
import com.hill2play.replayhealth.ui.components.PostcardView
import com.hill2play.replayhealth.ui.components.ReplayButton
import com.hill2play.replayhealth.ui.components.Small
import com.hill2play.replayhealth.ui.components.TextLink
import com.hill2play.replayhealth.ui.theme.LocalReplayColors
import com.hill2play.replayhealth.ui.theme.ReplayType
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate

// ---------------------------------------------------------------- 기억 남기기 (A03)

@Composable
fun MemoryScreen(vm: AppViewModel, date: LocalDate, onBack: () -> Unit, onPostcard: (skip: Boolean) -> Unit, onExplore: () -> Unit) {
    val repo by vm.repository.collectAsStateWithLifecycle()
    val vault by vm.vault.collectAsStateWithLifecycle()
    val storageError by vm.storageError.collectAsStateWithLifecycle()
    val c = LocalReplayColors.current
    val day by produceState<Load<Day?>>(Load.Loading, repo, date) {
        value = runCatching { Load.Ok(repo.getDay(date)) }.getOrElse { Load.Fail(it.message ?: "") }
    }
    ScreenFrame("그날이 떠오르나요?", onBack = onBack) {
        when (val d = day) {
            Load.Loading -> Loading()
            is Load.Fail -> Failed(d.message)
            is Load.Ok -> {
                val v = d.value ?: return@ScreenFrame NoRecord(onExplore)
                Text("한 줄이면 충분해요.\n아무것도 적지 않아도 괜찮아요.", style = ReplayType.body, color = c.muted)
                MessageCard(v.date.toString()) { BodyText(DayStats.summary(v)) }
                MemoryField(vault.drafts[date.toString()] ?: "", storageError) { vm.editDraft(date.toString(), it) }
                ReplayButton("기억을 담아 엽서 만들기", { onPostcard(false) })
                ReplayButton("건너뛰고 엽서 만들기", { onPostcard(true) }, secondary = true)
            }
        }
    }
}

// ---------------------------------------------------------------- 엽서 (A04 · B04)

@Composable
fun PostcardScreen(vm: AppViewModel, date: LocalDate, skipInitially: Boolean, onBack: () -> Unit, onVault: () -> Unit, onExplore: () -> Unit) {
    val repo by vm.repository.collectAsStateWithLifecycle()
    val vault by vm.vault.collectAsStateWithLifecycle()
    val storageError by vm.storageError.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val notify = LocalNotify.current
    val scope = rememberCoroutineScope()
    var withoutMemo by rememberSaveable { mutableStateOf(skipInitially) }
    var busy by remember { mutableStateOf(false) }
    val day by produceState<Load<Day?>>(Load.Loading, repo, date) {
        value = runCatching { Load.Ok(repo.getDay(date)) }.getOrElse { Load.Fail(it.message ?: "") }
    }
    ScreenFrame("하루를 한 장에", onBack = onBack) {
        when (val d = day) {
            Load.Loading -> Loading()
            is Load.Fail -> Failed(d.message)
            is Load.Ok -> {
                val v = d.value ?: return@ScreenFrame NoRecord(onExplore)
                val memory = vault.drafts[date.toString()] ?: ""
                val card = Postcard(
                    id = date.toString(), date = date.toString(),
                    memory = if (withoutMemo) "" else memory,
                    summary = DayStats.summary(v), savedAt = Instant.now().toString(),
                )
                PostcardView(card)
                Small("풍경은 실제 장소·날씨가 아닌 가상 이미지예요.")
                if (withoutMemo) {
                    ReplayButton("내 기억도 함께 담기", { withoutMemo = false }, secondary = true)
                } else {
                    MemoryField(memory, storageError) { vm.editDraft(date.toString(), it) }
                }
                ReplayButton("엽서 보관함에 저장", {
                    if (vm.saveCard(card)) notify("엽서를 이 기기의 보관함에 저장했어요.")
                })
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ReplayButton(if (busy) "이미지 준비 중…" else "이미지 저장", {
                        busy = true
                        scope.launch {
                            runCatching { PostcardExporter.saveToGallery(context, card) }
                                .onSuccess { notify("갤러리의 Pictures/ReplayHealth에 저장했어요.") }
                                .onFailure { notify("이미지 저장에 실패했어요. 다시 시도해 주세요.") }
                            busy = false
                        }
                    }, Modifier.weight(1f), secondary = true, enabled = !busy)
                    ReplayButton("공유", {
                        scope.launch {
                            runCatching { PostcardExporter.saveToGallery(context, card) }
                                .onSuccess { PostcardExporter.share(context, it) }
                                .onFailure { notify("공유할 이미지를 만들지 못했어요.") }
                        }
                    }, Modifier.weight(1f), secondary = true, enabled = !busy)
                }
                TextLink("보관함 열기", onVault)
            }
        }
    }
}

// ---------------------------------------------------------------- 보관함

@Composable
fun VaultScreen(vm: AppViewModel, onEdit: (LocalDate) -> Unit, onHome: () -> Unit) {
    val vault by vm.vault.collectAsStateWithLifecycle()
    val storageError by vm.storageError.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val notify = LocalNotify.current
    val scope = rememberCoroutineScope()
    val c = LocalReplayColors.current
    var confirm by remember { mutableStateOf<Postcard?>(null) }

    ScreenFrame("간직한 하루들", eyebrow = "REPLAY / HEALTH") {
        storageError?.let {
            MessageCard("저장소 확인 필요", source = null) {
                BodyText(it)
                ReplayButton("저장소 다시 확인", { vm.reloadVault() }, secondary = true)
            }
        }
        Text("이 기기에 간직한 ${vault.cards.size}장의 기억", style = ReplayType.body, color = c.muted)
        Small("앱을 삭제하면 보관함도 함께 지워져요. 소중한 엽서는 이미지로 저장해 주세요.")
        if (vault.cards.isEmpty()) {
            MessageCard("첫 번째 기억을 간직해 보세요", source = null) {
                ReplayButton("기억 찾으러 가기", onHome)
            }
        } else {
            vault.cards.forEach { card ->
                Column(Modifier.padding(bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    PostcardView(card)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ReplayButton("이미지 저장", {
                            scope.launch {
                                runCatching { PostcardExporter.saveToGallery(context, card) }
                                    .onSuccess { notify("갤러리의 Pictures/ReplayHealth에 저장했어요.") }
                                    .onFailure { notify("이미지 저장에 실패했어요. 다시 시도해 주세요.") }
                            }
                        }, Modifier.weight(1f), secondary = true)
                        ReplayButton("수정", {
                            vm.editDraft(card.date, card.memory)
                            onEdit(LocalDate.parse(card.date))
                        }, Modifier.weight(1f), secondary = true)
                    }
                    TextLink("엽서 삭제", { confirm = card }, danger = true)
                }
            }
        }
    }
    confirm?.let { card ->
        AlertDialog(
            onDismissRequest = { confirm = null },
            title = { Text("엽서 삭제") },
            text = { Text("이 엽서를 보관함에서 삭제할까요?") },
            confirmButton = { TextButton({ if (vm.deleteCard(card.id)) notify("엽서를 삭제했어요."); confirm = null }) { Text("삭제") } },
            dismissButton = { TextButton({ confirm = null }) { Text("취소") } },
        )
    }
}

// ---------------------------------------------------------------- 연결과 기록 안내 (/states)

@Composable
fun StatesScreen(vm: AppViewModel, onBack: () -> Unit, onMissingExample: () -> Unit, onDiagnostics: () -> Unit, onHome: () -> Unit) {
    val state by vm.connectionState.collectAsStateWithLifecycle()
    val pref by vm.sourcePref.collectAsStateWithLifecycle()
    val repo by vm.repository.collectAsStateWithLifecycle()
    val activity = LocalContext.current as? Activity
    val notify = LocalNotify.current
    var confirmClear by remember { mutableStateOf(false) }

    ScreenFrame("연결과 기록 안내", onBack = onBack) {
        when (val s = state) {
            ConnectionState.Checking -> MessageCard("Samsung Health 확인 중", source = null) { BodyText("연결 상태를 확인하고 있어요.") }
            ConnectionState.Connected -> MessageCard("Samsung Health에 연결됐어요", source = "걸음·활동 요약 읽기 권한") {
                BodyText(if (repo.source == Source.SAMSUNG_HEALTH) "내 실제 걸음 기록을 보여 드려요." else "지금은 샘플 기록을 보고 있어요.")
                if (pref == SourcePref.AUTO) ReplayButton("샘플 기록으로 보기", { vm.setSourcePref(SourcePref.SAMPLE) }, secondary = true)
                else ReplayButton("내 기록으로 보기", { vm.setSourcePref(SourcePref.AUTO) })
            }
            ConnectionState.NeedPermission -> MessageCard("읽기 권한이 필요해요", source = "걸음 수와 활동 요약(거리)만 읽어요. 기록은 이 기기 밖으로 보내지 않아요.") {
                BodyText("Samsung Health에서 Replay Health의 읽기를 허용해 주세요.")
                ReplayButton("Samsung Health 연결", { activity?.let(vm::connect) })
            }
            is ConnectionState.PlatformIssue -> MessageCard("Samsung Health를 쓸 수 없어요", source = "오류 코드 ${s.code ?: "-"}") {
                BodyText(s.message)
                if (s.resolvable) ReplayButton("해결하기", { activity?.let { vm.resolve(it) } })
                ReplayButton("다시 확인", { vm.refreshConnection() }, secondary = true)
            }
            is ConnectionState.Failed -> MessageCard("연결을 확인하지 못했어요", source = s.message) {
                ReplayButton("다시 확인", { vm.refreshConnection() }, secondary = true)
            }
        }
        if (state == ConnectionState.Connected) ReplayButton("SDK 진단 (개발용)", onDiagnostics, secondary = true)
        if (repo.source == Source.SAMPLE) {
            MessageCard("지금은 샘플 기록을 사용해요", source = "웹앱과 같은 샘플 4일") {
                BodyText("Samsung Health에 연결하면 내 실제 걸음 기록으로 바뀌어요.")
            }
        }
        MessageCard("일부 시간의 기록이 없다면") {
            BodyText("빈 구간을 0보나 휴식으로 바꾸지 않고, 확인된 기록만 보여 드려요.")
            if (repo.source == Source.SAMPLE) ReplayButton("누락 예시 보기", onMissingExample, secondary = true)
        }
        MessageCard("문장을 만들지 못했다면") {
            BodyText("기록값만으로 만든 기본 문장을 보여 드립니다. 현재는 AI 호출 없이 기본 문장을 사용해요.")
        }
        ReplayButton("샘플 기억 살펴보기", onHome)
        TextLink("이 기기의 메모·엽서 모두 삭제", { confirmClear = true }, danger = true)
        Small("Replay Health는 웰니스 목적의 앱이며 의료 진단이나 치료에 쓰지 않습니다.")
    }
    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text("로컬 기록 삭제") },
            text = { Text("메모 초안과 저장한 엽서를 모두 지웁니다. 되돌릴 수 없어요.") },
            confirmButton = { TextButton({ vm.clearLocalData(); notify("이 기기의 메모·엽서를 지웠어요."); confirmClear = false }) { Text("삭제") } },
            dismissButton = { TextButton({ confirmClear = false }) { Text("취소") } },
        )
    }
}

// ---------------------------------------------------------------- SDK 진단 (P0 스파이크 S1~S4)

@Composable
fun DiagnosticsScreen(vm: AppViewModel, onBack: () -> Unit) {
    val state by vm.connectionState.collectAsStateWithLifecycle()
    val c = LocalReplayColors.current
    val scope = rememberCoroutineScope()
    var input by rememberSaveable { mutableStateOf(LocalDate.now().minusDays(1).toString()) }
    var report by rememberSaveable { mutableStateOf("") }
    var running by remember { mutableStateOf(false) }
    val context = LocalContext.current

    ScreenFrame("SDK 진단", onBack = onBack) {
        Small("P0 스파이크용. S1(누락 vs 0보), S2(3년치 조회 시간), S3(거리 단위), S4(앱 화면과 합계 비교)를 확인합니다.")
        val repo = vm.samsungRepository()
        if (state != ConnectionState.Connected || repo == null) {
            MessageCard("Samsung Health 연결이 필요해요", source = null) { BodyText("연결과 기록 안내 화면에서 먼저 연결해 주세요.") }
            return@ScreenFrame
        }
        TextField(
            value = input, onValueChange = { input = it.trim() }, singleLine = true,
            label = { Text("날짜 (yyyy-MM-dd)") },
            modifier = Modifier.fillMaxWidth(),
            colors = TextFieldDefaults.colors(focusedContainerColor = c.soft, unfocusedContainerColor = c.soft),
        )
        ReplayButton(if (running) "확인 중…" else "진단 실행", {
            val date = runCatching { LocalDate.parse(input) }.getOrNull()
            if (date == null) { report = "날짜 형식이 올바르지 않아요."; return@ReplayButton }
            running = true
            scope.launch {
                report = runCatching { repo.diagnose(date) }.getOrElse { "오류: ${it.message}" }
                running = false
            }
        }, enabled = !running)
        if (report.isNotEmpty()) {
            Text(
                report,
                fontFamily = FontFamily.Monospace, fontSize = 12.sp, lineHeight = 18.sp, color = c.ink,
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(c.soft).padding(12.dp),
            )
            ReplayButton("결과 공유 (docs/sdk-spike.md 기록용)", {
                context.startActivity(
                    Intent.createChooser(
                        Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, report), "진단 결과",
                    ),
                )
            }, secondary = true)
        }
    }
}
