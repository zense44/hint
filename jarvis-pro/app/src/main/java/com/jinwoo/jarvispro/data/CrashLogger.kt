package com.jinwoo.jarvispro.data

import android.content.Context
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 미처리 크래시 기록: 다음 실행 때 설정/진단 화면에서 한 번 보여주고 파일을 지운다.
 */
object CrashLogger {
    private const val FILE_NAME = "jarvis_last_crash.txt"
    private const val MAX_CHARS = 20_000

    @Volatile
    private var installed = false

    fun install(context: Context) {
        if (installed) return
        installed = true
        val appContext = context.applicationContext
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            runCatching {
                val time = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.KOREA).format(Date())
                val text = "[$time] thread=${thread.name}\n" + error.stackTraceToString()
                File(appContext.filesDir, FILE_NAME).writeText(text.take(MAX_CHARS))
            }
            previous?.uncaughtException(thread, error)
        }
    }

    /** 저장된 지난 크래시를 읽고 파일을 삭제한다. 없으면 null. */
    fun consume(context: Context): String? {
        val file = File(context.applicationContext.filesDir, FILE_NAME)
        if (!file.exists()) return null
        val text = runCatching { file.readText() }.getOrNull()
        runCatching { file.delete() }
        return text?.takeIf { it.isNotBlank() }
    }
}
