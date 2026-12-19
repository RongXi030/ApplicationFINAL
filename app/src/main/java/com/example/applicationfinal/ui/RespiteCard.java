package com.example.applicationfinal.ui;

import android.widget.LinearLayout;
import android.widget.Toast;

import com.example.applicationfinal.R;
import com.example.applicationfinal.data.Db;
import com.example.applicationfinal.data.Prefs;
import com.example.applicationfinal.notify.Notifier;
import com.example.applicationfinal.util.ShareUtil;
import com.example.applicationfinal.util.Tts;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.util.Arrays;

/**
 * 給家人看的喘息服務說明卡（M08，FR-08-1）：用官方資訊替照顧者說話。
 * 只有照顧者主動按「分享」才會送出；內容只是一般說明，不會透露照顧者查了什麼。
 */
public final class RespiteCard {
    private RespiteCard() {}

    /** 照顧者選擇分享方式：LINE 圖卡或 App 群組。圖卡很小，直接在主執行緒產生。 */
    @android.annotation.SuppressLint("ThreadConstraint")
    public static void share(BaseActivity a) {
        String[] opts = {a.getString(R.string.card_share_line), a.getString(R.string.card_share_group)};
        new MaterialAlertDialogBuilder(a)
                .setTitle(R.string.card_share_who)
                .setItems(opts, (d, which) -> {
                    if (which == 0) {
                        String[] lines = a.getResources().getStringArray(R.array.card_lines);
                        ShareUtil.shareImage(a, ShareUtil.card(a.getString(R.string.card_title), a.getString(R.string.card_subtitle),
                                Arrays.asList(lines), Ui.ACCENT, a.getString(R.string.card_footer)), text(a));
                    } else {
                        Ui.confirm(a, a.getString(R.string.card_group_q), () -> {
                            Db.get(a).addShared("respite");
                            Notifier.toFamily(a, null, lc -> lc.getString(R.string.notif_card));
                            Toast.makeText(a, R.string.card_sent, Toast.LENGTH_SHORT).show();
                        });
                    }
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    private static String text(BaseActivity a) {
        StringBuilder sb = new StringBuilder(a.getString(R.string.card_title)).append("\n");
        for (String l : a.getResources().getStringArray(R.array.card_lines)) sb.append(l).append("\n");
        return sb.append(a.getString(R.string.card_footer)).toString();
    }

    /** 家人端查看收到的說明卡。 */
    public static void show(BaseActivity a) {
        LinearLayout l = Ui.vbox(a);
        l.setPadding(Ui.dp(a, 24), Ui.dp(a, 8), Ui.dp(a, 24), 0);
        for (String line : a.getResources().getStringArray(R.array.card_lines)) {
            l.addView(Ui.body(a, line), Ui.withMargins(Ui.matchWrap(), a, 0, 8, 0, 0));
        }
        l.addView(Ui.sub(a, a.getString(R.string.card_footer)), Ui.withMargins(Ui.matchWrap(), a, 0, 12, 0, 0));
        new MaterialAlertDialogBuilder(a)
                .setTitle("💌 " + a.getString(R.string.card_title))
                .setView(l)
                .setPositiveButton(R.string.ok, null)
                .setNeutralButton("🔊", (d, w) -> Tts.speak(a, text(a), Prefs.lang(a)))
                .show();
    }
}
