package com.example.applicationfinal.notify;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

public class ReminderReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context c, Intent intent) {
        String a = intent.getAction();
        if (Alarms.ACTION_WEEKLY.equals(a)) {
            Alarms.catchUpWeekly(c);
            Alarms.scheduleWeekly(c);
        } else if (Alarms.ACTION_DAY_BEFORE.equals(a)) {
            Alarms.fireDayBefore(c, intent.getLongExtra("slot", 0));
        } else if (Intent.ACTION_BOOT_COMPLETED.equals(a)) {
            Alarms.rescheduleAll(c);
        }
    }
}
