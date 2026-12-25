package dev.saroj.archiver

import android.content.Context
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.DataInputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.security.MessageDigest
import java.util.zip.InflaterInputStream

/**
 * Experimental incremental update: rebuilds the new APK from the installed one plus a small patch.
 * The patch format is written by scripts/make-patch.py (bsdiff control/diff/extra streams, zlib, big-endian numbers).
 * Every failure throws; the caller then downloads the full APK instead.
 */
object Delta {
    private val MAGIC = "ARCHPATCH1".toByteArray()
    private const val MAX_NEW = 512L shl 20 // sanity limit for any size read from a patch
    private const val CHUNK = 1 shl 16

    fun rebuild(ctx: Context, r: Updater.Release, p: Updater.Patch, onPct: (Int) -> Unit): File {
        require(ctx.applicationInfo.splitSourceDirs.isNullOrEmpty()) { "The installed app is split" }
        val dir = File(ctx.cacheDir, "update").apply { deleteRecursively(); mkdirs() }
        val patch = File(dir, "update.patch")
        val out = File(dir, "archiver-${r.code}.apk")
        try {
            Updater.fetch(p.url, patch, p.sha256, p.size) { onPct(it / 10) }
            apply(File(ctx.applicationInfo.sourceDir), patch, out, r.sha256) { onPct(10 + it * 9 / 10) }
            Updater.checkApk(ctx, out, r.code)
            return out
        } catch (e: Throwable) {
            out.delete(); throw e
        } finally { patch.delete() }
    }

    /** Writes the new file to [out]. It must hash to [expectNew] (the release's SHA-256 of the full APK), or this throws. */
    fun apply(old: File, patch: File, out: File, expectNew: String, onPct: (Int) -> Unit = {}) {
        DataInputStream(BufferedInputStream(patch.inputStream())).use { h ->
            val magic = ByteArray(MAGIC.size).also { h.readFully(it) }
            require(magic.contentEquals(MAGIC)) { "Not an update patch" }
            val oldSha = ByteArray(32).also { h.readFully(it) }
            val newSha = ByteArray(32).also { h.readFully(it) }
            val newSize = h.readLong(); val cz = h.readLong(); val dz = h.readLong(); val ez = h.readLong()
            require(newSize in 1..MAX_NEW && cz in 0..MAX_NEW && dz in 0..MAX_NEW && ez in 0..MAX_NEW) { "Corrupt patch" }
            val base = (MAGIC.size + 32 + 32 + 32).toLong()
            require(patch.length() == base + cz + dz + ez) { "Corrupt patch" }
            require(hex(newSha) == expectNew) { "The patch is for a different release" }
            require(hex(oldSha) == sha256(old)) { "The installed app differs from the version this patch is for" }

            fun stream(off: Long, len: Long) = BufferedInputStream(InflaterInputStream(Slice(patch, off, len)), CHUNK)
            val ctrl = DataInputStream(stream(base, cz))
            val diff = stream(base + cz, dz)
            val extra = stream(base + cz + dz, ez)
            try {
                RandomAccessFile(old, "r").channel.use { ch ->
                    val oldSize = ch.size()
                    val md = MessageDigest.getInstance("SHA-256")
                    val a = ByteArray(CHUNK)
                    val b = ByteArray(CHUNK)
                    var newPos = 0L
                    var oldPos = 0L
                    BufferedOutputStream(FileOutputStream(out), CHUNK).use { o ->
                        while (newPos < newSize) {
                            val x = ctrl.readLong(); val y = ctrl.readLong(); val z = ctrl.readLong()
                            require(x + y > 0 && x >= 0 && y >= 0 && x <= newSize - newPos && y <= newSize - newPos - x) { "Corrupt patch" }
                            require(z > -2 * MAX_NEW && z < 2 * MAX_NEW) { "Corrupt patch" }
                            var left = x
                            while (left > 0) { // new = diff + old
                                val n = minOf(left, CHUNK.toLong()).toInt()
                                readFully(diff, a, n)
                                java.util.Arrays.fill(b, 0, n, 0)
                                val from = maxOf(oldPos, 0L)
                                val to = minOf(oldPos + n, oldSize)
                                if (to > from) {
                                    val bb = ByteBuffer.wrap(b, (from - oldPos).toInt(), (to - from).toInt())
                                    var pos = from
                                    while (bb.hasRemaining()) { val k = ch.read(bb, pos); if (k < 0) break; pos += k }
                                }
                                for (i in 0 until n) a[i] = (a[i] + b[i]).toByte()
                                o.write(a, 0, n); md.update(a, 0, n)
                                oldPos += n; left -= n
                            }
                            left = y
                            while (left > 0) { // new bytes
                                val n = minOf(left, CHUNK.toLong()).toInt()
                                readFully(extra, a, n)
                                o.write(a, 0, n); md.update(a, 0, n)
                                left -= n
                            }
                            newPos += x + y
                            oldPos += z
                            onPct((newPos * 100 / newSize).toInt())
                        }
                    }
                    require(md.digest().contentEquals(newSha)) { "The rebuilt file does not match" }
                }
            } finally { ctrl.close(); diff.close(); extra.close() }
        }
    }

    private fun readFully(s: InputStream, buf: ByteArray, n: Int) {
        var got = 0
        while (got < n) {
            val k = s.read(buf, got, n - got)
            if (k < 0) throw IOException("Corrupt patch")
            got += k
        }
    }

    private fun hex(b: ByteArray) = b.joinToString("") { "%02x".format(it) }

    private fun sha256(f: File): String {
        val md = MessageDigest.getInstance("SHA-256")
        f.inputStream().use { i ->
            val buf = ByteArray(CHUNK)
            while (true) { val n = i.read(buf); if (n < 0) break; md.update(buf, 0, n) }
        }
        return hex(md.digest())
    }

    /** [len] bytes of [f] starting at [off]. */
    private class Slice(f: File, off: Long, private var left: Long) : InputStream() {
        private val raf = RandomAccessFile(f, "r").also { it.seek(off) }
        override fun read(): Int {
            if (left <= 0) return -1
            val b = raf.read(); if (b >= 0) left--
            return b
        }
        override fun read(b: ByteArray, o: Int, n: Int): Int {
            if (left <= 0) return -1
            val k = raf.read(b, o, minOf(n.toLong(), left).toInt()); if (k > 0) left -= k
            return k
        }
        override fun close() = raf.close()
    }
}
