package com.videotranslator.app

import android.graphics.Color
import android.os.Handler
import android.os.Looper
import android.text.SpannableString
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.view.View
import com.google.mlkit.nl.translate.Translator

class SubsController(
    private val ui: MainUi,
    private val translator: Translator,
    private val speak: (String) -> Unit
) {

    private val handler = Handler(Looper.getMainLooper())
    private var seq = 0
    private var shown = 0
    private var words: List<String> = emptyList()

    private val hideRun = Runnable { ui.subsBox.visibility = View.GONE }

    private val revealRun = object : Runnable {
        override fun run() {
            if (shown < words.size) {
                shown++
                render()
                handler.postDelayed(this, 140L)
            } else {
                handler.postDelayed(hideRun, 4000L)
            }
        }
    }

    fun partial(en: String) {
        request(en)
    }

    fun finalText(en: String) {
        request(en)
    }

    fun clear() {
        seq++
        handler.removeCallbacks(hideRun)
        handler.removeCallbacks(revealRun)
        words = emptyList()
        shown = 0
        ui.subsBox.visibility = View.GONE
    }

    private fun request(en: String) {
        if (en.isBlank()) return
        seq++
        val my = seq
        translator.translate(en).addOnSuccessListener { ru ->
            if (my == seq) {
                show(ru)
            }
        }
    }

    private fun show(ru: String) {
        val newWords = ru.split(" ").filter { it.isNotBlank() }
        if (newWords.isEmpty()) return
        val prefixSame = words.isNotEmpty() &&
            newWords.size >= words.size &&
            newWords.subList(0, words.size) == words
        if (!prefixSame) {
            shown = 0
        }
        words = newWords
        ui.subsBox.visibility = View.VISIBLE
        handler.removeCallbacks(hideRun)
        handler.removeCallbacks(revealRun)
        render()
        handler.post(revealRun)
    }

    private fun render() {
        val text = words.joinToString(" ")
        val sp = SpannableString(text)
        var pos = 0
        for ((i, w) in words.withIndex()) {
            val end = pos + w.length
            val color = if (i < shown) Color.WHITE else Color.TRANSPARENT
            sp.setSpan(ForegroundColorSpan(color), pos, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            pos = end + 1
        }
        ui.subRu.text = sp
    }
}
