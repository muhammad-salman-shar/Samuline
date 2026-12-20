package com.neurasamu.build.samuline.exec

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import com.neurasamu.build.samuline.MainActivity

object NotificationHelper {
    const val RUNNING_CHANNEL_ID = "samuline_running"
    const val DONE_CHANNEL_ID = "samuline_done"
    const val RUNNING_NOTIFICATION_ID = 1001
    const val DONE_NOTIFICATION_ID = 1002

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            if (nm.getNotificationChannel(RUNNING_CHANNEL_ID) == null) {
                nm.createNotificationChannel(
                    NotificationChannel(
                        RUNNING_CHANNEL_ID,
                        "Running commands",
                        NotificationManager.IMPORTANCE_LOW
                    )
                )
            }
            if (nm.getNotificationChannel(DONE_CHANNEL_ID) == null) {
                nm.createNotificationChannel(
                    NotificationChannel(
                        DONE_CHANNEL_ID,
                        "Command results",
                        NotificationManager.IMPORTANCE_DEFAULT
                    )
                )
            }
        }
    }

    fun buildRunning(context: Context, command: String, status: String): Notification {
        ensureChannels(context)
        val preview = command.replace("\n", " ").take(80)
        return NotificationCompat.Builder(context, RUNNING_CHANNEL_ID)
            .setContentTitle("SaMuline: " + status)
            .setContentText(preview)
            .setSmallIcon(android.R.drawable.ic_menu_manage)
            .setContentIntent(openAppPendingIntent(context))
            .setOngoing(true)
            .build()
    }

    fun notifyFinished(context: Context, command: String, status: String, exitCode: Int?) {
        ensureChannels(context)
        val preview = command.replace("\n", " ").take(80)
        val text = status + (if (exitCode != null) " (exit " + exitCode + ")" else "")
        val notification = NotificationCompat.Builder(context, DONE_CHANNEL_ID)
            .setContentTitle("SaMuline: " + text)
            .setContentText(preview)
            .setSmallIcon(android.R.drawable.ic_menu_manage)
            .setContentIntent(openAppPendingIntent(context))
            .setAutoCancel(true)
            .build()
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.notify(DONE_NOTIFICATION_ID, notification)
    }

    private fun openAppPendingIntent(context: Context): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        } else {
            PendingIntent.FLAG_UPDATE_CURRENT
        }
        return PendingIntent.getActivity(context, 0, intent, flags)
    }
}
