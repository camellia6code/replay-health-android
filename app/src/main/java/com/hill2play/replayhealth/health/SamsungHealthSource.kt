package com.hill2play.replayhealth.health

import android.app.Activity
import android.content.Context
import com.hill2play.replayhealth.core.data.CachedHealthRepository
import com.hill2play.replayhealth.core.data.HealthRepository
import com.hill2play.replayhealth.core.database.HealthCacheDao
import com.hill2play.replayhealth.core.data.HealthSource
import com.hill2play.replayhealth.core.data.SampleHealthRepository
import com.hill2play.replayhealth.core.model.ConnectionState
import com.hill2play.replayhealth.core.model.SourcePref
import com.samsung.android.sdk.health.data.HealthDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 앱 전체에서 하나만 쓰는 데이터 출처 (Hilt 싱글턴).
 * AUTO: Samsung Health에 연결되면 실데이터, 아니면 샘플. SAMPLE: 항상 샘플.
 */
@Singleton
class SamsungHealthSource @Inject constructor(
    @ApplicationContext context: Context,
    private val cacheDao: HealthCacheDao,
) : HealthSource {
    private val prefs = context.getSharedPreferences("replay_settings", Context.MODE_PRIVATE)
    private val connector = SamsungHealthConnection(context)
    private val sample = SampleHealthRepository()
    private var samsung: SamsungHealthRepository? = null

    /** 화면에 주는 실데이터 저장소: Samsung Health + Room 캐시(지난 날짜). */
    private var cached: HealthRepository? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _sourcePref = MutableStateFlow(
        runCatching { SourcePref.valueOf(prefs.getString("source", "AUTO")!!) }.getOrDefault(SourcePref.AUTO),
    )
    override val sourcePref: StateFlow<SourcePref> = _sourcePref.asStateFlow()

    private val _everConnected = MutableStateFlow(prefs.getBoolean("ever_connected", false))
    override val everConnected: StateFlow<Boolean> = _everConnected.asStateFlow()

    private val _connection = MutableStateFlow<ConnectionState>(ConnectionState.Checking)
    override val connection: StateFlow<ConnectionState> = _connection.asStateFlow()

    private val _repository = MutableStateFlow<HealthRepository>(sample)
    override val repository: StateFlow<HealthRepository> = _repository.asStateFlow()

    override fun refresh() {
        scope.launch {
            _connection.value = ConnectionState.Checking
            _connection.value = connector.check()
            updateRepository()
        }
    }

    override fun connect(activity: Activity) {
        scope.launch {
            _connection.value = connector.request(activity)
            updateRepository()
        }
    }

    override fun resolve(activity: Activity): Boolean = connector.resolve(activity)

    /** 연결된 경우에만 SDK 저장소 ("내 건강 데이터"처럼 걸음 외 종류를 읽을 때). */
    internal fun connectedStore(): HealthDataStore? =
        if (_connection.value == ConnectionState.Connected) connector.store else null

    override fun setSourcePref(pref: SourcePref) {
        _sourcePref.value = pref
        prefs.edit().putString("source", pref.name).apply()
        updateRepository()
    }

    override suspend fun diagnose(date: LocalDate): String? = samsung?.diagnose(date)

    override suspend fun requestAllReadPermissions(activity: Activity): Int? {
        if (_connection.value != ConnectionState.Connected) return null
        val granted = SdkLog.call("HealthDataStore.requestPermissions(전체 ${HealthInventory.permissions.size}종)", { s: Set<*> -> "허용 ${s.size}" }) {
            HealthInventory(connector.store).requestAll(activity)
        }
        return granted.size
    }

    override suspend fun inventory(): String? {
        if (_connection.value != ConnectionState.Connected) return null
        val inv = HealthInventory(connector.store)
        var rows: List<HealthInventory.Row>
        val ms = kotlin.system.measureTimeMillis { rows = inv.run() }
        return HealthInventory.report(rows, ms)
    }

    private fun updateRepository() {
        val connected = _connection.value == ConnectionState.Connected
        if (connected && !_everConnected.value) {
            _everConnected.value = true
            prefs.edit().putBoolean("ever_connected", true).apply()
        }
        if (connected && samsung == null) {
            samsung = SamsungHealthRepository(connector.store).also {
                cached = CachedHealthRepository(it, cacheDao, SdkLog::i)
            }
        }
        val next = if (connected && _sourcePref.value == SourcePref.AUTO) cached!! else sample
        // 같은 저장소면 그대로 둬서 화면이 다시 읽지 않게 한다 (onResume마다 refresh 하므로)
        if (_repository.value !== next) {
            _repository.value = next
            SdkLog.i("데이터 출처 → ${next.source} (연결=${_connection.value::class.simpleName}, 설정=${_sourcePref.value})")
        }
    }
}
