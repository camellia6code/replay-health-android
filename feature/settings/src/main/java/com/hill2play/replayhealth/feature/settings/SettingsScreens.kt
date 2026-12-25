package com.hill2play.replayhealth.feature.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import android.content.ClipData
import android.content.ClipboardManager
import java.time.format.DateTimeFormatter
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import com.hill2play.replayhealth.core.data.AppSettings
import com.hill2play.replayhealth.core.data.CacheMaintenance
import com.hill2play.replayhealth.core.data.CrashReport
import com.hill2play.replayhealth.core.data.CrashReports
import com.hill2play.replayhealth.core.data.HealthSource
import com.hill2play.replayhealth.core.data.ThemeMode
import com.hill2play.replayhealth.core.data.VaultRepository
import com.hill2play.replayhealth.core.designsystem.LocalNotify
import com.hill2play.replayhealth.core.designsystem.LocalReplayColors
import com.hill2play.replayhealth.core.designsystem.ReplayType
import com.hill2play.replayhealth.core.designsystem.ScreenFrame
import com.hill2play.replayhealth.core.designsystem.Small
import com.hill2play.replayhealth.core.model.ConnectionState
import com.hill2play.replayhealth.core.model.SourcePref
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val health: HealthSource,
    private val vaultRepo: VaultRepository,
    private val settings: AppSettings,
    private val cache: CacheMaintenance,
    private val crashes: CrashReports,
) : ViewModel() {
    val connection = health.connection
    val repository = health.repository
    val sourcePref = health.sourcePref
    val vault = vaultRepo.vault
    val developerMode = settings.developerMode

    fun setSourcePref(pref: SourcePref) = health.setSourcePref(pref)
    val themeMode = settings.themeMode
    fun setThemeMode(mode: ThemeMode) = settings.setThemeMode(mode)
    fun enableDeveloperMode() = settings.setDeveloperMode(true)
    fun disableDeveloperMode() = settings.setDeveloperMode(false)
    fun clearLocalData() = vaultRepo.clear()

    private val _cacheSummary = MutableStateFlow("확인 중…")
    val cacheSummary: StateFlow<String> = _cacheSummary.asStateFlow()

    fun refreshCacheSummary() {
        viewModelScope.launch { _cacheSummary.value = runCatching { cache.summary() }.getOrElse { "확인 실패: ${it.message}" } }
    }

    private val _crashList = MutableStateFlow<List<CrashReport>?>(null)
    /** null이면 읽는 중. */
    val crashList: StateFlow<List<CrashReport>?> = _crashList.asStateFlow()

    fun refreshCrashes() {
        viewModelScope.launch { _crashList.value = runCatching { crashes.list() }.getOrElse { emptyList() } }
    }

    fun clearCrashes() {
        viewModelScope.launch { crashes.clear(); refreshCrashes() }
    }

    fun clearCache(done: () -> Unit) {
        viewModelScope.launch {
            runCatching { cache.clear() }
            refreshCacheSummary()
            done()
        }
    }
}

/** 버전을 몇 번 눌러야 개발자 옵션이 켜지는지 (안드로이드 설정과 같은 7번). */
private const val TAPS_TO_DEVELOPER = 7

/**
 * 설정. 상단 ⚙에서 들어온다.
 * 정보 > 버전을 7번 누르면 맨 아래에 개발자 옵션이 생긴다.
 */
@Composable
fun SettingsScreen(
    versionName: String,
    onBack: () -> Unit,
    onConnection: () -> Unit,
    onHealthData: () -> Unit,
    onVault: () -> Unit,
    onDeveloper: () -> Unit,
) {
    val vm: SettingsViewModel = hiltViewModel()
    val connection by vm.connection.collectAsStateWithLifecycle()
    val vault by vm.vault.collectAsStateWithLifecycle()
    val developer by vm.developerMode.collectAsStateWithLifecycle()
    val pref by vm.sourcePref.collectAsStateWithLifecycle()
    val notify = LocalNotify.current
    var taps by remember { mutableIntStateOf(0) }
    var confirmClear by remember { mutableStateOf(false) }
    var chooseSource by remember { mutableStateOf(false) }
    var chooseTheme by remember { mutableStateOf(false) }
    val themeMode by vm.themeMode.collectAsStateWithLifecycle()

    ScreenFrame("설정", eyebrow = "SETTINGS", onBack = onBack) {
        Section("데이터")
        SettingsRow("데이터 출처", sourceSummary(pref, connection), { chooseSource = true })
        SettingsRow("연결과 기록 안내", connectionSummary(connection), onConnection)
        SettingsRow("내 건강 데이터", "내 기록의 종류별 기간과 양 · 보여 줄 데이터 편집", onHealthData)

        Section("화면")
        SettingsRow("화면 모드", themeMode.label, { chooseTheme = true })

        Section("기록 관리")
        SettingsRow("엽서 보관함", "이 기기에 ${vault.cards.size}장", onVault)
        SettingsRow("이 기기의 메모·엽서 모두 삭제", "되돌릴 수 없어요", { confirmClear = true }, danger = true)

        Section("정보")
        SettingsRow("버전", versionName, {
            if (developer) {
                notify("이미 개발자 옵션이 켜져 있어요.")
                return@SettingsRow
            }
            taps += 1
            val left = TAPS_TO_DEVELOPER - taps
            when {
                left <= 0 -> { vm.enableDeveloperMode(); taps = 0; notify("개발자 옵션이 켜졌어요.") }
                taps >= 3 -> notify("개발자 옵션까지 ${left}번 남았어요.")
            }
        })
        Small("Replay Health는 웰니스 목적의 앱이며 의료 진단이나 치료에 쓰지 않습니다.", Modifier.padding(horizontal = 4.dp))

        if (developer) {
            Section("개발자")
            SettingsRow("개발자 옵션", "SDK 진단, 데이터 보유 현황, 걸음 캐시, 크래시 기록", onDeveloper)
        }
    }

    if (chooseSource) {
        val connected = connection == ConnectionState.Connected
        AlertDialog(
            onDismissRequest = { chooseSource = false },
            title = { Text("데이터 출처") },
            text = {
                Column {
                    SourceOption("내 기록", if (connected) "Samsung Health의 실제 걸음 기록" else "Samsung Health에 연결하면 바뀌어요", pref == SourcePref.AUTO) {
                        vm.setSourcePref(SourcePref.AUTO); chooseSource = false
                        notify(if (connected) "내 기록으로 바꿨어요." else "Samsung Health에 연결하면 내 기록으로 바뀌어요.")
                    }
                    SourceOption("샘플 기록", "웹앱과 같은 예시 4일 (2025년 9월)", pref == SourcePref.SAMPLE) {
                        vm.setSourcePref(SourcePref.SAMPLE); chooseSource = false
                        notify("샘플 기록으로 바꿨어요.")
                    }
                }
            },
            confirmButton = { TextButton({ chooseSource = false }) { Text("닫기") } },
        )
    }

    if (chooseTheme) {
        AlertDialog(
            onDismissRequest = { chooseTheme = false },
            title = { Text("화면 모드") },
            text = {
                Column {
                    ThemeMode.entries.forEach { m ->
                        SourceOption(m.label, m.summary, themeMode == m) { vm.setThemeMode(m); chooseTheme = false }
                    }
                }
            },
            confirmButton = { TextButton({ chooseTheme = false }) { Text("닫기") } },
        )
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

/** 개발자 옵션. 일반 사용자에게는 보이지 않는다. */
@Composable
fun DeveloperOptionsScreen(onBack: () -> Unit, onDiagnostics: () -> Unit, onInventory: () -> Unit, onCrashes: () -> Unit) {
    val vm: SettingsViewModel = hiltViewModel()
    val connection by vm.connection.collectAsStateWithLifecycle()
    val notify = LocalNotify.current
    val connected = connection == ConnectionState.Connected
    val needs = if (connected) null else "Samsung Health 연결이 필요해요"
    val cacheSummary by vm.cacheSummary.collectAsStateWithLifecycle()
    val crashList by vm.crashList.collectAsStateWithLifecycle()
    var confirmCrash by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { vm.refreshCacheSummary(); vm.refreshCrashes() }

    ScreenFrame("개발자 옵션", eyebrow = "DEVELOPER", onBack = onBack) {
        Section("Samsung Health Data SDK")
        SettingsRow("SDK 진단", needs ?: "하루 단위 조회: 시간별 버킷, 일별 합계, 거리 원본값, 3년치 조회 시간", onDiagnostics)
        SettingsRow("데이터 보유 현황", needs ?: "SDK가 제공하는 25종 중 내 기록에 있는 종류", onInventory)
        Small("SDK 호출 기록은 PC에서 adb logcat -s RH-SDK 로 볼 수 있어요 (디버그 빌드).", Modifier.padding(horizontal = 4.dp))

        Section("걸음 캐시 (Room)")
        SettingsRow("캐시 비우기", "저장된 캐시: $cacheSummary · 오늘·어제는 저장하지 않아요", {
            vm.clearCache { notify("걸음 캐시를 비웠어요. 다음 조회부터 Samsung Health에서 다시 읽어요.") }
        })

        Section("안정성")
        SettingsRow("크래시 기록", crashSummary(crashList), onCrashes)
        SettingsRow("테스트 크래시 일으키기", "크래시 기록이 남는지 확인용. 앱이 바로 꺼져요", { confirmCrash = true }, danger = true)

        Section("")
        SettingsRow("개발자 옵션 끄기", "설정 > 버전을 7번 누르면 다시 켤 수 있어요", {
            vm.disableDeveloperMode()
            notify("개발자 옵션을 껐어요.")
            onBack()
        }, danger = true)
    }

    if (confirmCrash) {
        AlertDialog(
            onDismissRequest = { confirmCrash = false },
            title = { Text("테스트 크래시") },
            text = { Text("앱이 바로 꺼집니다. 다시 열면 \"앱이 예기치 않게 꺼졌어요\" 알림이 뜨고, 크래시 기록에 남아요.") },
            confirmButton = { TextButton({ throw IllegalStateException("개발자 옵션의 테스트 크래시") }) { Text("꺼지게 하기") } },
            dismissButton = { TextButton({ confirmCrash = false }) { Text("취소") } },
        )
    }
}

private fun crashSummary(list: List<CrashReport>?): String = when {
    list == null -> "확인 중…"
    list.isEmpty() -> "기록 없음"
    else -> "${list.size}건 · 마지막 ${list.first().time.format(CRASH_TIME)}"
}

private val CRASH_TIME: DateTimeFormatter = DateTimeFormatter.ofPattern("M월 d일 HH:mm")

/** 크래시 기록. 이 기기 안에만 있다. 펼쳐서 전체 내용을 보고 복사할 수 있다. */
@Composable
fun CrashLogScreen(onBack: () -> Unit) {
    val vm: SettingsViewModel = hiltViewModel()
    val list by vm.crashList.collectAsStateWithLifecycle()
    val c = LocalReplayColors.current
    val context = LocalContext.current
    val notify = LocalNotify.current
    var open by remember { mutableStateOf<String?>(null) }
    var confirmClear by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { vm.refreshCrashes() }

    ScreenFrame("크래시 기록", eyebrow = "DEVELOPER", onBack = onBack) {
        Small("앱이 예기치 않게 꺼질 때 남긴 기록이에요. 이 기기 안에만 있고 백업되거나 전송되지 않아요. 최근 20건까지 둡니다.")
        val reports = list
        when {
            reports == null -> Small("읽는 중…")
            reports.isEmpty() -> Text("기록된 크래시가 없어요.", style = ReplayType.body, color = c.ink, modifier = Modifier.padding(4.dp))
            else -> {
                reports.forEach { r ->
                    val expanded = open == r.id
                    Column(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(c.soft)
                            .clickable(onClickLabel = if (expanded) "접기" else "전체 내용 보기") { open = if (expanded) null else r.id }
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(r.time.format(CRASH_TIME), style = ReplayType.label, color = c.ink)
                        Text(r.headline, style = ReplayType.small, color = c.muted)
                        if (expanded) {
                            Text(
                                r.text, fontFamily = FontFamily.Monospace, fontSize = 11.sp, lineHeight = 16.sp, color = c.ink,
                                modifier = Modifier.padding(top = 8.dp),
                            )
                            TextButton({
                                context.getSystemService(ClipboardManager::class.java)
                                    ?.setPrimaryClip(ClipData.newPlainText("crash", r.text))
                                notify("복사했어요.")
                            }) { Text("복사") }
                        }
                    }
                }
                SettingsRow("모두 지우기", "되돌릴 수 없어요", { confirmClear = true }, danger = true)
            }
        }
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text("크래시 기록 삭제") },
            text = { Text("이 기기의 크래시 기록을 모두 지웁니다.") },
            confirmButton = { TextButton({ vm.clearCrashes(); notify("크래시 기록을 지웠어요."); confirmClear = false }) { Text("삭제") } },
            dismissButton = { TextButton({ confirmClear = false }) { Text("취소") } },
        )
    }
}

@Composable
private fun Section(title: String) {
    if (title.isEmpty()) return
    Text(title, style = ReplayType.eyebrow, color = LocalReplayColors.current.muted, modifier = Modifier.padding(top = 12.dp, start = 4.dp))
}

@Composable
private fun SettingsRow(title: String, summary: String?, onClick: () -> Unit, danger: Boolean = false) {
    val c = LocalReplayColors.current
    Column(
        Modifier.fillMaxWidth().heightIn(min = 56.dp).clip(RoundedCornerShape(14.dp)).background(c.soft)
            .clickable(role = Role.Button, onClick = onClick).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(title, style = ReplayType.body, color = if (danger) c.danger else c.ink)
        if (!summary.isNullOrEmpty()) Text(summary, style = ReplayType.small, color = c.muted)
    }
}


@Composable
private fun SourceOption(title: String, summary: String, selected: Boolean, onSelect: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp).selectable(selected = selected, role = Role.RadioButton, onClick = onSelect),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = null)
        Column(Modifier.padding(start = 12.dp)) {
            Text(title, style = ReplayType.body, color = LocalReplayColors.current.ink)
            Text(summary, style = ReplayType.small, color = LocalReplayColors.current.muted)
        }
    }
}

private fun sourceSummary(pref: SourcePref, state: ConnectionState): String = when {
    pref == SourcePref.SAMPLE -> "샘플 기록"
    state == ConnectionState.Connected -> "내 기록 (Samsung Health)"
    else -> "내 기록 · 연결 전이라 지금은 샘플을 보여 드려요"
}

private fun connectionSummary(state: ConnectionState): String {
    return when (state) {
        ConnectionState.Checking -> "Samsung Health · 확인 중"
        ConnectionState.Connected -> "Samsung Health · 연결됨"
        ConnectionState.NeedPermission -> "Samsung Health · 읽기 권한 필요"
        is ConnectionState.PlatformIssue -> "Samsung Health · 사용할 수 없음"
        is ConnectionState.Failed -> "Samsung Health · 확인 실패"
    }
}
