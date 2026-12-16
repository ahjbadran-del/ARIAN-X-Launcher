package com.arianx.launcher

import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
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
    private lateinit var favoritesList: LinearLayout
    private lateinit var searchBox: EditText
    private var selected = "همه"
    private val favorites = linkedSetOf<String>()
    private data class AppEntry(val label: String, val packageName: String)
    private lateinit var apps: List<AppEntry>

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = bg
        window.navigationBarColor = bg
        favorites.addAll(getSharedPreferences("arian_x", MODE_PRIVATE)
            .getStringSet("favorites", emptySet()) ?: emptySet())
        val query = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        apps = packageManager.queryIntentActivities(query, PackageManager.MATCH_ALL)
            .map { AppEntry(it.loadLabel(packageManager).toString(), it.activityInfo.packageName) }
            .distinctBy { it.packageName }.sortedBy { it.label.lowercase() }
        buildUi()
    }

    private fun buildUi() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(16, 22, 16, 12)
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
            setPadding(5, 5, 5, 14)
        }
        content.addView(subtitle)

        val quick = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        quick.addView(actionButton("دوربین") { launchAction("android.media.action.IMAGE_CAPTURE") })
        quick.addView(actionButton("تنظیمات") { startActivity(Intent(android.provider.Settings.ACTION_SETTINGS)) })
        quick.addView(actionButton("تقویم") { openApp("calendar") })
        content.addView(quick)

        content.addView(sectionTitle("برنامه‌های منتخب"))
        favoritesList = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        content.addView(favoritesList)

        content.addView(sectionTitle("برنامه‌های من"))
        searchBox = EditText(this).apply {
            hint = "جست‌وجوی برنامه..."
            setHintTextColor(Color.rgb(145, 164, 183))
            setTextColor(silver)
            textSize = 14f
            singleLine = true
            setPadding(16, 4, 16, 4)
            background = rounded(panel, 16)
        }
        content.addView(searchBox, LinearLayout.LayoutParams(-1, 48).apply {
            setMargins(0, 0, 0, 10)
        })
        searchBox.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) { renderApps() }
            override fun afterTextChanged(s: Editable?) {}
        })

        val cats = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        listOf("همه", "گیم", "ابزار", "رسانه").forEach { c ->
            cats.addView(actionButton(c) { selected = c; renderApps() })
        }
        content.addView(cats)

        appList = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        content.addView(appList)
        scroll.addView(content)
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        root.addView(TextView(this).apply {
            text = "ARIAN X  •  نسخه توسعه"; gravity = Gravity.CENTER
            setTextColor(Color.GRAY); textSize = 10f; setPadding(0, 10, 0, 2)
        })
        setContentView(root)
        renderApps()
    }

    private fun sectionTitle(value: String) = TextView(this).apply {
        text = value; textSize = 18f
        setTextColor(silver); typeface = Typeface.DEFAULT_BOLD
        setPadding(4, 16, 4, 10)
    }

    private fun animateEntrance(view: View, delay: Long) {
        view.alpha = 0f
        view.translationY = 14f
        view.animate().alpha(1f).translationY(0f)
            .setStartDelay(delay).setDuration(320)
            .setInterpolator(DecelerateInterpolator()).start()
    }

    private fun actionButton(label: String, action: () -> Unit) = Button(this).apply {
        text = label; textSize = 11f; setTextColor(silver); isAllCaps = false
        background = rounded(panel, 18); setPadding(6, 2, 6, 2)
        layoutParams = LinearLayout.LayoutParams(0, 46, 1f).apply { setMargins(3, 3, 3, 3) }
        setOnClickListener { action() }
    }

    private fun renderApps() {
        if (!::appList.isInitialized) return
        appList.removeAllViews()
        favoritesList.removeAllViews()
        val favoriteApps = apps.filter { favorites.contains(it.packageName) }
        favoriteApps.forEach { favoritesList.addView(appRow(it)) }
        if (favoriteApps.isEmpty()) {
            favoritesList.addView(TextView(this).apply {
                text = "برای افزودن برنامه، روی ستاره کنار آن بزن."
                textSize = 12f; setTextColor(Color.LTGRAY)
                setPadding(8, 4, 8, 8)
            })
        }

        val term = searchBox.text?.toString()?.trim().orEmpty()
        val filtered = apps.filter { a ->
            val categoryMatch = when (selected) {
                "گیم" -> a.label.contains("game", true) || a.label.contains("بازی")
                "رسانه" -> listOf("music","video","photo","gallery","موسیقی","ویدیو","گالری")
                    .any { a.label.contains(it, true) }
                "ابزار" -> listOf("setting","file","clock","calculator","تنظیم","مدیریت","ماشین حساب")
                    .any { a.label.contains(it, true) }
                else -> true
            }
            categoryMatch && (term.isEmpty() || a.label.contains(term, true) || a.packageName.contains(term, true))
        }
        filtered.forEach { appList.addView(appRow(it)) }
        if (filtered.isEmpty()) appList.addView(TextView(this).apply {
            text = "برنامه‌ای پیدا نشد."; setTextColor(Color.LTGRAY)
            setPadding(8, 18, 8, 18)
        })
    }

    private fun appRow(app: AppEntry): View {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(12, 9, 12, 9)
            background = rounded(panel, 15)
            isClickable = true
            isFocusable = true
        }
        val icon = ImageView(this).apply {
            try { setImageDrawable(packageManager.getApplicationIcon(app.packageName)) }
            catch (_: Exception) { setImageResource(android.R.drawable.sym_def_app_icon) }
            scaleType = ImageView.ScaleType.FIT_CENTER
        }
        row.addView(icon, LinearLayout.LayoutParams(38, 38).apply { setMargins(0, 0, 12, 0) })
        val name = TextView(this).apply {
            text = app.label; textSize = 15f; setTextColor(silver); maxLines = 1
        }
        row.addView(name, LinearLayout.LayoutParams(0, -2, 1f))
        val star = TextView(this).apply {
            text = if (favorites.contains(app.packageName)) "★" else "☆"
            textSize = 22f; setTextColor(cyan); gravity = Gravity.CENTER
        }
        row.addView(star, LinearLayout.LayoutParams(38, 42))
        row.setOnClickListener {
            packageManager.getLaunchIntentForPackage(app.packageName)?.let { startActivity(it) }
        }
        star.setOnClickListener {
            toggleFavorite(app.packageName)
            renderApps()
        }
        return row.apply {
            layoutParams = LinearLayout.LayoutParams(-1, -2).apply { setMargins(0, 3, 0, 3) }
        }
    }

    private fun toggleFavorite(packageName: String) {
        if (!favorites.add(packageName)) favorites.remove(packageName)
        getSharedPreferences("arian_x", MODE_PRIVATE).edit()
            .putStringSet("favorites", favorites.toSet()).apply()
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
