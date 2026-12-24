package com.hill2play.replayhealth.feature.postcard

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.hill2play.replayhealth.core.data.HealthSource
import com.hill2play.replayhealth.core.data.VaultRepository
import com.hill2play.replayhealth.core.data.dayFlow
import com.hill2play.replayhealth.core.designsystem.Failed
import com.hill2play.replayhealth.core.designsystem.Loading
import com.hill2play.replayhealth.core.designsystem.LocalNotify
import com.hill2play.replayhealth.core.designsystem.MemoryField
import com.hill2play.replayhealth.core.designsystem.NoRecord
import com.hill2play.replayhealth.core.designsystem.PostcardExporter
import com.hill2play.replayhealth.core.designsystem.PostcardView
import com.hill2play.replayhealth.core.designsystem.ReplayButton
import com.hill2play.replayhealth.core.designsystem.ScreenFrame
import com.hill2play.replayhealth.core.designsystem.Small
import com.hill2play.replayhealth.core.designsystem.TextLink
import com.hill2play.replayhealth.core.domain.DayStats
import com.hill2play.replayhealth.core.model.Day
import com.hill2play.replayhealth.core.model.Load
import com.hill2play.replayhealth.core.model.Postcard
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import javax.inject.Inject

/** 엽서 (A04 · B04). 경로 `days/{date}/postcard?mode=&skip=`. */
@HiltViewModel
class PostcardViewModel @Inject constructor(
    health: HealthSource,
    private val vaultRepo: VaultRepository,
    saved: SavedStateHandle,
) : ViewModel() {
    val date: LocalDate = LocalDate.parse(checkNotNull(saved.get<String>("date")))
    val skipInitially: Boolean = saved.get<Boolean>("skip") ?: false
    val day: StateFlow<Load<Day?>> = health.dayFlow(date)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), Load.Loading)
    val vault = vaultRepo.vault
    val storageError = vaultRepo.storageError

    fun editDraft(date: String, text: String) = vaultRepo.editDraft(date, text)
    fun saveCard(card: Postcard): Boolean = vaultRepo.saveCard(card)
}

// ---------------------------------------------------------------- 엽서 (A04 · B04)

@Composable
fun PostcardScreen(onBack: () -> Unit, onVault: () -> Unit, onExplore: () -> Unit) {
    val vm: PostcardViewModel = hiltViewModel()
    val date = vm.date
    val day by vm.day.collectAsStateWithLifecycle()
    val vault by vm.vault.collectAsStateWithLifecycle()
    val storageError by vm.storageError.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val notify = LocalNotify.current
    val scope = rememberCoroutineScope()
    var withoutMemo by rememberSaveable { mutableStateOf(vm.skipInitially) }
    var busy by remember { mutableStateOf(false) }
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

