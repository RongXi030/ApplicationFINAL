package com.example.applicationfinal.util

import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.widget.Toast
import androidx.core.content.FileProvider
import com.example.applicationfinal.R
import java.io.File
import java.io.FileOutputStream

/** 分享到 LINE：有安裝 LINE 就直接開 LINE，沒有就用系統分享選單。 */
object ShareUtil {
    const val LINE_PKG = "jp.naver.line.android"

    private fun hasLine(a: Activity): Boolean {
        return try {
            a.packageManager.getPackageInfo(LINE_PKG, 0)
            true
        } catch (e: PackageManager.NameNotFoundException) {
            false
        }
    }

    fun shareText(a: Activity, text: String) {
        val i = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
        launch(a, i)
    }

    fun shareImage(a: Activity, bmp: Bitmap, text: String) {
        try {
            val dir = File(a.cacheDir, "share")
            dir.mkdirs()
            val f = File(dir, "card_" + System.currentTimeMillis() + ".png")
            FileOutputStream(f).use { out -> bmp.compress(Bitmap.CompressFormat.PNG, 100, out) }
            val uri = FileProvider.getUriForFile(a, a.packageName + ".files", f)
            val i = Intent(Intent.ACTION_SEND).setType("image/png")
                .putExtra(Intent.EXTRA_STREAM, uri)
                .putExtra(Intent.EXTRA_TEXT, text)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            launch(a, i)
        } catch (e: Exception) {
            Toast.makeText(a, R.string.share_fail, Toast.LENGTH_SHORT).show()
        }
    }

    private fun launch(a: Activity, i: Intent) {
        if (hasLine(a)) {
            i.setPackage(LINE_PKG)
            try {
                a.startActivity(i)
                return
            } catch (ignored: Exception) {
                i.setPackage(null)
            }
        }
        a.startActivity(Intent.createChooser(i, a.getString(R.string.share_to)))
    }

    /**
     * 畫一張分享用圖卡：標題、副標、多行內容。
     * @param lines 每一行文字
     */
    fun card(title: String, subtitle: String, lines: List<String>, accent: Int, footer: String): Bitmap {
        val w = 1080
        val body = TextPaint(Paint.ANTI_ALIAS_FLAG)
        body.color = 0xFF1F2421.toInt()
        body.textSize = 46f
        val inner = w - 160
        var h = 360
        val ls = ArrayList<StaticLayout>(lines.size)
        for (line in lines) {
            val l = StaticLayout.Builder.obtain(line, 0, line.length, body, inner)
                .setAlignment(Layout.Alignment.ALIGN_NORMAL).setLineSpacing(0f, 1.15f).build()
            ls.add(l)
            h += l.height + 28
        }
        h += 160
        val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(b)
        c.drawColor(0xFFFAF7F2.toInt())
        val card = Paint(Paint.ANTI_ALIAS_FLAG)
        card.color = Color.WHITE
        c.drawRoundRect(RectF(40f, 40f, (w - 40).toFloat(), (h - 40).toFloat()), 48f, 48f, card)
        val band = Paint(Paint.ANTI_ALIAS_FLAG)
        band.color = accent
        c.drawRoundRect(RectF(40f, 40f, (w - 40).toFloat(), 250f), 48f, 48f, band)
        c.drawRect(40f, 200f, (w - 40).toFloat(), 250f, band)
        val tp = TextPaint(Paint.ANTI_ALIAS_FLAG)
        tp.color = Color.WHITE
        tp.textSize = 64f
        tp.isFakeBoldText = true
        c.drawText(title, 80f, 145f, tp)
        tp.textSize = 38f
        tp.isFakeBoldText = false
        c.drawText(subtitle, 80f, 212f, tp)
        var y = 310f
        for (l in ls) {
            c.save()
            c.translate(80f, y)
            l.draw(c)
            c.restore()
            y += (l.height + 28).toFloat()
        }
        val fp = TextPaint(Paint.ANTI_ALIAS_FLAG)
        fp.color = 0xFF5B635F.toInt()
        fp.textSize = 34f
        c.drawText(footer, 80f, (h - 90).toFloat(), fp)
        return b
    }
}
