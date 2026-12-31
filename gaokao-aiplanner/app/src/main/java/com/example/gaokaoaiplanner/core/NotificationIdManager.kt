package com.example.gaokaoaiplanner.core

/**
 * 通知ID统一管理类
 * 确保每个功能使用不重复的通知ID，避免通知互相覆盖
 */
object NotificationIdManager {
    // 试卷分析相关通知
    const val EXAM_ANALYSIS_PROGRESS = 1001      // 试卷分析进度通知
    const val EXAM_ANALYSIS_COMPLETE = 1002      // 试卷分析完成通知
    
    // 模型下载相关通知
    const val MODEL_DOWNLOAD_PROGRESS = 2001     // 模型下载进度通知
    const val MODEL_DOWNLOAD_COMPLETE = 2002     // 模型下载完成通知
    
    // 其他通知（预留）
    const val BACKUP_RESTORE = 3001              // 数据备份/恢复通知
    const val SYNC_PROGRESS = 3002               // 数据同步进度通知
}
