package com.example.applicationfinal.ui

import android.app.ProgressDialog
import android.content.ClipboardManager
import android.content.Intent
import android.text.InputFilter
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.Toast
import com.example.applicationfinal.R
import com.example.applicationfinal.data.Models
import com.example.applicationfinal.data.Prefs
import com.example.applicationfinal.sync.Sync
import com.example.applicationfinal.util.Tts
import java.util.regex.Pattern

/** S02 角色選擇：建立群組（照顧者）或用邀請碼加入（家人）。 */
class RoleActivity : BaseActivity() {

    private var mode = 0 // 0 未選、1 照顧者、2 家人
    private var selfPicker: NamePicker? = null
    private var elderPicker: NamePicker? = null
    private var famPicker: NamePicker? = null
    private lateinit var codeInput: EditText

    override fun needsUser(): Boolean = false

    override fun render() {
        if (selfPicker != null) return // 已建立畫面，保留輸入內容
        build()
    }

    private fun build() {
        val p = page()
        val title = Ui.h1(this, getString(R.string.role_title))
        add(p, title, 24)
        add(p, Ui.sub(this, getString(R.string.role_sub)), 8)

        // 照顧者卡片
        val cg = Ui.vbox(this)
        cg.addView(Ui.text(this, "🧡  " + getString(R.string.role_caregiver), 22, Ui.TEXT, true))
        cg.addView(Ui.sub(this, getString(R.string.role_caregiver_desc)))
        val cgForm = Ui.vbox(this)
        cgForm.addView(Ui.h2(this, getString(R.string.role_elder_q)), withTop(12))
        elderPicker = NamePicker(this, resources.getStringArray(R.array.elder_names), getString(R.string.role_custom_hint), 0)
        cgForm.addView(elderPicker)
        cgForm.addView(Ui.h2(this, getString(R.string.role_self_q)), withTop(12))
        selfPicker = NamePicker(this, resources.getStringArray(R.array.caregiver_names), getString(R.string.role_custom_hint), 0)
        cgForm.addView(selfPicker)
        cgForm.addView(Ui.primary(this, getString(R.string.role_create)) { createGroup() }, withTop(16))
        cg.addView(cgForm)
        val cgCard = Ui.cardWith(this, Ui.WHITE, cg)

        // 家人卡片
        val fm = Ui.vbox(this)
        fm.addView(Ui.text(this, "👨‍👩‍👧  " + getString(R.string.role_family), 22, Ui.TEXT, true))
        fm.addView(Ui.sub(this, getString(R.string.role_family_desc)))
        val fmForm = Ui.vbox(this)
        fmForm.addView(Ui.h2(this, getString(R.string.role_code_q)), withTop(12))
        val codeRow = Ui.hbox(this)
        codeInput = EditText(this)
        codeInput.inputType = InputType.TYPE_CLASS_NUMBER
        codeInput.filters = arrayOf<InputFilter>(InputFilter.LengthFilter(6))
        codeInput.setTextSize(30f)
        codeInput.letterSpacing = 0.4f
        codeInput.gravity = Gravity.CENTER
        codeInput.hint = "000000"
        codeRow.addView(codeInput, Ui.weight(1f))
        codeRow.addView(Ui.flat(this, getString(R.string.role_paste)) { paste() })
        fmForm.addView(codeRow)
        fmForm.addView(Ui.h2(this, getString(R.string.role_fam_self_q)), withTop(12))
        famPicker = NamePicker(this, resources.getStringArray(R.array.family_names), getString(R.string.role_custom_hint), -1)
        fmForm.addView(famPicker)
        fmForm.addView(Ui.primary(this, getString(R.string.role_join)) { join() }, withTop(16))
        fm.addView(fmForm)
        val fmCard = Ui.cardWith(this, Ui.WHITE, fm)

        val hasGroup = db.group() != null
        // 已有群組（示範：在同一支手機加入家人）時只顯示家人卡片
        if (!hasGroup) add(p, cgCard, 20)
        add(p, fmCard, 16)

        if (!hasGroup) {
            cgForm.visibility = View.GONE
            fmForm.visibility = View.GONE
            cgCard.setOnClickListener {
                mode = 1
                cgForm.visibility = View.VISIBLE
                fmForm.visibility = View.GONE
                cgCard.strokeColor = Ui.PRIMARY
                fmCard.strokeColor = Ui.LINE
            }
            fmCard.setOnClickListener {
                mode = 2
                fmForm.visibility = View.VISIBLE
                cgForm.visibility = View.GONE
                fmCard.strokeColor = Ui.PRIMARY
                cgCard.strokeColor = Ui.LINE
            }
        } else {
            add(p, Ui.sub(this, getString(R.string.role_demo_note)), 12)
            add(p, Ui.flat(this, getString(R.string.back)) { finish() }, 8)
        }
        setScreen(null, p, null, true)
    }

    private fun withTop(dp: Int): LinearLayout.LayoutParams {
        val lp = Ui.matchWrap()
        lp.topMargin = Ui.dp(this, dp)
        return lp
    }

    private fun paste() {
        val cm = getSystemService(ClipboardManager::class.java)
        val clip = cm.primaryClip
        if (clip != null && clip.itemCount > 0) {
            val t = clip.getItemAt(0).coerceToText(this)
            val m = Pattern.compile("\\d{6}").matcher(t)
            if (m.find()) {
                codeInput.setText(m.group())
                return
            }
        }
        Toast.makeText(this, R.string.role_paste_none, Toast.LENGTH_SHORT).show()
    }

    /** 雲端模式：用邀請碼在 Firebase 找到群組並加入。 */
    @Suppress("DEPRECATION")
    private fun joinCloud(code: String) {
        if (code.length != 6) {
            codeInput.error = getString(R.string.role_code_bad)
            return
        }
        val name = famPicker!!.value()
        if (name.isEmpty()) {
            Toast.makeText(this, R.string.role_need_name, Toast.LENGTH_SHORT).show()
            return
        }
        val pd = ProgressDialog.show(this, null, getString(R.string.role_joining), true, false)
        Sync.get(this).join(code, name, Prefs.lang(this)) { result ->
            pd.dismiss()
            if (result == Sync.OK) {
                Toast.makeText(this, getString(R.string.role_joined, db.group()!!.elder), Toast.LENGTH_LONG).show()
                startActivity(
                    Intent(this, FamilyHomeActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
                )
                finish()
            } else if (result == Sync.BAD_CODE) {
                codeInput.error = getString(R.string.role_code_bad)
                Tts.speak(this, getString(R.string.role_code_bad), lang())
            } else {
                Ui.info(this, getString(R.string.role_family), getString(R.string.need_network))
            }
        }
    }

    private fun createGroup() {
        var elder = elderPicker!!.value()
        var self = selfPicker!!.value()
        if (elder.isEmpty()) elder = resources.getStringArray(R.array.elder_names)[0]
        if (self.isEmpty()) self = getString(R.string.role_caregiver_default)
        val lang = Prefs.lang(this, 0)
        val uid = db.createGroup(self, elder, lang)
        Prefs.setLang(this, uid, lang)
        Prefs.setCurrentUser(this, uid)
        Sync.get(this).createGroup(null) // 有 Firebase 時在背景建立雲端群組
        startActivity(Intent(this, HomeActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
        finish()
    }

    private fun join() {
        val code = codeInput.text.toString().trim { it <= ' ' }
        if (Sync.get(this).enabled()) {
            joinCloud(code)
            return
        }
        if (db.group() == null) {
            Ui.info(this, getString(R.string.role_family), getString(R.string.role_no_group))
            return
        }
        if (code.length != 6 || !db.checkCode(code)) {
            codeInput.error = getString(R.string.role_code_bad)
            Tts.speak(this, getString(R.string.role_code_bad), lang())
            return
        }
        val name = famPicker!!.value()
        if (name.isEmpty()) {
            Toast.makeText(this, R.string.role_need_name, Toast.LENGTH_SHORT).show()
            return
        }
        val uid = db.addUser(name, Models.ROLE_FAMILY, Prefs.lang(this), null)
        Prefs.setLang(this, uid, Prefs.lang(this))
        Prefs.setCurrentUser(this, uid)
        Toast.makeText(this, getString(R.string.role_joined, db.group()!!.elder), Toast.LENGTH_LONG).show()
        startActivity(Intent(this, FamilyHomeActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
        finish()
    }
}
