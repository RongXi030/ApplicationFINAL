package com.example.applicationfinal.ui

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import com.example.applicationfinal.R
import com.google.android.material.button.MaterialButton
import com.google.android.material.card.MaterialCardView
import com.google.android.material.dialog.MaterialAlertDialogBuilder

/** 以程式碼建立畫面的小工具。字級最小 18sp、主要按鈕至少 56dp（規格書 6.0）。 */
object Ui {
    const val PRIMARY = 0xFF2E7D6B.toInt()
    const val PRIMARY_LIGHT = 0xFFE3F1EC.toInt()
    const val ACCENT = 0xFFE07A2E.toInt()
    const val ACCENT_LIGHT = 0xFFFDEEDF.toInt()
    const val BG = 0xFFFAF7F2.toInt()
    const val TEXT = 0xFF1F2421.toInt()
    const val SUB = 0xFF5B635F.toInt()
    const val LINE = 0xFFE2DED7.toInt()
    const val WHITE = 0xFFFFFFFF.toInt()
    const val NIGHT_BG = 0xFF11161C.toInt()
    const val NIGHT_CARD = 0xFF1F2933.toInt()
    const val NIGHT_TEXT = 0xFFFFE9A8.toInt()
    const val GRAY_SLOT = 0xFFE6E6E6.toInt()
    const val GREEN_SLOT = 0xFFCDEBD9.toInt()
    const val DONE_SLOT = 0xFFF1F5F2.toInt()
    const val DANGER = 0xFFC0392B.toInt()

    fun dp(c: Context, v: Number): Int = Math.round(v.toFloat() * c.resources.displayMetrics.density)

    fun text(c: Context, s: CharSequence?, sp: Number, color: Int, bold: Boolean): TextView {
        val t = TextView(c)
        t.text = s
        t.setTextSize(sp.toFloat())
        t.setTextColor(color)
        if (bold) t.typeface = Typeface.DEFAULT_BOLD
        t.setLineSpacing(0f, 1.15f)
        return t
    }

    fun body(c: Context, s: CharSequence?): TextView = text(c, s, 18, TEXT, false)

    fun h1(c: Context, s: CharSequence?): TextView = text(c, s, 24, TEXT, true)

    fun h2(c: Context, s: CharSequence?): TextView = text(c, s, 20, TEXT, true)

    fun sub(c: Context, s: CharSequence?): TextView = text(c, s, 18, SUB, false)

    fun vbox(c: Context): LinearLayout {
        val l = LinearLayout(c)
        l.orientation = LinearLayout.VERTICAL
        return l
    }

    fun hbox(c: Context): LinearLayout {
        val l = LinearLayout(c)
        l.orientation = LinearLayout.HORIZONTAL
        l.gravity = Gravity.CENTER_VERTICAL
        l.isBaselineAligned = false // 避免多行文字被裁切
        return l
    }

    fun lp(w: Int, h: Int): LinearLayout.LayoutParams = LinearLayout.LayoutParams(w, h)

    fun matchWrap(): LinearLayout.LayoutParams =
        LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)

    fun weight(w: Float): LinearLayout.LayoutParams =
        LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, w)

    fun withMargins(p: LinearLayout.LayoutParams, c: Context, l: Int, t: Int, r: Int, b: Int): LinearLayout.LayoutParams {
        p.setMargins(dp(c, l), dp(c, t), dp(c, r), dp(c, b))
        return p
    }

    /** 主要按鈕（實心）。 */
    fun primary(c: Context, label: CharSequence?, l: View.OnClickListener?): MaterialButton {
        val b = MaterialButton(c)
        b.text = label
        b.setTextSize(20f)
        b.minHeight = dp(c, 56)
        b.cornerRadius = dp(c, 14)
        b.backgroundTintList = ColorStateList.valueOf(PRIMARY)
        b.setTextColor(WHITE)
        b.isAllCaps = false
        b.setOnClickListener(l)
        return b
    }

    /** 次要按鈕（外框）。 */
    fun secondary(c: Context, label: CharSequence?, l: View.OnClickListener?): MaterialButton {
        val b = MaterialButton(c, null, com.google.android.material.R.attr.materialButtonOutlinedStyle)
        b.text = label
        b.setTextSize(20f)
        b.minHeight = dp(c, 56)
        b.cornerRadius = dp(c, 14)
        b.setTextColor(PRIMARY)
        b.strokeColor = ColorStateList.valueOf(PRIMARY)
        b.strokeWidth = dp(c, 2)
        b.isAllCaps = false
        b.setOnClickListener(l)
        return b
    }

    /** 文字按鈕（小）。 */
    fun flat(c: Context, label: CharSequence?, l: View.OnClickListener?): MaterialButton {
        val b = MaterialButton(c, null, com.google.android.material.R.attr.borderlessButtonStyle)
        b.text = label
        b.setTextSize(18f)
        b.setTextColor(PRIMARY)
        b.isAllCaps = false
        b.minHeight = dp(c, 48)
        b.setOnClickListener(l)
        return b
    }

    /** 喇叭朗讀小按鈕。 */
    fun speaker(c: Context, l: View.OnClickListener?): MaterialButton {
        val b = flat(c, "🔊", l)
        b.setTextSize(22f)
        b.contentDescription = c.getString(R.string.a11y_speak)
        b.minWidth = dp(c, 48)
        b.setPadding(dp(c, 8), 0, dp(c, 8), 0)
        return b
    }

    fun card(c: Context, bg: Int): MaterialCardView {
        val card = MaterialCardView(c)
        card.radius = dp(c, 18).toFloat()
        card.setCardBackgroundColor(bg)
        card.cardElevation = 0f
        card.strokeColor = LINE
        card.strokeWidth = dp(c, 1)
        card.useCompatPadding = false
        return card
    }

    /** 包一層卡片並留內距。 */
    fun cardWith(c: Context, bg: Int, inner: View): MaterialCardView {
        val card = card(c, bg)
        val p = dp(c, 16)
        inner.setPadding(p, p, p, p)
        card.addView(inner)
        return card
    }

    fun rounded(color: Int, radiusPx: Number): GradientDrawable {
        val g = GradientDrawable()
        g.setColor(color)
        g.cornerRadius = radiusPx.toFloat()
        return g
    }

    fun gap(c: Context, dpH: Int): View {
        val v = View(c)
        v.layoutParams = LinearLayout.LayoutParams(1, dp(c, dpH))
        return v
    }

    fun divider(c: Context): View {
        val v = View(c)
        v.setBackgroundColor(LINE)
        v.layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(c, 1))
        return v
    }

    /** 會送出資料給別人的動作一律跳確認視窗（規格書 6.0）。 */
    fun confirm(c: Context, msg: CharSequence?, ok: Runnable) {
        val d = MaterialAlertDialogBuilder(c)
            .setMessage(msg)
            .setPositiveButton(R.string.ok) { _, _ -> ok.run() }
            .setNegativeButton(R.string.cancel, null)
            .show()
        enlarge(d)
    }

    fun info(c: Context, title: CharSequence?, msg: CharSequence?) {
        val d = MaterialAlertDialogBuilder(c).setTitle(title).setMessage(msg)
            .setPositiveButton(R.string.ok, null).show()
        enlarge(d)
    }

    fun enlarge(d: AlertDialog) {
        val m = d.findViewById<TextView>(android.R.id.message)
        m?.setTextSize(19f)
    }
}
