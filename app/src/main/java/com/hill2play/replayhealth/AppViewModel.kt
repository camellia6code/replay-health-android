package com.hill2play.replayhealth

import android.app.Activity
import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.hill2play.replayhealth.data.HealthRepository
import com.hill2play.replayhealth.data.SampleHealthRepository
import com.hill2play.replayhealth.data.Vault
import com.hill2play.replayhealth.data.VaultStore
import com.hill2play.replayhealth.health.ConnectionState
import com.hill2play.replayhealth.health.SamsungHealthConnection
import com.hill2play.replayhealth.health.SamsungHealthRepository
import com.hill2play.replayhealth.model.Postcard
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** 데이터 출처 선택. AUTO: 연결되면 Samsung Health, 아니면 샘플. */
enum class SourcePref { AUTO, SAMPLE }

class AppViewModel(app: Application) : AndroidViewModel(app) {
    private val prefs = app.getSharedPreferences("replay_settings", Context.MODE_PRIVATE)
    private val connection = SamsungHealthConnection(app)
    private val sample = SampleHealthRepository()
    private var samsung: SamsungHealthRepository? = null
    private val vaultStore = VaultStore(app)

    private val _sourcePref = MutableStateFlow(
        runCatching { SourcePref.valueOf(prefs.getString("source", "AUTO")!!) }.getOrDefault(SourcePref.AUTO),
    )
    val sourcePref: StateFlow<SourcePref> = _sourcePref.asStateFlow()

    private val _connection = MutableStateFlow<ConnectionState>(ConnectionState.Checking)
    val connectionState: StateFlow<ConnectionState> = _connection.asStateFlow()

    private val _repository = MutableStateFlow<HealthRepository>(sample)
    val repository: StateFlow<HealthRepository> = _repository.asStateFlow()

    private val _vault = MutableStateFlow(Vault())
    val vault: StateFlow<Vault> = _vault.asStateFlow()

    private val _storageError = MutableStateFlow<String?>(null)
    val storageError: StateFlow<String?> = _storageError.asStateFlow()

    init {
        reloadVault()
        refreshConnection()
    }

    fun samsungRepository(): SamsungHealthRepository? = samsung

    fun refreshConnection() {
        viewModelScope.launch {
            _connection.value = ConnectionState.Checking
            _connection.value = connection.check()
            updateRepository()
        }
    }

    fun connect(activity: Activity) {
        viewModelScope.launch {
            _connection.value = connection.request(activity)
            updateRepository()
        }
    }

    fun resolve(activity: Activity): Boolean = connection.resolve(activity)

    fun setSourcePref(pref: SourcePref) {
        _sourcePref.value = pref
        prefs.edit().putString("source", pref.name).apply()
        updateRepository()
    }

    private fun updateRepository() {
        val connected = _connection.value == ConnectionState.Connected
        if (connected && samsung == null) samsung = SamsungHealthRepository(connection.store)
        _repository.value = if (connected && _sourcePref.value == SourcePref.AUTO) samsung!! else sample
    }

    // ---- 보관함 (웹앱 Vault) ----

    fun reloadVault() {
        vaultStore.load()
            .onSuccess { _vault.value = it; _storageError.value = null }
            .onFailure { _storageError.value = "기기에 저장된 기록을 읽지 못했어요. 새 메모는 화면에만 유지됩니다." }
    }

    private fun persist(next: Vault): Boolean {
        _vault.value = next
        if (_storageError.value != null) return false
        val ok = vaultStore.save(next)
        if (!ok) _storageError.value = "기기 저장 공간이 부족하거나 저장이 차단되었어요. 메모는 이 화면에 남아 있습니다."
        return ok
    }

    fun editDraft(date: String, text: String) { persist(_vault.value.withDraft(date, text)) }
    fun saveCard(card: Postcard): Boolean = persist(_vault.value.upsert(card))
    fun deleteCard(id: String): Boolean = persist(_vault.value.remove(id))

    fun clearLocalData() {
        vaultStore.clear()
        _storageError.value = null
        _vault.value = Vault()
    }
}
