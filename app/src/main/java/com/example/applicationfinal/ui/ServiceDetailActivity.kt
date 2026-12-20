package com.example.applicationfinal.ui

import android.view.Gravity
import android.view.View
import com.example.applicationfinal.R

/** S15 服務詳情：每段可朗讀，固定顯示「有家人照顧也可以申請」「實際資格由照管專員評估」（FR-06-2、FR-06-3）。 */
class ServiceDetailActivity : BaseActivity() {

    companion object {
        private val PARAS = intArrayOf(R.array.service0_paras, R.array.service1_paras, R.array.service2_paras, R.array.service3_paras)
    }

    override fun render() {
        if (!me.isCaregiver()) {
            finish()
            return
        }
        if (!PrivateLock.isUnlocked(this)) {
            // 私人區：未解鎖就回小幫手，由小幫手要求解鎖
            finish()
            return
        }
        val idx = Math.max(0, Math.min(3, intent.getIntExtra("service", 0)))
        val name = resources.getStringArray(R.array.service_names)[idx]
        val paras = resources.getStringArray(PARAS[idx])

        val top = Ui.vbox(this)
        val all = StringBuilder(name).append("。")
        for (s in paras) all.append(s).append("。")
        all.append(getString(R.string.detail_family_ok)).append("。").append(getString(R.string.detail_assess))
        top.addView(
            topBar(
                HelperActivity.SERVICE_ICONS[idx] + " " + name, true,
                Ui.flat(this, "🔊 " + getString(R.string.detail_read_all)) { speak(all.toString()) }
            )
        )
        top.addView(HelperActivity.privateBanner(this))

        val p = page()

        // 強調框
        val hl = Ui.vbox(this)
        hl.addView(Ui.text(this, "✅ " + getString(R.string.detail_family_ok), 20, 0xFF1E5E3B.toInt(), true))
        hl.addView(Ui.text(this, "ℹ️ " + getString(R.string.detail_assess), 19, Ui.TEXT, false))
        val hlCard: View = Ui.cardWith(this, 0xFFE6F4EA.toInt(), hl)
        add(p, hlCard, 8)

        for (para in paras) {
            val row = Ui.hbox(this)
            row.gravity = Gravity.TOP
            val t = Ui.body(this, para)
            row.addView(t, Ui.weight(1f))
            row.addView(Ui.speaker(this) { speak(para) })
            add(p, row, 14)
        }

        add(p, Ui.primary(this, "📞 " + getString(R.string.call_1966)) { HelperActivity.dial1966(this) }, 24)
        if (idx == 3) {
            add(p, Ui.secondary(this, "💌 " + getString(R.string.detail_share_family)) { RespiteCard.share(this) }, 12)
            add(p, Ui.sub(this, getString(R.string.detail_share_note)), 4)
        }
        add(p, Ui.sub(this, getString(R.string.helper_source)), 16)
        setScreen(top, p, null, true)
    }
}
