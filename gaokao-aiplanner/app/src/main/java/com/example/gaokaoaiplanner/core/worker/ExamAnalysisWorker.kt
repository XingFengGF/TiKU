package com.example.gaokaoaiplanner.core.worker

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.work.ForegroundInfo
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.gaokaoaiplanner.R
import com.example.gaokaoaiplanner.core.NotificationIdManager
import com.example.gaokaoaiplanner.core.ocr.ExamAnalyzer
import com.example.gaokaoaiplanner.ui.MainActivity
import kotlinx.coroutines.runBlocking

class ExamAnalysisWorker(
    context: Context,
    params: WorkerParameters
) : CoroutineWorker(context, params) {

    companion object {
        private const val CHANNEL_ID = "exam_analysis_channel"
    }

    override suspend fun doWork(): Result {
        try {
            val imageUris = inputData.getStringArray("image_uris")?.map { Uri.parse(it) }
            
            if (imageUris.isNullOrEmpty()) {
                return Result.failure()
            }

            createNotificationChannel()
            
            val totalImages = imageUris.size
            
            // 设置前台服务，提高优先级
            val foregroundInfo = createForegroundInfo(1, totalImages)
            setForeground(foregroundInfo)
            
            imageUris.forEachIndexed { index, uri ->
                val currentProgress = index + 1
                
                // 更新前台服务通知
                val updatedForegroundInfo = createForegroundInfo(currentProgress, totalImages)
                setForeground(updatedForegroundInfo)
                
                try {
                    ExamAnalyzer.analyzeExam(uri)
                } catch (e: Exception) {
                    // 单张图片失败不影响其他图片
                    e.printStackTrace()
                }
            }
            
            // 显示完成通知
            showCompletionNotification(totalImages)
            return Result.success()
        } catch (e: Exception) {
            e.printStackTrace()
            return Result.failure()
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "试卷分析",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "后台分析试卷进度通知"
            }
            
            val notificationManager = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            notificationManager.createNotificationChannel(channel)
        }
    }

    private fun createForegroundInfo(current: Int, total: Int): ForegroundInfo {
        val notification = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("正在分析试卷")
            .setContentText("进度: $current/$total")
            .setProgress(total, current, false)
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .build()

        // 为 Android 14+ 指定前台服务类型
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ForegroundInfo(
                NotificationIdManager.EXAM_ANALYSIS_PROGRESS,
                notification,
                android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            )
        } else {
            ForegroundInfo(NotificationIdManager.EXAM_ANALYSIS_PROGRESS, notification)
        }
    }

    private fun showCompletionNotification(totalImages: Int) {
        // 创建点击通知后跳转到 MainActivity 的 Intent
        val intent = Intent(applicationContext, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra("navigate_to", "wrong_list")  // 标记跳转到错题列表
        }
        
        val pendingIntent = PendingIntent.getActivity(
            applicationContext,
            0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        
        val notification = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("试卷分析完成")
            .setContentText("已成功分析 $totalImages 张图片，点击查看错题")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)  // 设置点击跳转
            .build()
        
        val notificationManager = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        notificationManager.notify(NotificationIdManager.EXAM_ANALYSIS_COMPLETE, notification)
    }
}