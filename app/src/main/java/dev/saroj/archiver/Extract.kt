package dev.saroj.archiver

import net.sf.sevenzipjbinding.ExtractAskMode
import net.sf.sevenzipjbinding.ExtractOperationResult
import net.sf.sevenzipjbinding.IArchiveExtractCallback
import net.sf.sevenzipjbinding.ICryptoGetTextPassword
import net.sf.sevenzipjbinding.IInArchive
import net.sf.sevenzipjbinding.ISequentialOutStream
import net.sf.sevenzipjbinding.PropID
import net.sf.sevenzipjbinding.SevenZip
import net.sf.sevenzipjbinding.SevenZipException
import net.sf.sevenzipjbinding.impl.RandomAccessFileInStream
import java.io.File
import java.io.OutputStream
import java.io.RandomAccessFile

internal val nativeLibs by lazy {
    runCatching { System.loadLibrary("7-Zip-JBinding") } // the AAR may already load it
    SevenZip.initLoadedLibraries()
}

/**
 * Extracts every entry of [archive] into [to]. Throws on any failure; a folder this call created is removed again.
 * Existing files are never overwritten (see [uniqueDest]). shortcut: no size limit against zip bombs, add one with progress UI.
 */
fun extractArchive(archive: File, to: File, password: String?, indices: IntArray? = null) {
    nativeLibs
    val created = !to.exists()
    to.mkdirs()
    try {
        RandomAccessFile(archive, "r").use { raf ->
            SevenZip.openInArchive(null, RandomAccessFileInStream(raf), password).use { ia ->
                val cb = Writer(ia, to, password, archive.nameWithoutExtension)
                ia.extract(indices, false, cb)
                cb.failure?.let { throw SevenZipException(it) }
            }
        }
    } catch (e: Throwable) {
        if (created) to.rmTree()
        throw e
    }
}

private class Writer(
    val ia: IInArchive,
    val to: File,
    val pw: String?,
    val fallbackName: String,
) : IArchiveExtractCallback, ICryptoGetTextPassword {
    var failure: String? = null
    private var out: OutputStream? = null
    private val root = to.canonicalPath + File.separator

    override fun getStream(index: Int, mode: ExtractAskMode): ISequentialOutStream? {
        out?.close(); out = null
        if (mode != ExtractAskMode.EXTRACT) return null
        val rel = ia.getStringProperty(index, PropID.PATH) ?: fallbackName
        val f = File(to, rel).canonicalFile
        require(f.path.startsWith(root)) { "Blocked unsafe path in archive: $rel" } // zip-slip
        if (ia.getProperty(index, PropID.IS_FOLDER) == true) {
            f.mkdirs(); return null
        }
        f.parentFile!!.mkdirs()
        val o = uniqueDest(f.parentFile!!, f.name).outputStream().buffered().also { out = it }
        return ISequentialOutStream { data -> o.write(data); data.size }
    }

    override fun prepareOperation(mode: ExtractAskMode) {}

    override fun setOperationResult(result: ExtractOperationResult) {
        out?.close(); out = null
        if (result != ExtractOperationResult.OK && failure == null) {
            failure = "Extraction failed ($result). If the archive is encrypted, enter its password."
        }
    }

    override fun setTotal(total: Long) {}
    override fun setCompleted(complete: Long) {}
    override fun cryptoGetTextPassword(): String? = pw
}
