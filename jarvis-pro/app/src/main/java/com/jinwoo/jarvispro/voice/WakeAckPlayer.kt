package com.jinwoo.jarvispro.voice

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.os.Handler
import android.os.Looper
import com.jinwoo.jarvispro.R
import com.jinwoo.jarvispro.core.WakeAckPolicy

/**
 * 호출어 응답 전용 재생기.
 *
 * 진우님이 고른 음성("네! 자비스 준비되었습니다!", `res/raw/jarvis_ready.mp3`)을 MediaPlayer로
 * 먼저 재생하고, 파일이 없거나 재생 오류가 나면 [onFallback]으로 TTS 폴백을 부른다.
 */
class WakeAckPlayer(context: Context) {
    private val appContext = context.applicationContext
    private val main = Handler(Looper.getMainLooper())
    private var player: MediaPlayer? = null
    private var guard: Runnable? = null

    fun play(onDone: () -> Unit, onFallback: () -> Unit) {
        release()
        val mp: MediaPlayer = try {
            val p = MediaPlayer()
            p.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ASSISTANT)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build(),
            )
            appContext.resources.openRawResourceFd(R.raw.jarvis_ready).use { afd ->
                p.setDataSource(afd.fileDescriptor, afd.startOffset, afd.length)
            }
            p.prepare()
            p
        } catch (e: Exception) {
            onFallback()
            return
        }
        player = mp
        var finished = false
        fun finish(fallback: Boolean) {
            if (finished) return
            finished = true
            guard?.let { main.removeCallbacks(it) }
            guard = null
            release()
            if (fallback) onFallback() else onDone()
        }
        mp.setOnCompletionListener { finish(false) }
        mp.setOnErrorListener { _, _, _ ->
            finish(true)
            true
        }
        try {
            mp.start()
        } catch (e: Exception) {
            finish(true)
            return
        }
        // 2초 클립이지만, 어떤 이유로 끝나지 않으면 최대 4초 뒤 폴백한다.
        val timeout = Runnable { finish(true) }
        guard = timeout
        main.postDelayed(timeout, MAX_PLAY_MS)
    }

    fun release() {
        guard?.let { main.removeCallbacks(it) }
        guard = null
        val p = player
        player = null
        try {
            if (p != null) {
                p.setOnCompletionListener(null)
                p.setOnErrorListener(null)
                p.stop()
            }
        } catch (e: Exception) {
            // ignore
        }
        try {
            p?.release()
        } catch (e: Exception) {
            // ignore
        }
    }

    companion object {
        const val MAX_PLAY_MS = 4000L
        const val RAW_NAME = WakeAckPolicy.RAW_RESOURCE_NAME
        const val TTS_FALLBACK = WakeAckPolicy.TTS_FALLBACK_TEXT
    }
}
