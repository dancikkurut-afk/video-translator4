package com.videotranslator.app

import android.content.Context
import org.vosk.Model
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.zip.ZipInputStream

object VoskLoader {

    private const val MODEL_URL =
        "https://alphacephei.com/vosk/models/vosk-model-small-en-us-0.15.zip"

    fun load(ctx: Context, onProgress: (String) -> Unit): String? {
        try {
            val dir = File(ctx.filesDir, "vosk")
            val marker = File(dir, "ok")
            if (!marker.exists()) {
                onProgress("Скачиваю модель речи (около 40 МБ)...")
                dir.deleteRecursively()
                dir.mkdirs()

                val zip = File(ctx.cacheDir, "model.zip")
                val conn = URL(MODEL_URL).openConnection() as HttpURLConnection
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
            return null
        } catch (e: Exception) {
            return "Не скачалась модель речи: " + e.message
        }
    }
}
