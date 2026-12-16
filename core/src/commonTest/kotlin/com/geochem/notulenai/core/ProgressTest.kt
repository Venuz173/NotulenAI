package com.geochem.notulenai.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ProgressTest {
    @Test
    fun streamJoinsChunksAndSkipsThoughts() {
        val acc = StreamAccumulator()
        assertFalse(acc.feedLine(""))
        assertFalse(acc.feedLine(": keep-alive"))
        assertFalse(acc.feedLine("""data: {"candidates":[{"content":{"parts":[{"text":"berpikir","thought":true}]}}]}"""))
        assertTrue(acc.feedLine("""data: {"candidates":[{"content":{"parts":[{"text":"[00:01] Andi: Halo"}]}}]}"""))
        assertTrue(acc.feedLine("""data: {"candidates":[{"content":{"parts":[{"text":"\n[00:05] Budi: Siap"}]},"finishReason":"STOP"}]}"""))
        assertEquals("[00:01] Andi: Halo\n[00:05] Budi: Siap", acc.finish())
    }

    @Test
    fun streamReportsTruncationAndEmpty() {
        val cut = StreamAccumulator()
        cut.feedLine("""data: {"candidates":[{"content":{"parts":[{"text":"panjang"}]},"finishReason":"MAX_TOKENS"}]}""")
        assertTrue(cut.finish().contains("terpotong"))

        val blocked = StreamAccumulator()
        blocked.feedLine("""data: {"promptFeedback":{"blockReason":"SAFETY"}}""")
        val e = assertFailsWith<GeminiException> { blocked.finish() }
        assertTrue(e.message!!.contains("SAFETY"))
    }

    @Test
    fun transcriptProgressFollowsTimestamps() {
        val tenMin = 10 * 60_000L
        assertEquals(0f, ProcessProgress.transcriptFraction("", tenMin))
        val half = "[00:10] Andi: Mulai\n[05:00] Budi: Lanjut"
        assertEquals(0.5f, ProcessProgress.transcriptFraction(half, tenMin), 0.01f)
        assertEquals(3_723_000L, ProcessProgress.lastTimestampMs("[00:05] a\n[01:02:03] b"))
        // Melewati durasi tidak pernah sampai 100%
        val over = "[12:00] Andi: Akhir"
        assertTrue(ProcessProgress.transcriptFraction(over, tenMin) < 1f)
    }

    @Test
    fun transcriptProgressWithoutTimestampsUsesLength() {
        val oneMin = 60_000L
        val text = "a".repeat(450)
        assertEquals(0.5f, ProcessProgress.transcriptFraction(text, oneMin), 0.01f)
    }

    @Test
    fun overallStagesStayInOrder() {
        assertEquals(0f, ProcessProgress.upload(0))
        assertEquals(ProcessProgress.UPLOAD_END, ProcessProgress.upload(100))
        val t = ProcessProgress.transcriptOverall("[05:00] x", 10 * 60_000L)
        assertTrue(t > ProcessProgress.READY_END && t < ProcessProgress.TRANSCRIPT_END)
        val m = ProcessProgress.minutesOverall(1_000, 10_000)
        assertTrue(m > ProcessProgress.TRANSCRIPT_END && m < 1f)
        assertEquals(99, ProcessProgress.percent(1f))
    }

    @Test
    fun uploadRefExpires() {
        val ref = UploadRef("files/a", "uri", "audio/mp4", uploadedAtMs = 0, sizeBytes = 10)
        assertTrue(ref.usable(3600_000L, 10))
        assertFalse(ref.usable(3600_000L, 11))
        assertFalse(ref.usable(47L * 3600_000L, 10))
    }
}
