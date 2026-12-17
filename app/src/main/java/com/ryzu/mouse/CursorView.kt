package com.ryzu.mouse

import android.content.Context
import android.graphics.*
import android.view.View

class CursorView(ctx: Context) : View(ctx) {
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = Color.WHITE
        strokeJoin = Paint.Join.ROUND
    }
    private val path = Path()

    fun setColor(c: Int) { fill.color = c; invalidate() }

    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) {
        val a = w.toFloat(); val b = h.toFloat()
        path.reset()
        path.moveTo(0f, 0f)
        path.lineTo(0f, b * 0.85f)
        path.lineTo(a * 0.22f, b * 0.66f)
        path.lineTo(a * 0.38f, b * 0.98f)
        path.lineTo(a * 0.52f, b * 0.92f)
        path.lineTo(a * 0.36f, b * 0.60f)
        path.lineTo(a * 0.66f, b * 0.60f)
        path.close()
        stroke.strokeWidth = a * 0.05f
    }

    override fun onDraw(canvas: Canvas) {
        canvas.drawPath(path, fill)
        canvas.drawPath(path, stroke)
    }
}
