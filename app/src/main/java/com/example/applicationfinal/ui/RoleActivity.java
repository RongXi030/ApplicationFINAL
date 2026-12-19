package com.example.applicationfinal.ui;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.text.InputFilter;
import android.text.InputType;
import android.view.Gravity;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import com.example.applicationfinal.R;
import com.example.applicationfinal.data.Models;
import com.example.applicationfinal.data.Prefs;
import com.example.applicationfinal.sync.Sync;
import com.example.applicationfinal.util.Tts;
import com.google.android.material.card.MaterialCardView;

/** S02 角色選擇：建立群組（照顧者）或用邀請碼加入（家人）。 */
public class RoleActivity extends BaseActivity {

    private int mode; // 0 未選、1 照顧者、2 家人
    private NamePicker selfPicker, elderPicker, famPicker;
    private EditText codeInput;

    @Override
    protected boolean needsUser() { return false; }

    @Override
    protected void render() {
        if (selfPicker != null) return; // 已建立畫面，保留輸入內容
        build();
    }

    private void build() {
        LinearLayout p = page();
        TextView title = Ui.h1(this, getString(R.string.role_title));
        add(p, title, 24);
        add(p, Ui.sub(this, getString(R.string.role_sub)), 8);

        // 照顧者卡片
        LinearLayout cg = Ui.vbox(this);
        cg.addView(Ui.text(this, "🧡  " + getString(R.string.role_caregiver), 22, Ui.TEXT, true));
        cg.addView(Ui.sub(this, getString(R.string.role_caregiver_desc)));
        LinearLayout cgForm = Ui.vbox(this);
        cgForm.addView(Ui.h2(this, getString(R.string.role_elder_q)), withTop(12));
        elderPicker = new NamePicker(this, getResources().getStringArray(R.array.elder_names), getString(R.string.role_custom_hint), 0);
        cgForm.addView(elderPicker);
        cgForm.addView(Ui.h2(this, getString(R.string.role_self_q)), withTop(12));
        selfPicker = new NamePicker(this, getResources().getStringArray(R.array.caregiver_names), getString(R.string.role_custom_hint), 0);
        cgForm.addView(selfPicker);
        cgForm.addView(Ui.primary(this, getString(R.string.role_create), v -> createGroup()), withTop(16));
        cg.addView(cgForm);
        MaterialCardView cgCard = Ui.cardWith(this, Ui.WHITE, cg);

        // 家人卡片
        LinearLayout fm = Ui.vbox(this);
        fm.addView(Ui.text(this, "👨‍👩‍👧  " + getString(R.string.role_family), 22, Ui.TEXT, true));
        fm.addView(Ui.sub(this, getString(R.string.role_family_desc)));
        LinearLayout fmForm = Ui.vbox(this);
        fmForm.addView(Ui.h2(this, getString(R.string.role_code_q)), withTop(12));
        LinearLayout codeRow = Ui.hbox(this);
        codeInput = new EditText(this);
        codeInput.setInputType(InputType.TYPE_CLASS_NUMBER);
        codeInput.setFilters(new InputFilter[]{new InputFilter.LengthFilter(6)});
        codeInput.setTextSize(30);
        codeInput.setLetterSpacing(0.4f);
        codeInput.setGravity(Gravity.CENTER);
        codeInput.setHint("000000");
        codeRow.addView(codeInput, Ui.weight(1));
        codeRow.addView(Ui.flat(this, getString(R.string.role_paste), v -> paste()));
        fmForm.addView(codeRow);
        fmForm.addView(Ui.h2(this, getString(R.string.role_fam_self_q)), withTop(12));
        famPicker = new NamePicker(this, getResources().getStringArray(R.array.family_names), getString(R.string.role_custom_hint), -1);
        fmForm.addView(famPicker);
        fmForm.addView(Ui.primary(this, getString(R.string.role_join), v -> join()), withTop(16));
        fm.addView(fmForm);
        MaterialCardView fmCard = Ui.cardWith(this, Ui.WHITE, fm);

        boolean hasGroup = db.group() != null;
        // 已有群組（示範：在同一支手機加入家人）時只顯示家人卡片
        if (!hasGroup) add(p, cgCard, 20);
        add(p, fmCard, 16);

        if (!hasGroup) {
            cgForm.setVisibility(android.view.View.GONE);
            fmForm.setVisibility(android.view.View.GONE);
            cgCard.setOnClickListener(v -> {
                mode = 1;
                cgForm.setVisibility(android.view.View.VISIBLE);
                fmForm.setVisibility(android.view.View.GONE);
                cgCard.setStrokeColor(Ui.PRIMARY);
                fmCard.setStrokeColor(Ui.LINE);
            });
            fmCard.setOnClickListener(v -> {
                mode = 2;
                fmForm.setVisibility(android.view.View.VISIBLE);
                cgForm.setVisibility(android.view.View.GONE);
                fmCard.setStrokeColor(Ui.PRIMARY);
                cgCard.setStrokeColor(Ui.LINE);
            });
        } else {
            add(p, Ui.sub(this, getString(R.string.role_demo_note)), 12);
            add(p, Ui.flat(this, getString(R.string.back), v -> finish()), 8);
        }
        setScreen(null, p, null, true);
    }

    private LinearLayout.LayoutParams withTop(int dp) {
        LinearLayout.LayoutParams lp = Ui.matchWrap();
        lp.topMargin = Ui.dp(this, dp);
        return lp;
    }

    private void paste() {
        ClipboardManager cm = getSystemService(ClipboardManager.class);
        ClipData clip = cm.getPrimaryClip();
        if (clip != null && clip.getItemCount() > 0) {
            CharSequence t = clip.getItemAt(0).coerceToText(this);
            java.util.regex.Matcher m = java.util.regex.Pattern.compile("\\d{6}").matcher(t);
            if (m.find()) {
                codeInput.setText(m.group());
                return;
            }
        }
        Toast.makeText(this, R.string.role_paste_none, Toast.LENGTH_SHORT).show();
    }

    /** 雲端模式：用邀請碼在 Firebase 找到群組並加入。 */
    private void joinCloud(String code) {
        if (code.length() != 6) {
            codeInput.setError(getString(R.string.role_code_bad));
            return;
        }
        String name = famPicker.value();
        if (name.isEmpty()) {
            Toast.makeText(this, R.string.role_need_name, Toast.LENGTH_SHORT).show();
            return;
        }
        android.app.ProgressDialog pd = android.app.ProgressDialog.show(this, null, getString(R.string.role_joining), true, false);
        Sync.get(this).join(code, name, Prefs.lang(this), result -> {
            pd.dismiss();
            if (result == Sync.OK) {
                Toast.makeText(this, getString(R.string.role_joined, db.group().elder), Toast.LENGTH_LONG).show();
                startActivity(new Intent(this, FamilyHomeActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
                finish();
            } else if (result == Sync.BAD_CODE) {
                codeInput.setError(getString(R.string.role_code_bad));
                Tts.speak(this, getString(R.string.role_code_bad), lang());
            } else {
                Ui.info(this, getString(R.string.role_family), getString(R.string.need_network));
            }
        });
    }

    private void createGroup() {
        String elder = elderPicker.value();
        String self = selfPicker.value();
        if (elder.isEmpty()) elder = getResources().getStringArray(R.array.elder_names)[0];
        if (self.isEmpty()) self = getString(R.string.role_caregiver_default);
        String lang = Prefs.lang(this, 0);
        long uid = db.createGroup(self, elder, lang);
        Prefs.setLang(this, uid, lang);
        Prefs.setCurrentUser(this, uid);
        Sync.get(this).createGroup(null); // 有 Firebase 時在背景建立雲端群組
        startActivity(new Intent(this, HomeActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        finish();
    }

    private void join() {
        String code = codeInput.getText().toString().trim();
        if (Sync.get(this).enabled()) {
            joinCloud(code);
            return;
        }
        if (db.group() == null) {
            Ui.info(this, getString(R.string.role_family), getString(R.string.role_no_group));
            return;
        }
        if (code.length() != 6 || !db.checkCode(code)) {
            codeInput.setError(getString(R.string.role_code_bad));
            Tts.speak(this, getString(R.string.role_code_bad), lang());
            return;
        }
        String name = famPicker.value();
        if (name.isEmpty()) {
            Toast.makeText(this, R.string.role_need_name, Toast.LENGTH_SHORT).show();
            return;
        }
        long uid = db.addUser(name, Models.ROLE_FAMILY, Prefs.lang(this), null);
        Prefs.setLang(this, uid, Prefs.lang(this));
        Prefs.setCurrentUser(this, uid);
        Toast.makeText(this, getString(R.string.role_joined, db.group().elder), Toast.LENGTH_LONG).show();
        startActivity(new Intent(this, FamilyHomeActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        finish();
    }
}
