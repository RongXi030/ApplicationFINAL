package com.example.applicationfinal.notify;

import android.Manifest;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;

import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;
import androidx.core.content.ContextCompat;

import com.example.applicationfinal.MainActivity;
import com.example.applicationfinal.R;
import com.example.applicationfinal.data.Db;
import com.example.applicationfinal.data.Models;
import com.example.applicationfinal.data.Prefs;
import com.example.applicationfinal.sync.Sync;
import com.example.applicationfinal.util.Lang;

import java.util.List;

/**
 * 推播（規格書第 7 節）。推播只送「照顧量」與「班表」；私人區事件不推給家人。
 * 連上雲端時通知會送到對方的手機；單機示範版所有成員在同一支手機，標題會加上「給〇〇」。
 */
public final class Notifier {
    private Notifier() {}

    public static final String CH_GROUP = "group";
    public static final String CH_PRIVATE = "private";

    public interface Msg {
        /** 以收件人的語言產生內容。 */
        String text(Context localized);
    }

    public static void createChannels(Context c) {
        if (Build.VERSION.SDK_INT < 26) return;
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        NotificationChannel g = new NotificationChannel(CH_GROUP, c.getString(R.string.ch_group), NotificationManager.IMPORTANCE_DEFAULT);
        NotificationChannel p = new NotificationChannel(CH_PRIVATE, c.getString(R.string.ch_private), NotificationManager.IMPORTANCE_DEFAULT);
        p.setLockscreenVisibility(Notification.VISIBILITY_PRIVATE);
        nm.createNotificationChannel(g);
        nm.createNotificationChannel(p);
    }

    private static boolean allowed(Context c) {
        return Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(c, Manifest.permission.POST_NOTIFICATIONS)
                == PackageManager.PERMISSION_GRANTED;
    }

    private static PendingIntent open(Context c) {
        Intent i = new Intent(c, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        return PendingIntent.getActivity(c, 0, i, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
    }

    /**
     * 送給一位成員；kind 為 Prefs.N_* 通知種類（收件人可各自關閉）。
     * 連上雲端時寫進群組的通知佇列，由對方手機顯示；單機示範版直接在這支手機顯示。
     */
    public static void toUser(Context c, long uid, String kind, Msg msg) {
        if (uid == 0) return;
        String text = msg.text(Lang.forUser(c, uid));
        Sync sync = Sync.get(c);
        if (sync.connected()) sync.sendNotif(uid, kind, text);
        else postLocal(c, uid, kind, text);
    }

    /** 只在這支手機顯示（週報、前一天提醒這類由收件人自己的手機排程的通知）。 */
    public static void local(Context c, long uid, String kind, Msg msg) {
        if (uid == 0) return;
        postLocal(c, uid, kind, msg.text(Lang.forUser(c, uid)));
    }

    /** 在這支手機顯示一則通知。示範版收件人不是目前使用者時，標題加上「給〇〇」。 */
    public static void postLocal(Context c, long uid, String kind, String text) {
        if (!allowed(c) || text == null) return;
        if (kind != null && !Prefs.notif(c, uid, kind)) return;
        Models.User u = Db.get(c).user(uid);
        Context lc = Lang.forUser(c, uid);
        String title = lc.getString(R.string.app_name);
        if (u != null && uid != Prefs.currentUserId(c)) title = lc.getString(R.string.notif_to, u.nickname) + "　" + title;
        Notification n = new NotificationCompat.Builder(c, CH_GROUP)
                .setSmallIcon(R.drawable.ic_notify)
                .setContentTitle(title)
                .setContentText(text)
                .setStyle(new NotificationCompat.BigTextStyle().bigText(text))
                .setContentIntent(open(c))
                .setAutoCancel(true)
                .build();
        post(c, n);
    }

    /** 送給所有家人（不含照顧者）。 */
    public static void toFamily(Context c, String kind, Msg msg) {
        List<Models.User> fam = Db.get(c).familyMembers();
        for (Models.User u : fam) toUser(c, u.id, kind, msg);
    }

    /** 疲勞提醒：只給照顧者，鎖定畫面與通知內容都只顯示「你有一則新提醒」（FR-05-5、NFR-10）。 */
    public static void privateReminder(Context c, long caregiverId) {
        if (!allowed(c)) return;
        Context lc = Lang.forUser(c, caregiverId);
        String text = lc.getString(R.string.notif_private);
        Notification pub = new NotificationCompat.Builder(c, CH_PRIVATE)
                .setSmallIcon(R.drawable.ic_notify)
                .setContentTitle(lc.getString(R.string.app_name))
                .setContentText(text)
                .build();
        Notification n = new NotificationCompat.Builder(c, CH_PRIVATE)
                .setSmallIcon(R.drawable.ic_notify)
                .setContentTitle(lc.getString(R.string.app_name))
                .setContentText(text)
                .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
                .setPublicVersion(pub)
                .setContentIntent(open(c))
                .setAutoCancel(true)
                .build();
        post(c, n);
    }

    private static int nextId = (int) (System.currentTimeMillis() % 100000);

    @SuppressWarnings("MissingPermission")
    private static void post(Context c, Notification n) {
        try {
            NotificationManagerCompat.from(c).notify(nextId++, n);
        } catch (SecurityException ignored) {
        }
    }
}
