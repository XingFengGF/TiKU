package com.example.gaokaoaiplanner.core.localai

import android.app.*
import android.content.Context
import android.content.Intent
import android.os.*
import android.util.Log
import androidx.core.app.NotificationCompat
import com.example.gaokaoaiplanner.R
import com.example.gaokaoaiplanner.core.NotificationIdManager
import java.io.*
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.*

class ModelDownloader(private val context: Context) {
    
    companion object {
        private const val NOTIFICATION_CHANNEL_ID = "model_download"
        private const val DOWNLOAD_BUFFER_SIZE = 8192
    }
    
    private var downloadJob: Job? = null
    // 【修复】使用统一的 CoroutineScope，受生命周期管理
    private var downloadScope: CoroutineScope? = null
    private var isDownloading = false
    private var downloadProgress = 0
    private var totalSize = 0L
    private var currentSize = 0L
    
    /**
     * 下载模型
     * @param modelId 模型ID
     * @param downloadUrl 下载链接
     * @param destinationPath 目标路径
     * @param onProgress 进度回调
     * @param onComplete 完成回调
     * @param onError 错误回调
     */
    fun downloadModel(
        modelId: String,
        downloadUrl: String,
        destinationPath: String,
        onProgress: (Int, Long, Long) -> Unit,
        onComplete: () -> Unit,
        onError: (String) -> Unit
    ) {
        if (isDownloading) {
            onError("Already downloading")
            return
        }
        
        isDownloading = true
        downloadProgress = 0
        
        // 创建通知通道
        createNotificationChannel()
        
        // 启动前台服务
        val serviceIntent = Intent(context, DownloadService::class.java)
        serviceIntent.putExtra("modelId", modelId)
        
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.startForegroundService(serviceIntent)
        } else {
            context.startService(serviceIntent)
        }
        
        // 【修复】取消旧的 scope，创建新的受管理的 scope
        downloadScope?.cancel()
        downloadScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        downloadJob = downloadScope?.launch {
            try {
                val file = File(destinationPath)
                val parentDir = file.parentFile
                if (!parentDir.exists()) {
                    parentDir.mkdirs()
                }
                
                // 检查是否已存在部分文件（断点续传）
                val existingSize = if (file.exists()) file.length() else 0
                currentSize = existingSize
                
                val url = URL(downloadUrl)
                val connection = url.openConnection() as HttpURLConnection
                connection.setRequestProperty("Range", "bytes=$existingSize-")
                connection.connect()
                
                totalSize = connection.contentLength.toLong() + existingSize
                
                val inputStream = connection.inputStream
                val outputStream = RandomAccessFile(file, "rw")
                outputStream.seek(existingSize)
                
                val buffer = ByteArray(DOWNLOAD_BUFFER_SIZE)
                var bytesRead: Int = 0
                
                while (isActive && inputStream.read(buffer).also { bytesRead = it } != -1) {
                    outputStream.write(buffer, 0, bytesRead)
                    currentSize += bytesRead
                    downloadProgress = ((currentSize.toFloat() / totalSize.toFloat()) * 100).toInt()
                    
                    // 更新通知
                    updateNotification(modelId, downloadProgress, currentSize, totalSize)
                    
                    // 回调进度
                    withContext(Dispatchers.Main) {
                        onProgress(downloadProgress, currentSize, totalSize)
                    }
                }
                
                inputStream.close()
                outputStream.close()
                connection.disconnect()
                
                if (isActive) {
                    // 下载完成
                    withContext(Dispatchers.Main) {
                        onComplete()
                    }
                    showNotification(modelId, "下载完成")
                }
            } catch (e: Exception) {
                Log.e("ModelDownloader", "Download error: ${e.message}")
                withContext(Dispatchers.Main) {
                    onError(e.message ?: "Unknown error")
                }
                showNotification(modelId, "下载失败")
            } finally {
                isDownloading = false
                // 停止服务
                context.stopService(Intent(context, DownloadService::class.java))
            }
        }
    }
    
    /**
     * 取消下载
     */
    fun cancelDownload() {
        downloadJob?.cancel()
        // 【修复】同时取消 scope
        downloadScope?.cancel()
        downloadScope = null
        isDownloading = false
        context.stopService(Intent(context, DownloadService::class.java))
    }
    
    /**
     * 创建通知通道
     */
    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                NOTIFICATION_CHANNEL_ID,
                "模型下载",
                NotificationManager.IMPORTANCE_LOW
            )
            channel.description = "本地AI模型下载通知"
            val notificationManager = context.getSystemService(NotificationManager::class.java)
            notificationManager.createNotificationChannel(channel)
        }
    }
    
    /**
     * 更新通知
     */
    private fun updateNotification(modelId: String, progress: Int, current: Long, total: Long) {
        val notificationManager = context.getSystemService(NotificationManager::class.java)
        val notification = NotificationCompat.Builder(context, NOTIFICATION_CHANNEL_ID)
            .setContentTitle("模型下载")
            .setContentText("正在下载模型: $modelId")
            .setSmallIcon(R.drawable.ic_launcher)
            .setProgress(100, progress, false)
            .setContentInfo("${formatFileSize(current)} / ${formatFileSize(total)}")
            .setOngoing(true)
            .build()
        
        notificationManager.notify(NotificationIdManager.MODEL_DOWNLOAD_PROGRESS, notification)
    }
    
    /**
     * 显示通知
     */
    private fun showNotification(modelId: String, message: String) {
        val notificationManager = context.getSystemService(NotificationManager::class.java)
        val notification = NotificationCompat.Builder(context, NOTIFICATION_CHANNEL_ID)
            .setContentTitle("模型下载")
            .setContentText("$message: $modelId")
            .setSmallIcon(R.drawable.ic_launcher)
            .setAutoCancel(true)
            .build()
        
        notificationManager.notify(NotificationIdManager.MODEL_DOWNLOAD_COMPLETE, notification)
    }
    
    /**
     * 格式化文件大小
     */
    private fun formatFileSize(bytes: Long): String {
        val units = arrayOf("B", "KB", "MB", "GB")
        var size = bytes.toDouble()
        var unitIndex = 0
        
        while (size >= 1024 && unitIndex < units.size - 1) {
            size /= 1024
            unitIndex++
        }
        
        return String.format("%.2f %s", size, units[unitIndex])
    }
    
    /**
     * 下载服务
     */
    class DownloadService : Service() {
        override fun onBind(intent: Intent): IBinder? = null
        
        override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
            val modelId = intent?.getStringExtra("modelId") ?: ""
            
            // 创建通知
            val notification = NotificationCompat.Builder(this, NOTIFICATION_CHANNEL_ID)
                .setContentTitle("模型下载")
                .setContentText("正在下载模型: $modelId")
                .setSmallIcon(R.drawable.ic_launcher)
                .setProgress(100, 0, true)
                .setOngoing(true)
                .build()
            
            startForeground(NotificationIdManager.MODEL_DOWNLOAD_PROGRESS, notification)
            
            return START_NOT_STICKY
        }
        
        override fun onDestroy() {
            super.onDestroy()
            // 停止前台服务
            stopForeground(STOP_FOREGROUND_REMOVE)
        }
    }
}