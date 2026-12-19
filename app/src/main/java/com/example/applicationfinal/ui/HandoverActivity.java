package com.example.applicationfinal.ui;

import android.text.TextUtils;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;

import com.example.applicationfinal.R;
import com.example.applicationfinal.data.Models;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.button.MaterialButtonToggleGroup;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.floatingactionbutton.ExtendedFloatingActionButton;

import java.util.ArrayList;
import java.util.List;

/** S17 交接筆記（M09）：照顧者用勾選＋短句範本填寫；家人只能查看。 */
public class HandoverActivity extends BaseActivity {

    private static final int[] TEMPLATES = {R.array.tpl_habit, R.array.tpl_med, R.array.tpl_caution};
    private static final String[] CAT_ICONS = {"🙂", "💊", "⚠️"};

    @Override
    protected void render() {
        String[] cats = getResources().getStringArray(R.array.note_categories);
        List<Models.Note> notes = db.notes();
        LinearLayout p = page();
        add(p, Ui.sub(this, getString(me.isCaregiver() ? R.string.notes_intro_cg : R.string.notes_intro_fam, db.group().elder)), 4);
        if (notes.isEmpty()) add(p, Ui.body(this, getString(R.string.notes_empty)), 20);

        for (int c = 0; c < cats.length; c++) {
            List<Models.Note> inCat = new ArrayList<>();
            for (Models.Note n : notes) if (n.category == c) inCat.add(n);
            if (inCat.isEmpty()) continue;
            add(p, Ui.h2(this, CAT_ICONS[c] + " " + cats[c]), 20);
            for (Models.Note n : inCat) {
                LinearLayout row = Ui.hbox(this);
                row.setPadding(Ui.dp(this, 14), Ui.dp(this, 8), Ui.dp(this, 4), Ui.dp(this, 8));
                row.setBackground(Ui.rounded(Ui.WHITE, Ui.dp(this, 14)));
                row.addView(Ui.body(this, n.content), Ui.weight(1));
                row.addView(Ui.speaker(this, v -> speak(cats[n.category] + "。" + n.content)));
                if (me.isCaregiver()) {
                    row.addView(Ui.flat(this, "✏️", v -> edit(n)));
                    TextView del = Ui.flat(this, "🗑️", v -> Ui.confirm(this, getString(R.string.notes_delete_q), () -> {
                        db.deleteNote(n.id);
                        render();
                    }));
                    del.setContentDescription(getString(R.string.delete));
                    row.addView(del);
                }
                add(p, row, 8);
            }
        }
        if (me.isCaregiver()) p.addView(Ui.gap(this, 80));

        setScreen(topBar(getString(R.string.notes_title), me.isCaregiver()), p, me.isCaregiver() ? null : NAV_NOTES, true);

        if (me.isCaregiver()) {
            ExtendedFloatingActionButton fab = new ExtendedFloatingActionButton(this);
            fab.setText(getString(R.string.notes_add));
            fab.setTextSize(19);
            fab.setIconResource(android.R.drawable.ic_input_add);
            fab.setOnClickListener(v -> edit(null));
            FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM | Gravity.END);
            lp.setMargins(0, 0, Ui.dp(this, 16), Ui.dp(this, 24));
            root.addView(fab, lp);
        }
    }

    private void edit(Models.Note existing) {
        String[] cats = getResources().getStringArray(R.array.note_categories);
        LinearLayout l = Ui.vbox(this);
        l.setPadding(Ui.dp(this, 20), Ui.dp(this, 8), Ui.dp(this, 20), 0);
        MaterialButtonToggleGroup tg = new MaterialButtonToggleGroup(this);
        tg.setSingleSelection(true);
        tg.setSelectionRequired(true);
        for (int i = 0; i < cats.length; i++) {
            MaterialButton b = new MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle);
            b.setId(200 + i);
            b.setText(cats[i]);
            b.setTextSize(17);
            b.setCheckable(true);
            b.setPadding(0, 0, 0, 0);
            tg.addView(b, Ui.weight(1));
        }
        l.addView(tg, Ui.matchWrap());
        LinearLayout checks = Ui.vbox(this);
        l.addView(Ui.sub(this, getString(R.string.notes_pick)), Ui.withMargins(Ui.matchWrap(), this, 0, 12, 0, 0));
        l.addView(checks);
        EditText extra = new EditText(this);
        extra.setHint(R.string.notes_extra_hint);
        extra.setTextSize(18);
        l.addView(extra, Ui.withMargins(Ui.matchWrap(), this, 0, 8, 0, 0));

        List<CheckBox> boxes = new ArrayList<>();
        int[] sel = {existing != null ? existing.category : 0};
        Runnable fill = () -> {
            checks.removeAllViews();
            boxes.clear();
            int cat = sel[0];
            for (String t : getResources().getStringArray(TEMPLATES[cat])) {
                CheckBox cb = new CheckBox(this);
                cb.setText(t);
                cb.setTextSize(18);
                cb.setMinHeight(Ui.dp(this, 48));
                checks.addView(cb);
                boxes.add(cb);
            }
        };
        tg.check(200 + sel[0]);
        fill.run();
        for (int i = 0; i < cats.length; i++) {
            final int idx = i;
            tg.getChildAt(i).setOnClickListener(v -> {
                sel[0] = idx;
                fill.run();
            });
        }
        if (existing != null) {
            // 編輯：勾回範本句，其餘放到自由文字
            List<String> rest = new ArrayList<>();
            for (String part : existing.content.split("、")) {
                boolean matched = false;
                for (CheckBox cb : boxes) {
                    if (cb.getText().toString().equals(part)) {
                        cb.setChecked(true);
                        matched = true;
                    }
                }
                if (!matched) rest.add(part);
            }
            extra.setText(TextUtils.join("、", rest));
        }

        ScrollView sv = new ScrollView(this);
        sv.addView(l);
        AlertDialog d = new MaterialAlertDialogBuilder(this)
                .setTitle(existing == null ? R.string.notes_add : R.string.notes_edit)
                .setView(sv)
                .setPositiveButton(R.string.save, null)
                .setNegativeButton(R.string.cancel, null)
                .show();
        d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            List<String> parts = new ArrayList<>();
            for (CheckBox cb : boxes) if (cb.isChecked()) parts.add(cb.getText().toString());
            String e = extra.getText().toString().trim();
            if (!e.isEmpty()) parts.add(e);
            if (parts.isEmpty()) {
                Toast.makeText(this, R.string.notes_need, Toast.LENGTH_SHORT).show();
                return;
            }
            db.saveNote(existing == null ? 0 : existing.id, sel[0], TextUtils.join("、", parts));
            d.dismiss();
            render();
        });
    }
}
