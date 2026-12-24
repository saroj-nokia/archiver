package dev.saroj.archiver

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files
import java.security.MessageDigest

/** Fixtures are made by `python3 scripts/make-patch.py --fixtures app/src/test/resources` (CI does this first). */
class DeltaTest {
    private fun res(n: String) = javaClass.getResourceAsStream("/$n")?.use { it.readBytes() }

    private fun fixtures(): Triple<ByteArray, ByteArray, ByteArray>? {
        val o = res("old.bin"); val n = res("new.bin"); val p = res("p.patch")
        if (o == null || n == null || p == null) {
            check(System.getenv("CI") == null) { "patch fixtures are missing in CI" }
            assumeTrue("run scripts/make-patch.py --fixtures first", false)
            return null
        }
        return Triple(o, n, p)
    }

    private fun sha(b: ByteArray) = MessageDigest.getInstance("SHA-256").digest(b).joinToString("") { "%02x".format(it) }

    private fun run(old: ByteArray, patch: ByteArray, expect: String): ByteArray {
        val dir = Files.createTempDirectory("delta").toFile()
        try {
            val of = File(dir, "old").apply { writeBytes(old) }
            val pf = File(dir, "p").apply { writeBytes(patch) }
            val out = File(dir, "out")
            Delta.apply(of, pf, out, expect)
            return out.readBytes()
        } finally { dir.deleteRecursively() }
    }

    @Test fun rebuildsTheNewFile() {
        val (o, n, p) = fixtures() ?: return
        assertArrayEquals(n, run(o, p, sha(n)))
    }

    @Test fun refusesADifferentInstalledFile() {
        val (o, n, p) = fixtures() ?: return
        val bad = o.clone().also { it[100] = (it[100] + 1).toByte() }
        try { run(bad, p, sha(n)); fail("should have refused") } catch (e: IllegalArgumentException) { assertTrue(e.message!!.contains("differs")) }
    }

    @Test fun refusesAPatchForAnotherRelease() {
        val (o, _, p) = fixtures() ?: return
        try { run(o, p, "0".repeat(64)); fail("should have refused") } catch (e: IllegalArgumentException) { assertTrue(e.message!!.contains("different release")) }
    }

    @Test fun refusesACorruptPatch() {
        val (o, n, p) = fixtures() ?: return
        val at = 106 + 8 // inside the first compressed stream (header is 106 bytes)
        val bad = p.clone().also { it[at] = (it[at] + 1).toByte() }
        try { run(o, bad, sha(n)); fail("should have refused") } catch (e: Exception) { /* any failure is fine, the output must never be used */ }
    }
}
