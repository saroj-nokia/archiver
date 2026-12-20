package dev.saroj.archiver

import net.sf.sevenzipjbinding.IArchiveOpenCallback
import net.sf.sevenzipjbinding.IArchiveOpenVolumeCallback
import net.sf.sevenzipjbinding.ICryptoGetTextPassword
import net.sf.sevenzipjbinding.IInArchive
import net.sf.sevenzipjbinding.PropID
import net.sf.sevenzipjbinding.IInStream
import net.sf.sevenzipjbinding.ISeekableStream
import net.sf.sevenzipjbinding.SevenZip
import net.sf.sevenzipjbinding.impl.RandomAccessFileInStream
import java.io.Closeable
import java.io.File
import java.io.RandomAccessFile

/** Reads split parts (x.7z.001, x.7z.002, ...) as one continuous stream. */
class MultiVolumeStream(files: List<File>) : IInStream, Closeable {
    private val rafs = files.map { RandomAccessFile(it, "r") }
    private val sizes = rafs.map { it.length() }
    private val total = sizes.sum()
    private var pos = 0L

    override fun seek(offset: Long, origin: Int): Long {
        val p = when (origin) {
            ISeekableStream.SEEK_SET -> offset
            ISeekableStream.SEEK_CUR -> pos + offset
            else -> total + offset
        }
        pos = p.coerceIn(0, total)
        return pos
    }

    override fun read(data: ByteArray): Int {
        if (pos >= total || data.isEmpty()) return 0
        var i = 0
        var start = 0L
        while (pos >= start + sizes[i]) { start += sizes[i]; i++ }
        val raf = rafs[i]
        raf.seek(pos - start)
        val n = raf.read(data, 0, minOf(data.size.toLong(), start + sizes[i] - pos).toInt())
        if (n <= 0) return 0
        pos += n
        return n
    }

    override fun close() { rafs.forEach { runCatching { it.close() } } }
}

fun File.isFirstVolume() = extension == "001"

/** All consecutive parts of a split archive, starting from the .001 file. */
fun volumesOf(first: File): List<File> {
    val prefix = first.path.removeSuffix("001")
    val parts = ArrayList<File>()
    var i = 1
    while (true) {
        val f = File(prefix + "%03d".format(i))
        if (!f.isFile) break
        parts += f; i++
    }
    return parts
}

private fun openStream(archive: File): IInStream =
    if (archive.isFirstVolume()) MultiVolumeStream(volumesOf(archive))
    else RandomAccessFileInStream(RandomAccessFile(archive, "r"))

/** Opens [archive] (single file or split parts), runs [block], and always closes everything. */
fun <T> withArchive(archive: File, password: String?, block: (IInArchive) -> T): T {
    nativeLibs
    if (archive.extension.equals("rar", ignoreCase = true)) {
        val first = archive.rarFirstVolume()
        val vols = RarVolumes(first, password)
        try {
            return SevenZip.openInArchive(null, vols.getStream(first.name), vols).use(block)
        } finally {
            vols.close()
        }
    }
    val stream = openStream(archive)
    try {
        return SevenZip.openInArchive(null, stream, password).use(block)
    } finally {
        (stream as Closeable).close()
    }
}

private val RAR_PART = Regex("""(?i)^(.*)\.part0*(\d+)\.rar$""")

/** x.part2.rar -> x.part1.rar (or x.part01.rar); any other file is returned unchanged. */
fun File.rarFirstVolume(): File {
    val m = RAR_PART.matchEntire(name) ?: return this
    if (m.groupValues[2].toInt() == 1) return this
    val base = m.groupValues[1]
    return parentFile?.listFiles()?.firstOrNull {
        RAR_PART.matchEntire(it.name)?.let { x -> x.groupValues[1] == base && x.groupValues[2].toInt() == 1 } == true
    } ?: this
}

/** Lets 7-Zip find the next RAR volume by name (x.part2.rar, or x.r00, x.r01 beside x.rar). */
private class RarVolumes(first: File, val pw: String?) :
    IArchiveOpenVolumeCallback, IArchiveOpenCallback, ICryptoGetTextPassword, Closeable {
    private val dir = first.parentFile
    private var current = first.name
    private val opened = ArrayList<RandomAccessFileInStream>()

    override fun getProperty(prop: PropID): Any? = if (prop == PropID.NAME) current else null

    override fun getStream(filename: String): IInStream? {
        val f = File(dir, filename)
        if (!f.isFile) return null
        current = filename
        return RandomAccessFileInStream(RandomAccessFile(f, "r")).also { opened += it }
    }

    override fun setTotal(files: Long?, bytes: Long?) {}
    override fun setCompleted(files: Long?, bytes: Long?) {}
    override fun cryptoGetTextPassword(): String? = pw
    override fun close() { opened.forEach { runCatching { it.close() } } }
}
