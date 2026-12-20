package com.example.applicationfinal.util

import android.annotation.SuppressLint
import android.content.Context
import android.speech.tts.TextToSpeech
import android.widget.Toast
import com.example.applicationfinal.R
import java.util.Locale

/** 語音朗讀：使用手機內建 TTS（NFR-06），支援中文與越南文。 */
@SuppressLint("StaticFieldLeak") // 只存 Application Context
object Tts {
    private var tts: TextToSpeech? = null
    private var ready = false
    private var pendingText: String? = null
    private var pendingLang: String? = null
    private var appCtx: Context? = null

    fun init(c: Context) {
        if (tts != null) return
        appCtx = c.applicationContext
        tts = TextToSpeech(appCtx) { status ->
            ready = status == TextToSpeech.SUCCESS
            if (ready && pendingText != null) {
                speak(appCtx!!, pendingText!!, pendingLang)
                pendingText = null
            }
        }
    }

    @Suppress("DEPRECATION")
    fun locale(lang: String?): Locale = if ("vi" == lang) Locale("vi", "VN") else Locale.TAIWAN

    fun speak(c: Context, text: String, lang: String?) {
        init(c)
        if (!ready) {
            pendingText = text
            pendingLang = lang
            return
        }
        val r = tts!!.setLanguage(locale(lang))
        if (r == TextToSpeech.LANG_MISSING_DATA || r == TextToSpeech.LANG_NOT_SUPPORTED) {
            Toast.makeText(c, R.string.tts_missing, Toast.LENGTH_LONG).show()
            return
        }
        tts!!.setSpeechRate(0.9f)
        tts!!.speak(text, TextToSpeech.QUEUE_FLUSH, null, "care")
    }

    fun stop() {
        tts?.stop()
    }
}
