package com.hill2play.replayhealth.core.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** 화면 모드. 기본은 시스템 설정(다크 모드)을 따른다. */
enum class ThemeMode(val label: String, val summary: String) {
    SYSTEM("시스템 설정 따름", "폰의 다크 모드 설정에 맞춰요"),
    LIGHT("밝게", "항상 밝은 화면"),
    DARK("어둡게", "항상 어두운 화면"),
}

/** 앱 설정: 화면 모드, 첫 실행 안내를 마쳤는지, 개발자 옵션 켜짐 여부. */
interface AppSettings {
    val themeMode: StateFlow<ThemeMode>
    fun setThemeMode(mode: ThemeMode)

    val onboardingDone: StateFlow<Boolean>
    fun setOnboardingDone()

    val developerMode: StateFlow<Boolean>
    fun setDeveloperMode(on: Boolean)
}

class SharedPreferencesAppSettings(context: Context) : AppSettings {
    private val prefs = context.applicationContext.getSharedPreferences("replay_settings", Context.MODE_PRIVATE)
    private val _themeMode = MutableStateFlow(
        runCatching { ThemeMode.valueOf(prefs.getString(KEY_THEME, null) ?: "SYSTEM") }.getOrDefault(ThemeMode.SYSTEM),
    )
    override val themeMode: StateFlow<ThemeMode> = _themeMode.asStateFlow()

    override fun setThemeMode(mode: ThemeMode) {
        _themeMode.value = mode
        prefs.edit().putString(KEY_THEME, mode.name).apply()
    }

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
        const val KEY_THEME = "theme_mode"
    }
}
