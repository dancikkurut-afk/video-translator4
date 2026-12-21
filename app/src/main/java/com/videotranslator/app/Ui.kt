package com.videotranslator.app

import android.content.Context
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView

object Pal {
    val BG = 0xFF12141A.toInt()
    val CARD = 0xFF1D2029.toInt()
    val SURF = 0xFF252A38.toInt()
    val ACCENT = 0xFF8B72FF.toInt()
    val TEXT = 0xFFFFFFFF.toInt()
    val TEXT2 = 0xFF9298A8.toInt()
    val OK = 0xFF42D6A4.toInt()
    val DIV = 0xFF303543.toInt()
    val ACCENT_SOFT = 0x388B72FF
}

class Btn(val root: LinearLayout, val icon: ImageView, val label: TextView) {

    fun tint(color: Int) {
        label.setTextColor(color)
        (icon.drawable as IconDrawable).recolor(color)
    }

    fun setKind(k: Ic) {
        (icon.drawable as IconDrawable).set(k)
    }
}

class Ui(val ctx: Context) {

    private val density = ctx.resources.displayMetrics.density

    fun dp(v: Int): Int = (v * density + 0.5f).toInt()

    fun bg(
        color: Int,
        radiusDp: Int,
        strokeColor: Int = 0,
        strokeDp: Int = 0
    ): GradientDrawable {
        val g = GradientDrawable()
        g.setColor(color)
        g.cornerRadius = dp(radiusDp).toFloat()
        if (strokeDp > 0) {
            g.setStroke(dp(strokeDp), strokeColor)
        }
        return g
    }

    fun icon(kind: Ic, color: Int, sizeDp: Int): ImageView {
        val v = ImageView(ctx)
        v.setImageDrawable(IconDrawable(kind, color))
        v.layoutParams = ViewGroup.LayoutParams(dp(sizeDp), dp(sizeDp))
        return v
    }

    fun text(s: String, sizeSp: Float, color: Int, bold: Boolean = false): TextView {
        val t = TextView(ctx)
        t.text = s
        t.textSize = sizeSp
        t.setTextColor(color)
        if (bold) {
            t.setTypeface(t.typeface, Typeface.BOLD)
        }
        return t
    }

    fun press(v: View) {
        v.setOnTouchListener { view, ev ->
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN ->
                    view.animate().scaleX(0.96f).scaleY(0.96f).setDuration(80).start()
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL ->
                    view.animate().scaleX(1f).scaleY(1f).setDuration(120).start()
            }
            false
        }
    }

    fun button(
        label: String,
        kind: Ic?,
        fill: Int,
        stroke: Int,
        textColor: Int,
        heightDp: Int,
        radiusDp: Int
    ): Btn {
        val row = LinearLayout(ctx)
        row.orientation = LinearLayout.HORIZONTAL
        row.gravity = Gravity.CENTER
        row.background = bg(fill, radiusDp, stroke, if (stroke != 0) 1 else 0)
        row.minimumHeight = dp(heightDp)
        row.setPadding(dp(16), 0, dp(16), 0)
        val ic = icon(kind ?: Ic.PLAY, textColor, 20)
        if (kind == null) {
            ic.visibility = View.GONE
        }
        val tv = text(label, 14f, textColor, true)
        tv.setPadding(if (kind == null) 0 else dp(8), 0, 0, 0)
        row.addView(ic)
        row.addView(tv)
        row.isClickable = true
        press(row)
        return Btn(row, ic, tv)
    }
}
