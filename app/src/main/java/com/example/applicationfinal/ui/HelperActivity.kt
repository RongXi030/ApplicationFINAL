package com.example.applicationfinal.ui

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView
import com.example.applicationfinal.R
import com.google.android.material.dialog.MaterialAlertDialogBuilder

/**
 * S14 私人長照小幫手（M06）。屬於私人區：只有照顧者看得到，
 * 瀏覽內容不寫入群組資料、不推播給家人（FR-06-4、NFR-09）。
 */
class HelperActivity : BaseActivity() {

    companion object {
        @JvmField
        val SERVICE_ICONS = arrayOf("🏠", "🚐", "🦽", "☕")

        fun dial1966(a: Activity) {
            a.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:1966")))
        }

        /** 從私人區外開啟私人區畫面時，先通過上鎖檢查。 */
        fun openGuarded(a: Activity, i: Intent) {
            PrivateLock.prompt(a) { a.startActivity(i) }
        }

        /** 私人區畫面頂部固定的「鎖頭＋只有你看得到」。 */
        internal fun privateBanner(a: BaseActivity): View {
            val t = Ui.text(a, "🔒 " + a.getString(R.string.private_only_you), 18, 0xFF6B4E16.toInt(), true)
            t.gravity = Gravity.CENTER
            t.setPadding(Ui.dp(a, 12), Ui.dp(a, 8), Ui.dp(a, 12), Ui.dp(a, 8))
            t.setBackgroundColor(0xFFFFF4D6.toInt())
            return t
        }
    }

    private var autoPrompted = false

    override fun render() {
        if (!me.isCaregiver()) {
            finish()
            return
        }
        if (!PrivateLock.isUnlocked(this)) {
            renderLocked()
            return
        }
        val langBtn = Ui.flat(this, if ("vi" == lang()) "中文" else "VI") {
            db.setUserLang(me.id, if ("vi" == lang()) "zh" else "vi")
            recreate()
        }
        val top = Ui.vbox(this)
        top.addView(topBar(getString(R.string.helper_title), false, langBtn))
        top.addView(privateBanner(this))

        val p = page()
        add(p, Ui.body(this, getString(R.string.helper_intro)), 8)

        add(p, Ui.primary(this, "🧭 " + getString(R.string.helper_quiz)) { quiz() }, 16)

        val names = resources.getStringArray(R.array.service_names)
        val shorts = resources.getStringArray(R.array.service_short)
        for (i in names.indices) {
            val idx = i
            val inner = Ui.vbox(this)
            val head = Ui.hbox(this)
            head.addView(Ui.text(this, SERVICE_ICONS[i] + "  " + names[i], 21, Ui.TEXT, true), Ui.weight(1f))
            head.addView(Ui.speaker(this) { speak(names[idx] + "。" + shorts[idx]) })
            inner.addView(head)
            inner.addView(Ui.body(this, shorts[i]))
            inner.addView(Ui.text(this, getString(R.string.helper_more) + " ›", 18, Ui.PRIMARY, true))
            val card: View = Ui.cardWith(this, Ui.WHITE, inner)
            card.setOnClickListener { startActivity(Intent(this, ServiceDetailActivity::class.java).putExtra("service", idx)) }
            add(p, card, 12)
        }

        add(p, Ui.secondary(this, "📖 " + getString(R.string.helper_glossary)) { glossary() }, 16)
        add(p, Ui.sub(this, getString(R.string.helper_source)), 16)

        // 底部固定：撥打 1966
        val bottom = Ui.vbox(this)
        bottom.setPadding(Ui.dp(this, 16), Ui.dp(this, 8), Ui.dp(this, 16), Ui.dp(this, 8))
        bottom.addView(Ui.primary(this, "📞 " + getString(R.string.call_1966)) { dial1966(this) }, Ui.matchWrap())
        val wrap = Ui.vbox(this)
        val sv = ScrollView(this)
        sv.addView(p)
        wrap.addView(sv, LinearLayout.LayoutParams(-1, 0, 1f))
        wrap.addView(bottom, Ui.matchWrap())
        setScreen(top, wrap, NAV_HELPER, false)
    }

    private fun renderLocked() {
        val p = page()
        p.gravity = Gravity.CENTER_HORIZONTAL
        val icon = Ui.text(this, "🔒", 64, Ui.TEXT, false)
        icon.gravity = Gravity.CENTER
        add(p, icon, 60)
        val t = Ui.h2(this, getString(R.string.lock_locked))
        t.gravity = Gravity.CENTER
        add(p, t, 12)
        add(p, Ui.primary(this, getString(R.string.lock_unlock)) { PrivateLock.prompt(this) { render() } }, 24)
        setScreen(topBar(getString(R.string.helper_title), false), p, NAV_HELPER, true)
        if (!autoPrompted) {
            autoPrompted = true
            root.post { PrivateLock.prompt(this) { render() } }
        }
    }

    private fun glossary() {
        val terms = resources.getStringArray(R.array.glossary_terms)
        val defs = resources.getStringArray(R.array.glossary_defs)
        val l = Ui.vbox(this)
        l.setPadding(Ui.dp(this, 20), Ui.dp(this, 8), Ui.dp(this, 12), Ui.dp(this, 8))
        for (i in terms.indices) {
            val k = i
            val row = Ui.hbox(this)
            val txt = Ui.vbox(this)
            txt.addView(Ui.text(this, terms[i], 20, Ui.PRIMARY, true))
            txt.addView(Ui.body(this, defs[i]))
            row.addView(txt, Ui.weight(1f))
            row.addView(Ui.speaker(this) { speak(terms[k] + "。" + defs[k]) })
            l.addView(row, Ui.withMargins(Ui.matchWrap(), this, 0, 10, 0, 0))
        }
        val sv = ScrollView(this)
        sv.addView(l)
        MaterialAlertDialogBuilder(this).setTitle("📖 " + getString(R.string.helper_glossary))
            .setView(sv).setPositiveButton(R.string.ok, null).show()
    }

    /** 「我適合哪些服務？」點選式問答，只給參考方向，不判定資格（FR-06-7）。 */
    private fun quiz() {
        val qs = resources.getStringArray(R.array.quiz_questions)
        val yes = BooleanArray(qs.size)
        askQuestion(qs, yes, 0)
    }

    private fun askQuestion(qs: Array<String>, yes: BooleanArray, i: Int) {
        if (i >= qs.size) {
            quizResult(yes)
            return
        }
        val l = Ui.vbox(this)
        l.setPadding(Ui.dp(this, 24), Ui.dp(this, 8), Ui.dp(this, 24), 0)
        val row = Ui.hbox(this)
        row.addView(Ui.text(this, qs[i], 21, Ui.TEXT, true), Ui.weight(1f))
        row.addView(Ui.speaker(this) { speak(qs[i]) })
        l.addView(row)
        MaterialAlertDialogBuilder(this)
            .setTitle(getString(R.string.quiz_progress, i + 1, qs.size))
            .setView(l)
            .setPositiveButton(R.string.yes) { _, _ ->
                yes[i] = true
                askQuestion(qs, yes, i + 1)
            }
            .setNegativeButton(R.string.no) { _, _ -> askQuestion(qs, yes, i + 1) }
            .setNeutralButton(R.string.cancel, null)
            .show()
    }

    private fun quizResult(yes: BooleanArray) {
        val names = resources.getStringArray(R.array.service_names)
        val picks = ArrayList<Int>()
        var i = 0
        while (i < yes.size && i < names.size) {
            if (yes[i]) picks.add(i)
            i++
        }
        val sb = StringBuilder()
        if (picks.isEmpty()) sb.append(getString(R.string.quiz_none))
        else {
            sb.append(getString(R.string.quiz_result_intro)).append("\n\n")
            for (k in picks) sb.append(SERVICE_ICONS[k]).append(" ").append(names[k]).append("\n")
        }
        sb.append("\n").append(getString(R.string.quiz_disclaimer))
        val msg = sb.toString()
        val l = Ui.vbox(this)
        l.setPadding(Ui.dp(this, 24), Ui.dp(this, 8), Ui.dp(this, 24), 0)
        l.addView(Ui.body(this, msg))
        val b = MaterialAlertDialogBuilder(this)
            .setTitle(R.string.quiz_result_title)
            .setView(l)
            .setPositiveButton(R.string.ok, null)
            .setNeutralButton("🔊") { _, _ -> speak(msg) }
        if (picks.isNotEmpty()) {
            val first = picks[0]
            b.setNegativeButton(R.string.helper_more) { _, _ ->
                startActivity(Intent(this, ServiceDetailActivity::class.java).putExtra("service", first))
            }
        }
        b.show()
    }
}
