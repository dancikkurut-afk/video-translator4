package com.videotranslator.app

import android.app.Activity
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.text.InputType
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.view.inputmethod.EditorInfo
import android.webkit.WebView
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView

class Mode(val box: LinearLayout, val icon: ImageView, val label: TextView)

class MainUi(private val a: Activity, val exo: ExoPlayer) {

    private val ui = Ui(a)

    private fun dp(v: Int): Int = ui.dp(v)

    val root = LinearLayout(a)

    val urlInput = EditText(a)
    val openBtn = ui.button("Открыть", null, Pal.ACCENT, 0, Pal.TEXT, 40, 12)
    private val urlBar = LinearLayout(a)

    val modePlayer = mode("Плеер", Ic.PLAY)
    val modeBrowser = mode("Браузер", Ic.GLOBE)
    val modeFile = mode("Файл", Ic.FOLDER)
    val modeFull = mode("Весь экран", Ic.FULLSCREEN)
    private val modeBar = LinearLayout(a)
    val header = LinearLayout(a)

    val playerView = PlayerView(a)
    val web = WebView(a)
    val controls = PlayerControls(ui, exo)
    val subEn = ui.text("", 12f, Pal.TEXT2)
    val subRu = ui.text("", 17f, Pal.TEXT, true)
    val subsBox = LinearLayout(a)
    val holder = FrameLayout(a)

    val voiceCard = LinearLayout(a)
    val voiceName = ui.text("Загружаю голоса...", 15f, Pal.TEXT, true)
    val pitchChip = ui.text("Тембр Google: обычный", 12f, Pal.TEXT2)
    val previewBtn = ui.button("Проба голоса", Ic.PLAY, Pal.SURF, 0, Pal.TEXT, 36, 18)
    val toggleBtn = ui.button("Начать перевод", Ic.TRANSLATE, Pal.ACCENT, 0, Pal.TEXT, 56, 16)
    val settingsBtn = ui.button(
        "Настройки голоса Google", Ic.SETTINGS, 0, Pal.DIV, Pal.TEXT2, 48, 16
    )
    val statusLine = ui.text("Подготовка...", 13f, Pal.TEXT2)
    val infoCard = LinearLayout(a)
    val infoText = ui.text("", 13f, Pal.TEXT2)
    val panel = LinearLayout(a)
    private val side = ScrollView(a)
    private val sideBox = LinearLayout(a)

    private var fullMode = false
    private var lastLandscape = false
    private var insL = 0
    private var insT = 0
    private var insR = 0
    private var insB = 0

    init {
        root.setBackgroundColor(Pal.BG)

        urlInput.setSingleLine(true)
        urlInput.background = null
        urlInput.setTextColor(Pal.TEXT)
        urlInput.setHintTextColor(Pal.TEXT2)
        urlInput.textSize = 14f
        urlInput.ellipsize = TextUtils.TruncateAt.END
        urlInput.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
        urlInput.imeOptions = EditorInfo.IME_ACTION_GO
        urlInput.hint = "Прямая ссылка на видео (mp4, m3u8)"

        urlBar.orientation = LinearLayout.HORIZONTAL
        urlBar.gravity = Gravity.CENTER_VERTICAL
        urlBar.background = ui.bg(Pal.CARD, 16)
        urlBar.setPadding(dp(14), dp(6), dp(6), dp(6))
        urlBar.addView(ui.icon(Ic.LINK, Pal.TEXT2, 20))
        val lpUrl = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        lpUrl.setMargins(dp(8), 0, dp(8), 0)
        urlBar.addView(urlInput, lpUrl)
        urlBar.addView(openBtn.root)

        modeBar.orientation = LinearLayout.HORIZONTAL
        modeBar.background = ui.bg(Pal.CARD, 16)
        modeBar.setPadding(dp(4), dp(4), dp(4), dp(4))
        for (m in listOf(modePlayer, modeBrowser, modeFile, modeFull)) {
            val lp = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            lp.setMargins(dp(2), 0, dp(2), 0)
            modeBar.addView(m.box, lp)
        }
        setActiveMode(true)

        header.orientation = LinearLayout.VERTICAL
        header.addView(urlBar)
        header.addView(modeBar, lpTop(8))

        playerView.useController = false
        playerView.player = exo
        playerView.setBackgroundColor(Color.BLACK)

        subEn.gravity = Gravity.CENTER
        subRu.gravity = Gravity.CENTER
        subsBox.orientation = LinearLayout.VERTICAL
        subsBox.gravity = Gravity.CENTER
        subsBox.background = ui.bg(0xB3000000.toInt(), 12)
        subsBox.setPadding(dp(12), dp(8), dp(12), dp(8))
        subsBox.visibility = View.GONE
        subsBox.addView(subEn)
        subsBox.addView(subRu)

        holder.background = ui.bg(Color.BLACK, 16)
        holder.clipToOutline = true
        holder.addView(
            playerView,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        )
        holder.addView(
            web,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        )
        holder.addView(
            controls.view,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        )
        val sp = FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT,
            Gravity.BOTTOM
        )
        sp.setMargins(dp(12), 0, dp(12), dp(88))
        holder.addView(subsBox, sp)

        val micWrap = FrameLayout(a)
        val oval = GradientDrawable()
        oval.shape = GradientDrawable.OVAL
        oval.setColor(Pal.SURF)
        micWrap.background = oval
        micWrap.addView(
            ui.icon(Ic.MIC, Pal.ACCENT, 22),
            FrameLayout.LayoutParams(dp(22), dp(22), Gravity.CENTER)
        )

        val col = LinearLayout(a)
        col.orientation = LinearLayout.VERTICAL
        voiceName.maxLines = 1
        voiceName.ellipsize = TextUtils.TruncateAt.END
        col.addView(ui.text("Голос озвучки", 12f, Pal.TEXT2))
        col.addView(voiceName)

        voiceCard.orientation = LinearLayout.HORIZONTAL
        voiceCard.gravity = Gravity.CENTER_VERTICAL
        voiceCard.background = ui.bg(Pal.CARD, 16)
        voiceCard.setPadding(dp(14), dp(12), dp(14), dp(12))
        voiceCard.isClickable = true
        ui.press(voiceCard)
        voiceCard.addView(micWrap, LinearLayout.LayoutParams(dp(40), dp(40)))
        val cp = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        cp.setMargins(dp(12), 0, dp(8), 0)
        voiceCard.addView(col, cp)
        voiceCard.addView(ui.icon(Ic.CHEVRON, Pal.TEXT2, 22))

        pitchChip.background = ui.bg(Pal.SURF, 18)
        pitchChip.setPadding(dp(14), dp(9), dp(14), dp(9))
        pitchChip.isClickable = true
        ui.press(pitchChip)

        val voiceRow = LinearLayout(a)
        voiceRow.orientation = LinearLayout.HORIZONTAL
        voiceRow.gravity = Gravity.CENTER_VERTICAL
        val pc = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        pc.setMargins(0, 0, dp(8), 0)
        voiceRow.addView(pitchChip, pc)
        voiceRow.addView(previewBtn.root)

        infoCard.orientation = LinearLayout.HORIZONTAL
        infoCard.gravity = Gravity.CENTER_VERTICAL
        infoCard.background = ui.bg(Pal.SURF, 14, Pal.DIV, 1)
        infoCard.setPadding(dp(12), dp(10), dp(12), dp(10))
        infoCard.visibility = View.GONE
        infoCard.addView(ui.icon(Ic.INFO, Pal.ACCENT, 20))
        val ip = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        ip.setMargins(dp(10), 0, 0, 0)
        infoCard.addView(infoText, ip)
        statusLine.gravity = Gravity.CENTER

        panel.orientation = LinearLayout.VERTICAL
        panel.addView(voiceCard, lpTop(0))
        panel.addView(voiceRow, lpTop(8))
        panel.addView(toggleBtn.root, lpTop(12))
        panel.addView(settingsBtn.root, lpTop(8))
        panel.addView(infoCard, lpTop(10))
        panel.addView(statusLine, lpTop(10))

        side.isVerticalScrollBarEnabled = false
        sideBox.orientation = LinearLayout.VERTICAL
        side.addView(
            sideBox,
            ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        )

        installInsets()
        layout(false)
    }

    private fun lpTop(top: Int): LinearLayout.LayoutParams {
        val p = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        )
        p.topMargin = dp(top)
        return p
    }

    private fun mode(label: String, kind: Ic): Mode {
        val box = LinearLayout(a)
        box.orientation = LinearLayout.VERTICAL
        box.gravity = Gravity.CENTER
        box.setPadding(dp(4), dp(8), dp(4), dp(8))
        val ic = ui.icon(kind, Pal.TEXT2, 22)
        val tv = ui.text(label, 11f, Pal.TEXT2)
        tv.gravity = Gravity.CENTER
        tv.maxLines = 1
        box.addView(ic)
        box.addView(tv)
        box.isClickable = true
        ui.press(box)
        return Mode(box, ic, tv)
    }

    private fun style(m: Mode, active: Boolean) {
        m.box.background = if (active) ui.bg(Pal.ACCENT_SOFT, 12) else null
        val col = if (active) Pal.ACCENT else Pal.TEXT2
        m.label.setTextColor(col)
        (m.icon.drawable as IconDrawable).recolor(col)
    }

    fun setActiveMode(player: Boolean) {
        style(modePlayer, player)
        style(modeBrowser, !player)
    }

    fun setTranslating(on: Boolean) {
        if (on) {
            toggleBtn.label.text = "Остановить перевод"
            toggleBtn.setKind(Ic.STOP)
            toggleBtn.root.background = ui.bg(Pal.SURF, 16, Pal.ACCENT, 2)
            toggleBtn.tint(Pal.ACCENT)
        } else {
            toggleBtn.label.text = "Начать перевод"
            toggleBtn.setKind(Ic.TRANSLATE)
            toggleBtn.root.background = ui.bg(Pal.ACCENT, 16)
            toggleBtn.tint(Pal.TEXT)
        }
    }

    // kind: 0 - обычное, 1 - готово, 2 - информационная карточка
    fun setStatus(text: String, kind: Int) {
        if (kind == 2) {
            infoText.text = text
            infoCard.visibility = View.VISIBLE
            statusLine.visibility = View.GONE
        } else {
            infoCard.visibility = View.GONE
            statusLine.visibility = View.VISIBLE
            statusLine.text = text
            statusLine.setTextColor(if (kind == 1) Pal.OK else Pal.TEXT2)
        }
    }

    fun setFull(on: Boolean) {
        fullMode = on
        layout(lastLandscape)
        holder.background = ui.bg(Color.BLACK, if (on) 0 else 16)
        applyPadding()
        style(modeFull, on)
    }

    fun layout(landscape: Boolean) {
        lastLandscape = landscape
        root.removeAllViews()
        sideBox.removeAllViews()
        val m = if (fullMode) 0 else dp(10)
        if (landscape) {
            root.orientation = LinearLayout.HORIZONTAL
            val hp = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 3f)
            hp.setMargins(0, m, m, m)
            root.addView(holder, hp)
            sideBox.addView(header)
            sideBox.addView(panel)
            root.addView(
                side,
                LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 2f)
            )
        } else {
            root.orientation = LinearLayout.VERTICAL
            root.addView(header)
            val hp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
            hp.setMargins(0, m, 0, m)
            root.addView(holder, hp)
            root.addView(panel)
        }
        val v = if (fullMode) View.GONE else View.VISIBLE
        header.visibility = v
        panel.visibility = v
        side.visibility = v
        applyPadding()
    }

    private fun applyPadding() {
        val base = if (fullMode) 0 else dp(12)
        root.setPadding(base + insL, base + insT, base + insR, base + insB)
    }

    @Suppress("DEPRECATION")
    private fun installInsets() {
        root.setOnApplyWindowInsetsListener { _, ins ->
            if (Build.VERSION.SDK_INT >= 35) {
                val b = ins.getInsets(WindowInsets.Type.systemBars())
                insL = b.left
                insT = b.top
                insR = b.right
                insB = b.bottom
            } else {
                insL = 0
                insT = 0
                insR = 0
                insB = 0
            }
            applyPadding()
            ins
        }
    }
}
