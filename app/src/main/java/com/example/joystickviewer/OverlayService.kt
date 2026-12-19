package com.example.joystickviewer

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.PixelFormat
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.view.Gravity
import android.view.WindowManager
import android.widget.Button
import rikka.shizuku.Shizuku

/**
 * Foreground service that:
 *  1. Binds a Shizuku UserService (runs the getevent capture at shell privilege).
 *  2. Draws a non-touchable full-screen overlay with the ring+dot view.
 *  3. Scales raw device touch coordinates into screen pixels and feeds them
 *     to the overlay view. Never injects anything — read-only, visual-only.
 */
class OverlayService : Service() {

    companion object {
        const val CHANNEL_ID = "joystick_viewer_overlay"
        const val NOTIF_ID = 1
        const val ACTION_STOP = "com.example.joystickviewer.STOP"
        // Extra on the start intent: true = start in draggable calibration
        // mode (ring is touchable, taps don't reach the game underneath);
        // false/absent = normal pass-through mode for actual play.
        const val EXTRA_CALIBRATE = "calibrate"
    }

    private lateinit var windowManager: WindowManager
    private lateinit var overlayView: JoystickOverlayView
    private var layoutParams: WindowManager.LayoutParams? = null
    private var overlayAdded = false
    private var calibrating = false
    private var doneButtonView: Button? = null

    private var userService: IUserService? = null
    private val mainHandler = Handler(Looper.getMainLooper())

    private var deviceMaxX = 0
    private var deviceMaxY = 0
    private var screenW = 0
    private var screenH = 0

    private val touchListener = object : ITouchListener.Stub() {
        override fun onTouch(x: Int, y: Int, down: Boolean) {
            mainHandler.post { applyTouch(x, y, down) }
        }

        override fun onDeviceInfo(devicePath: String, maxX: Int, maxY: Int) {
            deviceMaxX = maxX
            deviceMaxY = maxY
            Prefs.setDeviceInfo(this@OverlayService, devicePath, maxX, maxY)
        }

        override fun onError(message: String) {
            mainHandler.post {
                android.widget.Toast.makeText(this@OverlayService, "Joystick Viewer: $message", android.widget.Toast.LENGTH_LONG).show()
            }
        }
    }

    private val userServiceArgs = Shizuku.UserServiceArgs(
        ComponentName(BuildConfigShim.APPLICATION_ID, UserService::class.java.name)
    ).daemon(false)
        .processNameSuffix("touchreader")
        .debuggable(false)
        .version(1)

    private val userServiceConnection = object : android.content.ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
            if (service != null && service.pingBinder()) {
                userService = IUserService.Stub.asInterface(service)
                try {
                    userService?.startCapture(touchListener)
                } catch (e: Exception) {
                    android.widget.Toast.makeText(
                        this@OverlayService,
                        "Couldn't start capture: ${e.message}",
                        android.widget.Toast.LENGTH_LONG
                    ).show()
                }
            }
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            userService = null
        }
    }

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        val metrics = resources.displayMetrics
        screenW = metrics.widthPixels
        screenH = metrics.heightPixels

        createNotificationChannel()
        startForeground(NOTIF_ID, buildNotification())
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }
        val wantCalibrate = intent?.getBooleanExtra(EXTRA_CALIBRATE, false) ?: false
        if (!overlayAdded) {
            addOverlay()
            bindShizukuService()
            overlayAdded = true
        }
        setCalibrateMode(wantCalibrate)
        return START_STICKY
    }

    override fun onDestroy() {
        try { userService?.stopCapture() } catch (_: Exception) {}
        try { Shizuku.unbindUserService(userServiceArgs, userServiceConnection, true) } catch (_: Exception) {}
        hideDoneButton()
        try { if (overlayAdded) windowManager.removeView(overlayView) } catch (_: Exception) {}
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun bindShizukuService() {
        try {
            Shizuku.bindUserService(userServiceArgs, userServiceConnection)
        } catch (e: Exception) {
            android.widget.Toast.makeText(
                this,
                "Shizuku bind failed: ${e.message}. Is Shizuku running and permission granted?",
                android.widget.Toast.LENGTH_LONG
            ).show()
        }
    }

    private fun addOverlay() {
        overlayView = JoystickOverlayView(this).apply {
            centerX = if (Prefs.getCenterX(this@OverlayService) >= 0) Prefs.getCenterX(this@OverlayService).toFloat() else screenW * 0.15f
            centerY = if (Prefs.getCenterY(this@OverlayService) >= 0) Prefs.getCenterY(this@OverlayService).toFloat() else screenH * 0.75f
            radius = Prefs.getRadius(this@OverlayService).toFloat()
            highlightPct = Prefs.getHighlightPct(this@OverlayService)
        }

        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        else
            @Suppress("DEPRECATION") WindowManager.LayoutParams.TYPE_PHONE

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            type,
            // NOT_TOUCHABLE + NOT_FOCUSABLE: the overlay is strictly visual,
            // it never intercepts taps/swipes meant for the game underneath.
            WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = 0
            y = 0
        }
        layoutParams = params
        windowManager.addView(overlayView, params)
    }

    /**
     * Switches the live overlay between:
     *  - calibrating=true: the ring is touchable and draggable anywhere on
     *    screen (so you can position it directly over eFootball's stick
     *    while looking at the game), and a small "Done" button appears.
     *  - calibrating=false: pass-through mode — the overlay draws but never
     *    intercepts touches, so eFootball plays normally underneath.
     */
    private fun setCalibrateMode(enabled: Boolean) {
        calibrating = enabled
        overlayView.calibrating = enabled
        overlayView.onDragged = if (enabled) {
            { x, y -> Prefs.setCenter(this, x.toInt(), y.toInt()) }
        } else null

        val params = layoutParams ?: return
        params.flags = if (enabled) {
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
        } else {
            WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
        }
        try { windowManager.updateViewLayout(overlayView, params) } catch (_: Exception) {}

        if (enabled) showDoneButton() else hideDoneButton()
    }

    private fun showDoneButton() {
        if (doneButtonView != null) return
        val button = Button(this).apply {
            text = "Done positioning"
            setOnClickListener { setCalibrateMode(false) }
        }
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        else
            @Suppress("DEPRECATION") WindowManager.LayoutParams.TYPE_PHONE

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            type,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.END
            x = 24
            y = 80
        }
        try {
            windowManager.addView(button, params)
            doneButtonView = button
        } catch (_: Exception) {}
    }

    private fun hideDoneButton() {
        val button = doneButtonView ?: return
        try { windowManager.removeView(button) } catch (_: Exception) {}
        doneButtonView = null
    }

    private fun applyTouch(rawX: Int, rawY: Int, down: Boolean) {
        if (deviceMaxX <= 0 || deviceMaxY <= 0) {
            // Device info not yet known; fall back to stored prefs from a
            // previous run if available.
            deviceMaxX = Prefs.getDeviceMaxX(this)
            deviceMaxY = Prefs.getDeviceMaxY(this)
            if (deviceMaxX <= 0 || deviceMaxY <= 0) return
        }

        var nx = rawX.toFloat() / deviceMaxX
        var ny = rawY.toFloat() / deviceMaxY

        if (Prefs.getSwapAxes(this)) {
            val t = nx; nx = ny; ny = t
        }
        if (Prefs.getInvertX(this)) nx = 1f - nx
        if (Prefs.getInvertY(this)) ny = 1f - ny

        val screenX = nx * screenW
        val screenY = ny * screenH

        overlayView.update(screenX, screenY, down)
    }

    private fun buildNotification(): Notification {
        val stopIntent = Intent(this, OverlayService::class.java).setAction(ACTION_STOP)
        val stopPending = android.app.PendingIntent.getService(
            this, 0, stopIntent,
            android.app.PendingIntent.FLAG_IMMUTABLE
        )
        return Notification.Builder(this, CHANNEL_ID)
            .setContentTitle("Joystick Viewer running")
            .setContentText("Shows live touch position — visual only, no input is ever sent to the game.")
            .setSmallIcon(android.R.drawable.ic_menu_compass)
            .addAction(0, "Stop", stopPending)
            .setOngoing(true)
            .build()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val mgr = getSystemService(NotificationManager::class.java)
            val channel = NotificationChannel(
                CHANNEL_ID, "Joystick Viewer", NotificationManager.IMPORTANCE_LOW
            )
            mgr.createNotificationChannel(channel)
        }
    }
}

/** Avoids pulling in the generated BuildConfig class for one constant. */
object BuildConfigShim {
    const val APPLICATION_ID = "com.example.joystickviewer"
}
