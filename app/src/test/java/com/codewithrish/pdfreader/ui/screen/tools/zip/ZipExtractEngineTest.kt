package com.codewithrish.pdfreader.ui.screen.tools.zip

import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ZipExtractEngineTest {
    @Test
    fun detectsZipByMimeOrExtension() {
        assertTrue(isZipFile("application/zip", "bundle.bin"))
        assertTrue(isZipFile("application/x-zip-compressed", null))
        assertTrue(isZipFile("application/octet-stream", "backup.ZIP"))
        assertFalse(isZipFile("application/pdf", "doc.pdf"))
    }

    @Test
    fun sanitizesPathsAndRejectsZipSlip() {
        assertEquals("folder/file.txt", sanitizeZipEntryPath("/folder\\file.txt"))
        assertNull(sanitizeZipEntryPath("../evil.txt"))
        assertNull(sanitizeZipEntryPath("a/../../evil.txt"))
        assertNull(sanitizeZipEntryPath(""))
    }

    @Test
    fun extractsNestedFilesInCurrentFolderWithoutModifyingZip() {
        val root = Files.createTempDirectory("zip-unit-").toFile()
        try {
            val archive = File(root, "sample.zip")
            ZipOutputStream(archive.outputStream()).use { zos ->
                zos.putNextEntry(ZipEntry("docs/hello.txt"))
                zos.write("namaste".toByteArray())
                zos.closeEntry()
                zos.putNextEntry(ZipEntry("top.txt"))
                zos.write("world".toByteArray())
                zos.closeEntry()
            }
            val original = archive.readBytes()
            val target = uniqueFolder(root, "sample")
            val count = archive.inputStream().use { extractZipToDirectory(it, target) }
            assertEquals(2, count)
            assertEquals("namaste", File(target, "docs/hello.txt").readText())
            assertEquals("world", File(target, "top.txt").readText())
            assertTrue(original.contentEquals(archive.readBytes()))

            // Second extraction auto-suffixes to avoid overwriting
            val second = uniqueFolder(root, "sample")
            assertEquals("sample (2)", second.name)
        } finally {
            root.deleteRecursively()
        }
    }

    @Test(expected = IOException::class)
    fun rejectsTraversalEntryDuringExtraction() {
        val root = Files.createTempDirectory("zip-slip-").toFile()
        try {
            val archive = File(root, "bad.zip")
            ZipOutputStream(archive.outputStream()).use { zos ->
                zos.putNextEntry(ZipEntry("../escape.txt"))
                zos.write("nope".toByteArray())
                zos.closeEntry()
            }
            val target = File(root, "out")
            archive.inputStream().use { extractZipToDirectory(it, target) }
        } finally {
            root.deleteRecursively()
        }
    }
}
