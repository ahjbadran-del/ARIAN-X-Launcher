package com.arianx.launcher

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.graphics.Color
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
            background = ArianTextureDrawable(0)
        }
        val scroll = ScrollView(this).apply { isFillViewport = true; isSmoothScrollingEnabled = true; overScrollMode = View.OVER_SCROLL_NEVER }
        val content = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(2, 8, 2, 8)
        }
        header.addView(TextView(this).apply {
            text = "ARIAN X"; textSize = 22f
            typeface = Typeface.DEFAULT_BOLD; setTextColor(silver)
        }, LinearLayout.LayoutParams(0, -2, 1f))
        header.addView(TextView(this).apply {
            text = "آرین"; textSize = 16f
            typeface = Typeface.DEFAULT_BOLD; setTextColor(silver)
        })
        content.addView(header)
        content.addView(TextView(this).apply { text = "BLUE / SILVER  •  SMART HOME"; textSize = 10f; letterSpacing = 0.16f; setTextColor(cyan); setPadding(3, 0, 3, 10) })

        val clockCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER
            setPadding(14, 14, 14, 14); background = premiumCard(); elevation = 12f
        }
        clockText = TextView(this).apply {
            text = "--:--"; textSize = 42f; typeface = Typeface.DEFAULT_BOLD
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
        content.addView(clockCard, LinearLayout.LayoutParams(-1, -2).apply { setMargins(0, 2, 0, 12) })

        val contactShortcuts = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        contactShortcuts.addView(actionButton("تماس تلفنی  ☎") {
            try { startActivity(Intent(Intent.ACTION_DIAL)) } catch (_: Exception) {
                Toast.makeText(this@MainActivity, "شماره‌گیر در دسترس نیست.", Toast.LENGTH_SHORT).show()
            }
        })
        contactShortcuts.addView(actionButton("پیامک  ✉") {
            try { startActivity(Intent(Intent.ACTION_SENDTO, android.net.Uri.parse("smsto:"))) } catch (_: Exception) {
                Toast.makeText(this@MainActivity, "برنامه پیامک در دسترس نیست.", Toast.LENGTH_SHORT).show()
            }
        })
        content.addView(contactShortcuts)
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
        appPager = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            isFillViewport = true
            overScrollMode = View.OVER_SCROLL_NEVER
            setOnScrollChangeListener { _, scrollX, _, _, _ -> updatePageIndicator(scrollX) }
        }
        appPager.addView(appList, FrameLayout.LayoutParams(-2, -2))
        drawer.addView(appPager, LinearLayout.LayoutParams(-1, 448))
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
            background = ArianTextureDrawable(1)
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
            addView(appsBody)
        }
        pageStrip.addView(appsScroll, LinearLayout.LayoutParams(pageWidth, -1))

        val toolsBody = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(12, 16, 12, 16)
            background = ArianTextureDrawable(2)
        }
        val toolsScroll = ScrollView(this).apply {
            isFillViewport = true
            isSmoothScrollingEnabled = true
            overScrollMode = View.OVER_SCROLL_NEVER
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
                LinearLayout.LayoutParams(0, 76, 1f).apply { setMargins(4, 0, 4, 0) })
        }
        root.addView(dock, LinearLayout.LayoutParams(-1, 94).apply { setMargins(0, 5, 0, 4) })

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
        text = value; textSize = 17f; setTextColor(silver)
        typeface = Typeface.DEFAULT_BOLD; setPadding(4, 16, 4, 8)
        background = sectionAccent()
    }

    private fun actionButton(label: String, action: () -> Unit) = Button(this).apply {
        text = label; textSize = 11.5f; setTextColor(silver); isAllCaps = false
        typeface = Typeface.DEFAULT_BOLD
        background = raisedSurface(14); setPadding(4, 0, 4, 0)
        elevation = 7f
        stateListAnimator = null
        layoutParams = LinearLayout.LayoutParams(0, 46, 1f).apply { setMargins(3, 4, 3, 5) }
        setOnClickListener { action() }
    }

    private fun renderApps() {
        if (!::appList.isInitialized) return
        renderGrid(favoritesList, apps.filter { favorites.contains(it.packageName) }.take(remoteConfig.favoriteLimit), true)
        if (favorites.none { pkg -> apps.any { it.packageName == pkg } }) {
            favoritesList.addView(TextView(this).apply {
                text = "از فهرست برنامه‌ها ستاره بزن تا اینجا اضافه شود."
                textSize = 11f; setTextColor(Color.LTGRAY); setPadding(4, 2, 4, 4)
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
                pair.forEach { app -> row.addView(appGridTile(app, true), LinearLayout.LayoutParams(0, 128, 1f).apply { setMargins(5, 5, 5, 5) }) }
                if (pair.size == 1) row.addView(View(this), LinearLayout.LayoutParams(0, 108, 1f))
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
                    row.addView(appGridTile(app, false), LinearLayout.LayoutParams(0, 132, 1f).apply {
                        setMargins(5, 5, 5, 5)
                    })
                }
                if (pair.size == 1) row.addView(View(this), LinearLayout.LayoutParams(0, 112, 1f))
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
            setPadding(8, 8, 8, 8)
            background = appTileBackground()
            elevation = 9f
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
        }, LinearLayout.LayoutParams(if (compact) 58 else 76, if (compact) 58 else 76))
        top.addView(TextView(this).apply {
            text = if (favorites.contains(app.packageName)) "★" else "☆"
            textSize = 20f; setTextColor(cyan); gravity = Gravity.CENTER
            setPadding(8, 0, 0, 0)
            setOnClickListener { toggleFavorite(app.packageName); renderApps() }
        })
        tile.addView(top, LinearLayout.LayoutParams(-1, 0, 1f))
        tile.addView(TextView(this).apply {
            text = app.label; textSize = if (compact) 11f else 12f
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
                height = 76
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
        tile.addView(icon, LinearLayout.LayoutParams(30, 30))
        tile.addView(TextView(this).apply {
            text = app.label
            textSize = 11f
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
            setPadding(5, 5, 5, 5)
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
        cornerRadius = 27f; setStroke(2, Color.rgb(117, 224, 255)); setDither(true)
    }

    private fun appTileBackground() = GradientDrawable(GradientDrawable.Orientation.TL_BR,
        intArrayOf(Color.rgb(122, 161, 194), Color.rgb(38, 82, 124), Color.rgb(4, 17, 36))).apply {
        cornerRadius = 23f; setStroke(2, Color.rgb(116, 218, 255)); setDither(true)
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


/** Procedural cyber-metal texture: deep gradient, hex mesh, neon bloom and scanning streaks. */
private class ArianTextureDrawable(private val variant: Int) : Drawable() {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG)
    private val density get() = 1f
    override fun draw(canvas: Canvas) {
        val b = bounds
        val w = b.width().toFloat()
        val h = b.height().toFloat()
        if (w <= 0f || h <= 0f) return
        val colors = when (variant) {
            1 -> intArrayOf(Color.rgb(3, 11, 25), Color.rgb(13, 39, 65), Color.rgb(3, 12, 27))
            2 -> intArrayOf(Color.rgb(2, 9, 22), Color.rgb(10, 34, 60), Color.rgb(2, 9, 22))
            else -> intArrayOf(Color.rgb(2, 8, 20), Color.rgb(11, 30, 52), Color.rgb(2, 8, 20))
        }
        paint.shader = android.graphics.LinearGradient(0f, 0f, w, h, colors, null, Shader.TileMode.CLAMP)
        canvas.drawRect(b, paint)
        paint.shader = null

        // Soft blue light pools in opposing corners.
        val glowRadius = maxOf(w, h) * 0.62f
        val glowCenters = if (variant == 2) listOf(0.82f to 0.18f, 0.12f to 0.78f) else listOf(0.12f to 0.16f, 0.88f to 0.82f)
        glowCenters.forEachIndexed { index, p ->
            paint.shader = RadialGradient(w * p.first, h * p.second, glowRadius,
                intArrayOf(if (index == 0) 0x4430BFFF else 0x33207EFF, 0x0020A0FF),
                null, Shader.TileMode.CLAMP)
            canvas.drawRect(b, paint)
        }
        paint.shader = null

        // Fine diagonal brushed-metal grain.
        paint.color = 0x183D9CCB
        paint.strokeWidth = 0.7f
        var x = -h
        while (x < w + h) {
            canvas.drawLine(x, 0f, x + h * 0.58f, h, paint)
            x += 17f
        }

        // Repeating hexagonal microtexture, brighter near the edges.
        val radius = 13f
        val stepX = radius * 1.72f
        val stepY = radius * 1.5f
        var row = 0
        var y = 8f
        while (y < h) {
            var hx = if (row % 2 == 0) 8f else 8f + stepX / 2f
            while (hx < w) {
                val edgeFactor = minOf(hx / w, 1f - hx / w, y / h, 1f - y / h)
                paint.color = if (edgeFactor < 0.13f) 0x2858BCEB else 0x123C8CB8
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = 0.8f
                val path = Path()
                for (i in 0..5) {
                    val angle = Math.PI / 3.0 * i - Math.PI / 6.0
                    val px = hx + (radius * 0.62f * kotlin.math.cos(angle)).toFloat()
                    val py = y + (radius * 0.62f * kotlin.math.sin(angle)).toFloat()
                    if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
                }
                path.close()
                canvas.drawPath(path, paint)
                hx += stepX
            }
            row++
            y += stepY
        }
        paint.style = Paint.Style.FILL

        // Neon scanning rails and tiny light particles.
        paint.shader = android.graphics.LinearGradient(0f, h * 0.22f, w, h * 0.22f,
            intArrayOf(0x0038CFFF.toInt(), 0x8838CFFF.toInt(), 0x0038CFFF.toInt()), null, Shader.TileMode.CLAMP)
        paint.strokeWidth = 1.4f
        canvas.drawLine(0f, h * 0.22f, w, h * 0.22f, paint)
        canvas.drawLine(0f, h * 0.78f, w, h * 0.78f, paint)
        paint.shader = null
        val seed = (variant + 1) * 17
        for (i in 0 until 26) {
            val px = ((i * 73 + seed * 19) % 997) / 997f * w
            val py = ((i * 137 + seed * 31) % 991) / 991f * h
            paint.color = if (i % 4 == 0) 0xAA70DFFF.toInt() else 0x4775CFFF
            canvas.drawCircle(px, py, if (i % 4 == 0) 1.8f else 1.0f, paint)
        }
        // Inner metallic edge.
        paint.color = 0x285BC7F2
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 1f
        canvas.drawRect(1f, 1f, w - 1f, h - 1f, paint)
        paint.style = Paint.Style.FILL
    }
    override fun setAlpha(alpha: Int) { paint.alpha = alpha }
    override fun setColorFilter(colorFilter: android.graphics.ColorFilter?) { paint.colorFilter = colorFilter }
    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.OPAQUE
}
