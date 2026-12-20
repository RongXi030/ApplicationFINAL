package com.example.applicationfinal.ui

import android.text.TextUtils
import android.view.Gravity
import android.view.ViewGroup
import android.widget.CheckBox
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import com.example.applicationfinal.R
import com.example.applicationfinal.data.Models
import com.google.android.material.button.MaterialButton
import com.google.android.material.button.MaterialButtonToggleGroup
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.floatingactionbutton.ExtendedFloatingActionButton

/** S17 交接筆記（M09）：照顧者用勾選＋短句範本填寫；家人只能查看。 */
class HandoverActivity : BaseActivity() {

    companion object {
        private val TEMPLATES = intArrayOf(R.array.tpl_habit, R.array.tpl_med, R.array.tpl_caution)
        private val CAT_ICONS = arrayOf("🙂", "💊", "⚠️")

        /** 與 Java 的 String.split 相同：結尾的空字串不保留。 */
        private fun splitParts(s: String, sep: String): List<String> {
            val parts = s.split(sep)
            return if (parts.size == 1) parts else parts.dropLastWhile { it.isEmpty() }
        }
    }

    override fun render() {
        val cats = resources.getStringArray(R.array.note_categories)
        val notes = db.notes()
        val p = page()
        add(
            p, Ui.sub(this, getString(if (me.isCaregiver()) R.string.notes_intro_cg else R.string.notes_intro_fam, db.group()!!.elder)), 4
        )
        if (notes.isEmpty()) add(p, Ui.body(this, getString(R.string.notes_empty)), 20)

        for (c in cats.indices) {
            val inCat = ArrayList<Models.Note>()
            for (n in notes) if (n.category == c) inCat.add(n)
            if (inCat.isEmpty()) continue
            add(p, Ui.h2(this, CAT_ICONS[c] + " " + cats[c]), 20)
            for (n in inCat) {
                val row = Ui.hbox(this)
                row.setPadding(Ui.dp(this, 14), Ui.dp(this, 8), Ui.dp(this, 4), Ui.dp(this, 8))
                row.background = Ui.rounded(Ui.WHITE, Ui.dp(this, 14))
                row.addView(Ui.body(this, n.content), Ui.weight(1f))
                row.addView(Ui.speaker(this) { speak(cats[n.category] + "。" + n.content) })
                if (me.isCaregiver()) {
                    row.addView(Ui.flat(this, "✏️") { edit(n) })
                    val del: TextView = Ui.flat(this, "🗑️") {
                        Ui.confirm(this, getString(R.string.notes_delete_q)) {
                            db.deleteNote(n.id)
                            render()
                        }
                    }
                    del.contentDescription = getString(R.string.delete)
                    row.addView(del)
                }
                add(p, row, 8)
            }
        }
        if (me.isCaregiver()) p.addView(Ui.gap(this, 80))

        setScreen(topBar(getString(R.string.notes_title), me.isCaregiver()), p, if (me.isCaregiver()) null else NAV_NOTES, true)

        if (me.isCaregiver()) {
            val fab = ExtendedFloatingActionButton(this)
            fab.text = getString(R.string.notes_add)
            fab.setTextSize(19f)
            fab.setIconResource(android.R.drawable.ic_input_add)
            fab.setOnClickListener { edit(null) }
            val lp = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM or Gravity.END
            )
            lp.setMargins(0, 0, Ui.dp(this, 16), Ui.dp(this, 24))
            root.addView(fab, lp)
        }
    }

    private fun edit(existing: Models.Note?) {
        val cats = resources.getStringArray(R.array.note_categories)
        val l = Ui.vbox(this)
        l.setPadding(Ui.dp(this, 20), Ui.dp(this, 8), Ui.dp(this, 20), 0)
        val tg = MaterialButtonToggleGroup(this)
        tg.isSingleSelection = true
        tg.isSelectionRequired = true
        for (i in cats.indices) {
            val b = MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle)
            b.id = 200 + i
            b.text = cats[i]
            b.setTextSize(18f)
            b.isCheckable = true
            b.setPadding(0, 0, 0, 0)
            tg.addView(b, Ui.weight(1f))
        }
        l.addView(tg, Ui.matchWrap())
        val checks = Ui.vbox(this)
        l.addView(Ui.sub(this, getString(R.string.notes_pick)), Ui.withMargins(Ui.matchWrap(), this, 0, 12, 0, 0))
        l.addView(checks)
        val extra = EditText(this)
        extra.setHint(R.string.notes_extra_hint)
        extra.setTextSize(18f)
        l.addView(extra, Ui.withMargins(Ui.matchWrap(), this, 0, 8, 0, 0))

        val boxes = ArrayList<CheckBox>()
        var sel = existing?.category ?: 0
        val fill = Runnable {
            checks.removeAllViews()
            boxes.clear()
            val cat = sel
            for (t in resources.getStringArray(TEMPLATES[cat])) {
                val cb = CheckBox(this)
                cb.text = t
                cb.setTextSize(18f)
                cb.minHeight = Ui.dp(this, 48)
                checks.addView(cb)
                boxes.add(cb)
            }
        }
        tg.check(200 + sel)
        fill.run()
        for (i in cats.indices) {
            val idx = i
            tg.getChildAt(i).setOnClickListener {
                sel = idx
                fill.run()
            }
        }
        if (existing != null) {
            // 編輯：勾回範本句，其餘放到自由文字
            val rest = ArrayList<String>()
            for (part in splitParts(existing.content!!, "、")) {
                var matched = false
                for (cb in boxes) {
                    if (cb.text.toString() == part) {
                        cb.isChecked = true
                        matched = true
                    }
                }
                if (!matched) rest.add(part)
            }
            extra.setText(TextUtils.join("、", rest))
        }

        val sv = ScrollView(this)
        sv.addView(l)
        val d = MaterialAlertDialogBuilder(this)
            .setTitle(if (existing == null) R.string.notes_add else R.string.notes_edit)
            .setView(sv)
            .setPositiveButton(R.string.save, null)
            .setNegativeButton(R.string.cancel, null)
            .show()
        d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
            val parts = ArrayList<String>()
            for (cb in boxes) if (cb.isChecked) parts.add(cb.text.toString())
            val e = extra.text.toString().trim { it <= ' ' }
            if (e.isNotEmpty()) parts.add(e)
            if (parts.isEmpty()) {
                Toast.makeText(this, R.string.notes_need, Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            db.saveNote(existing?.id ?: 0, sel, TextUtils.join("、", parts))
            d.dismiss()
            render()
        }
    }
}
