package com.example.applicationfinal.ui

import android.annotation.SuppressLint
import android.content.Context
import android.text.InputType
import android.widget.EditText
import android.widget.LinearLayout
import com.google.android.material.chip.Chip
import com.google.android.material.chip.ChipGroup

/** 稱呼選擇：預設選項一點就好，也可以自己輸入（NFR-03）。 */
@SuppressLint("ViewConstructor")
class NamePicker(c: Context, private val options: Array<String>, hint: String?, defaultIndex: Int) : LinearLayout(c) {
    private val group: ChipGroup
    private val custom: EditText

    init {
        orientation = VERTICAL
        group = ChipGroup(c)
        group.isSingleSelection = true
        group.isSelectionRequired = false
        for (i in options.indices) {
            val chip = Chip(c)
            chip.text = options[i]
            chip.setTextSize(18f)
            chip.isCheckable = true
            chip.id = 1000 + i
            chip.minHeight = Ui.dp(c, 48)
            group.addView(chip)
        }
        if (defaultIndex >= 0) group.check(1000 + defaultIndex)
        addView(group)
        custom = EditText(c)
        custom.hint = hint
        custom.setTextSize(18f)
        custom.setSingleLine()
        custom.inputType = InputType.TYPE_CLASS_TEXT
        custom.setOnFocusChangeListener { _, f -> if (f) group.clearCheck() }
        group.setOnCheckedStateChangeListener { _, ids -> if (ids.isNotEmpty()) custom.setText("") }
        addView(custom, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
    }

    /** 選取的稱呼；都沒有選則回傳空字串。 */
    fun value(): String {
        val t = custom.text.toString().trim { it <= ' ' }
        if (t.isNotEmpty()) return t
        val id = group.checkedChipId
        if (id >= 1000 && id < 1000 + options.size) return options[id - 1000]
        return ""
    }

    fun setValue(v: String?) {
        for (i in options.indices) {
            if (options[i] == v) {
                group.check(1000 + i)
                return
            }
        }
        group.clearCheck()
        custom.setText(v)
    }
}
