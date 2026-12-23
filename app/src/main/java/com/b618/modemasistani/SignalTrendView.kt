package com.b618.modemasistani

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.util.AttributeSet
import android.view.View
import androidx.core.content.ContextCompat

class SignalTrendView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private val scores = mutableListOf<Int>()

    private val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.divider)
        strokeWidth = 2f
    }
    private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.accent_blue)
        strokeWidth = 5f
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.text_secondary)
        textSize = 28f
    }

    fun updateScores(newScores: List<Int>) {
        scores.clear()
        scores.addAll(newScores.takeLast(20))
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        val padLeft = 16f
        val padRight = 16f
        val padTop = 20f
        val padBottom = 20f

        // Background guide lines (0, 50, 100)
        canvas.drawLine(padLeft, padTop, w - padRight, padTop, gridPaint)
        canvas.drawLine(padLeft, h / 2f, w - padRight, h / 2f, gridPaint)
        canvas.drawLine(padLeft, h - padBottom, w - padRight, h - padBottom, gridPaint)

        if (scores.isEmpty()) {
            canvas.drawText("Ölçüm geldikçe canlı skor grafiği burada çizilir", padLeft + 8f, h / 2f - 8f, textPaint)
            return
        }

        val usableW = (w - padLeft - padRight).coerceAtLeast(1f)
        val usableH = (h - padTop - padBottom).coerceAtLeast(1f)
        val stepX = if (scores.size == 1) 0f else usableW / (scores.size - 1)

        val path = Path()
        scores.forEachIndexed { idx, score ->
            val clamped = score.coerceIn(0, 100)
            val x = if (scores.size == 1) w / 2f else padLeft + idx * stepX
            val y = padTop + usableH * (1f - clamped / 100f)
            if (idx == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        canvas.drawPath(path, linePaint)

        scores.forEachIndexed { idx, score ->
            val clamped = score.coerceIn(0, 100)
            val x = if (scores.size == 1) w / 2f else padLeft + idx * stepX
            val y = padTop + usableH * (1f - clamped / 100f)
            val cRes = when {
                clamped >= 75 -> R.color.accent_green
                clamped >= 50 -> R.color.accent_amber
                else -> R.color.accent_red
            }
            dotPaint.color = ContextCompat.getColor(context, cRes)
            canvas.drawCircle(x, y, 7f, dotPaint)
        }
    }
}
