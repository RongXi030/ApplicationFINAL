package com.example.applicationfinal.util;

import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.net.Uri;
import android.text.Layout;
import android.text.StaticLayout;
import android.text.TextPaint;
import android.widget.Toast;

import androidx.core.content.FileProvider;

import com.example.applicationfinal.R;

import java.io.File;
import java.io.FileOutputStream;
import java.util.List;

/** 分享到 LINE：有安裝 LINE 就直接開 LINE，沒有就用系統分享選單。 */
public final class ShareUtil {
    private ShareUtil() {}

    public static final String LINE_PKG = "jp.naver.line.android";

    private static boolean hasLine(Activity a) {
        try {
            a.getPackageManager().getPackageInfo(LINE_PKG, 0);
            return true;
        } catch (PackageManager.NameNotFoundException e) {
            return false;
        }
    }

    public static void shareText(Activity a, String text) {
        Intent i = new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text);
        launch(a, i);
    }

    public static void shareImage(Activity a, Bitmap bmp, String text) {
        try {
            File dir = new File(a.getCacheDir(), "share");
            //noinspection ResultOfMethodCallIgnored
            dir.mkdirs();
            File f = new File(dir, "card_" + System.currentTimeMillis() + ".png");
            try (FileOutputStream out = new FileOutputStream(f)) {
                bmp.compress(Bitmap.CompressFormat.PNG, 100, out);
            }
            Uri uri = FileProvider.getUriForFile(a, a.getPackageName() + ".files", f);
            Intent i = new Intent(Intent.ACTION_SEND).setType("image/png")
                    .putExtra(Intent.EXTRA_STREAM, uri)
                    .putExtra(Intent.EXTRA_TEXT, text)
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            launch(a, i);
        } catch (Exception e) {
            Toast.makeText(a, R.string.share_fail, Toast.LENGTH_SHORT).show();
        }
    }

    private static void launch(Activity a, Intent i) {
        if (hasLine(a)) {
            i.setPackage(LINE_PKG);
            try {
                a.startActivity(i);
                return;
            } catch (Exception ignored) {
                i.setPackage(null);
            }
        }
        a.startActivity(Intent.createChooser(i, a.getString(R.string.share_to)));
    }

    /**
     * 畫一張分享用圖卡：標題、副標、多行內容。
     * @param lines 每一行文字
     */
    public static Bitmap card(String title, String subtitle, List<String> lines, int accent, String footer) {
        int w = 1080;
        TextPaint body = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        body.setColor(0xFF1F2421);
        body.setTextSize(46);
        int inner = w - 160;
        int h = 360;
        StaticLayout[] ls = new StaticLayout[lines.size()];
        for (int i = 0; i < lines.size(); i++) {
            ls[i] = StaticLayout.Builder.obtain(lines.get(i), 0, lines.get(i).length(), body, inner)
                    .setAlignment(Layout.Alignment.ALIGN_NORMAL).setLineSpacing(0, 1.15f).build();
            h += ls[i].getHeight() + 28;
        }
        h += 160;
        Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        c.drawColor(0xFFFAF7F2);
        Paint card = new Paint(Paint.ANTI_ALIAS_FLAG);
        card.setColor(Color.WHITE);
        c.drawRoundRect(new RectF(40, 40, w - 40, h - 40), 48, 48, card);
        Paint band = new Paint(Paint.ANTI_ALIAS_FLAG);
        band.setColor(accent);
        c.drawRoundRect(new RectF(40, 40, w - 40, 250), 48, 48, band);
        c.drawRect(40, 200, w - 40, 250, band);
        TextPaint tp = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        tp.setColor(Color.WHITE);
        tp.setTextSize(64);
        tp.setFakeBoldText(true);
        c.drawText(title, 80, 145, tp);
        tp.setTextSize(38);
        tp.setFakeBoldText(false);
        c.drawText(subtitle, 80, 212, tp);
        float y = 310;
        for (StaticLayout l : ls) {
            c.save();
            c.translate(80, y);
            l.draw(c);
            c.restore();
            y += l.getHeight() + 28;
        }
        TextPaint fp = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        fp.setColor(0xFF5B635F);
        fp.setTextSize(34);
        c.drawText(footer, 80, h - 90, fp);
        return b;
    }
}
