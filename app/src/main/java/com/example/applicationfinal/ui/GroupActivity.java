package com.example.applicationfinal.ui;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import com.example.applicationfinal.R;
import com.example.applicationfinal.data.Models;
import com.example.applicationfinal.util.DateUtil;
import com.example.applicationfinal.util.ShareUtil;

/** S08 家人群組：邀請碼（6 碼、7 天有效）與成員管理（M03）。 */
public class GroupActivity extends BaseActivity {

    @Override
    protected void render() {
        if (!me.isCaregiver()) {
            finish();
            return;
        }
        Models.Group g = db.group();
        LinearLayout p = page();
        boolean expired = g.code == null || System.currentTimeMillis() >= g.codeExpiry;

        LinearLayout codeBox = Ui.vbox(this);
        codeBox.setGravity(Gravity.CENTER_HORIZONTAL);
        codeBox.addView(Ui.sub(this, getString(R.string.group_code_label)));
        if (expired) {
            codeBox.addView(Ui.body(this, getString(R.string.group_code_expired)));
            codeBox.addView(Ui.primary(this, getString(R.string.group_generate), v -> {
                db.regenerateCode();
                render();
            }), Ui.withMargins(Ui.matchWrap(), this, 0, 12, 0, 0));
        } else {
            LinearLayout codeRow = Ui.hbox(this);
            codeRow.setGravity(Gravity.CENTER);
            TextView code = Ui.text(this, g.code.substring(0, 3) + " " + g.code.substring(3), 44, Ui.PRIMARY, true);
            code.setLetterSpacing(0.15f);
            codeRow.addView(code);
            codeRow.addView(Ui.flat(this, getString(R.string.copy), v -> {
                getSystemService(ClipboardManager.class).setPrimaryClip(ClipData.newPlainText("code", g.code));
                Toast.makeText(this, R.string.copied, Toast.LENGTH_SHORT).show();
            }));
            codeBox.addView(codeRow);
            codeBox.addView(Ui.sub(this, getString(R.string.group_code_expiry, DateUtil.ymd(g.codeExpiry))));
            codeBox.addView(Ui.primary(this, getString(R.string.group_share_line), v ->
                    Ui.confirm(this, getString(R.string.group_share_q), () ->
                            ShareUtil.shareText(this, getString(R.string.group_invite_text, g.elder, g.code)))),
                    Ui.withMargins(Ui.matchWrap(), this, 0, 12, 0, 0));
            codeBox.addView(Ui.flat(this, getString(R.string.group_regenerate), v ->
                    Ui.confirm(this, getString(R.string.group_regenerate_q), () -> {
                        db.regenerateCode();
                        render();
                    })));
        }
        add(p, Ui.cardWith(this, Ui.WHITE, codeBox), 8);
        add(p, Ui.sub(this, getString(R.string.group_privacy_note)), 12);

        add(p, Ui.h2(this, getString(R.string.group_members)), 20);
        for (Models.User u : db.users()) {
            LinearLayout row = Ui.hbox(this);
            row.setPadding(Ui.dp(this, 14), Ui.dp(this, 8), Ui.dp(this, 4), Ui.dp(this, 8));
            row.setBackground(Ui.rounded(Ui.WHITE, Ui.dp(this, 14)));
            row.setMinimumHeight(Ui.dp(this, 60));
            String role = u.isCaregiver() ? getString(R.string.role_caregiver) : getString(R.string.role_family_short);
            row.addView(Ui.text(this, (u.isCaregiver() ? "🧡 " : "👤 ") + u.nickname + "（" + role + "）", 19, Ui.TEXT, false), Ui.weight(1));
            if (!u.isCaregiver()) {
                TextView rm = Ui.flat(this, getString(R.string.remove), v ->
                        Ui.confirm(this, getString(R.string.group_remove_q, u.nickname), () -> {
                            db.removeUser(u.id);
                            render();
                        }));
                rm.setTextColor(Ui.DANGER);
                row.addView(rm);
            }
            add(p, row, 8);
        }
        if (db.familyMembers().isEmpty()) add(p, Ui.sub(this, getString(R.string.group_no_members)), 8);

        add(p, Ui.divider(this), 24);
        if (com.example.applicationfinal.sync.Sync.get(this).connected()) {
            add(p, Ui.sub(this, getString(R.string.group_cloud_note)), 12);
        } else {
            add(p, Ui.sub(this, getString(R.string.demo_join_note)), 12);
            add(p, Ui.secondary(this, getString(R.string.demo_join), v -> startActivity(new Intent(this, RoleActivity.class))), 8);
        }

        setScreen(topBar(getString(R.string.group_title), true), p, null, true);
    }
}
