package com.videotranslator.app

import android.content.Context
import org.vosk.Model
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipInputStream

object VoskLoader {

    fun load(ctx: Context, onProgress: (String) -> Unit): String? {
        try {
            val dir = File(ctx.filesDir, "vosk")
            val marker = File(dir, "ok")
            if (!marker.exists()) {
                onProgress("Распаковываю модель речи...")
                dir.deleteRecursively()
                dir.mkdirs()

                ZipInputStream(ctx.assets.open("model.zip")).use { zis ->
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
                marker.writeText("1")
            }

            val modelDir = dir.listFiles()?.firstOrNull { it.isDirectory }
                ?: throw IllegalStateException("Модель не найдена")
            Shared.model = Model(modelDir.absolutePath)
            return null
        } catch (e: Exception) {
            return "Не загрузилась модель речи: " + e.message
        }
    }
}
