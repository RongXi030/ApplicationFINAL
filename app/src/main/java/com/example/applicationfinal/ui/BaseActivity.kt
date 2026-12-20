package com.example.applicationfinal.ui

import android.content.Context
import android.content.Intent
import android.graphics.Typeface
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import com.example.applicationfinal.MainActivity
import com.example.applicationfinal.R
import com.example.applicationfinal.data.Db
import com.example.applicationfinal.data.Models
import com.example.applicationfinal.data.Prefs
import com.example.applicationfinal.sync.Sync
import com.example.applicationfinal.util.Lang
import com.example.applicationfinal.util.Tts

/** 所有畫面的共用基底：語言／字級、底部導覽列、頂部列。 */
abstract class BaseActivity : AppCompatActivity() {

    companion object {
        const val NAV_HOME = "home"
        const val NAV_WEEK = "week"
        const val NAV_SCHEDULE = "schedule"
        const val NAV_HELPER = "helper"
        const val NAV_SETTINGS = "settings"
        const val NAV_FHOME = "fhome"
        const val NAV_NOTES = "notes"

        fun bold(t: TextView): TextView {
            t.typeface = Typeface.DEFAULT_BOLD
            return t
        }
    }

    protected lateinit var db: Db

    /** 目前使用者；語言／角色選擇畫面可能為 null。 */
    protected var currentUser: Models.User? = null

    /** 需要登入使用者的畫面才使用（needsUser() 為 true 時保證不是 null）。 */
    protected val me: Models.User
        get() = currentUser!!

    protected lateinit var root: FrameLayout

    /** 需要登入使用者的畫面回傳 true（語言／角色選擇畫面為 false）。 */
    protected open fun needsUser(): Boolean = true

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(Lang.wrap(newBase, Prefs.lang(newBase), Prefs.fontScale(Prefs.font(newBase))))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.enableEdgeToEdge(window)
        db = Db.get(this)
        currentUser = db.currentUser()
        if (needsUser() && (currentUser == null || db.group() == null)) {
            startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
            finish()
            return
        }
        root = FrameLayout(this)
        root.setBackgroundColor(Ui.BG)
        setContentView(root)
        ViewCompat.setOnApplyWindowInsetsListener(root) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.ime())
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            WindowInsetsCompat.CONSUMED
        }
    }

    override fun onResume() {
        super.onResume()
        if (isFinishing) return
        currentUser = db.currentUser()
        if (needsUser() && currentUser == null) return
        Sync.get(this).addChangeListener(remoteChange)
        render()
    }

    override fun onPause() {
        super.onPause()
        Tts.stop()
        Sync.get(this).removeChangeListener(remoteChange)
    }

    /** 雲端資料有變動：重畫畫面；若自己已被移出群組，回到開始畫面。 */
    private val remoteChange = Runnable {
        if (isFinishing || isDestroyed) return@Runnable
        if (needsUser() && (db.currentUser() == null || db.group() == null)) {
            restartApp()
            return@Runnable
        }
        currentUser = db.currentUser()
        if (!needsUser() || currentUser != null) render()
    }

    /** 重新建立畫面內容（onResume 與資料變動後呼叫）。 */
    protected abstract fun render()

    /**
     * 放上畫面：頂部列＋可捲動內容＋底部導覽列。
     * @param nav 目前所在分頁；null 表示不顯示導覽列（子畫面）。
     */
    protected fun setScreen(top: View?, content: View, nav: String?, scroll: Boolean) {
        root.removeAllViews()
        val col = Ui.vbox(this)
        if (top != null) col.addView(top, Ui.matchWrap())
        var body = content
        if (scroll) {
            val sv = ScrollView(this)
            sv.isFillViewport = true
            sv.addView(content)
            body = sv
        }
        col.addView(body, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        if (nav != null) col.addView(bottomNav(nav), Ui.matchWrap())
        root.addView(col, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
    }

    /** 內容容器（有標準內距）。 */
    protected fun page(): LinearLayout {
        val l = Ui.vbox(this)
        val p = Ui.dp(this, 16)
        l.setPadding(p, p / 2, p, p * 2)
        return l
    }

    /** 加入一個元件並在上方留間距。 */
    protected fun add(parent: LinearLayout, v: View, topGapDp: Int) {
        // 已自訂高度的元件（分隔線、間距）保留原本的高度
        val p = if (v.layoutParams is LinearLayout.LayoutParams)
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, v.layoutParams.height)
        else
            Ui.matchWrap()
        p.topMargin = Ui.dp(this, topGapDp)
        parent.addView(v, p)
    }

    protected fun topBar(title: CharSequence?, back: Boolean, vararg actions: View): View {
        // 家人端導覽列沒有「首頁」格（規格 6.1：週報｜班表｜交接筆記｜設定），分頁畫面左上角提供返回家人首頁
        val u = currentUser
        val toFamilyHome = !back && u != null && !u.isCaregiver() && this !is FamilyHomeActivity
        val bar = Ui.hbox(this)
        bar.setPadding(Ui.dp(this, 8), Ui.dp(this, 8), Ui.dp(this, 8), Ui.dp(this, 4))
        bar.minimumHeight = Ui.dp(this, 60)
        if (back || toFamilyHome) {
            val b: TextView = Ui.flat(this, "←") {
                if (toFamilyHome && isTaskRoot) startActivity(Intent(this, FamilyHomeActivity::class.java))
                finish()
            }
            b.setTextSize(26f)
            b.contentDescription = getString(R.string.back)
            bar.addView(b, Ui.lp(Ui.dp(this, 56), Ui.dp(this, 56)))
        } else {
            bar.addView(Ui.gap(this, 1), Ui.lp(Ui.dp(this, 8), 1))
        }
        val t = Ui.h1(this, title)
        bar.addView(t, Ui.weight(1f))
        for (a in actions) bar.addView(a)
        return bar
    }

    private fun bottomNav(current: String): View {
        val nav = Ui.hbox(this)
        nav.setBackgroundColor(Ui.WHITE)
        nav.elevation = Ui.dp(this, 8).toFloat()
        val items: Array<Array<String>> = if (me.isCaregiver()) {
            arrayOf(
                arrayOf(NAV_HOME, "📝", getString(R.string.nav_record)),
                arrayOf(NAV_WEEK, "📊", getString(R.string.nav_week)),
                arrayOf(NAV_SCHEDULE, "📅", getString(R.string.nav_schedule)),
                arrayOf(NAV_HELPER, "🔒", getString(R.string.nav_helper)),
                arrayOf(NAV_SETTINGS, "⚙️", getString(R.string.nav_settings))
            )
        } else {
            arrayOf(
                arrayOf(NAV_WEEK, "📊", getString(R.string.nav_week)),
                arrayOf(NAV_SCHEDULE, "📅", getString(R.string.nav_schedule)),
                arrayOf(NAV_NOTES, "📒", getString(R.string.nav_notes)),
                arrayOf(NAV_SETTINGS, "⚙️", getString(R.string.nav_settings))
            )
        }
        for (item in items) {
            val cell = Ui.vbox(this)
            cell.gravity = Gravity.CENTER
            cell.setPadding(0, Ui.dp(this, 6), 0, Ui.dp(this, 6))
            cell.minimumHeight = Ui.dp(this, 64)
            val on = item[0] == current
            val icon = Ui.text(this, item[1], 22, Ui.TEXT, false)
            icon.gravity = Gravity.CENTER
            val label = Ui.text(this, item[2], 18, if (on) Ui.PRIMARY else Ui.SUB, on)
            label.gravity = Gravity.CENTER
            label.maxLines = 1
            cell.addView(icon)
            cell.addView(label)
            if (on) cell.background = Ui.rounded(Ui.PRIMARY_LIGHT, Ui.dp(this, 14))
            cell.contentDescription = item[2]
            cell.setOnClickListener { goTab(item[0], current) }
            nav.addView(cell, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        }
        return nav
    }

    @Suppress("DEPRECATION")
    private fun goTab(target: String, current: String) {
        if (target == current) return
        val cls: Class<*> = when (target) {
            NAV_WEEK -> WeeklyActivity::class.java
            NAV_SCHEDULE -> ScheduleActivity::class.java
            NAV_HELPER -> HelperActivity::class.java
            NAV_SETTINGS -> SettingsActivity::class.java
            NAV_NOTES -> HandoverActivity::class.java
            NAV_FHOME -> FamilyHomeActivity::class.java
            else -> HomeActivity::class.java
        }
        val toHome = NAV_HOME == target || NAV_FHOME == target
        val fromHome = NAV_HOME == current || NAV_FHOME == current
        if (!toHome) {
            startActivity(Intent(this, cls).addFlags(Intent.FLAG_ACTIVITY_NO_ANIMATION))
        }
        if (!fromHome) finish()
        overridePendingTransition(0, 0)
    }

    /** 重新啟動整個 App（切換語言、使用者後）。 */
    protected fun restartApp() {
        startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
        finish()
    }

    protected fun lang(): String = Prefs.lang(this)

    protected fun speak(text: String) {
        Tts.speak(this, text, lang())
    }
}
