package com.hill2play.replayhealth

import android.app.Application
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.hill2play.replayhealth.core.data.AppSettings
import com.hill2play.replayhealth.core.data.HealthSource
import com.hill2play.replayhealth.ui.ReplayApp
import dagger.hilt.android.AndroidEntryPoint
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject

@HiltAndroidApp
class ReplayHealthApp : Application()

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    @Inject lateinit var health: HealthSource
    @Inject lateinit var settings: AppSettings

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // 밝은 배경 위에 어두운 상태바 아이콘
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
        )
        setContent { ReplayApp(health, settings) }
    }

    override fun onResume() {
        super.onResume()
        // Samsung Health 설정(권한, 개발자 모드)을 바꾸고 돌아왔을 때 다시 확인
        health.refresh()
    }
}
