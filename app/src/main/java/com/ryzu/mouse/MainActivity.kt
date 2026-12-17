package com.ryzu.mouse

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.View
import android.view.ViewGroup
import android.widget.*

class MainActivity : Activity() {

    private val accent = 0xFFFF3B30.toInt()
    private lateinit var statusOverlay: TextView
    private lateinit var statusAcc: TextView
    private lateinit var btnToggle: Button

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(buildUi())
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
    }

    override fun onResume() {
        super.onResume()
        refresh()
    }

    private fun lp() = LinearLayout.LayoutParams(
        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
    ).apply { topMargin = dp(10) }

    private fun label(t: String, sp: Float, color: Int, bold: Boolean) = TextView(this).apply {
        text = t; textSize = sp; setTextColor(color)
        if (bold) typeface = android.graphics.Typeface.DEFAULT_BOLD
    }

    private fun btn(t: String, bg: Int = 0xFF1E1E2E.toInt(), onClick: () -> Unit) = Button(this).apply {
        text = t; isAllCaps = false; setTextColor(Color.WHITE)
        background = GradientDrawable().apply { setColor(bg); cornerRadius = dp(12).toFloat() }
        setOnClickListener { onClick() }
    }

    private fun buildUi(): View {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(36), dp(20), dp(32))
        }
        root.addView(label("RYZU", 34f, accent, true))
        root.addView(label("Mouse overlay", 14f, 0xFF9A9AB0.toInt(), false))

        statusOverlay = label("", 14f, Color.WHITE, false)
        root.addView(statusOverlay, lp().apply { topMargin = dp(24) })
        root.addView(btn("Izinkan tampil di atas aplikasi lain") {
            startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
        }, lp())

        statusAcc = label("", 14f, Color.WHITE, false)
        root.addView(statusAcc, lp().apply { topMargin = dp(18) })
        root.addView(btn("Aktifkan layanan aksesibilitas Ryzu") {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }, lp())

        btnToggle = btn("Nyalakan Ryzu", accent) { toggle() }
        root.addView(btnToggle, lp().apply { topMargin = dp(24) })

        root.addView(label("PENGATURAN", 12f, 0xFF9A9AB0.toInt(), true), lp().apply { topMargin = dp(28) })
        slider(root, "Ukuran kursor", Prefs.SIZE, 20, 96, 40, " dp")
        slider(root, "Sensitivitas", Prefs.SENS, 2, 30, 10, "")
        slider(root, "Transparansi", Prefs.ALPHA, 30, 100, 100, "%")
        slider(root, "Ukuran touchpad", Prefs.PAD, 120, 300, 180, " dp")

        root.addView(label("Warna kursor", 14f, Color.WHITE, false), lp().apply { topMargin = dp(16) })
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        for (c in Prefs.COLORS) {
            val dot = View(this).apply {
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL; setColor(c); setStroke(dp(2), Color.WHITE)
                }
                setOnClickListener { Prefs.set(this@MainActivity, Prefs.COLOR, c); pushRefresh() }
            }
            row.addView(dot, LinearLayout.LayoutParams(dp(38), dp(38)).apply { rightMargin = dp(12) })
        }
        root.addView(row, lp())

        root.addView(
            label(
                "Cara pakai: geser di touchpad untuk menggerakkan kursor, ketuk untuk tap, " +
                    "tahan untuk tekan lama. Tombol TAP juga melakukan tap. " +
                    "Seret ikon ≡ untuk memindah touchpad.",
                12f, 0xFF9A9AB0.toInt(), false
            ), lp().apply { topMargin = dp(28) }
        )

        return ScrollView(this).apply {
            setBackgroundColor(0xFF0D0D14.toInt())
            addView(root)
        }
    }

    private fun slider(root: LinearLayout, title: String, key: String, min: Int, max: Int, def: Int, suffix: String) {
        val cur = Prefs.get(this, key, def)
        val tv = label("$title: $cur$suffix", 14f, Color.WHITE, false)
        val sb = SeekBar(this).apply {
            this.max = max - min
            progress = cur - min
            progressTintList = ColorStateList.valueOf(accent)
            thumbTintList = ColorStateList.valueOf(accent)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(s: SeekBar?, p: Int, fromUser: Boolean) {
                    val v = p + min
                    tv.text = "$title: $v$suffix"
                    if (fromUser) Prefs.set(this@MainActivity, key, v)
                }
                override fun onStartTrackingTouch(s: SeekBar?) {}
                override fun onStopTrackingTouch(s: SeekBar?) { pushRefresh() }
            })
        }
        root.addView(tv, lp())
        root.addView(sb, lp().apply { topMargin = 0 })
    }

    private fun pushRefresh() {
        if (OverlayService.running) {
            startService(Intent(this, OverlayService::class.java).setAction(OverlayService.ACTION_REFRESH))
        }
    }

    private fun toggle() {
        if (OverlayService.running) {
            startService(Intent(this, OverlayService::class.java).setAction(OverlayService.ACTION_STOP))
        } else {
            if (!Settings.canDrawOverlays(this)) {
                Toast.makeText(this, "Izinkan overlay dulu", Toast.LENGTH_SHORT).show()
                return
            }
            startForegroundService(Intent(this, OverlayService::class.java))
        }
        Handler(Looper.getMainLooper()).postDelayed({ refresh() }, 400)
    }

    private fun accOn(): Boolean {
        val s = Settings.Secure.getString(contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: ""
        return s.contains("$packageName/")
    }

    private fun refresh() {
        val ov = Settings.canDrawOverlays(this)
        statusOverlay.text = if (ov) "✔ Izin overlay aktif" else "✘ Izin overlay belum aktif"
        statusOverlay.setTextColor(if (ov) 0xFF34C759.toInt() else accent)
        val ac = accOn()
        statusAcc.text = if (ac) "✔ Aksesibilitas aktif (tap siap)" else "✘ Aksesibilitas belum aktif (tap belum jalan)"
        statusAcc.setTextColor(if (ac) 0xFF34C759.toInt() else accent)
        btnToggle.text = if (OverlayService.running) "Matikan Ryzu" else "Nyalakan Ryzu"
    }
}
