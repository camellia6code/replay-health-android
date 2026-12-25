package com.hill2play.replayhealth.di

import android.content.Context
import androidx.room.Room
import androidx.room.RoomDatabase
import com.hill2play.replayhealth.core.data.AppSettings
import com.hill2play.replayhealth.core.data.CacheMaintenance
import com.hill2play.replayhealth.core.data.CrashReports
import com.hill2play.replayhealth.crash.FileCrashReports
import com.hill2play.replayhealth.core.data.HealthOverviewSource
import com.hill2play.replayhealth.core.data.HealthSource
import com.hill2play.replayhealth.core.data.RoomCacheMaintenance
import com.hill2play.replayhealth.core.data.RoomVaultRepository
import com.hill2play.replayhealth.core.data.SharedPreferencesAppSettings
import com.hill2play.replayhealth.core.data.VaultRepository
import com.hill2play.replayhealth.core.database.HealthCacheDao
import com.hill2play.replayhealth.core.database.HealthCacheDatabase
import com.hill2play.replayhealth.core.database.VaultDatabase
import com.hill2play.replayhealth.health.SamsungHealthOverview
import com.hill2play.replayhealth.health.SamsungHealthSource
import com.hill2play.replayhealth.health.SdkLog
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import javax.inject.Singleton

/** 화면 모듈이 받는 인터페이스 → 실제 구현 연결. */
@Module
@InstallIn(SingletonComponent::class)
abstract class AppModule {
    @Binds
    abstract fun bindHealthSource(impl: SamsungHealthSource): HealthSource

    @Binds
    abstract fun bindHealthOverview(impl: SamsungHealthOverview): HealthOverviewSource

    @Binds
    abstract fun bindCrashReports(impl: FileCrashReports): CrashReports

    companion object {
        /** 앱이 살아 있는 동안 쓰는 작업 범위 (DB 쓰기 등). */
        @Provides
        @Singleton
        fun provideAppScope(): CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

        /** 보관함 DB. 백업 대상이라 파일 하나로 끝나도록 TRUNCATE 저널을 쓴다. */
        @Provides
        @Singleton
        fun provideVaultDatabase(@ApplicationContext context: Context): VaultDatabase =
            Room.databaseBuilder(context, VaultDatabase::class.java, VaultDatabase.NAME)
                .setJournalMode(RoomDatabase.JournalMode.TRUNCATE)
                .build()

        /** 걸음 캐시 DB. 백업하지 않는다. */
        @Provides
        @Singleton
        fun provideHealthCacheDatabase(@ApplicationContext context: Context): HealthCacheDatabase =
            Room.databaseBuilder(context, HealthCacheDatabase::class.java, HealthCacheDatabase.NAME).build()

        @Provides
        fun provideHealthCacheDao(db: HealthCacheDatabase): HealthCacheDao = db.healthCacheDao()

        @Provides
        @Singleton
        fun provideVaultRepository(
            @ApplicationContext context: Context,
            db: VaultDatabase,
            scope: CoroutineScope,
        ): VaultRepository = RoomVaultRepository(context, db.vaultDao(), scope, SdkLog::i)

        @Provides
        @Singleton
        fun provideCacheMaintenance(dao: HealthCacheDao): CacheMaintenance = RoomCacheMaintenance(dao)

        @Provides
        @Singleton
        fun provideAppSettings(@ApplicationContext context: Context): AppSettings =
            SharedPreferencesAppSettings(context)
    }
}
