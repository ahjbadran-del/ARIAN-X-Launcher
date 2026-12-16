package com.arianx.launcher

import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.animation.DecelerateInterpolator
import android.widget.*

class MainActivity : Activity() {
    private val bg = Color.rgb(12, 22, 36)
    private val panel = Color.rgb(23, 39, 58)
    private val cyan = Color.rgb(104, 204, 241)
    private val silver = Color.rgb(218, 228, 238)
    private lateinit var appList: LinearLayout
    private var selected = "همه"
    private data class AppEntry(val label: String, val packageName: String)
    private lateinit var apps: List<AppEntry>

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = bg
        window.navigationBarColor = bg
        val query = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        apps = packageManager.queryIntentActivities(query, PackageManager.MATCH_ALL)
            .map { AppEntry(it.loadLabel(packageManager).toString(), it.activityInfo.packageName) }
            .distinctBy { it.packageName }.sortedBy { it.label.lowercase() }
        buildUi()
    }

    private fun buildUi() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(20, 28, 20, 16)
            setBackgroundColor(bg)
        }
        val scroll = ScrollView(this)
        val content = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

        val header = TextView(this).apply {
            text = "ARIAN X\nلانچر اختصاصی آرین"
            setTextColor(silver); textSize = 25f
            typeface = Typeface.DEFAULT_BOLD
            setPadding(4, 8, 4, 4)
        }
        content.addView(header)
        animateEntrance(header, 0)

        val subtitle = TextView(this).apply {
            text = "BLUE / SILVER  •  SMART HOME"
            setTextColor(cyan); textSize = 11f
            setPadding(5, 5, 5, 18)
        }
        content.addView(subtitle)
        animateEntrance(subtitle, 90)

        val quick = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        quick.addView(actionButton("دوربین") { launchAction("android.media.action.IMAGE_CAPTURE") })
        quick.addView(actionButton("تنظیمات") { startActivity(Intent(android.provider.Settings.ACTION_SETTINGS)) })
        quick.addView(actionButton("تقویم") { openApp("calendar") })
        content.addView(quick)
        animateEntrance(quick, 150)

        val sectionTitle = TextView(this).apply {
            text = "برنامه‌های من"; textSize = 18f
            setTextColor(silver); typeface = Typeface.DEFAULT_BOLD
            setPadding(4, 16, 4, 10)
        }
        content.addView(sectionTitle)
        animateEntrance(sectionTitle, 210)

        val cats = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        listOf("همه", "گیم", "ابزار", "رسانه").forEach { c ->
            cats.addView(actionButton(c) { selected = c; renderApps() })
        }
        content.addView(cats)
        animateEntrance(cats, 260)

        appList = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        content.addView(appList)
        scroll.addView(content)
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        root.addView(TextView(this).apply {
            text = "ARIAN X  •  نسخه آغازین"; gravity = Gravity.CENTER
            setTextColor(Color.GRAY); textSize = 10f; setPadding(0, 12, 0, 4)
        })
        setContentView(root)
        renderApps()
    }

    private fun animateEntrance(view: View, delay: Long) {
        view.alpha = 0f
        view.translationY = 18f
        view.animate()
            .alpha(1f)
            .translationY(0f)
            .setStartDelay(delay)
            .setDuration(420)
            .setInterpolator(DecelerateInterpolator())
            .start()
    }

    private fun actionButton(label: String, action: () -> Unit) = Button(this).apply {
        text = label; textSize = 11f; setTextColor(silver); isAllCaps = false
        background = rounded(panel, 18); setPadding(6, 2, 6, 2)
        layoutParams = LinearLayout.LayoutParams(0, 48, 1f).apply { setMargins(3, 3, 3, 3) }
        setOnClickListener {
            animate().scaleX(0.96f).scaleY(0.96f).setDuration(75).withEndAction {
                animate().scaleX(1f).scaleY(1f).setDuration(110).start()
                action()
            }.start()
        }
    }

    private fun renderApps() {
        appList.removeAllViews()
        val filtered = apps.filter { a -> when (selected) {
            "گیم" -> a.label.contains("game", true) || a.label.contains("بازی")
            "رسانه" -> listOf("music","video","photo","gallery","موسیقی","ویدیو","گالری").any { a.label.contains(it, true) }
            "ابزار" -> listOf("setting","file","clock","calculator","تنظیم","مدیریت","ماشین حساب").any { a.label.contains(it, true) }
            else -> true
        } }
        filtered.forEachIndexed { index, a ->
            val row = TextView(this).apply {
                text = "▣   ${a.label}"; textSize = 15f; setTextColor(silver)
                setPadding(18, 15, 18, 15); background = rounded(panel, 16)
                isClickable = true
                setOnClickListener {
                    animate().scaleX(0.985f).scaleY(0.985f).setDuration(70).withEndAction {
                        packageManager.getLaunchIntentForPackage(a.packageName)?.let(::startActivity)
                        animate().scaleX(1f).scaleY(1f).setDuration(90).start()
                    }.start()
                }
            }
            appList.addView(row, LinearLayout.LayoutParams(-1, -2).apply { setMargins(0, 4, 0, 4) })
            row.alpha = 0f
            row.translationY = 14f
            row.animate().alpha(1f).translationY(0f)
                .setStartDelay((index.coerceAtMost(12) * 28L))
                .setDuration(300)
                .setInterpolator(DecelerateInterpolator())
                .start()
        }
        if (filtered.isEmpty()) appList.addView(TextView(this).apply {
            text = "برنامه‌ای در این دسته پیدا نشد."; setTextColor(Color.LTGRAY)
            setPadding(8, 18, 8, 18)
        })
    }

    private fun rounded(color: Int, radius: Int) = GradientDrawable().apply {
        setColor(color); cornerRadius = radius.toFloat()
        setStroke(1, Color.rgb(55, 91, 119))
    }
    private fun launchAction(action: String) {
        try { startActivity(Intent(action)) } catch (_: Exception) { }
    }
    private fun openApp(keyword: String) {
        apps.firstOrNull { it.label.contains(keyword, true) }?.let {
            packageManager.getLaunchIntentForPackage(it.packageName)?.let(::startActivity)
        }
    }
}
