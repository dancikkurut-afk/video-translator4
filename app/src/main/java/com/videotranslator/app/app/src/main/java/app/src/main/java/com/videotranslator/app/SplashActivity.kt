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
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.animation.AccelerateDecelerateInterpolator
import android.view.animation.LinearInterpolator
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout

class TitleView(ctx: Context, private val dp: Float) : View(ctx) {

    private val lineA = "Video"
    private val lineB = "Translator"
    private val colsA = intArrayOf(0xFFFFFFFF.toInt(), 0xFFC4D2FF.toInt(), 0xFF7F9BFF.toInt())
    private val colsB = intArrayOf(
        0xFF00D4FF.toInt(), 0xFF2F6BFF.toInt(), 0xFF7B2FFF.toInt(), 0xFFE020FF.toInt()
    )
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var progress = 0f
    private var size = 40f
    private var xA = 0f
    private var xB = 0f
    private var baseAy = 0f
    private var baseBy = 0f

    init {
        paint.typeface = Typeface.create(
            Typeface.create("sans-serif-black", Typeface.NORMAL),
            Typeface.ITALIC
        )
        paint.setShadowLayer(18f * dp, 0f, 0f, 0xCC3D7CFF.toInt())
    }

    fun setProgress(p: Float) {
        progress = p
        invalidate()
    }

    override fun onSizeChanged(w: Int, h: Int, oldW: Int, oldH: Int) {
        paint.textSize = 100f
        val wB = paint.measureText(lineB)
        size = 100f * (w * 0.98f) / wB
        paint.textSize = size
        val wA = paint.measureText(lineA)
        xA = w - wA - w * 0.02f
        xB = w * 0.01f
        baseAy = h * 0.44f
        baseBy = h * 0.96f
    }

    override fun onDraw(c: Canvas) {
        super.onDraw(c)
        paint.textSize = size
        val total = lineA.length + lineB.length
        paint.shader = LinearGradient(
            xA, 0f, xA + paint.measureText(lineA), 0f, colsA, null, Shader.TileMode.CLAMP
        )
        val next = drawLine(c, lineA, xA, baseAy, 0, total)
        paint.shader = LinearGradient(
            xB, 0f, xB + paint.measureText(lineB), 0f, colsB, null, Shader.TileMode.CLAMP
        )
        drawLine(c, lineB, xB, baseBy, next, total)
        paint.shader = null
    }

    // Каждая буква проявляется по очереди, слева направо
    private fun drawLine(c: Canvas, s: String, x0: Float, y: Float, start: Int, total: Int): Int {
        var x = x0
        var i = start
        for (ch in s) {
            val local = ((progress * (total + 2)) - i) / 3f
            paint.alpha = (local.coerceIn(0f, 1f) * 255).toInt()
            val one = ch.toString()
            c.drawText(one, x, y, paint)
            x += paint.measureText(one)
            i++
        }
        return i
    }
}

class SplashActivity : Activity() {

    private val totalMs = 5000L
    private val bgColor = Color.parseColor("#0A0C18")

    private lateinit var root: FrameLayout
    private lateinit var glow: View
    private lateinit var wave: View
    private lateinit var logo: ImageView
    private lateinit var title: TitleView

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
            gradientRadius = 220f * dp
            colors = intArrayOf(Color.parseColor("#663D7CFF"), Color.parseColor("#00000000"))
        }
        glow.alpha = 0f
        root.addView(
            glow,
            FrameLayout.LayoutParams((440 * dp).toInt(), (440 * dp).toInt(), Gravity.CENTER)
        )

        wave = View(this)
        wave.background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(Color.TRANSPARENT)
            setStroke((2 * dp).toInt(), Color.parseColor("#6A5CFF"))
        }
        wave.alpha = 0f
        root.addView(
            wave,
            FrameLayout.LayoutParams((200 * dp).toInt(), (200 * dp).toInt(), Gravity.CENTER)
        )

        logo = ImageView(this)
        logo.setImageDrawable(makeCleanLogo())
        logo.alpha = 0f

        title = TitleView(this, dp)

        val row = LinearLayout(this)
        row.orientation = LinearLayout.HORIZONTAL
        row.gravity = Gravity.CENTER_VERTICAL
        row.addView(logo, LinearLayout.LayoutParams((96 * dp).toInt(), (96 * dp).toInt()))
        val tp = LinearLayout.LayoutParams((270 * dp).toInt(), (120 * dp).toInt())
        tp.leftMargin = (8 * dp).toInt()
        row.addView(title, tp)

        root.addView(
            row,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER
            )
        )

        setContentView(root)
        play()
    }

    // Убирает белую подложку у иконки и нижнюю плашку с подписью
    private fun makeCleanLogo(): BitmapDrawable {
        val src = BitmapFactory.decodeResource(resources, R.drawable.app_icon)
        val h = if (src.height > 600) (src.height * 0.66f).toInt() else src.height
        val cut = Bitmap.createBitmap(src, 0, 0, src.width, h)
        val w = cut.width
        val px = IntArray(w * h)
        cut.getPixels(px, 0, w, 0, 0, w, h)
        for (i in px.indices) {
            val c = px[i]
            val r = Color.red(c)
            val g = Color.green(c)
            val b = Color.blue(c)
            val mx = maxOf(r, maxOf(g, b))
            val mn = minOf(r, minOf(g, b))
            val gray = (mx - mn) < 28
            val alpha = when {
                gray && mn > 232 -> 0
                gray && mn > 196 -> 255 * (232 - mn) / 36
                else -> 255
            }
            px[i] = Color.argb(alpha, r, g, b)
        }
        return BitmapDrawable(resources, Bitmap.createBitmap(px, w, h, Bitmap.Config.ARGB_8888))
    }

    private fun play() {
        val fadeIn = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 400
            addUpdateListener { root.alpha = it.animatedValue as Float }
        }

        val logoIn = ValueAnimator.ofFloat(0f, 1f).apply {
            startDelay = 400
            duration = 900
            interpolator = AccelerateDecelerateInterpolator()
            addUpdateListener { logo.alpha = it.animatedValue as Float }
        }

        val glowIn = ValueAnimator.ofFloat(0f, 0.9f).apply {
            startDelay = 300
            duration = 900
            addUpdateListener { glow.alpha = it.animatedValue as Float }
        }

        val waves = ValueAnimator.ofFloat(0f, 1f).apply {
            startDelay = 900
            duration = 1800
            repeatCount = ValueAnimator.INFINITE
            interpolator = LinearInterpolator()
            addUpdateListener {
                val f = it.animatedValue as Float
                val s = 0.9f + 0.9f * f
                wave.scaleX = s
                wave.scaleY = s
                wave.alpha = (1f - f) * 0.6f
            }
        }

        val titleIn = ValueAnimator.ofFloat(0f, 1f).apply {
            startDelay = 1300
            duration = 1400
            interpolator = LinearInterpolator()
            addUpdateListener { title.setProgress(it.animatedValue as Float) }
        }

        val pulse = ValueAnimator.ofFloat(0.9f, 0.6f, 0.9f).apply {
            startDelay = 2700
            duration = 700
            interpolator = AccelerateDecelerateInterpolator()
            addUpdateListener { glow.alpha = it.animatedValue as Float }
        }

        val fadeOut = ValueAnimator.ofFloat(1f, 0f).apply {
            startDelay = totalMs - 800
            duration = 800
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

        anims.addAll(listOf(fadeIn, logoIn, glowIn, waves, titleIn, pulse, fadeOut))
        anims.forEach { it.start() }
    }

    override fun onDestroy() {
        anims.forEach { it.cancel() }
        super.onDestroy()
    }
}
