package com.example.applicationfinal.sync

import android.content.Context
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequest
import androidx.work.WorkManager
import androidx.work.Worker
import androidx.work.WorkerParameters
import java.util.concurrent.TimeUnit

/**
 * App 沒開時，每 15 分鐘到雲端取回給自己的通知（免費方案沒有伺服器推播，用這個代替）。
 * App 開著時由 Sync 的即時監聽處理。
 */
class NotifWorker(c: Context, p: WorkerParameters) : Worker(c, p) {

    companion object {
        fun schedule(c: Context) {
            val req = PeriodicWorkRequest.Builder(NotifWorker::class.java, 15, TimeUnit.MINUTES)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .build()
            WorkManager.getInstance(c).enqueueUniquePeriodicWork("notifs", ExistingPeriodicWorkPolicy.KEEP, req)
        }
    }

    override fun doWork(): Result {
        return try {
            Sync.get(applicationContext).pullNotifsBlocking()
            Result.success()
        } catch (e: Exception) {
            Result.retry()
        }
    }
}
