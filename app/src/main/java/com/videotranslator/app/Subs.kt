package com.videotranslator.app

import android.os.Handler
import android.os.Looper
import android.view.View
import com.google.mlkit.nl.translate.Translator

class SubsController(
    private val ui: MainUi,
    private val translator: Translator,
    private val speak: (String) -> Unit
) {

    private val handler = Handler(Looper.getMainLooper())
    private var seq = 0

    private val hideRun = Runnable { ui.subsBox.visibility = View.GONE }

    fun partial(en: String) {
        request(en, false)
    }

    fun finalText(en: String) {
        request(en, true)
    }

    fun clear() {
        seq++
        handler.removeCallbacks(hideRun)
        ui.subsBox.visibility = View.GONE
        ui.subRu.text = ""
    }

    private fun request(en: String, final: Boolean) {
        if (en.isBlank()) return
        seq++
        val my = seq
        translator.translate(en).addOnSuccessListener { ru ->
            if (my == seq) {
                show(ru, final)
            }
        }
    }

    private fun show(ru: String, final: Boolean) {
        if (ru.isBlank()) return
        handler.removeCallbacks(hideRun)
        ui.subsBox.visibility = View.VISIBLE
        ui.subRu.text = ru
        if (final) {
            handler.postDelayed(hideRun, 4000L)
        }
    }
}
