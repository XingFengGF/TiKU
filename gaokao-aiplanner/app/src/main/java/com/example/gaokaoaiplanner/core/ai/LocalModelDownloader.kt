
package com.example.gaokaoaiplanner.core.ai

import android.content.Context
import com.example.gaokaoaiplanner.data.local.entity.LocalModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

class LocalModelDownloader(private val context: Context) {
    
    suspend fun downloadModel(
        model: LocalModel,
        progressCallback: (Int) -> Unit,
        onComplete: (String) -> Unit
    ): Boolean = withContext(Dispatchers.IO) {
        try {
            val downloadDir = File(context.filesDir, "local_models")
            if (!downloadDir.exists()) {
                downloadDir.mkdirs()
            }
            
            val modelFile = File(downloadDir, "${model.id}.gguf")
            
            if (modelFile.exists()) {
                modelFile.delete()
            }
            
            val downloadUrl = buildDownloadUrl(model)
            
            val url = URL(downloadUrl)
            val connection = url.openConnection() as HttpURLConnection
            connection.connectTimeout = 30000
            connection.readTimeout = 30000
            
            val fileLength = connection.contentLength
            val inputStream = connection.inputStream
            val outputStream = FileOutputStream(modelFile)
            
            val buffer = ByteArray(8192)
            var totalBytesRead = 0
            var bytesRead: Int
            
            while (inputStream.read(buffer).also { bytesRead = it } != -1) {
                outputStream.write(buffer, 0, bytesRead)
                totalBytesRead += bytesRead
                
                if (fileLength > 0) {
                    val progress = (totalBytesRead * 100 / fileLength).toInt()
                    progressCallback(progress)
                }
            }
            
            outputStream.flush()
            outputStream.close()
            inputStream.close()
            connection.disconnect()
            
            onComplete(modelFile.absolutePath)
            true
            
        } catch (e: Exception) {
            android.util.Log.e("LocalModelDownloader", "下载失败：${e.message}", e)
            false
        }
    }
    
    private fun buildDownloadUrl(model: LocalModel): String {
        return when (model.mirrorSource) {
            LocalModel.MirrorSource.MODEL_SCOPE -> {
                "https://modelscope.cn/api/v1/models/${model.name}/repo/files/main/model.gguf"
            }
            LocalModel.MirrorSource.QWEN_MIRROR -> {
                "https://qwen-mirror.example.com/models/${model.name}/model.gguf"
            }
            LocalModel.MirrorSource.MINICPM_MIRROR -> {
                "https://minicpm-mirror.example.com/models/${model.name}/model.gguf"
            }
        }
    }
    
    suspend fun cancelDownload(modelId: String) {
        
    }
}
