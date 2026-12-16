package com.arianx.launcher

import android.content.Context
import android.os.Handler
import android.os.Looper
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

data class ArianRemoteConfig(
    val showGregorianDate: Boolean = true,
    val showBattery: Boolean = true,
    val favoriteLimit: Int = 8,
    val homeTitle: String = "ARIAN X",
    val accent: String = "#68CCF1"
)

object RemoteConfigManager {
    private const val CONFIG_URL = "https://raw.githubusercontent.com/ahjbadran-del/ARIAN-X-Launcher/main/remote-config.json"
    private const val PREFS = "arian_x_remote"
    private val main = Handler(Looper.getMainLooper())

    fun load(context: Context, callback: (ArianRemoteConfig) -> Unit) {
        val app = context.applicationContext
        Thread {
            val prefs = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            var config = ArianRemoteConfig(
                prefs.getBoolean("show_gregorian_date", true),
                prefs.getBoolean("show_battery", true),
                prefs.getInt("favorite_limit", 8).coerceIn(1, 24),
                prefs.getString("home_title", "ARIAN X") ?: "ARIAN X",
                prefs.getString("accent", "#68CCF1") ?: "#68CCF1"
            )
            try {
                val connection = (URL(CONFIG_URL).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 4000
                    readTimeout = 4000
                    requestMethod = "GET"
                    setRequestProperty("Cache-Control", "no-cache")
                }
                try {
                    if (connection.responseCode in 200..299) {
                        val body = connection.inputStream.bufferedReader().use { it.readText() }
                        val json = JSONObject(body)
                        config = ArianRemoteConfig(
                            json.optBoolean("show_gregorian_date", config.showGregorianDate),
                            json.optBoolean("show_battery", config.showBattery),
                            json.optInt("favorite_limit", config.favoriteLimit).coerceIn(1, 24),
                            json.optString("home_title", config.homeTitle).take(32),
                            json.optString("accent", config.accent).take(16)
                        )
                        prefs.edit()
                            .putBoolean("show_gregorian_date", config.showGregorianDate)
                            .putBoolean("show_battery", config.showBattery)
                            .putInt("favorite_limit", config.favoriteLimit)
                            .putString("home_title", config.homeTitle)
                            .putString("accent", config.accent)
                            .apply()
                    }
                } finally {
                    connection.disconnect()
                }
            } catch (_: Exception) {
                // Keep the last cached configuration when offline.
            }
            main.post { callback(config) }
        }.start()
    }
}
