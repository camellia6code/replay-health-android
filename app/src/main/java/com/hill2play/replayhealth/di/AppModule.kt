package com.hill2play.replayhealth.di

import android.content.Context
import com.hill2play.replayhealth.core.data.AppSettings
import com.hill2play.replayhealth.core.data.HealthSource
import com.hill2play.replayhealth.core.data.SharedPreferencesAppSettings
import com.hill2play.replayhealth.core.data.SharedPreferencesVaultRepository
import com.hill2play.replayhealth.core.data.VaultRepository
import com.hill2play.replayhealth.health.SamsungHealthSource
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/** 화면 모듈이 받는 인터페이스 → 실제 구현 연결. */
@Module
@InstallIn(SingletonComponent::class)
abstract class AppModule {
    @Binds
    abstract fun bindHealthSource(impl: SamsungHealthSource): HealthSource

    companion object {
        @Provides
        @Singleton
        fun provideVaultRepository(@ApplicationContext context: Context): VaultRepository =
            SharedPreferencesVaultRepository(context)

        @Provides
        @Singleton
        fun provideAppSettings(@ApplicationContext context: Context): AppSettings =
            SharedPreferencesAppSettings(context)
    }
}
