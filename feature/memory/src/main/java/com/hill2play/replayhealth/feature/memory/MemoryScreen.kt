package com.hill2play.replayhealth.feature.memory

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.hill2play.replayhealth.core.data.HealthSource
import com.hill2play.replayhealth.core.data.VaultRepository
import com.hill2play.replayhealth.core.data.dayFlow
import com.hill2play.replayhealth.core.designsystem.BodyText
import com.hill2play.replayhealth.core.designsystem.Failed
import com.hill2play.replayhealth.core.designsystem.Loading
import com.hill2play.replayhealth.core.designsystem.LocalReplayColors
import com.hill2play.replayhealth.core.designsystem.MemoryField
import com.hill2play.replayhealth.core.designsystem.MessageCard
import com.hill2play.replayhealth.core.designsystem.NoRecord
import com.hill2play.replayhealth.core.designsystem.ReplayButton
import com.hill2play.replayhealth.core.designsystem.ReplayType
import com.hill2play.replayhealth.core.designsystem.ScreenFrame
import com.hill2play.replayhealth.core.domain.DayStats
import com.hill2play.replayhealth.core.model.Day
import com.hill2play.replayhealth.core.model.Load
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import java.time.LocalDate
import javax.inject.Inject

/** 기억 남기기 (A03). 경로 `days/{date}/memory?mode=`. */
@HiltViewModel
class MemoryViewModel @Inject constructor(
    health: HealthSource,
    private val vaultRepo: VaultRepository,
    saved: SavedStateHandle,
) : ViewModel() {
    val date: LocalDate = LocalDate.parse(checkNotNull(saved.get<String>("date")))
    val day: StateFlow<Load<Day?>> = health.dayFlow(date)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), Load.Loading)
    val vault = vaultRepo.vault
    val storageError = vaultRepo.storageError

    fun editDraft(date: String, text: String) = vaultRepo.editDraft(date, text)
}

// ---------------------------------------------------------------- 기억 남기기 (A03)

@Composable
fun MemoryScreen(onBack: () -> Unit, onPostcard: (skip: Boolean) -> Unit, onExplore: () -> Unit) {
    val vm: MemoryViewModel = hiltViewModel()
    val date = vm.date
    val day by vm.day.collectAsStateWithLifecycle()
    val vault by vm.vault.collectAsStateWithLifecycle()
    val storageError by vm.storageError.collectAsStateWithLifecycle()
    val c = LocalReplayColors.current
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

