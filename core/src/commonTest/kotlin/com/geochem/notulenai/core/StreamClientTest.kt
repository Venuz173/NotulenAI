package com.geochem.notulenai.core

import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class StreamClientTest {
    private val sse = listOf(
        """data: {"candidates":[{"content":{"parts":[{"text":"[00:01] Andi: Selamat pagi."}]}}]}""",
        "",
        """data: {"candidates":[{"content":{"parts":[{"text":"\n[02:30] Budi: Alat siap."}]}}]}""",
        "",
        """data: {"candidates":[{"content":{"parts":[{"text":"\n[04:59] Andi: Selesai."}]},"finishReason":"STOP"}]}""",
        "",
    ).joinToString("\n")

    @Test
    fun streamsTextAndReportsProgress() = runTest {
        var url = ""
        val engine = MockEngine { req ->
            url = req.url.toString()
            respond(sse, HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "text/event-stream"))
        }
        val client = GeminiClient(HttpClient(engine), "kunci-uji", "gemini-flash-latest")
        val seen = mutableListOf<String>()
        val out = client.generateStream("tes") { seen += it }

        assertTrue(url.contains(":streamGenerateContent?alt=sse"))
        assertEquals(3, seen.size)
        assertEquals("[00:01] Andi: Selamat pagi.\n[02:30] Budi: Alat siap.\n[04:59] Andi: Selesai.", out)
        // Progres naik mengikuti label waktu (rekaman 5 menit)
        val p = seen.map { ProcessProgress.transcriptFraction(it, 5 * 60_000L) }
        assertTrue(p[0] < p[1] && p[1] < p[2] && p[2] < 1f)
    }

    @Test
    fun errorStatusBecomesFriendlyMessage() = runTest {
        val engine = MockEngine {
            respond("""{"error":{"message":"API key not valid."}}""", HttpStatusCode.BadRequest, headersOf(HttpHeaders.ContentType, "application/json"))
        }
        val client = GeminiClient(HttpClient(engine), "salah", "gemini-flash-latest")
        val e = assertFailsWith<GeminiException> { client.generateStream("tes") }
        assertEquals(400, e.status)
        assertTrue(e.message!!.contains("API key tidak valid"))
    }
}
