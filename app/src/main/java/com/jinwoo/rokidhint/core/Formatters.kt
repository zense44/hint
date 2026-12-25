package com.jinwoo.rokidhint.core

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** 화면·기록 공용 날짜/시간 표기. 모두 한국어. */
object Formatters {
    private const val TZ_NOTE = "Asia/Seoul"

    private fun formatter(pattern: String): SimpleDateFormat =
        SimpleDateFormat(pattern, Locale.KOREAN)

    fun dateTime(ms: Long): String = formatter("yyyy-MM-dd (E) HH:mm").format(Date(ms))
    fun dateOnly(ms: Long): String = formatter("yyyy년 M월 d일 (E)").format(Date(ms))
    fun clock(ms: Long): String = formatter("HH:mm").format(Date(ms))
    fun timeWithSeconds(ms: Long): String = formatter("HH:mm:ss").format(Date(ms))
    fun shortDate(ms: Long): String = formatter("M월 d일 HH:mm").format(Date(ms))

    fun duration(ms: Long): String {
        val sec = (ms.coerceAtLeast(0L) / 1000L)
        val m = sec / 60
        val s = sec % 60
        return when {
            m <= 0 -> "${s}초"
            s == 0L -> "${m}분"
            else -> "${m}분 ${s}초"
        }
    }

    fun defaultSessionTitle(nowMs: Long, prepTitle: String? = null): String {
        val cleanPrep = prepTitle?.trim().orEmpty()
        return if (cleanPrep.isNotEmpty()) cleanPrep.take(60)
        else "대화 ${shortDate(nowMs)}"
    }

    fun charCount(n: Int): String = String.format(Locale.KOREA, "%,d", n)
}
