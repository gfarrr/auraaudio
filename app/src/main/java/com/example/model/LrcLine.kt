package com.example.model

data class LrcLine(
    val timeMs: Long,
    val text: String,
    val translation: String? = null
)

object LrcParser {
    fun parse(lrcContent: String?): List<LrcLine> {
        if (lrcContent.isNull_or_empty()) return emptyList()
        val lines = mutableListOf<LrcLine>()
        val regex = Regex("\\[(\\d{2}):(\\d{2})\\.(\\d{2,3})\\](.*)")
        
        lrcContent.orEmpty().lines().forEach { line ->
            val match = regex.find(line.trim())
            if (match != null) {
                val (minStr, secStr, msStr, text) = match.destructured
                val min = minStr.toLongOrNull() ?: 0L
                val sec = secStr.toLongOrNull() ?: 0L
                var ms = msStr.toLongOrNull() ?: 0L
                if (msStr.length == 2) ms *= 10
                
                val totalMs = (min * 60 * 1000) + (sec * 1000) + ms
                lines.add(LrcLine(totalMs, text.trim()))
            } else if (line.trim().isNotEmpty() && !line.startsWith("[")) {
                // Unsynced plain text fallback
                lines.add(LrcLine(0L, line.trim()))
            }
        }
        return lines.sortedBy { it.timeMs }
    }
}

private fun String?.isNull_or_empty(): Boolean = this == null || this.trim().isEmpty()
