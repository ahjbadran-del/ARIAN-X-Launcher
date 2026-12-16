package com.arianx.launcher

import android.app.Activity
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.icu.text.SimpleDateFormat
import android.icu.util.Calendar
import android.icu.util.ULocale
import android.os.BatteryManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.animation.DecelerateInterpolator
import android.widget.*
import java.util.Date
import java.util.Locale

class MainActivity : Activity() {
    private val bg = Color.rgb(12, 22, 36)
    private val panel = Color.rgb(23, 39, 58)
    private val cyan = Color.rgb(104, 204, 241)
    private val silver = Color.rgb(218, 228, 238)
    private lateinit var appList: LinearLayout
    private lateinit var favoritesList: LinearLayout
    private lateinit var searchBox: EditText
    private lateinit var clockText: TextView
    private lateinit var persianDateText: TextView
    private lateinit var gregorianDateText: TextView
    private lateinit var batteryText: TextView
    private var selected = "همه"
    private val favorites = linkedSetOf<String>()
    private data class AppEntry(val label: String, val packageName: String)
    private lateinit var apps: List<AppEntry>
    private val clockHandler = Handler(Looper.getMainLooper())
    private val clockTick = object : Runnable {
        override fun run() {
            if (::clockText.isInitialized) {
                val now = Date()
                clockText.text = java.text.SimpleDateFormat("HH:mm", Locale.getDefault()).format(now)
                val persianLocale = ULocale("fa_IR@calendar=persian")
                val faFormat = SimpleDateFormat("EEEE، d MMMM yyyy", persianLocale)
                faFormat.calendar = Calendar.getInstance(persianLocale)
                persianDateText.text = faFormat.format(now)
                gregorianDateText.text = java.text.SimpleDateFormat("dd MMMM yyyy", Locale.ENGLISH).format(now)
                updateBattery()
            }
            clockHandler.postDelayed(this, 30_000)
        }
    }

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

    override fun onResume() {
        super.onResume()
        if (::clockText.isInitialized) clockHandler.post(clockTick)
    }

    override fun onPause() {
        super.onPause()
        clockHandler.removeCallbacks(clockTick)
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
            setPadding(5, 5, 5, 12)
        }
        content.addView(subtitle)

        val clockCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(14, 14, 14, 14)
            background = rounded(panel, 20)
        }
        clockText = TextView(this).apply {
            text = "--:--"; textSize = 42f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(silver); gravity = Gravity.CENTER
        }
        persianDateText = TextView(this).apply {
            text = "تاریخ شمسی"; textSize = 14f
            setTextColor(cyan); gravity = Gravity.CENTER
            setPadding(0, 3, 0, 0)
        }
        gregorianDateText = TextView(this).apply {
            text = "Gregorian date"; textSize = 11f
            setTextColor(Color.LTGRAY); gravity = Gravity.CENTER
            setPadding(0, 3, 0, 0)
        }
        batteryText = TextView(this).apply {
            text = "باتری: --%"; textSize = 11f
            setTextColor(silver); gravity = Gravity.CENTER
            setPadding(0, 7, 0, 0)
        }
        clockCard.addView(clockText)
        clockCard.addView(persianDateText)
        clockCard.addView(gregorianDateText)
        clockCard.addView(batteryText)
        content.addView(clockCard, LinearLayout.LayoutParams(-1, -2).apply {
            setMargins(0, 4, 0, 10)
        })
        clockHandler.post(clockTick)

        val quickRow1 = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        quickRow1.addView(actionButton("دوربین") { launchAction("android.media.action.IMAGE_CAPTURE") })
        quickRow1.addView(actionButton("تنظیمات") { startActivity(Intent(android.provider.Settings.ACTION_SETTINGS)) })
        quickRow1.addView(actionButton("تقویم") { openApp("calendar") })
        content.addView(quickRow1)

        val quickRow2 = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        quickRow2.addView(actionButton("V2Box") { openApp("v2box") })
        quickRow2.addView(actionButton("یادداشت") { openApp("keep") })
        quickRow2.addView(View(this), LinearLayout.LayoutParams(0, 1, 1f))
        content.addView(quickRow2)

        content.addView(sectionTitle("برنامه‌های منتخب"))
        favoritesList = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        content.addView(favoritesList)

        content.addView(sectionTitle("برنامه‌های من"))
        searchBox = EditText(this).apply {
            hint = "جست‌وجوی برنامه..."
            setHintTextColor(Color.rgb(145, 164, 183))
            setTextColor(silver); textSize = 14f; setSingleLine(true)
            setPadding(16, 4, 16, 4); background = rounded(panel, 16)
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

    private fun updateBattery() {
        val battery = registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = battery?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = battery?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
        if (level >= 0 && scale > 0) {
            val percent = (level * 100) / scale
            batteryText.text = "باتری دستگاه: $percent%"
        }
    }

    private fun sectionTitle(value: String) = TextView(this).apply {
        text = value; textSize = 18f
        setTextColor(silver); typeface = Typeface.DEFAULT_BOLD
        setPadding(4, 16, 4, 10)
    }

    private fun animateEntrance(view: View, delay: Long) {
        view.alpha = 0f; view.translationY = 14f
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
        renderGrid(favoritesList, apps.filter { favorites.contains(it.packageName) })
        if (favorites.none { pkg -> apps.any { it.packageName == pkg } }) {
            favoritesList.addView(TextView(this).apply {
                text = "برای افزودن برنامه، ستاره کنار آن را بزن."
                textSize = 12f; setTextColor(Color.LTGRAY); setPadding(8, 4, 8, 8)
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
        renderGrid(appList, filtered)
        if (filtered.isEmpty()) appList.addView(TextView(this).apply {
            text = "برنامه‌ای پیدا نشد."; setTextColor(Color.LTGRAY); setPadding(8, 18, 8, 18)
        })
    }

    private fun renderGrid(container: LinearLayout, items: List<AppEntry>) {
        container.removeAllViews()
        var line: LinearLayout? = null
        items.forEachIndexed { index, app ->
            if (index % 4 == 0) {
                line = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
                container.addView(line)
            }
            line?.addView(appTile(app), LinearLayout.LayoutParams(0, 104, 1f).apply {
                setMargins(3, 3, 3, 3)
            })
        }
        val remainder = items.size % 4
        if (remainder != 0 && line != null) {
            repeat(4 - remainder) {
                line?.addView(View(this), LinearLayout.LayoutParams(0, 1, 1f))
            }
        }
    }

    private fun appTile(app: AppEntry): View {
        val tile = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(4, 8, 4, 6)
            background = rounded(panel, 16)
            isClickable = true; isFocusable = true
        }
        val icon = ImageView(this).apply {
            try { setImageDrawable(packageManager.getApplicationIcon(app.packageName)) }
            catch (_: Exception) { setImageResource(android.R.drawable.sym_def_app_icon) }
            scaleType = ImageView.ScaleType.FIT_CENTER
        }
        tile.addView(icon, LinearLayout.LayoutParams(42, 42))
        val label = TextView(this).apply {
            text = app.label; textSize = 10f; setTextColor(silver)
            gravity = Gravity.CENTER; maxLines = 2
            setPadding(2, 5, 2, 0)
        }
        tile.addView(label, LinearLayout.LayoutParams(-1, -2))
        val star = TextView(this).apply {
            text = if (favorites.contains(app.packageName)) "★" else "☆"
            textSize = 14f; setTextColor(cyan); gravity = Gravity.CENTER
        }
        tile.addView(star, LinearLayout.LayoutParams(-1, 20))
        tile.setOnClickListener {
            packageManager.getLaunchIntentForPackage(app.packageName)?.let { startActivity(it) }
        }
        star.setOnClickListener {
            toggleFavorite(app.packageName)
            renderApps()
        }
        return tile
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
        val app = apps.firstOrNull {
            it.label.contains(keyword, true) || it.packageName.contains(keyword, true)
        }
        if (app == null) {
            Toast.makeText(this, "این برنامه نصب نیست.", Toast.LENGTH_SHORT).show()
            return
        }
        packageManager.getLaunchIntentForPackage(app.packageName)?.let(::startActivity)
    }
}
