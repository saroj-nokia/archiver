package dev.saroj.archiver

import java.io.File
import java.io.IOException
import java.nio.file.FileVisitResult
import java.nio.file.Files
import java.nio.file.LinkOption
import java.nio.file.Path
import java.nio.file.SimpleFileVisitor
import java.nio.file.StandardCopyOption
import java.nio.file.attribute.BasicFileAttributes

enum class SortBy { Name, Size, Date, Type }

private val ARCHIVES = setOf(
    "7z", "zip", "rar", "tar", "gz", "tgz", "bz2", "xz", "001",
    "tbz", "tbz2", "txz", "zst", "tzst", "lzma", "z", "taz", "wim", "swm", "esd", "cab", "iso", "udf", "dmg", "vhd", "vhdx", "vmdk",
    "qcow", "qcow2", "squashfs", "cramfs", "rpm", "deb", "cpio", "ar", "lzh", "lha", "arj", "chm", "xar", "pkg", "msi", "jar",
)

fun File.isArchive() = isFile && extension.lowercase() in ARCHIVES

private val PART_SUFFIX = Regex("(?i)\\.part0*\\d+$")

/** Folder name to extract into: "a.7z" -> "a", "a.tar.gz" -> "a", "a.7z.001" -> "a". */
fun File.stem(): String {
    val n = if (isFirstVolume()) name.substringBeforeLast('.') else name
    return n.substringBeforeLast('.').removeSuffix(".tar").replace(PART_SUFFIX, "")
}

enum class Kind { Archive, Apk, Bundle, Image, Video, Audio, Text, Pdf, Other }

private val IMAGES = setOf("jpg", "jpeg", "png", "webp", "gif", "bmp", "heic", "heif", "avif")
private val VIDEOS = setOf("mp4", "mkv", "webm", "3gp", "mov", "avi", "ts", "m4v")
private val AUDIOS = setOf("mp3", "m4a", "aac", "ogg", "opus", "flac", "wav")
private val TEXTS = setOf(
    "txt", "log", "md", "json", "xml", "html", "htm", "css", "js", "kt", "java", "py", "sh", "c", "cpp", "h", "hpp",
    "ini", "conf", "cfg", "properties", "csv", "yml", "yaml", "gradle", "kts", "toml", "smali", "prop", "rc", "mk", "bp",
    "sql", "mod", "dts", "dtsi", "te", "fstab", "cil", "json5", "tsv",
)

fun File.kind(): Kind = when (extension.lowercase()) {
    "apk" -> Kind.Apk
    "pdf" -> Kind.Pdf
    "apks", "xapk", "apkm" -> Kind.Bundle
    in ARCHIVES -> Kind.Archive
    in IMAGES -> Kind.Image
    in VIDEOS -> Kind.Video
    in AUDIOS -> Kind.Audio
    in TEXTS -> Kind.Text
    else -> Kind.Other
}

/** Everything the list needs about one file, read once off the main thread instead of on every redraw. */
class FI(val f: File, val isDir: Boolean, val size: Long, val time: Long, val kind: Kind) {
    val name: String = f.name
    val ext: String = name.substringAfterLast('.', "")
}

fun File.sortedChildren(sort: SortBy, desc: Boolean, hidden: Boolean, query: String): List<FI> {
    val all = listFiles() ?: return emptyList()
    val list = ArrayList<FI>(all.size)
    for (f in all) {
        if (!hidden && f.isHidden) continue
        if (query.isNotEmpty() && !f.name.contains(query, ignoreCase = true)) continue
        val d = f.isDirectory
        list += FI(f, d, if (d) 0L else f.length(), f.lastModified(), if (d) Kind.Other else f.kind())
    }
    val byName = Comparator<FI> { a, b -> a.name.compareTo(b.name, ignoreCase = true) }
    val by: Comparator<FI> = when (sort) {
        SortBy.Name -> byName
        SortBy.Size -> compareBy<FI> { it.size }.then(byName)
        SortBy.Date -> compareBy<FI> { it.time }.then(byName)
        SortBy.Type -> Comparator<FI> { a, b -> a.ext.compareTo(b.ext, ignoreCase = true) }.then(byName)
    }
    val foldersFirst = Comparator<FI> { a, b -> if (a.isDir == b.isDir) 0 else if (a.isDir) -1 else 1 }
    list.sortWith(foldersFirst.then(if (desc) by.reversed() else by))
    return list
}

/** A path in [dir] that does not exist yet: "name", then "name (1).ext", "name (2).ext"... Nothing is ever overwritten. */
fun uniqueDest(dir: File, name: String): File {
    var f = File(dir, name)
    if (!Files.exists(f.toPath(), java.nio.file.LinkOption.NOFOLLOW_LINKS)) return f
    val base = name.substringBeforeLast('.', name)
    val ext = name.removePrefix(base)
    var i = 1
    while (true) {
        f = File(dir, "$base ($i)$ext")
        if (!Files.exists(f.toPath(), java.nio.file.LinkOption.NOFOLLOW_LINKS)) return f
        i++
    }
}

/** Deletes a file or folder. Symlinks are removed, never followed. */
fun File.rmTree() {
    if (!Files.exists(toPath(), java.nio.file.LinkOption.NOFOLLOW_LINKS)) return // nothing to remove is fine (walkFileTree would throw)
    Files.walkFileTree(toPath(), object : SimpleFileVisitor<Path>() {
        override fun visitFile(file: Path, attrs: BasicFileAttributes): FileVisitResult {
            Files.delete(file); return FileVisitResult.CONTINUE
        }

        override fun postVisitDirectory(dir: Path, exc: IOException?): FileVisitResult {
            if (exc != null) throw exc
            Files.delete(dir); return FileVisitResult.CONTINUE
        }
    })
}

/** Copies a file or folder to [dst]. Symlinks are copied as links; where the target volume cannot hold them this throws, so a move never deletes a source that was not fully copied. */
fun File.copyTree(dst: File) {
    val src = toPath()
    val out = dst.toPath()
    Files.walkFileTree(src, object : SimpleFileVisitor<Path>() {
        override fun preVisitDirectory(dir: Path, attrs: BasicFileAttributes): FileVisitResult {
            Files.createDirectories(out.resolve(src.relativize(dir).toString())); return FileVisitResult.CONTINUE
        }

        override fun visitFile(file: Path, attrs: BasicFileAttributes): FileVisitResult {
            Files.copy(file, out.resolve(src.relativize(file).toString()), StandardCopyOption.COPY_ATTRIBUTES, LinkOption.NOFOLLOW_LINKS)
            return FileVisitResult.CONTINUE
        }
    })
}

fun File.moveTo(dst: File) {
    if (renameTo(dst)) return
    copyTree(dst) // different volume: copy, then delete only after the copy worked
    rmTree()
}

/**
 * The newest [limit] files under this folder (only archives when [archivesOnly]), newest first. Hidden folders and Android/ are skipped
 * (Android/ is unreadable anyway) and symlinked folders are not followed. Keeps only [limit] entries in memory, however many files there are.
 * [alive] is called between files so a scan that is no longer wanted stops early.
 */
fun File.newestFiles(archivesOnly: Boolean, hidden: Boolean, limit: Int = 200, alive: () -> Unit = {}): List<FI> {
    val keep = java.util.PriorityQueue<FI>(limit + 1, compareBy { it.time })
    walkTopDown().onEnter { d ->
        alive()
        d == this || ((hidden || !d.isHidden) && d.name != "Android" && !Files.isSymbolicLink(d.toPath()))
    }.forEach { f ->
        if (!f.isFile || (!hidden && f.isHidden)) return@forEach
        val k = f.kind()
        if (archivesOnly && k != Kind.Archive && k != Kind.Bundle) return@forEach
        keep += FI(f, false, f.length(), f.lastModified(), k)
        if (keep.size > limit) keep.poll()
    }
    return keep.sortedByDescending { it.time }
}
