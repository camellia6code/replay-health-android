package com.hill2play.replayhealth

import android.app.Application
import android.os.Bundle
import android.graphics.Color
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import com.hill2play.replayhealth.ui.ReplayApp

class ReplayHealthApp : Application()

class MainActivity : ComponentActivity() {
    private val appViewModel: AppViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // 밝은 배경 위에 어두운 상태바 아이콘
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
        )
        setContent { ReplayApp(appViewModel) }
    }

    override fun onResume() {
        super.onResume()
        // Samsung Health 설정(권한, 개발자 모드)을 바꾸고 돌아왔을 때 다시 확인
        appViewModel.refreshConnection()
    }
}
