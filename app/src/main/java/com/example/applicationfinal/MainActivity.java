package com.example.applicationfinal;

import android.content.Intent;
import android.os.Bundle;

import androidx.appcompat.app.AppCompatActivity;

import com.example.applicationfinal.data.Db;
import com.example.applicationfinal.data.Models;
import com.example.applicationfinal.data.Prefs;
import com.example.applicationfinal.ui.FamilyHomeActivity;
import com.example.applicationfinal.ui.HomeActivity;
import com.example.applicationfinal.ui.LanguageActivity;
import com.example.applicationfinal.ui.RoleActivity;

/** 啟動分流：S01 語言 → S02 角色 → 照顧者首頁 S03／家人首頁 S11。 */
public class MainActivity extends AppCompatActivity {
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Db db = Db.get(this);
        Models.User me = db.currentUser();
        Class<?> next;
        if (!Prefs.langChosen(this)) next = LanguageActivity.class;
        else if (me == null || db.group() == null) next = RoleActivity.class;
        else if (me.isCaregiver()) next = HomeActivity.class;
        else next = FamilyHomeActivity.class;
        startActivity(new Intent(this, next));
        finish();
    }
}
