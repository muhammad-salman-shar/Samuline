package com.neurasamu.build.samuline.exec

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.ServiceCompat

class ExecutionService : Service() {
    companion object {
        const val ACTION_START = "com.neurasamu.build.samuline.action.EXEC_START"
        const val EXTRA_COMMAND = "extra_command"
        const val EXTRA_STATUS = "extra_status"

        fun start(context: Context, command: String) {
            try {
                val intent = Intent(context, ExecutionService::class.java).apply {
                    action = ACTION_START
                    putExtra(EXTRA_COMMAND, command)
                    putExtra(EXTRA_STATUS, "Running")
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.startForegroundService(intent)
                } else {
                    context.startService(intent)
                }
            } catch (_: Exception) {}
        }

        fun stop(context: Context) {
            try {
                context.stopService(Intent(context, ExecutionService::class.java))
            } catch (_: Exception) {}
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_START) {
            val command = intent.getStringExtra(EXTRA_COMMAND) ?: ""
            val status = intent.getStringExtra(EXTRA_STATUS) ?: "Running"
            val notification = NotificationHelper.buildRunning(this, command, status)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ServiceCompat.startForeground(
                    this,
                    NotificationHelper.RUNNING_NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
                )
            } else {
                startForeground(NotificationHelper.RUNNING_NOTIFICATION_ID, notification)
            }
        } else {
            stopSelf()
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        super.onDestroy()
    }
}
