package com.example.applicationfinal.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.view.View

/** 簡單折線圖：每晚半夜起來次數（FR-02-3）。也可畫成直條圖（mode=bars）。 */
class LineChartView(c: Context) : View(c) {
    private var values = IntArray(0)
    private var labels: Array<String> = arrayOf()
    private var color = Ui.PRIMARY
    private var bars = false
    private val line = Paint(Paint.ANTI_ALIAS_FLAG)
    private val dot = Paint(Paint.ANTI_ALIAS_FLAG)
    private val grid = Paint(Paint.ANTI_ALIAS_FLAG)
    private val text = Paint(Paint.ANTI_ALIAS_FLAG)
    private val value = Paint(Paint.ANTI_ALIAS_FLAG)
    private val barPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val path = Path()

    init {
        line.style = Paint.Style.STROKE
        line.strokeWidth = Ui.dp(c, 3).toFloat()
        grid.color = Ui.LINE
        grid.strokeWidth = Ui.dp(c, 1).toFloat()
        text.color = Ui.SUB
        text.textAlign = Paint.Align.CENTER
        text.textSize = Ui.dp(c, 14) * c.resources.configuration.fontScale
        value.color = Ui.TEXT
        value.textAlign = Paint.Align.CENTER
        value.isFakeBoldText = true
        value.textSize = Ui.dp(c, 15) * c.resources.configuration.fontScale
    }

    fun setData(values: IntArray, labels: Array<String>, color: Int, bars: Boolean) {
        this.values = values
        this.labels = labels
        this.color = color
        this.bars = bars
        invalidate()
    }

    override fun onMeasure(w: Int, h: Int) {
        setMeasuredDimension(MeasureSpec.getSize(w), Ui.dp(context, 180))
    }

    override fun onDraw(c: Canvas) {
        val n = values.size
        if (n == 0) return
        val pad = Ui.dp(context, 16).toFloat()
        val bottom = height - text.textSize - pad
        val top = pad + value.textSize
        val left = pad
        val right = width - pad
        var max = 2
        for (v in values) max = Math.max(max, v)
        c.drawLine(left, bottom, right, bottom, grid)
        val step = (right - left) / n
        line.color = color
        dot.color = color
        path.reset()
        barPaint.color = color
        for (i in 0 until n) {
            val x = left + step * (i + 0.5f)
            val y = bottom - (bottom - top) * values[i] / max
            if (bars) {
                val bw = step * 0.55f
                c.drawRoundRect(
                    x - bw / 2, y, x + bw / 2, bottom,
                    Ui.dp(context, 4).toFloat(), Ui.dp(context, 4).toFloat(), barPaint
                )
            } else {
                if (i == 0) path.moveTo(x, y)
                else path.lineTo(x, y)
            }
            c.drawText(labels[i], x, height - pad / 2, text)
            c.drawText(values[i].toString(), x, y - Ui.dp(context, 8), value)
        }
        if (!bars) {
            c.drawPath(path, line)
            for (i in 0 until n) {
                val x = left + step * (i + 0.5f)
                val y = bottom - (bottom - top) * values[i] / max
                c.drawCircle(x, y, Ui.dp(context, 5).toFloat(), dot)
            }
        }
    }
}
