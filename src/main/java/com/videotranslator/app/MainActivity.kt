
package com.videotranslator.app

import android.app.Activity
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.media.AudioAttributes
import android.view.Gravity
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import java.util.Locale

class MainActivity : Activity(), TextToSpeech.OnInitListener {

    private lateinit var textToSpeech: TextToSpeech
    private lateinit var inputText: EditText
    private lateinit var statusText: TextView
    private var ttsReady = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        textToSpeech = TextToSpeech(this, this)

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

        inputText = EditText(this).apply {
            hint = "Введите текст для озвучивания"
            textSize = 18f
            minLines = 3
        }

        val speakButton = Button(this).apply {
            text = "Озвучить"
            setOnClickListener {
                speakText()
            }
        }

        val stopButton = Button(this).apply {
            text = "Остановить звук"
            setOnClickListener {
                textToSpeech.stop()
            }
        }

        statusText = TextView(this).apply {
            text = "Ожидание..."
            textSize = 16f
        }

        layout.addView(title)
        layout.addView(inputText)
        layout.addView(speakButton)
        layout.addView(stopButton)
        layout.addView(statusText)

        setContentView(layout)
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            val result = textToSpeech.setLanguage(Locale("ru", "RU"))
            ttsReady = result != TextToSpeech.LANG_MISSING_DATA &&
                    result != TextToSpeech.LANG_NOT_SUPPORTED

            statusText.text = if (ttsReady) {
                "Синтез речи готов"
            } else {
                "Русский язык недоступен"
            }

            textToSpeech.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
            )
        } else {
            statusText.text = "Ошибка запуска синтеза речи"
        }
    }

    private fun speakText() {
        val text = inputText.text.toString().trim()

        if (!ttsReady) {
            statusText.text = "Синтез речи ещё не готов"
            return
        }

        if (text.isEmpty()) {
            statusText.text = "Введите текст"
            return
        }

        textToSpeech.speak(
            text,
            TextToSpeech.QUEUE_FLUSH,
            null,
            "translation_speech"
        )

        statusText.text = "Воспроизведение речи..."
    }

    override fun onDestroy() {
        textToSpeech.stop()
        textToSpeech.shutdown()
        super.onDestroy()
    }
}
