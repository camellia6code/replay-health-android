package com.hill2play.replayhealth

import android.app.Application
import android.content.Context
import androidx.test.runner.AndroidJUnitRunner
import dagger.hilt.android.testing.HiltTestApplication

/** UI 테스트용 실행기: 앱 대신 Hilt 테스트 앱으로 띄워 [TestAppModule]의 가짜 구현을 쓴다. */
class HiltTestRunner : AndroidJUnitRunner() {
    override fun newApplication(cl: ClassLoader?, className: String?, context: Context?): Application =
        super.newApplication(cl, HiltTestApplication::class.java.name, context)
}
