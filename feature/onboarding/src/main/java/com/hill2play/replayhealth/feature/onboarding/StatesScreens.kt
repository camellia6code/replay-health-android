package com.hill2play.replayhealth.feature.onboarding

import android.app.Activity
import android.content.Intent
import androidx.compose.foundation.background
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
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hill2play.replayhealth.core.data.HealthSource
import com.hill2play.replayhealth.core.data.VaultRepository
import com.hill2play.replayhealth.core.designsystem.BodyText
import com.hill2play.replayhealth.core.designsystem.LocalNotify
import com.hill2play.replayhealth.core.designsystem.LocalReplayColors
import com.hill2play.replayhealth.core.designsystem.MessageCard
import com.hill2play.replayhealth.core.designsystem.ReplayButton
import com.hill2play.replayhealth.core.designsystem.ScreenFrame
import com.hill2play.replayhealth.core.designsystem.Small
import com.hill2play.replayhealth.core.designsystem.TextLink
import com.hill2play.replayhealth.core.model.ConnectionState
import com.hill2play.replayhealth.core.model.Source
import com.hill2play.replayhealth.core.model.SourcePref
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.launch
import java.time.LocalDate
import javax.inject.Inject

/** 연결과 기록 안내 (/states). */
@HiltViewModel
class StatesViewModel @Inject constructor(
    private val health: HealthSource,
    private val vaultRepo: VaultRepository,
) : ViewModel() {
    val connectionState = health.connection
    val sourcePref = health.sourcePref
    val repository = health.repository

    fun connect(activity: Activity) = health.connect(activity)
    fun resolve(activity: Activity): Boolean = health.resolve(activity)
    fun refreshConnection() = health.refresh()
    fun setSourcePref(pref: SourcePref) = health.setSourcePref(pref)
    fun clearLocalData() = vaultRepo.clear()
}

/** SDK 진단 (P0 스파이크 S1~S4, 개발용). */
@HiltViewModel
class DiagnosticsViewModel @Inject constructor(private val health: HealthSource) : ViewModel() {
    val connectionState = health.connection
    suspend fun diagnose(date: LocalDate): String? = health.diagnose(date)
    suspend fun requestAll(activity: Activity): Int? = health.requestAllReadPermissions(activity)
    suspend fun inventory(): String? = health.inventory()
}

// ---------------------------------------------------------------- 연결과 기록 안내 (/states)

@Composable
fun StatesScreen(onBack: () -> Unit, onMissingExample: () -> Unit, onDiagnostics: () -> Unit, onHome: () -> Unit) {
    val vm: StatesViewModel = hiltViewModel()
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
fun DiagnosticsScreen(onBack: () -> Unit) {
    val vm: DiagnosticsViewModel = hiltViewModel()
    val state by vm.connectionState.collectAsStateWithLifecycle()
    val c = LocalReplayColors.current
    val scope = rememberCoroutineScope()
    var input by rememberSaveable { mutableStateOf(LocalDate.now().minusDays(1).toString()) }
    var report by rememberSaveable { mutableStateOf("") }
    var running by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val activity = context as? Activity

    ScreenFrame("SDK 진단", onBack = onBack) {
        Small("P0 스파이크용. S1(누락 vs 0보), S2(3년치 조회 시간), S3(거리 단위), S4(앱 화면과 합계 비교)를 확인합니다.")
        if (state != ConnectionState.Connected) {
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
                report = runCatching { vm.diagnose(date) ?: "Samsung Health에 연결되어 있지 않아요." }.getOrElse { "오류: ${it.message}" }
                running = false
            }
        }, enabled = !running)

        Small("데이터 보유 현황: SDK가 제공하는 25종 중 내 Samsung Health에 있는 종류를 확인합니다. 권한을 준 종류만 조회할 수 있어요.", Modifier.padding(top = 16.dp))
        ReplayButton("① 전체 읽기 권한 요청 (25종)", {
            val act = activity ?: return@ReplayButton
            running = true
            scope.launch {
                report = runCatching { vm.requestAll(act)?.let { "읽기 권한 ${it}종 허용됨. ② 보유 현황 조회를 눌러 주세요." } ?: "Samsung Health에 연결되어 있지 않아요." }
                    .getOrElse { "권한 요청 오류: ${it.message}" }
                running = false
            }
        }, secondary = true, enabled = !running)
        ReplayButton(if (running) "확인 중…" else "② 보유 현황 조회", {
            running = true
            scope.launch {
                report = runCatching { vm.inventory() ?: "Samsung Health에 연결되어 있지 않아요." }.getOrElse { "오류: ${it.message}" }
                running = false
            }
        }, enabled = !running)
        if (report.isNotEmpty()) {
            Text(
                report,
                fontFamily = FontFamily.Monospace, fontSize = 12.sp, lineHeight = 18.sp, color = c.ink,
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(c.soft).padding(12.dp),
            )
            ReplayButton("결과 공유", {
                context.startActivity(
                    Intent.createChooser(
                        Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, report), "진단 결과",
                    ),
                )
            }, secondary = true)
        }
    }
}
