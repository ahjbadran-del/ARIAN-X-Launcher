package com.arianx.launcher

import android.app.Activity
import android.app.ActivityManager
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
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Environment
import android.os.StatFs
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
    private lateinit var networkStatusText: TextView
    private lateinit var memoryStatusText: TextView
    private lateinit var storageStatusText: TextView
    private lateinit var drawerToggle: Button
    private lateinit var categoryBar: LinearLayout
    private var remoteConfig = ArianRemoteConfig()
    private var selected = "همه"
    private var drawerOpen = true
    private var visibleAppCount = 32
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
                refreshSystemTelemetry()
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
            setPadding(10, 14, 10, 7)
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
        header.addView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(TextView(this@MainActivity).apply {
                text = "ARIAN X"; textSize = 30f; letterSpacing = 0.08f
                typeface = Typeface.create("sans-serif-black", Typeface.NORMAL)
                setTextColor(silver)
                setShadowLayer(14f, 0f, 0f, 0xAA39CFFF.toInt())
            })
            addView(TextView(this@MainActivity).apply {
                text = "N E X U S   /   SMART INTERFACE"; textSize = 9.5f
                letterSpacing = 0.17f; setTextColor(cyan)
            })
        }, LinearLayout.LayoutParams(0, -2, 1f))
        header.addView(TextView(this).apply {
            text = "آرین  ✦"; textSize = 17f
            typeface = Typeface.DEFAULT_BOLD; setTextColor(silver)
            setPadding(12, 8, 4, 8)
        })
        content.addView(header)
        content.addView(TextView(this).apply {
            text = "BLUE / TITANIUM   •   PERSONAL COMMAND SYSTEM"
            textSize = 9.5f; letterSpacing = 0.13f; setTextColor(cyan)
            setPadding(3, 0, 3, 10)
        })

        val clockCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER
            setPadding(16, 13, 16, 13); background = premiumCard(); elevation = 20f
            clipToOutline = true
        }
        clockText = TextView(this).apply {
            text = "--:--"; textSize = 54f; typeface = Typeface.create("sans-serif-black", Typeface.NORMAL)
            setTextColor(silver); gravity = Gravity.CENTER
            setShadowLayer(16f, 0f, 0f, 0xAA36CFFF.toInt())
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
        clockCard.addView(TextView(this).apply {
            text = "LOCAL TIME  /  SYSTEM STATUS"
            textSize = 8.5f; letterSpacing = 0.18f; setTextColor(0xFFB7EFFF.toInt())
            gravity = Gravity.CENTER
        })
        clockCard.addView(clockText)
        val dateRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER
            addView(persianDateText)
            addView(TextView(this@MainActivity).apply {
                text = "  •  "; textSize = 12f; setTextColor(0xFF6ACDF2.toInt())
            })
            addView(gregorianDateText)
        }
        clockCard.addView(dateRow)
        clockCard.addView(batteryText)
        content.addView(clockCard, LinearLayout.LayoutParams(-1, -2).apply { setMargins(0, 3, 0, 12) })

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
        content.addView(buildTelemetryRow(), LinearLayout.LayoutParams(-1, -2).apply {
            setMargins(0, 5, 0, 4)
        })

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
                visibleAppCount = 32
                searchRunnable?.let(searchHandler::removeCallbacks)
                searchRunnable = Runnable { renderApps() }
                searchHandler.postDelayed(searchRunnable!!, 220)
            }
            override fun afterTextChanged(s: Editable?) {}
        })
        categoryBar = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        listOf("همه", "گیم", "ابزار", "رسانه").forEach { c ->
            categoryBar.addView(categoryChip(c), LinearLayout.LayoutParams(0, 44, 1f).apply {
                setMargins(3, 3, 3, 5)
            })
        }
        drawer.addView(categoryBar)
        appList = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        appPager = NestedHorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            isFillViewport = true
            isSmoothScrollingEnabled = true
            overScrollMode = View.OVER_SCROLL_NEVER
            setOnScrollChangeListener { _, scrollX, _, _, _ -> updatePageIndicator(scrollX) }
            setOnTouchListener { _, event ->
                if (event.action == android.view.MotionEvent.ACTION_UP ||
                    event.action == android.view.MotionEvent.ACTION_CANCEL) {
                    post {
                        val pageWidth = width.coerceAtLeast(1)
                        val page = ((scrollX + pageWidth / 2f) / pageWidth).toInt()
                            .coerceIn(0, (appList.childCount - 1).coerceAtLeast(0))
                        smoothScrollTo(page * pageWidth, 0)
                    }
                }
                false
            }
        }
        appPager.addView(appList, FrameLayout.LayoutParams(-2, -2))
        drawer.addView(appPager, LinearLayout.LayoutParams(-1, -2))
        pageIndicator = TextView(this).apply {
            text = "صفحه ۱"
            textSize = 11f
            gravity = Gravity.CENTER
            setTextColor(cyan)
            setPadding(0, 4, 0, 6)
        }
        drawer.addView(pageIndicator)
        moreAppsButton = actionButton("نمایش برنامه‌های بیشتر") { visibleAppCount += 32; renderApps() }
        drawer.addView(moreAppsButton, LinearLayout.LayoutParams(-1, 42))
        scroll.addView(content)

        // Main horizontal pages: the original launcher and a visually distinct tools dashboard.
        val mainPager = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            isFillViewport = true
            isSmoothScrollingEnabled = true
            overScrollMode = View.OVER_SCROLL_NEVER
            // هر حرکت افقی در پایان روی یک صفحه کامل می‌ایستد؛ نیم‌صفحه دیده نمی‌شود.
            setOnTouchListener { view, event ->
                if (event.action == android.view.MotionEvent.ACTION_UP ||
                    event.action == android.view.MotionEvent.ACTION_CANCEL) {
                    post {
                        val pageWidth = width.coerceAtLeast(1)
                        val page = ((scrollX + pageWidth / 2f) / pageWidth).toInt().coerceIn(0, 2)
                        smoothScrollTo(page * pageWidth, 0)
                    }
                }
                false
            }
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
        toolsBody.addView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(16, 18, 16, 18)
            background = dashboardHero()
            elevation = 18f
            addView(TextView(this@MainActivity).apply {
                text = "ARIAN X   /   NEXUS CONTROL"
                textSize = 10f; letterSpacing = 0.15f; setTextColor(cyan)
            })
            addView(TextView(this@MainActivity).apply {
                text = "مرکز فرماندهی"; textSize = 27f
                typeface = Typeface.create("sans-serif-black", Typeface.NORMAL)
                setTextColor(silver); gravity = Gravity.RIGHT
                setPadding(0, 10, 0, 4)
            })
            addView(TextView(this@MainActivity).apply {
                text = "دسترسی سریع به ابزارها و تنظیمات دستگاه"
                textSize = 12f; setTextColor(0xFFB9D8EA.toInt())
                gravity = Gravity.RIGHT
            })
        }, LinearLayout.LayoutParams(-1, -2).apply { setMargins(0, 6, 0, 16) })
        toolsBody.addView(sectionTitle("اتصال و دسترسی"))
        val toolGrid = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val toolItems = listOf(
            Triple("control", "مرکز کنترل", "شبکه، صدا و نمایشگر"),
            Triple("settings", "تنظیمات لانچر", "شخصی‌سازی محیط"),
            Triple("camera", "دوربین", "ثبت تصویر"),
            Triple("calendar", "تقویم", "برنامه روزانه"),
            Triple("shield", "V2Box", "اتصال امن"),
            Triple("notes", "یادداشت", "یادداشت‌های سریع")
        )
        toolItems.chunked(2).forEach { pair ->
            val toolRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            pair.forEach { (glyph, label, subtitle) ->
                val action: () -> Unit = {
                    when (label) {
                        "مرکز کنترل" -> showControlCenter()
                        "تنظیمات لانچر" -> showLauncherSettings()
                        "دوربین" -> launchAction("android.media.action.IMAGE_CAPTURE")
                        "تقویم" -> openApp("calendar")
                        "V2Box" -> openApp("v2box")
                        else -> openApp("keep")
                    }
                }
                toolRow.addView(dashboardTile(glyph, label, subtitle, action),
                    LinearLayout.LayoutParams(0, 244, 1f).apply {
                        setMargins(6, 6, 6, 6)
                    })
            }
            if (pair.size == 1) toolRow.addView(View(this),
                LinearLayout.LayoutParams(0, 220, 1f).apply { setMargins(6, 6, 6, 6) })
            toolGrid.addView(toolRow, LinearLayout.LayoutParams(-1, -2))
        }
        toolsBody.addView(toolGrid)
        toolsBody.addView(sectionTitle("وضعیت دستگاه"))
        toolsBody.addView(LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(14, 15, 14, 15)
            background = glassPanel(20)
            addView(LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.VERTICAL
                addView(TextView(this@MainActivity).apply {
                    text = "SYSTEM ONLINE"; textSize = 9f; letterSpacing = 0.12f
                    setTextColor(cyan)
                })
                addView(TextView(this@MainActivity).apply {
                    text = "همه بخش‌ها آماده استفاده هستند"
                    textSize = 12f; setTextColor(silver); setPadding(0, 5, 0, 0)
                })
            }, LinearLayout.LayoutParams(0, -2, 1f))
            TextView(this@MainActivity).apply {
                text = "●"; textSize = 22f; setTextColor(0xFF65E6C1.toInt())
                setShadowLayer(12f, 0f, 0f, 0xFF65E6C1.toInt())
            }
        }, LinearLayout.LayoutParams(-1, -2).apply { setMargins(0, 8, 0, 10) })
        toolsBody.addView(TextView(this).apply {
            text = "NEXUS NAVIGATION  •  خانه / برنامه‌ها / ابزارها"
            textSize = 9f; letterSpacing = 0.08f
            setTextColor(0xFF91B7D0.toInt())
            gravity = Gravity.CENTER; setPadding(8, 16, 8, 18)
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
                LinearLayout.LayoutParams(0, 116, 1f).apply { setMargins(4, 0, 4, 0) })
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
        val labels = arrayOf("وای‌فای و شبکه", "بلوتوث", "روشنایی نمایشگر", "صدا", "باتری و مصرف انرژی", "تنظیمات اصلی گوشی")
        val actions = arrayOf(
            android.provider.Settings.ACTION_WIFI_SETTINGS,
            android.provider.Settings.ACTION_BLUETOOTH_SETTINGS,
            android.provider.Settings.ACTION_DISPLAY_SETTINGS,
            android.provider.Settings.ACTION_SOUND_SETTINGS,
            android.provider.Settings.ACTION_BATTERY_SAVER_SETTINGS,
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

    private fun buildTelemetryRow(): View {
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        fun metric(icon: String, title: String, value: TextView): View = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(5, 6, 5, 6)
            background = glassPanel(15)
            addView(TextView(this@MainActivity).apply {
                text = icon; textSize = 21f; gravity = Gravity.CENTER
                setTextColor(cyan)
            })
            addView(TextView(this@MainActivity).apply {
                text = title; textSize = 9f; letterSpacing = 0.08f
                setTextColor(0xFF9BC8E0.toInt()); gravity = Gravity.CENTER
            })
            addView(value)
        }
        networkStatusText = TextView(this).apply {
            text = "در حال بررسی"; textSize = 11f; setTextColor(silver); gravity = Gravity.CENTER
            maxLines = 1
        }
        memoryStatusText = TextView(this).apply {
            text = "--"; textSize = 12f; setTextColor(silver); gravity = Gravity.CENTER
        }
        storageStatusText = TextView(this).apply {
            text = "--"; textSize = 10f; setTextColor(silver); gravity = Gravity.CENTER
        }
        row.addView(metric("◉", "شبکه", networkStatusText), LinearLayout.LayoutParams(0, 188, 1f).apply { setMargins(3, 2, 3, 2) })
        row.addView(metric("▤", "حافظه RAM", memoryStatusText), LinearLayout.LayoutParams(0, 148, 1f).apply { setMargins(3, 2, 3, 2) })
        row.addView(metric("▣", "فضای ذخیره", storageStatusText), LinearLayout.LayoutParams(0, 148, 1f).apply { setMargins(3, 2, 3, 2) })
        refreshSystemTelemetry()
        return row
    }

    private fun refreshSystemTelemetry() {
        if (!::networkStatusText.isInitialized) return
        val connectivity = getSystemService(CONNECTIVITY_SERVICE) as? ConnectivityManager
        val capabilities = connectivity?.activeNetwork?.let { connectivity.getNetworkCapabilities(it) }
        networkStatusText.text = when {
            capabilities == null -> "آفلاین"
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "داده همراه"
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet"
            else -> "متصل"
        }
        val manager = getSystemService(ACTIVITY_SERVICE) as? ActivityManager
        val memory = ActivityManager.MemoryInfo()
        manager?.getMemoryInfo(memory)
        val usedRam = if (memory.totalMem > 0) ((memory.totalMem - memory.availMem) * 100 / memory.totalMem).toInt() else -1
        memoryStatusText.text = if (usedRam >= 0) "${usedRam}٪ مصرف" else "--"
        try {
            val stat = StatFs(Environment.getDataDirectory().path)
            val total = stat.totalBytes.toDouble()
            val free = stat.availableBytes.toDouble()
            val used = if (total > 0) ((total - free) * 100 / total).toInt() else -1
            storageStatusText.text = if (used >= 0) "${used}٪ مصرف" else "--"
        } catch (_: Exception) { storageStatusText.text = "--" }
    }

    private fun categoryChip(value: String) = Button(this).apply {
        text = value; textSize = 11.5f; setTextColor(silver); isAllCaps = false
        typeface = Typeface.DEFAULT_BOLD
        background = if (selected == value) premiumTileSurface() else glassButton(14)
        stateListAnimator = null
        setPadding(4, 0, 4, 0)
        setOnClickListener {
            selected = value
            visibleAppCount = 32
            renderApps()
        }
    }

    private fun sectionTitle(value: String) = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(5, 14, 5, 8)
        addView(View(this@MainActivity).apply {
            background = GradientDrawable().apply {
                setColor(cyan); cornerRadius = 4f
            }
        }, LinearLayout.LayoutParams(3, 22).apply { setMargins(0, 0, 9, 0) })
        addView(TextView(this@MainActivity).apply {
            text = value.uppercase(); textSize = 14f; letterSpacing = 0.04f
            setTextColor(silver); typeface = Typeface.DEFAULT_BOLD
        }, LinearLayout.LayoutParams(0, -2, 1f))
        addView(TextView(this@MainActivity).apply {
            text = "✦"; textSize = 16f; setTextColor(cyan)
        })
    }

    private fun actionButton(label: String, action: () -> Unit) = Button(this).apply {
        text = label; textSize = 12.5f; setTextColor(silver); isAllCaps = false
        typeface = Typeface.DEFAULT_BOLD
        background = glassButton(16); setPadding(5, 0, 5, 0)
        elevation = 8f
        stateListAnimator = null
        layoutParams = LinearLayout.LayoutParams(0, 48, 1f).apply { setMargins(3, 4, 3, 5) }
        setOnClickListener { action() }
    }

    private fun dashboardTile(glyph: String, label: String, subtitle: String, action: () -> Unit): View {
        val tile = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(10, 10, 10, 10)
            background = premiumTileSurface()
            elevation = 20f
            isClickable = true
            isFocusable = true
            clipToOutline = true
        }
        val accent = View(this).apply {
            background = GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
                intArrayOf(0x0038DFFF, 0xFF65DFFF.toInt(), 0x0038DFFF)).apply { cornerRadius = 4f }
        }
        tile.addView(accent, LinearLayout.LayoutParams(-1, 3).apply { setMargins(10, 0, 10, 7) })
        val iconPlate = FrameLayout(this).apply {
            background = iconHaloSurface()
            elevation = 12f
            clipToOutline = true
        }
        iconPlate.addView(ImageView(this).apply {
            setImageDrawable(NexusGlyphDrawable(glyph))
            scaleType = ImageView.ScaleType.FIT_CENTER
            contentDescription = label
        }, FrameLayout.LayoutParams(70, 70, Gravity.CENTER))
        tile.addView(iconPlate, LinearLayout.LayoutParams(92, 92).apply {
            setMargins(0, 0, 0, 9)
        })
        tile.addView(TextView(this).apply {
            text = label; textSize = 16f; typeface = Typeface.create("sans-serif-bold", Typeface.NORMAL)
            setTextColor(silver); gravity = Gravity.CENTER; maxLines = 2
            setShadowLayer(8f, 0f, 1f, 0x8838CFFF.toInt())
        })
        tile.addView(TextView(this).apply {
            text = subtitle; textSize = 11.5f; setTextColor(0xFFBFE8F8.toInt())
            gravity = Gravity.CENTER; maxLines = 2; setPadding(0, 4, 0, 0)
        })
        tile.setOnTouchListener { view, event ->
            when (event.actionMasked) {
                android.view.MotionEvent.ACTION_DOWN -> view.animate().scaleX(0.965f).scaleY(0.965f).alpha(0.92f).setDuration(90).start()
                android.view.MotionEvent.ACTION_UP, android.view.MotionEvent.ACTION_CANCEL -> view.animate().scaleX(1f).scaleY(1f).alpha(1f).setDuration(160).start()
            }
            false
        }
        tile.setOnClickListener { it.performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY); action() }
        return tile
    }

    private fun iconHaloSurface(): Drawable {
        val outer = GradientDrawable(GradientDrawable.Orientation.TL_BR,
            intArrayOf(0xFF9CEEFF.toInt(), 0xFF2479A8.toInt(), 0xFF07172C.toInt())).apply {
            cornerRadius = 24f
            setStroke(2, 0xFF83E8FF.toInt())
        }
        val inner = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(0xCC174A70.toInt(), 0xEE06182C.toInt())).apply { cornerRadius = 21f }
        return android.graphics.drawable.LayerDrawable(arrayOf(outer, inner)).apply {
            setLayerInset(1, 3, 3, 3, 3)
        }
    }

    private fun premiumTileSurface(): Drawable {
        val edge = GradientDrawable(GradientDrawable.Orientation.TL_BR,
            intArrayOf(0xFFE0FAFF.toInt(), 0xFF4A9CC5.toInt(), 0xFF0A2540.toInt())).apply {
            cornerRadius = 25f
            setStroke(2, 0xFF9BEAFF.toInt())
        }
        val glass = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(0xDD5797BD.toInt(), 0xCC1D4B70.toInt(), 0xF0051428.toInt())).apply {
            cornerRadius = 22f
            setStroke(1, 0x667CE6FF)
        }
        val sheen = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(0x447FF0FF, 0x0038CFFF, 0x0038CFFF)).apply { cornerRadius = 22f }
        return android.graphics.drawable.LayerDrawable(arrayOf(edge, glass, sheen)).apply {
            setLayerInset(1, 3, 3, 3, 3)
            setLayerInset(2, 5, 5, 5, 5)
        }
    }

    private fun glassButton(radius: Int) = GradientDrawable(
        GradientDrawable.Orientation.TOP_BOTTOM,
        intArrayOf(0xCC6CAFD3.toInt(), 0xCC1B4D72.toInt(), 0xF0061B31.toInt())
    ).apply {
        cornerRadius = radius.toFloat()
        setStroke(1, 0xFF83E4FF.toInt())
    }

    private fun glassPanel(radius: Int) = GradientDrawable(
        GradientDrawable.Orientation.TL_BR,
        intArrayOf(0xDD285A80.toInt(), 0xEE102C49.toInt(), 0xF006172B.toInt())
    ).apply {
        cornerRadius = radius.toFloat()
        setStroke(1, 0x9979DFFF.toInt())
    }

    private fun dashboardHero(): Drawable {
        val edge = GradientDrawable(GradientDrawable.Orientation.TL_BR,
            intArrayOf(0xFFE0FAFF.toInt(), 0xFF3B8EBB.toInt(), 0xFF06182D.toInt())).apply {
            cornerRadius = 28f
            setStroke(2, 0xFF9BEAFF.toInt())
        }
        val glass = GradientDrawable(GradientDrawable.Orientation.TL_BR,
            intArrayOf(0xE94E91B9.toInt(), 0xD91B4B70.toInt(), 0xF0051428.toInt())).apply {
            cornerRadius = 25f
        }
        val sheen = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(0x557CEBFF, 0x0038CFFF, 0x0038CFFF)).apply { cornerRadius = 25f }
        return android.graphics.drawable.LayerDrawable(arrayOf(edge, glass, sheen)).apply {
            setLayerInset(1, 3, 3, 3, 3)
            setLayerInset(2, 5, 5, 5, 5)
        }
    }

    private fun renderApps() {
        if (!::appList.isInitialized) return
        if (::categoryBar.isInitialized) {
            for (i in 0 until categoryBar.childCount) {
                val chip = categoryBar.getChildAt(i) as? Button ?: continue
                chip.background = if (chip.text.toString() == selected) premiumTileSurface() else glassButton(14)
                chip.alpha = if (chip.text.toString() == selected) 1f else 0.78f
            }
        }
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

    // صفحه‌بندی افقی فهرست برنامه‌ها؛ ۱۶ برنامه در هر صفحه
    private fun renderGrid(container: LinearLayout, items: List<AppEntry>, compact: Boolean) {
        val previousPage = if (!compact && ::appPager.isInitialized) {
            (appPager.scrollX / appPager.width.coerceAtLeast(1)).coerceAtLeast(0)
        } else 0
        container.removeAllViews()
        if (compact) {
            items.chunked(2).forEach { pair ->
                val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
                pair.forEach { app -> row.addView(appGridTile(app, true), LinearLayout.LayoutParams(0, 104, 1f).apply { setMargins(4, 5, 4, 5) }) }
                repeat(2 - pair.size) { row.addView(View(this), LinearLayout.LayoutParams(0, 104, 1f)) }
                container.addView(row, LinearLayout.LayoutParams(-1, -2))
            }
            return
        }
        val screenWidthDp = (resources.displayMetrics.widthPixels / resources.displayMetrics.density).toInt()
        val pageWidth = appPager.width.takeIf { it > 0 } ?: (screenWidthDp - 48).coerceAtLeast(240)
        items.chunked(16).forEach { pageItems ->
            val page = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(2, 2, 2, 2)
            }
            pageItems.chunked(2).forEach { pair ->
                val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
                pair.forEach { app ->
                    row.addView(appGridTile(app, false), LinearLayout.LayoutParams(0, 140, 1f).apply {
                        setMargins(4, 4, 4, 4)
                    })
                }
                if (pair.size == 1) row.addView(View(this), LinearLayout.LayoutParams(0, 126, 1f))
                page.addView(row, LinearLayout.LayoutParams(-1, -2))
            }
            container.addView(page, LinearLayout.LayoutParams(pageWidth, -2))
        }
        if (::appPager.isInitialized) appPager.post {
            val viewport = appPager.width.coerceAtLeast(1)
            for (index in 0 until appList.childCount) {
                val page = appList.getChildAt(index)
                if (page.layoutParams.width != viewport) {
                    page.layoutParams = page.layoutParams.apply { width = viewport }
                }
            }
            appList.requestLayout()
            val targetPage = previousPage.coerceIn(0, (appList.childCount - 1).coerceAtLeast(0))
            appPager.scrollTo(targetPage * viewport, 0)
            updatePageIndicator(appPager.scrollX)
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
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(12, 9, 10, 9)
            background = appTileBackground()
            elevation = 13f
            clipToOutline = true
            isClickable = true
            isFocusable = true
        }
        tile.addView(ImageView(this).apply {
            setImageDrawable(cachedIcon(app.packageName))
            scaleType = ImageView.ScaleType.FIT_CENTER
            background = rounded(0x552A7199, 18)
            setPadding(5, 5, 5, 5)
            elevation = 9f
        }, LinearLayout.LayoutParams(if (compact) 74 else 86, if (compact) 74 else 86))
        tile.addView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL
            addView(TextView(this@MainActivity).apply {
                text = app.label; textSize = if (compact) 12f else 13.5f
                setTextColor(silver); typeface = Typeface.DEFAULT_BOLD
                maxLines = 2
                ellipsize = android.text.TextUtils.TruncateAt.END
            })
            addView(TextView(this@MainActivity).apply {
                text = if (favorites.contains(app.packageName)) "FAVORITE" else "APP"
                textSize = 7.5f; letterSpacing = 0.13f
                setTextColor(0xFF75D9F7.toInt())
                setPadding(0, 3, 0, 0)
            })
        }, LinearLayout.LayoutParams(0, -1, 1f).apply { setMargins(9, 0, 2, 0) })
        tile.addView(TextView(this).apply {
            text = if (favorites.contains(app.packageName)) "★" else "☆"
            textSize = 19f; setTextColor(cyan); gravity = Gravity.CENTER
            setPadding(3, 0, 0, 0)
            setOnClickListener { toggleFavorite(app.packageName); renderApps() }
        }, LinearLayout.LayoutParams(24, -1))
        tile.setOnClickListener {
            it.performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY)
            packageManager.getLaunchIntentForPackage(app.packageName)?.let { startActivity(it) }
        }
        tile.setOnLongClickListener {
            showAppActions(app)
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

    private fun showAppActions(app: AppEntry) {
        val isFavorite = favorites.contains(app.packageName)
        val options = arrayOf(
            "باز کردن برنامه",
            if (isFavorite) "حذف از منتخب‌ها" else "افزودن به منتخب‌ها",
            "اطلاعات و مجوزهای برنامه"
        )
        AlertDialog.Builder(this).setTitle(app.label).setItems(options) { _, which ->
            when (which) {
                0 -> packageManager.getLaunchIntentForPackage(app.packageName)?.let { startActivity(it) }
                1 -> {
                    toggleFavorite(app.packageName)
                    renderApps()
                    Toast.makeText(this, if (favorites.contains(app.packageName)) "به منتخب‌ها اضافه شد" else "از منتخب‌ها حذف شد", Toast.LENGTH_SHORT).show()
                }
                2 -> try {
                    startActivity(Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        android.net.Uri.parse("package:${app.packageName}")))
                } catch (_: Exception) {
                    Toast.makeText(this, "اطلاعات برنامه در دسترس نیست.", Toast.LENGTH_SHORT).show()
                }
            }
        }.setNegativeButton("بستن", null).show()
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

    private fun dockTileSurface(): Drawable {
        val frame = GradientDrawable(GradientDrawable.Orientation.TL_BR,
            intArrayOf(0xFFB7EDFF.toInt(), 0xFF2878A8.toInt(), 0xFF041426.toInt())).apply {
            cornerRadius = 24f
            setStroke(2, 0xFF8CEBFF.toInt())
        }
        val inset = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(0xCC193B5A.toInt(), 0xEE030B19.toInt())).apply {
            cornerRadius = 21f
        }
        return android.graphics.drawable.LayerDrawable(arrayOf(frame, inset)).apply {
            setLayerInset(1, 3, 3, 3, 3)
        }
    }

    private fun premiumCard(): Drawable {
        val outer = GradientDrawable(GradientDrawable.Orientation.TL_BR,
            intArrayOf(0xFFE4FAFF.toInt(), 0xFF398BB8.toInt(), 0xFF06172C.toInt())).apply {
            cornerRadius = 31f
            setStroke(2, 0xFF9BEAFF.toInt())
        }
        val glass = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(0xC978B7DD.toInt(), 0xA936648A.toInt(), 0xF006162C.toInt())).apply {
            cornerRadius = 28f
            setStroke(1, 0x667CE6FF)
        }
        val sheen = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(0x447FF0FF, 0x0038CFFF, 0x0038CFFF)).apply { cornerRadius = 28f }
        return android.graphics.drawable.LayerDrawable(arrayOf(outer, glass, sheen)).apply {
            setLayerInset(1, 3, 3, 3, 3)
            setLayerInset(2, 5, 5, 5, 5)
        }
    }

    private fun appTileBackground(): Drawable {
        val frame = GradientDrawable(GradientDrawable.Orientation.TL_BR,
            intArrayOf(0xFFE3FAFF.toInt(), 0xFF42A5D2.toInt(), 0xFF0A2845.toInt())).apply {
            cornerRadius = 27f
            setStroke(2, 0xFF9AEAFF.toInt())
        }
        val glass = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(0xD95D9FC4.toInt(), 0xD9235276.toInt(), 0xF006172D.toInt())).apply {
            cornerRadius = 24f
            setStroke(1, 0x6679DFFF)
        }
        val sheen = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(0x337CEBFF, 0x0038CFFF, 0x0038CFFF)).apply { cornerRadius = 24f }
        return android.graphics.drawable.LayerDrawable(arrayOf(frame, glass, sheen)).apply {
            setLayerInset(1, 3, 3, 3, 3)
            setLayerInset(2, 5, 5, 5, 5)
        }
    }

    private fun sectionAccent() = GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, intArrayOf(Color.TRANSPARENT, Color.rgb(28, 53, 76), Color.TRANSPARENT)).apply { cornerRadius = 12f }

    private fun raisedSurface(radius: Int): StateListDrawable {
        val states = StateListDrawable()
        val pressed = GradientDrawable(GradientDrawable.Orientation.TL_BR,
            intArrayOf(Color.rgb(74, 132, 166), Color.rgb(27, 58, 86))).apply {
            cornerRadius = radius.toFloat(); setStroke(2, cyan)
        }
        val normal = GradientDrawable(GradientDrawable.Orientation.TL_BR,
            intArrayOf(0xFF8FDDF8.toInt(), 0xFF315F83.toInt(), 0xFF07172C.toInt())).apply {
            cornerRadius = radius.toFloat(); setStroke(2, Color.rgb(112, 221, 255))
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




/** Layered titanium-glass material with reflective bevels and subtle brushed grain. */
private class NexusGlassDrawable(
    private val radius: Float,
    private val tone: Int
) : Drawable() {
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG)
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND }
    override fun draw(canvas: Canvas) {
        val b = bounds
        if (b.width() <= 0 || b.height() <= 0) return
        val r = RectF(b.left.toFloat(), b.top.toFloat(), b.right.toFloat(), b.bottom.toFloat())
        val inner = RectF(r.left + 2f, r.top + 2f, r.right - 2f, r.bottom - 2f)
        val save = canvas.save()
        canvas.clipPath(Path().apply { addRoundRect(inner, radius, radius, Path.Direction.CW) })
        val colors = when (tone) {
            2 -> intArrayOf(0xFF285A7D.toInt(), 0xFF153653.toInt(), 0xFF06172B.toInt())
            3 -> intArrayOf(0xFF579FC5.toInt(), 0xFF19496D.toInt(), 0xFF06172B.toInt())
            else -> intArrayOf(0xFF68B4D8.toInt(), 0xFF17466A.toInt(), 0xFF06172B.toInt())
        }
        fill.shader = android.graphics.LinearGradient(r.left, r.top, r.right * 0.72f, r.bottom, colors, null, Shader.TileMode.CLAMP)
        canvas.drawRoundRect(inner, radius, radius, fill)
        fill.shader = android.graphics.LinearGradient(0f, r.top, 0f, r.top + r.height() * 0.6f,
            intArrayOf(0x557CEBFF, 0x1B6DDCFF, 0x00000000), null, Shader.TileMode.CLAMP)
        canvas.drawRoundRect(inner, radius, radius, fill)
        fill.shader = RadialGradient(r.left + r.width() * 0.18f, r.top + r.height() * 0.12f, r.width() * 0.78f,
            intArrayOf(0x335CE5FF, 0x1028BFEF, 0x00000000), null, Shader.TileMode.CLAMP)
        canvas.drawRoundRect(inner, radius, radius, fill)
        fill.shader = null
        line.strokeWidth = 0.7f; line.color = 0x167BE8FF
        var x = r.left - r.height()
        while (x < r.right + r.height()) { canvas.drawLine(x, r.top, x + r.height() * 0.62f, r.bottom, line); x += 17f }
        line.strokeWidth = 1.2f; line.color = 0x997DEBFF.toInt()
        canvas.drawRoundRect(inner, radius, radius, line)
        line.strokeWidth = 1.8f; line.color = 0xAA65DFFF.toInt()
        canvas.drawRoundRect(r, radius + 1f, radius + 1f, line)
        line.strokeWidth = 1.2f; line.color = 0x77E3FAFF.toInt()
        canvas.drawLine(r.left + radius, r.top + 4f, r.right - radius, r.top + 4f, line)
        canvas.restoreToCount(save)
    }
    override fun setAlpha(alpha: Int) { fill.alpha = alpha; line.alpha = alpha }
    override fun setColorFilter(colorFilter: android.graphics.ColorFilter?) { fill.colorFilter = colorFilter; line.colorFilter = colorFilter }
    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
}

/** Crisp custom vector glyphs for the Nexus command-center tiles. */
private class NexusGlyphDrawable(private val kind: String) : Drawable() {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG).apply {
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }

    override fun draw(canvas: Canvas) {
        val b = bounds
        if (b.width() <= 0 || b.height() <= 0) return
        val save = canvas.save()
        canvas.translate(b.left.toFloat(), b.top.toFloat())
        canvas.scale(b.width() / 100f, b.height() / 100f)

        paint.style = Paint.Style.FILL
        paint.shader = RadialGradient(38f, 28f, 86f,
            intArrayOf(0xFF4A9BC4.toInt(), 0xFF123957.toInt(), 0xFF06172B.toInt()),
            null, Shader.TileMode.CLAMP)
        canvas.drawRoundRect(RectF(5f, 5f, 95f, 95f), 25f, 25f, paint)
        paint.shader = null
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 3.2f
        paint.color = 0xFF70E5FF.toInt()
        canvas.drawRoundRect(RectF(5f, 5f, 95f, 95f), 25f, 25f, paint)
        paint.strokeWidth = 1.6f
        paint.color = 0x997DEBFF.toInt()
        canvas.drawRoundRect(RectF(10f, 10f, 90f, 90f), 21f, 21f, paint)

        paint.strokeWidth = 6f
        paint.color = 0xFFE5F8FF.toInt()
        when (kind) {
            "control" -> {
                listOf(30f, 50f, 70f).forEachIndexed { index, y ->
                    canvas.drawLine(23f, y, 77f, y, paint)
                    val x = listOf(42f, 61f, 35f)[index]
                    paint.style = Paint.Style.FILL
                    paint.color = 0xFF55DFFF.toInt()
                    canvas.drawCircle(x, y, 7f, paint)
                    paint.style = Paint.Style.STROKE
                    paint.color = 0xFFE5F8FF.toInt()
                }
            }
            "settings" -> {
                canvas.drawCircle(50f, 50f, 20f, paint)
                canvas.drawCircle(50f, 50f, 7f, paint)
                for (i in 0 until 8) {
                    val angle = Math.toRadians(i * 45.0)
                    val x1 = 50f + kotlin.math.cos(angle).toFloat() * 25f
                    val y1 = 50f + kotlin.math.sin(angle).toFloat() * 25f
                    val x2 = 50f + kotlin.math.cos(angle).toFloat() * 36f
                    val y2 = 50f + kotlin.math.sin(angle).toFloat() * 36f
                    canvas.drawLine(x1, y1, x2, y2, paint)
                }
            }
            "camera" -> {
                canvas.drawRoundRect(RectF(18f, 30f, 82f, 76f), 10f, 10f, paint)
                canvas.drawRoundRect(RectF(31f, 23f, 48f, 33f), 4f, 4f, paint)
                canvas.drawCircle(51f, 53f, 15f, paint)
                paint.style = Paint.Style.FILL
                paint.color = 0xFF55DFFF.toInt()
                canvas.drawCircle(51f, 53f, 8f, paint)
            }
            "calendar" -> {
                canvas.drawRoundRect(RectF(20f, 20f, 80f, 81f), 8f, 8f, paint)
                canvas.drawLine(20f, 38f, 80f, 38f, paint)
                canvas.drawLine(35f, 14f, 35f, 29f, paint)
                canvas.drawLine(65f, 14f, 65f, 29f, paint)
                paint.strokeWidth = 4f
                for (x in listOf(35f, 50f, 65f)) for (y in listOf(51f, 65f)) {
                    paint.style = Paint.Style.FILL
                    paint.color = 0xFF65DFFF.toInt()
                    canvas.drawCircle(x, y, 3.2f, paint)
                    paint.color = 0xFFE5F8FF.toInt()
                }
            }
            "shield" -> {
                val shield = Path().apply {
                    moveTo(50f, 14f); lineTo(80f, 25f); lineTo(77f, 58f)
                    cubicTo(73f, 74f, 61f, 83f, 50f, 88f)
                    cubicTo(39f, 83f, 27f, 74f, 23f, 58f)
                    lineTo(20f, 25f); close()
                }
                canvas.drawPath(shield, paint)
                canvas.drawLine(35f, 50f, 46f, 62f, paint)
                canvas.drawLine(46f, 62f, 68f, 38f, paint)
            }
            "notes" -> {
                val page = Path().apply {
                    moveTo(27f, 16f); lineTo(63f, 16f); lineTo(77f, 30f)
                    lineTo(77f, 83f); lineTo(27f, 83f); close()
                }
                canvas.drawPath(page, paint)
                canvas.drawLine(63f, 17f, 63f, 31f, paint)
                canvas.drawLine(63f, 31f, 77f, 31f, paint)
                canvas.drawLine(38f, 46f, 66f, 46f, paint)
                canvas.drawLine(38f, 59f, 66f, 59f, paint)
                canvas.drawLine(38f, 72f, 58f, 72f, paint)
            }
        }
        canvas.restoreToCount(save)
    }

    override fun setAlpha(alpha: Int) { paint.alpha = alpha }
    override fun setColorFilter(colorFilter: android.graphics.ColorFilter?) { paint.colorFilter = colorFilter }
    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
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
                // Draw a crisp high-resolution wallpaper locally: no network, no decoding stutter.
                val bitmap = createPremiumWallpaper()
                cachedWallpaper = bitmap
                return bitmap
            }
        }

        private fun createPremiumWallpaper(): Bitmap {
            val width = 900
            val height = 2000
            val bitmap = Bitmap.createBitmap(1080, 2400, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            canvas.scale(1.2f, 1.2f)
            val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG or Paint.FILTER_BITMAP_FLAG)

            // Deep-space base with a soft blue horizon.
            p.shader = android.graphics.LinearGradient(0f, 0f, 0f, height.toFloat(),
                intArrayOf(0xFF020916.toInt(), 0xFF08213C.toInt(), 0xFF07172C.toInt(), 0xFF020813.toInt()),
                floatArrayOf(0f, 0.38f, 0.72f, 1f), Shader.TileMode.CLAMP)
            canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), p)
            p.shader = null

            // Planet halo and glassy ring.
            p.shader = RadialGradient(650f, 260f, 270f,
                intArrayOf(0xFFBDEEFF.toInt(), 0xFF287EB9.toInt(), 0x6635BFFF, 0x0035BFFF),
                null, Shader.TileMode.CLAMP)
            canvas.drawCircle(650f, 260f, 270f, p)
            p.shader = null
            p.color = 0xFFB7E9FF.toInt()
            canvas.drawCircle(650f, 260f, 142f, p)
            p.shader = RadialGradient(610f, 220f, 155f,
                intArrayOf(0xFFDAF6FF.toInt(), 0xFF4A9ACB.toInt(), 0xFF12385C.toInt()),
                null, Shader.TileMode.CLAMP)
            canvas.drawCircle(650f, 260f, 140f, p)
            p.shader = null
            p.style = Paint.Style.STROKE
            p.strokeWidth = 9f
            p.color = 0x8879DFFF.toInt()
            canvas.drawOval(RectF(455f, 225f, 850f, 355f), p)
            p.style = Paint.Style.FILL

            // Aurora ribbons.
            p.style = Paint.Style.STROKE
            p.strokeCap = Paint.Cap.ROUND
            p.strokeWidth = 34f
            p.shader = android.graphics.LinearGradient(0f, 360f, width.toFloat(), 620f,
                intArrayOf(0x0037D8FF, 0x6637D8FF, 0x223A82FF, 0x0037D8FF),
                null, Shader.TileMode.CLAMP)
            val aurora = Path().apply {
                moveTo(-40f, 470f); cubicTo(190f, 270f, 330f, 610f, 590f, 390f)
                cubicTo(710f, 300f, 790f, 440f, 960f, 340f)
            }
            canvas.drawPath(aurora, p)
            p.shader = null
            p.strokeWidth = 11f
            p.color = 0x5538CFFF
            canvas.drawPath(aurora, p)
            p.style = Paint.Style.FILL

            // Stars: deterministic placement keeps the wallpaper stable between launches.
            for (i in 0 until 240) {
                val x = ((i * 197 + 31) % width).toFloat()
                val y = ((i * 313 + 47) % 1060).toFloat()
                val radius = if (i % 13 == 0) 3.2f else if (i % 4 == 0) 2f else 1.15f
                p.color = if (i % 5 == 0) 0xCCBDEBFF.toInt() else 0x7787CFFF
                canvas.drawCircle(x, y, radius, p)
            }

            // Distant mountain silhouettes.
            fun ridge(points: FloatArray, color: Int) {
                val path = Path().apply {
                    moveTo(0f, points[0])
                    var i = 1
                    while (i + 1 < points.size) {
                        lineTo(points[i], points[i + 1])
                        i += 2
                    }
                    lineTo(width.toFloat(), height.toFloat())
                    lineTo(0f, height.toFloat())
                    close()
                }
                p.color = color
                canvas.drawPath(path, p)
            }
            ridge(floatArrayOf(690f, 0f, 500f, 95f, 640f, 170f, 450f, 270f, 690f, 400f, 560f, 560f, 740f, 700f),
                0xFF102B47.toInt())
            ridge(floatArrayOf(820f, 0f, 650f, 150f, 800f, 260f, 650f, 390f, 860f, 540f, 720f, 650f, 900f, 800f),
                0xFF071A31.toInt())

            // Snow highlights on the ridges.
            p.style = Paint.Style.STROKE
            p.strokeWidth = 5f
            p.strokeCap = Paint.Cap.ROUND
            p.color = 0x668BDFFF
            val snow = Path().apply {
                moveTo(0f, 690f); lineTo(95f, 545f); lineTo(165f, 620f)
                moveTo(260f, 720f); lineTo(410f, 470f); lineTo(515f, 615f)
                moveTo(520f, 650f); lineTo(650f, 435f); lineTo(745f, 560f)
            }
            canvas.drawPath(snow, p)
            p.style = Paint.Style.FILL

            // Distant glowing city at the waterline.
            p.color = 0xFF071629.toInt()
            canvas.drawRect(0f, 1190f, width.toFloat(), 1450f, p)
            for (i in 0 until 48) {
                val x = (i * 31f) % width.toFloat()
                val w = 12f + (i % 4) * 7f
                val h = 70f + ((i * 47) % 150).toFloat()
                p.color = if (i % 3 == 0) 0xFF0D3151.toInt() else 0xFF091F38.toInt()
                canvas.drawRoundRect(RectF(x, 1370f - h, x + w, 1370f), 4f, 4f, p)
                p.color = if (i % 4 == 0) 0xFF55DFFF.toInt() else 0x8875BFEA.toInt()
                for (row in 0 until (h / 24).toInt().coerceAtLeast(1)) {
                    canvas.drawRect(x + 4f, 1380f - h + row * 22f, x + 7f, 1387f - h + row * 22f, p)
                }
            }

            // Signature central spire and layered skyline lighting.
            val tower = Path().apply {
                moveTo(405f, 1370f); lineTo(426f, 1190f); lineTo(438f, 1105f)
                lineTo(450f, 1030f); lineTo(462f, 1105f); lineTo(474f, 1190f)
                lineTo(495f, 1370f); close()
            }
            p.shader = android.graphics.LinearGradient(405f, 0f, 495f, 0f,
                intArrayOf(0xFF07172B.toInt(), 0xFF2A83B0.toInt(), 0xFF0A2947.toInt()),
                null, Shader.TileMode.CLAMP)
            canvas.drawPath(tower, p)
            p.shader = null
            p.style = Paint.Style.STROKE
            p.strokeWidth = 3f
            p.color = 0xFF75E8FF.toInt()
            canvas.drawPath(tower, p)
            p.style = Paint.Style.FILL
            p.color = 0xFFB9F5FF.toInt()
            canvas.drawCircle(450f, 1040f, 7f, p)
            p.shader = RadialGradient(450f, 1170f, 180f,
                intArrayOf(0x8870E8FF.toInt(), 0x2238CFFF, 0x0038CFFF),
                null, Shader.TileMode.CLAMP)
            canvas.drawCircle(450f, 1170f, 180f, p)
            p.shader = null

            // Waterfall and lake reflections.
            p.shader = android.graphics.LinearGradient(0f, 1370f, 0f, height.toFloat(),
                intArrayOf(0xFF0A2D4B.toInt(), 0xFF061A30.toInt(), 0xFF020A16.toInt()),
                null, Shader.TileMode.CLAMP)
            canvas.drawRect(0f, 1370f, width.toFloat(), height.toFloat(), p)
            p.shader = null
            p.shader = RadialGradient(450f, 1450f, 420f,
                intArrayOf(0x6631CFFF, 0x2231CFFF, 0x0031CFFF),
                null, Shader.TileMode.CLAMP)
            canvas.drawOval(RectF(20f, 1330f, 880f, 1960f), p)
            p.shader = null
            p.style = Paint.Style.STROKE
            p.strokeCap = Paint.Cap.ROUND
            for (i in 0 until 44) {
                val x = (i * 83 % width).toFloat()
                val y = 1420f + (i % 8) * 66f
                p.strokeWidth = if (i % 7 == 0) 5f else 2f
                p.color = if (i % 5 == 0) 0x9958DFFF.toInt() else 0x4478BFEA
                canvas.drawLine(x, y, x + 20f + (i % 6) * 13f, y + 2f, p)
            }
            p.style = Paint.Style.FILL

            // Pink luminous trees frame the lower corners.
            for (side in 0..1) {
                val baseX = if (side == 0) 48f else 850f
                p.color = 0xFF17283B.toInt()
                p.strokeWidth = 13f
                p.style = Paint.Style.STROKE
                canvas.drawLine(baseX, 1530f, baseX + (if (side == 0) 55f else -55f), 1260f, p)
                p.style = Paint.Style.FILL
                for (j in 0 until 38) {
                    val dx = ((j * 37) % 180 - 90).toFloat()
                    val dy = ((j * 53) % 210 - 100).toFloat()
                    val radius = 8f + (j % 4) * 2f
                    p.color = if (j % 3 == 0) 0xCCFF9BCF.toInt() else 0xAAE86EAE.toInt()
                    canvas.drawCircle(baseX + dx, 1310f + dy, radius, p)
                }
            }

            // Vignette keeps app icons readable while leaving the art visible.
            p.shader = RadialGradient(width / 2f, height / 2f, height * 0.78f,
                intArrayOf(0x00000000, 0x22010A18, 0x99010814.toInt()),
                floatArrayOf(0.35f, 0.78f, 1f), Shader.TileMode.CLAMP)
            canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), p)
            p.shader = null
            return bitmap
        }
    }
}
