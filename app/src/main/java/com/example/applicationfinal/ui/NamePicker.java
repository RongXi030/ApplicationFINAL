package com.example.applicationfinal.ui;

import android.content.Context;
import android.text.InputType;
import android.widget.EditText;
import android.widget.LinearLayout;

import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;

/** 稱呼選擇：預設選項一點就好，也可以自己輸入（NFR-03）。 */
public class NamePicker extends LinearLayout {
    private final ChipGroup group;
    private final EditText custom;
    private final String[] options;

    public NamePicker(Context c, String[] options, String hint, int defaultIndex) {
        super(c);
        setOrientation(VERTICAL);
        this.options = options;
        group = new ChipGroup(c);
        group.setSingleSelection(true);
        group.setSelectionRequired(false);
        for (int i = 0; i < options.length; i++) {
            Chip chip = new Chip(c);
            chip.setText(options[i]);
            chip.setTextSize(18);
            chip.setCheckable(true);
            chip.setId(1000 + i);
            chip.setMinHeight(Ui.dp(c, 48));
            group.addView(chip);
        }
        if (defaultIndex >= 0) group.check(1000 + defaultIndex);
        addView(group);
        custom = new EditText(c);
        custom.setHint(hint);
        custom.setTextSize(18);
        custom.setSingleLine();
        custom.setInputType(InputType.TYPE_CLASS_TEXT);
        custom.setOnFocusChangeListener((v, f) -> { if (f) group.clearCheck(); });
        group.setOnCheckedStateChangeListener((g, ids) -> { if (!ids.isEmpty()) custom.setText(""); });
        addView(custom, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));
    }

    /** 選取的稱呼；都沒有選則回傳空字串。 */
    public String value() {
        String t = custom.getText().toString().trim();
        if (!t.isEmpty()) return t;
        int id = group.getCheckedChipId();
        if (id >= 1000 && id < 1000 + options.length) return options[id - 1000];
        return "";
    }

    public void setValue(String v) {
        for (int i = 0; i < options.length; i++) {
            if (options[i].equals(v)) {
                group.check(1000 + i);
                return;
            }
        }
        group.clearCheck();
        custom.setText(v);
    }
}
