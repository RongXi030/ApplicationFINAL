package com.example.applicationfinal.notify

import android.Manifest
import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.applicationfinal.MainActivity
import com.example.applicationfinal.R
import com.example.applicationfinal.data.Db
import com.example.applicationfinal.data.Prefs
import com.example.applicationfinal.sync.Sync
import com.example.applicationfinal.util.Lang

/**
 * 推播（規格書第 7 節）。推播只送「照顧量」與「班表」；私人區事件不推給家人。
 * 連上雲端時通知會送到對方的手機；單機示範版所有成員在同一支手機，標題會加上「給〇〇」。
 */
object Notifier {
    const val CH_GROUP = "group"
    const val CH_PRIVATE = "private"

    fun interface Msg {
        /** 以收件人的語言產生內容。 */
        fun text(localized: Context): String
    }

    fun createChannels(c: Context) {
        if (Build.VERSION.SDK_INT < 26) return
        val nm = c.getSystemService(NotificationManager::class.java)
        val g = NotificationChannel(CH_GROUP, c.getString(R.string.ch_group), NotificationManager.IMPORTANCE_DEFAULT)
        val p = NotificationChannel(CH_PRIVATE, c.getString(R.string.ch_private), NotificationManager.IMPORTANCE_DEFAULT)
        p.lockscreenVisibility = Notification.VISIBILITY_PRIVATE
        nm.createNotificationChannel(g)
        nm.createNotificationChannel(p)
    }

    private fun allowed(c: Context): Boolean =
        Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(c, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED

    private fun open(c: Context): PendingIntent {
        val i = Intent(c, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
        return PendingIntent.getActivity(c, 0, i, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }

    /**
     * 送給一位成員；kind 為 Prefs.N_* 通知種類（收件人可各自關閉）。
     * 連上雲端時寫進群組的通知佇列，由對方手機顯示；單機示範版直接在這支手機顯示。
     */
    fun toUser(c: Context, uid: Long, kind: String?, msg: Msg) {
        if (uid == 0L) return
        val text = msg.text(Lang.forUser(c, uid))
        val sync = Sync.get(c)
        if (sync.connected()) sync.sendNotif(uid, kind, text)
        else postLocal(c, uid, kind, text)
    }

    /** 只在這支手機顯示（週報、前一天提醒這類由收件人自己的手機排程的通知）。 */
    fun local(c: Context, uid: Long, kind: String?, msg: Msg) {
        if (uid == 0L) return
        postLocal(c, uid, kind, msg.text(Lang.forUser(c, uid)))
    }

    /** 在這支手機顯示一則通知。示範版收件人不是目前使用者時，標題加上「給〇〇」。 */
    fun postLocal(c: Context, uid: Long, kind: String?, text: String?) {
        if (!allowed(c) || text == null) return
        if (kind != null && !Prefs.notif(c, uid, kind)) return
        val u = Db.get(c).user(uid)
        val lc = Lang.forUser(c, uid)
        var title = lc.getString(R.string.app_name)
        if (u != null && uid != Prefs.currentUserId(c)) title = lc.getString(R.string.notif_to, u.nickname) + "　" + title
        val n = NotificationCompat.Builder(c, CH_GROUP)
            .setSmallIcon(R.drawable.ic_notify)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(open(c))
            .setAutoCancel(true)
            .build()
        post(c, n)
    }

    /** 送給所有家人（不含照顧者）。 */
    fun toFamily(c: Context, kind: String?, msg: Msg) {
        val fam = Db.get(c).familyMembers()
        for (u in fam) toUser(c, u.id, kind, msg)
    }

    /** 疲勞提醒：只給照顧者，鎖定畫面與通知內容都只顯示「你有一則新提醒」（FR-05-5、NFR-10）。 */
    fun privateReminder(c: Context, caregiverId: Long) {
        if (!allowed(c)) return
        val lc = Lang.forUser(c, caregiverId)
        val text = lc.getString(R.string.notif_private)
        val pub = NotificationCompat.Builder(c, CH_PRIVATE)
            .setSmallIcon(R.drawable.ic_notify)
            .setContentTitle(lc.getString(R.string.app_name))
            .setContentText(text)
            .build()
        val n = NotificationCompat.Builder(c, CH_PRIVATE)
            .setSmallIcon(R.drawable.ic_notify)
            .setContentTitle(lc.getString(R.string.app_name))
            .setContentText(text)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(pub)
            .setContentIntent(open(c))
            .setAutoCancel(true)
            .build()
        post(c, n)
    }

    private var nextId = (System.currentTimeMillis() % 100000).toInt()

    @SuppressLint("MissingPermission")
    private fun post(c: Context, n: Notification) {
        try {
            NotificationManagerCompat.from(c).notify(nextId++, n)
        } catch (ignored: SecurityException) {
        }
    }
}
