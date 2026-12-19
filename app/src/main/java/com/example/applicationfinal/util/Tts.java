package com.example.applicationfinal.util;

import android.content.Context;
import android.speech.tts.TextToSpeech;
import android.widget.Toast;

import com.example.applicationfinal.R;

import java.util.Locale;

/** 語音朗讀：使用手機內建 TTS（NFR-06），支援中文與越南文。 */
public final class Tts {
    private static TextToSpeech tts;
    private static boolean ready;
    private static String pendingText, pendingLang;
    private static Context appCtx;

    private Tts() {}

    public static void init(Context c) {
        if (tts != null) return;
        appCtx = c.getApplicationContext();
        tts = new TextToSpeech(appCtx, status -> {
            ready = status == TextToSpeech.SUCCESS;
            if (ready && pendingText != null) {
                speak(appCtx, pendingText, pendingLang);
                pendingText = null;
            }
        });
    }

    public static Locale locale(String lang) {
        return "vi".equals(lang) ? new Locale("vi", "VN") : Locale.TAIWAN;
    }

    public static void speak(Context c, String text, String lang) {
        init(c);
        if (!ready) {
            pendingText = text;
            pendingLang = lang;
            return;
        }
        int r = tts.setLanguage(locale(lang));
        if (r == TextToSpeech.LANG_MISSING_DATA || r == TextToSpeech.LANG_NOT_SUPPORTED) {
            Toast.makeText(c, R.string.tts_missing, Toast.LENGTH_LONG).show();
            return;
        }
        tts.setSpeechRate(0.9f);
        tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "care");
    }

    public static void stop() {
        if (tts != null) tts.stop();
    }
}
