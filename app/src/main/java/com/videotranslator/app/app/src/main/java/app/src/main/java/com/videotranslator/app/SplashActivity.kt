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

    private fun intro() {
        a.window.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(Pal.BG))
        val ov = android.view.animation.OvershootInterpolator(1.1f)

        urlBar.translationY = -dp(40).toFloat()
        urlBar.alpha = 0f
        urlBar.animate().translationY(0f).alpha(1f)
            .setStartDelay(60L).setDuration(380L).setInterpolator(ov).start()

        val modes = listOf(modePlayer.box, modeBrowser.box, modeFile.box, modeFull.box)
        for ((i, v) in modes.withIndex()) {
            v.alpha = 0f
            v.scaleX = 0.4f
            v.scaleY = 0.4f
            v.animate().alpha(1f).scaleX(1f).scaleY(1f)
                .setStartDelay(200L + i * 90L).setDuration(400L)
                .setInterpolator(ov).start()
        }

        holder.alpha = 0f
        holder.scaleX = 0.92f
        holder.scaleY = 0.92f
        holder.animate().alpha(1f).scaleX(1f).scaleY(1f)
            .setStartDelay(420L).setDuration(460L)
            .setInterpolator(android.view.animation.DecelerateInterpolator()).start()

        toggleBtn.root.translationY = dp(60).toFloat()
        toggleBtn.root.alpha = 0f
        toggleBtn.root.animate().translationY(0f).alpha(1f)
            .setStartDelay(640L).setDuration(400L).setInterpolator(ov).start()
    }
}
