package com.hill2play.replayhealth.core.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** 앱 설정: 첫 실행 안내를 마쳤는지, 개발자 옵션 켜짐 여부. */
interface AppSettings {
    val onboardingDone: StateFlow<Boolean>
    fun setOnboardingDone()

    val developerMode: StateFlow<Boolean>
    fun setDeveloperMode(on: Boolean)
}

class SharedPreferencesAppSettings(context: Context) : AppSettings {
    private val prefs = context.applicationContext.getSharedPreferences("replay_settings", Context.MODE_PRIVATE)
    private val _onboardingDone = MutableStateFlow(prefs.getBoolean(KEY_ONBOARDING, false))
    override val onboardingDone: StateFlow<Boolean> = _onboardingDone.asStateFlow()

    override fun setOnboardingDone() {
        _onboardingDone.value = true
        prefs.edit().putBoolean(KEY_ONBOARDING, true).apply()
    }

    private val _developerMode = MutableStateFlow(prefs.getBoolean(KEY_DEVELOPER, false))
    override val developerMode: StateFlow<Boolean> = _developerMode.asStateFlow()

    override fun setDeveloperMode(on: Boolean) {
        _developerMode.value = on
        prefs.edit().putBoolean(KEY_DEVELOPER, on).apply()
    }

    private companion object {
        const val KEY_DEVELOPER = "developer_mode"
        const val KEY_ONBOARDING = "onboarding_done"
    }
}
