package com.videotranslator.app

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.animation.AccelerateDecelerateInterpolator
import android.view.animation.DecelerateInterpolator
import android.view.animation.LinearInterpolator
import android.widget.FrameLayout
import android.widget.LinearLayout
import kotlin.random.Random

// Оригинальная иконка с мягкой световой волной, которая проходит по поверхности
class LogoView(ctx: Context, private val bmp: Bitmap) : View(ctx) {

    private var shine = 0f
    private val dst = RectF()
    private val plain = Paint(Paint.ANTI_ALIAS_FLAG)
    private val shinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_ATOP)
    }

    fun setShine(p: Float) {
        shine = p
        invalidate()
    }

    override fun onDraw(c: Canvas) {
        super.onDraw(c)
        val s = minOf(width, height).toFloat()
        val left = (width - s) / 2f
        val top = (height - s) / 2f
        dst.set(left, top, left + s, top + s)
        if (shine <= 0f || shine >= 1f) {
            c.drawBitmap(bmp, null, dst, plain)
            return
        }
        val layer = c.saveLayer(dst, null)
        c.drawBitmap(bmp, null, dst, plain)
        val x = left + s * (-0.5f + 2f * shine)
        shinePaint.shader = LinearGradient(
            x - s * 0.3f, top, x + s * 0.3f, top + s,
            intArrayOf(0x00FFFFFF, 0x80FFFFFF.toInt(), 0x00FFFFFF),
            null, Shader.TileMode.CLAMP
        )
        c.drawRect(dst, shinePaint)
        c.restoreToCount(layer)
    }
}

// Тонкая световая линия и несколько мелких частиц, которые медленно поднимаются
class AmbientView(ctx: Context, private val dp: Float) : View(ctx) {

    private var p = 0f
    private val rnd = Random(7)
    private val pts = Array(14) {
        floatArrayOf(rnd.nextFloat(), rnd.nextFloat(), 0.6f + rnd.nextFloat() * 1.4f, rnd.nextFloat())
    }
    private val dot = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.2f * dp
    }

    fun setProgress(v: Float) {
        p = v
        invalidate()
    }

    override fun onDraw(c: Canvas) {
        super.onDraw(c)
        val w = width.toFloat()
        val h = height.toFloat()
        val grow = (p * 2f).coerceIn(0f, 1f)
        val half = w * 0.34f * grow
        val ly = h * 0.66f
        line.shader = LinearGradient(
            w / 2f - half, 0f, w / 2f + half, 0f,
            intArrayOf(0x00000000, 0x8C6A8BFF.toInt(), 0x00000000),
            null, Shader.TileMode.CLAMP
        )
        c.drawLine(w / 2f - half, ly, w / 2f + half, ly, line)

        for (pt in pts) {
            val x = pt[0] * w
            val y = h * pt[1] - p * 50f * dp * pt[2]
            val a = Math.sin(p * Math.PI).toFloat() * 0.7f * (0.4f + pt[3])
            dot.alpha = (a.coerceIn(0f, 1f) * 255).toInt()
            c.drawCircle(x, y, (0.8f + pt[2]) * dp, dot)
        }
    }
}

// Надпись одной строкой: Video светлым, Translator градиентом
class WordmarkView(ctx: Context, private val dp: Float) : View(ctx) {

    private val a = "Video "
    private val b = "Translator"
    private val pa = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        typeface = Typeface.create("sans-serif-light", Typeface.NORMAL)
    }
    private val pb = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
    }
    private var wa = 0f
    private var wb = 0f
    private var base = 0f

    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) {
        pa.textSize = 26f * dp
        pb.textSize = 26f * dp
        val total = pa.measureText(a) + pb.measureText(b)
        if (total > w * 0.95f) {
            val k = w * 0.95f / total
            pa.textSize = pa.textSize * k
            pb.textSize = pb.textSize * k
        }
        wa = pa.measureText(a)
        wb = pb.measureText(b)
        base = h / 2f - (pb.ascent() + pb.descent()) / 2f
    }

    override fun onDraw(c: Canvas) {
        super.onDraw(c)
        val x0 = (width - wa - wb) / 2f
        c.drawText(a, x0, base, pa)
        pb.shader = LinearGradient(
            x0 + wa, 0f, x0 + wa + wb, 0f,
            intArrayOf(0xFF3FA9FF.toInt(), 0xFF5B6BFF.toInt(), 0xFF9B4DFF.toInt()),
            null, Shader.TileMode.CLAMP
        )
        c.drawText(b, x0 + wa, base, pb)
    }
}

class SplashActivity : Activity() {

    private val totalMs = 2400L
    private val bgColor = Color.parseColor("#0A0C18")

    private lateinit var root: FrameLayout
    private lateinit var glow: View
    private lateinit var ambient: AmbientView
    private lateinit var logo: LogoView
    private lateinit var wordmark: WordmarkView

    private val anims = ArrayList<ValueAnimator>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.setBackgroundDrawable(ColorDrawable(bgColor))
        window.statusBarColor = bgColor
        window.navigationBarColor = bgColor

        val dp = resources.displayMetrics.density
        root = FrameLayout(this)
        root.background = GradientDrawable(
            GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(
                Color.parseColor("#0A0C18"),
                Color.parseColor("#070A16"),
                Color.parseColor("#120B2E")
            )
        )
        root.alpha = 0f

        glow = View(this)
        glow.background = GradientDrawable().apply {
            gradientType = GradientDrawable.RADIAL_GRADIENT
            gradientRadius = 170f * dp
            colors = intArrayOf(Color.parseColor("#4D3D7CFF"), Color.parseColor("#00000000"))
        }
        glow.alpha = 0f
        root.addView(
            glow,
            FrameLayout.LayoutParams((340 * dp).toInt(), (340 * dp).toInt(), Gravity.CENTER)
        )

        ambient = AmbientView(this, dp)
        root.addView(
            ambient,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        )

        logo = LogoView(this, makeCleanLogo())
        logo.alpha = 0f
        logo.scaleX = 0.82f
        logo.scaleY = 0.82f

        wordmark = WordmarkView(this, dp)
        wordmark.alpha = 0f

        val column = LinearLayout(this)
        column.orientation = LinearLayout.VERTICAL
        column.gravity = Gravity.CENTER_HORIZONTAL
        column.addView(logo, LinearLayout.LayoutParams((120 * dp).toInt(), (120 * dp).toInt()))
        val wp = LinearLayout.LayoutParams((300 * dp).toInt(), (48 * dp).toInt())
        wp.topMargin = (14 * dp).toInt()
        column.addView(wordmark, wp)

        root.addView(
            column,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER
            )
        )

        setContentView(root)
        play(dp)
    }

    // Вырезает иконку: белый фон убирается только снаружи, от краёв картинки
    private fun makeCleanLogo(): Bitmap {
        val src = BitmapFactory.decodeResource(resources, R.drawable.app_icon)
        val w = src.width
        val h = if (src.height > 600) (src.height * 0.66f).toInt() else src.height
        val px = IntArray(w * h)
        src.getPixels(px, 0, w, 0, 0, w, h)

        fun isWhite(i: Int): Boolean {
            val c = px[i]
            val r = Color.red(c)
            val g = Color.green(c)
            val b = Color.blue(c)
            val mx = maxOf(r, maxOf(g, b))
            val mn = minOf(r, minOf(g, b))
            return mn > 200 && (mx - mn) < 40
        }

        val bg = BooleanArray(w * h)
        val queue = java.util.ArrayDeque<Int>()
        fun mark(i: Int) {
            if (!bg[i] && isWhite(i)) {
                bg[i] = true
                queue.add(i)
            }
        }
        for (x in 0 until w) {
            mark(x)
            mark((h - 1) * w + x)
        }
        for (y in 0 until h) {
            mark(y * w)
            mark(y * w + w - 1)
        }
        while (queue.isNotEmpty()) {
            val i = queue.poll()
            val x = i % w
            val y = i / w
            if (x > 0) mark(i - 1)
            if (x < w - 1) mark(i + 1)
            if (y > 0) mark(i - w)
            if (y < h - 1) mark(i + w)
        }

        for (i in px.indices) {
            val c = px[i]
            val alpha = if (bg[i]) 0 else 255
            px[i] = Color.argb(alpha, Color.red(c), Color.green(c), Color.blue(c))
        }
        return Bitmap.createBitmap(px, w, h, Bitmap.Config.ARGB_8888)
    }

    private fun play(dp: Float) {
        val fadeIn = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 350
            addUpdateListener { root.alpha = it.animatedValue as Float }
        }

        val logoIn = ValueAnimator.ofFloat(0f, 1f).apply {
            startDelay = 120
            duration = 800
            interpolator = DecelerateInterpolator(1.5f)
            addUpdateListener {
                val f = it.animatedValue as Float
                logo.alpha = f
                val s = 0.82f + 0.18f * f
                logo.scaleX = s
                logo.scaleY = s
            }
        }

        val glowIn = ValueAnimator.ofFloat(0f, 0.9f).apply {
            startDelay = 200
            duration = 900
            addUpdateListener { glow.alpha = it.animatedValue as Float }
        }

        val shine = ValueAnimator.ofFloat(0f, 1f).apply {
            startDelay = 800
            duration = 800
            interpolator = AccelerateDecelerateInterpolator()
            addUpdateListener { logo.setShine(it.animatedValue as Float) }
        }

        val ambientAnim = ValueAnimator.ofFloat(0f, 1f).apply {
            startDelay = 300
            duration = 1700
            interpolator = LinearInterpolator()
            addUpdateListener { ambient.setProgress(it.animatedValue as Float) }
        }

        val titleIn = ValueAnimator.ofFloat(0f, 1f).apply {
            startDelay = 700
            duration = 700
            interpolator = DecelerateInterpolator(1.5f)
            addUpdateListener {
                val f = it.animatedValue as Float
                wordmark.alpha = f
                wordmark.translationY = (1f - f) * 12f * dp
            }
        }

        val fadeOut = ValueAnimator.ofFloat(1f, 0f).apply {
            startDelay = totalMs - 600
            duration = 600
            interpolator = AccelerateDecelerateInterpolator()
            addUpdateListener { root.alpha = it.animatedValue as Float }
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) {
                    startActivity(Intent(this@SplashActivity, MainActivity::class.java))
                    finish()
                    overridePendingTransition(0, 0)
                }
            })
        }

        anims.addAll(listOf(fadeIn, logoIn, glowIn, shine, ambientAnim, titleIn, fadeOut))
        anims.forEach { it.start() }
    }

    override fun onDestroy() {
        anims.forEach { it.cancel() }
        super.onDestroy()
    }
}
