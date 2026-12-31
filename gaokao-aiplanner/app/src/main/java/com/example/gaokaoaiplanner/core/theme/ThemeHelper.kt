package com.example.gaokaoaiplanner.core.theme

import android.app.AlertDialog
import android.content.Context
import android.widget.Toast
import com.example.gaokaoaiplanner.R
import com.example.gaokaoaiplanner.core.time.TimeManager

/**
 * 主题辅助类
 * 负责主题切换和相关操作
 */
object ThemeHelper {

    /**
     * 检查并切换到深夜模式
     * @param context 上下文
     * @param themeManager 主题管理器
     * @param showDialog 是否显示切换提示
     * @return 是否切换了主题
     */
    fun checkAndSwitchToNightMode(context: Context, themeManager: ThemeManager, showDialog: Boolean = true): Boolean {
        val isNightMode = TimeManager.isNightMode()
        val currentTheme = themeManager.getCurrentThemeMode()
        
        // 检查是否需要切换主题
        if (isNightMode && currentTheme != ThemeManager.ThemeMode.DARK) {
            // 切换到深色主题
            themeManager.setThemeMode(ThemeManager.ThemeMode.DARK)
            if (showDialog) {
                showThemeChangeDialog(context, "已切换到深夜模式")
            }
            return true
        } else if (!isNightMode && currentTheme == ThemeManager.ThemeMode.DARK) {
            // 切换到浅色主题
            themeManager.setThemeMode(ThemeManager.ThemeMode.LIGHT)
            if (showDialog) {
                showThemeChangeDialog(context, "已切换到日间模式")
            }
            return true
        }
        return false
    }

    /**
     * 显示主题切换提示弹窗
     * @param context 上下文
     * @param message 提示信息
     */
    private fun showThemeChangeDialog(context: Context, message: String) {
        AlertDialog.Builder(context)
            .setTitle("主题切换")
            .setMessage(message)
            .setPositiveButton("确定") { dialog, _ -> dialog.dismiss() }
            .setCancelable(true)
            .show()
    }

    /**
     * 显示主题切换Toast提示
     * @param context 上下文
     * @param message 提示信息
     */
    fun showThemeChangeToast(context: Context, message: String) {
        Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
    }
}
