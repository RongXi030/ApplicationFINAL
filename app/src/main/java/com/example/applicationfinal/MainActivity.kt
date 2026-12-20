package com.example.applicationfinal

import android.content.Intent
import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import com.example.applicationfinal.data.Db
import com.example.applicationfinal.data.Prefs
import com.example.applicationfinal.ui.FamilyHomeActivity
import com.example.applicationfinal.ui.HomeActivity
import com.example.applicationfinal.ui.LanguageActivity
import com.example.applicationfinal.ui.RoleActivity

/** 啟動分流：S01 語言 → S02 角色 → 照顧者首頁 S03／家人首頁 S11。 */
class MainActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val db = Db.get(this)
        val me = db.currentUser()
        val next: Class<*> = when {
            !Prefs.langChosen(this) -> LanguageActivity::class.java
            me == null || db.group() == null -> RoleActivity::class.java
            me.isCaregiver() -> HomeActivity::class.java
            else -> FamilyHomeActivity::class.java
        }
        startActivity(Intent(this, next))
        finish()
    }
}
