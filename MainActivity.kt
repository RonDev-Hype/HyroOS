package com.hyroos.launcher

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.graphics.Rect
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.text.SpannableString
import android.text.TextUtils
import android.text.style.ForegroundColorSpan
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.animation.PathInterpolator
import android.widget.BaseAdapter
import android.widget.FrameLayout
import android.widget.GridView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView

class App(val label: String, val icon: Drawable, val intent: Intent)

class MainActivity : Activity() {
    private lateinit var root: FrameLayout
    private var apps = listOf<App>()
    private var overlay: FrameLayout? = null
    private var anim: ValueAnimator? = null
    private var iconRect = Rect()
    private lateinit var adapter: BaseAdapter

    override fun onCreate(s: Bundle?) {
        super.onCreate(s)
        root = FrameLayout(this)
        setContentView(root)
        root.setOnLongClickListener { openSettings(); true }
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(16), dp(14), dp(24))
        }
        val title = TextView(this).apply {
            val sp = SpannableString("HyroOS")
            sp.setSpan(ForegroundColorSpan(0xFF2BFF00.toInt()), 4, 6, 0)
            text = sp; textSize = 24f; setTextColor(Color.WHITE)
            setPadding(dp(8), 0, 0, dp(10))
            setShadowLayer(6f, 0f, 1f, 0x99000000.toInt())
        }
        adapter = object : BaseAdapter() {
            override fun getCount() = apps.size
            override fun getItem(p: Int) = apps[p]
            override fun getItemId(p: Int) = p.toLong()
            override fun getView(p: Int, v: View?, g: ViewGroup?): View {
                val col = (v as? LinearLayout) ?: LinearLayout(this@MainActivity).apply {
                    orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER
                    addView(ImageView(context), LinearLayout.LayoutParams(dp(56), dp(56)))
                    addView(TextView(context).apply {
                        setTextColor(Color.WHITE); textSize = 11f; maxLines = 1
                        ellipsize = TextUtils.TruncateAt.END; gravity = Gravity.CENTER
                        setShadowLayer(4f, 0f, 1f, 0x99000000.toInt())
                    })
                }
                (col.getChildAt(0) as ImageView).setImageDrawable(apps[p].icon)
                (col.getChildAt(1) as TextView).text = apps[p].label
                return col
            }
        }
        val grid = GridView(this).apply {
            numColumns = 4; verticalSpacing = dp(14)
            setPadding(dp(4), dp(10), dp(4), dp(10)); clipToPadding = false
            selector = ColorDrawable(0); adapter = this@MainActivity.adapter
            setOnItemClickListener { _, v, p, _ -> launch(apps[p], (v as ViewGroup).getChildAt(0)) }
            setOnItemLongClickListener { _, _, _, _ -> openSettings(); true }
        }
        val panel = LinearLayout(this).apply { background = glass(); setPadding(dp(8), dp(8), dp(8), dp(8)) }
        panel.addView(grid, LinearLayout.LayoutParams(-1, -1))
        content.addView(title)
        content.addView(panel, LinearLayout.LayoutParams(-1, 0, 1f))
        root.addView(content, FrameLayout.LayoutParams(-1, -1))
    }

    private fun glass() = GradientDrawable(
        GradientDrawable.Orientation.TL_BR, intArrayOf(0x66FFFFFF, 0x1AFFFFFF, 0x40FFFFFF)
    ).apply { cornerRadius = dp(32).toFloat(); setStroke(dp(1), 0x77FFFFFF) }

    private fun loadApps() {
        val q = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        apps = packageManager.queryIntentActivities(q, 0)
            .filter { it.activityInfo.packageName != packageName }
            .map {
                val ai = it.activityInfo
                App(
                    it.loadLabel(packageManager).toString(), it.loadIcon(packageManager),
                    Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
                        .setClassName(ai.packageName, ai.name).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            }.sortedBy { it.label.lowercase() }
        adapter.notifyDataSetChanged()
    }

    override fun onResume() {
        super.onResume()
        if (!Prefs.b(this, "setup", false)) {
            startActivity(Intent(this, SetupActivity::class.java)); return
        }
        if (apps.isEmpty()) loadApps()
        if (Build.VERSION.SDK_INT >= 31) try {
            window.setBackgroundBlurRadius(if (Prefs.b(this, "glass", true)) dp(30) else 0)
        } catch (_: Exception) {}
        if (overlay != null) run(false) { removeOverlay() }
    }

    override fun onBackPressed() {}

    private fun openSettings() = startActivity(Intent(this, SettingsActivity::class.java))

    private fun removeOverlay() { overlay?.let { root.removeView(it) }; overlay = null }

    private fun launch(a: App, icon: View) {
        anim?.cancel(); removeOverlay()
        val r = Rect(); icon.getGlobalVisibleRect(r)
        val loc = IntArray(2); root.getLocationOnScreen(loc); r.offset(-loc[0], -loc[1])
        iconRect = r
        val ov = FrameLayout(this).apply {
            background = GradientDrawable().apply { setColor(0xFF14181F.toInt()); cornerRadius = dp(15).toFloat() }
            addView(ImageView(context).apply { setImageDrawable(a.icon) }, FrameLayout.LayoutParams(dp(56), dp(56), Gravity.CENTER))
        }
        overlay = ov
        root.addView(ov, FrameLayout.LayoutParams(r.width(), r.height()).apply { leftMargin = r.left; topMargin = r.top })
        val start = {
            try { startActivity(a.intent); overridePendingTransition(0, 0) } catch (e: Exception) { removeOverlay() }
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
