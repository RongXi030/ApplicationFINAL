package com.example.applicationfinal;

import android.app.Application;

import com.example.applicationfinal.data.Db;
import com.example.applicationfinal.notify.Alarms;
import com.example.applicationfinal.notify.Notifier;
import com.example.applicationfinal.sync.NotifWorker;
import com.example.applicationfinal.sync.Sync;
import com.example.applicationfinal.util.Tts;

public class CareApp extends Application {
    @Override
    public void onCreate() {
        super.onCreate();
        Notifier.createChannels(this);
        Tts.init(this);
        Sync sync = Sync.get(this);
        if (sync.enabled()) {
            sync.start();
            NotifWorker.schedule(this);
        }
        if (Db.get(this).group() != null) {
            Db.get(this).extendSeries();
            Alarms.rescheduleAll(this);
            Alarms.catchUpWeekly(this);
        }
    }
}
