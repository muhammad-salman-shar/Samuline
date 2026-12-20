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
import com.neurasamu.build.samuline.ci.GhaKind
import com.neurasamu.build.samuline.ci.GhaStatus
import com.neurasamu.build.samuline.data.SaMulinePrefs

object NotificationHelper {
    const val RUNNING_CHANNEL_ID = "samuline_running"
    const val DONE_CHANNEL_ID = "samuline_done"
    const val GHA_CHANNEL_ID = "github_actions_status"
    const val RUNNING_NOTIFICATION_ID = 1001
    const val DONE_NOTIFICATION_ID = 1002
    const val GHA_NOTIFICATION_ID = 1003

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
            if (nm.getNotificationChannel(GHA_CHANNEL_ID) == null) {
                nm.createNotificationChannel(
                    NotificationChannel(
                        GHA_CHANNEL_ID,
                        "GitHub Actions status",
                        NotificationManager.IMPORTANCE_HIGH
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

    fun notifyGhaProgress(context: Context, status: GhaStatus, executionId: String) {
        ensureChannels(context)
        val text = status.title + " | " + status.summary
        val n = NotificationCompat.Builder(context, GHA_CHANNEL_ID)
            .setContentTitle("GitHub Actions running")
            .setContentText(text)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentIntent(openAppPendingIntent(context, executionId))
            .setOnlyAlertOnce(true)
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.notify(GHA_NOTIFICATION_ID, n)
    }

    fun notifyGhaFinished(
        context: Context,
        status: GhaStatus,
        executionId: String,
        command: String
    ) {
        ensureChannels(context)
        val success = status.kind == GhaKind.SUCCESS
        val title = when (status.kind) {
            GhaKind.SUCCESS -> "GitHub Actions Passed"
            GhaKind.FAILURE -> "GitHub Actions Failed"
            GhaKind.CANCELLED -> "GitHub Actions Cancelled"
            GhaKind.RUNNING -> "GitHub Actions Running"
        }
        val text = status.title + " | " + status.summary
        val builder = NotificationCompat.Builder(context, GHA_CHANNEL_ID)
            .setContentTitle(title)
            .setContentText(text)
            .setSmallIcon(if (success) android.R.drawable.stat_sys_upload_done else android.R.drawable.stat_notify_error)
            .setContentIntent(openAppPendingIntent(context, executionId))
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)

        if (status.kind == GhaKind.FAILURE && status.runId != null) {
            val prefs = SaMulinePrefs(context)
            val repo = prefs.ghRepo.trim()
            val failCmd = buildString {
                append("gh run view ")
                append(status.runId)
                append(" --log-failed")
                if (repo.isNotEmpty()) {
                    append(" --repo ")
                    append(repo)
                }
            }
            builder.addAction(0, "View Failed Logs", openCommandPendingIntent(context, failCmd))
        }

        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.notify(GHA_NOTIFICATION_ID, builder.build())
    }

    private fun openAppPendingIntent(context: Context, executionId: String? = null): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            if (executionId != null) putExtra("execution_id", executionId)
        }
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        } else {
            PendingIntent.FLAG_UPDATE_CURRENT
        }
        return PendingIntent.getActivity(context, 0, intent, flags)
    }

    private fun openCommandPendingIntent(context: Context, command: String): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra("auto_command", command)
        }
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        } else {
            PendingIntent.FLAG_UPDATE_CURRENT
        }
        return PendingIntent.getActivity(context, 1, intent, flags)
    }
}
