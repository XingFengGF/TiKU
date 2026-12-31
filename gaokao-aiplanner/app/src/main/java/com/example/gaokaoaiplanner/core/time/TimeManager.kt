package com.example.gaokaoaiplanner.core.time

import android.content.Context
import android.os.SystemClock
import com.example.gaokaoaiplanner.data.local.entity.SystemConfig
import java.util.*
import kotlin.math.abs

/**
 * 时间管理工具类
 * 1. 高考倒计时计算
 * 2. 时间场景感知
 */
object TimeManager {

    // 高考固定日期：2026年6月7日
    const val GAOKAO_YEAR = 2026
    const val GAOKAO_MONTH = 5 // Calendar月份从0开始
    const val GAOKAO_DAY = 7
    const val GAOKAO_HOUR = 9
    const val GAOKAO_MINUTE = 0
    const val GAOKAO_SECOND = 0

    // 场景时间划分
    const val MORNING_START_HOUR = 6
    const val MORNING_END_HOUR = 9
    const val DAY_START_HOUR = 9
    const val DAY_END_HOUR = 22
    const val NIGHT_START_HOUR = 22
    const val NIGHT_END_HOUR = 6

    /**
     * 获取高考目标时间戳
     */
    fun getGaokaoTimestamp(): Long {
        val calendar = Calendar.getInstance()
        calendar.set(GAOKAO_YEAR, GAOKAO_MONTH, GAOKAO_DAY, GAOKAO_HOUR, GAOKAO_MINUTE, GAOKAO_SECOND)
        calendar.set(Calendar.MILLISECOND, 0)
        return calendar.timeInMillis
    }

    /**
     * 计算倒计时
     * @param gaokaoTimestamp 高考时间戳
     * @return CountdownResult 包含天、时、分、秒
     */
    fun calculateCountdown(gaokaoTimestamp: Long = getGaokaoTimestamp()): CountdownResult {
        val now = System.currentTimeMillis()
        val diff = gaokaoTimestamp - now

        if (diff <= 0) {
            return CountdownResult(0, 0, 0, 0, diff <= 0)
        }

        val days = (diff / (24 * 60 * 60 * 1000)).toInt()
        val hours = ((diff % (24 * 60 * 60 * 1000)) / (60 * 60 * 1000)).toInt()
        val minutes = ((diff % (60 * 60 * 1000)) / (60 * 1000)).toInt()
        val seconds = ((diff % (60 * 1000)) / 1000).toInt()

        return CountdownResult(days, hours, minutes, seconds, false)
    }

    /**
     * 获取今日开始时间戳（0点）
     */
    fun getStartOfDay(): Long {
        val calendar = Calendar.getInstance()
        calendar.set(Calendar.HOUR_OF_DAY, 0)
        calendar.set(Calendar.MINUTE, 0)
        calendar.set(Calendar.SECOND, 0)
        calendar.set(Calendar.MILLISECOND, 0)
        return calendar.timeInMillis
    }

    /**
     * 获取当前时间场景
     */
    fun getCurrentTimeScene(): SystemConfig.TimeScene {
        val calendar = Calendar.getInstance()
        val hour = calendar.get(Calendar.HOUR_OF_DAY)

        return when {
            hour in MORNING_START_HOUR until MORNING_END_HOUR -> SystemConfig.TimeScene.MORNING
            hour in DAY_START_HOUR until DAY_END_HOUR -> SystemConfig.TimeScene.DAY
            hour >= NIGHT_START_HOUR || hour < NIGHT_END_HOUR -> SystemConfig.TimeScene.NIGHT
            else -> SystemConfig.TimeScene.DAY
        }
    }

    /**
     * 检查是否为深夜模式
     */
    fun isNightMode(): Boolean {
        return getCurrentTimeScene() == SystemConfig.TimeScene.NIGHT
    }

    /**
     * 获取距离高考的天数
     * @param examTimestamp 高考时间戳，默认使用系统配置的高考日期
     * @return 距离天数，若已过返回负数
     */
    fun getDaysUntilExam(examTimestamp: Long = getGaokaoTimestamp()): Long {
        val now = System.currentTimeMillis()
        val diff = examTimestamp - now
        return diff / (24 * 60 * 60 * 1000)
    }

    /**
     * 获取高考考试开始时间戳
     */
    fun getGaokaoExamStartTimestamp(): Long {
        return getGaokaoTimestamp()
    }

    /**
     * 获取今天的考试科目
     */
    fun getTodayExamSubject(): String {
        val calendar = Calendar.getInstance()
        val today = calendar.time
        
        val gaokaoCalendar = Calendar.getInstance()
        gaokaoCalendar.set(GAOKAO_YEAR, GAOKAO_MONTH, GAOKAO_DAY, 0, 0, 0)
        gaokaoCalendar.set(Calendar.MILLISECOND, 0)
        val gaokaoDay = gaokaoCalendar.time
        
        val dayAfterGaokao = Calendar.getInstance()
        dayAfterGaokao.set(GAOKAO_YEAR, GAOKAO_MONTH, GAOKAO_DAY + 1, 0, 0, 0)
        dayAfterGaokao.set(Calendar.MILLISECOND, 0)
        val gaokaoDay2 = dayAfterGaokao.time
        
        return when {
            today.compareTo(gaokaoDay) == 0 -> "语文、数学"
            today.compareTo(gaokaoDay2) == 0 -> "综合、外语"
            else -> "无考试"
        }
    }

    /**
     * 倒计时结果数据类
     */
    data class CountdownResult(
        val days: Int,
        val hours: Int,
        val minutes: Int,
        val seconds: Int,
        val isExpired: Boolean
    ) {
        override fun toString(): String {
            if (isExpired) {
                return "高考已结束"
            }
            return String.format("%02d天 %02d:%02d:%02d", days, hours, minutes, seconds)
        }
    }
}
