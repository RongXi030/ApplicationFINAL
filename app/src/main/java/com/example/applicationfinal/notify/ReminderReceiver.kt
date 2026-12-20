package com.example.applicationfinal.notify

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, intent: Intent) {
        val a = intent.action
        if (Alarms.ACTION_WEEKLY == a) {
            Alarms.catchUpWeekly(c)
            Alarms.scheduleWeekly(c)
        } else if (Alarms.ACTION_DAY_BEFORE == a) {
            Alarms.fireDayBefore(c, intent.getLongExtra("slot", 0))
        } else if (Intent.ACTION_BOOT_COMPLETED == a) {
            Alarms.rescheduleAll(c)
        }
    }
}
