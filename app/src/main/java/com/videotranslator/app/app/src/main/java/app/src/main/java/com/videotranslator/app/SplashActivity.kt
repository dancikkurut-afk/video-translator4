package com.videotranslator.app

import android.animation.ValueAnimator
import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.animation.AccelerateDecelerateInterpolator
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView

class SplashActivity : Activity() {

    private val title = "Video Translator"

    private lateinit var root: FrameLayout
    private lateinit var glow: View
    private lateinit var logo: ImageView
    private lateinit var label: TextView

    private val anims = ArrayList<ValueAnimator>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Color.parseColor("#05070D")
        window.navigationBarColor = Color.parseColor("#05070D")

        val dp = resources.displayMetrics.density
        root = FrameLayout(this)
        root.setBackgroundColor(Color.parseColor("#05070D"))
        root.alpha = 0f

        glow = View(this)
        val g = GradientDrawable(
            GradientDrawable.Orientation.TL_BR,
            intArrayOf(Color.parseColor("#3366FF"), Color.parseColor("#00D0FF"))
        )
        g.shape = GradientDrawable.OVAL
        glow.background = g
        glow.alpha = 0f
        root.addView(glow, FrameLayout.LayoutParams((260 * dp).toInt(), (260 * dp).toInt(), Gravity.CENTER))

        logo = ImageView(this)
        logo.setImageResource(R.drawable.app_icon)
        logo.scaleX = 0.2f
        logo.scaleY = 0.2f
        logo.alpha = 0f
        val lp = FrameLayout.LayoutParams((180 * dp).toInt(), (180 * dp).toInt(), Gravity.CENTER)
        lp.bottomMargin = (60 * dp).toInt()
        root.addView(logo, lp)

        label = TextView(this)
        label.text = ""
        label.setTextColor(Color.WHITE)
        label.textSize = 22f
        label.setShadowLayer(14f, 0f, 0f, Color.parseColor("#00D0FF"))
        label.gravity = Gravity.CENTER
        val tp = FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.WRAP_CONTENT,
            FrameLayout.LayoutParams.WRAP_CONTENT,
            Gravity.CENTER
        )
        tp.topMargin = (150 * dp).toInt()
        root.addView(label, tp)

        setContentView(root)
        play()
    }

    private fun play() {
        val fadeBg = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 500
            addUpdateListener { root.alpha = it.animatedValue as Float }
        }

        val grow = ValueAnimator.ofFloat(0f, 1f).apply {
            startDelay = 500
            duration = 1000
            interpolator = AccelerateDecelerateInterpolator()
            addUpdateListener {
                val f = it.animatedValue as Float
                val s = 0.2f + 0.8f * f
                logo.scaleX = s
                logo.scaleY = s
                logo.alpha = f
                glow.alpha = f * 0.55f
            }
        }

        val typeStart = 1500L
        val typeDur = 1000L
        val type = ValueAnimator.ofInt(0, title.length).apply {
            startDelay = typeStart
            duration = typeDur
            interpolator = android.view.animation.LinearInterpolator()
            addUpdateListener {
                val n = it.animatedValue as Int
                label.text = title.substring(0, n)
            }
        }

        val pulse = ValueAnimator.ofFloat(0f, 1f, 0f).apply {
            startDelay = 2500
            duration = 700
            interpolator = AccelerateDecelerateInterpolator()
            addUpdateListener {
                glow.alpha = 0.55f + 0.2f * (it.animatedValue as Float)
            }
        }

        val fadeOut = ValueAnimator.ofFloat(1f, 0f).apply {
            startDelay = 3200
            duration = 800
            interpolator = AccelerateDecelerateInterpolator()
            addUpdateListener { root.alpha = it.animatedValue as Float }
            addListener(object : android.animation.AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: android.animation.Animator) {
                    startActivity(Intent(this@SplashActivity, MainActivity::class.java))
                    finish()
                    overridePendingTransition(0, 0)
                }
            })
        }

        anims.addAll(listOf(fadeBg, grow, type, pulse, fadeOut))
        anims.forEach { it.start() }
    }

    override fun onDestroy() {
        anims.forEach { it.cancel() }
        super.onDestroy()
    }
}
