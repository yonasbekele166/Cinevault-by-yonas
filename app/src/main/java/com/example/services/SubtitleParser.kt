package com.example.services

import java.io.File

data class SubtitleCue(
    val startMs: Long,
    val endMs: Long,
    val text: String
)

/**
 * Pure Kotlin WebVTT (.vtt) & SubRip (.srt) parser + binary-search lookup for synchronized offline playback.
 */
object SubtitleParser {

    private val HTML_TAG_REGEX = Regex("<[^>]+>")
    private val ASS_TAG_REGEX = Regex("\\{[^}]+\\}")
    private val TIMESTAMP_TOKEN_REGEX = Regex("(?:(\\d{1,2}):)?(\\d{2}):(\\d{2})[.,](\\d{1,3})")

    fun looksLikeSubtitleContent(content: String): Boolean {
        val sample = content.take(4096)
        return sample.contains("-->") && TIMESTAMP_TOKEN_REGEX.containsMatchIn(sample)
    }

    fun parseFile(file: File): List<SubtitleCue> {
        if (!file.exists() || !file.isFile || file.length() == 0L) return emptyList()
        val raw = runCatching { file.readText(Charsets.UTF_8) }.getOrNull() ?: return emptyList()
        return parse(raw)
    }

    fun parse(rawContent: String): List<SubtitleCue> {
        if (rawContent.isBlank()) return emptyList()
        val normalized = rawContent
            .removePrefix("\uFEFF")
            .replace("\r\n", "\n")
            .replace('\r', '\n')

        val lines = normalized.lines()
        val cues = mutableListOf<SubtitleCue>()
        var i = 0
        var inMetadataBlock = false

        while (i < lines.size) {
            val line = lines[i].trim()
            if (line.isEmpty()) {
                inMetadataBlock = false
                i++
                continue
            }

            if (line.startsWith("WEBVTT", ignoreCase = true) ||
                line.startsWith("STYLE", ignoreCase = true) ||
                line.startsWith("NOTE", ignoreCase = true) ||
                line.startsWith("REGION", ignoreCase = true)
            ) {
                inMetadataBlock = true
                i++
                continue
            }

            if (inMetadataBlock) {
                i++
                continue
            }

            if (line.contains("-->")) {
                val arrowIdx = line.indexOf("-->")
                val leftPart = line.substring(0, arrowIdx).trim()
                val rightPart = line.substring(arrowIdx + 3).trim()
                val startMs = parseTimestampMs(leftPart)
                val endMs = parseTimestampMs(rightPart)
                i++
                val textLines = mutableListOf<String>()
                while (i < lines.size && lines[i].isNotBlank()) {
                    textLines.add(lines[i])
                    i++
                }
                if (startMs != null && endMs != null && endMs > startMs) {
                    val cleaned = cleanCueText(textLines.joinToString("\n"))
                    if (cleaned.isNotBlank()) {
                        cues.add(SubtitleCue(startMs = startMs, endMs = endMs, text = cleaned))
                    }
                }
            } else {
                i++
            }
        }

        return cues.sortedBy { it.startMs }
    }

    fun findActiveText(cues: List<SubtitleCue>, positionMs: Long): String {
        if (cues.isEmpty() || positionMs < 0L) return ""
        // Binary search to find first cue with startMs > positionMs, then scan nearby overlapping cues
        var low = 0
        var high = cues.lastIndex
        var upperBound = cues.size
        while (low <= high) {
            val mid = (low + high) ushr 1
            if (cues[mid].startMs <= positionMs) {
                low = mid + 1
            } else {
                upperBound = mid
                high = mid - 1
            }
        }
        if (upperBound == 0) return ""
        val active = mutableListOf<String>()
        var idx = (upperBound - 1).coerceAtLeast(0)
        // Scan backwards slightly to include overlapping multi-line cues
        var scanned = 0
        while (idx >= 0 && scanned < 12) {
            val cue = cues[idx]
            if (positionMs in cue.startMs..cue.endMs) {
                active.add(0, cue.text)
            }
            idx--
            scanned++
        }
        return active.joinToString("\n")
    }

    private fun parseTimestampMs(raw: String): Long? {
        val match = TIMESTAMP_TOKEN_REGEX.find(raw) ?: return null
        val hours = match.groupValues[1].takeIf { it.isNotEmpty() }?.toLongOrNull() ?: 0L
        val minutes = match.groupValues[2].toLongOrNull() ?: return null
        val seconds = match.groupValues[3].toLongOrNull() ?: return null
        val msRaw = match.groupValues[4].padEnd(3, '0').take(3)
        val millis = msRaw.toLongOrNull() ?: 0L
        return ((hours * 3600L) + (minutes * 60L) + seconds) * 1000L + millis
    }

    private fun cleanCueText(raw: String): String {
        return raw
            .replace(HTML_TAG_REGEX, "")
            .replace(ASS_TAG_REGEX, "")
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&nbsp;", " ")
            .lines()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .joinToString("\n")
    }
}
