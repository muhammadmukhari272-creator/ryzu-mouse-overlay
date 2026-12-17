package com.ryzu.mouse

import android.app.*
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.Icon
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.util.DisplayMetrics
import android.view.*
import android.widget.FrameLayout
import android.widget.TextView
import android.widget.Toast
import androidx.core.app.ServiceCompat

class OverlayService : Service() {

    companion object {
        const val ACTION_STOP = "com.ryzu.mouse.STOP"
        const val ACTION_REFRESH = "com.ryzu.mouse.REFRESH"
        private const val CHANNEL = "ryzu"
        @Volatile var running = false
    }

    private lateinit var wm: WindowManager
    private var cursor: CursorView? = null
    private var cursorLp: WindowManager.LayoutParams? = null
    private var pad: FrameLayout? = null
    private var padLp: WindowManager.LayoutParams? = null
    private var cx = -1f
    private var cy = -1f
    private var padX = -1
    private var padY = -1

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP || !Settings.canDrawOverlays(this)) {
            stopSelf()
            return START_NOT_STICKY
        }
        startAsForeground()
        removeViews()
        addViews()
        running = true
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        removeViews()
        running = false
        super.onDestroy()
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun screen(): Pair<Int, Int> {
        return if (Build.VERSION.SDK_INT >= 30) {
            val b = wm.currentWindowMetrics.bounds
            b.width() to b.height()
        } else {
            val dm = DisplayMetrics()
            @Suppress("DEPRECATION") wm.defaultDisplay.getRealMetrics(dm)
            dm.widthPixels to dm.heightPixels
        }
    }

    private fun startAsForeground() {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL, "Ryzu", NotificationManager.IMPORTANCE_LOW)
        )
        val stop = PendingIntent.getService(
            this, 0,
            Intent(this, OverlayService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE
        )
        val open = PendingIntent.getActivity(
            this, 1, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE
        )
        val n = Notification.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat)
            .setContentTitle("Ryzu aktif")
            .setContentText("Kursor mouse sedang tampil")
            .setContentIntent(open)
            .setOngoing(true)
            .addAction(
                Notification.Action.Builder(
                    Icon.createWithResource(this, R.drawable.ic_stat), "Matikan", stop
                ).build()
            )
            .build()
        ServiceCompat.startForeground(
            this, 1, n,
            if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0
        )
    }

    private fun addViews() {
        val svc = this
        val (sw, sh) = screen()
        if (cx < 0) { cx = sw / 2f; cy = sh / 2f }

        // ---- Kursor (tidak bisa disentuh, ketukan menembus) ----
        val cs = dp(Prefs.get(this, Prefs.SIZE, 40))
        cursor = CursorView(this).apply {
            setColor(Prefs.get(svc, Prefs.COLOR, Prefs.COLORS[0]))
            alpha = Prefs.get(svc, Prefs.ALPHA, 100) / 100f
        }
        cursorLp = WindowManager.LayoutParams(
            cs, cs,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = cx.toInt(); y = cy.toInt()
        }
        wm.addView(cursor, cursorLp)

        // ---- Touchpad melayang ----
        val ps = dp(Prefs.get(this, Prefs.PAD, 180))
        if (padX < 0) { padX = dp(24); padY = sh - ps - dp(64) }
        val accent = Prefs.get(this, Prefs.COLOR, Prefs.COLORS[0])

        val p = FrameLayout(this)
        p.background = GradientDrawable().apply {
            setColor(0x66000000)
            cornerRadius = dp(18).toFloat()
            setStroke(dp(2), 0x88FFFFFF.toInt())
        }
        val label = TextView(this).apply {
            text = "RYZU"
            setTextColor(0x55FFFFFF)
            textSize = 12f
            gravity = Gravity.CENTER
        }
        p.addView(label, FrameLayout.LayoutParams(-1, -1))

        padLp = WindowManager.LayoutParams(
            ps, ps,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = padX; y = padY
        }

        // Gagang untuk memindah touchpad
        val handle = TextView(this).apply {
            text = "≡"
            setTextColor(Color.WHITE)
            textSize = 20f
            gravity = Gravity.CENTER
            background = GradientDrawable().apply {
                setColor(0x99000000.toInt())
                cornerRadius = dp(10).toFloat()
            }
        }
        var offX = 0f; var offY = 0f
        handle.setOnTouchListener { _, e ->
            val lp = padLp ?: return@setOnTouchListener true
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> { offX = e.rawX - lp.x; offY = e.rawY - lp.y }
                MotionEvent.ACTION_MOVE -> {
                    val (w, h) = screen()
                    lp.x = (e.rawX - offX).toInt().coerceIn(0, w - lp.width)
                    lp.y = (e.rawY - offY).toInt().coerceIn(0, h - lp.height)
                    padX = lp.x; padY = lp.y
                    pad?.let { wm.updateViewLayout(it, lp) }
                }
            }
            true
        }
        p.addView(handle, FrameLayout.LayoutParams(dp(36), dp(36)).apply {
            gravity = Gravity.TOP or Gravity.START
            setMargins(dp(6), dp(6), 0, 0)
        })

        // Tombol TAP
        val tapBtn = TextView(this).apply {
            text = "TAP"
            setTextColor(Color.WHITE)
            textSize = 13f
            typeface = android.graphics.Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(accent)
                setStroke(dp(2), Color.WHITE)
            }
            setOnClickListener { click(60) }
        }
        p.addView(tapBtn, FrameLayout.LayoutParams(dp(56), dp(56)).apply {
            gravity = Gravity.BOTTOM or Gravity.END
            setMargins(0, 0, dp(8), dp(8))
        })

        // Geser = gerakkan kursor, ketuk = tap, tahan = tekan lama
        val slop = ViewConfiguration.get(this).scaledTouchSlop
        var lx = 0f; var ly = 0f; var sx = 0f; var sy = 0f
        var downT = 0L; var moved = false
        p.setOnTouchListener { _, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    lx = e.x; ly = e.y; sx = e.x; sy = e.y
                    downT = e.eventTime; moved = false
                }
                MotionEvent.ACTION_MOVE -> {
                    if (Math.abs(e.x - sx) > slop || Math.abs(e.y - sy) > slop) moved = true
                    val m = Prefs.get(svc, Prefs.SENS, 10) / 5f
                    val (w, h) = screen()
                    cx = (cx + (e.x - lx) * m).coerceIn(0f, w - 1f)
                    cy = (cy + (e.y - ly) * m).coerceIn(0f, h - 1f)
                    lx = e.x; ly = e.y
                    moveCursor()
                }
                MotionEvent.ACTION_UP -> {
                    if (!moved) {
                        val dur = e.eventTime - downT
                        if (dur < 300) click(60) else if (dur >= 450) click(700)
                    }
                }
            }
            true
        }
        pad = p
        wm.addView(p, padLp)
    }

    private fun moveCursor() {
        val c = cursor ?: return
        val lp = cursorLp ?: return
        lp.x = cx.toInt(); lp.y = cy.toInt()
        wm.updateViewLayout(c, lp)
    }

    private fun click(durationMs: Long) {
        val c = cursor ?: return
        val loc = IntArray(2)
        c.getLocationOnScreen(loc)
        val svc = TapService.instance
        if (svc == null) {
            Toast.makeText(this, "Aktifkan layanan aksesibilitas Ryzu dulu", Toast.LENGTH_SHORT).show()
        } else {
            svc.tap(loc[0] + 2f, loc[1] + 2f, durationMs)
        }
    }

    private fun removeViews() {
        cursor?.let { runCatching { wm.removeView(it) } }
        pad?.let { runCatching { wm.removeView(it) } }
        cursor = null; pad = null
    }
}
