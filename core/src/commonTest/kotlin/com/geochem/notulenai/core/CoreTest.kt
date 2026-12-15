package com.geochem.notulenai.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CoreTest {
    private val sample = """
        # NOTULEN RAPAT
        | Keterangan | Isi |
        |---|---|
        | Judul Rapat | Kick-off survei |
        | Peserta | Budi, Sari |

        ## 1. Agenda
        1. Jadwal lapangan

        ## 2. Ringkasan Rapat
        Rapat membahas jadwal **survei** batimetri.

        ## 3. Pembahasan
        ### 3.1 Jadwal
        - Mulai Senin

        ## 4. Keputusan
        - Survei mulai 20 Desember

        ## 5. Tindak Lanjut
        | No | Tindakan | PIC | Tenggat |
        |---|---|---|---|
        | 1 | Siapkan alat | Budi | 18 Des |
        | 2 | Kirim surat | - | - |

        ## 6. Hal yang Belum Selesai / Perlu Konfirmasi
        - -

        ## 7. Penutup
        Rapat ditutup pukul 11.00.
    """.trimIndent()

    @Test fun minutesAreParsed() {
        val s = parseMinutes(sample)
        assertEquals("NOTULEN RAPAT", s.title)
        assertEquals(listOf("Judul Rapat" to "Kick-off survei", "Peserta" to "Budi, Sari"), s.header)
        assertEquals("Rapat membahas jadwal survei batimetri.", s.summary)
        assertEquals(listOf("Survei mulai 20 Desember"), s.decisions)
        assertEquals(listOf(ActionItem("Siapkan alat", "Budi", "18 Des"), ActionItem("Kirim surat", "", "")), s.actions)
        assertTrue(s.openIssues.isEmpty())
        assertEquals(listOf("Jadwal lapangan"), s.agenda)
        assertTrue(minutesBody(sample).first() is MdBlock.Heading)
    }

    @Test fun transcriptTimestamps() {
        val lines = parseTranscript("[01:05] Budi: Halo semua\n[1:02:03] Pembicara 2: Oke\nbaris bebas")
        assertEquals(65_000L, lines[0].atMs)
        assertEquals("Budi", lines[0].speaker)
        assertEquals(3_723_000L, lines[1].atMs)
        assertNull(lines[2].atMs)
        assertEquals(listOf("[12:34]" to 754_000L), findTimestamps("lihat [12:34] dan [12:34]"))
    }

    @Test fun correctionDetected() {
        val c = Dictionary.detectCorrection("alat Slumberjer dipasang", "alat Schlumberger dipasang")
        assertEquals(Dictionary.Correction("Slumberjer", "Schlumberger"), c)
        assertNull(Dictionary.detectCorrection("satu dua tiga", "satu dua tiga empat"))
        assertNull(Dictionary.detectCorrection("Pak Hen", "Pak Hendra"))
    }

    @Test fun participantsRemembered() {
        var d = Dictionary.rememberParticipants(emptyList(), listOf("Budi", "Sari"))
        d = Dictionary.rememberParticipants(d, listOf("Budi"))
        assertEquals(listOf("Budi", "Sari"), Dictionary.frequentParticipants(d, emptyList()))
        assertEquals(listOf("Sari"), Dictionary.frequentParticipants(d, listOf("budi")))
    }

    @Test fun versionsCompare() {
        assertTrue(isNewerVersion("v1.1.0", "1.0"))
        assertTrue(isNewerVersion("v1.10.0", "1.9.3"))
        assertFalse(isNewerVersion("v1.1.0", "1.1.0"))
        assertFalse(isNewerVersion("v1.0.9", "1.1"))
    }

    @Test fun crcMatchesKnownValue() {
        assertEquals(0xCBF43926.toInt(), Crc32.of("123456789".encodeToByteArray()))
    }

    @Test fun docxIsZip() {
        val bytes = DocxWriter.write(sample)
        assertEquals(0x50, bytes[0].toInt())
        assertEquals(0x4B, bytes[1].toInt())
    }

    @Test fun timeHelpers() {
        assertEquals("Senin, 14 Desember 2026", longDate("2026-12-14"))
        assertEquals("10:45", endTime("09:30", 75 * 60_000L))
        assertEquals("01:02:03", formatDuration(3_723_000))
        assertEquals("BS", initials("Budi Santoso"))
    }
}
