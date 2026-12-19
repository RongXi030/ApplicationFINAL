package com.example.applicationfinal.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.view.View;

/** 簡單折線圖：每晚半夜起來次數（FR-02-3）。也可畫成直條圖（mode=bars）。 */
public class LineChartView extends View {
    private int[] values = new int[0];
    private String[] labels = new String[0];
    private int color = Ui.PRIMARY;
    private boolean bars;
    private final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint dot = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint grid = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint value = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint barPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();

    public LineChartView(Context c) {
        super(c);
        line.setStyle(Paint.Style.STROKE);
        line.setStrokeWidth(Ui.dp(c, 3));
        grid.setColor(Ui.LINE);
        grid.setStrokeWidth(Ui.dp(c, 1));
        text.setColor(Ui.SUB);
        text.setTextAlign(Paint.Align.CENTER);
        text.setTextSize(Ui.dp(c, 14) * c.getResources().getConfiguration().fontScale);
        value.setColor(Ui.TEXT);
        value.setTextAlign(Paint.Align.CENTER);
        value.setFakeBoldText(true);
        value.setTextSize(Ui.dp(c, 15) * c.getResources().getConfiguration().fontScale);
    }

    public void setData(int[] values, String[] labels, int color, boolean bars) {
        this.values = values;
        this.labels = labels;
        this.color = color;
        this.bars = bars;
        invalidate();
    }

    @Override
    protected void onMeasure(int w, int h) {
        setMeasuredDimension(MeasureSpec.getSize(w), Ui.dp(getContext(), 180));
    }

    @Override
    protected void onDraw(Canvas c) {
        int n = values.length;
        if (n == 0) return;
        float pad = Ui.dp(getContext(), 16);
        float bottom = getHeight() - text.getTextSize() - pad;
        float top = pad + value.getTextSize();
        float left = pad, right = getWidth() - pad;
        int max = 2;
        for (int v : values) max = Math.max(max, v);
        c.drawLine(left, bottom, right, bottom, grid);
        float step = (right - left) / n;
        line.setColor(color);
        dot.setColor(color);
        path.reset();
        barPaint.setColor(color);
        for (int i = 0; i < n; i++) {
            float x = left + step * (i + 0.5f);
            float y = bottom - (bottom - top) * values[i] / max;
            if (bars) {
                float bw = step * 0.55f;
                c.drawRoundRect(x - bw / 2, y, x + bw / 2, bottom, Ui.dp(getContext(), 4), Ui.dp(getContext(), 4), barPaint);
            } else {
                if (i == 0) path.moveTo(x, y);
                else path.lineTo(x, y);
            }
            c.drawText(labels[i], x, getHeight() - pad / 2, text);
            c.drawText(String.valueOf(values[i]), x, y - Ui.dp(getContext(), 8), value);
        }
        if (!bars) {
            c.drawPath(path, line);
            for (int i = 0; i < n; i++) {
                float x = left + step * (i + 0.5f);
                float y = bottom - (bottom - top) * values[i] / max;
                c.drawCircle(x, y, Ui.dp(getContext(), 5), dot);
            }
        }
    }
}
