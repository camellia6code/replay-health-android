package com.hill2play.replayhealth.feature.vault

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.hill2play.replayhealth.core.data.VaultRepository
import com.hill2play.replayhealth.core.designsystem.BodyText
import com.hill2play.replayhealth.core.designsystem.LocalNotify
import com.hill2play.replayhealth.core.designsystem.LocalReplayColors
import com.hill2play.replayhealth.core.designsystem.MessageCard
import com.hill2play.replayhealth.core.designsystem.PostcardExporter
import com.hill2play.replayhealth.core.designsystem.PostcardView
import com.hill2play.replayhealth.core.designsystem.ReplayButton
import com.hill2play.replayhealth.core.designsystem.ReplayType
import com.hill2play.replayhealth.core.designsystem.ScreenFrame
import com.hill2play.replayhealth.core.designsystem.Small
import com.hill2play.replayhealth.core.designsystem.TextLink
import com.hill2play.replayhealth.core.model.Postcard
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.launch
import java.time.LocalDate
import javax.inject.Inject

/** 엽서 보관함. */
@HiltViewModel
class VaultViewModel @Inject constructor(private val vaultRepo: VaultRepository) : ViewModel() {
    val vault = vaultRepo.vault
    val storageError = vaultRepo.storageError

    fun reloadVault(onResult: (Boolean) -> Unit) {
        viewModelScope.launch { onResult(vaultRepo.reload()) }
    }
    fun editDraft(date: String, text: String) = vaultRepo.editDraft(date, text)
    fun deleteCard(id: String): Boolean = vaultRepo.deleteCard(id)
}

// ---------------------------------------------------------------- 보관함

@Composable
fun VaultScreen(onEdit: (LocalDate) -> Unit, onHome: () -> Unit) {
    val vm: VaultViewModel = hiltViewModel()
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
                ReplayButton("저장소 다시 확인", {
                    vm.reloadVault { ok -> notify(if (ok) "저장된 기록을 다시 읽었어요." else "아직 저장소를 읽을 수 없어요.") }
                }, secondary = true)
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

