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
import android.graphics.SweepGradient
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
    private val bg = Color.rgb(9, 5, 12)
    private val panel = Color.rgb(35, 15, 28)
    private val cyan = Color.rgb(255, 67, 98)
    private val silver = Color.rgb(248, 231, 236)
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
        val density = resources.displayMetrics.density
        fun dp(value: Int): Int = (value * density).toInt()

        window.statusBarColor = Color.rgb(8, 3, 9)
        window.navigationBarColor = Color.rgb(8, 3, 9)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(7), dp(8), dp(7), dp(5))
            background = ArianWallpaperDrawable(this@MainActivity, 0)
        }

        val mainPager = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            isFillViewport = true
            isSmoothScrollingEnabled = true
            overScrollMode = View.OVER_SCROLL_NEVER
            setOnTouchListener { _, event ->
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

        // PAGE 1 — CINEMATIC HOME
        val homeBody = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(10), dp(8), dp(10), dp(14))
        }
        val homeScroll = ScrollView(this).apply {
            isFillViewport = true
            isSmoothScrollingEnabled = true
            overScrollMode = View.OVER_SCROLL_NEVER
            addView(homeBody)
        }

        val brandHeader = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(4), dp(5), dp(4), dp(10))
        }
        brandHeader.addView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(TextView(this@MainActivity).apply {
                text = "ARIAN X"
                textSize = 31f
                letterSpacing = 0.06f
                typeface = Typeface.create("sans-serif-black", Typeface.NORMAL)
                setTextColor(silver)
                setShadowLayer(18f, 0f, dp(2).toFloat(), 0xFFFF244D.toInt())
            })
            addView(TextView(this@MainActivity).apply {
                text = "N E X U S   /   JOKER EDITION"
                textSize = 9f
                letterSpacing = 0.16f
                setTextColor(cyan)
            })
            addView(TextView(this@MainActivity).apply {
                text = "CRIMSON  /  NOIR  •  PERSONAL COMMAND SYSTEM"
                textSize = 8f
                letterSpacing = 0.08f
                setTextColor(0xFFD4A8B4.toInt())
                setPadding(0, dp(3), 0, 0)
            })
        }, LinearLayout.LayoutParams(0, -2, 1f))
        brandHeader.addView(JokerCoreView(this), LinearLayout.LayoutParams(dp(54), dp(54)).apply {
            setMargins(dp(4), 0, dp(7), 0)
        })
        brandHeader.addView(TextView(this).apply {
            text = "✦  آرین"
            textSize = 17f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(silver)
            setShadowLayer(10f, 0f, 0f, 0xFFFF315B.toInt())
            setPadding(dp(8), dp(8), dp(3), dp(8))
        })
        homeBody.addView(brandHeader)

        // Wide command hero: clock and battery are now one composed instrument panel.
        val hero = FrameLayout(this).apply {
            background = premiumGlass(32f, 1)
            elevation = dp(15).toFloat()
            clipToOutline = true
            setPadding(dp(13), dp(12), dp(13), dp(12))
        }
        val heroContent = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val clockColumn = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL
        }
        clockColumn.addView(TextView(this).apply {
            text = "LOCAL TIME  /  SYSTEM STATUS"
            textSize = 8f
            letterSpacing = 0.16f
            setTextColor(0xFFFFD9E1.toInt())
        })
        clockText = TextView(this).apply {
            text = "--:--"
            textSize = 55f
            typeface = Typeface.create("sans-serif-black", Typeface.NORMAL)
            setTextColor(Color.WHITE)
            setShadowLayer(18f, 0f, dp(2).toFloat(), 0xFF29BFFF.toInt())
            setPadding(0, dp(2), 0, 0)
        }
        clockColumn.addView(clockText)
        persianDateText = TextView(this).apply {
            text = "تاریخ شمسی"
            textSize = 11f
            setTextColor(0xFFFFD9E1.toInt())
            maxLines = 1
        }
        gregorianDateText = TextView(this).apply {
            text = "Gregorian date"
            textSize = 9f
            setTextColor(0xFFD4E3ED.toInt())
            maxLines = 1
        }
        val dateLine = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            addView(persianDateText)
            addView(TextView(this@MainActivity).apply {
                text = "   •   "
                textSize = 10f
                setTextColor(cyan)
            })
            addView(gregorianDateText)
        }
        clockColumn.addView(dateLine)
        heroContent.addView(clockColumn, LinearLayout.LayoutParams(0, -2, 1f))

        val batteryInstrument = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            background = premiumGlass(100f, 6)
            setPadding(dp(10), dp(12), dp(10), dp(12))
        }
        batteryInstrument.addView(TextView(this).apply {
            text = "ϟ"
            textSize = 29f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setTextColor(0xFFFF6B86.toInt())
            setShadowLayer(15f, 0f, 0f, 0xFF19C8FF.toInt())
        })
        batteryText = TextView(this).apply {
            text = "--%"
            textSize = 18f
            typeface = Typeface.create("sans-serif-black", Typeface.NORMAL)
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
        }
        batteryInstrument.addView(batteryText)
        batteryInstrument.addView(TextView(this).apply {
            text = "POWER"
            textSize = 7f
            letterSpacing = 0.14f
            gravity = Gravity.CENTER
            setTextColor(0xFFFFD9E1.toInt())
        })
        heroContent.addView(batteryInstrument, LinearLayout.LayoutParams(dp(100), dp(100)).apply {
            setMargins(dp(8), 0, 0, 0)
        })
        hero.addView(heroContent, FrameLayout.LayoutParams(-1, -2, Gravity.CENTER))
        homeBody.addView(hero, LinearLayout.LayoutParams(-1, -2).apply {
            setMargins(0, dp(3), 0, dp(9))
        })
        homeBody.addView(buildNexusRadarPanel(), LinearLayout.LayoutParams(-1, dp(218)).apply {
            setMargins(0, 0, 0, dp(12))
        })

        // Fast launch rail — compact, horizontal and visually separate from the main grid.
        val quickRail = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        val quickActions = listOf(
            "☎  تماس" to { try { startActivity(Intent(Intent.ACTION_DIAL)) } catch (_: Exception) {} },
            "✉  پیامک" to { try { startActivity(Intent(Intent.ACTION_SENDTO, android.net.Uri.parse("smsto:"))) } catch (_: Exception) {} },
            "▣  دوربین" to { launchAction("android.media.action.IMAGE_CAPTURE") },
            "V₂  V2Box" to { openApp("v2box") }
        )
        quickActions.forEach { (label, action) ->
            quickRail.addView(actionButton(label, action), LinearLayout.LayoutParams(0, dp(48), 1f).apply {
                setMargins(dp(3), dp(2), dp(3), dp(3))
            })
        }
        homeBody.addView(quickRail)

        val settingsRail = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
        }
        settingsRail.addView(actionButton("مرکز کنترل") { showControlCenter() },
            LinearLayout.LayoutParams(0, dp(47), 1f).apply { setMargins(dp(3), dp(2), dp(3), dp(3)) })
        settingsRail.addView(actionButton("تنظیمات لانچر") { showLauncherSettings() },
            LinearLayout.LayoutParams(0, dp(47), 1f).apply { setMargins(dp(3), dp(2), dp(3), dp(3)) })
        homeBody.addView(settingsRail)

        // System telemetry remains live, but sits in a low-profile instrument strip.
        homeBody.addView(buildTelemetryRow(), LinearLayout.LayoutParams(-1, -2).apply {
            setMargins(0, dp(4), 0, dp(5))
        })

        homeBody.addView(sectionTitle("ماژول‌های عملیاتی  /  NEXUS MODULES"))
        val homeModules = listOf(
            Triple("calendar", "تقویم هوشمند", "برنامه‌ریزی روزانه") to { openApp("calendar") },
            Triple("camera", "استودیو تصویر", "دوربین و ثبت لحظه‌ها") to { launchAction("android.media.action.IMAGE_CAPTURE") },
            Triple("notes", "مرکز یادداشت", "یادداشت‌های سریع") to { openApp("keep") },
            Triple("settings", "مدیریت برنامه‌ها", "کتابخانه کامل گوشی") to { mainPager.smoothScrollTo(mainPager.width, 0) }
        )
        homeModules.chunked(2).forEach { pair ->
            val moduleRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            pair.forEach { (item, action) ->
                moduleRow.addView(dashboardTile(item.first, item.second, item.third, action),
                    LinearLayout.LayoutParams(0, dp(148), 1f).apply {
                        setMargins(dp(4), dp(4), dp(4), dp(4))
                    })
            }
            homeBody.addView(moduleRow, LinearLayout.LayoutParams(-1, -2))
        }

        val favoriteHeading = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(4), dp(9), dp(4), dp(4))
            addView(TextView(this@MainActivity).apply {
                text = "برنامه‌های منتخب"
                textSize = 15f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(Color.WHITE)
                setShadowLayer(8f, 0f, 0f, 0xAA20BFFF.toInt())
            }, LinearLayout.LayoutParams(0, -2, 1f))
            addView(TextView(this@MainActivity).apply {
                text = "FAVORITES  /  01"
                textSize = 8f
                letterSpacing = 0.12f
                setTextColor(cyan)
            })
        }
        homeBody.addView(favoriteHeading)
        favoritesList = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(2), 0, dp(4))
        }
        homeBody.addView(favoritesList)
        homeBody.addView(TextView(this).apply {
            text = "به چپ بکش  ←  برنامه‌ها  •  مرکز فرماندهی"
            textSize = 9f
            gravity = Gravity.CENTER
            setTextColor(0xFFD2A0B1.toInt())
            setPadding(0, dp(7), 0, dp(7))
        })
        pageStrip.addView(homeScroll, LinearLayout.LayoutParams(dp(360), -1))

        // PAGE 2 — DEDICATED APP LIBRARY
        val appsBody = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(13), dp(12), dp(12))
        }
        appsBody.addView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(3), dp(6), dp(3), dp(10))
            addView(TextView(this@MainActivity).apply {
                text = "ARIAN X  /  BLACK LABEL LIBRARY"
                textSize = 19f
                letterSpacing = 0.06f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(cyan)
            })
            addView(TextView(this@MainActivity).apply {
                text = "کتابخانه برنامه‌ها"
                textSize = 25f
                typeface = Typeface.create("sans-serif-black", Typeface.NORMAL)
                setTextColor(Color.WHITE)
                gravity = Gravity.RIGHT
                setPadding(0, dp(4), 0, 0)
            })
            addView(TextView(this@MainActivity).apply {
                text = "جست‌وجو، دسته‌بندی و دسترسی سریع"
                textSize = 10f
                setTextColor(0xFFD4A8B4.toInt())
                gravity = Gravity.RIGHT
            })
        })
        drawerToggle = actionButton("فهرست برنامه‌ها  ▾") {
            drawerOpen = !drawerOpen
            updateDrawerVisibility()
        }
        drawer = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        searchBox = EditText(this).apply {
            hint = "جست‌وجوی برنامه..."
            setHintTextColor(Color.rgb(145, 164, 183))
            setTextColor(silver)
            textSize = 14f
            setSingleLine(true)
            setPadding(dp(14), dp(2), dp(14), dp(2))
            background = premiumGlass(17f, 4)
        }
        drawer.addView(searchBox, LinearLayout.LayoutParams(-1, dp(46)).apply {
            setMargins(0, dp(5), 0, dp(8))
        })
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
        listOf("همه", "گیم", "ابزار", "رسانه").forEach { category ->
            categoryBar.addView(categoryChip(category), LinearLayout.LayoutParams(0, dp(42), 1f).apply {
                setMargins(dp(2), dp(2), dp(2), dp(5))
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
            textSize = 10f
            gravity = Gravity.CENTER
            setTextColor(cyan)
            setPadding(0, dp(5), 0, dp(6))
        }
        drawer.addView(pageIndicator)
        moreAppsButton = actionButton("بارگذاری برنامه‌های بیشتر  +") {
            visibleAppCount += 32
            renderApps()
        }
        drawer.addView(moreAppsButton, LinearLayout.LayoutParams(-1, dp(43)))
        appsBody.addView(drawerToggle, LinearLayout.LayoutParams(-1, dp(45)).apply {
            setMargins(0, dp(2), 0, dp(6))
        })
        appsBody.addView(drawer, LinearLayout.LayoutParams(-1, -2))
        val appsScroll = ScrollView(this).apply {
            isFillViewport = true
            isSmoothScrollingEnabled = true
            overScrollMode = View.OVER_SCROLL_NEVER
            addView(appsBody)
        }
        pageStrip.addView(appsScroll, LinearLayout.LayoutParams(dp(360), -1))

        // PAGE 3 — COMMAND DECK, rebuilt as a separate visual experience.
        val toolsBody = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(13), dp(12), dp(16))
        }
        val toolsHero = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(17), dp(18), dp(17))
            background = premiumGlass(30f, 5)
            elevation = dp(13).toFloat()
            val identityRow = LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                addView(NexusOrbView(this@MainActivity), LinearLayout.LayoutParams(dp(116), dp(116)).apply {
                    setMargins(0, 0, dp(13), 0)
                })
                addView(LinearLayout(this@MainActivity).apply {
                    orientation = LinearLayout.VERTICAL
                    addView(TextView(this@MainActivity).apply {
                        text = "NEXUS  /  COMMAND DECK  •  03"
                        textSize = 8f
                        letterSpacing = 0.10f
                        setTextColor(cyan)
                    })
                    addView(TextView(this@MainActivity).apply {
                        text = "مرکز فرماندهی"
                        textSize = 25f
                        typeface = Typeface.create("sans-serif-black", Typeface.NORMAL)
                        setTextColor(Color.WHITE)
                        gravity = Gravity.RIGHT
                        setPadding(0, dp(7), 0, dp(3))
                    })
                    addView(TextView(this@MainActivity).apply {
                        text = "سامانه یکپارچه مدیریت گوشی"
                        textSize = 10f
                        setTextColor(0xFFE3C4CC.toInt())
                        gravity = Gravity.RIGHT
                    })
                    addView(TextView(this@MainActivity).apply {
                        text = "CORE SYSTEM  •  ALL MODULES READY"
                        textSize = 7f
                        letterSpacing = 0.05f
                        setTextColor(0xFFFFB8C6.toInt())
                        setPadding(0, dp(8), 0, 0)
                    })
                }, LinearLayout.LayoutParams(0, -2, 1f))
            }
            addView(identityRow, LinearLayout.LayoutParams(-1, -2))
        }
        toolsBody.addView(toolsHero, LinearLayout.LayoutParams(-1, -2).apply {
            setMargins(0, dp(2), 0, dp(13))
        })
        toolsBody.addView(sectionTitle("ابزارهای سریع"))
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
                    LinearLayout.LayoutParams(0, dp(164), 1f).apply {
                        setMargins(dp(5), dp(5), dp(5), dp(5))
                    })
            }
            toolGrid.addView(toolRow, LinearLayout.LayoutParams(-1, -2))
        }
        toolsBody.addView(toolGrid)
        toolsBody.addView(sectionTitle("وضعیت سیستم"))
        val systemStatus = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(15), dp(14), dp(15), dp(14))
            background = premiumGlass(20f, 4)
            addView(LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.VERTICAL
                addView(TextView(this@MainActivity).apply {
                    text = "SYSTEM ONLINE"
                    textSize = 9f
                    letterSpacing = 0.14f
                    setTextColor(cyan)
                })
                addView(TextView(this@MainActivity).apply {
                    text = "همه بخش‌ها آماده استفاده هستند"
                    textSize = 12f
                    setTextColor(silver)
                    setPadding(0, dp(5), 0, 0)
                })
            }, LinearLayout.LayoutParams(0, -2, 1f))
            TextView(this@MainActivity).apply {
                text = "●"
                textSize = 22f
                setTextColor(0xFFFF7A94.toInt())
                setShadowLayer(12f, 0f, 0f, 0xFFFF7A94.toInt())
            }
        }
        toolsBody.addView(systemStatus, LinearLayout.LayoutParams(-1, -2).apply {
            setMargins(0, dp(9), 0, dp(10))
        })
        toolsBody.addView(TextView(this).apply {
            text = "ARIAN X  •  JOKER / NOIR  •  VERSION 3.4"
            textSize = 8f
            letterSpacing = 0.12f
            gravity = Gravity.CENTER
            setTextColor(0xFFC29AAA.toInt())
            setPadding(0, dp(9), 0, dp(10))
        })
        val toolsScroll = ScrollView(this).apply {
            isFillViewport = true
            isSmoothScrollingEnabled = true
            overScrollMode = View.OVER_SCROLL_NEVER
            addView(toolsBody)
        }
        pageStrip.addView(toolsScroll, LinearLayout.LayoutParams(dp(360), -1))

        mainPager.addView(pageStrip, FrameLayout.LayoutParams(-2, -1))
        root.addView(mainPager, LinearLayout.LayoutParams(-1, 0, 1f))

        // Floating titanium dock — compact enough to leave the wallpaper visible.
        val dock = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(dp(6), dp(6), dp(6), dp(6))
            background = premiumDock()
            elevation = dp(18).toFloat()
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
                LinearLayout.LayoutParams(0, dp(68), 1f).apply {
                    setMargins(dp(3), 0, dp(3), 0)
                })
        }
        root.addView(dock, LinearLayout.LayoutParams(-1, dp(80)).apply {
            setMargins(0, dp(5), 0, dp(2))
        })

        val mainPageLabel = TextView(this).apply {
            text = "خانه  •  صفحه ۱ از ۳"
            textSize = 9f
            gravity = Gravity.CENTER
            setTextColor(cyan)
            setPadding(0, dp(5), 0, dp(2))
        }
        mainPager.setOnScrollChangeListener { _, x, _, _, _ ->
            val page = (x / mainPager.width.coerceAtLeast(1)).coerceIn(0, 2)
            mainPageLabel.text = when (page) {
                0 -> "خانه  •  صفحه ۱ از ۳"
                1 -> "برنامه‌ها  •  صفحه ۲ از ۳"
                else -> "فرماندهی  •  صفحه ۳ از ۳"
            }
        }
        root.addView(mainPageLabel)
        root.addView(TextView(this).apply {
            text = "ARIAN X"
            gravity = Gravity.CENTER
            setTextColor(0xFFA17D8B.toInt())
            textSize = 8f
            letterSpacing = 0.18f
            setPadding(0, dp(2), 0, 0)
        })
        setContentView(root)

        mainPager.post {
            val actualWidth = mainPager.width
            for (index in 0 until pageStrip.childCount) {
                val child = pageStrip.getChildAt(index)
                child.layoutParams = child.layoutParams.apply { width = actualWidth }
            }
            pageStrip.requestLayout()
            mainPager.scrollTo(0, 0)
        }
        updateDrawerVisibility()
        renderApps()
        updateBattery()
        refreshSystemTelemetry()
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
        val density = resources.displayMetrics.density
        val metricHeight = (126 * density).toInt()
        val metricMargin = (3 * density).toInt()
        row.addView(metric("◉", "شبکه", networkStatusText), LinearLayout.LayoutParams(0, metricHeight, 1f).apply { setMargins(metricMargin, metricMargin, metricMargin, metricMargin) })
        row.addView(metric("▤", "حافظه RAM", memoryStatusText), LinearLayout.LayoutParams(0, metricHeight, 1f).apply { setMargins(metricMargin, metricMargin, metricMargin, metricMargin) })
        row.addView(metric("▣", "فضای ذخیره", storageStatusText), LinearLayout.LayoutParams(0, metricHeight, 1f).apply { setMargins(metricMargin, metricMargin, metricMargin, metricMargin) })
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

    private fun buildNexusRadarPanel(): View {
        val density = resources.displayMetrics.density
        fun px(value: Int): Int = (value * density).toInt()
        val panel = FrameLayout(this).apply {
            background = premiumGlass(28f, 4)
            elevation = px(12).toFloat()
            clipToOutline = true
        }
        panel.addView(JokerFamilyPortraitView(this), FrameLayout.LayoutParams(-1, -1))
        val labels = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.RIGHT
            setPadding(px(13), px(12), px(13), px(10))
            addView(TextView(this@MainActivity).apply {
                text = "JOKER CAST  /  FOUR CHARACTERS"
                textSize = 8f
                letterSpacing = 0.18f
                typeface = Typeface.create("sans-serif-bold", Typeface.NORMAL)
                setTextColor(0xFFFFB8C6.toInt())
            })
            addView(TextView(this@MainActivity).apply {
                text = "چهار چهره‌ی آرین"
                textSize = 17f
                typeface = Typeface.create("sans-serif-black", Typeface.NORMAL)
                setTextColor(Color.WHITE)
                setShadowLayer(9f, 0f, 0f, 0xFFFF315B.toInt())
                setPadding(0, px(4), 0, 0)
            })
            addView(TextView(this@MainActivity).apply {
                text = "چهار شخصیت اختصاصی  •  نسخه جوکر"
                textSize = 9f
                setTextColor(0xFFFFD9E1.toInt())
                setPadding(0, px(2), 0, 0)
            })
            val status = TextView(this@MainActivity).apply {
                text = "●  ALL CHARACTERS ONLINE"
                textSize = 8f
                letterSpacing = 0.1f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(0xFF75F0C4.toInt())
                setPadding(0, px(9), 0, 0)
            }
            addView(status)
        }
        panel.addView(labels, FrameLayout.LayoutParams(-2, -2, Gravity.TOP or Gravity.RIGHT))
        val footer = TextView(this).apply {
            text = "JOKER FAMILY     •     4 CHARACTERS"
            textSize = 7f
            letterSpacing = 0.13f
            setTextColor(0xFFD9A2B0.toInt())
            setPadding(px(12), 0, px(12), px(9))
        }
        panel.addView(footer, FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM or Gravity.LEFT))
        return panel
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
                intArrayOf(0x0038DFFF, 0xFFFF3F68.toInt(), 0x0038DFFF)).apply { cornerRadius = 4f }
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
        }, FrameLayout.LayoutParams(58, 58, Gravity.CENTER))
        tile.addView(iconPlate, LinearLayout.LayoutParams(76, 76).apply {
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
        val chromeRim = GradientDrawable(GradientDrawable.Orientation.TL_BR,
            intArrayOf(0xFFFFFFFF.toInt(), 0xFFFFB8C6.toInt(), 0xFF1B5F8A.toInt(), 0xFF100912.toInt())).apply {
            cornerRadius = 25f
            setStroke(2, 0xFFFFC5D0.toInt())
        }
        val darkCore = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(0xFF351B2A.toInt(), 0xFF061426.toInt())).apply {
            cornerRadius = 21f
            setStroke(1, 0xFFFF476A.toInt())
        }
        val topSheen = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(0x88E7FBFF.toInt(), 0x2284DFFF.toInt(), 0x00000000)).apply { cornerRadius = 19f }
        return android.graphics.drawable.LayerDrawable(arrayOf(chromeRim, darkCore, topSheen)).apply {
            setLayerInset(1, 3, 3, 3, 3)
            setLayerInset(2, 5, 5, 5, 5)
        }
    }

    /** Shared lightweight titanium-glass material; gradients and strokes only. */
    /** Deep titanium glass with a brushed-metal rim, dark translucent core and cyan edge light. */
    /** Joker noir glass: smoked obsidian, bruised-plum depth and restrained crimson edge light. */
    private fun premiumGlass(radius: Float, variant: Int = 0): Drawable {
        val rim = when (variant) {
            1 -> intArrayOf(0xFFFFE0E7.toInt(), 0xFFC66A83.toInt(), 0xFF64243F.toInt(), 0xFF10070F.toInt())
            2 -> intArrayOf(0xFFFFD4DE.toInt(), 0xFFB45B77.toInt(), 0xFF552039.toInt(), 0xFF0B060D.toInt())
            3 -> intArrayOf(0xFFFFE7EC.toInt(), 0xFFD17C91.toInt(), 0xFF71304B.toInt(), 0xFF10070F.toInt())
            4 -> intArrayOf(0xFFFFC9D5.toInt(), 0xFF9B4863.toInt(), 0xFF42192E.toInt(), 0xFF08050B.toInt())
            5 -> intArrayOf(0xFFFFE2E9.toInt(), 0xFFC56C86.toInt(), 0xFF6B2944.toInt(), 0xFF0B060D.toInt())
            6 -> intArrayOf(0xFFFFD7E0.toInt(), 0xFFAD536D.toInt(), 0xFF4C1D34.toInt(), 0xFF09050B.toInt())
            else -> intArrayOf(0xFFFFDCE4.toInt(), 0xFFB75E78.toInt(), 0xFF59223A.toInt(), 0xFF0B060D.toInt())
        }
        val outer = GradientDrawable(GradientDrawable.Orientation.TL_BR, rim).apply {
            cornerRadius = radius
            setStroke(2, 0xFFFFD9E2.toInt())
        }
        val inner = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(0xF05B2A42.toInt(), 0xE9341A2D.toInt(), 0xF008070D.toInt())).apply {
            cornerRadius = (radius - 3f).coerceAtLeast(4f)
            setStroke(1, 0xAAFF8198.toInt())
        }
        val sheen = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(0x88FFF0F3.toInt(), 0x44FF5474.toInt(), 0x00000000)).apply {
            cornerRadius = (radius - 5f).coerceAtLeast(3f)
        }
        val lowerEdge = GradientDrawable(GradientDrawable.Orientation.BOTTOM_TOP,
            intArrayOf(0x99FF315B.toInt(), 0x003A0A1B)).apply {
            cornerRadius = (radius - 5f).coerceAtLeast(3f)
        }
        val innerHighlight = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(0x33FFFFFF, 0x00000000)).apply {
            cornerRadius = (radius - 8f).coerceAtLeast(2f)
            setStroke(1, 0x66FFC0CD)
        }
        return android.graphics.drawable.LayerDrawable(arrayOf(outer, inner, sheen, lowerEdge, innerHighlight)).apply {
            setLayerInset(1, 3, 3, 3, 3)
            setLayerInset(2, 5, 5, 5, 5)
            setLayerInset(3, 6, 6, 6, 6)
            setLayerInset(4, 8, 8, 8, 8)
        }
    }

    private fun premiumTileSurface(): Drawable = premiumGlass(25f, 3)

    private fun glassButton(radius: Int): Drawable {
        val states = StateListDrawable()
        states.addState(intArrayOf(android.R.attr.state_pressed),
            GradientDrawable(GradientDrawable.Orientation.TL_BR,
                intArrayOf(0xFF8D405B.toInt(), 0xFF123653.toInt())).apply {
                cornerRadius = radius.toFloat()
                setStroke(2, 0xFFFFC3D0.toInt())
            })
        states.addState(intArrayOf(), premiumGlass(radius.toFloat(), 0))
        return states
    }

    private fun glassPanel(radius: Int): Drawable = premiumGlass(radius.toFloat(), 4)

    private fun dashboardHero(): Drawable = premiumGlass(28f, 5)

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
            }.take(12)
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
            items.chunked(4).forEach { group ->
                val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
                group.forEach { app ->
                    row.addView(appGridTile(app, true), LinearLayout.LayoutParams(0, 166, 1f).apply {
                        setMargins(3, 5, 3, 5)
                    })
                }
                repeat(4 - group.size) { row.addView(View(this), LinearLayout.LayoutParams(0, 166, 1f)) }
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
                    row.addView(appGridTile(app, false), LinearLayout.LayoutParams(0, 154, 1f).apply {
                        setMargins(4, 4, 4, 4)
                    })
                }
                if (pair.size == 1) row.addView(View(this), LinearLayout.LayoutParams(0, 154, 1f))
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
        if (compact) {
            val tile = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                setPadding(7, 8, 7, 7)
                background = premiumGlass(22f, 6)
                elevation = 18f
                clipToOutline = true
                isClickable = true
                isFocusable = true
            }
            tile.addView(ImageView(this).apply {
                setImageDrawable(cachedIcon(app.packageName))
                scaleType = ImageView.ScaleType.FIT_CENTER
                background = iconHaloSurface()
                setPadding(8, 8, 8, 8)
                elevation = 8f
            }, LinearLayout.LayoutParams(78, 78).apply { setMargins(0, 1, 0, 7) })
            tile.addView(TextView(this).apply {
                text = app.label
                textSize = 13f
                setTextColor(silver)
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
                maxLines = 2
                ellipsize = android.text.TextUtils.TruncateAt.END
            }, LinearLayout.LayoutParams(-1, 0, 1f))
            tile.addView(TextView(this).apply {
                text = if (favorites.contains(app.packageName)) "★" else "✦"
                textSize = 13f
                setTextColor(cyan)
                gravity = Gravity.CENTER
                setOnClickListener { toggleFavorite(app.packageName); renderApps() }
            }, LinearLayout.LayoutParams(-1, 18))
            tile.setOnClickListener {
                it.performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY)
                packageManager.getLaunchIntentForPackage(app.packageName)?.let { startActivity(it) }
            }
            tile.setOnLongClickListener { showAppActions(app); true }
            return tile
        }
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
        }, LinearLayout.LayoutParams(86, 86))
        tile.addView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL
            addView(TextView(this@MainActivity).apply {
                text = app.label; textSize = 13.5f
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
        tile.setOnLongClickListener { showAppActions(app); true }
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
        intArrayOf(Color.rgb(112, 55, 76), Color.rgb(38, 17, 31), Color.rgb(7, 4, 9))
    ).apply {
        cornerRadius = 30f
        setStroke(2, Color.rgb(255, 92, 123))
    }

    private fun dockTileSurface(): Drawable = premiumGlass(24f, 6)

    private fun premiumCard(): Drawable = premiumGlass(31f, 1)

    private fun appTileBackground(): Drawable = premiumGlass(27f, 2)

    private fun sectionAccent() = GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, intArrayOf(Color.TRANSPARENT, Color.rgb(28, 53, 76), Color.TRANSPARENT)).apply { cornerRadius = 12f }

    private fun raisedSurface(radius: Int): StateListDrawable {
        val states = StateListDrawable()
        val pressed = GradientDrawable(GradientDrawable.Orientation.TL_BR,
            intArrayOf(Color.rgb(74, 132, 166), Color.rgb(27, 58, 86))).apply {
            cornerRadius = radius.toFloat(); setStroke(2, cyan)
        }
        val normal = GradientDrawable(GradientDrawable.Orientation.TL_BR,
            intArrayOf(0xFFD18B9D.toInt(), 0xFF5B2941.toInt(), 0xFF100912.toInt())).apply {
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
            2 -> intArrayOf(0xFF49223B.toInt(), 0xFF241321.toInt(), 0xFF09060D.toInt())
            3 -> intArrayOf(0xFF8E3B58.toInt(), 0xFF391B2E.toInt(), 0xFF09060D.toInt())
            else -> intArrayOf(0xFF7D3554.toInt(), 0xFF2A1427.toInt(), 0xFF09060D.toInt())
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
            intArrayOf(0xFF6D294B.toInt(), 0xFF28162C.toInt(), 0xFF09060D.toInt()),
            null, Shader.TileMode.CLAMP)
        canvas.drawRoundRect(RectF(5f, 5f, 95f, 95f), 25f, 25f, paint)
        paint.shader = null
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 3.2f
        paint.color = 0xFFFF3F68.toInt()
        canvas.drawRoundRect(RectF(5f, 5f, 95f, 95f), 25f, 25f, paint)
        paint.strokeWidth = 1.6f
        paint.color = 0x997DEBFF.toInt()
        canvas.drawRoundRect(RectF(10f, 10f, 90f, 90f), 21f, 21f, paint)

        paint.strokeWidth = 6f
        paint.color = 0xFFFFE6EC.toInt()
        when (kind) {
            "control" -> {
                listOf(30f, 50f, 70f).forEachIndexed { index, y ->
                    canvas.drawLine(23f, y, 77f, y, paint)
                    val x = listOf(42f, 61f, 35f)[index]
                    paint.style = Paint.Style.FILL
                    paint.color = 0xFFFF315B.toInt()
                    canvas.drawCircle(x, y, 7f, paint)
                    paint.style = Paint.Style.STROKE
                    paint.color = 0xFFFFE6EC.toInt()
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
                paint.color = 0xFFFF315B.toInt()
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
                    paint.color = 0xFFFF3F68.toInt()
                    canvas.drawCircle(x, y, 3.2f, paint)
                    paint.color = 0xFFFFE6EC.toInt()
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

/** Animated 360-degree command radar: concentric titanium rings, sweep beam and orbiting nodes. */
private class NexusRadarView(context: android.content.Context) : View(context) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG)
    private val arc = RectF()

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val density = resources.displayMetrics.density
        val cx = width * 0.31f
        val cy = height * 0.57f
        val radius = minOf(width * 0.27f, height * 0.43f)
        val now = System.currentTimeMillis()
        val rotation = (now % 9000L) / 9000f * 360f

        paint.style = Paint.Style.FILL
        paint.shader = RadialGradient(cx, cy, radius * 1.55f,
            intArrayOf(0x5538DFFF, 0x2238BFFF, 0x0038BFFF), null, Shader.TileMode.CLAMP)
        canvas.drawCircle(cx, cy, radius * 1.55f, paint)
        paint.shader = null

        paint.style = Paint.Style.STROKE
        for (i in 1..4) {
            paint.strokeWidth = if (i == 4) 2.2f * density else 0.8f * density
            paint.color = if (i == 4) 0xAA9CEBFF.toInt() else 0x5577D8F4
            canvas.drawCircle(cx, cy, radius * i / 4f, paint)
        }
        paint.strokeWidth = 0.8f * density
        paint.color = 0x5579DDF7
        canvas.drawLine(cx - radius, cy, cx + radius, cy, paint)
        canvas.drawLine(cx, cy - radius, cx, cy + radius, paint)
        canvas.drawLine(cx - radius * 0.71f, cy - radius * 0.71f,
            cx + radius * 0.71f, cy + radius * 0.71f, paint)
        canvas.drawLine(cx - radius * 0.71f, cy + radius * 0.71f,
            cx + radius * 0.71f, cy - radius * 0.71f, paint)

        arc.set(cx - radius, cy - radius, cx + radius, cy + radius)
        paint.style = Paint.Style.FILL
        paint.shader = SweepGradient(cx, cy,
            intArrayOf(0x0039DFFF.toInt(), 0x2239DFFF.toInt(), 0xAA39DFFF.toInt(), 0x0039DFFF.toInt()),
            floatArrayOf(0f, 0.72f, 0.96f, 1f))
        canvas.save()
        canvas.rotate(rotation, cx, cy)
        canvas.drawArc(arc, 0f, 360f, true, paint)
        canvas.restore()
        paint.shader = null

        val nodes = listOf(18f to 0.72f, 142f to 0.48f, 224f to 0.83f, 302f to 0.61f)
        nodes.forEachIndexed { index, node ->
            val angle = Math.toRadians((node.first + rotation * (if (index % 2 == 0) 0.18f else -0.12f)).toDouble())
            val nr = radius * node.second
            val x = cx + kotlin.math.cos(angle).toFloat() * nr
            val y = cy + kotlin.math.sin(angle).toFloat() * nr
            paint.style = Paint.Style.FILL
            paint.color = 0xFFFF6B86.toInt()
            paint.setShadowLayer(10f * density, 0f, 0f, 0xFFFF315B.toInt())
            canvas.drawCircle(x, y, (3.2f + (index % 2) * 1.3f) * density, paint)
            paint.clearShadowLayer()
        }

        paint.style = Paint.Style.FILL
        paint.shader = RadialGradient(cx, cy, radius * 0.28f,
            intArrayOf(0xFFE9FFFF.toInt(), 0xFFFF315B.toInt(), 0xFF5A203B.toInt()),
            null, Shader.TileMode.CLAMP)
        canvas.drawCircle(cx, cy, radius * 0.24f, paint)
        paint.shader = null
        paint.color = Color.WHITE
        paint.textAlign = Paint.Align.CENTER
        paint.typeface = Typeface.create("sans-serif-black", Typeface.NORMAL)
        paint.textSize = radius * 0.16f
        canvas.drawText("NX", cx, cy + radius * 0.055f, paint)

        paint.textAlign = Paint.Align.LEFT
        paint.typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        paint.textSize = 8f * density
        paint.color = 0xFFFF9BAD.toInt()
        canvas.drawText("SIGNAL  98.7%", width * 0.57f, height * 0.67f, paint)
        canvas.drawText("NODES   04 / 04", width * 0.57f, height * 0.77f, paint)
        paint.color = 0xFFB9EFFF.toInt()
        canvas.drawText("SECURE LINK", width * 0.57f, height * 0.87f, paint)
        if (isShown) postInvalidateDelayed(42L)
    }
}

/** A luminous mechanical core with layered titanium rings and a precision instrument dial. */
private class NexusOrbView(context: android.content.Context) : View(context) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG)
    private val ring = RectF()

    init { setLayerType(View.LAYER_TYPE_SOFTWARE, null) }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val cx = width / 2f
        val cy = height / 2f
        val r = minOf(width, height) * 0.43f
        p.style = Paint.Style.FILL
        p.shader = RadialGradient(cx, cy, r * 1.28f,
            intArrayOf(0x8862DFFF.toInt(), 0x3333A8E8, 0x0038BFFF),
            null, Shader.TileMode.CLAMP)
        canvas.drawCircle(cx, cy, r * 1.28f, p)
        p.shader = null
        p.color = 0xFF100911.toInt()
        canvas.drawCircle(cx, cy, r * 0.91f, p)
        p.style = Paint.Style.STROKE
        p.strokeWidth = r * 0.065f
        p.color = 0xFFFFD2DA.toInt()
        canvas.drawCircle(cx, cy, r * 0.86f, p)
        p.strokeWidth = r * 0.025f
        p.color = 0xFFC64A77.toInt()
        canvas.drawCircle(cx, cy, r * 0.72f, p)
        ring.set(cx - r * 0.65f, cy - r * 0.65f, cx + r * 0.65f, cy + r * 0.65f)
        p.strokeWidth = r * 0.095f
        p.strokeCap = Paint.Cap.ROUND
        p.color = 0xFFFF315B.toInt()
        canvas.drawArc(ring, -92f, 268f, false, p)
        p.strokeWidth = r * 0.035f
        p.color = 0x99E7FAFF.toInt()
        canvas.drawArc(ring, 105f, 72f, false, p)
        for (i in 0 until 36) {
            val angle = Math.toRadians((i * 10 - 90).toDouble())
            val inner = r * if (i % 3 == 0) 0.98f else 1.04f
            val outer = r * 1.12f
            p.strokeWidth = if (i % 3 == 0) 2.2f else 1f
            p.color = if (i % 3 == 0) 0xFFD8F8FF.toInt() else 0x8879DDF7.toInt()
            canvas.drawLine(
                cx + kotlin.math.cos(angle).toFloat() * inner,
                cy + kotlin.math.sin(angle).toFloat() * inner,
                cx + kotlin.math.cos(angle).toFloat() * outer,
                cy + kotlin.math.sin(angle).toFloat() * outer, p
            )
        }
        p.style = Paint.Style.FILL
        p.shader = RadialGradient(cx - r * 0.2f, cy - r * 0.25f, r,
            intArrayOf(0xFF75E8FF.toInt(), 0xFF4B1D36.toInt(), 0xFF06162B.toInt()),
            null, Shader.TileMode.CLAMP)
        canvas.drawCircle(cx, cy, r * 0.57f, p)
        p.shader = null
        p.color = 0xFFFFFFFF.toInt()
        p.textAlign = Paint.Align.CENTER
        p.typeface = Typeface.create("sans-serif-black", Typeface.NORMAL)
        p.textSize = r * 0.56f
        p.setShadowLayer(r * 0.2f, 0f, 0f, 0xFFFF2455.toInt())
        canvas.drawText("NX", cx, cy + r * 0.18f, p)
        p.clearShadowLayer()
        p.textSize = r * 0.13f
        p.color = 0xFFFFD9E1.toInt()
        canvas.drawText("CORE", cx, cy + r * 0.40f, p)
        p.color = Color.WHITE
        p.style = Paint.Style.FILL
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
            1 -> 0x4804000A
            2 -> 0x50030008
            else -> 0x3804000A
        }
        canvas.drawRect(b, paint)
        paint.shader = android.graphics.LinearGradient(
            0f, 0f, 0f, b.height().toFloat(),
            intArrayOf(0x22FF315B, 0x100A0610, 0x5C030008.toInt()),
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
                // Decode the bundled cinematic alpine photograph locally (no network or startup wait).
                val bitmap = try {
                    val bytes = context.assets.open("arian_wallpaper.jpg.b64").use { it.readBytes() }
                    // The bundled asset is a JPEG binary (despite its legacy .b64 suffix).
                    // Decode it directly; keep a Base64-text fallback for older bundles.
                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: run {
                        val encoded = String(bytes, Charsets.US_ASCII).trim()
                        val decoded = Base64.decode(encoded, Base64.DEFAULT)
                        BitmapFactory.decodeByteArray(decoded, 0, decoded.size)
                    } ?: createPremiumWallpaper()
                } catch (_: Exception) {
                    createPremiumWallpaper()
                }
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

            // Cinematic alpine dawn: cool blue sky, warm horizon, layered snowy peaks and a reflective lake.
            p.shader = android.graphics.LinearGradient(0f, 0f, 0f, height.toFloat(),
                intArrayOf(0xFF06172D.toInt(), 0xFF2A1427.toInt(), 0xFFDB8A69.toInt(), 0xFF173B59.toInt(), 0xFF041426.toInt()),
                floatArrayOf(0f, 0.30f, 0.49f, 0.58f, 1f), Shader.TileMode.CLAMP)
            canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), p)
            p.shader = null

            // Soft dawn glow behind the mountain ridge.
            p.shader = RadialGradient(455f, 930f, 560f,
                intArrayOf(0xCCFFD6A0.toInt(), 0x55F6A77D, 0x2239A9D7, 0x0038BFFF),
                floatArrayOf(0f, 0.28f, 0.62f, 1f), Shader.TileMode.CLAMP)
            canvas.drawCircle(455f, 930f, 560f, p)
            p.shader = null
            p.shader = RadialGradient(455f, 920f, 125f,
                intArrayOf(0xFFFFE7B8.toInt(), 0xFFFFB77E.toInt(), 0x00FFB77E),
                null, Shader.TileMode.CLAMP)
            canvas.drawCircle(455f, 920f, 125f, p)
            p.shader = null

            // Fine stars and atmospheric glints in the upper sky.
            for (i in 0 until 150) {
                val x = ((i * 197 + 31) % width).toFloat()
                val y = ((i * 313 + 47) % 760).toFloat()
                p.color = if (i % 7 == 0) 0x99DDF5FF.toInt() else 0x558BC9E8
                canvas.drawCircle(x, y, if (i % 9 == 0) 2.2f else 1.1f, p)
            }

            fun mountain(points: FloatArray, color: Int) {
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

            // Distant blue mountain range.
            mountain(floatArrayOf(1110f, 0f, 720f, 810f, 155f, 980f, 280f, 850f, 410f, 1000f,
                585f, 760f, 720f, 940f, 900f, 790f), 0xFF315B78.toInt())
            // Main dramatic peaks.
            mountain(floatArrayOf(1135f, 0f, 670f, 675f, 145f, 1010f, 300f, 825f, 390f, 930f,
                555f, 650f, 690f, 870f, 790f, 740f, 900f, 920f), 0xFF142F4B.toInt())
            // Foreground dark slopes.
            mountain(floatArrayOf(1190f, 0f, 760f, 700f, 590f, 890f, 470f, 1055f, 260f, 910f,
                95f, 1100f, 0f, 990f), 0xFF091D32.toInt())

            // Snow caps and crisp icy ridgelines.
            p.style = Paint.Style.STROKE
            p.strokeCap = Paint.Cap.ROUND
            p.strokeJoin = Paint.Join.ROUND
            p.strokeWidth = 7f
            p.color = 0x99D9F2FF.toInt()
            val snow = Path().apply {
                moveTo(80f, 1010f); lineTo(300f, 825f); lineTo(390f, 930f)
                moveTo(440f, 990f); lineTo(555f, 650f); lineTo(690f, 870f)
                moveTo(615f, 890f); lineTo(760f, 700f); lineTo(835f, 835f)
            }
            canvas.drawPath(snow, p)
            p.strokeWidth = 2.5f
            p.color = 0x66FFFFFF
            canvas.drawLine(300f, 825f, 350f, 880f, p)
            canvas.drawLine(555f, 650f, 600f, 730f, p)
            canvas.drawLine(760f, 700f, 800f, 765f, p)
            p.style = Paint.Style.FILL

            // Lake surface and a long warm reflection from the horizon.
            p.shader = android.graphics.LinearGradient(0f, 1040f, 0f, height.toFloat(),
                intArrayOf(0xFF214C68.toInt(), 0xFF0D2B47.toInt(), 0xFF09060D.toInt(), 0xFF020B18.toInt()),
                null, Shader.TileMode.CLAMP)
            canvas.drawRect(0f, 1030f, width.toFloat(), height.toFloat(), p)
            p.shader = null
            p.shader = android.graphics.LinearGradient(0f, 1040f, 0f, 1780f,
                intArrayOf(0x99FFC28F.toInt(), 0x3386D8F4, 0x0064BFE8),
                null, Shader.TileMode.CLAMP)
            val reflection = Path().apply {
                moveTo(420f, 1040f); lineTo(510f, 1040f); lineTo(690f, 1780f); lineTo(230f, 1780f); close()
            }
            canvas.drawPath(reflection, p)
            p.shader = null

            // Fine horizontal ripples and broken light streaks.
            p.style = Paint.Style.STROKE
            p.strokeCap = Paint.Cap.ROUND
            for (i in 0 until 86) {
                val y = 1090f + (i * 19f)
                val center = 455f + ((i * 47) % 170 - 85)
                val span = 12f + ((i * 29) % 120)
                p.strokeWidth = if (i % 11 == 0) 3.2f else 1.25f
                p.color = when {
                    i % 9 == 0 -> 0x99FFE0B5.toInt()
                    i % 4 == 0 -> 0x668ADCF5
                    else -> 0x3376B8D9
                }
                canvas.drawLine(center - span, y, center + span, y + (i % 3 - 1) * 2f, p)
            }
            p.style = Paint.Style.FILL

            // Subtle cyan edge lights frame the scene without obscuring icons.
            p.shader = RadialGradient(450f, 1050f, 720f,
                intArrayOf(0x0038CFFF, 0x1138CFFF, 0x77010814),
                floatArrayOf(0.35f, 0.76f, 1f), Shader.TileMode.CLAMP)
            canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), p)
            p.shader = null
            return bitmap
        }
    }
}
