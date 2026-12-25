package com.hill2play.replayhealth.di

import android.content.Context
import androidx.room.Room
import com.hill2play.replayhealth.core.data.AppSettings
import com.hill2play.replayhealth.core.data.CacheMaintenance
import com.hill2play.replayhealth.core.data.HealthSource
import com.hill2play.replayhealth.core.data.RoomCacheMaintenance
import com.hill2play.replayhealth.core.data.RoomVaultRepository
import com.hill2play.replayhealth.core.data.SharedPreferencesAppSettings
import com.hill2play.replayhealth.core.data.VaultRepository
import com.hill2play.replayhealth.core.database.HealthCacheDao
import com.hill2play.replayhealth.core.database.ReplayDatabase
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

    companion object {
        /** 앱이 살아 있는 동안 쓰는 작업 범위 (DB 쓰기 등). */
        @Provides
        @Singleton
        fun provideAppScope(): CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

        @Provides
        @Singleton
        fun provideDatabase(@ApplicationContext context: Context): ReplayDatabase =
            Room.databaseBuilder(context, ReplayDatabase::class.java, ReplayDatabase.NAME).build()

        @Provides
        fun provideHealthCacheDao(db: ReplayDatabase): HealthCacheDao = db.healthCacheDao()

        @Provides
        @Singleton
        fun provideVaultRepository(
            @ApplicationContext context: Context,
            db: ReplayDatabase,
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
