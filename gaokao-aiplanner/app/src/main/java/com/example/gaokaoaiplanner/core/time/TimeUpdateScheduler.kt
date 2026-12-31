package com.example.gaokaoaiplanner.core.time

import android.content.Context
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import java.util.concurrent.TimeUnit

object TimeUpdateScheduler {

    private const val WORKER_NAME = "TimeUpdateWorker"

    /**
     * 启动时间更新调度
     * 每15分钟执行一次时间场景检查和更新
     */
    fun start(context: Context) {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.NOT_REQUIRED) // 不需要网络
            .build()

        val workRequest = PeriodicWorkRequestBuilder<TimeUpdateWorker>(15, TimeUnit.MINUTES)
            .setConstraints(constraints)
            .build()

        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            WORKER_NAME,
            ExistingPeriodicWorkPolicy.UPDATE,
            workRequest
        )
    }

    /**
     * 取消时间更新调度
     */
    fun cancel(context: Context) {
        WorkManager.getInstance(context).cancelUniqueWork(WORKER_NAME)
    }
}
