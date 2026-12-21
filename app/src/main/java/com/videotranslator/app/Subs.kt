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
    }

    private fun request(en: String, say: Boolean) {
        if (en.isBlank()) return
        seq++
        val my = seq
        translator.translate(en).addOnSuccessListener { ru ->
            if (say) {
                speak(ru)
            }
            if (my == seq) {
                show(ru)
            }
        }
    }

    private fun show(ru: String) {
        ui.subRu.text = ru
        ui.subsBox.visibility = View.VISIBLE
        handler.removeCallbacks(hideRun)
        handler.postDelayed(hideRun, 4000L)
    }
}
