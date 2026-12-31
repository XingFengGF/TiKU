package com.example.gaokaoaiplanner.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.RemoteViews
import com.example.gaokaoaiplanner.R
import com.example.gaokaoaiplanner.ui.MainActivity
import java.util.Calendar

class ExamWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        for (appWidgetId in appWidgetIds) {
            updateAppWidget(context, appWidgetManager, appWidgetId)
        }
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle
    ) {
        super.onAppWidgetOptionsChanged(context, appWidgetManager, appWidgetId, newOptions)
        updateAppWidget(context, appWidgetManager, appWidgetId)
    }

    companion object {
        fun updateAppWidget(
            context: Context,
            appWidgetManager: AppWidgetManager,
            appWidgetId: Int
        ) {
            val views = RemoteViews(context.packageName, R.layout.widget_exam)

            // 计算高考倒计时
            val countdownResult = calculateGaokaoCountdown(context)
            views.setTextViewText(R.id.tv_countdown, countdownResult.first.toString())

            // 获取今日任务数（这里使用模拟数据，实际应从数据源获取）
            val tasksCount = getTodayTasksCount(context)
            views.setTextViewText(R.id.tv_tasks_count, tasksCount.toString())

            // 获取能量值（这里使用模拟数据，实际应从数据源获取）
            val energyValue = getEnergyValue(context)
            views.setTextViewText(R.id.tv_energy_value, energyValue.toString())

            // 设置点击事件，打开应用
            val intent = Intent(context, MainActivity::class.java)
            val pendingIntent = PendingIntent.getActivity(
                context,
                0,
                intent,
                PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.tv_countdown, pendingIntent)
            views.setOnClickPendingIntent(R.id.tv_tasks_count, pendingIntent)
            views.setOnClickPendingIntent(R.id.tv_energy_value, pendingIntent)

            appWidgetManager.updateAppWidget(appWidgetId, views)
        }

        private fun calculateGaokaoCountdown(context: Context): Pair<Int, String> {
            val prefs = context.getSharedPreferences("widget_data", Context.MODE_PRIVATE)
            val dateStr = prefs.getString("gaokao_date", null)

            val calendar = Calendar.getInstance()
            if (dateStr != null) {
                try {
                    val parts = dateStr.split("-")
                    calendar.set(parts[0].toInt(), parts[1].toInt() - 1, parts[2].toInt())
                } catch (e: Exception) {
                    // 解析失败，使用默认日期
                    calendar.set(Calendar.MONTH, Calendar.JUNE)
                    calendar.set(Calendar.DAY_OF_MONTH, 7)
                }
            } else {
                calendar.set(Calendar.MONTH, Calendar.JUNE)
                calendar.set(Calendar.DAY_OF_MONTH, 7)
            }

            val today = Calendar.getInstance()
            today.set(Calendar.HOUR_OF_DAY, 0)
            today.set(Calendar.MINUTE, 0)
            today.set(Calendar.SECOND, 0)
            today.set(Calendar.MILLISECOND, 0)

            val diff = (calendar.timeInMillis - today.timeInMillis) / (24 * 60 * 60 * 1000)
            val days = diff.toInt().coerceAtLeast(0)

            return Pair(days, "${calendar.get(Calendar.MONTH) + 1}月${calendar.get(Calendar.DAY_OF_MONTH)}日")
        }

        private fun getTodayTasksCount(context: Context): Int {
            val prefs = context.getSharedPreferences("widget_data", Context.MODE_PRIVATE)
            return prefs.getInt("today_tasks", 0)
        }

        private fun getEnergyValue(context: Context): Int {
            val prefs = context.getSharedPreferences("widget_data", Context.MODE_PRIVATE)
            return prefs.getInt("energy_value", 0)
        }

        // 提供静态方法，用于在应用内更新小组件
        fun updateAllWidgets(context: Context) {
            val appWidgetManager = AppWidgetManager.getInstance(context)
            val componentName = ComponentName(context, ExamWidgetProvider::class.java)
            val appWidgetIds = appWidgetManager.getAppWidgetIds(componentName)
            for (appWidgetId in appWidgetIds) {
                updateAppWidget(context, appWidgetManager, appWidgetId)
            }
        }
    }
}