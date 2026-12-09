package com.hyroos.launcher

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.inputmethod.InputMethodManager
import android.widget.*

class SettingsActivity : Activity() {
    private lateinit var box: LinearLayout

    override fun onCreate(s: Bundle?) {
        super.onCreate(s)
        box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(20), dp(40), dp(20), dp(40)) }
        setContentView(ScrollView(this).apply { setBackgroundColor(0xFF0A0A0A.toInt()); addView(box) })
        head("Home screen")
        slider("Columns", "cols", 3, 6, 4)
        slider("Icon size", "isz", 40, 72, 56)
        choice("Icon shape", "ishape", listOf("Circle", "Squircle", "Square", "Original"), 3)
        toggle("Show app names", "labels", true)
        toggle("Auto folders", "folders", true)
        toggle("Widgets (clock, battery)", "widgets", true)
        head("Wallpaper")
        slider("Dim", "dim", 0, 80, 0)
        slider("Blur", "blur", 0, 100, 30)
        toggle("Liquid glass blur", "glass", true)
        btn("Change wallpaper") { startActivity(Intent.createChooser(Intent(Intent.ACTION_SET_WALLPAPER), "Wallpaper")) }
        head("App open / close animation")
        for (name in Prefs.presets.keys) btn(name) { Prefs.apply(this, name); recreate() }
        slider("Duration (ms)", "dur", 150, 1000, 400)
        slider("Response", "resp", 0, 100, 60)
        slider("Smoothness", "smooth", 0, 10, 6)
        slider("Corner round start", "c0", 0, 300, 15)
        slider("Corner round mid", "c1", 0, 300, 40)
        slider("Corner almost opened", "c2", 0, 300, 280)
        slider("Corner round close", "cc", 0, 300, 20)
        toggle("Parallel animation", "par", true)
        head("Lock screen")
        choice("Style", "lstyle", listOf("Center", "Left"), 0)
        slider("Fingerprint button size", "fpsize", 48, 120, 76)
        toggle("Lock on screen off", "autolock", false)
        toggle("Unlock animation", "unlockanim", true)
        head("Dynamic Island")
        toggle("Dynamic Island", "island", true)
        slider("Width", "iw", 80, 200, 110)
        choice("Color", "icol", listOf("Black", "Green", "Glass"), 0)
        head("Volume bar")
        toggle("Custom volume bar", "volbar", true)
        choice("Style", "volstyle", listOf("iOS", "HyroOS"), 0)
        head("Recents")
        choice("Style", "rstyle", listOf("Stack", "Carousel"), 0)
        head("Turn on system features")
        btn("Volume bar: enable HyroOS in Accessibility") { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
        btn("Notification center: allow notification access") { startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }
        btn("Keyboard: enable HyroOS Keyboard") { startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS)) }
        btn("Keyboard: choose HyroOS Keyboard") {
            (getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager).showInputMethodPicker()
        }
        btn("Control center: allow brightness control") {
            startActivity(Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:" + packageName)))
        }
        btn("Set as default launcher") { startActivity(Intent(Settings.ACTION_HOME_SETTINGS)) }
        head("Gestures")
        box.addView(label("Swipe down from top-left: Notification Center\nSwipe down from top-right: Control Center\nSwipe down from top-middle: Lock Screen\nSwipe up from the bottom: Recents\nHold the home screen: this Settings page", 14f))
    }

    override fun onPause() {
        super.onPause()
        Prefs.sp(this).edit().putInt("rev", Prefs.i(this, "rev", 0) + 1).apply()
    }

    private fun label(t: String, size: Float) = TextView(this).apply {
        text = t; textSize = size; setTextColor(Color.WHITE); setPadding(0, dp(10), 0, dp(4))
    }

    private fun head(t: String) = box.addView(label(t, 20f).apply { setTextColor(GREEN); setPadding(0, dp(24), 0, dp(6)) })

    private fun btn(t: String, a: () -> Unit) {
        box.addView(Button(this).apply { text = t; setOnClickListener { a() } })
    }

    private fun toggle(name: String, key: String, def: Boolean) {
        box.addView(Switch(this).apply {
            text = name; setTextColor(Color.WHITE); isChecked = Prefs.b(this@SettingsActivity, key, def)
            setOnCheckedChangeListener { _, on -> Prefs.sp(this@SettingsActivity).edit().putBoolean(key, on).apply() }
        })
    }

    private fun choice(name: String, key: String, opts: List<String>, def: Int) {
        box.addView(label(name, 15f))
        val row = LinearLayout(this)
        val cur = Prefs.i(this, key, def)
        opts.forEachIndexed { i, o ->
            row.addView(Button(this).apply {
                text = o; alpha = if (i == cur) 1f else 0.5f
                setOnClickListener { Prefs.sp(this@SettingsActivity).edit().putInt(key, i).apply(); recreate() }
            }, LinearLayout.LayoutParams(0, -2, 1f))
        }
        box.addView(row)
    }

    private fun slider(name: String, key: String, min: Int, max: Int, def: Int) {
        val v = Prefs.i(this, key, def)
        val t = label("$name: $v", 14f)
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
