package com.hyroos.launcher

import android.content.Context

fun Context.dp(v: Int) = (v * resources.displayMetrics.density).toInt()

object Prefs {
    fun sp(c: Context) = c.getSharedPreferences("hyroos", Context.MODE_PRIVATE)
    fun i(c: Context, k: String, d: Int) = sp(c).getInt(k, d)
    fun b(c: Context, k: String, d: Boolean) = sp(c).getBoolean(k, d)

    val keys = listOf("dur", "resp", "smooth", "c0", "c1", "c2", "cc")
    // duration, response, smoothness, corner start, corner mid, corner open, corner close
    val presets = linkedMapOf(
        "HyperOS" to intArrayOf(400, 60, 6, 15, 40, 280, 20),
        "iOS" to intArrayOf(480, 70, 8, 20, 50, 300, 24),
        "OneUI" to intArrayOf(330, 50, 5, 12, 30, 200, 16),
        "OriginOS" to intArrayOf(380, 65, 7, 18, 45, 260, 22),
        "ColorOS" to intArrayOf(350, 55, 6, 16, 38, 240, 18)
    )

    fun apply(c: Context, name: String) {
        val p = presets[name] ?: return
        val e = sp(c).edit()
        keys.forEachIndexed { i, k -> e.putInt(k, p[i]) }
        e.apply()
    }
}
