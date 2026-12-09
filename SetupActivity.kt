package com.hyroos.launcher

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.widget.Button
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView

class SetupActivity : Activity() {
    override fun onCreate(s: Bundle?) {
        super.onCreate(s)
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER
            setBackgroundColor(Color.BLACK); setPadding(dp(28), dp(28), dp(28), dp(28))
        }
        box.addView(ImageView(this).apply { setImageResource(R.drawable.hyroos_logo) }, LinearLayout.LayoutParams(dp(220), dp(220)))
        box.addView(TextView(this).apply {
            text = "Welcome to HyroOS\n\n1. Set HyroOS as your default launcher\n2. Hold the home screen to open HyroOS Settings and turn on Volume Bar, Notifications and the Keyboard\n3. Press Finish and enjoy"
            setTextColor(Color.WHITE); textSize = 16f; gravity = Gravity.CENTER; setPadding(0, dp(20), 0, dp(20))
        })
        box.addView(Button(this).apply {
            text = "Set as default launcher"
            setOnClickListener { startActivity(Intent(Settings.ACTION_HOME_SETTINGS)) }
        })
        box.addView(Button(this).apply {
            text = "Finish"
            setOnClickListener { Prefs.sp(this@SetupActivity).edit().putBoolean("setup", true).apply(); finish() }
        })
        setContentView(box)
    }
}
