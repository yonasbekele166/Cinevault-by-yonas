package com.example

import com.example.models.formatSubtitleOffset
import com.example.services.SubtitleParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SubtitleParserTest {

    @Test
    fun parsesWebVttWithStylesSettingsAndHtmlTags() {
        val vtt = """
            WEBVTT

            STYLE
            ::cue { color: white; }

            NOTE sample comment

            1
            00:00:01.250 --> 00:00:04.500 align:start position:10%
            <i>Hello</i> <b>World</b> &amp; friends!

            00:05.000 --> 00:08.000
            <c.yellow>Line one</c>
            Line two
        """.trimIndent()

        assertTrue(SubtitleParser.looksLikeSubtitleContent(vtt))
        val cues = SubtitleParser.parse(vtt)
        assertEquals(2, cues.size)
        assertEquals(1250L, cues[0].startMs)
        assertEquals(4500L, cues[0].endMs)
        assertEquals("Hello World & friends!", cues[0].text)
        assertEquals(5000L, cues[1].startMs)
        assertEquals(8000L, cues[1].endMs)
        assertEquals("Line one\nLine two", cues[1].text)

        assertEquals("", SubtitleParser.findActiveText(cues, 900L))
        assertEquals("Hello World & friends!", SubtitleParser.findActiveText(cues, 2500L))
        assertEquals("Line one\nLine two", SubtitleParser.findActiveText(cues, 6000L))
    }

    @Test
    fun parsesSrtCommaTimestamps() {
        val srt = "\uFEFF1\r\n00:01:02,300 --> 00:01:05,750\r\n<i>SubRip cue</i>\r\n\r\n2\r\n00:01:06,000 --> 00:01:09,000\r\nSecond cue"

        assertTrue(SubtitleParser.looksLikeSubtitleContent(srt))
        val cues = SubtitleParser.parse(srt)
        assertEquals(2, cues.size)
        assertEquals(62_300L, cues[0].startMs)
        assertEquals(65_750L, cues[0].endMs)
        assertEquals("SubRip cue", cues[0].text)
        assertEquals("Second cue", SubtitleParser.findActiveText(cues, 67_000L))
    }

    @Test
    fun formatsSubtitleOffsetAndMatchesShiftedCues() {
        assertEquals("0.0s", formatSubtitleOffset(0L))
        assertEquals("+0.5s", formatSubtitleOffset(500L))
        assertEquals("-1.2s", formatSubtitleOffset(-1200L))
        assertEquals("+0.1s", formatSubtitleOffset(100L))

        val srt = """
            1
            00:00:10,000 --> 00:00:12,000
            <u>Line <i>with</i> <font color="#ffffff">tags</font></u>
        """.trimIndent()
        val cues = SubtitleParser.parse(srt)
        assertEquals(1, cues.size)
        assertEquals("Line with tags", cues[0].text)

        // Video at 9.5s with +0.5s advance -> effective 10.0s shows cue
        assertEquals("", SubtitleParser.findActiveText(cues, 9500L))
        assertEquals("Line with tags", SubtitleParser.findActiveText(cues, (9500L + 500L).coerceAtLeast(0L)))

        // Video at 10.2s with -0.5s delay -> effective 9.7s hides cue until 10.5s
        assertEquals("", SubtitleParser.findActiveText(cues, (10_200L - 500L).coerceAtLeast(0L)))
        assertEquals("Line with tags", SubtitleParser.findActiveText(cues, (10_600L - 500L).coerceAtLeast(0L)))
    }
}
