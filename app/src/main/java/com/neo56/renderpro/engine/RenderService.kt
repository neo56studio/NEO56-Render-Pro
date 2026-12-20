package com.neo56.renderpro.engine

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.neo56.renderpro.MainActivity
import com.neo56.renderpro.R
import com.neo56.renderpro.core.Job
import com.neo56.renderpro.core.JobStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job as CoroutineJob
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class RenderService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var worker: CoroutineJob? = null
    private var notifier: CoroutineJob? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL, "Proses NEO56", NotificationManager.IMPORTANCE_LOW)
        )
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startForegroundCompat(buildNotification("Menyiapkan…", -1))
        if (worker?.isActive != true) {
            worker = scope.launch { processQueue() }
        }
        if (notifier?.isActive != true) {
            notifier = scope.launch {
                while (isActive) {
                    val running = JobQueue.jobs.value.firstOrNull { it.status == JobStatus.BERJALAN }
                    if (running != null) {
                        val pct = if (running.progress >= 0) (running.progress * 100).toInt() else -1
                        val nm = getSystemService(NotificationManager::class.java)
                        nm.notify(NOTIF_ID, buildNotification("${running.title} — ${running.detail}", pct))
                    }
                    delay(1000)
                }
            }
        }
        return START_STICKY
    }

    private suspend fun processQueue() {
        while (true) {
            val job = JobQueue.nextWaiting() ?: break
            job.status = JobStatus.BERJALAN
            job.detail = "Mulai…"
            JobQueue.refresh()
            try {
                val count = when (job) {
                    is Job.Render -> RenderEngine.renderBatch(applicationContext, job)
                    is Job.Youtube -> YoutubeEngine.run(applicationContext, job)
                }
                if (JobQueue.isCancelled(job)) {
                    job.status = JobStatus.DIBATALKAN; job.detail = "Dibatalkan"
                } else {
                    job.status = JobStatus.SELESAI; job.progress = 1f
                    job.detail = "Selesai · $count hasil"
                    notifyDone(job.title, job.detail)
                }
            } catch (e: RenderCancelled) {
                job.status = JobStatus.DIBATALKAN; job.detail = "Dibatalkan"
            } catch (e: Exception) {
                if (JobQueue.isCancelled(job)) {
                    job.status = JobStatus.DIBATALKAN; job.detail = "Dibatalkan"
                } else {
                    job.status = JobStatus.GAGAL
                    job.detail = e.message?.take(300) ?: "Gagal"
                    notifyDone(job.title, "Gagal: ${job.detail}")
                }
            }
            JobQueue.refresh()
        }
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun startForegroundCompat(notification: Notification) {
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(
                NOTIF_ID, notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            )
        } else {
            startForeground(NOTIF_ID, notification)
        }
    }

    private fun buildNotification(text: String, percent: Int): Notification {
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("NEO56 - Render Pro")
            .setContentText(text)
            .setContentIntent(open)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .apply {
                if (percent >= 0) setProgress(100, percent, false)
                else setProgress(0, 0, true)
            }
            .build()
    }

    private fun notifyDone(title: String, text: String) {
        val open = PendingIntent.getActivity(
            this, 1, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val n = NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(text)
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        getSystemService(NotificationManager::class.java)
            .notify((System.currentTimeMillis() % 100000).toInt() + 100, n)
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val CHANNEL = "neo56_proses"
        private const val NOTIF_ID = 56
    }
}
