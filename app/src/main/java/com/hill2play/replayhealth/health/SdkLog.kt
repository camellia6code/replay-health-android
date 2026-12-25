package com.hill2play.replayhealth.health

import android.util.Log
import com.hill2play.replayhealth.BuildConfig

/**
 * Samsung Health Data SDK 호출 기록 (디버그 빌드에서만).
 * 확인: `adb logcat -s RH-SDK` 또는 scripts/sdklog.sh
 * 건강 데이터가 로그에 남지 않도록 릴리스 빌드에서는 아무것도 쓰지 않는다.
 */
internal object SdkLog {
    const val TAG = "RH-SDK"

    fun i(message: String) {
        if (BuildConfig.DEBUG) Log.i(TAG, message)
    }

    /** SDK 호출 하나를 감싸 이름·소요 시간·결과 요약·오류를 남긴다. */
    inline fun <T> call(api: String, summary: (T) -> String, block: () -> T): T {
        val start = System.nanoTime()
        try {
            val result = block()
            i("$api → ${summary(result)} (${(System.nanoTime() - start) / 1_000_000}ms)")
            return result
        } catch (e: Throwable) {
            i("$api → 오류 ${e.javaClass.simpleName}: ${e.message} (${(System.nanoTime() - start) / 1_000_000}ms)")
            throw e
        }
    }
}
