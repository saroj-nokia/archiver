package dev.saroj.archiver

import net.sf.sevenzipjbinding.ArchiveFormat
import net.sf.sevenzipjbinding.ExtractAskMode
import net.sf.sevenzipjbinding.ExtractOperationResult
import net.sf.sevenzipjbinding.IArchiveExtractCallback
import net.sf.sevenzipjbinding.ICryptoGetTextPassword
import net.sf.sevenzipjbinding.IOutFeatureSetEncryptHeader
import net.sf.sevenzipjbinding.IOutFeatureSetLevel
import net.sf.sevenzipjbinding.IOutItemAllFormats
import net.sf.sevenzipjbinding.IOutUpdateArchive
import net.sf.sevenzipjbinding.ISequentialOutStream
import net.sf.sevenzipjbinding.PropID
import net.sf.sevenzipjbinding.SevenZipException
import net.sf.sevenzipjbinding.impl.RandomAccessFileOutStream
import java.io.File
import java.io.RandomAccessFile
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/** Reads every file in the archive and checks it, without writing anything. Throws if something is damaged. */
fun testArchive(archive: File, password: String?): String = withArchive(archive, password) { ia ->
    var files = 0
    var bad = 0
    var firstBad: String? = null
    var current = ""
    ia.extract(
        null, true,
        object : IArchiveExtractCallback, ICryptoGetTextPassword {
            override fun getStream(index: Int, mode: ExtractAskMode): ISequentialOutStream {
                current = ia.getStringProperty(index, PropID.PATH).orEmpty()
                return ISequentialOutStream { it.size }
            }

            override fun prepareOperation(mode: ExtractAskMode) {}
            override fun setOperationResult(result: ExtractOperationResult) {
                files++
                if (result != ExtractOperationResult.OK) { bad++; if (firstBad == null) firstBad = "$current ($result)" }
            }

            override fun setTotal(total: Long) {}
            override fun setCompleted(complete: Long) {}
            override fun cryptoGetTextPassword(): String? = password
        },
    )
    if (bad > 0) throw SevenZipException("$bad of $files items are damaged or need a password. First: $firstBad")
    "Archive is OK ($files items checked)"
}

/**
 * Rewrites a 7z, ZIP or TAR archive without the entries in [delete] and with [add] added.
 * It writes to a temp file next to the archive and only replaces the original when that succeeded.
 * shortcut: needs free space about the size of the archive; same-path files are replaced, not versioned.
 */
fun updateArchive(archive: File, password: String?, delete: Set<Int>, add: List<Item>) {
    require(!archive.isFirstVolume()) { "Split archives can't be modified" }
    val tmp = File(archive.parentFile, ".${archive.name}.tmp")
    try {
        withArchive(archive, password) { ia ->
            require(ia.archiveFormat in setOf(ArchiveFormat.SEVEN_ZIP, ArchiveFormat.ZIP, ArchiveFormat.TAR)) {
                "Only 7z, ZIP and TAR archives can be modified"
            }
            val paths = (0 until ia.numberOfItems).associateWith {
                (ia.getStringProperty(it, PropID.PATH) ?: "").replace('\\', '/').trim('/')
            }
            val isDir = (0 until ia.numberOfItems).associateWith { ia.getProperty(it, PropID.IS_FOLDER) == true }
            val newFiles = add.filter { !it.isDir }.map { it.path }.toSet()
            val existingDirs = paths.filter { isDir[it.key] == true }.values.toSet()
            val gone = delete + paths.filter { (i, p) -> isDir[i] != true && p in newFiles }.keys
            val items = add.filter { !(it.isDir && it.path in existingDirs) }
            val keep = (0 until ia.numberOfItems).filter { it !in gone }

            @Suppress("UNCHECKED_CAST")
            val out = ia.connectedOutArchive as IOutUpdateArchive<IOutItemAllFormats>
            (out as? IOutFeatureSetLevel)?.setLevel(Prefs.level)
            if (password != null) (out as? IOutFeatureSetEncryptHeader)?.setHeaderEncryption(true)
            val cb = Creator(items, password, keep)
            RandomAccessFile(tmp, "rw").use { raf ->
                raf.setLength(0)
                try {
                    out.updateItems(RandomAccessFileOutStream(raf), keep.size + items.size, cb)
                } finally {
                    cb.closeCurrent()
                }
            }
            cb.failure?.let { throw SevenZipException(it) }
        }
        Files.move(tmp.toPath(), archive.toPath(), StandardCopyOption.REPLACE_EXISTING)
    } catch (e: Throwable) {
        tmp.delete(); throw e
    }
}

/** Cuts [file] into name.001, name.002, ... of [partSize] bytes and deletes [file]. Parts are removed again on failure. */
fun splitFile(file: File, partSize: Long) {
    val parts = ArrayList<File>()
    try {
        file.inputStream().buffered(1 shl 20).use { input ->
            var n = 1
            val buf = ByteArray(1 shl 20)
            var more = true
            while (more) {
                val part = File(file.parentFile, "${file.name}.%03d".format(n++))
                check(!part.exists()) { "${part.name} already exists" }
                parts += part
                var written = 0L
                part.outputStream().buffered(1 shl 20).use { o ->
                    while (written < partSize) {
                        val r = input.read(buf, 0, minOf(buf.size.toLong(), partSize - written).toInt())
                        if (r < 0) { more = false; break }
                        o.write(buf, 0, r); written += r
                    }
                }
                if (written == 0L) { part.delete(); parts.remove(part); more = false }
            }
        }
        file.delete()
    } catch (e: Throwable) {
        parts.forEach { it.delete() }; throw e
    }
}
