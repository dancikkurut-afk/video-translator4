
package com.videotranslator.app

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.view.Gravity
import android.view.View
import android.widget.*
import java.util.Locale

class MainActivity : Activity(), TextToSpeech.OnInitListener {

    private lateinit var tts: TextToSpeech
    private lateinit var audioManager: AudioManager
    private lateinit var input: EditText
    private lateinit var status: TextView
    private lateinit var outputSpinner: Spinner

    private var ready = false

    private val outputModes = arrayOf(
        "Автоматически",
        "Bluetooth-наушники",
        "Динамик телефона"
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        audioManager = getSystemService(AUDIO_SERVICE) as AudioManager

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

        val outputTitle = TextView(this).apply {
            text = "Выход звука:"
            textSize = 18f
            setPadding(0, 24, 0, 8)
        }

        outputSpinner = Spinner(this)

        val adapter = ArrayAdapter(
            this,
            android.R.layout.simple_spinner_item,
            outputModes
        )

        adapter.setDropDownViewResource(
            android.R.layout.simple_spinner_dropdown_item
        )

        outputSpinner.adapter = adapter

        outputSpinner.onItemSelectedListener =
            object : AdapterView.OnItemSelectedListener {

                override fun onItemSelected(
                    parent: AdapterView<*>?,
                    view: View?,
                    position: Int,
                    id: Long
                ) {
                    applyAudioRoute(position)
                }

                override fun onNothingSelected(parent: AdapterView<*>?) {}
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
            gravity = Gravity.CENTER
            setPadding(0, 24, 0, 0)
        }

        layout.addView(title)
        layout.addView(input)
        layout.addView(outputTitle)
        layout.addView(outputSpinner)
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

    private fun applyAudioRoute(position: Int) {

        if (position == 0) {
            // Автоматический режим

            if (Build.VERSION.SDK_INT >= 31) {
                audioManager.clearCommunicationDevice()
            } else {
                audioManager.stopBluetoothSco()
                audioManager.isBluetoothScoOn = false
                audioManager.isSpeakerphoneOn = false
            }

            audioManager.mode = AudioManager.MODE_NORMAL

            if (ready) {
                setSpeechAudioAttributes(false)
            }

            status.text = "Автоматический вывод звука"
            return
        }

        if (Build.VERSION.SDK_INT >= 31 &&
            checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT)
            != PackageManager.PERMISSION_GRANTED &&
            position == 1
        ) {
            requestPermissions(
                arrayOf(Manifest.permission.BLUETOOTH_CONNECT),
                100
            )
            status.text = "Разреши доступ к Bluetooth"
            return
        }

        audioManager.mode = AudioManager.MODE_IN_COMMUNICATION

        if (ready) {
            setSpeechAudioAttributes(true)
        }

        if (Build.VERSION.SDK_INT >= 31) {

            val devices = audioManager.availableCommunicationDevices

            val target = if (position == 1) {
                devices.firstOrNull {
                    it.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO ||
                    it.type == AudioDeviceInfo.TYPE_BLE_HEADSET
                }
            } else {
                devices.firstOrNull {
                    it.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER
                }
            }

            if (target == null) {
                audioManager.clearCommunicationDevice()
                audioManager.mode = AudioManager.MODE_NORMAL

                status.text = if (position == 1) {
                    "Bluetooth-наушники не найдены"
                } else {
                    "Динамик не найден"
                }
                return
            }

            val success = audioManager.setCommunicationDevice(target)

            status.text = if (success) {
                if (position == 1) {
                    "Звук: Bluetooth-наушники"
                } else {
                    "Звук: динамик телефона"
                }
            } else {
                "Не удалось переключить звук"
            }

        } else {

            if (position == 1) {
                if (audioManager.isBluetoothScoAvailableOffCall) {
                    audioManager.isSpeakerphoneOn = false
                    audioManager.startBluetoothSco()
                    audioManager.isBluetoothScoOn = true
                    status.text = "Переключение на Bluetooth..."
                } else {
                    status.text = "Bluetooth-аудио недоступно"
                }
            } else {
                audioManager.stopBluetoothSco()
                audioManager.isBluetoothScoOn = false
                audioManager.isSpeakerphoneOn = true
                status.text = "Звук: динамик телефона"
            }
        }
    }

    private fun setSpeechAudioAttributes(communication: Boolean) {

        val usage = if (communication) {
            AudioAttributes.USAGE_VOICE_COMMUNICATION
        } else {
            AudioAttributes.USAGE_MEDIA
        }

        tts.setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(usage)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                .build()
        )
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

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(
            requestCode,
            permissions,
            grantResults
        )

        if (requestCode == 100) {
            if (grantResults.isNotEmpty() &&
                grantResults[0] == PackageManager.PERMISSION_GRANTED
            ) {
                applyAudioRoute(1)
            } else {
                status.text = "Разрешение Bluetooth не предоставлено"
                outputSpinner.setSelection(0)
            }
        }
    }

    override fun onDestroy() {

        if (::tts.isInitialized) {
            tts.stop()
            tts.shutdown()
        }

        if (::audioManager.isInitialized) {
            if (Build.VERSION.SDK_INT >= 31) {
                audioManager.clearCommunicationDevice()
            } else {
                audioManager.stopBluetoothSco()
                audioManager.isBluetoothScoOn = false
                audioManager.isSpeakerphoneOn = false
            }

            audioManager.mode = AudioManager.MODE_NORMAL
        }

        super.onDestroy()
    }
}
