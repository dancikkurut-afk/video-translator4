package com.videotranslator.app

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.app.Activity
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.animation.AccelerateDecelerateInterpolator
import android.view.animation.LinearInterpolator
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView

class SplashActivity : Activity() {

    private val title = "Video Translator"
    private val totalMs = 5000L

    private lateinit var root: FrameLayout
    private lateinit var row: LinearLayout
    private lateinit var logo: ImageView
    private lateinit var wave: View
    private lateinit var label: TextView

    private val anims = ArrayList<ValueAnimator>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Color.parseColor("#06081A")
        window.navigationBarColor = Color.parseColor("#06081A")

        val dp = resources.displayMetrics.density
        root = FrameLayout(this)
        root.background = GradientDrawable(
            GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(
                Color.parseColor("#0A0E2A"),
                Color.parseColor("#05070F"),
                Color.parseColor("#110A2E")
            )
        )
        root.alpha = 0f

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
        logo.setImageDrawable(makeGlassLogo())
        logo.scaleX = 1f
        logo.scaleY = 1f
        logo.alpha = 0f

        label = TextView(this)
        label.text = ""
        label.setTextColor(Color.WHITE)
        label.textSize = 18f
        label.setShadowLayer(12f, 0f, 0f, Color.parseColor("#4D7CFF"))
        label.setPadding((10 * dp).toInt(), 0, 0, 0)

        row = LinearLayout(this)
        row.orientation = LinearLayout.HORIZONTAL
        row.gravity = Gravity.CENTER_VERTICAL
        row.addView(logo, LinearLayout.LayoutParams((110 * dp).toInt(), (110 * dp).toInt()))
        row.addView(label, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ))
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

    // Убирает светлую подложку у картинки и делает её стеклянной на тёмном фоне
    private fun makeGlassLogo(): BitmapDrawable {
        val src = BitmapFactory.decodeResource(resources, R.drawable.app_icon)
        val out = Bitmap.createBitmap(src.width, src.height, Bitmap.Config.ARGB_8888)
        val px = IntArray(src.width * src.height)
        src.getPixels(px, 0, src.width, 0, 0, src.width, src.height)
        for (i in px.indices) {
            val c = px[i]
            val r = Color.red(c)
            val g = Color.green(c)
            val b = Color.blue(c)
            val bright = (r + g + b) / 3
            val alpha = if (bright > 235) 0 else if (bright > 200) (255 * (235 - bright) / 35) else 255
            px[i] = Color.argb(alpha, r, g, b)
        }
        out.setPixels(px, 0, src.width, 0, 0, src.width, src.height)
        return BitmapDrawable(resources, out)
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
            addUpdateListener {
                logo.alpha = it.animatedValue as Float
            }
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
                wave.alpha = (1f - f) * 0.7f
            }
        }

        val typeStart = 1300L
        val typeDur = 1300L
        val type = ValueAnimator.ofInt(0, title.length).apply {
            startDelay = typeStart
            duration = typeDur
            interpolator = LinearInterpolator()
            addUpdateListener {
                label.text = title.substring(0, it.animatedValue as Int)
            }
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

        anims.addAll(listOf(fadeIn, logoIn, waves, type, fadeOut))
        anims.forEach { it.start() }
    }

    override fun onDestroy() {
        anims.forEach { it.cancel() }
        super.onDestroy()
    }
}
