package com.example.applicationfinal.util;

import android.content.Context;
import android.content.res.Configuration;

import com.example.applicationfinal.data.Prefs;

/** 依使用者語言與字級產生對應的 Context（每個使用者各自選語言，FR-07-3）。 */
public final class Lang {
    private Lang() {}

    public static Context wrap(Context base, String lang, float fontScale) {
        Configuration conf = new Configuration(base.getResources().getConfiguration());
        conf.setLocale(Tts.locale(lang));
        conf.fontScale = conf.fontScale * fontScale;
        return base.createConfigurationContext(conf);
    }

    /** 以指定使用者的語言取得字串（用於推播給別的家人）。 */
    public static Context forUser(Context base, long uid) {
        String lang = com.example.applicationfinal.data.Db.get(base).userLang(uid);
        if (lang == null) lang = Prefs.lang(base, uid);
        return wrap(base, lang, 1f);
    }
}
