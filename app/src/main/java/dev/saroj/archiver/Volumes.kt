package dev.saroj.archiver

import net.sf.sevenzipjbinding.IInArchive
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
    val stream = openStream(archive)
    try {
        return SevenZip.openInArchive(null, stream, password).use(block)
    } finally {
        (stream as Closeable).close()
    }
}
