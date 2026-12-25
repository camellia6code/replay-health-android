package com.hill2play.replayhealth

import android.app.Application
import android.app.UiModeManager
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hill2play.replayhealth.core.data.AppSettings
import com.hill2play.replayhealth.core.data.CrashReports
import com.hill2play.replayhealth.crash.FileCrashReports
import com.hill2play.replayhealth.core.data.HealthSource
import com.hill2play.replayhealth.core.data.ThemeMode
import com.hill2play.replayhealth.ui.ReplayApp
import dagger.hilt.android.AndroidEntryPoint
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject

@HiltAndroidApp
class ReplayHealthApp : Application() {
    @Inject lateinit var crashes: FileCrashReports

    override fun onCreate() {
        super.onCreate()
        // 앱이 예기치 않게 꺼지면 원인을 기기 안에 남긴다(개발자 옵션 > 크래시 기록).
        crashes.install()
    }
}

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    @Inject lateinit var health: HealthSource
    @Inject lateinit var settings: AppSettings
    @Inject lateinit var crashes: CrashReports

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val themeMode by settings.themeMode.collectAsStateWithLifecycle()
            val systemDark = isSystemInDarkTheme()
            val dark = when (themeMode) {
                ThemeMode.SYSTEM -> systemDark
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }
            // 배경이 밝으면 어두운 상태바 아이콘, 어두우면 밝은 아이콘
            DisposableEffect(dark) {
                enableEdgeToEdge(
                    statusBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { dark },
                    navigationBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { dark },
                )
                onDispose {}
            }
            // Android 12+: 앱별 야간 모드로 저장해 두면 다음 실행의 시작 화면(창 배경)도 같은 모드로 뜬다.
            // 시스템이 이 값을 기억하므로, 사용자가 설정을 바꿀 때만 적용한다. 앱을 켤 때마다 적용하면
            // 값이 다를 경우 화면이 한 번 다시 만들어진다(설정 변경으로 액티비티 재생성).
            var appliedMode by rememberSaveable { mutableStateOf<ThemeMode?>(null) }
            LaunchedEffect(themeMode) {
                if (appliedMode != null && appliedMode != themeMode) applyAppNightMode(themeMode)
                appliedMode = themeMode
            }
            ReplayApp(health, settings, crashes, dark)
        }
    }

    private fun applyAppNightMode(mode: ThemeMode) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
        val ui = getSystemService(UiModeManager::class.java) ?: return
        val want = when (mode) {
            ThemeMode.SYSTEM -> UiModeManager.MODE_NIGHT_AUTO
            ThemeMode.LIGHT -> UiModeManager.MODE_NIGHT_NO
            ThemeMode.DARK -> UiModeManager.MODE_NIGHT_YES
        }
        ui.setApplicationNightMode(want)
    }

    override fun onResume() {
        super.onResume()
        // Samsung Health 설정(권한, 개발자 모드)을 바꾸고 돌아왔을 때 다시 확인
        health.refresh()
    }
}
