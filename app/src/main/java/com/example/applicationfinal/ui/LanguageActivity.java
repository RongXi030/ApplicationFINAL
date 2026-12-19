package com.example.applicationfinal.ui;

import android.content.Intent;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.example.applicationfinal.data.Prefs;
import com.example.applicationfinal.util.Tts;
import com.google.android.material.button.MaterialButton;

/** S01 語言選擇（首次開啟）。 */
public class LanguageActivity extends BaseActivity {

    @Override
    protected boolean needsUser() { return false; }

    @Override
    protected void render() {
        LinearLayout p = page();
        p.setGravity(Gravity.CENTER);
        TextView t = Ui.text(this, "請選擇語言\nVui lòng chọn ngôn ngữ", 26, Ui.TEXT, true);
        t.setGravity(Gravity.CENTER);
        add(p, t, 48);
        add(p, langRow("中文", "zh", "請選擇語言"), 40);
        add(p, langRow("Tiếng Việt", "vi", "Vui lòng chọn ngôn ngữ"), 20);
        setScreen(null, p, null, true);
    }

    private LinearLayout langRow(String label, String lang, String speakText) {
        LinearLayout row = Ui.hbox(this);
        MaterialButton b = Ui.primary(this, label, v -> choose(lang));
        b.setTextSize(26);
        b.setMinHeight(Ui.dp(this, 88));
        row.addView(b, Ui.weight(1));
        MaterialButton s = Ui.speaker(this, v -> Tts.speak(this, speakText, lang));
        row.addView(s, Ui.lp(Ui.dp(this, 64), Ui.dp(this, 64)));
        return row;
    }

    private void choose(String lang) {
        Prefs.setLang(this, 0, lang);
        startActivity(new Intent(this, RoleActivity.class));
        finish();
    }
}
