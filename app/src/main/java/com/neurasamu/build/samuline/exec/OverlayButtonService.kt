package com.neurasamu.build.samuline.exec

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.IBinder
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.TextView
import androidx.core.app.NotificationCompat
import com.neurasamu.build.samuline.data.OverlayButtonState
import com.neurasamu.build.samuline.data.SaMulinePrefs
import com.neurasamu.build.samuline.ui.SingleAction
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

class OverlayButtonService : Service() {

    private var windowManager: WindowManager? = null
    private var overlayView: TextView? = null
    private var params: WindowManager.LayoutParams? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private lateinit var prefs: SaMulinePrefs

    companion object {
        private const val CHANNEL_ID = "samuline_overlay"
        private const val NOTIFICATION_ID = 1004

        fun start(context: Context) {
            try {
                val intent = Intent(context, OverlayButtonService::class.java)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.startForegroundService(intent)
                } else {
                    context.startService(intent)
                }
            } catch (_: Exception) {}
        }

        fun stop(context: Context) {
            try {
                context.stopService(Intent(context, OverlayButtonService::class.java))
            } catch (_: Exception) {}
        }
    }

    override fun onCreate() {
        super.onCreate()
        prefs = SaMulinePrefs(this)
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        startAsForeground()
        createOverlay()
        OverlayButtonState.overlayRunning.value = true
        scope.launch {
            combine(
                OverlayButtonState.currentAction,
                OverlayButtonState.singleModeActive
            ) { action, active -> action to active }
                .collect { (action, active) ->
                    overlayView?.visibility = if (active) View.VISIBLE else View.GONE
                    if (active) updateAppearance(action)
                }
        }
    }

    private fun startAsForeground() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
            if (nm.getNotificationChannel(CHANNEL_ID) == null) {
                nm.createNotificationChannel(
                    NotificationChannel(
                        CHANNEL_ID,
                        "Floating button",
                        NotificationManager.IMPORTANCE_LOW
                    )
                )
            }
        }
        val notification: Notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("SaMuline floating button")
            .setContentText("Tap to control paste / run / stop / copy / clear")
            .setSmallIcon(android.R.drawable.ic_menu_manage)
            .setOngoing(true)
            .build()
        startForeground(NOTIFICATION_ID, notification)
    }

    private fun createOverlay() {
        val view = TextView(this).apply {
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            setPadding(dp(18), dp(12), dp(18), dp(12))
            isClickable = true
            isFocusable = false
        }
        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            else
                WindowManager.LayoutParams.TYPE_PHONE,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            val savedX = prefs.overlayX
            val savedY = prefs.overlayY
            x = if (savedX >= 0f) savedX.toInt() else 100
            y = if (savedY >= 0f) savedY.toInt() else 500
        }
        attachTouch(view, lp)
        updateAppearance(OverlayButtonState.currentAction.value)
        view.visibility = if (OverlayButtonState.singleModeActive.value) View.VISIBLE else View.GONE
        try {
            windowManager?.addView(view, lp)
        } catch (_: Exception) {}
        overlayView = view
        params = lp
    }

    private fun attachTouch(view: View, lp: WindowManager.LayoutParams) {
        val touchSlop = dp(8).toFloat()
        var initialX = 0
        var initialY = 0
        var startTouchX = 0f
        var startTouchY = 0f
        var dragging = false
        view.setOnTouchListener { _, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    initialX = lp.x
                    initialY = lp.y
                    startTouchX = event.rawX
                    startTouchY = event.rawY
                    dragging = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = event.rawX - startTouchX
                    val dy = event.rawY - startTouchY
                    if (!dragging && (dx * dx + dy * dy) > touchSlop * touchSlop) {
                        dragging = true
                    }
                    if (dragging) {
                        lp.x = initialX + dx.toInt()
                        lp.y = initialY + dy.toInt()
                        try {
                            windowManager?.updateViewLayout(view, lp)
                        } catch (_: Exception) {}
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!dragging) {
                        try {
                            OverlayButtonState.onActionClick?.invoke()
                        } catch (_: Exception) {}
                    } else {
                        prefs.overlayX = lp.x.toFloat()
                        prefs.overlayY = lp.y.toFloat()
                    }
                    dragging = false
                    true
                }
                else -> false
            }
        }
    }

    private fun updateAppearance(action: SingleAction) {
        val view = overlayView ?: return
        val (label, color) = when (action) {
            SingleAction.PASTE -> "PASTE" to 0xFF1E88E5.toInt()
            SingleAction.RUN -> "RUN" to 0xFF2E7D32.toInt()
            SingleAction.STOP -> "STOP" to 0xFFC62828.toInt()
            SingleAction.COPY -> "COPY" to 0xFF00838F.toInt()
            SingleAction.CLEAR_ALL -> "CLEAR" to 0xFFEF6C00.toInt()
        }
        view.text = label
        val bg = GradientDrawable().apply {
            cornerRadius = dp(24).toFloat()
            setColor(color)
        }
        view.background = bg
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    override fun onDestroy() {
        try {
            overlayView?.let { windowManager?.removeView(it) }
        } catch (_: Exception) {}
        OverlayButtonState.overlayRunning.value = false
        scope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
