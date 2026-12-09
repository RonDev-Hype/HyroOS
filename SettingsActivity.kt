package com.hyroos.launcher

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.provider.Settings
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Switch
import android.widget.TextView

class SettingsActivity : Activity() {
    override fun onCreate(s: Bundle?) {
        super.onCreate(s)
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(20), dp(40), dp(20), dp(40)) }
        val sv = ScrollView(this).apply { setBackgroundColor(0xFF0A0A0A.toInt()); addView(box) }
        setContentView(sv)
        box.addView(label("Animation style", 20f))
        for (name in Prefs.presets.keys) box.addView(Button(this).apply {
            text = name; setOnClickListener { Prefs.apply(this@SettingsActivity, name); recreate() }
        })
        box.addView(label("Animation settings", 20f))
        slider(box, "Duration (ms)", "dur", 150, 1000, 400)
        slider(box, "Response", "resp", 0, 100, 60)
        slider(box, "Smoothness", "smooth", 0, 10, 6)
        slider(box, "Corner round start", "c0", 0, 300, 15)
        slider(box, "Corner round mid", "c1", 0, 300, 40)
        slider(box, "Corner almost opened", "c2", 0, 300, 280)
        slider(box, "Corner round close", "cc", 0, 300, 20)
        toggle(box, "Parallel animation", "par")
        toggle(box, "Liquid glass blur", "glass")
        box.addView(Button(this).apply {
            text = "Set as default launcher"
            setOnClickListener { startActivity(Intent(Settings.ACTION_HOME_SETTINGS)) }
        })
    }

    private fun label(t: String, size: Float) = TextView(this).apply {
        text = t; textSize = size; setTextColor(Color.WHITE); setPadding(0, dp(14), 0, dp(6))
    }

    private fun toggle(box: LinearLayout, name: String, key: String) {
        box.addView(Switch(this).apply {
            text = name; setTextColor(Color.WHITE); isChecked = Prefs.b(this@SettingsActivity, key, true)
            setOnCheckedChangeListener { _, on -> Prefs.sp(this@SettingsActivity).edit().putBoolean(key, on).apply() }
        })
    }

    private fun slider(box: LinearLayout, name: String, key: String, min: Int, max: Int, def: Int) {
        val v = Prefs.i(this, key, def)
        val t = TextView(this).apply { setTextColor(Color.WHITE); text = "$name: $v"; setPadding(0, dp(10), 0, 0) }
        val sb = SeekBar(this).apply {
            this.max = max - min; progress = v - min
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sb: SeekBar?, p: Int, u: Boolean) {
                    Prefs.sp(this@SettingsActivity).edit().putInt(key, p + min).apply()
                    t.text = "$name: ${p + min}"
                }
                override fun onStartTrackingTouch(sb: SeekBar?) {}
                override fun onStopTrackingTouch(sb: SeekBar?) {}
            })
        }
        box.addView(t); box.addView(sb)
    }
}
