package com.videotranslator.app

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Color
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Bundle
import android.os.SystemClock
import android.view.View
import android.view.ViewGroup
import android.webkit.WebChromeClient
import android.webkit.WebViewClient
import android.widget.LinearLayout
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.Translator
import com.google.mlkit.nl.translate.TranslatorOptions

class MainActivity : Activity() {

    private lateinit var ui: MainUi
    private lateinit var exo: ExoPlayer
    private lateinit var translator: Translator
    private lateinit var subs: SubsController
    private lateinit var sizeBtn: Btn

    private var transReady = false
    private var voskReady = false
    private var translating = false
    private var playerMode = true
    private var full = false
    private var customEnteredFull = false
    private var errorText: String? = null
    private var customView: View? = null
    private var customCallback: WebChromeClient.CustomViewCallback? = null
    private var subShown = false

    private var captureStart = 0L

    private var sizeIdx = 1
    private val sizes = floatArrayOf(15f, 19f, 24f)
    private val sizeNames = listOf("Малый", "Средний", "Крупный")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Pal.BG
        window.navigationBarColor = Pal.BG

        sizeIdx = getSharedPreferences("prefs", MODE_PRIVATE)
            .getInt("subSize", 1)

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
        ui.subRu.setShadowLayer(4f, 0f, 2f, Color.BLACK)
        ui.subRu.maxLines = 2
        ui.subRu.textSize = sizes[sizeIdx]
        ui.subsBox.setBackgroundColor(0x00000000)

        val pad = (8 * resources.displayMetrics.density).toInt()
        ui.subRu.setBackgroundColor(Color.argb(190, 0, 0, 0))
        ui.subRu.setTextColor(Color.WHITE)
        ui.subRu.setPadding(pad, pad / 2, pad, pad / 2)

        ui.subRu.addTextChangedListener(object : android.text.TextWatcher {
            override fun beforeTextChanged(
                s: CharSequence?, start: Int, count: Int, after: Int
            ) {}

            override fun onTextChanged(
                s: CharSequence?, start: Int, before: Int, count: Int
            ) {
                val has = !s.isNullOrEmpty()
                if (has && !subShown) {
                    ui.subRu.animate().cancel()
                    ui.subRu.alpha = 0f
                    ui.subRu.animate().alpha(1f).setDuration(250).start()
                } else if (!has && subShown) {
                    ui.subRu.animate().cancel()
                    ui.subRu.animate().alpha(0f).setDuration(200).start()
                }
                subShown = has
            }

            override fun afterTextChanged(s: android.text.Editable?) {}
        })

        addSizeRow()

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

                val lp = android.widget.FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )

                ui.holder.addView(
                    view, ui.holder.indexOfChild(ui.subsBox), lp
                )
            }

            override fun onHideCustomView() {
                hideCustom()
            }
        }

        showMode(true)

        Shared.onText = { en ->
            val now = SystemClock.elapsedRealtime() - captureStart
            Transcript.add(en, now.coerceAtLeast(0L))

            runOnUiThread {
                subs.finalText(en)
                say("Слушаю звук и перевожу... ${Transcript.count()}", 1)
            }
        }

        Shared.onPartial = { en ->
            runOnUiThread { subs.partial(en) }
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
        subs = SubsController(ui, translator) { _ -> }

        translator.downloadModelIfNeeded(DownloadConditions.Builder().build())
            .addOnSuccessListener {
                transReady = true
                updateStatus()
            }
            .addOnFailureListener {
                errorText = "Не скачался словарь перевода. Нужен интернет."
                updateStatus()
            }

        prepareVosk()
        updateStatus()
    }

    private fun addSizeRow() {
        sizeBtn = Ui(this).button(
            "Шрифт: " + sizeNames[sizeIdx],
            Ic.TRANSLATE, Pal.SURF, 0, Pal.TEXT, 40, 14
        )

        sizeBtn.root.setOnClickListener { nextSize() }

        val lp = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        )

        lp.topMargin = (12 * resources.displayMetrics.density).toInt()
        ui.panel.addView(sizeBtn.root, 0, lp)
    }

    private fun nextSize() {
        sizeIdx = (sizeIdx + 1) % 3
        getSharedPreferences("prefs", MODE_PRIVATE)
            .edit().putInt("subSize", sizeIdx).apply()

        ui.subRu.textSize = sizes[sizeIdx]
        sizeBtn.label.text = "Шрифт: " + sizeNames[sizeIdx]
    }

    private fun say(text: String, kind: Int = 0) {
        ui.setStatus(text, kind)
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

        if (!transReady || !voskReady) {
            updateStatus()
            return
        }

        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO)
            != PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), 1)
            return
        }

        val mpm = getSystemService(MEDIA_PROJECTION_SERVICE)
            as MediaProjectionManager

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
    override fun onActivityResult(
        requestCode: Int, resultCode: Int, data: Intent?
    ) {
        super.onActivityResult(requestCode, resultCode, data)

        if (requestCode == 2) {
            if (resultCode == RESULT_OK && data != null) {
                errorText = null
                captureStart = SystemClock.elapsedRealtime()
                Transcript.clear()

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
        if (::subs.isInitialized) subs.clear()
        updateStatus()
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

        if (::translator.isInitialized) translator.close()

        ui.controls.release()
        exo.release()
        ui.web.destroy()

        super.onDestroy()
    }
}
