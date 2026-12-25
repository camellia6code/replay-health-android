package com.hill2play.replayhealth.crash

import android.content.Context
import android.os.Build
import com.hill2play.replayhealth.BuildConfig
import com.hill2play.replayhealth.core.data.CrashReport
import com.hill2play.replayhealth.core.data.CrashReports
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 크래시를 앱 전용 폴더(files/crashes)에 텍스트 파일로 남긴다.
 * - 백업 규칙에 넣지 않았으므로 백업되지 않고, 밖으로 보내지도 않는다.
 * - 최근 [MAX_FILES]개만 둔다.
 * - 기록한 뒤에는 원래 처리기(시스템)에 넘겨 평소처럼 앱이 종료된다.
 * PC에서 보기(디버그 빌드): scripts/crashes.sh
 */
@Singleton
class FileCrashReports @Inject constructor(@ApplicationContext context: Context) : CrashReports {
    private val dir = File(context.filesDir, "crashes")
    // 백업되는 replay_settings와 분리한다.
    private val prefs = context.getSharedPreferences("replay_crash", Context.MODE_PRIVATE)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _unseen = MutableStateFlow(0)
    override val unseen: StateFlow<Int> = _unseen.asStateFlow()

    init {
        scope.launch {
            val seen = prefs.getLong(KEY_SEEN, 0L)
            _unseen.value = files().count { it.lastModified() > seen }
        }
    }

    /** 앱 시작 때 한 번. */
    fun install() {
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            runCatching { write(thread, error) }
            if (previous != null) previous.uncaughtException(thread, error)
            else android.os.Process.killProcess(android.os.Process.myPid())
        }
    }

    private fun write(thread: Thread, error: Throwable) {
        dir.mkdirs()
        val now = LocalDateTime.now()
        val text = buildString {
            appendLine("시각: ${now.withNano(0)}")
            appendLine("앱: ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE}) ${if (BuildConfig.DEBUG) "debug" else "release"}")
            appendLine("기기: ${Build.MANUFACTURER} ${Build.MODEL} · Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
            appendLine("스레드: ${thread.name}")
            appendLine()
            append(error.stackTraceToString())
        }
        File(dir, "crash-${now.format(FILE_TIME)}.txt").writeText(text)
        files().drop(MAX_FILES).forEach { it.delete() }
    }

    /** 최근 것부터. */
    private fun files(): List<File> =
        dir.listFiles { f -> f.isFile && f.name.startsWith("crash-") && f.name.endsWith(".txt") }
            ?.sortedByDescending { it.name } ?: emptyList()

    override fun markSeen() {
        prefs.edit().putLong(KEY_SEEN, System.currentTimeMillis()).apply()
        _unseen.value = 0
    }

    override suspend fun list(): List<CrashReport> = withContext(Dispatchers.IO) {
        files().mapNotNull { f ->
            runCatching {
                val text = f.readText()
                val time = LocalDateTime.parse(f.name.removePrefix("crash-").removeSuffix(".txt"), FILE_TIME)
                val headline = text.substringAfter("\n\n", text).lineSequence().firstOrNull().orEmpty().take(200)
                CrashReport(f.name, time, headline, text)
            }.getOrNull()
        }
    }

    override suspend fun clear() {
        withContext(Dispatchers.IO) { files().forEach { it.delete() } }
        markSeen()
    }

    private companion object {
        const val MAX_FILES = 20
        const val KEY_SEEN = "seen_at"
        val FILE_TIME: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss-SSS")
    }
}
