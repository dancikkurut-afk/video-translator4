package com.videotranslator.app

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.graphics.Color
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
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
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

private class VoiceItem(
    val label: String,
    val neuralName: String?,
    val speed: Float,
    val voice: Voice?
)

class MainActivity : Activity(), TextToSpeech.OnInitListener {

    private val modelUrl = "https://alphacephei.com/vosk/models/vosk-model-small-en-us-0.15.zip"

    private lateinit var root: LinearLayout
    private lateinit var topRow: LinearLayout
    private lateinit var modeRow: LinearLayout
    private lateinit var bottomPanel: LinearLayout
    private lateinit var holder: FrameLayout
    private lateinit var subsBox: LinearLayout
    private lateinit var tts: TextToSpeech
    private lateinit var neural: NeuralTts
    private lateinit var translator: Translator
    private lateinit var exo: ExoPlayer
    private lateinit var playerView: PlayerView
    private lateinit var urlInput: EditText
    private lateinit var web: WebView
    private lateinit var voiceSpinner: Spinner
    private lateinit var pitchSpinner: Spinner
    private lateinit var toggleBtn: Button
    private lateinit var subEn: TextView
    private lateinit var subRu: TextView
    private lateinit var status: TextView

    private var ttsReady = false
    private var pending = 0
    private var transReady = false
    private var voskReady = false
    private var translating = false
    private var playerMode = true
    private var full = false
    private var errorText: String? = null
    private var googleVoices: List<Voice> = emptyList()
    private var neuralNames: List<String> = emptyList()
    private var neuralReady = false
    private var preparingNeural = false
    private var voiceItems: List<VoiceItem> = emptyList()
    private var customView: View? = null
    private var customCallback: WebChromeClient.CustomViewCallback? = null

    private fun makeAdapter(items: List<String>): ArrayAdapter<String> {
        val a = ArrayAdapter(this, android.R.layout.simple_spinner_item, items)
        a.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        return a
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(16, 48, 16, 16)
        }

        topRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
        }

        urlInput = EditText(this).apply {
            setSingleLine(true)
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
            imeOptions = EditorInfo.IME_ACTION_GO
            setOnEditorActionListener { _, _, _ ->
                openUrl()
                true
            }
        }
        topRow.addView(
            urlInput,
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        )

        val openBtn = Button(this).apply {
            text = "Открыть"
            setOnClickListener { openUrl() }
        }
        topRow.addView(openBtn)

        modeRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
        }

        fun modeButton(label: String, action: () -> Unit) {
            val b = Button(this)
            b.text = label
            b.textSize = 12f
            b.setOnClickListener { action() }
            modeRow.addView(
                b,
                LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            )
        }
        modeButton("Плеер") { showMode(true) }
        modeButton("Браузер") { showMode(false) }
        modeButton("Файл") { pickFile() }
        modeButton("Весь экран") { toggleFull() }

        exo = ExoPlayer.Builder(this).build()
        exo.addListener(object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) {
                status.text = "Не удалось воспроизвести видео: " + error.errorCodeName
            }
        })
        playerView = PlayerView(this)
        playerView.player = exo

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

        subEn = TextView(this).apply {
            textSize = 13f
            gravity = Gravity.CENTER
            setTextColor(Color.LTGRAY)
        }
        subRu = TextView(this).apply {
            textSize = 18f
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
        }
        subsBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.argb(150, 0, 0, 0))
            setPadding(16, 8, 16, 8)
            visibility = View.GONE
        }
        subsBox.addView(subEn)
        subsBox.addView(subRu)

        holder = FrameLayout(this)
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
        val subsParams = FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT,
            Gravity.BOTTOM
        )
        subsParams.bottomMargin = 160
        holder.addView(subsBox, subsParams)

        voiceSpinner = Spinner(this)
        voiceSpinner.adapter = makeAdapter(listOf("Загружаю голоса..."))
        voiceSpinner.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(
                parent: AdapterView<*>?,
                view: View?,
                position: Int,
                id: Long
            ) {
                val item = voiceItems.getOrNull(position) ?: return
                getSharedPreferences("prefs", MODE_PRIVATE)
                    .edit()
                    .putString("voice2", keyOf(item))
                    .apply()
                val n = item.neuralName
                if (n != null) {
                    prepareNeural(n)
                } else {
                    updateStatus()
                }
            }

            override fun onNothingSelected(parent: AdapterView<*>?) {}
        }

        pitchSpinner = Spinner(this)
        pitchSpinner.adapter = makeAdapter(
            listOf("Тембр Google: обычный", "Тембр Google: выше", "Тембр Google: ниже")
        )

        val previewBtn = Button(this).apply {
            text = "Проба голоса"
            setOnClickListener { previewVoice() }
        }

        val voiceRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
        }
        voiceRow.addView(
            pitchSpinner,
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        )
        voiceRow.addView(previewBtn)

        toggleBtn = Button(this).apply {
            text = "Начать перевод"
            setOnClickListener { toggle() }
        }

        val voiceSettings = Button(this).apply {
            text = "Настройки голоса Google"
            setOnClickListener { openVoiceSettings() }
        }

        status = TextView(this).apply {
            text = "Подготовка..."
            textSize = 14f
            gravity = Gravity.CENTER
        }

        bottomPanel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        bottomPanel.addView(voiceSpinner)
        bottomPanel.addView(voiceRow)
        bottomPanel.addView(toggleBtn)
        bottomPanel.addView(voiceSettings)
        bottomPanel.addView(status)

        root.addView(topRow)
        root.addView(modeRow)
        root.addView(
            holder,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
        )
        root.addView(bottomPanel)
        setContentView(root)

        showMode(true)

        Shared.onText = { en ->
            runOnUiThread { handleEnglish(en) }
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
        neuralNames = neural.voiceNames()
        rebuildVoiceList()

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

    private fun keyOf(item: VoiceItem): String {
        return (item.neuralName ?: "g") + "|" + item.label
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
        voiceSpinner.adapter = makeAdapter(items.map { it.label })
        val saved = getSharedPreferences("prefs", MODE_PRIVATE).getString("voice2", null)
        val idx = items.indexOfFirst { keyOf(it) == saved }
        if (idx >= 0) {
            voiceSpinner.setSelection(idx)
        }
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
        if (e0 != null && e0.startsWith("Не загрузился")) errorText = null
        status.text = "Готовлю голос (в первый раз дольше)..."
        Thread {
            val err = neural.prepare(name)
            neuralReady = err == null
            if (err != null) errorText = err
            preparingNeural = false
            runOnUiThread {
                updateStatus()
                val sel = voiceItems.getOrNull(voiceSpinner.selectedItemPosition)
                val n = sel?.neuralName
                if (n != null && n != name) prepareNeural(n)
            }
        }.start()
    }

    private fun voiceReady(): Boolean {
        val item = voiceItems.getOrNull(voiceSpinner.selectedItemPosition)
        val n = item?.neuralName
        if (n != null) {
            return neuralReady && neural.loadedVoice == n
        }
        return ttsReady
    }

    override fun onInit(code: Int) {
        if (code != TextToSpeech.SUCCESS) {
            if (neuralNames.isEmpty()) errorText = "Ошибка запуска озвучки"
            updateStatus()
            return
        }

        val r = tts.setLanguage(Locale("ru", "RU"))
        if (r == TextToSpeech.LANG_MISSING_DATA || r == TextToSpeech.LANG_NOT_SUPPORTED) {
            if (neuralNames.isEmpty()) {
                errorText = "Нет русского голоса. Нажми «Настройки голоса» и скачай русский."
            }
            updateStatus()
            return
        }

        tts.setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ASSISTANCE_ACCESSIBILITY)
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
        if (!voiceReady()) missing.add("русский голос")
        if (!transReady) missing.add("словарь перевода")
        if (!voskReady) missing.add("модель речи")
        status.text = if (missing.isEmpty()) {
            "Готово. Включи видео и нажми «Начать перевод»."
        } else {
            "Готовлю: " + missing.joinToString(", ") + "..."
        }
    }

    private fun showMode(player: Boolean) {
        playerMode = player
        playerView.visibility = if (player) View.VISIBLE else View.GONE
        web.visibility = if (player) View.GONE else View.VISIBLE
        if (player) {
            urlInput.hint = "Прямая ссылка на видео (mp4, m3u8)"
        } else {
            exo.pause()
            urlInput.hint = "Ссылка, адрес сайта или поиск"
            if (web.url == null) {
                web.loadUrl("https://www.google.com")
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
        var u = urlInput.text.toString().trim()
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
        web.loadUrl(u)
    }

    @Suppress("DEPRECATION")
    private fun toggleFull() {
        full = !full
        val vis = if (full) View.GONE else View.VISIBLE
        topRow.visibility = vis
        modeRow.visibility = vis
        bottomPanel.visibility = vis
        if (full) {
            root.setPadding(0, 0, 0, 0)
            requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            window.decorView.systemUiVisibility =
                View.SYSTEM_UI_FLAG_FULLSCREEN or
                    View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
                    View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
        } else {
            root.setPadding(16, 48, 16, 16)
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
        toggleBtn.text = "Начать перевод"
        if (::tts.isInitialized) tts.stop()
        if (::neural.isInitialized) neural.stop()
        pending = 0
        setMovieVolume(1.0)
        subsBox.visibility = View.GONE
        updateStatus()
    }

    private fun handleEnglish(en: String) {
        subEn.text = en
        subsBox.visibility = View.VISIBLE
        translator.translate(en)
            .addOnSuccessListener { ru ->
                subRu.text = ru
                speakRussian(ru)
            }
    }

    private fun applyGoogleVoice(v: Voice?) {
        if (v != null) {
            tts.setVoice(v)
        } else if (googleVoices.isNotEmpty()) {
            tts.setVoice(googleVoices.first())
        }
        val pitch = when (pitchSpinner.selectedItemPosition) {
            1 -> 1.2f
            2 -> 0.8f
            else -> 1.0f
        }
        tts.setPitch(pitch)
        tts.setSpeechRate(1.05f)
    }

    private fun speakRussian(text: String) {
        val item = voiceItems.getOrNull(voiceSpinner.selectedItemPosition)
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
            status.text = "Голос ещё не готов"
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
        } else if (full) {
            toggleFull()
        } else if (!playerMode && web.canGoBack()) {
            web.goBack()
        } else {
            super.onBackPressed()
        }
    }

    override fun onDestroy() {
        Shared.onText = null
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
        if (::exo.isInitialized) {
            exo.release()
        }
        web.destroy()
        super.onDestroy()
    }
}
