package com.example.applicationfinal.ui

import android.content.Intent
import android.view.Gravity
import android.widget.LinearLayout
import com.example.applicationfinal.data.Prefs
import com.example.applicationfinal.util.Tts

/** S01 語言選擇（首次開啟）。 */
class LanguageActivity : BaseActivity() {

    override fun needsUser(): Boolean = false

    override fun render() {
        val p = page()
        p.gravity = Gravity.CENTER
        val t = Ui.text(this, "請選擇語言\nVui lòng chọn ngôn ngữ", 26, Ui.TEXT, true)
        t.gravity = Gravity.CENTER
        add(p, t, 48)
        add(p, langRow("中文", "zh", "請選擇語言"), 40)
        add(p, langRow("Tiếng Việt", "vi", "Vui lòng chọn ngôn ngữ"), 20)
        setScreen(null, p, null, true)
    }

    private fun langRow(label: String, lang: String, speakText: String): LinearLayout {
        val row = Ui.hbox(this)
        val b = Ui.primary(this, label) { choose(lang) }
        b.setTextSize(26f)
        b.minHeight = Ui.dp(this, 88)
        row.addView(b, Ui.weight(1f))
        val s = Ui.speaker(this) { Tts.speak(this, speakText, lang) }
        row.addView(s, Ui.lp(Ui.dp(this, 64), Ui.dp(this, 64)))
        return row
    }

    private fun choose(lang: String) {
        Prefs.setLang(this, 0, lang)
        startActivity(Intent(this, RoleActivity::class.java))
        finish()
    }
}
