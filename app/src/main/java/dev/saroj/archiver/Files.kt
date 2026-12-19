package dev.saroj.archiver

import java.io.File
import java.io.IOException
import java.nio.file.FileVisitResult
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.SimpleFileVisitor
import java.nio.file.StandardCopyOption
import java.nio.file.attribute.BasicFileAttributes

enum class SortBy { Name, Size, Date, Type }

private val ARCHIVES = setOf("7z", "zip", "rar", "tar", "gz", "tgz", "bz2", "xz", "001")

fun File.isArchive() = isFile && extension.lowercase() in ARCHIVES

/** Folder name to extract into: "a.7z" -> "a", "a.tar.gz" -> "a", "a.7z.001" -> "a". */
fun File.stem(): String {
    val n = if (isFirstVolume()) name.substringBeforeLast('.') else name
    return n.substringBeforeLast('.').removeSuffix(".tar")
}

enum class Kind { Archive, Apk, Bundle, Image, Video, Audio, Text, Other }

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
    "apks", "xapk", "apkm" -> Kind.Bundle
    in ARCHIVES -> Kind.Archive
    in IMAGES -> Kind.Image
    in VIDEOS -> Kind.Video
    in AUDIOS -> Kind.Audio
    in TEXTS -> Kind.Text
    else -> Kind.Other
}

fun File.sortedChildren(sort: SortBy, desc: Boolean, hidden: Boolean, query: String): List<File> {
    val all = listFiles()?.filter { (hidden || !it.isHidden) && it.name.contains(query, ignoreCase = true) }
        ?: return emptyList()
    val by: Comparator<File> = when (sort) {
        SortBy.Name -> compareBy { it.name.lowercase() }
        SortBy.Size -> compareBy { if (it.isDirectory) 0L else it.length() }
        SortBy.Date -> compareBy { it.lastModified() }
        SortBy.Type -> compareBy { it.extension.lowercase() }
    }
    val sorted = all.sortedWith(by).let { if (desc) it.reversed() else it }
    return sorted.sortedBy { !it.isDirectory } // stable, so folders first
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

/** Copies a file or folder to [dst]. shortcut: symlinks are skipped, not copied; revisit if users need them. */
fun File.copyTree(dst: File) {
    val src = toPath()
    val out = dst.toPath()
    Files.walkFileTree(src, object : SimpleFileVisitor<Path>() {
        override fun preVisitDirectory(dir: Path, attrs: BasicFileAttributes): FileVisitResult {
            Files.createDirectories(out.resolve(src.relativize(dir).toString())); return FileVisitResult.CONTINUE
        }

        override fun visitFile(file: Path, attrs: BasicFileAttributes): FileVisitResult {
            if (!attrs.isSymbolicLink) {
                Files.copy(file, out.resolve(src.relativize(file).toString()), StandardCopyOption.COPY_ATTRIBUTES)
            }
            return FileVisitResult.CONTINUE
        }
    })
}

fun File.moveTo(dst: File) {
    if (renameTo(dst)) return
    copyTree(dst) // different volume: copy, then delete only after the copy worked
    rmTree()
}
