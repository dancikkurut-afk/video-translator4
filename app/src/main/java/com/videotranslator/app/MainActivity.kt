package com.videotranslator.app

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Color
import android.media.AudioAttributes
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import android.view.View
import android.view.ViewGroup
import android.webkit.WebChromeClient
import android.webkit.WebViewClient
import android.widget.FrameLayout
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.Translator
import com.google.mlkit.nl.translate.TranslatorOptions
import java.util.Locale

private class VoiceItem(
    val label: String,
    val neuralName: String?,
    val speed: Float,
    val voice: Voice?
)

class MainActivity : Activity(), TextToSpeech.OnInitListener {

    private lateinit var ui: MainUi
    private lateinit var exo: ExoPlayer
    private lateinit var tts: TextToSpeech
    private lateinit var neural: NeuralTts
    private lateinit var translator: Translator
    private lateinit var subs: SubsController

    private var ttsReady = false
    private var pending = 0
    private var transReady = false
    private var voskReady = false
    private var translating = false
    private var playerMode = true
    private var full = false
    private var customEnteredFull = false
    private var errorText: String? = null
    private var googleVoices: List<Voice> = emptyList()
    private var neuralNames: List<String> = emptyList()
    private var neuralReady = false
    private var preparingNeural = false
    private var voiceItems: List<VoiceItem> = emptyList()
    private var voiceIndex = 0
    private var pitchIndex = 0
    private var customView: View? = null
    private var customCallback: WebChromeClient.CustomViewCallback? = null

    private val pitchNames = listOf("обычный", "выше", "ниже")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Pal.BG
        window.navigationBarColor = Pal.BG

        exo = ExoPlayer.Builder(this).build()
        exo.addListener(object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) {
                say("Не удалось воспроизвести видео: " + error.errorCodeName, 2)
            }
        })

        ui = MainUi(this, exo)
        ui.layout(resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE)
        setContentView(ui.root)

        ui.subEn.visibility = View.GONE
        ui.subRu.setShadowLayer(6f, 0f, 2f, Color.BLACK)
        ui.subsBox.setBackgroundColor(0x66000000)

        ui.openBtn.root.setOnClickListener { openUrl() }
        ui.urlInput.setOnEditorActionListener { _, _, _ ->
            openUrl()
            true
        }
        ui.modePlayer.box.setOnClickListener { showMode(true) }
        ui.modeBrowser.box.setOnClickListener { showMode(false) }
        ui.modeFile.box.setOnClickListener { pickFile() }
        ui.modeFull.box.setOnClickListener { toggleFull() }
        ui.toggleBtn.root.setOnClickListener { toggle() }
        ui.settingsBtn.root.setOnClickListener { openVoiceSettings() }
        ui.previewBtn.root.setOnClickListener { previewVoice() }
        ui.voiceCard.setOnClickListener { pickVoiceDialog() }
        ui.pitchChip.setOnClickListener {
            pitchIndex = (pitchIndex + 1) % 3
            refreshPitch()
        }

        val web = ui.web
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
                if (!full) {
                    toggleFull()
                    customEnteredFull = true
                }
                val lp = FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
                ui.holder.addView(view, ui.holder.indexOfChild(ui.subsBox), lp)
            }

            override fun onHideCustomView() {
                hideCustom()
            }
        }

        showMode(true)

        Shared.onText = { en ->
            runOnUiThread {
                if (::subs.isInitialized) subs.finalText(en)
            }
        }
        Shared.onPartial = { en ->
            runOnUiThread {
                if (::subs.isInitialized) subs.partial(en)
            }
        }
        Shared.onError = { msg ->
            runOnUiThread {
                errorText = msg
                stopTranslating()
            }
        }

        neural = NeuralTts(this)
        neural.onStart = { runOnUiThread { setMovieVolume(0.3) } }
        neural.onDone = { runOnUiThread { movieSpeechEnded() } }
        neural.onFail = { msg -> runOnUiThread { say(msg, 2) } }
        neuralNames = neural.voiceNames()
        rebuildVoiceList()

        val options = TranslatorOptions.Builder()
            .setSourceLanguage(TranslateLanguage.ENGLISH)
            .setTargetLanguage(TranslateLanguage.RUSSIAN)
            .build()
        translator = Translation.getClient(options)
        subs = SubsController(ui, translator) { ru -> speakRussian(ru) }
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

    private fun say(text: String, kind: Int = 0) {
        ui.setStatus(text, kind)
    }

    private fun keyOf(item: VoiceItem): String {
        return (item.neuralName ?: "g") + "|" + item.label
    }

    private fun refreshPitch() {
        ui.pitchChip.text = "Тембр Google: " + pitchNames[pitchIndex]
    }

    private fun refreshVoiceCard() {
        ui.voiceName.text = voiceItems.getOrNull(voiceIndex)?.label ?: "Загружаю голоса..."
    }

    private fun rebuildVoiceList() {
        val items = ArrayList<VoiceItem>()
        for (n in neuralNames) {
            val base = neural.label(n)
            items.add(VoiceItem(base + ": обычная", n, 1.0f, null))
            items.add(VoiceItem(base + ": спокойная", n, 0.9f, null))
            items.add(VoiceItem(base + ": бодрая", n, 1.12f, null))
        }
        googleVoices.forEachIndexed { i, v ->
            items.add(VoiceItem("Google " + (i + 1) + ": " + v.name, null, 1.0f, v))
        }
        if (items.isEmpty()) {
            items.add(VoiceItem("Голос по умолчанию", null, 1.0f, null))
        }
        voiceItems = items
        val saved = getSharedPreferences("prefs", MODE_PRIVATE).getString("voice2", null)
        val idx = items.indexOfFirst { keyOf(it) == saved }
        voiceIndex = if (idx >= 0) idx else 0
        refreshVoiceCard()
        val n = items[voiceIndex].neuralName
        if (n != null) {
            prepareNeural(n)
        } else {
            updateStatus()
        }
    }

    private fun selectVoice(i: Int) {
        val item = voiceItems.getOrNull(i) ?: return
        voiceIndex = i
        getSharedPreferences("prefs", MODE_PRIVATE)
            .edit()
            .putString("voice2", keyOf(item))
            .apply()
        refreshVoiceCard()
        val n = item.neuralName
        if (n != null) {
            prepareNeural(n)
        } else {
            updateStatus()
        }
    }

    private fun pickVoiceDialog() {
        val names = voiceItems.map { it.label }.toTypedArray()
        AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setTitle("Выбор голоса")
            .setSingleChoiceItems(names, voiceIndex) { d, which ->
                selectVoice(which)
                d.dismiss()
            }
            .setNegativeButton("Отмена", null)
            .show()
    }

    private fun prepareNeural(name: String) {
        if (neural.loadedVoice == name) {
            neuralReady = true
            updateStatus()
            return
        }
        if (preparingNeural) return
        preparingNeural = true
        neuralReady = false
        val e0 = errorText
        if (e0 != null && e0.startsWith("Не загрузился")) {
            errorText = null
        }
        say("Готовлю голос (в первый раз дольше)...")
        Thread {
            val err = neural.prepare(name)
            neuralReady = err == null
            if (err != null) {
                errorText = err
            }
            preparingNeural = false
            runOnUiThread {
                updateStatus()
                val n = voiceItems.getOrNull(voiceIndex)?.neuralName
                if (n != null && n != name) {
                    prepareNeural(n)
                }
            }
        }.start()
    }

    private fun voiceReady(): Boolean {
        val n = voiceItems.getOrNull(voiceIndex)?.neuralName
        if (n != null) {
            return neuralReady && neural.loadedVoice == n
        }
        return ttsReady
    }

    override fun onInit(code: Int) {
        if (code != TextToSpeech.SUCCESS) {
            if (neuralNames.isEmpty()) {
                errorText = "Ошибка запуска озвучки"
            }
            updateStatus()
            return
        }

        val r = tts.setLanguage(Locale("ru", "RU"))
        if (r == TextToSpeech.LANG_MISSING_DATA || r == TextToSpeech.LANG_NOT_SUPPORTED) {
            if (neuralNames.isEmpty()) {
                errorText = "Русский голос пока не установлен. " +
                    "Перейдите в настройки голоса, чтобы скачать его."
            }
            updateStatus()
            return
        }

        tts.setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ASSISTANT)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                .build()
        )

        googleVoices = try {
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
        rebuildVoiceList()
        updateStatus()
    }

    private fun prepareVosk() {
        Thread {
            val err = VoskLoader.load(this) { msg ->
                runOnUiThread { say(msg) }
            }
            if (err == null) {
                voskReady = true
            } else {
                errorText = err
            }
            runOnUiThread { updateStatus() }
        }.start()
    }

    private fun updateStatus() {
        if (translating) return
        val err = errorText
        if (err != null) {
            say(err, 2)
            return
        }
        val missing = ArrayList<String>()
        if (!voiceReady()) missing.add("русский голос")
        if (!transReady) missing.add("словарь перевода")
        if (!voskReady) missing.add("модель речи")
        if (missing.isEmpty()) {
            say("Готово. Включи видео и нажми «Начать перевод».", 1)
        } else {
            say("Готовлю: " + missing.joinToString(", ") + "...")
        }
    }

    private fun showMode(player: Boolean) {
        playerMode = player
        ui.playerView.visibility = if (player) View.VISIBLE else View.GONE
        ui.web.visibility = if (player) View.GONE else View.VISIBLE
        ui.controls.view.visibility = if (player) View.VISIBLE else View.GONE
        ui.setActiveMode(player)
        if (player) {
            ui.urlInput.hint = "Прямая ссылка на видео (mp4, m3u8)"
        } else {
            exo.pause()
            ui.urlInput.hint = "Ссылка, адрес сайта или поиск"
            if (ui.web.url == null) {
                ui.web.loadUrl("https://www.google.com")
            }
        }
    }

    private fun playVideo(uri: Uri) {
        exo.setMediaItem(MediaItem.fromUri(uri))
        exo.prepare()
        exo.playWhenReady = true
    }

    private fun pickFile() {
        val i = Intent(Intent.ACTION_OPEN_DOCUMENT)
        i.addCategory(Intent.CATEGORY_OPENABLE)
        i.type = "video/*"
        @Suppress("DEPRECATION")
        startActivityForResult(i, 3)
    }

    private fun openUrl() {
        var u = ui.urlInput.text.toString().trim()
        if (u.isEmpty()) return

        if (playerMode) {
            if (!u.startsWith("http://") && !u.startsWith("https://")) {
                u = "https://$u"
            }
            playVideo(Uri.parse(u))
            return
        }

        if (!u.startsWith("http://") && !u.startsWith("https://")) {
            u = if (u.contains(".") && !u.contains(" ")) {
                "https://$u"
            } else {
                "https://www.google.com/search?q=" + Uri.encode(u)
            }
        }
        ui.web.loadUrl(u)
    }

    @Suppress("DEPRECATION")
    private fun toggleFull() {
        full = !full
        ui.setFull(full)
        if (full) {
            requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            window.decorView.systemUiVisibility =
                View.SYSTEM_UI_FLAG_FULLSCREEN or
                    View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
                    View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
        } else {
            requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_VISIBLE
        }
    }

    private fun toggle() {
        if (translating) {
            stopTranslating()
            return
        }
        if (!voiceReady() || !transReady || !voskReady) {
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
        @Suppress("DEPRECATION")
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
                say("Без разрешения на звук перевод не работает", 2)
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
                ui.setTranslating(true)
                say("Слушаю звук и перевожу...", 1)
            } else {
                say("Доступ к звуку не разрешён", 2)
            }
        } else if (requestCode == 3) {
            val uri = data?.data
            if (resultCode == RESULT_OK && uri != null) {
                showMode(true)
                playVideo(uri)
            }
        }
    }

    private fun stopTranslating() {
        stopService(Intent(this, CaptureService::class.java))
        translating = false
        ui.setTranslating(false)
        if (::tts.isInitialized) tts.stop()
        if (::neural.isInitialized) neural.stop()
        if (::subs.isInitialized) subs.clear()
        pending = 0
        setMovieVolume(1.0)
        updateStatus()
    }

    private fun applyGoogleVoice(v: Voice?) {
        if (v != null) {
            tts.setVoice(v)
        } else if (googleVoices.isNotEmpty()) {
            tts.setVoice(googleVoices.first())
        }
        val pitch = when (pitchIndex) {
            1 -> 1.2f
            2 -> 0.8f
            else -> 1.0f
        }
        tts.setPitch(pitch)
        tts.setSpeechRate(1.05f)
    }

    private fun speakRussian(text: String) {
        val item = voiceItems.getOrNull(voiceIndex)
        val n = item?.neuralName
        val speed = item?.speed ?: 1.0f
        pending++
        if (n != null) {
            neural.speak(text, speed)
            return
        }
        applyGoogleVoice(item?.voice)
        val code = tts.speak(text, TextToSpeech.QUEUE_ADD, null, "tr" + System.nanoTime())
        if (code != TextToSpeech.SUCCESS) {
            movieSpeechEnded()
        }
    }

    private fun previewVoice() {
        if (!voiceReady()) {
            say("Голос ещё не готов")
            return
        }
        speakRussian("Привет! Так звучит этот голос.")
    }

    private fun movieSpeechEnded() {
        pending--
        if (pending <= 0) {
            pending = 0
            setMovieVolume(1.0)
        }
    }

    private fun setMovieVolume(v: Double) {
        if (::exo.isInitialized) {
            exo.volume = v.toFloat()
        }
        ui.web.evaluateJavascript(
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
        val v = customView ?: return
        customView = null
        ui.holder.removeView(v)
        customCallback?.onCustomViewHidden()
        customCallback = null
        if (customEnteredFull && full) {
            toggleFull()
        }
        customEnteredFull = false
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        ui.layout(newConfig.orientation == Configuration.ORIENTATION_LANDSCAPE)
    }

    @Suppress("DEPRECATION")
    override fun onBackPressed() {
        if (customView != null) {
            hideCustom()
        } else if (full) {
            toggleFull()
        } else if (!playerMode && ui.web.canGoBack()) {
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
                say("Без разрешения на звук перевод не работает", 2)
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
                ui.setTranslating(true)
                say("Слушаю звук и перевожу...", 1)
            } else {
                say("Доступ к звуку не разрешён", 2)
            }
        } else if (requestCode == 3) {
            val uri = data?.data
            if (resultCode == RESULT_OK && uri != null) {
                showMode(true)
                playVideo(uri)
            }
        }
    }

    private fun stopTranslating() {
        stopService(Intent(this, CaptureService::class.java))
        translating = false
        ui.setTranslating(false)
        if (::tts.isInitialized) tts.stop()
        if (::neural.isInitialized) neural.stop()
        if (::subs.isInitialized) subs.clear()
        pending = 0
        setMovieVolume(1.0)
        updateStatus()
    }

    private fun applyGoogleVoice(v: Voice?) {
        if (v != null) {
            tts.setVoice(v)
        } else if (googleVoices.isNotEmpty()) {
            tts.setVoice(googleVoices.first())
        }
        val pitch = when (pitchIndex) {
            1 -> 1.2f
            2 -> 0.8f
            else -> 1.0f
        }
        tts.setPitch(pitch)
        tts.setSpeechRate(1.05f)
    }

    private fun speakRussian(text: String) {
        val item = voiceItems.getOrNull(voiceIndex)
        val n = item?.neuralName
        val speed = item?.speed ?: 1.0f
        pending++
        if (n != null) {
            neural.speak(text, speed)
            return
        }
        applyGoogleVoice(item?.voice)
        val code = tts.speak(text, TextToSpeech.QUEUE_ADD, null, "tr" + System.nanoTime())
        if (code != TextToSpeech.SUCCESS) {
            movieSpeechEnded()
        }
    }

    private fun previewVoice() {
        if (!voiceReady()) {
            say("Голос ещё не готов")
            return
        }
        speakRussian("Привет! Так звучит этот голос.")
    }

    private fun movieSpeechEnded() {
        pending--
        if (pending <= 0) {
            pending = 0
            setMovieVolume(1.0)
        }
    }

    private fun setMovieVolume(v: Double) {
        if (::exo.isInitialized) {
            exo.volume = v.toFloat()
        }
        ui.web.evaluateJavascript(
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
        val v = customView ?: return
        customView = null
        ui.holder.removeView(v)
        customCallback?.onCustomViewHidden()
        customCallback = null
        if (customEnteredFull && full) {
            toggleFull()
        }
        customEnteredFull = false
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        ui.layout(newConfig.orientation == Configuration.ORIENTATION_LANDSCAPE)
    }

    @Suppress("DEPRECATION")
    override fun onBackPressed() {
        if (customView != null) {
            hideCustom()
        } else if (full) {
            toggleFull()
        } else if (!playerMode && ui.web.canGoBack()) {
            ui.web.goBack()
        } else {
            super.onBackPressed()
        }
    }

    override fun onDestroy() {
        Shared.onText = null
        Shared.onPartial = null
        Shared.onError = null
        stopService(Intent(this, CaptureService::class.java))
        if (::neural.isInitialized) {
            neural.stop()
        }
        if (::tts.isInitialized) {
            tts.stop()
            tts.shutdown()
        }
        if (::translator.isInitialized) {
            translator.close()
        }
        ui.controls.release()
        exo.release()
        ui.web.destroy()
        super.onDestroy()
    }
        }
