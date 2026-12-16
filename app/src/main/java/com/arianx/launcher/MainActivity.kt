package com.arianx.launcher

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.RadialGradient
import android.graphics.Shader
import android.graphics.PixelFormat
import android.graphics.drawable.Drawable
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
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
import android.widget.*
import java.util.Date
import java.util.Locale

class MainActivity : Activity() {
    private val bg = Color.rgb(7, 15, 29)
    private val panel = Color.rgb(18, 35, 54)
    private val cyan = Color.rgb(93, 211, 249)
    private val silver = Color.rgb(230, 239, 248)
    private lateinit var appList: LinearLayout
    private lateinit var appPager: HorizontalScrollView
    private lateinit var pageIndicator: TextView
    private lateinit var favoritesList: LinearLayout
    private lateinit var drawer: LinearLayout
    private lateinit var searchBox: EditText
    private lateinit var clockText: TextView
    private lateinit var persianDateText: TextView
    private lateinit var gregorianDateText: TextView
    private lateinit var batteryText: TextView
    private lateinit var drawerToggle: Button
    private var remoteConfig = ArianRemoteConfig()
    private var selected = "همه"
    private var drawerOpen = true
    private var visibleAppCount = 24
    private lateinit var moreAppsButton: Button
    private val favorites = linkedSetOf<String>()
    private data class AppEntry(val label: String, val packageName: String)
    private lateinit var apps: List<AppEntry>
    private val iconCache = mutableMapOf<String, android.graphics.drawable.Drawable>()
    private val appLoader = java.util.concurrent.Executors.newSingleThreadExecutor()
    private val searchHandler = Handler(Looper.getMainLooper())
    private var searchRunnable: Runnable? = null
    private val clockHandler = Handler(Looper.getMainLooper())
    private val clockTick = object : Runnable {
        override fun run() {
            if (::clockText.isInitialized) {
                val now = Date()
                clockText.text = java.text.SimpleDateFormat("HH:mm", Locale.getDefault()).format(now)
                val locale = ULocale("fa_IR@calendar=persian")
                val fa = SimpleDateFormat("EEEE، d MMMM yyyy", locale)
                fa.calendar = Calendar.getInstance(locale)
                persianDateText.text = fa.format(now)
                gregorianDateText.text = java.text.SimpleDateFormat("dd MMM yyyy", Locale.ENGLISH).format(now)
                updateBattery()
            }
            clockHandler.postDelayed(this, 60_000)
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
        ArianWallpaperDrawable.preload(this)
        buildUi()
        RemoteConfigManager.load(this) { config ->
            remoteConfig = config
            val localPrefs = getSharedPreferences("arian_x", MODE_PRIVATE)
            if (::gregorianDateText.isInitialized) gregorianDateText.visibility = if (localPrefs.getBoolean("show_gregorian_local", config.showGregorianDate)) View.VISIBLE else View.GONE
            if (::batteryText.isInitialized) batteryText.visibility = if (localPrefs.getBoolean("show_battery_local", config.showBattery)) View.VISIBLE else View.GONE
            remoteConfig = remoteConfig.copy(favoriteLimit = localPrefs.getInt("favorite_limit_local", config.favoriteLimit))
            if (::favoritesList.isInitialized) renderApps()
        }
    }

    override fun onResume() {
        super.onResume()
        if (::clockText.isInitialized) {
            clockHandler.removeCallbacks(clockTick)
            clockHandler.post(clockTick)
        }
    }

    override fun onPause() {
        super.onPause()
        clockHandler.removeCallbacks(clockTick)
    }

    override fun onDestroy() {
        super.onDestroy()
        searchRunnable?.let(searchHandler::removeCallbacks)
        appLoader.shutdownNow()
    }

    private fun buildUi() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(12, 22, 12, 8)
            background = ArianWallpaperDrawable(this@MainActivity, 0)
        }
        val scroll = ScrollView(this).apply {
            isFillViewport = true
            isSmoothScrollingEnabled = true
            overScrollMode = View.OVER_SCROLL_NEVER
            background = ArianWallpaperDrawable(this@MainActivity, 0)
        }
        val content = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(2, 8, 2, 8)
        }
        header.addView(TextView(this).apply {
            text = "ARIAN X"; textSize = 27f
            typeface = Typeface.DEFAULT_BOLD; setTextColor(silver)
        }, LinearLayout.LayoutParams(0, -2, 1f))
        header.addView(TextView(this).apply {
            text = "آرین"; textSize = 16f
            typeface = Typeface.DEFAULT_BOLD; setTextColor(silver)
        })
        content.addView(header)
        content.addView(TextView(this).apply { text = "BLUE / SILVER  •  SMART HOME  /  NEON EDITION"; textSize = 10.5f; letterSpacing = 0.18f; setTextColor(cyan); setPadding(3, 0, 3, 12) })

        val clockCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER
            setPadding(16, 16, 16, 16); background = premiumCard(); elevation = 18f
        }
        clockText = TextView(this).apply {
            text = "--:--"; textSize = 48f; typeface = Typeface.DEFAULT_BOLD
            setTextColor(silver); gravity = Gravity.CENTER
        }
        persianDateText = TextView(this).apply {
            text = "تاریخ شمسی"; textSize = 13f
            setTextColor(cyan); gravity = Gravity.CENTER
        }
        gregorianDateText = TextView(this).apply {
            text = "Gregorian"; textSize = 10f
            setTextColor(Color.LTGRAY); gravity = Gravity.CENTER
        }
        batteryText = TextView(this).apply {
            text = "باتری --%"; textSize = 10f
            setTextColor(Color.LTGRAY); gravity = Gravity.CENTER
            setPadding(0, 3, 0, 0)
        }
        clockCard.addView(clockText); clockCard.addView(persianDateText)
        clockCard.addView(gregorianDateText); clockCard.addView(batteryText)
        content.addView(clockCard, LinearLayout.LayoutParams(-1, -2).apply { setMargins(0, 2, 0, 14) })

        // تماس و پیامک فقط در داک پایین باقی می‌مانند؛ ردیف بزرگ وسط صفحه حذف شد.
        val shortcuts = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        shortcuts.addView(actionButton("دوربین") { launchAction("android.media.action.IMAGE_CAPTURE") })
        shortcuts.addView(actionButton("تقویم") { openApp("calendar") })
        shortcuts.addView(actionButton("V2Box") { openApp("v2box") })
        shortcuts.addView(actionButton("یادداشت") { openApp("keep") })
        content.addView(shortcuts)
        val utilities = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        utilities.addView(actionButton("مرکز کنترل") { showControlCenter() })
        utilities.addView(actionButton("تنظیمات لانچر") { showLauncherSettings() })
        content.addView(utilities)

        content.addView(sectionTitle("منتخب‌ها"))
        favoritesList = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        content.addView(favoritesList)

        drawerToggle = actionButton("نمایش همه برنامه‌ها  ▾") {
            drawerOpen = !drawerOpen
            updateDrawerVisibility()
        }
        // دکمه فهرست در صفحه مستقل برنامه‌ها نمایش داده می‌شود.

        drawer = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        searchBox = EditText(this).apply {
            hint = "جست‌وجوی برنامه..."
            setHintTextColor(Color.rgb(145, 164, 183))
            setTextColor(silver); textSize = 14f; setSingleLine(true)
            setPadding(14, 2, 14, 2); background = rounded(panel, 14)
        }
        drawer.addView(searchBox, LinearLayout.LayoutParams(-1, 44).apply { setMargins(0, 6, 0, 8) })
        searchBox.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                visibleAppCount = 24
                searchRunnable?.let(searchHandler::removeCallbacks)
                searchRunnable = Runnable { renderApps() }
                searchHandler.postDelayed(searchRunnable!!, 220)
            }
            override fun afterTextChanged(s: Editable?) {}
        })
        val cats = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        listOf("همه", "گیم", "ابزار", "رسانه").forEach { c ->
            cats.addView(actionButton(c) { selected = c; visibleAppCount = 24; renderApps() })
        }
        drawer.addView(cats)
        appList = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        appPager = NestedHorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            isFillViewport = true
            overScrollMode = View.OVER_SCROLL_NEVER
            setOnScrollChangeListener { _, scrollX, _, _, _ -> updatePageIndicator(scrollX) }
        }
        appPager.addView(appList, FrameLayout.LayoutParams(-2, -2))
        drawer.addView(appPager, LinearLayout.LayoutParams(-1, 640))
        pageIndicator = TextView(this).apply {
            text = "صفحه ۱"
            textSize = 11f
            gravity = Gravity.CENTER
            setTextColor(cyan)
            setPadding(0, 4, 0, 6)
        }
        drawer.addView(pageIndicator)
        moreAppsButton = actionButton("نمایش برنامه‌های بیشتر") { visibleAppCount += 24; renderApps() }
        drawer.addView(moreAppsButton, LinearLayout.LayoutParams(-1, 42))
        scroll.addView(content)

        // Main horizontal pages: the original launcher and a visually distinct tools dashboard.
        val mainPager = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            isFillViewport = true
            isSmoothScrollingEnabled = true
            overScrollMode = View.OVER_SCROLL_NEVER
        }
        val pageStrip = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val pageWidth = (resources.displayMetrics.widthPixels / resources.displayMetrics.density).toInt() - 24
        pageStrip.addView(scroll, LinearLayout.LayoutParams(pageWidth, -1))

        val appsBody = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(12, 18, 12, 12)
            background = null
        }
        appsBody.addView(TextView(this).apply {
            text = "ARIAN X  /  APPS"; textSize = 21f
            typeface = Typeface.DEFAULT_BOLD; setTextColor(cyan)
            setPadding(4, 12, 4, 10)
        })
        appsBody.addView(TextView(this).apply {
            text = "برنامه‌های من"; textSize = 23f
            typeface = Typeface.DEFAULT_BOLD; setTextColor(silver)
            gravity = Gravity.RIGHT; setPadding(4, 4, 4, 12)
        })
        appsBody.addView(drawerToggle, LinearLayout.LayoutParams(-1, 44).apply { setMargins(0, 2, 0, 6) })
        appsBody.addView(drawer, LinearLayout.LayoutParams(-1, -2))
        val appsScroll = ScrollView(this).apply {
            isFillViewport = true
            isSmoothScrollingEnabled = true
            overScrollMode = View.OVER_SCROLL_NEVER
            background = ArianWallpaperDrawable(this@MainActivity, 1)
            addView(appsBody)
        }
        pageStrip.addView(appsScroll, LinearLayout.LayoutParams(pageWidth, -1))

        val toolsBody = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(12, 16, 12, 16)
            background = null
        }
        val toolsScroll = ScrollView(this).apply {
            isFillViewport = true
            isSmoothScrollingEnabled = true
            overScrollMode = View.OVER_SCROLL_NEVER
            background = ArianWallpaperDrawable(this@MainActivity, 2)
            addView(toolsBody)
        }
        toolsBody.addView(TextView(this).apply {
            text = "ARIAN X  /  CONTROL"; textSize = 21f
            typeface = Typeface.DEFAULT_BOLD; setTextColor(cyan)
            setPadding(4, 12, 4, 4)
        })
        toolsBody.addView(TextView(this).apply {
            text = "فضای ابزارها"; textSize = 24f
            typeface = Typeface.DEFAULT_BOLD; setTextColor(silver)
            gravity = Gravity.RIGHT; setPadding(4, 12, 4, 18)
        })
        toolsBody.addView(sectionTitle("اتصال و دسترسی"))
        val toolGrid = GridLayout(this).apply { columnCount = 2 }
        listOf("مرکز کنترل", "تنظیمات لانچر", "دوربین", "تقویم", "V2Box", "یادداشت").forEach { label ->
            val tile = actionButton(label) {
                when (label) {
                    "مرکز کنترل" -> showControlCenter()
                    "تنظیمات لانچر" -> showLauncherSettings()
                    "دوربین" -> launchAction("android.media.action.IMAGE_CAPTURE")
                    "تقویم" -> openApp("calendar")
                    "V2Box" -> openApp("v2box")
                    else -> openApp("keep")
                }
            }
            toolGrid.addView(tile, GridLayout.LayoutParams().apply {
                width = pageWidth / 2 - 30
                height = 76
                setMargins(5, 6, 5, 6)
            })
        }
        toolsBody.addView(toolGrid)
        toolsBody.addView(sectionTitle("وضعیت دستگاه"))
        toolsBody.addView(TextView(this).apply {
            text = "ساعت، تاریخ شمسی و میزان باتری در صفحه خانه نمایش داده می‌شود.\nبرای جابه‌جایی بین فضاها، صفحه را به چپ یا راست بکش."
            textSize = 14f; setTextColor(Color.LTGRAY); setPadding(8, 12, 8, 20)
        })
        pageStrip.addView(toolsScroll, LinearLayout.LayoutParams(pageWidth, -1))
        mainPager.addView(pageStrip, FrameLayout.LayoutParams(-2, -1))
        root.addView(mainPager, LinearLayout.LayoutParams(-1, 0, 1f))

        // Dock ثابت در پایین؛ به عنوان فرزند root در تمام صفحات باقی می‌ماند.
        val dock = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(7, 8, 7, 8)
            background = premiumDock()
            elevation = 22f
            clipToOutline = true
        }
        val dialIntent = Intent(Intent.ACTION_DIAL)
        val smsIntent = Intent(Intent.ACTION_SENDTO, android.net.Uri.parse("smsto:"))
        val chromeIntent = packageManager.getLaunchIntentForPackage("com.android.chrome")
            ?: Intent(Intent.ACTION_VIEW, android.net.Uri.parse("https://www.google.com"))
        val cameraIntent = Intent("android.media.action.IMAGE_CAPTURE")
        val v2boxPackage = apps.firstOrNull {
            it.packageName.contains("v2ray", true) ||
            it.packageName.contains("v2box", true) ||
            it.label.contains("V2Box", true)
        }?.packageName
        val v2boxIntent = v2boxPackage?.let { packageManager.getLaunchIntentForPackage(it) }
        listOf(
            Triple("تماس", dialIntent, null),
            Triple("پیامک", smsIntent, null),
            Triple("Chrome", chromeIntent, "com.android.chrome"),
            Triple("دوربین", cameraIntent, null),
            Triple("V2Box", v2boxIntent, v2boxPackage)
        ).forEach { (label, intent, pkg) ->
            dock.addView(dockButton(label, intent, pkg),
                LinearLayout.LayoutParams(0, 104, 1f).apply { setMargins(4, 0, 4, 0) })
        }
        root.addView(dock, LinearLayout.LayoutParams(-1, 120).apply { setMargins(0, 5, 0, 4) })

        val mainPageLabel = TextView(this).apply {
            text = "خانه  •  صفحه ۱ از ۳"; textSize = 11f
            gravity = Gravity.CENTER; setTextColor(cyan); setPadding(0, 6, 0, 4)
        }
        mainPager.setOnScrollChangeListener { _, x, _, _, _ ->
            val page = (x / mainPager.width.coerceAtLeast(1)).coerceIn(0, 2)
            mainPageLabel.text = when (page) {
                0 -> "خانه  •  صفحه ۱ از ۳"
                1 -> "برنامه‌ها  •  صفحه ۲ از ۳"
                else -> "ابزارها  •  صفحه ۳ از ۳"
            }
        }
        root.addView(mainPageLabel)
        root.addView(TextView(this).apply {
            text = "ARIAN X"; gravity = Gravity.CENTER
            setTextColor(Color.GRAY); textSize = 9f; setPadding(0, 4, 0, 0)
        })
        setContentView(root)
        mainPager.post {
            val actualWidth = mainPager.width
            for (i in 0 until pageStrip.childCount) {
                val child = pageStrip.getChildAt(i)
                child.layoutParams = child.layoutParams.apply { width = actualWidth }
            }
            pageStrip.requestLayout()
            mainPager.scrollTo(0, 0)
        }
        updateDrawerVisibility()
        renderApps()
    }

    private fun showLauncherSettings() {
        val options = arrayOf("نمایش تاریخ میلادی", "نمایش درصد باتری", "حداکثر ۸ برنامه منتخب", "حداکثر ۱۲ برنامه منتخب", "حداکثر ۲۴ برنامه منتخب")
        val checked = booleanArrayOf(
            gregorianDateText.visibility == View.VISIBLE,
            batteryText.visibility == View.VISIBLE,
            remoteConfig.favoriteLimit == 8,
            remoteConfig.favoriteLimit == 12,
            remoteConfig.favoriteLimit >= 24
        )
        AlertDialog.Builder(this).setTitle("تنظیمات ARIAN X")
            .setMultiChoiceItems(options, checked) { _, which, isChecked ->
                when (which) {
                    0 -> gregorianDateText.visibility = if (isChecked) View.VISIBLE else View.GONE
                    1 -> batteryText.visibility = if (isChecked) View.VISIBLE else View.GONE
                    2, 3, 4 -> if (isChecked) remoteConfig = remoteConfig.copy(favoriteLimit = when (which) { 2 -> 8; 3 -> 12; else -> 24 })
                }
                getSharedPreferences("arian_x", MODE_PRIVATE).edit()
                    .putBoolean("show_gregorian_local", gregorianDateText.visibility == View.VISIBLE)
                    .putBoolean("show_battery_local", batteryText.visibility == View.VISIBLE)
                    .putInt("favorite_limit_local", remoteConfig.favoriteLimit).apply()
                renderApps()
            }.setPositiveButton("بستن", null).show()
    }

    private fun showControlCenter() {
        val labels = arrayOf("وای‌فای و شبکه", "بلوتوث", "روشنایی نمایشگر", "صدا", "تنظیمات اصلی گوشی")
        val actions = arrayOf(
            android.provider.Settings.ACTION_WIFI_SETTINGS,
            android.provider.Settings.ACTION_BLUETOOTH_SETTINGS,
            android.provider.Settings.ACTION_DISPLAY_SETTINGS,
            android.provider.Settings.ACTION_SOUND_SETTINGS,
            android.provider.Settings.ACTION_SETTINGS
        )
        AlertDialog.Builder(this).setTitle("مرکز کنترل").setItems(labels) { _, which ->
            try { startActivity(Intent(actions[which])) }
            catch (_: Exception) { Toast.makeText(this, "این بخش در گوشی در دسترس نیست.", Toast.LENGTH_SHORT).show() }
        }.setNegativeButton("بستن", null).show()
    }

    private fun updateDrawerVisibility() {
        if (!::drawer.isInitialized) return
        drawer.visibility = if (drawerOpen) View.VISIBLE else View.GONE
        drawerToggle.text = if (drawerOpen) "بستن فهرست برنامه‌ها  ▴" else "نمایش همه برنامه‌ها  ▾"
        if (drawerOpen) renderApps()
    }

    private fun updateBattery() {
        val battery = registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = battery?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = battery?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
        if (level >= 0 && scale > 0) batteryText.text = "باتری ${level * 100 / scale}%"
    }

    private fun sectionTitle(value: String) = TextView(this).apply {
        text = "✦  $value"; textSize = 18f; setTextColor(silver)
        typeface = Typeface.DEFAULT_BOLD; setPadding(10, 16, 10, 10)
        background = sectionAccent(); elevation = 5f
    }

    private fun actionButton(label: String, action: () -> Unit) = Button(this).apply {
        text = label; textSize = 12.5f; setTextColor(silver); isAllCaps = false
        typeface = Typeface.DEFAULT_BOLD
        background = raisedSurface(16); setPadding(5, 0, 5, 0)
        elevation = 10f
        stateListAnimator = null
        layoutParams = LinearLayout.LayoutParams(0, 52, 1f).apply { setMargins(3, 5, 3, 6) }
        setOnClickListener { action() }
    }

    private fun renderApps() {
        if (!::appList.isInitialized) return
        val savedApps = apps.filter { favorites.contains(it.packageName) }
        val homeApps = if (savedApps.isNotEmpty()) savedApps.take(remoteConfig.favoriteLimit) else {
            val priority = listOf("camera", "chrome", "gallery", "photos", "settings", "maps", "music", "video", "files", "play")
            apps.sortedBy { app ->
                val index = priority.indexOfFirst { key ->
                    app.packageName.contains(key, true) || app.label.contains(key, true)
                }
                if (index < 0) 99 else index
            }.take(8)
        }
        renderGrid(favoritesList, homeApps, true)
        if (homeApps.isEmpty()) {
            favoritesList.addView(TextView(this).apply {
                text = "برنامه‌ای برای نمایش پیدا نشد."
                textSize = 12f; setTextColor(Color.LTGRAY); setPadding(8, 8, 8, 8)
            })
        }
        val term = searchBox.text?.toString()?.trim().orEmpty()
        val allFiltered = apps.filter { a ->
            val categoryMatch = when (selected) {
                "گیم" -> a.label.contains("game", true) || a.label.contains("بازی")
                "رسانه" -> listOf("music","video","photo","gallery","موسیقی","ویدیو","گالری").any { a.label.contains(it, true) }
                "ابزار" -> listOf("setting","file","clock","calculator","تنظیم","مدیریت","ماشین حساب").any { a.label.contains(it, true) }
                else -> true
            }
            categoryMatch && (term.isEmpty() || a.label.contains(term, true) || a.packageName.contains(term, true))
        }
        val filtered = allFiltered.take(visibleAppCount)
        renderGrid(appList, filtered, false)
        moreAppsButton.visibility = if (allFiltered.size > visibleAppCount) View.VISIBLE else View.GONE
        if (filtered.isEmpty()) appList.addView(TextView(this).apply {
            text = "برنامه‌ای پیدا نشد."; setTextColor(Color.LTGRAY); setPadding(8, 12, 8, 12)
        })
    }

    // صفحه‌بندی افقی فهرست برنامه‌ها؛ ۸ برنامه در هر صفحه
    private fun renderGrid(container: LinearLayout, items: List<AppEntry>, compact: Boolean) {
        container.removeAllViews()
        if (compact) {
            items.chunked(2).forEach { pair ->
                val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
                pair.forEach { app -> row.addView(appGridTile(app, true), LinearLayout.LayoutParams(0, 178, 1f).apply { setMargins(5, 6, 5, 6) }) }
                repeat(2 - pair.size) { row.addView(View(this), LinearLayout.LayoutParams(0, 178, 1f)) }
                container.addView(row, LinearLayout.LayoutParams(-1, -2))
            }
            return
        }
        val pageWidth = (resources.displayMetrics.widthPixels / resources.displayMetrics.density).toInt() - 28
        items.chunked(8).forEach { pageItems ->
            val page = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(2, 2, 2, 2)
            }
            pageItems.chunked(2).forEach { pair ->
                val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
                pair.forEach { app ->
                    row.addView(appGridTile(app, false), LinearLayout.LayoutParams(0, 178, 1f).apply {
                        setMargins(5, 5, 5, 5)
                    })
                }
                if (pair.size == 1) row.addView(View(this), LinearLayout.LayoutParams(0, 178, 1f))
                page.addView(row, LinearLayout.LayoutParams(-1, -2))
            }
            container.addView(page, LinearLayout.LayoutParams(pageWidth, -2))
        }
        if (::appPager.isInitialized) appPager.post {
            appPager.scrollTo(0, 0)
            updatePageIndicator(0)
        }
    }

    private fun updatePageIndicator(scrollX: Int) {
        if (!::pageIndicator.isInitialized || !::appPager.isInitialized) return
        val width = appPager.width.coerceAtLeast(1)
        val total = appList.childCount.coerceAtLeast(1)
        val current = ((scrollX + width / 2) / width + 1).coerceIn(1, total)
        pageIndicator.text = "صفحه $current از $total  •  برای دیدن صفحه بعدی به چپ بکش"
    }

    private fun appGridTile(app: AppEntry, compact: Boolean): View {
        val tile = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(5, 7, 5, 7)
            background = appTileBackground()
            elevation = 13f
            clipToOutline = true
            isClickable = true
            isFocusable = true
        }
        val top = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        top.addView(ImageView(this).apply {
            setImageDrawable(cachedIcon(app.packageName))
            scaleType = ImageView.ScaleType.FIT_CENTER
        }, LinearLayout.LayoutParams(124, 124))
        top.addView(TextView(this).apply {
            text = if (favorites.contains(app.packageName)) "★" else "☆"
            textSize = 20f; setTextColor(cyan); gravity = Gravity.CENTER
            setPadding(8, 0, 0, 0)
            setOnClickListener { toggleFavorite(app.packageName); renderApps() }
        })
        tile.addView(top, LinearLayout.LayoutParams(-1, 0, 1f))
        tile.addView(TextView(this).apply {
            text = app.label; textSize = if (compact) 11.5f else 13.5f
            setTextColor(silver); gravity = Gravity.CENTER; maxLines = 2
            ellipsize = android.text.TextUtils.TruncateAt.END
            setPadding(2, 2, 2, 0)
        }, LinearLayout.LayoutParams(-1, 0, 1f))
        tile.setOnClickListener {
            packageManager.getLaunchIntentForPackage(app.packageName)?.let { startActivity(it) }
        }
        tile.setOnLongClickListener {
            toggleFavorite(app.packageName)
            renderApps()
            Toast.makeText(this, if (favorites.contains(app.packageName)) "به منتخب‌ها اضافه شد" else "از منتخب‌ها حذف شد", Toast.LENGTH_SHORT).show()
            true
        }
        return tile
    }

    private fun renderGrid(container: GridLayout, items: List<AppEntry>) {
        container.removeAllViews()
        items.forEach { app ->
            val lp = GridLayout.LayoutParams().apply {
                width = 0
                height = 116
                columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f)
                setMargins(3, 3, 3, 3)
            }
            container.addView(appGridTile(app), lp)
        }
    }

    private fun appGridTile(app: AppEntry): View {
        val tile = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(9, 6, 8, 6)
            background = rounded(panel, 13)
            isClickable = true
            isFocusable = true
        }
        val icon = ImageView(this).apply {
            setImageDrawable(cachedIcon(app.packageName))
            scaleType = ImageView.ScaleType.FIT_CENTER
        }
        tile.addView(icon, LinearLayout.LayoutParams(84, 84))
        tile.addView(TextView(this).apply {
            text = app.label
            textSize = 12f
            setTextColor(silver)
            gravity = Gravity.CENTER_VERTICAL
            maxLines = 2
            setPadding(7, 0, 0, 0)
        }, LinearLayout.LayoutParams(0, -1, 1f))
        tile.addView(TextView(this).apply {
            text = if (favorites.contains(app.packageName)) "★" else "☆"
            textSize = 17f
            setTextColor(cyan)
            gravity = Gravity.CENTER
            setOnClickListener { toggleFavorite(app.packageName); renderApps() }
        }, LinearLayout.LayoutParams(24, -1))
        tile.setOnClickListener {
            packageManager.getLaunchIntentForPackage(app.packageName)?.let { startActivity(it) }
        }
        tile.setOnLongClickListener {
            toggleFavorite(app.packageName)
            renderApps()
            true
        }
        return tile
    }

    private fun cachedIcon(packageName: String): android.graphics.drawable.Drawable {
        return iconCache.getOrPut(packageName) {
            try { packageManager.getApplicationIcon(packageName) }
            catch (_: Exception) { getDrawable(android.R.drawable.sym_def_app_icon)!! }
        }
    }

    private fun loadAppsInBackground() {
        appLoader.execute {
            val query = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            val loaded = packageManager.queryIntentActivities(query, PackageManager.MATCH_ALL)
                .map { AppEntry(it.loadLabel(packageManager).toString(), it.activityInfo.packageName) }
                .distinctBy { it.packageName }
                .sortedBy { it.label.lowercase() }
            runOnUiThread {
                apps = loaded
                renderApps()
            }
        }
    }

    private fun toggleFavorite(packageName: String) {
        if (!favorites.add(packageName)) favorites.remove(packageName)
        getSharedPreferences("arian_x", MODE_PRIVATE).edit().putStringSet("favorites", favorites.toSet()).apply()
    }

    private fun dockButton(label: String, intent: Intent?, packageName: String? = null): View {
        val tile = FrameLayout(this).apply {
            background = dockTileSurface()
            elevation = 15f
            clipToOutline = true
            contentDescription = label
            isClickable = true
            isFocusable = true
        }
        val icon = ImageView(this).apply {
            scaleType = ImageView.ScaleType.FIT_CENTER
            val drawable = try {
                when {
                    !packageName.isNullOrBlank() -> packageManager.getApplicationIcon(packageName)
                    intent != null -> packageManager.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)?.loadIcon(packageManager)
                    else -> null
                }
            } catch (_: Exception) { null }
            setImageDrawable(drawable ?: getDrawable(android.R.drawable.sym_def_app_icon))
            setPadding(2, 2, 2, 2)
            contentDescription = label
        }
        tile.addView(icon, FrameLayout.LayoutParams(-1, -1, Gravity.CENTER).apply {
            setMargins(4, 4, 4, 4)
        })
        tile.setOnClickListener {
            if (intent == null) {
                Toast.makeText(this, "$label نصب نیست یا در دسترس نیست.", Toast.LENGTH_SHORT).show()
            } else {
                try { startActivity(intent) }
                catch (_: Exception) { Toast.makeText(this, "باز کردن $label ممکن نشد.", Toast.LENGTH_SHORT).show() }
            }
        }
        return tile
    }

    private fun premiumDock() = GradientDrawable(
        GradientDrawable.Orientation.TL_BR,
        intArrayOf(Color.rgb(113, 150, 182), Color.rgb(31, 62, 94), Color.rgb(4, 13, 27))
    ).apply {
        cornerRadius = 30f
        setStroke(2, Color.rgb(117, 220, 255))
    }

    private fun dockTileSurface() = GradientDrawable(
        GradientDrawable.Orientation.TL_BR,
        intArrayOf(Color.rgb(98, 137, 170), Color.rgb(24, 52, 80), Color.rgb(3, 10, 22))
    ).apply {
        cornerRadius = 24f
        setStroke(2, Color.rgb(105, 199, 245))
    }

    private fun premiumCard() = GradientDrawable(GradientDrawable.Orientation.TL_BR,
        intArrayOf(Color.rgb(139, 179, 209), Color.rgb(45, 92, 135), Color.rgb(5, 20, 42))).apply {
        cornerRadius = 30f; setStroke(3, Color.rgb(117, 224, 255)); setDither(true)
    }

    private fun appTileBackground() = GradientDrawable(GradientDrawable.Orientation.TL_BR,
        intArrayOf(Color.rgb(122, 161, 194), Color.rgb(38, 82, 124), Color.rgb(4, 17, 36))).apply {
        cornerRadius = 25f; setStroke(2, Color.rgb(91, 211, 255)); setDither(true)
    }

    private fun sectionAccent() = GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, intArrayOf(Color.TRANSPARENT, Color.rgb(28, 53, 76), Color.TRANSPARENT)).apply { cornerRadius = 12f }

    private fun raisedSurface(radius: Int): StateListDrawable {
        val states = StateListDrawable()
        val pressed = GradientDrawable(GradientDrawable.Orientation.TL_BR,
            intArrayOf(Color.rgb(74, 132, 166), Color.rgb(27, 58, 86))).apply {
            cornerRadius = radius.toFloat(); setStroke(2, cyan)
        }
        val normal = GradientDrawable(GradientDrawable.Orientation.TL_BR,
            intArrayOf(Color.rgb(94, 132, 166), Color.rgb(29, 61, 91), Color.rgb(5, 17, 33))).apply {
            cornerRadius = radius.toFloat(); setStroke(2, Color.rgb(94, 190, 235))
        }
        states.addState(intArrayOf(android.R.attr.state_pressed), pressed)
        states.addState(intArrayOf(), normal)
        return states
    }

    private fun rounded(color: Int, radius: Int) = GradientDrawable().apply {
        setColor(color); cornerRadius = radius.toFloat(); setStroke(1, Color.rgb(48, 76, 99))
    }

    private fun launchAction(action: String) {
        try { startActivity(Intent(action)) } catch (_: Exception) {
            Toast.makeText(this, "دسترسی دوربین در دسترس نیست.", Toast.LENGTH_SHORT).show()
        }
    }

    private fun openApp(keyword: String) {
        val app = apps.firstOrNull { it.label.contains(keyword, true) || it.packageName.contains(keyword, true) }
        if (app == null) {
            Toast.makeText(this, "این برنامه نصب نیست.", Toast.LENGTH_SHORT).show()
            return
        }
        packageManager.getLaunchIntentForPackage(app.packageName)?.let(::startActivity)
    }
}




/** Lets the app drawer keep its own horizontal paging without trapping swipes at its edges. */
private class NestedHorizontalScrollView(context: android.content.Context) : HorizontalScrollView(context) {
    private var downX = 0f
    private var downY = 0f

    override fun onInterceptTouchEvent(ev: android.view.MotionEvent): Boolean {
        when (ev.actionMasked) {
            android.view.MotionEvent.ACTION_DOWN -> {
                downX = ev.x
                downY = ev.y
                parent?.requestDisallowInterceptTouchEvent(true)
            }
            android.view.MotionEvent.ACTION_MOVE -> {
                val dx = ev.x - downX
                val dy = ev.y - downY
                if (kotlin.math.abs(dx) > kotlin.math.abs(dy)) {
                    val direction = if (dx > 0) -1 else 1
                    parent?.requestDisallowInterceptTouchEvent(canScrollHorizontally(direction))
                } else {
                    parent?.requestDisallowInterceptTouchEvent(false)
                }
            }
            android.view.MotionEvent.ACTION_UP, android.view.MotionEvent.ACTION_CANCEL -> {
                parent?.requestDisallowInterceptTouchEvent(false)
            }
        }
        return super.onInterceptTouchEvent(ev)
    }
}

/** Cached photographic wallpaper with a lightweight dark glass overlay. */
private class ArianWallpaperDrawable(context: android.content.Context, private val variant: Int) : Drawable() {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG or Paint.DITHER_FLAG)
    private val bitmap: Bitmap = cachedWallpaper ?: preload(context)

    override fun draw(canvas: Canvas) {
        val b = bounds
        if (b.width() <= 0 || b.height() <= 0 || bitmap.width <= 0 || bitmap.height <= 0) return
        // Preserve the wallpaper aspect ratio and crop to fill instead of stretching it.
        val scale = maxOf(b.width().toFloat() / bitmap.width, b.height().toFloat() / bitmap.height)
        val drawWidth = bitmap.width * scale
        val drawHeight = bitmap.height * scale
        val left = b.left + (b.width() - drawWidth) / 2f
        val top = b.top + (b.height() - drawHeight) / 2f
        val save = canvas.save()
        canvas.clipRect(b)
        canvas.drawBitmap(bitmap, null, RectF(left, top, left + drawWidth, top + drawHeight), paint)
        canvas.restoreToCount(save)
        paint.shader = null
        paint.color = when (variant) {
            1 -> 0x65081A2C.toInt()
            2 -> 0x70061426.toInt()
            else -> 0x52061426.toInt()
        }
        canvas.drawRect(b, paint)
        paint.shader = android.graphics.LinearGradient(
            0f, 0f, 0f, b.height().toFloat(),
            intArrayOf(0x2213BFFF.toInt(), 0x080B2440, 0x55030B18.toInt()),
            null, Shader.TileMode.CLAMP
        )
        canvas.drawRect(b, paint)
        paint.shader = null
        paint.color = 0xFFFFFFFF.toInt()
    }

    override fun setAlpha(alpha: Int) { paint.alpha = alpha }
    override fun setColorFilter(colorFilter: android.graphics.ColorFilter?) { paint.colorFilter = colorFilter }
    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.OPAQUE

    companion object {
        @Volatile private var cachedWallpaper: Bitmap? = null

        fun preload(context: android.content.Context): Bitmap {
            cachedWallpaper?.let { return it }
            synchronized(this) {
                cachedWallpaper?.let { return it }
                // Never let an optional wallpaper asset prevent the launcher from opening.
                val safeBitmap = runCatching {
                    context.assets.open("arian_wallpaper.jpg.b64").bufferedReader().use { it.readText().trim() }
                        .let { encoded ->
                            val bytes = Base64.decode(encoded, Base64.DEFAULT)
                            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                        }
                }.getOrNull()
                val bitmap = safeBitmap ?: createFallbackWallpaper()
                cachedWallpaper = bitmap
                return bitmap
            }
        }

        private fun createFallbackWallpaper(): Bitmap {
            val width = 512
            val height = 1024
            val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            val p = Paint(Paint.ANTI_ALIAS_FLAG)
            p.shader = android.graphics.LinearGradient(
                0f, 0f, width.toFloat(), height.toFloat(),
                intArrayOf(0xFF142C43.toInt(), 0xFF0A1B30.toInt(), 0xFF050C19.toInt()),
                null, Shader.TileMode.CLAMP
            )
            canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), p)
            p.shader = null

            // Soft moon glow and sparse stars add depth without heavy image decoding.
            p.shader = RadialGradient(365f, 190f, 150f,
                intArrayOf(0x443DD4FF, 0x113DD4FF, 0x003DD4FF.toInt()),
                null, Shader.TileMode.CLAMP)
            canvas.drawCircle(365f, 190f, 150f, p)
            p.shader = null
            p.color = 0xFFE2F4FF.toInt()
            canvas.drawCircle(365f, 190f, 34f, p)

            p.color = 0x88BDEBFF.toInt()
            val stars = arrayOf(
                48f to 90f, 112f to 165f, 220f to 75f, 300f to 110f,
                455f to 85f, 65f to 310f, 175f to 260f, 425f to 330f,
                275f to 390f, 490f to 245f, 130f to 430f
            )
            stars.forEachIndexed { index, point ->
                canvas.drawCircle(point.first, point.second, if (index % 3 == 0) 2.4f else 1.4f, p)
            }

            val far = Path().apply {
                moveTo(0f, 600f); lineTo(105f, 390f); lineTo(190f, 520f)
                lineTo(300f, 345f); lineTo(512f, 610f); lineTo(512f, 1024f)
                lineTo(0f, 1024f); close()
            }
            p.color = 0xFF142A40.toInt()
            canvas.drawPath(far, p)

            val near = Path().apply {
                moveTo(0f, 720f); lineTo(115f, 555f); lineTo(225f, 700f)
                lineTo(365f, 500f); lineTo(512f, 680f); lineTo(512f, 1024f)
                lineTo(0f, 1024f); close()
            }
            p.shader = android.graphics.LinearGradient(0f, 520f, 0f, 1024f,
                intArrayOf(0xFF0C2035.toInt(), 0xFF06101F.toInt()), null, Shader.TileMode.CLAMP)
            canvas.drawPath(near, p)
            p.shader = null

            // Subtle cyan horizon to echo the ARIAN X blue/silver interface.
            p.color = 0x553CCFFF
            p.strokeWidth = 2f
            canvas.drawLine(0f, 740f, width.toFloat(), 740f, p)
            return bitmap
        }
    }
}
