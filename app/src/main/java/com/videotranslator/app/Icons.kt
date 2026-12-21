package com.videotranslator.app

import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.drawable.Drawable

enum class Ic {
    PLAY, PAUSE, BACK, FORWARD, LINK, MIC, TRANSLATE,
    FOLDER, FULLSCREEN, SETTINGS, GLOBE, CHEVRON, INFO, STOP
}

class IconDrawable(var kind: Ic, tint: Int) : Drawable() {

    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val line = Paint(Paint.ANTI_ALIAS_FLAG)
    private val txt = Paint(Paint.ANTI_ALIAS_FLAG)
    private val path = Path()
    private val rect = RectF()

    init {
        fill.style = Paint.Style.FILL
        line.style = Paint.Style.STROKE
        line.strokeCap = Paint.Cap.ROUND
        line.strokeJoin = Paint.Join.ROUND
        line.strokeWidth = 2f
        txt.textAlign = Paint.Align.CENTER
        txt.isFakeBoldText = true
        txt.textSize = 12f
        recolor(tint)
    }

    fun recolor(tint: Int) {
        fill.color = tint
        line.color = tint
        txt.color = tint
        invalidateSelf()
    }

    fun set(k: Ic) {
        kind = k
        invalidateSelf()
    }

    override fun draw(c: Canvas) {
        val b = bounds
        val s = minOf(b.width(), b.height()).toFloat()
        if (s <= 0f) return
        c.save()
        c.translate(b.left + (b.width() - s) / 2f, b.top + (b.height() - s) / 2f)
        c.scale(s / 24f, s / 24f)
        when (kind) {
            Ic.PLAY -> {
                path.reset()
                path.moveTo(8f, 5f)
                path.lineTo(8f, 19f)
                path.lineTo(19f, 12f)
                path.close()
                c.drawPath(path, fill)
            }
            Ic.PAUSE -> {
                rect.set(6f, 5f, 10f, 19f)
                c.drawRoundRect(rect, 1.5f, 1.5f, fill)
                rect.set(14f, 5f, 18f, 19f)
                c.drawRoundRect(rect, 1.5f, 1.5f, fill)
            }
            Ic.BACK -> {
                path.reset()
                path.moveTo(4f, 12f)
                path.lineTo(12f, 6f)
                path.lineTo(12f, 18f)
                path.close()
                path.moveTo(12f, 12f)
                path.lineTo(20f, 6f)
                path.lineTo(20f, 18f)
                path.close()
                c.drawPath(path, fill)
            }
            Ic.FORWARD -> {
                path.reset()
                path.moveTo(20f, 12f)
                path.lineTo(12f, 6f)
                path.lineTo(12f, 18f)
                path.close()
                path.moveTo(12f, 12f)
                path.lineTo(4f, 6f)
                path.lineTo(4f, 18f)
                path.close()
                c.drawPath(path, fill)
            }
            Ic.LINK -> {
                c.save()
                c.rotate(-45f, 12f, 12f)
                rect.set(2f, 8.5f, 14f, 15.5f)
                c.drawRoundRect(rect, 3.5f, 3.5f, line)
                rect.set(10f, 8.5f, 22f, 15.5f)
                c.drawRoundRect(rect, 3.5f, 3.5f, line)
                c.restore()
            }
            Ic.MIC -> {
                rect.set(9f, 3f, 15f, 13f)
                c.drawRoundRect(rect, 3f, 3f, fill)
                rect.set(6f, 7f, 18f, 17f)
                c.drawArc(rect, 0f, 180f, false, line)
                c.drawLine(12f, 17f, 12f, 21f, line)
                c.drawLine(9f, 21f, 15f, 21f, line)
            }
            Ic.TRANSLATE -> {
                c.drawText("文A", 12f, 16f, txt)
            }
            Ic.FOLDER -> {
                path.reset()
                path.moveTo(3f, 7f)
                path.lineTo(3f, 18f)
                path.quadTo(3f, 19f, 4f, 19f)
                path.lineTo(20f, 19f)
                path.quadTo(21f, 19f, 21f, 18f)
                path.lineTo(21f, 9f)
                path.quadTo(21f, 8f, 20f, 8f)
                path.lineTo(11f, 8f)
                path.lineTo(9f, 6f)
                path.lineTo(4f, 6f)
                path.quadTo(3f, 6f, 3f, 7f)
                path.close()
                c.drawPath(path, fill)
            }
            Ic.FULLSCREEN -> {
                path.reset()
                path.moveTo(4f, 9f)
                path.lineTo(4f, 4f)
                path.lineTo(9f, 4f)
                path.moveTo(15f, 4f)
                path.lineTo(20f, 4f)
                path.lineTo(20f, 9f)
                path.moveTo(20f, 15f)
                path.lineTo(20f, 20f)
                path.lineTo(15f, 20f)
                path.moveTo(9f, 20f)
                path.lineTo(4f, 20f)
                path.lineTo(4f, 15f)
                c.drawPath(path, line)
            }
            Ic.SETTINGS -> {
                c.drawLine(4f, 7f, 20f, 7f, line)
                c.drawLine(4f, 12f, 20f, 12f, line)
                c.drawLine(4f, 17f, 20f, 17f, line)
                c.drawCircle(9f, 7f, 2.4f, fill)
                c.drawCircle(15f, 12f, 2.4f, fill)
                c.drawCircle(8f, 17f, 2.4f, fill)
            }
            Ic.GLOBE -> {
                c.drawCircle(12f, 12f, 9f, line)
                rect.set(8f, 3f, 16f, 21f)
                c.drawOval(rect, line)
                c.drawLine(3f, 12f, 21f, 12f, line)
            }
            Ic.CHEVRON -> {
                path.reset()
                path.moveTo(6f, 9f)
                path.lineTo(12f, 15f)
                path.lineTo(18f, 9f)
                c.drawPath(path, line)
            }
            Ic.INFO -> {
                c.drawCircle(12f, 12f, 9f, line)
                c.drawCircle(12f, 7.8f, 1.2f, fill)
                c.drawLine(12f, 11f, 12f, 17f, line)
            }
            Ic.STOP -> {
                rect.set(6f, 6f, 18f, 18f)
                c.drawRoundRect(rect, 2f, 2f, fill)
            }
        }
        c.restore()
    }

    override fun setAlpha(alpha: Int) {
        fill.alpha = alpha
        line.alpha = alpha
        txt.alpha = alpha
    }

    override fun setColorFilter(cf: ColorFilter?) {
        fill.colorFilter = cf
        line.colorFilter = cf
        txt.colorFilter = cf
    }

    @Suppress("OVERRIDE_DEPRECATION")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
}
