package dev.saroj.archiver

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import java.io.File
import java.io.IOException
import java.nio.file.Files

/** Percent done of the running 7-Zip job; -1 = unknown. Read from the UI, written from the worker thread. */
object Progress { var pct by mutableIntStateOf(-1) }

private fun humanSize(b: Long) = if (b >= 1L shl 30) "%.1f GB".format(b / (1L shl 30).toDouble()) else "${b shr 20} MB"

/** The archive's unpacked size is bigger than the free storage (a zip bomb, or simply too big for this phone). */
class NotEnoughSpace(val need: Long, val free: Long) :
    IOException("This archive unpacks to ${humanSize(need)}, but only ${humanSize(free)} of storage is free. It was not extracted.")

class ArcEntry(val path: String, val isDir: Boolean, val size: Long, val time: java.util.Date? = null)

/** Runs the official 7-Zip command line tool (7zz, built unmodified from the 7-Zip sources, shipped as lib7zz.so). */
object SevenZ {
    private val PCT = Regex("""^(\d{1,3})%""")
    private lateinit var exe: String
    private lateinit var tmp: File

    fun init(ctx: Context) {
        exe = File(ctx.applicationInfo.nativeLibraryDir, "lib7zz.so").path
        tmp = ctx.cacheDir
    }

    /** Exit code 2+ is a failure; with [strict] a warning (1) is too. Returns all output lines. */
    fun run(args: List<String>, cwd: File? = null, strict: Boolean = false): List<String> {
        val pb = ProcessBuilder(listOf(exe, "-sccUTF-8", "-scsUTF-8") + args).redirectErrorStream(true)
        cwd?.let { pb.directory(it) }
        pb.environment().apply { put("TMPDIR", tmp.path); put("LC_ALL", "C.UTF-8"); put("LANG", "C.UTF-8") }
        val p = pb.start()
        p.outputStream.close() // never wait for a password prompt
        val lines = ArrayList<String>()
        try {
            p.inputStream.bufferedReader(Charsets.UTF_8).forEachLine { ln -> // -bsp1 redraws one line with \r
                lines += ln
                PCT.find(ln.trimStart { it <= ' ' })?.let { Progress.pct = it.groupValues[1].toInt().coerceAtMost(100) }
            }
        } finally { Progress.pct = -1 }
        val code = p.waitFor()
        if (code >= 2 || (strict && code != 0)) throw IOException(explain(lines))
        return lines
    }

    private fun explain(lines: List<String>): String {
        val l = lines.filter { it.isNotBlank() }
        if (l.any { it.contains("password", true) }) return "Wrong password, or the archive is encrypted. Enter its password."
        return l.filter { it.startsWith("ERROR") || it.contains("Error") }.take(3).ifEmpty { l.takeLast(3) }
            .joinToString("\n").ifEmpty { "7-Zip failed" }
    }

    fun <T> withList(paths: Collection<String>, block: (File) -> T): T {
        val f = File.createTempFile("list", ".txt", tmp)
        try {
            f.writeText(paths.filter { '\n' !in it && '\r' !in it }.joinToString("\n"), Charsets.UTF_8) // one name per line; a name with a line break can't be addressed
            return block(f)
        } finally { f.delete() }
    }
}

/** 7zz exits 0 when a name list matches nothing; that must not look like success. */
private fun List<String>.noMatchCheck() { if (any { it.startsWith("No files to process") }) throw IOException("Entry not found in the archive") }

private fun pwArg(pw: String?) = if (pw.isNullOrEmpty()) emptyList() else listOf("-p$pw")

fun File.isFirstVolume() = extension == "001"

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

/** Reads the entry list without extracting anything. Throws if the archive needs a password to open. */
fun listArchive(archive: File, password: String?): List<ArcEntry> {
    val lines = SevenZ.run(listOf("l", "-slt", "-ba", "-spd") + pwArg(password) + listOf("--", archive.rarFirstVolume().path))
    val out = ArrayList<ArcEntry>()
    var path: String? = null
    var dir = false
    var size = 0L
    fun flush() { path?.let { out += ArcEntry(it.replace('\\', '/').trim('/'), dir, size) }; path = null; dir = false; size = 0 }
    for (ln in lines) {
        val i = ln.indexOf(" = ")
        if (i < 0) continue
        val v = ln.substring(i + 3)
        when (ln.substring(0, i)) {
            "Path" -> { flush(); path = v }
            "Folder" -> dir = v == "+"
            "Size" -> size = v.toLongOrNull() ?: 0L
        }
    }
    flush()
    return out
}

/**
 * Extracts [paths] (all entries when null) of [archive] into [to]. Throws on failure; a folder this call created is removed again.
 * Existing files are never overwritten (7-Zip renames the new file). shortcut: no size limit against zip bombs.
 */
fun extractArchive(archive: File, to: File, password: String?, paths: Collection<String>? = null) {
    val created = !to.exists()
    try {
        // Zip-bomb guard: refuse when the unpacked size can't fit in the free space (listing also asks for the password early).
        val need = listArchive(archive, password).filter { paths == null || it.path in paths }.sumOf { it.size }
        val free = generateSequence(to) { it.parentFile }.first { it.exists() }.usableSpace
        if (need > free - (32L shl 20)) throw NotEnoughSpace(need, free)
        val base = listOf("x", "-y", "-aou", "-bsp1", "-spd", "-o${to.path}") + pwArg(password)
        val src = listOf("--", archive.rarFirstVolume().path)
        if (paths == null) SevenZ.run(base + src, strict = true)
        else SevenZ.withList(paths) { SevenZ.run(base + listOf("-i@${it.path}", "--", archive.rarFirstVolume().path), strict = true).noMatchCheck() }
    } catch (e: Throwable) {
        if (created) to.rmTree()
        throw e
    }
}

/** Reads every file in the archive and checks it, without writing anything. Throws if something is damaged. */
fun testArchive(archive: File, password: String?): String {
    val lines = SevenZ.run(listOf("t", "-bsp1") + pwArg(password) + listOf("--", archive.rarFirstVolume().path), strict = true)
    return "Archive is OK" + (lines.firstOrNull { it.startsWith("Files:") }?.let { " ($it)" } ?: "")
}

/**
 * Writes [selected] (all in one folder) to [out]. Throws on failure; partial output and split parts are removed.
 * shortcut: TAR.GZ/BZ2/XZ build the .tar in a hidden temp folder first, so they need free space about the size of the input.
 */
fun createArchive(selected: List<File>, out: File, fmt: Fmt, level: Int, password: String?, splitMb: Int = 0, opts: CreateOpts = CreateOpts()) {
    val base = selected.first().parentFile!!
    require(selected.all { it.parentFile == base }) { "Select items from one folder" }
    require(!fmt.single || (selected.size == 1 && selected[0].isFile)) { "${fmt.label} compresses a single file" }
    val a = mutableListOf("a", "-t${fmt.type}", "-bsp1", "-spd")
    if (fmt != Fmt.Tar && fmt != Fmt.Wim) {
        a += "-mx=$level"
        if (Prefs.threads > 0 && fmt != Fmt.Gz) a += "-mmt=${Prefs.threads}"
    }
    if (fmt == Fmt.SevenZ) {
        // PPMd takes its memory size as a method parameter; the other methods use -md (dictionary).
        a += when {
            opts.method == "PPMd" && opts.dictMb > 0 -> listOf("-m0=PPMd:mem=${opts.dictMb}m")
            opts.method.isNotEmpty() -> listOf("-m0=${opts.method}") + if (opts.dictMb > 0 && opts.method != "BZip2") listOf("-md=${opts.dictMb}m") else emptyList()
            opts.dictMb > 0 -> listOf("-md=${opts.dictMb}m")
            else -> emptyList()
        }
        if (!opts.solid) a += "-ms=off"
    }
    if (fmt == Fmt.Zip && opts.method.isNotEmpty()) a += "-mm=${opts.method}"
    if (password != null && (fmt == Fmt.SevenZ || fmt == Fmt.Zip)) {
        a += "-p$password"; a += if (fmt == Fmt.Zip) "-mem=AES256" else "-mhe=on"
    }
    if (splitMb > 0 && (fmt == Fmt.SevenZ || fmt == Fmt.Zip || fmt == Fmt.Tar)) a += "-v${splitMb}m"
    val tmpDir = File(out.parentFile, ".tmp-${System.nanoTime()}")
    try {
        if (fmt.tar) {
            // The .tar inside gets the name the user expects after unpacking: x.tar.gz -> x.tar
            val tar = File(tmpDir.apply { mkdirs() }, out.name.substringBeforeLast('.'))
            SevenZ.run(listOf("a", "-ttar", "-bsp1", "-spd", "--", tar.path) + selected.map { it.name }, cwd = base, strict = true)
            SevenZ.run(a + listOf("--", out.path, tar.name), cwd = tmpDir, strict = true)
        } else {
            SevenZ.run(a + listOf("--", out.path) + selected.map { it.name }, cwd = base, strict = true)
        }
    } catch (e: Throwable) {
        out.delete()
        out.parentFile?.listFiles { f -> f.name.startsWith(out.name + ".0") }?.forEach { it.delete() }
        throw e
    } finally { tmpDir.rmTree() }
}

/** Adds [files] (all from one folder) to [archive] under the folder [prefix] ("" = top level). */
fun addToArchive(archive: File, password: String?, files: List<File>, prefix: String, cacheDir: File) {
    require(!archive.isFirstVolume()) { "Split archives can't be modified" }
    val base = files.first().parentFile!!
    require(files.all { it.parentFile == base }) { "Items must come from one folder" }
    val args = listOf("a", "-bsp1", "-spd") + pwArg(password) + (if (password != null && archive.extension == "7z") listOf("-mhe=on") else emptyList())
    if (prefix.isEmpty()) { SevenZ.run(args + listOf("--", archive.path) + files.map { it.name }, cwd = base, strict = true); return }
    // 7-Zip stores paths relative to the working folder, so stage symlinks under the target folder name.
    val stage = File(cacheDir, "stage/${System.nanoTime()}")
    try {
        val dst = File(stage, prefix).apply { mkdirs() }
        files.forEach { Files.createSymbolicLink(File(dst, it.name).toPath(), it.toPath()) }
        SevenZ.run(args + listOf("--", archive.path, prefix.substringBefore('/')), cwd = stage, strict = true)
    } finally { stage.rmTree() }
}

fun deleteFromArchive(archive: File, password: String?, paths: Collection<String>) {
    require(!archive.isFirstVolume()) { "Split archives can't be modified" }
    SevenZ.withList(paths) { SevenZ.run(listOf("d", "-bsp1", "-spd") + pwArg(password) + listOf("-i@${it.path}", "--", archive.path), strict = true).noMatchCheck() }
}
