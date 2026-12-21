package com.videotranslator.app

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioPlaybackCaptureConfiguration
import android.media.AudioRecord
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.IBinder
import org.json.JSONObject
import org.vosk.Model
import org.vosk.Recognizer

object Shared {
    @Volatile var model: Model? = null
    @Volatile var onText: ((String) -> Unit)? = null
    @Volatile var onPartial: ((String) -> Unit)? = null
    @Volatile var onError: ((String) -> Unit)? = null
}

class CaptureService : Service() {

    private var projection: MediaProjection? = null
    private var thread: Thread? = null

    @Volatile
    private var running = false

    override fun onBind(intent: Intent?): IBinder? = null

    private fun words(s: String): List<String> {
        return s.split(" ").filter { it.isNotBlank() }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent == null) {
            stopSelf()
            return START_NOT_STICKY
        }

        startAsForeground()

        val resultCode = intent.getIntExtra("resultCode", 0)
        @Suppress("DEPRECATION")
        val data = intent.getParcelableExtra<Intent>("data")
        val model = Shared.model

        if (data == null || model == null) {
            Shared.onError?.invoke("Нет доступа к звуку или модель речи не загружена")
            stopSelf()
            return START_NOT_STICKY
        }

        try {
            val mpm = getSystemService(MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
            val proj = mpm.getMediaProjection(resultCode, data)
            proj.registerCallback(object : MediaProjection.Callback() {}, null)
            projection = proj

            val config = AudioPlaybackCaptureConfiguration.Builder(proj)
                .addMatchingUsage(AudioAttributes.USAGE_MEDIA)
                .addMatchingUsage(AudioAttributes.USAGE_GAME)
                .addMatchingUsage(AudioAttributes.USAGE_UNKNOWN)
                .build()

            val format = AudioFormat.Builder()
                .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                .setSampleRate(16000)
                .setChannelMask(AudioFormat.CHANNEL_IN_MONO)
                .build()

            val minBuf = AudioRecord.getMinBufferSize(
                16000,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            )

            val rec = AudioRecord.Builder()
                .setAudioFormat(format)
                .setBufferSizeInBytes(maxOf(minBuf, 16384))
                .setAudioPlaybackCaptureConfig(config)
                .build()

            val recognizer = Recognizer(model, 16000.0f)
            rec.startRecording()
            running = true

            thread = Thread {
                val buf = ByteArray(2048)
                var sentWords = 0
                var lastPartial = ""
                var lastEmit = 0L
                try {
                    while (running) {
                        val n = rec.read(buf, 0, buf.size)
                        if (n < 0) {
                            Shared.onError?.invoke("Ошибка чтения звука: $n")
                            break
                        }
                        if (n == 0) continue

                        if (recognizer.acceptWaveForm(buf, n)) {
                            val all = words(JSONObject(recognizer.result).optString("text"))
                            if (all.size > sentWords) {
                                Shared.onText?.invoke(all.drop(sentWords).joinToString(" "))
                            }
                            sentWords = 0
                            lastPartial = ""
                        } else {
                            val all = words(
                                JSONObject(recognizer.partialResult).optString("partial")
                            )
                            if (all.size - sentWords >= 8) {
                                Shared.onText?.invoke(all.drop(sentWords).joinToString(" "))
                                sentWords = all.size
                                lastPartial = ""
                            } else if (all.size > sentWords) {
                                val tail = all.drop(sentWords).joinToString(" ")
                                val now = System.currentTimeMillis()
                                if (tail != lastPartial && now - lastEmit >= 250L) {
                                    lastPartial = tail
                                    lastEmit = now
                                    Shared.onPartial?.invoke(tail)
                                }
                            }
                        }
                    }
                } catch (e: Exception) {
                    Shared.onError?.invoke("Ошибка звука: " + e.message)
                } finally {
                    try {
                        rec.stop()
                    } catch (e: Exception) {
                    }
                    rec.release()
                    recognizer.close()
                }
            }
            thread?.start()
        } catch (e: Exception) {
            Shared.onError?.invoke("Не удалось запустить перехват звука: " + e.message)
            stopSelf()
        }

        return START_NOT_STICKY
    }

    private fun startAsForeground() {
        val channelId = "capture"
        val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        nm.createNotificationChannel(
            NotificationChannel(channelId, "Перевод", NotificationManager.IMPORTANCE_LOW)
        )
        val n = Notification.Builder(this, channelId)
            .setContentTitle("Video Translator")
            .setContentText("Перевод звука работает")
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .build()
        startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION)
    }

    override fun onDestroy() {
        running = false
        try {
            projection?.stop()
        } catch (e: Exception) {
        }
        super.onDestroy()
    }
}
