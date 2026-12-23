package com.kivboard.android

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.view.View
import kotlin.math.roundToInt

// A single drawing per tile keeps the preview light and avoids creating
// hundreds of buttons or starting an IME inside Settings.
internal class LayoutPreview(context: Context, private val theme: KeyboardTheme) : View(context) {
    var rows = qwertyRows
        set(value) {
            field = value
            invalidate()
        }

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
    }
    private fun icon(id: Int) = context.getDrawable(id)!!.mutate().apply { setTint(theme.ink) }
    private val shift = icon(R.drawable.key_shift)
    private val delete = icon(R.drawable.key_backspace)
    private val enter = icon(R.drawable.key_enter)
    private val emoji = icon(R.drawable.key_emoji)

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val width = MeasureSpec.getSize(widthMeasureSpec)
        setMeasuredDimension(width, resolveSize((width * 0.50f).roundToInt(), heightMeasureSpec))
    }

    override fun onDraw(canvas: Canvas) {
        // Draw in a 100 x 50 box, in the same proportions on every display.
        val scale = width / 100f
        if (scale == 0f) return
        canvas.save()
        canvas.scale(scale, scale)
        paint.color = theme.surface
        canvas.drawRoundRect(0f, 0f, 100f, 50f, 5f, 5f, paint)
        for ((i, row) in rows.withIndex()) {
            val modifiers = i == 2
            val extra = if (modifiers) 3 else if (rowGutter(i, row.length)) 1 else 0
            val unit = 96f / (row.length + extra)
            val y = 2f + i * 11.5f
            var x = 2f + extra * unit / 2
            if (modifiers) {
                key(canvas, 2f, y, unit * 1.5f, theme.modifier, shift)
                key(canvas, 98f - unit * 1.5f, y, unit * 1.5f, theme.modifier, delete)
            }
            paint.textSize = minOf(6.4f, unit * 0.71f)
            val baseline = y + 5.75f - (paint.ascent() + paint.descent()) / 2
            for (letter in row) {
                key(canvas, x, y, unit, theme.letter)
                paint.color = theme.ink
                canvas.drawText(letter.uppercase(), x + unit / 2, baseline, paint)
                x += unit
            }
        }
        key(canvas, 2f, 36.5f, 12f, theme.action)
        key(canvas, 14f, 36.5f, 12f, theme.action, emoji)
        key(canvas, 26f, 36.5f, 47f, theme.letter)
        key(canvas, 73f, 36.5f, 8f, theme.letter)
        key(canvas, 81f, 36.5f, 17f, theme.fill, enter)
        paint.color = theme.ink
        paint.textSize = 4.5f
        canvas.drawText("123", 8f, 44f, paint)
        canvas.drawCircle(77f, 44f, 0.8f, paint)
        canvas.restore()
    }

    private fun key(canvas: Canvas, x: Float, y: Float, w: Float, color: Int, icon: Drawable? = null) {
        paint.color = color
        canvas.drawRoundRect(x + 0.58f, y + 0.8f, x + w - 0.58f, y + 10.7f, 1.55f, 1.55f, paint)
        if (icon != null) {
            canvas.save()
            canvas.translate(x + w / 2 - 3.5f, y + 2.25f)
            icon.setBounds(0, 0, 7, 7)
            icon.draw(canvas)
            canvas.restore()
        }
    }
}
