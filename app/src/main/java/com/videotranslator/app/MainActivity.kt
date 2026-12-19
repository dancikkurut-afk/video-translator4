package com.videotranslator.app

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.*
import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.Translator
import com.google.mlkit.nl.translate.TranslatorOptions
import org.vosk.Model
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import java.util.zip.ZipInputStream

class MainActivity : Activity(), TextToSpeech.OnInitListener {

    private val modelUrl = "https://alphacephei.com/vosk/models/vosk-model-small-en-us-0.15.zip"

    private lateinit var root: LinearLayout
    private lateinit var tts: TextToSpeech
    private lateinit var translator: Translator
    private lateinit var urlInput: EditText
    private lateinit var web: WebView
    private lateinit var voiceSpinner: Spinner
    private lateinit var toggleBtn: Button
    private lateinit var subEn: TextView
    private lateinit var subRu: TextView
    private lateinit var status: TextView

    private var ttsReady = false
    private var pending = 0
    private var transReady = false
    private var voskReady = false
    private var translating = false
    private var errorText: String? = null
    private var ruVoices: List<Voice> = emptyList()
    private var customView: View? = null
    private var customCallback: WebChromeClient.CustomViewCallback? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(16, 48, 16, 16)
        }

        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
        }

        urlInput = EditText(this).apply {
            hint = "Ссылка, адрес сайта или поиск"
            setSingleLine(true)
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
            imeOptions = EditorInfo.IME_ACTION_GO
            setOnEditorActionListener { _, _, _ ->
                openUrl()
                true
            }
        }
        row.addView(
            urlInput,
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        )

        val openBtn = Button(this).apply {
            text = "Открыть"
            setOnClickListener { openUrl() }
        }
        row.addView(openBtn)

        web = WebView(this)
        web.settings.javaScriptEnabled = true
        web.settings.domStorageEnabled = true
        web.settings.mediaPlaybackRequiresUserGesture = false
        web.webViewClient = WebViewClient()
        web.webChromeClient = object : WebChromeClient() {
            override fun onShowCustomView(
                view: View?,
                callback: WebChromeClient.CustomViewCallback?
            ) {
                if (view == null) return
                customView = view
                customCallback = callback
                setContentView(view)
            }

            override fun onHideCustomView() {
                hideCustom()
            }
        }

        voiceSpinner = Spinner(this)
        val adapter = ArrayAdapter(
            this,
            android.R.layout.simple_spinner_item,
            arrayOf("Женский голос", "Мужской голос")
        )
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        voiceSpinner.adapter = adapter

        toggleBtn = Button(this).apply {
            text = "Начать перевод"
            setOnClickListener { toggle() }
        }

        val voiceSettings = Button(this).apply {
            text = "Настройки голоса"
            setOnClickListener { openVoiceSettings() }
        }

        subEn = TextView(this).apply {
            textSize = 14f
            gravity = Gravity.CENTER
        }
        subRu = TextView(this).apply {
            textSize = 20f
            gravity = Gravity.CENTER
        }
        status = TextView(this).apply {
            text = "Подготовка..."
            textSize = 14f
            gravity = Gravity.CENTER
        }

        root.addView(row)
        root.addView(
            web,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
        )
        root.addView(voiceSpinner)
        root.addView(toggleBtn)
        root.addView(voiceSettings)
        root.addView(subEn)
        root.addView(subRu)
        root.addView(status)
        setContentView(root)

        web.loadUrl("https://www.google.com")

        Shared.onText = { en ->
            runOnUiThread { handleEnglish(en) }
        }
        Shared.onError = { msg ->
            runOnUiThread {
                errorText = msg
                stopTranslating()
            }
        }

        val options = TranslatorOptions.Builder()
            .setSourceLanguage(TranslateLanguage.ENGLISH)
            .setTargetLanguage(TranslateLanguage.RUSSIAN)
            .build()
        translator = Translation.getClient(options)
        translator.downloadModelIfNeeded(DownloadConditions.Builder().build())
            .addOnSuccessListener {
                transReady = true
                updateStatus()
            }
            .addOnFailureListener {
                errorText = "Не скачался словарь перевода. Нужен интернет."
                updateStatus()
            }

        tts = TextToSpeech(this, this)
        prepareVosk()
    }

    override fun onInit(code: Int) {
        if (code != TextToSpeech.SUCCESS) {
            errorText = "Ошибка запуска озвучки"
            updateStatus()
            return
        }

        val r = tts.setLanguage(Locale("ru", "RU"))
        if (r == TextToSpeech.LANG_MISSING_DATA || r == TextToSpeech.LANG_NOT_SUPPORTED) {
            errorText = "Нет русского голоса. Нажми «Настройки голоса» и скачай русский."
            updateStatus()
            return
        }

        tts.setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ASSISTANCE_ACCESSIBILITY)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                .build()
        )

        ruVoices = try {
            (tts.voices ?: emptySet<Voice>())
                .filter { it.locale.language == "ru" }
                .sortedBy { it.name }
        } catch (e: Exception) {
            emptyList()
        }

        tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(id: String?) {
                runOnUiThread { setMovieVolume(0.3) }
            }

            override fun onDone(id: String?) {
                runOnUiThread { movieSpeechEnded() }
            }

            @Deprecated("Deprecated in Java")
            override fun onError(id: String?) {
                runOnUiThread { movieSpeechEnded() }
            }
        })

        ttsReady = true
        updateStatus()
    }

    private fun prepareVosk() {
        Thread {
            try {
                val dir = File(filesDir, "vosk")
                val marker = File(dir, "ok")
                if (!marker.exists()) {
                    runOnUiThread { status.text = "Скачиваю модель речи (около 40 МБ)..." }
                    dir.deleteRecursively()
                    dir.mkdirs()

                    val zip = File(cacheDir, "model.zip")
                    val conn = URL(modelUrl).openConnection() as HttpURLConnection
                    conn.connectTimeout = 20000
                    conn.readTimeout = 60000
                    conn.inputStream.use { inp ->
                        FileOutputStream(zip).use { out -> inp.copyTo(out) }
                    }

                    ZipInputStream(FileInputStream(zip)).use { zis ->
                        var entry = zis.nextEntry
                        while (entry != null) {
                            val f = File(dir, entry.name)
                            if (!f.canonicalPath.startsWith(dir.canonicalPath)) {
                                throw SecurityException("Плохой архив")
                            }
                            if (entry.isDirectory) {
                                f.mkdirs()
                            } else {
                                f.parentFile?.mkdirs()
                                FileOutputStream(f).use { out -> zis.copyTo(out) }
                            }
                            entry = zis.nextEntry
                        }
                    }
                    zip.delete()
                    marker.writeText("1")
                }

                val modelDir = dir.listFiles()?.firstOrNull { it.isDirectory }
                    ?: throw IllegalStateException("Модель не найдена")
                Shared.model = Model(modelDir.absolutePath)
                voskReady = true
            } catch (e: Exception) {
                errorText = "Не скачалась модель речи: " + e.message
            }
            runOnUiThread { updateStatus() }
        }.start()
    }

    private fun updateStatus() {
        if (translating) return
        val err = errorText
        if (err != null) {
            status.text = err
            return
        }
        val missing = ArrayList<String>()
        if (!ttsReady) missing.add("русский голос")
        if (!transReady) missing.add("словарь перевода")
        if (!voskReady) missing.add("модель речи")
        status.text = if (missing.isEmpty()) {
            "Готово. Открой фильм и нажми «Начать перевод»."
        } else {
            "Готовлю: " + missing.joinToString(", ") + "..."
        }
    }

    private fun openUrl() {
        var u = urlInput.text.toString().trim()
        if (u.isEmpty()) return
        if (!u.startsWith("http://") && !u.startsWith("https://")) {
            u = if (u.contains(".") && !u.contains(" ")) {
                "https://$u"
            } else {
                "https://www.google.com/search?q=" + Uri.encode(u)
            }
        }
        web.loadUrl(u)
    }

    private fun toggle() {
        if (translating) {
            stopTranslating()
            return
        }
        if (!ttsReady || !transReady || !voskReady) {
            updateStatus()
            return
        }
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO)
            != PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), 1)
            return
        }
        val mpm = getSystemService(MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        startActivityForResult(mpm.createScreenCaptureIntent(), 2)
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 1) {
            if (grantResults.isNotEmpty() &&
                grantResults[0] == PackageManager.PERMISSION_GRANTED
            ) {
                toggle()
            } else {
                status.text = "Без разрешения на звук перевод не работает"
            }
        }
    }

    @Suppress("DEPRECATION")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == 2) {
            if (resultCode == RESULT_OK && data != null) {
                errorText = null
                val i = Intent(this, CaptureService::class.java)
                    .putExtra("resultCode", resultCode)
                    .putExtra("data", data)
                startForegroundService(i)
                translating = true
                toggleBtn.text = "Остановить перевод"
                status.text = "Слушаю звук и перевожу..."
            } else {
                status.text = "Доступ к звуку не разрешён"
            }
        }
    }

    private fun stopTranslating() {
        stopService(Intent(this, CaptureService::class.java))
        translating = false
        toggleBtn.text = "Начать перевод"
        if (::tts.isInitialized) tts.stop()
        pending = 0
        setMovieVolume(1.0)
        updateStatus()
    }

    private fun handleEnglish(en: String) {
        subEn.text = en
        translator.translate(en)
            .addOnSuccessListener { ru ->
                subRu.text = ru
                speakRussian(ru)
            }
    }

    private fun speakRussian(text: String) {
        val female = voiceSpinner.selectedItemPosition == 0
        if (ruVoices.isNotEmpty()) {
            tts.setVoice(if (female) ruVoices.first() else ruVoices.last())
        }
        tts.setPitch(if (female) 1.15f else 0.8f)
        tts.setSpeechRate(1.05f)
        pending++
        val code = tts.speak(text, TextToSpeech.QUEUE_ADD, null, "tr" + System.nanoTime())
        if (code != TextToSpeech.SUCCESS) {
            movieSpeechEnded()
        }
    }

    private fun movieSpeechEnded() {
        pending--
        if (pending <= 0) {
            pending = 0
            setMovieVolume(1.0)
        }
    }

    private fun setMovieVolume(v: Double) {
        web.evaluateJavascript(
            "document.querySelectorAll('video').forEach(function(x){x.volume=" + v + ";})",
            null
        )
    }

    private fun openVoiceSettings() {
        try {
            startActivity(Intent("com.android.settings.TTS_SETTINGS"))
        } catch (e: Exception) {
            startActivity(Intent(Settings.ACTION_SETTINGS))
        }
    }

    private fun hideCustom() {
        if (customView == null) return
        customView = null
        customCallback?.onCustomViewHidden()
        customCallback = null
        setContentView(root)
    }

    @Suppress("DEPRECATION")
    override fun onBackPressed() {
        if (customView != null) {
            hideCustom()
        } else if (web.canGoBack()) {
            web.goBack()
        } else {
            super.onBackPressed()
        }
    }

    override fun onDestroy() {
        Shared.onText = null
        Shared.onError = null
        stopService(Intent(this, CaptureService::class.java))
        if (::tts.isInitialized) {
            tts.stop()
            tts.shutdown()
        }
        if (::translator.isInitialized) {
            translator.close()
        }
        web.destroy()
        super.onDestroy()
    }
}
