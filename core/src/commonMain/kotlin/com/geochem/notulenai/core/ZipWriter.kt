package com.geochem.notulenai.core

import okio.Buffer

/**
 * Penulis ZIP sederhana tanpa kompresi (metode "stored"), Kotlin murni.
 * Cukup untuk file .docx yang kecil; Word dan Google Docs membacanya dengan normal.
 */
class ZipWriter {
    private class Entry(val name: ByteArray, val crc: Int, val size: Int, val offset: Long)

    private val out = Buffer()
    private val entries = mutableListOf<Entry>()

    // Tanggal 1 Jan 2026, 00:00 dalam format DOS
    private val dosTime = 0
    private val dosDate = ((2026 - 1980) shl 9) or (1 shl 5) or 1

    fun add(name: String, data: ByteArray) {
        val nameBytes = name.encodeToByteArray()
        val crc = Crc32.of(data)
        val offset = out.size
        out.writeIntLe(0x04034b50)
        out.writeShortLe(20)          // versi minimum
        out.writeShortLe(0x0800)      // nama file UTF-8
        out.writeShortLe(0)           // tanpa kompresi
        out.writeShortLe(dosTime)
        out.writeShortLe(dosDate)
        out.writeIntLe(crc)
        out.writeIntLe(data.size)
        out.writeIntLe(data.size)
        out.writeShortLe(nameBytes.size)
        out.writeShortLe(0)
        out.write(nameBytes)
        out.write(data)
        entries.add(Entry(nameBytes, crc, data.size, offset))
    }

    fun finish(): ByteArray {
        val cdStart = out.size
        for (e in entries) {
            out.writeIntLe(0x02014b50)
            out.writeShortLe(20)
            out.writeShortLe(20)
            out.writeShortLe(0x0800)
            out.writeShortLe(0)
            out.writeShortLe(dosTime)
            out.writeShortLe(dosDate)
            out.writeIntLe(e.crc)
            out.writeIntLe(e.size)
            out.writeIntLe(e.size)
            out.writeShortLe(e.name.size)
            out.writeShortLe(0)   // extra
            out.writeShortLe(0)   // komentar
            out.writeShortLe(0)   // disk
            out.writeShortLe(0)   // atribut internal
            out.writeIntLe(0)     // atribut eksternal
            out.writeIntLe(e.offset.toInt())
            out.write(e.name)
        }
        val cdSize = out.size - cdStart
        out.writeIntLe(0x06054b50)
        out.writeShortLe(0)
        out.writeShortLe(0)
        out.writeShortLe(entries.size)
        out.writeShortLe(entries.size)
        out.writeIntLe(cdSize.toInt())
        out.writeIntLe(cdStart.toInt())
        out.writeShortLe(0)
        return out.readByteArray()
    }
}

object Crc32 {
    private val table = IntArray(256) { n ->
        var c = n
        repeat(8) { c = if (c and 1 != 0) (c ushr 1) xor 0xEDB88320.toInt() else c ushr 1 }
        c
    }

    fun of(data: ByteArray): Int {
        var c = -1
        for (b in data) c = table[(c xor b.toInt()) and 0xFF] xor (c ushr 8)
        return c.inv()
    }
}
