package com.geochem.notulenai.core

import okio.Path.Companion.toPath
import okio.fakefilesystem.FakeFileSystem
import java.util.zip.ZipInputStream
import kotlin.test.Test
import kotlin.test.assertEquals

class RepositoryTest {
    @Test fun saveLoadAndDeleteType() {
        val repo = MeetingRepository(FakeFileSystem(), "/data".toPath())
        repo.save(Meeting("20261215_090000", title = "A", types = listOf("kantor", "klien")))
        repo.writeDoc("20261215_090000", DocKind.MINUTES, "# X")
        assertEquals("A", repo.load("20261215_090000")?.title)
        assertEquals("# X", repo.readDoc("20261215_090000", DocKind.MINUTES))
        assertEquals(6, repo.loadTypes().size)
        repo.saveTypes(repo.loadTypes())
        repo.deleteType("kantor")
        assertEquals(listOf("klien"), repo.load("20261215_090000")?.types)
        assertEquals(5, repo.loadTypes().size)
    }

    @Test fun docxOpensWithJavaZip() {
        val bytes = DocxWriter.write("# Judul\n- poin **tebal**\n| a | b |\n|---|---|\n| 1 | 2 |")
        val names = mutableListOf<String>()
        ZipInputStream(bytes.inputStream()).use { z ->
            while (true) {
                val e = z.nextEntry ?: break
                names.add(e.name)
                z.readBytes()
            }
        }
        assertEquals(listOf("[Content_Types].xml", "_rels/.rels", "word/_rels/document.xml.rels", "word/styles.xml", "word/document.xml"), names)
    }
}
