package com.hill2play.replayhealth

import android.app.Activity
import com.hill2play.replayhealth.core.data.AppSettings
import com.hill2play.replayhealth.core.data.CacheMaintenance
import com.hill2play.replayhealth.core.data.CrashReports
import com.hill2play.replayhealth.core.data.HealthRepository
import com.hill2play.replayhealth.core.data.HealthMetric
import com.hill2play.replayhealth.core.data.HealthOverviewSource
import com.hill2play.replayhealth.core.data.HealthSource
import com.hill2play.replayhealth.core.data.OverviewResult
import com.hill2play.replayhealth.core.data.SampleHealthRepository
import com.hill2play.replayhealth.core.data.ThemeMode
import com.hill2play.replayhealth.core.data.VaultRepository
import com.hill2play.replayhealth.core.model.ConnectionState
import com.hill2play.replayhealth.core.model.Postcard
import com.hill2play.replayhealth.core.model.SourcePref
import com.hill2play.replayhealth.core.model.Vault
import com.hill2play.replayhealth.di.AppModule
import dagger.Module
import dagger.Provides
import dagger.hilt.components.SingletonComponent
import dagger.hilt.testing.TestInstallIn
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.time.LocalDate
import javax.inject.Singleton

/**
 * 앱의 [AppModule]을 통째로 바꾼다. Samsung Health·기기 저장소를 전혀 쓰지 않으므로
 * 폰에 있는 실제 엽서·설정·걸음 캐시를 건드리지 않는다.
 */
@Module
@TestInstallIn(components = [SingletonComponent::class], replaces = [AppModule::class])
object TestAppModule {
    @Provides @Singleton fun health(): HealthSource = FakeHealthSource()
    @Provides @Singleton fun vault(): VaultRepository = FakeVaultRepository()
    @Provides @Singleton fun settings(): AppSettings = FakeAppSettings()
    @Provides @Singleton fun crashes(): CrashReports = object : CrashReports {
        override val unseen = MutableStateFlow(0)
        override fun markSeen() = Unit
        override suspend fun list() = emptyList<com.hill2play.replayhealth.core.data.CrashReport>()
        override suspend fun clear() = Unit
    }
    @Provides @Singleton fun overview(): HealthOverviewSource = object : HealthOverviewSource {
        override suspend fun granted(): Set<HealthMetric>? = null
        override suspend fun request(activity: Activity, metrics: Set<HealthMetric>): Set<HealthMetric>? = null
        override suspend fun overview(metric: HealthMetric) = OverviewResult.NoData
    }
    @Provides @Singleton fun cache(): CacheMaintenance = object : CacheMaintenance {
        override suspend fun summary() = "테스트"
        override suspend fun clear() = Unit
    }
}

/** 웹앱 샘플 4일. 연결은 "권한 필요"(연결 전) 상태. */
class FakeHealthSource : HealthSource {
    override val repository: StateFlow<HealthRepository> = MutableStateFlow(SampleHealthRepository())
    override val connection: StateFlow<ConnectionState> = MutableStateFlow(ConnectionState.NeedPermission)
    override val sourcePref = MutableStateFlow(SourcePref.AUTO)
    override val everConnected = MutableStateFlow(false)
    override fun refresh() = Unit
    override fun connect(activity: Activity) = Unit
    override fun resolve(activity: Activity) = false
    override fun setSourcePref(pref: SourcePref) { sourcePref.value = pref }
    override suspend fun diagnose(date: LocalDate): String? = null
    override suspend fun requestAllReadPermissions(activity: Activity): Int? = null
    override suspend fun inventory(): String? = null
}

/** 메모리에만 두는 보관함. */
class FakeVaultRepository : VaultRepository {
    override val vault = MutableStateFlow(Vault())
    override val storageError = MutableStateFlow<String?>(null)
    override suspend fun reload() = true
    override fun editDraft(date: String, text: String) { vault.value = vault.value.withDraft(date, text) }
    override fun saveCard(card: Postcard): Boolean { vault.value = vault.value.upsert(card); return true }
    override fun deleteCard(id: String): Boolean { vault.value = vault.value.remove(id); return true }
    override fun clear() { vault.value = Vault() }
}

/** 첫 실행 안내는 이미 본 상태. */
class FakeAppSettings : AppSettings {
    override val themeMode = MutableStateFlow(ThemeMode.SYSTEM)
    override fun setThemeMode(mode: ThemeMode) { themeMode.value = mode }
    override val onboardingDone = MutableStateFlow(true)
    override fun setOnboardingDone() { onboardingDone.value = true }
    override val developerMode = MutableStateFlow(false)
    override fun setDeveloperMode(on: Boolean) { developerMode.value = on }
    override val dashboardMetrics = MutableStateFlow(HealthMetric.DEFAULT)
    override fun setDashboardMetrics(list: List<HealthMetric>) { dashboardMetrics.value = list }
}
