package com.example.applicationfinal.ui;

import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.example.applicationfinal.R;

/** S15 服務詳情：每段可朗讀，固定顯示「有家人照顧也可以申請」「實際資格由照管專員評估」（FR-06-2、FR-06-3）。 */
public class ServiceDetailActivity extends BaseActivity {

    private static final int[] PARAS = {R.array.service0_paras, R.array.service1_paras, R.array.service2_paras, R.array.service3_paras};

    @Override
    protected void render() {
        if (!me.isCaregiver()) {
            finish();
            return;
        }
        if (!PrivateLock.isUnlocked(this)) {
            // 私人區：未解鎖就回小幫手，由小幫手要求解鎖
            finish();
            return;
        }
        int idx = Math.max(0, Math.min(3, getIntent().getIntExtra("service", 0)));
        String name = getResources().getStringArray(R.array.service_names)[idx];
        String[] paras = getResources().getStringArray(PARAS[idx]);

        LinearLayout top = Ui.vbox(this);
        StringBuilder all = new StringBuilder(name).append("。");
        for (String s : paras) all.append(s).append("。");
        all.append(getString(R.string.detail_family_ok)).append("。").append(getString(R.string.detail_assess));
        top.addView(topBar(HelperActivity.SERVICE_ICONS[idx] + " " + name, true,
                Ui.flat(this, "🔊 " + getString(R.string.detail_read_all), v -> speak(all.toString()))));
        top.addView(HelperActivity.privateBanner(this));

        LinearLayout p = page();

        // 強調框
        LinearLayout hl = Ui.vbox(this);
        hl.addView(Ui.text(this, "✅ " + getString(R.string.detail_family_ok), 20, 0xFF1E5E3B, true));
        hl.addView(Ui.text(this, "ℹ️ " + getString(R.string.detail_assess), 19, Ui.TEXT, false));
        View hlCard = Ui.cardWith(this, 0xFFE6F4EA, hl);
        add(p, hlCard, 8);

        for (String para : paras) {
            LinearLayout row = Ui.hbox(this);
            row.setGravity(android.view.Gravity.TOP);
            TextView t = Ui.body(this, para);
            row.addView(t, Ui.weight(1));
            row.addView(Ui.speaker(this, v -> speak(para)));
            add(p, row, 14);
        }

        add(p, Ui.primary(this, "📞 " + getString(R.string.call_1966), v -> HelperActivity.dial1966(this)), 24);
        if (idx == 3) {
            add(p, Ui.secondary(this, "💌 " + getString(R.string.detail_share_family), v -> RespiteCard.share(this)), 12);
            add(p, Ui.sub(this, getString(R.string.detail_share_note)), 4);
        }
        add(p, Ui.sub(this, getString(R.string.helper_source)), 16);
        setScreen(top, p, null, true);
    }
}
