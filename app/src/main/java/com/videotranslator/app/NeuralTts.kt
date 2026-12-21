package com.videotranslator.app

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import com.k2fsa.sherpa.onnx.OfflineTts
import com.k2fsa.sherpa.onnx.OfflineTtsConfig
import com.k2fsa.sherpa.onnx.OfflineTtsModelConfig
import com.k2fsa.sherpa.onnx.OfflineTtsVitsModelConfig
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.LinkedBlockingQueue

class NeuralTts(private val ctx: Context) {

    private class Job(val text: String, val speed: Float)

    private var engine: OfflineTts? = null
    private val queue = LinkedBlockingQueue<Job>()
    private var worker: Thread? = null

    @Volatile
    private var generation = 0

    @Volatile
    private var track: AudioTrack? = null

    @Volatile
    var loadedVoice: String? = null

    var onStart: (() -> Unit)? = null
    var onDone: (() -> Unit)? = null
    var onFail: ((String) -> Unit)? = null

    fun voiceNames(): List<String> {
        return try {
            (ctx.assets.list("voices") ?: emptyArray())
                .filter { it != "espeak-ng-data" }
                .filter { name ->
                    (ctx.assets.list("voices/$name") ?: emptyArray())
                        .any { it.endsWith(".onnx") }
                }
                .sorted()
        } catch (e: Exception) {
            emptyList()
        }
    }

    fun label(name: String): String {
        return when (name) {
            "irina" -> "Ирина"
            "denis" -> "Денис"
            "dmitri" -> "Дмитрий"
            "ruslan" -> "Руслан"
            else -> name
        }
    }

    @Synchronized
    fun prepare(name: String): String? {
        if (loadedVoice == name && engine != null) return null
        try {
            val base = File(ctx.filesDir, "voices")
            val espeak = File(base, "espeak-ng-data")
            if (!File(espeak, ".ok").exists()) {
                copyAssets("voices/espeak-ng-data", espeak)
                File(espeak, ".ok").writeText("1")
            }
            val dir = File(base, name)
            if (!File(dir, ".ok").exists()) {
                copyAssets("voices/$name", dir)
                File(dir, ".ok").writeText("1")
            }
            val onnx = dir.listFiles()?.firstOrNull { it.name.endsWith(".onnx") }
                ?: return "Не загрузился голос: нет файла модели"

            val cfg = OfflineTtsConfig(
                model = OfflineTtsModelConfig(
                    vits = OfflineTtsVitsModelConfig(
                        model = onnx.absolutePath,
                        tokens = File(dir, "tokens.txt").absolutePath,
                        dataDir = espeak.absolutePath
                    ),
                    numThreads = 2,
                    debug = false,
                    provider = "cpu"
                )
            )
            engine = OfflineTts(config = cfg)
            loadedVoice = name
            startWorker()
            return null
        } catch (e: Throwable) {
            return "Не загрузился голос: " + e.message
        }
    }

    private fun copyAssets(path: String, dest: File) {
        val list = ctx.assets.list(path) ?: emptyArray()
        if (list.isEmpty()) {
            try {
                dest.parentFile?.mkdirs()
                ctx.assets.open(path).use { inp ->
                    FileOutputStream(dest).use { out -> inp.copyTo(out) }
                }
            } catch (e: Exception) {
                dest.mkdirs()
            }
        } else {
            dest.mkdirs()
            for (n in list) {
                copyAssets("$path/$n", File(dest, n))
            }
        }
    }

    private fun startWorker() {
        if (worker != null) return
        val th = Thread {
            while (true) {
                val job = try {
                    queue.take()
                } catch (e: InterruptedException) {
                    break
                }
                val gen = generation
                try {
                    val e = engine
                    if (e == null) {
                        onFail?.invoke("Голос не загружен")
                    } else {
                        val audio = e.generate(job.text, 0, job.speed)
                        if (gen == generation) {
                            onStart?.invoke()
                            play(audio.samples, audio.sampleRate, gen)
                        }
                    }
                } catch (err: Throwable) {
                    onFail?.invoke("Озвучка Ирины не сработала: " + err.message)
                }
                onDone?.invoke()
            }
        }
        th.isDaemon = true
        worker = th
        th.start()
    }

    private fun play(samples: FloatArray, rate: Int, gen: Int) {
        if (samples.isEmpty()) return
        val minBuf = AudioTrack.getMinBufferSize(
            rate,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_FLOAT
        )
        val t = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ASSISTANT)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_FLOAT)
                    .setSampleRate(rate)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build()
            )
            .setBufferSizeInBytes(maxOf(minBuf, 8192))
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()
        if (t.state != AudioTrack.STATE_INITIALIZED) {
            try {
                t.release()
            } catch (e: Exception) {
            }
            throw IllegalStateException("не удалось открыть звук")
        }
        track = t
        t.play()
        var off = 0
        while (off < samples.size && gen == generation) {
            val n = t.write(
                samples,
                off,
                minOf(4096, samples.size - off),
                AudioTrack.WRITE_BLOCKING
            )
            if (n <= 0) break
            off += n
        }
        if (gen == generation) {
            t.stop()
            var guard = 0
            while (t.playbackHeadPosition < samples.size && gen == generation && guard < 1500) {
                Thread.sleep(20)
                guard++
            }
        }
        try {
            t.release()
        } catch (e: Exception) {
        }
        track = null
    }

    fun speak(text: String, speed: Float) {
        queue.add(Job(text, speed))
    }

    fun stop() {
        generation++
        queue.clear()
        val t = track
        if (t != null) {
            try {
                t.pause()
                t.flush()
            } catch (e: Exception) {
            }
        }
    }
}
