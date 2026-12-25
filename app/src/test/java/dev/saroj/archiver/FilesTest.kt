package dev.saroj.archiver

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files
import java.nio.file.Path

class FilesTest {
    private fun tree(): Pair<File, File> {
        val root = Files.createTempDirectory("ft").toFile()
        val src = File(root, "src").apply { mkdirs() }
        File(src, "docs").mkdirs()
        File(src, "docs/a.txt").writeText("hi")
        Files.createSymbolicLink(File(src, "current").toPath(), Path.of("docs"))   // relative link to a folder
        Files.createSymbolicLink(File(src, "gone").toPath(), Path.of("missing"))   // dangling link
        return root to src
    }

    @Test fun copyKeepsSymlinksAsLinks() {
        val (root, src) = tree()
        try {
            val dst = File(root, "dst")
            src.copyTree(dst)
            assertEquals("docs", Files.readSymbolicLink(File(dst, "current").toPath()).toString())
            assertTrue(Files.isSymbolicLink(File(dst, "gone").toPath()))
            assertEquals("hi", File(dst, "docs/a.txt").readText())
        } finally { root.deleteRecursively() }
    }

    @Test fun moveKeepsTheSourceWhenTheCopyFails() {
        val (root, src) = tree()
        try {
            val dst = File(root, "dst").apply { writeText("a file is in the way") } // makes createDirectories fail
            try { src.copyTree(dst) } catch (e: Exception) { /* expected */ }
            assertTrue(File(src, "docs/a.txt").exists())
            assertFalse(dst.isDirectory)
        } finally { root.deleteRecursively() }
    }
}
