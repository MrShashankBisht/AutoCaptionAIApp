package com.vakedit.core.domain.usecase

import com.vakedit.core.domain.model.TextLayer

/**
 * Pure Kotlin `.SRT` subtitle formatter & parser for [TextLayer] caption tracks.
 */
object SrtExporter {

    fun toSrt(layers: List<TextLayer>): String {
        val sorted = layers
            .filter { !it.isHidden && it.text.isNotBlank() }
            .sortedBy { it.startMs }
        if (sorted.isEmpty()) return ""

        val sb = StringBuilder()
        sorted.forEachIndexed { idx, layer ->
            sb.append(idx + 1).append('\n')
            sb.append(formatSrtTimestamp(layer.startMs))
                .append(" --> ")
                .append(formatSrtTimestamp(layer.endMs))
                .append('\n')
            sb.append(layer.text.trim()).append("\n\n")
        }
        return sb.toString().trimEnd() + "\n"
    }

    fun formatSrtTimestamp(ms: Long): String {
        val clamped = ms.coerceAtLeast(0L)
        val hours = clamped / 3_600_000L
        val minutes = (clamped % 3_600_000L) / 60_000L
        val seconds = (clamped % 60_000L) / 1_000L
        val millis = clamped % 1_000L
        return "${pad2(hours)}:${pad2(minutes)}:${pad2(seconds)},${pad3(millis)}"
    }

    private fun pad2(v: Long): String = v.toString().padStart(2, '0')
    private fun pad3(v: Long): String = v.toString().padStart(3, '0')
}
