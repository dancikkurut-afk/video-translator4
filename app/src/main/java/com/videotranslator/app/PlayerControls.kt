package com.videotranslator.app

import android.content.res.ColorStateList
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.PopupMenu
import android.widget.SeekBar
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import java.util.Locale

class PlayerControls(private val ui: Ui, private val exo: ExoPlayer) {

    private class Circ(val box: FrameLayout, val icon: IconDrawable)

    val view = FrameLayout(ui.ctx)
    private val bars = FrameLayout(ui.ctx)
    private val handler = Handler(Looper.getMainLooper())
    private var dragging = false

    private val seek = SeekBar(ui.ctx)
    private val timeCur = ui.text("0:00", 12f, Pal.TEXT)
    private val timeTotal = ui.text("0:00", 12f, Pal.TEXT2)
    private val playCirc = circle(Ic.PLAY, 30, Pal.ACCENT)
    private val backCirc = circle(Ic.BACK, 22, 0x66000000)
    private val fwdCirc = circle(Ic.FORWARD, 22, 0x66000000)
    private val settingsIc = ui.icon(Ic.SETTINGS, Pal.TEXT, 36)

    private val hideRun = Runnable { hide() }

    private val tick = object : Runnable {
        override fun run() {
            update()
            handler.postDelayed(this, 500L)
        }
    }

    init {
        view.isClickable = true
        view.setOnClickListener { toggleBars() }

        val center = LinearLayout(ui.ctx)
        center.orientation = LinearLayout.HORIZONTAL
        center.gravity = Gravity.CENTER
        center.addView(backCirc.box, boxParams(46, 14))
        center.addView(playCirc.box, boxParams(68, 14))
        center.addView(fwdCirc.box, boxParams(46, 14))
        bars.addView(
            center,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER
            )
        )

        seek.progressTintList = ColorStateList.valueOf(Pal.ACCENT)
        seek.thumbTintList = ColorStateList.valueOf(Pal.ACCENT)
        seek.progressBackgroundTintList = ColorStateList.valueOf(0x55FFFFFF)
        seek.max = 1000

        settingsIc.setPadding(ui.dp(7), ui.dp(7), ui.dp(7), ui.dp(7))

        val bottom = LinearLayout(ui.ctx)
        bottom.orientation = LinearLayout.HORIZONTAL
        bottom.gravity = Gravity.CENTER_VERTICAL
        bottom.background = ui.bg(0x99000000.toInt(), 14)
        bottom.setPadding(ui.dp(12), ui.dp(2), ui.dp(6), ui.dp(2))
        bottom.addView(timeCur)
        bottom.addView(
            seek,
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        )
        bottom.addView(timeTotal)
        bottom.addView(settingsIc)

        val bp = FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT,
            Gravity.BOTTOM
        )
        bp.setMargins(ui.dp(10), 0, ui.dp(10), ui.dp(10))
        bars.addView(bottom, bp)

        view.addView(
            bars,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        )

        playCirc.box.setOnClickListener {
            togglePlay()
            scheduleHide()
        }
        backCirc.box.setOnClickListener {
            exo.seekTo(maxOf(0L, exo.currentPosition - 10000L))
            scheduleHide()
        }
        fwdCirc.box.setOnClickListener {
            seekForward()
            scheduleHide()
        }
        settingsIc.setOnClickListener {
            handler.removeCallbacks(hideRun)
            showSpeedMenu(settingsIc)
        }

        seek.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(sb: SeekBar?, progress: Int, fromUser: Boolean) {
                if (fromUser) {
                    timeCur.text = fmt(progress.toLong())
                }
            }

            override fun onStartTrackingTouch(sb: SeekBar?) {
                dragging = true
                handler.removeCallbacks(hideRun)
            }

            override fun onStopTrackingTouch(sb: SeekBar?) {
                exo.seekTo((sb?.progress ?: 0).toLong())
                dragging = false
                scheduleHide()
            }
        })

        exo.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                playCirc.icon.set(if (isPlaying) Ic.PAUSE else Ic.PLAY)
                if (isPlaying) {
                    scheduleHide()
                } else {
                    show()
                }
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_ENDED) {
                    show()
                }
            }
        })

        handler.post(tick)
    }

    private fun boxParams(sizeDp: Int, marginDp: Int): LinearLayout.LayoutParams {
        val p = LinearLayout.LayoutParams(ui.dp(sizeDp), ui.dp(sizeDp))
        p.setMargins(ui.dp(marginDp), 0, ui.dp(marginDp), 0)
        return p
    }

    private fun circle(kind: Ic, iconDp: Int, fill: Int): Circ {
        val box = FrameLayout(ui.ctx)
        val g = GradientDrawable()
        g.shape = GradientDrawable.OVAL
        g.setColor(fill)
        box.background = g
        val d = IconDrawable(kind, Pal.TEXT)
        val iv = ImageView(ui.ctx)
        iv.setImageDrawable(d)
        box.addView(
            iv,
            FrameLayout.LayoutParams(ui.dp(iconDp), ui.dp(iconDp), Gravity.CENTER)
        )
        box.isClickable = true
        ui.press(box)
        return Circ(box, d)
    }

    private fun fmt(ms: Long): String {
        val t = (ms / 1000L).toInt()
        val h = t / 3600
        val m = (t % 3600) / 60
        val s = t % 60
        return if (h > 0) {
            String.format(Locale.US, "%d:%02d:%02d", h, m, s)
        } else {
            String.format(Locale.US, "%d:%02d", m, s)
        }
    }

    private fun update() {
        val pos = exo.currentPosition
        val dur = exo.duration
        if (dur > 0L) {
            val d = dur.toInt()
            if (seek.max != d) {
                seek.max = d
            }
            timeTotal.text = fmt(dur)
            if (!dragging) {
                seek.progress = minOf(pos, dur).toInt()
                timeCur.text = fmt(pos)
            }
        } else if (!dragging) {
            timeCur.text = fmt(pos)
        }
    }

    private fun togglePlay() {
        if (exo.mediaItemCount == 0) return
        if (exo.isPlaying) {
            exo.pause()
        } else {
            if (exo.playbackState == Player.STATE_ENDED) {
                exo.seekTo(0L)
            }
            exo.play()
        }
    }

    private fun seekForward() {
        val dur = exo.duration
        val target = exo.currentPosition + 10000L
        exo.seekTo(if (dur > 0L) minOf(target, dur) else target)
    }

    private fun showSpeedMenu(anchor: View) {
        val menu = PopupMenu(ui.ctx, anchor)
        val speeds = floatArrayOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f)
        speeds.forEachIndexed { i, s ->
            menu.menu.add(0, i, i, "Скорость " + s + "x")
        }
        menu.setOnMenuItemClickListener { item ->
            exo.setPlaybackSpeed(speeds[item.itemId])
            true
        }
        menu.setOnDismissListener { scheduleHide() }
        menu.show()
    }

    fun show() {
        handler.removeCallbacks(hideRun)
        bars.visibility = View.VISIBLE
        bars.animate().alpha(1f).setDuration(150L).start()
        scheduleHide()
    }

    private fun hide() {
        bars.animate().alpha(0f).setDuration(200L).withEndAction {
            if (bars.alpha == 0f) {
                bars.visibility = View.GONE
            }
        }.start()
    }

    private fun toggleBars() {
        if (bars.visibility == View.VISIBLE && bars.alpha > 0.5f) {
            hide()
        } else {
            show()
        }
    }

    private fun scheduleHide() {
        handler.removeCallbacks(hideRun)
        if (exo.isPlaying) {
            handler.postDelayed(hideRun, 3000L)
        }
    }

    fun release() {
        handler.removeCallbacksAndMessages(null)
    }
}
