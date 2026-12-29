package com.videotranslator.app

import java.util.Locale

object Transcript {

    class Entry(val startMs: Long, val endMs: Long, val en: String)

    private val items = ArrayList<Entry>()

    @Synchronized
    fun clear() {
        items.clear()
    }

    // endMs - время от начала перевода, в миллисекундах
    @Synchronized
    fun add(en: String, endMs: Long) {
        val start = if (items.isEmpty()) 0L else items.last().endMs
        items.add(Entry(start, maxOf(endMs, start + 500L), en))
    }

    @Synchronized
    fun count(): Int = items.size

    @Synchronized
    fun snapshot(): List<Entry> = ArrayList(items)

    private fun fmt(ms: Long): String {
        val h = ms / 3600000
        val m = (ms % 3600000) / 60000
        val s = (ms % 60000) / 1000
        val milli = ms % 1000
        return String.format(Locale.US, "%02d:%02d:%02d,%03d", h, m, s, milli)
    }

    // Собирает текст в формате SRT; lines - переведённые строки по порядку (если пусто, берётся оригинал)
    fun toSrt(lines: List<String>): String {
        val sb = StringBuilder()
        val list = snapshot()
        for ((i, e) in list.withIndex()) {
            sb.append(i + 1).append('\n')
            sb.append(fmt(e.startMs)).append(" --> ").append(fmt(e.endMs)).append('\n')
            sb.append(lines.getOrElse(i) { e.en }).append("\n\n")
        }
        return sb.toString()
    }
}
