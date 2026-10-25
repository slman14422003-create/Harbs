package com.salman.herbalencyclopedia.data.ai.local

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import com.salman.herbalencyclopedia.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

class LocalLlmDownloadService : Service() {

    companion object {
        private const val CHANNEL_ID = "local_ai_download"
        private const val PROGRESS_ID = 4210
        private const val RESULT_ID = 4211
        private const val ACTION_PAUSE = "com.salman.herbalencyclopedia.action.LOCAL_AI_PAUSE"

        fun start(context: Context) {
            val intent = Intent(context, LocalLlmDownloadService::class.java)
            runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.startForegroundService(intent)
                } else {
                    context.startService(intent)
                }
            }
        }
    }

    private val serviceJob = SupervisorJob()
    private val serviceScope = CoroutineScope(serviceJob + Dispatchers.Default)
    private var watchJob: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        ensureChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_PAUSE) {
            LocalLlmManager.cancelDownload()
            return START_NOT_STICKY
        }
        startForegroundCompat(progressNotification(LocalLlmManager.status.value))
        if (watchJob?.isActive != true) {
            watchJob = serviceScope.launch { watch() }
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        serviceScope.cancel()
        super.onDestroy()
    }

    private suspend fun watch() {
        var lastKey = ""
        LocalLlmManager.status.collect { st ->
            if (st.phase == LocalLlmManager.Phase.DOWNLOADING) {
                val percent = percentOf(st)
                val key = percent.toString() + ":" + (st.speedBytesPerSec / 262144L)
                if (key != lastKey) {
                    lastKey = key
                    if (hasNotificationPermission()) {
                        NotificationManagerCompat.from(this).notify(PROGRESS_ID, progressNotification(st))
                    }
                }
            } else {
                finish(st)
            }
        }
    }

    private fun finish(st: LocalLlmManager.Status) {
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        val spec = LocalLlmManager.selectedSpec()
        when {
            LocalLlmManager.isInstalled(spec) -> resultNotification(
                "ذكاء سيمو جاهز",
                "اكتمل التنزيل، وسيعمل الذكاء بدون إنترنت تلقائياً"
            )
            st.errorCode != null -> resultNotification(
                "تعذّر إكمال التنزيل",
                "افتح الإعدادات واضغط متابعة، سيكمل من حيث توقف"
            )
            else -> NotificationManagerCompat.from(this).cancel(PROGRESS_ID)
        }
        stopSelf()
    }

    private fun percentOf(st: LocalLlmManager.Status): Int {
        if (st.totalBytes <= 0L) return 0
        return ((st.downloadedBytes * 100L) / st.totalBytes).toInt().coerceIn(0, 100)
    }

    private fun sizeText(bytes: Long): String {
        val mb = bytes / (1024.0 * 1024.0)
        return if (mb >= 1024.0) "%.1f GB".format(mb / 1024.0) else "%.0f MB".format(mb)
    }

    private fun openAppIntent(): PendingIntent {
        val launch = packageManager.getLaunchIntentForPackage(packageName) ?: Intent()
        launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        return PendingIntent.getActivity(
            this, 0, launch, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun progressNotification(st: LocalLlmManager.Status): Notification {
        val percent = percentOf(st)
        val pauseIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, LocalLlmDownloadService::class.java).setAction(ACTION_PAUSE),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val detail = if (st.totalBytes > 0L) {
            sizeText(st.downloadedBytes) + " / " + sizeText(st.totalBytes)
        } else ""
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_monochrome)
            .setContentTitle("جارٍ تنزيل ذكاء سيمو")
            .setContentText("$percent%  ·  $detail")
            .setProgress(100, percent, st.totalBytes <= 0L)
            .setContentIntent(openAppIntent())
            .addAction(R.drawable.ic_launcher_monochrome, "إيقاف مؤقت", pauseIntent)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }

    private fun resultNotification(title: String, text: String) {
        if (!hasNotificationPermission()) return
        val notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_monochrome)
            .setContentTitle(title)
            .setContentText(text)
            .setContentIntent(openAppIntent())
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .build()
        NotificationManagerCompat.from(this).notify(RESULT_ID, notification)
    }

    private fun startForegroundCompat(notification: Notification) {
        ServiceCompat.startForeground(
            this,
            PROGRESS_ID,
            notification,
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC else 0
        )
    }

    private fun hasNotificationPermission(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true
        return checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = getSystemService(NotificationManager::class.java) ?: return
        val channel = NotificationChannel(CHANNEL_ID, "تنزيل ذكاء سيمو", NotificationManager.IMPORTANCE_LOW)
        manager.createNotificationChannel(channel)
    }
}
