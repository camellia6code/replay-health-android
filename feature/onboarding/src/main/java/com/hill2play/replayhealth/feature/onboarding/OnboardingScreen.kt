package com.hill2play.replayhealth.feature.onboarding

import android.app.Activity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hill2play.replayhealth.core.data.AppSettings
import com.hill2play.replayhealth.core.data.HealthSource
import com.hill2play.replayhealth.core.designsystem.BodyText
import com.hill2play.replayhealth.core.designsystem.Landscape
import com.hill2play.replayhealth.core.designsystem.LocalReplayColors
import com.hill2play.replayhealth.core.designsystem.MessageCard
import com.hill2play.replayhealth.core.designsystem.ReplayButton
import com.hill2play.replayhealth.core.designsystem.ReplayType
import com.hill2play.replayhealth.core.designsystem.Small
import com.hill2play.replayhealth.core.model.ConnectionState
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject

@HiltViewModel
class OnboardingViewModel @Inject constructor(
    private val health: HealthSource,
    private val settings: AppSettings,
) : ViewModel() {
    val connection = health.connection

    fun connect(activity: Activity) = health.connect(activity)
    fun resolve(activity: Activity): Boolean = health.resolve(activity)
    fun retry() = health.refresh()
    fun finish() = settings.setOnboardingDone()
}

/**
 * 첫 실행 안내. 무엇을 왜 읽는지 먼저 보여 준 뒤에 Samsung Health 권한을 요청한다.
 * 연결하지 않아도 샘플 기록으로 둘러볼 수 있고, 나중에 설정 > 연결과 기록 안내에서 연결할 수 있다.
 */
@Composable
fun OnboardingScreen(onDone: () -> Unit) {
    val vm: OnboardingViewModel = hiltViewModel()
    val state by vm.connection.collectAsStateWithLifecycle()
    val activity = LocalContext.current as? Activity
    val c = LocalReplayColors.current
    // 사용자가 연결 버튼을 눌렀는지. 누르기 전의 "권한 필요"는 아직 묻지 않은 상태라 안내를 바꾸지 않는다.
    var asked by rememberSaveable { mutableStateOf(false) }
    val finish = { vm.finish(); onDone() }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text("REPLAY / HEALTH", style = ReplayType.eyebrow, color = c.muted)
        Landscape()
        Text("지난 하루를 다시 걸어 봐요", style = ReplayType.h1, color = c.ink, modifier = Modifier.semantics { heading() })
        BodyText("Samsung Health에 쌓인 걸음 기록으로 1년 전 오늘을 꺼내 보고, 그날의 기억을 엽서 한 장에 남겨요.")

        MessageCard("Samsung Health에서 읽는 것", source = null) {
            Bullet("걸음 수: 시간별·하루 합계")
            Bullet("활동 요약: 하루 이동 거리")
        }
        MessageCard("약속", source = null) {
            Bullet("읽기만 해요. 기록을 쓰거나 지우지 않아요.")
            Bullet("기록은 이 기기 안에서만 쓰고 밖으로 보내지 않아요.")
            Bullet("웰니스 참고용이에요. 의료 진단이나 치료에 쓰지 않아요.")
        }

        when (val s = state) {
            ConnectionState.Connected -> {
                MessageCard("Samsung Health에 연결됐어요", source = null) { BodyText("내 걸음 기록으로 시작해요.") }
                ReplayButton("시작하기", finish)
            }
            ConnectionState.Checking -> {
                Small("Samsung Health 상태를 확인하고 있어요.")
                ReplayButton("샘플 기록으로 둘러보기", finish, secondary = true)
            }
            ConnectionState.NeedPermission -> {
                if (asked) {
                    MessageCard("읽기를 허용하지 않았어요", source = null) {
                        BodyText("샘플 기록으로 먼저 둘러보고, 나중에 설정 > 연결과 기록 안내에서 연결할 수 있어요.")
                    }
                }
                ReplayButton(if (asked) "다시 연결하기" else "Samsung Health 연결", {
                    asked = true
                    activity?.let(vm::connect)
                })
                ReplayButton("샘플 기록으로 둘러보기", finish, secondary = true)
            }
            is ConnectionState.PlatformIssue -> {
                MessageCard("Samsung Health를 쓸 수 없어요", source = "오류 코드 ${s.code ?: "-"}") { BodyText(s.message) }
                if (s.resolvable) ReplayButton("해결하기", { activity?.let { vm.resolve(it) } })
                ReplayButton("다시 확인", vm::retry, secondary = true)
                ReplayButton("샘플 기록으로 둘러보기", finish, secondary = true)
            }
            is ConnectionState.Failed -> {
                MessageCard("연결을 확인하지 못했어요", source = s.message) { BodyText("잠시 후 다시 확인하거나 샘플 기록으로 둘러볼 수 있어요.") }
                ReplayButton("다시 확인", vm::retry, secondary = true)
                ReplayButton("샘플 기록으로 둘러보기", finish, secondary = true)
            }
        }
    }
}

@Composable
private fun Bullet(text: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        BodyText("·")
        BodyText(text)
    }
}
