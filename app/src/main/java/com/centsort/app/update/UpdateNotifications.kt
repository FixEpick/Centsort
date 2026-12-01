package com.centsort.app.update

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.centsort.app.MainActivity
import com.centsort.app.R
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/** Уведомления об обновлениях (канал + «доступно обновление» после фоновой загрузки). */
@Singleton
class UpdateNotifications @Inject constructor(
    @ApplicationContext private val context: Context
) {
    fun ensureChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                context.getString(R.string.notification_channel_updates_name),
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = context.getString(R.string.notification_channel_updates_desc)
            }
            context.getSystemService(NotificationManager::class.java)
                ?.createNotificationChannel(channel)
        }
    }

    /** «Доступно обновление Centsort vX.Y.Z — нажмите для установки». */
    fun showUpdateReady(version: String) {
        if (!canNotify()) return

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(context.getString(R.string.notification_update_ready_title))
            .setContentText(
                context.getString(R.string.notification_update_ready_text, version)
            )
            .setContentIntent(updatePendingIntent())
            .setAutoCancel(true)
            .build()

        NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)
    }

    /** Прогресс фоновой загрузки; обновления троттлятся раз в ~600 мс. */
    fun showUpdateProgress(version: String, percent: Int) {
        if (!canNotify()) return
        val now = System.currentTimeMillis()
        if (now - lastProgressNotifyAt < PROGRESS_THROTTLE_MS) return
        lastProgressNotifyAt = now

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(context.getString(R.string.notification_update_ready_title))
            .setContentText(
                context.getString(R.string.notification_update_downloading_text, version, percent)
            )
            .setProgress(100, percent, false)
            .setOngoing(true)
            .setContentIntent(updatePendingIntent())
            .build()

        NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)
    }

    private fun canNotify(): Boolean {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            return false
        }
        return NotificationManagerCompat.from(context).areNotificationsEnabled()
    }

    private fun updatePendingIntent(): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
            putExtra(MainActivity.EXTRA_OPEN_UPDATE_DIALOG, true)
        }
        return PendingIntent.getActivity(
            context,
            4,
            intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
    }

    companion object {
        const val CHANNEL_ID = "app_updates"
        private const val NOTIFICATION_ID = 1005
        private const val PROGRESS_THROTTLE_MS = 600L
        @Volatile private var lastProgressNotifyAt = 0L
    }
}
