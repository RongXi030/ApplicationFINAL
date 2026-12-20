package com.example.applicationfinal.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.view.Gravity
import android.widget.TextView
import android.widget.Toast
import com.example.applicationfinal.R
import com.example.applicationfinal.sync.Sync
import com.example.applicationfinal.util.DateUtil
import com.example.applicationfinal.util.ShareUtil

/** S08 家人群組：邀請碼（6 碼、7 天有效）與成員管理（M03）。 */
class GroupActivity : BaseActivity() {

    override fun render() {
        if (!me.isCaregiver()) {
            finish()
            return
        }
        val g = db.group()!!
        val p = page()
        val code = g.code
        val expired = code == null || System.currentTimeMillis() >= g.codeExpiry

        val codeBox = Ui.vbox(this)
        codeBox.gravity = Gravity.CENTER_HORIZONTAL
        codeBox.addView(Ui.sub(this, getString(R.string.group_code_label)))
        if (expired) {
            codeBox.addView(Ui.body(this, getString(R.string.group_code_expired)))
            codeBox.addView(Ui.primary(this, getString(R.string.group_generate)) {
                db.regenerateCode()
                render()
            }, Ui.withMargins(Ui.matchWrap(), this, 0, 12, 0, 0))
        } else {
            val codeRow = Ui.hbox(this)
            codeRow.gravity = Gravity.CENTER
            val codeText = Ui.text(this, code.substring(0, 3) + " " + code.substring(3), 44, Ui.PRIMARY, true)
            codeText.letterSpacing = 0.15f
            codeRow.addView(codeText)
            codeRow.addView(Ui.flat(this, getString(R.string.copy)) {
                getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("code", code))
                Toast.makeText(this, R.string.copied, Toast.LENGTH_SHORT).show()
            })
            codeBox.addView(codeRow)
            codeBox.addView(Ui.sub(this, getString(R.string.group_code_expiry, DateUtil.ymd(g.codeExpiry))))
            codeBox.addView(Ui.primary(this, getString(R.string.group_share_line)) {
                Ui.confirm(this, getString(R.string.group_share_q)) {
                    ShareUtil.shareText(this, getString(R.string.group_invite_text, g.elder, code))
                }
            }, Ui.withMargins(Ui.matchWrap(), this, 0, 12, 0, 0))
            codeBox.addView(Ui.flat(this, getString(R.string.group_regenerate)) {
                Ui.confirm(this, getString(R.string.group_regenerate_q)) {
                    db.regenerateCode()
                    render()
                }
            })
        }
        add(p, Ui.cardWith(this, Ui.WHITE, codeBox), 8)
        add(p, Ui.sub(this, getString(R.string.group_privacy_note)), 12)

        add(p, Ui.h2(this, getString(R.string.group_members)), 20)
        for (u in db.users()) {
            val row = Ui.hbox(this)
            row.setPadding(Ui.dp(this, 14), Ui.dp(this, 8), Ui.dp(this, 4), Ui.dp(this, 8))
            row.background = Ui.rounded(Ui.WHITE, Ui.dp(this, 14))
            row.minimumHeight = Ui.dp(this, 60)
            val role = if (u.isCaregiver()) getString(R.string.role_caregiver) else getString(R.string.role_family_short)
            row.addView(Ui.text(this, (if (u.isCaregiver()) "🧡 " else "👤 ") + u.nickname + "（" + role + "）", 19, Ui.TEXT, false), Ui.weight(1f))
            if (!u.isCaregiver()) {
                val rm: TextView = Ui.flat(this, getString(R.string.remove)) {
                    Ui.confirm(this, getString(R.string.group_remove_q, u.nickname)) {
                        db.removeUser(u.id)
                        render()
                    }
                }
                rm.setTextColor(Ui.DANGER)
                row.addView(rm)
            }
            add(p, row, 8)
        }
        if (db.familyMembers().isEmpty()) add(p, Ui.sub(this, getString(R.string.group_no_members)), 8)

        add(p, Ui.divider(this), 24)
        if (Sync.get(this).connected()) {
            add(p, Ui.sub(this, getString(R.string.group_cloud_note)), 12)
        } else {
            add(p, Ui.sub(this, getString(R.string.demo_join_note)), 12)
            add(p, Ui.secondary(this, getString(R.string.demo_join)) { startActivity(Intent(this, RoleActivity::class.java)) }, 8)
        }

        setScreen(topBar(getString(R.string.group_title), true), p, null, true)
    }
}
