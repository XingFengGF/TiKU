package com.example.gaokaoaiplanner.core.theme

import android.content.Context
import android.content.SharedPreferences
import android.os.Build
import android.view.View
import androidx.appcompat.app.AppCompatDelegate
import com.example.gaokaoaiplanner.R

class ThemeManager(private val context: Context) {

    private val preferences: SharedPreferences by lazy {
        context.getSharedPreferences("theme_prefs", Context.MODE_PRIVATE)
    }

    enum class ThemeMode {
        SYSTEM, LIGHT, DARK
    }

    fun getCurrentThemeMode(): ThemeMode {
        val mode = preferences.getString("theme_mode", ThemeMode.SYSTEM.name) ?: ThemeMode.SYSTEM.name
        return ThemeMode.valueOf(mode)
    }

    fun setThemeMode(mode: ThemeMode) {
        preferences.edit().putString("theme_mode", mode.name).apply()
        applyTheme(mode)
    }

    fun applyTheme(mode: ThemeMode = getCurrentThemeMode()) {
        when (mode) {
            ThemeMode.SYSTEM -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM)
                } else {
                    AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_AUTO_BATTERY)
                }
            }
            ThemeMode.LIGHT -> {
                AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_NO)
            }
            ThemeMode.DARK -> {
                AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_YES)
            }
        }
    }

    fun isDarkMode(): Boolean {
        return when (getCurrentThemeMode()) {
            ThemeMode.LIGHT -> false
            ThemeMode.DARK -> true
            ThemeMode.SYSTEM -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    context.resources.configuration.isNightModeActive
                } else {
                    @Suppress("DEPRECATION")
                    context.resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK == android.content.res.Configuration.UI_MODE_NIGHT_YES
                }
            }
        }
    }

    fun updateStatusBarIconsColor(window: android.view.Window) {
        if (isDarkMode()) {
            window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_LAYOUT_STABLE
        } else {
            window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_LAYOUT_STABLE or View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR
        }
    }
}
