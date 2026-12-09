package com.hyroos.launcher

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.TimeInterpolator
import android.animation.ValueAnimator
import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ApplicationInfo
import android.graphics.Color
import android.graphics.Rect
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.Uri
import android.os.BatteryManager
import android.os.Build
import android.os.Bundle
import android.os.CancellationSignal
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.service.notification.StatusBarNotification
import android.text.TextUtils
import android.view.*
import android.view.animation.DecelerateInterpolator
import android.view.animation.OvershootInterpolator
import android.view.animation.PathInterpolator
import android.widget.*
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

class MainActivity : Activity() {
    private lateinit var root: FrameLayout
    private lateinit var content: LinearLayout
    private lateinit var ad: AppAdapter
    private lateinit var island: TextView
    private var batt: TextView? = null
    private var allApps = listOf<App>()
    private var rev = -1
    private var overlay: FrameLayout? = null
    private var anim: ValueAnimator? = null
    private var iconRect = Rect()
    private var sheetView: FrameLayout? = null
    private var lockView: FrameLayout? = null
    private var torch = false
    private var launched = false
    private var expanded = false
    private val h = Handler(Looper.getMainLooper())
    private var sm: SensorManager? = null
    private var sl: SensorEventListener? = null

    private val tick = object : Runnable {
        override fun run() {
            if (!expanded) island.text = SimpleDateFormat("h:mm", Locale.getDefault()).format(Date())
            h.postDelayed(this, 15000)
        }
    }
    private val collapse = Runnable {
        morph(dp(Prefs.i(this, "iw", 110)), dp(34), DecelerateInterpolator()) {
            expanded = false; island.text = SimpleDateFormat("h:mm", Locale.getDefault()).format(Date())
        }
    }
    private val rcv = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            when (i.action) {
                Intent.ACTION_POWER_CONNECTED -> expand("Charging  " + bat() + "%")
                Intent.ACTION_POWER_DISCONNECTED -> expand("Unplugged  " + bat() + "%")
                Intent.ACTION_BATTERY_CHANGED -> batt?.text = "Battery  " + bat(i) + "%"
                Intent.ACTION_USER_PRESENT -> if (!launched && Prefs.b(this@MainActivity, "unlockanim", true)) pop()
                Intent.ACTION_SCREEN_OFF -> if (!launched && Prefs.b(this@MainActivity, "autolock", false)) showLock()
            }
        }
    }

    private inner class Root(c: Context) : FrameLayout(c) {
        private var dx = 0f
        private var dy = 0f
        private var zone = 0
        private var fired = false
        override fun onInterceptTouchEvent(e: MotionEvent): Boolean {
            if (sheetView != null || lockView != null) return false
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    dx = e.x; dy = e.y; fired = false
                    zone = if (e.y < dp(70)) 1 else if (e.y > height - dp(80)) 2 else 0
                }
                MotionEvent.ACTION_MOVE -> if (!fired && zone != 0) {
                    val m = e.y - dy
                    if (zone == 1 && m > dp(50)) { fired = true; swipeTop(dx / width); return true }
                    if (zone == 2 && m < -dp(60)) { fired = true; showRecents(); return true }
                }
            }
            return false
        }
    }

    override fun onCreate(s: Bundle?) {
        super.onCreate(s)
        root = Root(this)
        root.setBackgroundColor(Color.argb(Prefs.i(this, "dim", 0) * 255 / 100, 0, 0, 0))
        setContentView(root)
        root.setOnLongClickListener { openSettings(); true }
        content = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(14), dp(8), dp(14), dp(24)) }
        content.addView(View(this), LinearLayout.LayoutParams(-1, dp(44)))
        if (Prefs.b(this, "widgets", true)) {
            val row = LinearLayout(this).apply { setPadding(0, 0, 0, dp(10)) }
            val clock = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL; background = glass(this@MainActivity, 24)
                setPadding(dp(16), dp(10), dp(16), dp(10))
                addView(TextClock(context).apply { format12Hour = "h:mm"; format24Hour = "HH:mm"; textSize = 38f; setTextColor(Color.WHITE) })
                addView(TextClock(context).apply { format12Hour = "EEE, MMM d"; format24Hour = "EEE, MMM d"; textSize = 13f; setTextColor(0xCCFFFFFF.toInt()) })
            }
            val b = TextView(this).apply {
                background = glass(this@MainActivity, 24); setPadding(dp(16), dp(10), dp(16), dp(10))
                setTextColor(Color.WHITE); textSize = 15f; gravity = Gravity.CENTER; text = "Battery  " + bat() + "%"
            }
            batt = b
            row.addView(clock, LinearLayout.LayoutParams(0, -2, 1f).apply { rightMargin = dp(10) })
            row.addView(b, LinearLayout.LayoutParams(0, -1, 1f))
            content.addView(row)
        }
        ad = AppAdapter(this, emptyList())
        val grid = GridView(this).apply {
            numColumns = Prefs.i(this@MainActivity, "cols", 4); verticalSpacing = dp(14)
            setPadding(dp(4), dp(10), dp(4), dp(10)); clipToPadding = false
            selector = ColorDrawable(0); adapter = ad
            setOnItemClickListener { _, v, p, _ ->
                val a = ad.items[p]
                val iv = (v as ViewGroup).getChildAt(0)
                if (a.kids != null) openFolder(a, iv) else launch(a, iv)
            }
            setOnItemLongClickListener { _, _, _, _ -> openSettings(); true }
        }
        val panel = LinearLayout(this).apply { background = glass(this@MainActivity, 32); setPadding(dp(8), dp(8), dp(8), dp(8)) }
        panel.addView(grid, LinearLayout.LayoutParams(-1, -1))
        content.addView(panel, LinearLayout.LayoutParams(-1, 0, 1f))
        root.addView(content, FrameLayout.LayoutParams(-1, -1))

        island = TextView(this).apply {
            gravity = Gravity.CENTER; setTextColor(Color.WHITE); textSize = 13f; maxLines = 1
            ellipsize = TextUtils.TruncateAt.END; typeface = Typeface.DEFAULT_BOLD
            setPadding(dp(14), 0, dp(14), 0)
            background = GradientDrawable().apply {
                cornerRadius = dp(20).toFloat()
                setColor(intArrayOf(0xFF000000.toInt(), 0xFF1E8E00.toInt(), 0x66FFFFFF)[Prefs.i(this@MainActivity, "icol", 0)])
            }
            setOnClickListener {
                expand(SimpleDateFormat("EEE, MMM d", Locale.getDefault()).format(Date()) + "  |  Battery " + bat() + "%")
            }
        }
        if (Prefs.b(this, "island", true)) {
            root.addView(island, FrameLayout.LayoutParams(dp(Prefs.i(this, "iw", 110)), dp(34), Gravity.TOP or Gravity.CENTER_HORIZONTAL).apply { topMargin = dp(6) })
        }

        val f = IntentFilter().apply {
            addAction(Intent.ACTION_POWER_CONNECTED); addAction(Intent.ACTION_POWER_DISCONNECTED)
            addAction(Intent.ACTION_BATTERY_CHANGED); addAction(Intent.ACTION_USER_PRESENT); addAction(Intent.ACTION_SCREEN_OFF)
        }
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(rcv, f, Context.RECEIVER_EXPORTED) else registerReceiver(rcv, f)
        HyroNotif.onPost = { t, x -> runOnUiThread { expand(if (t.isEmpty()) x else "$t: $x") } }
    }

    override fun onResume() {
        super.onResume()
        launched = false
        if (!Prefs.b(this, "setup", false)) { startActivity(Intent(this, SetupActivity::class.java)); return }
        val r = Prefs.i(this, "rev", 0)
        if (rev != -1 && r != rev) { rev = r; recreate(); return }
        rev = r
        if (allApps.isEmpty()) loadApps()
        if (Build.VERSION.SDK_INT >= 31) try {
            window.setBackgroundBlurRadius(if (Prefs.b(this, "glass", true)) dp(Prefs.i(this, "blur", 30)) else 0)
        } catch (e: Exception) {}
        h.removeCallbacks(tick); h.post(tick)
        if (overlay != null) run(false) { removeOverlay() }
    }

    override fun onPause() { super.onPause(); h.removeCallbacks(tick) }

    override fun onDestroy() {
        super.onDestroy()
        try { unregisterReceiver(rcv) } catch (e: Exception) {}
        HyroNotif.onPost = null
        sl?.let { sm?.unregisterListener(it) }
    }

    override fun onNewIntent(i: Intent?) { super.onNewIntent(i); closeSheet(false) }

    override fun onBackPressed() { if (sheetView != null) closeSheet() }

    private fun openSettings() = startActivity(Intent(this, SettingsActivity::class.java))

    private fun bat(i: Intent? = registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))): Int {
        val l = i?.getIntExtra(BatteryManager.EXTRA_LEVEL, 0) ?: 0
        val s = i?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        return l * 100 / s
    }

    // ---------- apps and folders ----------
    private fun loadApps() {
        val pm = packageManager
        val q = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val list = pm.queryIntentActivities(q, 0).filter { it.activityInfo.packageName != packageName }.map {
            val ai = it.activityInfo
            Pair(App(it.loadLabel(pm).toString(), it.loadIcon(pm),
                Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
                    .setClassName(ai.packageName, ai.name).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)), ai.applicationInfo.category)
        }.sortedBy { it.first.label.lowercase() }
        allApps = list.map { it.first }
        val used = HashSet<App>()
        val folders = ArrayList<App>()
        if (Prefs.b(this, "folders", true)) {
            val cats = linkedMapOf(
                "Games" to setOf(ApplicationInfo.CATEGORY_GAME),
                "Social" to setOf(ApplicationInfo.CATEGORY_SOCIAL),
                "Media" to setOf(ApplicationInfo.CATEGORY_AUDIO, ApplicationInfo.CATEGORY_VIDEO, ApplicationInfo.CATEGORY_IMAGE),
                "Work" to setOf(ApplicationInfo.CATEGORY_PRODUCTIVITY)
            )
            for ((name, set) in cats) {
                val kids = list.filter { it.second in set }.map { it.first }
                if (kids.size >= 2) { folders.add(App(name, folderIcon(this, kids), null, kids)); used.addAll(kids) }
            }
        }
        ad.items = folders + allApps.filter { it !in used }
        ad.notifyDataSetChanged()
    }

    private fun openFolder(f: App, src: View) {
        if (sheetView != null) return
        val kids = f.kids ?: return
        val scrim = FrameLayout(this).apply { setBackgroundColor(0x88000000.toInt()); setOnClickListener { closeSheet() } }
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; background = glass(this@MainActivity, 32, true)
            setPadding(dp(16), dp(14), dp(16), dp(14)); alpha = 0f
        }
        box.addView(tv(f.label, 18f).apply { gravity = Gravity.CENTER })
        val g = GridView(this).apply {
            numColumns = 4; verticalSpacing = dp(10); selector = ColorDrawable(0)
            adapter = AppAdapter(this@MainActivity, kids)
            setOnItemClickListener { _, v, p, _ -> launch(kids[p], (v as ViewGroup).getChildAt(0)) }
        }
        box.addView(g, LinearLayout.LayoutParams(-1, minOf(4, (kids.size + 3) / 4) * dp(92)))
        scrim.addView(box, FrameLayout.LayoutParams(-1, -2, Gravity.CENTER).apply { setMargins(dp(24), 0, dp(24), 0) })
        root.addView(scrim, FrameLayout.LayoutParams(-1, -1))
        sheetView = scrim
        val r = Rect(); src.getGlobalVisibleRect(r)
        box.post {
            val l = IntArray(2); box.getLocationOnScreen(l)
            box.pivotX = (r.centerX() - l[0]).toFloat(); box.pivotY = (r.centerY() - l[1]).toFloat()
            box.scaleX = 0.2f; box.scaleY = 0.2f
            box.animate().scaleX(1f).scaleY(1f).alpha(1f).setDuration(340).setInterpolator(OvershootInterpolator(1f)).start()
        }
    }

    // ---------- sheets ----------
    private fun tv(t: String, sz: Float = 14f, col: Int = Color.WHITE) = TextView(this).apply {
        text = t; textSize = sz; setTextColor(col); setPadding(0, dp(4), 0, dp(6))
    }

    private fun sheet(build: (LinearLayout) -> Unit) {
        if (sheetView != null || lockView != null) return
        val scrim = FrameLayout(this).apply { setBackgroundColor(0x88000000.toInt()); setOnClickListener { closeSheet() } }
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; background = glass(this@MainActivity, 30, true)
            setPadding(dp(16), dp(16), dp(16), dp(16)); setOnClickListener { }
        }
        build(card)
        scrim.addView(card, FrameLayout.LayoutParams(-1, -2, Gravity.TOP).apply { setMargins(dp(12), dp(40), dp(12), 0) })
        root.addView(scrim, FrameLayout.LayoutParams(-1, -1))
        sheetView = scrim
        card.translationY = -dp(500).toFloat(); card.alpha = 0f
        card.animate().translationY(0f).alpha(1f).setDuration(280).setInterpolator(DecelerateInterpolator()).start()
    }

    private fun closeSheet(animate: Boolean = true) {
        val s = sheetView ?: return
        sheetView = null
        if (animate) s.animate().alpha(0f).setDuration(180).withEndAction { root.removeView(s) }.start()
        else root.removeView(s)
    }

    private fun swipeTop(f: Float) {
        if (f < 0.33f) showNotifs() else if (f > 0.66f) showControl() else showLock()
    }

    private fun lbl(p: String) = try {
        packageManager.getApplicationLabel(packageManager.getApplicationInfo(p, 0)).toString()
    } catch (e: Exception) { p }

    private fun showNotifs() = sheet { card ->
        card.addView(tv("Notification Center", 20f))
        val ns = HyroNotif.inst
        if (ns == null) {
            card.addView(tv("Turn on notification access to see your notifications here.", 14f, 0xCCFFFFFF.toInt()))
            card.addView(Button(this).apply {
                text = "Enable access"
                setOnClickListener { startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }
            })
        } else {
            val list = try {
                ns.activeNotifications.filter { it.isClearable }.sortedByDescending { it.postTime }
            } catch (e: Exception) { emptyList<StatusBarNotification>() }
            if (list.isEmpty()) card.addView(tv("No notifications", 14f, 0xCCFFFFFF.toInt()))
            else {
                val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
                for (n in list) {
                    val e = n.notification.extras
                    val row = LinearLayout(this).apply {
                        orientation = LinearLayout.VERTICAL; background = glass(this@MainActivity, 18)
                        setPadding(dp(14), dp(8), dp(14), dp(8))
                        setOnClickListener {
                            try { n.notification.contentIntent?.send() } catch (x: Exception) {}
                            ns.cancelNotification(n.key); closeSheet()
                        }
                    }
                    row.addView(tv(lbl(n.packageName), 11f, 0xFF9DFF8A.toInt()))
                    row.addView(tv(e.getCharSequence("android.title")?.toString() ?: "", 15f))
                    row.addView(tv(e.getCharSequence("android.text")?.toString() ?: "", 13f, 0xCCFFFFFF.toInt()))
                    col.addView(row, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(8) })
                }
                card.addView(ScrollView(this).apply { addView(col) }, LinearLayout.LayoutParams(-1, dp(380)))
                card.addView(Button(this).apply {
                    text = "Clear all"
                    setOnClickListener { try { ns.cancelAllNotifications() } catch (x: Exception) {}; closeSheet() }
                })
            }
        }
    }

    private fun showControl() = sheet { card ->
        card.addView(tv("Control Center", 20f))
        val grid = LinearLayout(this)
        fun tile(t: String, a: (TextView) -> Unit) {
            grid.addView(TextView(this).apply {
                text = t; gravity = Gravity.CENTER; setTextColor(Color.WHITE); textSize = 11f
                background = glass(this@MainActivity, 20); setPadding(0, dp(22), 0, dp(22))
                setOnClickListener { a(this) }
            }, LinearLayout.LayoutParams(0, -2, 1f).apply { setMargins(dp(3), 0, dp(3), 0) })
        }
        tile("Wi-Fi") {
            startActivity(Intent(if (Build.VERSION.SDK_INT >= 29) Settings.Panel.ACTION_INTERNET_CONNECTIVITY else Settings.ACTION_WIFI_SETTINGS))
            closeSheet()
        }
        tile("Bluetooth") { startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS)); closeSheet() }
        tile("Torch") { t ->
            try {
                val cm = getSystemService(Context.CAMERA_SERVICE) as CameraManager
                torch = !torch
                cm.setTorchMode(cm.cameraIdList[0], torch)
                t.text = if (torch) "Torch on" else "Torch"
            } catch (e: Exception) { torch = false }
        }
        tile("Airplane") { startActivity(Intent(Settings.ACTION_AIRPLANE_MODE_SETTINGS)); closeSheet() }
        tile("HyroOS") { closeSheet(false); openSettings() }
        card.addView(grid)
        card.addView(tv("Brightness", 13f, 0xCCFFFFFF.toInt()))
        if (Settings.System.canWrite(this)) {
            val bp = Pill(this, false, false) { l ->
                Settings.System.putInt(contentResolver, Settings.System.SCREEN_BRIGHTNESS, (l * 255).toInt().coerceIn(1, 255))
            }
            bp.level = Settings.System.getInt(contentResolver, Settings.System.SCREEN_BRIGHTNESS, 128) / 255f
            card.addView(bp, LinearLayout.LayoutParams(-1, dp(40)))
        } else {
            card.addView(Button(this).apply {
                text = "Allow brightness control"
                setOnClickListener {
                    startActivity(Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:" + packageName)))
                    closeSheet()
                }
            })
        }
        card.addView(tv("Volume", 13f, 0xCCFFFFFF.toInt()))
        val am = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        val vp = Pill(this, false, true) { l -> am.setStreamVolume(AudioManager.STREAM_MUSIC, (l * max).roundToInt(), 0) }
        vp.level = am.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / max
        card.addView(vp, LinearLayout.LayoutParams(-1, dp(40)))
    }

    // ---------- recents ----------
    private fun addRecent(a: App) {
        val k = a.intent?.component?.flattenToString() ?: return
        val l = (Prefs.sp(this).getString("recents", "") ?: "").split("|").filter { it.isNotEmpty() && it != k }
        Prefs.sp(this).edit().putString("recents", (listOf(k) + l).take(8).joinToString("|")).apply()
    }

    private fun showRecents() {
        if (sheetView != null || lockView != null) return
        val keys = (Prefs.sp(this).getString("recents", "") ?: "").split("|").filter { it.isNotEmpty() }
        val list = keys.mapNotNull { k -> allApps.firstOrNull { it.intent?.component?.flattenToString() == k } }
        val stack = Prefs.i(this, "rstyle", 0) == 0
        val scrim = FrameLayout(this).apply { setBackgroundColor(0xAA000000.toInt()); setOnClickListener { closeSheet() } }
        if (list.isEmpty()) {
            scrim.addView(tv("No recent apps", 18f), FrameLayout.LayoutParams(-2, -2, Gravity.CENTER))
        } else {
            val sc = HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false }
            val row = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL; setPadding(dp(40), 0, dp(40), 0) }
            list.forEachIndexed { i, a ->
                val card = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER
                    background = glass(this@MainActivity, 28, true)
                    addView(ImageView(context).apply { setImageDrawable(a.icon) }, LinearLayout.LayoutParams(dp(84), dp(84)))
                    addView(tv(a.label, 14f).apply { gravity = Gravity.CENTER })
                    if (stack) rotation = (i % 3 - 1) * 4f
                    setOnClickListener { launch(a, getChildAt(0)) }
                }
                row.addView(card, LinearLayout.LayoutParams(dp(190), dp(300)).apply {
                    if (i > 0) leftMargin = if (stack) -dp(110) else dp(16)
                })
            }
            sc.addView(row)
            scrim.addView(sc, FrameLayout.LayoutParams(-1, -2, Gravity.CENTER))
        }
        scrim.addView(Button(this).apply {
            text = "Clear all"
            setOnClickListener { Prefs.sp(this@MainActivity).edit().remove("recents").apply(); closeSheet() }
        }, FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL).apply { bottomMargin = dp(60) })
        root.addView(scrim, FrameLayout.LayoutParams(-1, -1))
        sheetView = scrim
        scrim.alpha = 0f; scrim.animate().alpha(1f).setDuration(220).start()
    }

    // ---------- lock screen ----------
    private fun auth(ok: () -> Unit) {
        if (Build.VERSION.SDK_INT < 28) { ok(); return }
        try {
            val ex = mainExecutor
            val bp = android.hardware.biometrics.BiometricPrompt.Builder(this)
                .setTitle("HyroOS").setSubtitle("Unlock with fingerprint")
                .setNegativeButton("Cancel", ex) { _, _ -> }.build()
            bp.authenticate(CancellationSignal(), ex, object : android.hardware.biometrics.BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(r: android.hardware.biometrics.BiometricPrompt.AuthenticationResult?) { ok() }
            })
        } catch (e: Exception) { ok() }
    }

    private fun showLock() {
        if (lockView != null) return
        closeSheet(false)
        val left = Prefs.i(this, "lstyle", 0) == 1
        val lv = FrameLayout(this).apply { setBackgroundColor(0x99000000.toInt()) }
        val g1 = Glow(this, GREEN)
        val g2 = Glow(this, 0xFF1AA0FF.toInt())
        lv.addView(g1, FrameLayout.LayoutParams(dp(380), dp(380), Gravity.TOP or Gravity.END).apply { topMargin = dp(40); rightMargin = -dp(100) })
        lv.addView(g2, FrameLayout.LayoutParams(dp(320), dp(320), Gravity.BOTTOM or Gravity.START).apply { bottomMargin = dp(60); leftMargin = -dp(100) })
        val clockBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = if (left) Gravity.START else Gravity.CENTER_HORIZONTAL
            setPadding(dp(32), 0, dp(32), 0)
            addView(TextClock(context).apply {
                format12Hour = "h:mm"; format24Hour = "HH:mm"; textSize = 84f
                typeface = Typeface.create("sans-serif-thin", Typeface.NORMAL); setTextColor(Color.WHITE)
            })
            addView(TextClock(context).apply {
                format12Hour = "EEEE, MMMM d"; format24Hour = "EEEE, MMMM d"; textSize = 18f; setTextColor(Color.WHITE)
            })
        }
        lv.addView(clockBox, FrameLayout.LayoutParams(-1, -2, Gravity.TOP).apply { topMargin = dp(110) })
        val fs = dp(Prefs.i(this, "fpsize", 76))
        val fp = FpButton(this).apply { setOnClickListener { auth { unlock() } } }
        lv.addView(fp, FrameLayout.LayoutParams(fs, fs, Gravity.BOTTOM or (if (left) Gravity.START else Gravity.CENTER_HORIZONTAL)).apply {
            bottomMargin = dp(80); if (left) leftMargin = dp(40)
        })
        lv.addView(tv("Swipe up to unlock", 13f, 0xCCFFFFFF.toInt()).apply { gravity = Gravity.CENTER },
            FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM).apply { bottomMargin = dp(30) })
        var y0 = 0f
        lv.setOnTouchListener { _, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> { y0 = e.y; true }
                MotionEvent.ACTION_UP -> { if (e.y - y0 < -dp(120)) unlock(); true }
                else -> true
            }
        }
        root.addView(lv, FrameLayout.LayoutParams(-1, -1))
        lockView = lv
        lv.alpha = 0f; lv.scaleX = 1.1f; lv.scaleY = 1.1f
        lv.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(300).start()
        val m = getSystemService(Context.SENSOR_SERVICE) as SensorManager
        val l = object : SensorEventListener {
            override fun onSensorChanged(e: SensorEvent) {
                val x = -e.values[0]; val y = e.values[1]
                g1.translationX = x * dp(6); g1.translationY = y * dp(6)
                g2.translationX = -x * dp(4); g2.translationY = -y * dp(4)
                clockBox.translationX = x * dp(2); clockBox.translationY = y * dp(2)
            }
            override fun onAccuracyChanged(s: Sensor?, a: Int) {}
        }
        sm = m; sl = l
        m.registerListener(l, m.getDefaultSensor(Sensor.TYPE_ACCELEROMETER), SensorManager.SENSOR_DELAY_UI)
    }

    private fun pop() {
        content.scaleX = 0.92f; content.scaleY = 0.92f; content.alpha = 0.5f
        content.animate().scaleX(1f).scaleY(1f).alpha(1f).setDuration(380).setInterpolator(DecelerateInterpolator()).start()
    }

    private fun unlock() {
        val lv = lockView ?: return
        lockView = null
        sl?.let { sm?.unregisterListener(it) }
        if (Prefs.b(this, "unlockanim", true)) {
            lv.animate().alpha(0f).scaleX(1.25f).scaleY(1.25f).setDuration(320).withEndAction { root.removeView(lv) }.start()
            pop()
        } else root.removeView(lv)
    }

    // ---------- dynamic island ----------
    private fun morph(w1: Int, h1: Int, ip: TimeInterpolator, end: (() -> Unit)? = null) {
        val lp = island.layoutParams as FrameLayout.LayoutParams
        val w0 = lp.width; val h0 = lp.height
        ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 320; interpolator = ip
            addUpdateListener {
                val p = it.animatedValue as Float
                lp.width = lerp(w0.toFloat(), w1.toFloat(), p).toInt()
                lp.height = lerp(h0.toFloat(), h1.toFloat(), p).toInt()
                island.layoutParams = lp
            }
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(a: Animator) { end?.invoke() }
            })
            start()
        }
    }

    private fun expand(msg: String) {
        if (!Prefs.b(this, "island", true) || island.parent == null) return
        expanded = true; island.text = msg
        morph(root.width - dp(48), dp(56), OvershootInterpolator(0.9f))
        h.removeCallbacks(collapse); h.postDelayed(collapse, 2800)
    }

    // ---------- app open / close animation ----------
    private fun removeOverlay() { overlay?.let { root.removeView(it) }; overlay = null }

    private fun launch(a: App, icon: View) {
        val intent = a.intent ?: return
        anim?.cancel(); removeOverlay()
        val r = Rect(); icon.getGlobalVisibleRect(r)
        val loc = IntArray(2); root.getLocationOnScreen(loc); r.offset(-loc[0], -loc[1])
        iconRect = r
        closeSheet(false)
        addRecent(a)
        launched = true
        val isz = dp(Prefs.i(this, "isz", 56))
        val ov = FrameLayout(this).apply {
            background = GradientDrawable().apply { setColor(0xFF14181F.toInt()); cornerRadius = dp(15).toFloat() }
            addView(ImageView(context).apply { setImageDrawable(a.icon) }, FrameLayout.LayoutParams(isz, isz, Gravity.CENTER))
        }
        overlay = ov
        root.addView(ov, FrameLayout.LayoutParams(r.width(), r.height()).apply { leftMargin = r.left; topMargin = r.top })
        val start = {
            try { startActivity(intent); overridePendingTransition(0, 0) } catch (e: Exception) { removeOverlay() }
        }
        if (Prefs.b(this, "par", true)) { start(); run(true) } else run(true) { start() }
    }

    private fun lerp(a: Float, b: Float, t: Float) = a + (b - a) * t

    private fun run(forward: Boolean, done: (() -> Unit)? = null) {
        val ov = overlay ?: return
        anim?.cancel()
        val full = Rect(0, 0, root.width, root.height)
        val from = if (forward) iconRect else full
        val to = if (forward) full else iconRect
        val a = dp(Prefs.i(this, if (forward) "c0" else "c2", if (forward) 15 else 280)).toFloat()
        val m = dp(Prefs.i(this, "c1", 40)).toFloat()
        val z = dp(Prefs.i(this, if (forward) "c2" else "cc", if (forward) 280 else 20)).toFloat()
        val r = Prefs.i(this, "resp", 60) / 100f
        val s = Prefs.i(this, "smooth", 6) / 10f
        val ms = Prefs.i(this, "dur", 400).toLong()
        val bg = ov.background as GradientDrawable
        val lp = ov.layoutParams as FrameLayout.LayoutParams
        anim = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = ms
            interpolator = PathInterpolator(0.3f - 0.2f * r, 0f, 1f - 0.8f * s, 1f)
            addUpdateListener {
                val p = it.animatedValue as Float
                lp.leftMargin = lerp(from.left.toFloat(), to.left.toFloat(), p).toInt()
                lp.topMargin = lerp(from.top.toFloat(), to.top.toFloat(), p).toInt()
                lp.width = lerp(from.width().toFloat(), to.width().toFloat(), p).toInt()
                lp.height = lerp(from.height().toFloat(), to.height().toFloat(), p).toInt()
                ov.layoutParams = lp
                bg.cornerRadius = if (p < 0.5f) lerp(a, m, p * 2) else lerp(m, z, (p - 0.5f) * 2)
            }
            addListener(object : AnimatorListenerAdapter() {
                var cancelled = false
                override fun onAnimationCancel(an: Animator) { cancelled = true }
                override fun onAnimationEnd(an: Animator) { if (!cancelled) done?.invoke() }
            })
            start()
        }
    }
}
