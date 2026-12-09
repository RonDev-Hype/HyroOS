package com.hyroos.launcher

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.inputmethodservice.InputMethodService
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.widget.LinearLayout
import android.widget.TextView

class HyroA11y : AccessibilityService() {
    private val h = Handler(Looper.getMainLooper())
    private var view: View? = null
    private val hide = Runnable { hideNow() }

    override fun onAccessibilityEvent(e: AccessibilityEvent?) {}
    override fun onInterrupt() {}

    override fun onKeyEvent(e: KeyEvent): Boolean {
        val k = e.keyCode
        if (k != KeyEvent.KEYCODE_VOLUME_UP && k != KeyEvent.KEYCODE_VOLUME_DOWN) return false
        if (!Prefs.b(this, "volbar", true)) return false
        if (e.action == KeyEvent.ACTION_DOWN) {
            val am = getSystemService(Context.AUDIO_SERVICE) as AudioManager
            am.adjustStreamVolume(AudioManager.STREAM_MUSIC,
                if (k == KeyEvent.KEYCODE_VOLUME_UP) AudioManager.ADJUST_RAISE else AudioManager.ADJUST_LOWER, 0)
            show()
        }
        return true
    }

    private fun hideNow() {
        val v = view ?: return
        view = null
        try { (getSystemService(Context.WINDOW_SERVICE) as WindowManager).removeView(v) } catch (e: Exception) {}
    }

    private fun schedule() { h.removeCallbacks(hide); h.postDelayed(hide, 2500) }

    private fun show() {
        val wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        val fresh = view == null
        view?.let { try { wm.removeView(it) } catch (e: Exception) {} }
        val p = volumePanel(this) { schedule() }
        val ios = Prefs.i(this, "volstyle", 0) == 0
        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT
        )
        lp.gravity = if (ios) Gravity.END or Gravity.CENTER_VERTICAL else Gravity.TOP or Gravity.CENTER_HORIZONTAL
        lp.x = dp(12); lp.y = dp(60)
        try { wm.addView(p, lp) } catch (e: Exception) { return }
        view = p
        if (fresh) { p.alpha = 0f; p.animate().alpha(1f).setDuration(150).start() }
        schedule()
    }
}

class HyroNotif : NotificationListenerService() {
    companion object {
        var inst: HyroNotif? = null
        var onPost: ((String, String) -> Unit)? = null
    }
    override fun onListenerConnected() { inst = this }
    override fun onListenerDisconnected() { inst = null }
    override fun onNotificationPosted(sbn: StatusBarNotification) {
        val e = sbn.notification.extras
        onPost?.invoke(e.getCharSequence("android.title")?.toString() ?: "", e.getCharSequence("android.text")?.toString() ?: "")
    }
}

class HyroIME : InputMethodService() {
    private var shift = false
    private var nums = false
    private var kb: LinearLayout? = null

    override fun onCreateInputView(): View {
        val v = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setBackgroundColor(0xFFD1D3D9.toInt())
            setPadding(dp(3), dp(6), dp(3), dp(8))
        }
        kb = v; render()
        return v
    }

    private fun key(t: String, w: Float, light: Boolean, a: () -> Unit) = TextView(this).apply {
        text = t; gravity = Gravity.CENTER; textSize = 19f; setTextColor(Color.BLACK)
        background = GradientDrawable().apply { setColor(if (light) Color.WHITE else 0xFFACB0BA.toInt()); cornerRadius = dp(6).toFloat() }
        layoutParams = LinearLayout.LayoutParams(0, dp(46), w).apply { setMargins(dp(3), dp(4), dp(3), dp(4)) }
        setOnClickListener { a() }
    }

    private fun type(t: String) {
        currentInputConnection?.commitText(t, 1)
        if (shift) { shift = false; render() }
    }

    private fun render() {
        val v = kb ?: return
        v.removeAllViews()
        val rows = if (nums) listOf("1234567890", "-/:;()\$&@\"", ".,?!'") else listOf("qwertyuiop", "asdfghjkl", "zxcvbnm")
        rows.forEachIndexed { i, r ->
            val row = LinearLayout(this).apply {
                gravity = Gravity.CENTER
                if (i == 1 && !nums) setPadding(dp(16), 0, dp(16), 0)
            }
            if (i == 2 && !nums) row.addView(key(if (shift) "SHIFT" else "Shift", 1.5f, false) { shift = !shift; render() })
            for (ch in r) {
                val t = if (shift && !nums) ch.uppercase() else ch.toString()
                row.addView(key(t, 1f, true) { type(t) })
            }
            if (i == 2) row.addView(key("Del", 1.5f, false) { currentInputConnection?.deleteSurroundingText(1, 0) })
            v.addView(row)
        }
        val bottom = LinearLayout(this).apply { gravity = Gravity.CENTER }
        bottom.addView(key(if (nums) "ABC" else "123", 1.5f, false) { nums = !nums; render() })
        bottom.addView(key("space", 5f, true) { type(" ") })
        bottom.addView(key("return", 2f, false) {
            if (!sendDefaultEditorAction(true)) currentInputConnection?.commitText("\n", 1)
        })
        v.addView(bottom)
    }
}
