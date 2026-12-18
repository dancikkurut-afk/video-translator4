
package com.videotranslator.app

import android.app.Activity
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.view.Gravity
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import java.util.Locale

class MainActivity : Activity(), TextToSpeech.OnInitListener {

    private lateinit var tts: TextToSpeech
    private lateinit var input: EditText
    private lateinit var status: TextView
    private var ready = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(32, 32, 32, 32)
        }

        val title = TextView(this).apply {
            text = "Video Translator"
            textSize = 28f
            gravity = Gravity.CENTER
        }

        input = EditText(this).apply {
            hint = "Введите текст для озвучивания"
            textSize = 18f
            minLines = 3
        }

        val speak = Button(this).apply {
            text = "▶ Озвучить"
            setOnClickListener {
                speakText()
            }
        }

        val stop = Button(this).apply {
            text = "■ Остановить"
            setOnClickListener {
                if (ready) {
                    tts.stop()
                    status.text = "Воспроизведение остановлено"
                }
            }
        }

        status = TextView(this).apply {
            text = "Подготовка..."
            textSize = 16f
        }

        layout.addView(title)
        layout.addView(input)
        layout.addView(speak)
        layout.addView(stop)
        layout.addView(status)

        setContentView(layout)

        tts = TextToSpeech(this, this)
    }

    override fun onInit(result: Int) {
        if (result == TextToSpeech.SUCCESS) {
            val language = tts.setLanguage(Locale("ru", "RU"))

            ready = language != TextToSpeech.LANG_MISSING_DATA &&
                    language != TextToSpeech.LANG_NOT_SUPPORTED

            status.text = if (ready) {
                "Готово к озвучиванию"
            } else {
                "Русский голос недоступен"
            }
        } else {
            status.text = "Ошибка запуска озвучивания"
        }
    }

    private fun speakText() {
        if (!ready) {
            status.text = "Озвучивание ещё не готово"
            return
        }

        val text = input.text.toString().trim()

        if (text.isEmpty()) {
            status.text = "Сначала введите текст"
            return
        }

        tts.speak(
            text,
            TextToSpeech.QUEUE_FLUSH,
            null,
            "speech"
        )

        status.text = "Озвучивание..."
    }

    override fun onDestroy() {
        if (::tts.isInitialized) {
            tts.stop()
            tts.shutdown()
        }
        super.onDestroy()
    }
}
