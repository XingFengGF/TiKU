package com.example.gaokaoaiplanner.core.time

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.gaokaoaiplanner.GaokaoAIPlannerApp
import com.example.gaokaoaiplanner.data.local.entity.SystemConfig

class TimeUpdateWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        try {
            val app = GaokaoAIPlannerApp.instance
            val currentScene = TimeManager.getCurrentTimeScene()

            app.systemConfigRepository.updateTimeScene(currentScene)

            return Result.success()
        } catch (e: Exception) {
            return Result.retry()
        }
    }
}
