package com.jinwoo.jarvispro.voice

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.jinwoo.jarvispro.JarvisRuntime
import com.jinwoo.jarvispro.MainActivity
import com.jinwoo.jarvispro.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * 호출어 상시 대기 포그라운드 서비스(마이크 타입).
 *
 * 화면을 내리거나 다른 앱을 써도 "자비스" / "헤이 자비스"를 듣는다.
 * 알림에서 즉시 일시정지/계속 듣기/종료할 수 있다.
 */
class JarvisVoiceService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var collectJob: Job? = null
    private var isForeground = false

    override fun onCreate() {
        super.onCreate()
        JarvisRuntime.init(applicationContext)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action ?: ACTION_START) {
            ACTION_START -> {
                if (!startForegroundSafely()) {
                    diagLog("SVC", "포그라운드 시작 실패 (마이크/알림 권한 확인)")
                    stopSelf()
                    return START_NOT_STICKY
                }
                isForeground = true
                JarvisRuntime.engine.requestListening(VoiceEngine.OWNER_SERVICE)
                observeState()
                notifyUpdate()
            }
            ACTION_PAUSE -> {
                JarvisRuntime.engine.pause()
                notifyUpdate()
            }
            ACTION_RESUME -> {
                JarvisRuntime.engine.resume()
                notifyUpdate()
            }
            ACTION_STOP -> {
                JarvisRuntime.engine.releaseListening(VoiceEngine.OWNER_SERVICE)
                ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
                isForeground = false
                stopSelf()
            }
        }
        return START_NOT_STICKY
    }

    private fun observeState() {
        if (collectJob?.isActive == true) return
        collectJob = serviceScope.launch {
            JarvisRuntime.engine.sessionState.collect { notifyUpdate() }
        }
    }

    private fun diagLog(tag: String, message: String) {
        runCatching { JarvisRuntime.diag.log(tag, message) }
    }

    private fun startForegroundSafely(): Boolean = runCatching {
        ensureChannel()
        ServiceCompat.startForeground(
            this,
            NOTIFICATION_ID,
            buildNotification(),
            ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE,
        )
    }.isSuccess

    private fun ensureChannel() {
        val manager = getSystemService(NotificationManager::class.java) ?: return
        if (manager.getNotificationChannel(CHANNEL_ID) == null) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.voice_service_channel),
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = "호출어 상시 대기 상태를 알려줍니다."
                setShowBadge(false)
                setSound(null, null)
                enableVibration(false)
            }
            manager.createNotificationChannel(channel)
        }
    }

    private fun notifyUpdate() {
        if (!isForeground) return
        val granted = ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        if (!granted) return
        runCatching { NotificationManagerCompat.from(this).notify(NOTIFICATION_ID, buildNotification()) }
    }

    private fun buildNotification(): Notification {
        val state = JarvisRuntime.engine.sessionState.value
        val pausedNow = state is SessionState.Paused
        val toggle = if (pausedNow) {
            NotificationCompat.Action.Builder(0, "계속 듣기", servicePendingIntent(ACTION_RESUME, 2)).build()
        } else {
            NotificationCompat.Action.Builder(0, "일시정지", servicePendingIntent(ACTION_PAUSE, 1)).build()
        }
        val openApp = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification_mic)
            .setContentTitle(getString(if (pausedNow) R.string.voice_service_paused else R.string.voice_service_title))
            .setContentText(
                if (pausedNow) getString(R.string.voice_service_text)
                else "${getString(R.string.voice_service_text)} · ${state.label}",
            )
            .setContentIntent(openApp)
            .setOngoing(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .addAction(toggle)
            .addAction(NotificationCompat.Action.Builder(0, "종료", servicePendingIntent(ACTION_STOP, 3)).build())
            .build()
    }

    private fun servicePendingIntent(action: String, requestCode: Int): PendingIntent {
        val intent = Intent(this, JarvisVoiceService::class.java).setAction(action)
        return PendingIntent.getService(
            this,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    override fun onDestroy() {
        collectJob?.cancel()
        serviceScope.cancel()
        JarvisRuntime.engine.releaseListening(VoiceEngine.OWNER_SERVICE)
        isForeground = false
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val ACTION_START = "com.jinwoo.jarvispro.action.VOICE_START"
        const val ACTION_PAUSE = "com.jinwoo.jarvispro.action.VOICE_PAUSE"
        const val ACTION_RESUME = "com.jinwoo.jarvispro.action.VOICE_RESUME"
        const val ACTION_STOP = "com.jinwoo.jarvispro.action.VOICE_STOP"
        const val CHANNEL_ID = "jarvis_voice_standby"
        const val NOTIFICATION_ID = 7001

        fun start(context: Context): Boolean {
            return runCatching {
                ContextCompat.startForegroundService(
                    context,
                    Intent(context, JarvisVoiceService::class.java).setAction(ACTION_START),
                )
            }.isSuccess
        }

        fun stop(context: Context) {
            runCatching {
                context.startService(Intent(context, JarvisVoiceService::class.java).setAction(ACTION_STOP))
            }
        }
    }
}
