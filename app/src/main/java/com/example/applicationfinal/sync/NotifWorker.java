package com.example.applicationfinal.sync;

import android.content.Context;

import androidx.annotation.NonNull;
import androidx.work.Constraints;
import androidx.work.ExistingPeriodicWorkPolicy;
import androidx.work.NetworkType;
import androidx.work.PeriodicWorkRequest;
import androidx.work.WorkManager;
import androidx.work.Worker;
import androidx.work.WorkerParameters;

import java.util.concurrent.TimeUnit;

/**
 * App 沒開時，每 15 分鐘到雲端取回給自己的通知（免費方案沒有伺服器推播，用這個代替）。
 * App 開著時由 Sync 的即時監聽處理。
 */
public class NotifWorker extends Worker {

    public NotifWorker(@NonNull Context c, @NonNull WorkerParameters p) {
        super(c, p);
    }

    public static void schedule(Context c) {
        PeriodicWorkRequest req = new PeriodicWorkRequest.Builder(NotifWorker.class, 15, TimeUnit.MINUTES)
                .setConstraints(new Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .build();
        WorkManager.getInstance(c).enqueueUniquePeriodicWork("notifs", ExistingPeriodicWorkPolicy.KEEP, req);
    }

    @NonNull
    @Override
    public Result doWork() {
        try {
            Sync.get(getApplicationContext()).pullNotifsBlocking();
            return Result.success();
        } catch (Exception e) {
            return Result.retry();
        }
    }
}
