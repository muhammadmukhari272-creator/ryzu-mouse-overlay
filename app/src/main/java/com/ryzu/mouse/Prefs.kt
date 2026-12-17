package com.ryzu.mouse

import android.content.Context

object Prefs {
    const val SIZE = "size"        // ukuran kursor (dp)
    const val SENS = "sens"        // sensitivitas (x5 -> 10 = 2x)
    const val ALPHA = "alpha"      // transparansi kursor (%)
    const val PAD = "pad"          // ukuran touchpad (dp)
    const val COLOR = "color"

    val COLORS = intArrayOf(
        0xFFFF3B30.toInt(), 0xFF34C759.toInt(), 0xFF0A84FF.toInt(),
        0xFFFFD60A.toInt(), 0xFFBF5AF2.toInt(), 0xFFFFFFFF.toInt()
    )

    private fun sp(c: Context) = c.getSharedPreferences("ryzu", Context.MODE_PRIVATE)
    fun get(c: Context, key: String, def: Int): Int = sp(c).getInt(key, def)
    fun set(c: Context, key: String, v: Int) = sp(c).edit().putInt(key, v).apply()
}
