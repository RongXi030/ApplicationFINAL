package com.example.applicationfinal.ui;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;

import com.example.applicationfinal.R;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

/** 以程式碼建立畫面的小工具。字級最小 18sp、主要按鈕至少 56dp（規格書 6.0）。 */
public final class Ui {
    private Ui() {}

    public static final int PRIMARY = 0xFF2E7D6B;
    public static final int PRIMARY_LIGHT = 0xFFE3F1EC;
    public static final int ACCENT = 0xFFE07A2E;
    public static final int ACCENT_LIGHT = 0xFFFDEEDF;
    public static final int BG = 0xFFFAF7F2;
    public static final int TEXT = 0xFF1F2421;
    public static final int SUB = 0xFF5B635F;
    public static final int LINE = 0xFFE2DED7;
    public static final int WHITE = 0xFFFFFFFF;
    public static final int NIGHT_BG = 0xFF11161C;
    public static final int NIGHT_CARD = 0xFF1F2933;
    public static final int NIGHT_TEXT = 0xFFFFE9A8;
    public static final int GRAY_SLOT = 0xFFE6E6E6;
    public static final int GREEN_SLOT = 0xFFCDEBD9;
    public static final int DONE_SLOT = 0xFFF1F5F2;
    public static final int DANGER = 0xFFC0392B;

    public static int dp(Context c, float v) {
        return Math.round(v * c.getResources().getDisplayMetrics().density);
    }

    public static TextView text(Context c, CharSequence s, float sp, int color, boolean bold) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setLineSpacing(0, 1.15f);
        return t;
    }

    public static TextView body(Context c, CharSequence s) { return text(c, s, 18, TEXT, false); }

    public static TextView h1(Context c, CharSequence s) { return text(c, s, 24, TEXT, true); }

    public static TextView h2(Context c, CharSequence s) { return text(c, s, 20, TEXT, true); }

    public static TextView sub(Context c, CharSequence s) { return text(c, s, 18, SUB, false); }

    public static LinearLayout vbox(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    public static LinearLayout hbox(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.HORIZONTAL);
        l.setGravity(Gravity.CENTER_VERTICAL);
        l.setBaselineAligned(false); // 避免多行文字被裁切
        return l;
    }

    public static LinearLayout.LayoutParams lp(int w, int h) { return new LinearLayout.LayoutParams(w, h); }

    public static LinearLayout.LayoutParams matchWrap() {
        return new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    public static LinearLayout.LayoutParams weight(float w) {
        return new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, w);
    }

    public static LinearLayout.LayoutParams withMargins(LinearLayout.LayoutParams p, Context c, int l, int t, int r, int b) {
        p.setMargins(dp(c, l), dp(c, t), dp(c, r), dp(c, b));
        return p;
    }

    /** 主要按鈕（實心）。 */
    public static MaterialButton primary(Context c, CharSequence label, View.OnClickListener l) {
        MaterialButton b = new MaterialButton(c);
        b.setText(label);
        b.setTextSize(20);
        b.setMinHeight(dp(c, 56));
        b.setCornerRadius(dp(c, 14));
        b.setBackgroundTintList(ColorStateList.valueOf(PRIMARY));
        b.setTextColor(WHITE);
        b.setAllCaps(false);
        b.setOnClickListener(l);
        return b;
    }

    /** 次要按鈕（外框）。 */
    public static MaterialButton secondary(Context c, CharSequence label, View.OnClickListener l) {
        MaterialButton b = new MaterialButton(c, null, com.google.android.material.R.attr.materialButtonOutlinedStyle);
        b.setText(label);
        b.setTextSize(20);
        b.setMinHeight(dp(c, 56));
        b.setCornerRadius(dp(c, 14));
        b.setTextColor(PRIMARY);
        b.setStrokeColor(ColorStateList.valueOf(PRIMARY));
        b.setStrokeWidth(dp(c, 2));
        b.setAllCaps(false);
        b.setOnClickListener(l);
        return b;
    }

    /** 文字按鈕（小）。 */
    public static MaterialButton flat(Context c, CharSequence label, View.OnClickListener l) {
        MaterialButton b = new MaterialButton(c, null, com.google.android.material.R.attr.borderlessButtonStyle);
        b.setText(label);
        b.setTextSize(18);
        b.setTextColor(PRIMARY);
        b.setAllCaps(false);
        b.setMinHeight(dp(c, 48));
        b.setOnClickListener(l);
        return b;
    }

    /** 喇叭朗讀小按鈕。 */
    public static MaterialButton speaker(Context c, View.OnClickListener l) {
        MaterialButton b = flat(c, "🔊", l);
        b.setTextSize(22);
        b.setContentDescription(c.getString(R.string.a11y_speak));
        b.setMinWidth(dp(c, 48));
        b.setPadding(dp(c, 8), 0, dp(c, 8), 0);
        return b;
    }

    public static MaterialCardView card(Context c, int bg) {
        MaterialCardView card = new MaterialCardView(c);
        card.setRadius(dp(c, 18));
        card.setCardBackgroundColor(bg);
        card.setCardElevation(0);
        card.setStrokeColor(LINE);
        card.setStrokeWidth(dp(c, 1));
        card.setUseCompatPadding(false);
        return card;
    }

    /** 包一層卡片並留內距。 */
    public static MaterialCardView cardWith(Context c, int bg, View inner) {
        MaterialCardView card = card(c, bg);
        int p = dp(c, 16);
        inner.setPadding(p, p, p, p);
        card.addView(inner);
        return card;
    }

    public static GradientDrawable rounded(int color, float radiusPx) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(radiusPx);
        return g;
    }

    public static View gap(Context c, int dpH) {
        View v = new View(c);
        v.setLayoutParams(new LinearLayout.LayoutParams(1, dp(c, dpH)));
        return v;
    }

    public static View divider(Context c) {
        View v = new View(c);
        v.setBackgroundColor(LINE);
        v.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(c, 1)));
        return v;
    }

    /** 會送出資料給別人的動作一律跳確認視窗（規格書 6.0）。 */
    public static void confirm(Context c, CharSequence msg, Runnable ok) {
        AlertDialog d = new MaterialAlertDialogBuilder(c)
                .setMessage(msg)
                .setPositiveButton(R.string.ok, (x, y) -> ok.run())
                .setNegativeButton(R.string.cancel, null)
                .show();
        enlarge(d);
    }

    public static void info(Context c, CharSequence title, CharSequence msg) {
        AlertDialog d = new MaterialAlertDialogBuilder(c).setTitle(title).setMessage(msg)
                .setPositiveButton(R.string.ok, null).show();
        enlarge(d);
    }

    public static void enlarge(AlertDialog d) {
        TextView m = d.findViewById(android.R.id.message);
        if (m != null) m.setTextSize(19);
    }
}
